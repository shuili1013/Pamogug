import { allowed } from "./access.ts";
import { type Gate, household } from "./gate.ts";
import { human } from "./human.ts";
import { check, MAX_BODY, today, Wrong, type Report } from "./check.ts";

export { Gate } from "./gate.ts";

interface Env {
  DB: D1Database;
  ASSETS: Fetcher;
  /** Exact, for sending. */
  GATE: DurableObjectNamespace<Gate>;
  /** Only about right, but free: for sending, and for everything else. */
  LIMIT: RateLimit;
  LOOK: RateLimit;
  /** Kept at Cloudflare: npx wrangler secret put TURNSTILE_SECRET. Without it nothing can be sent. */
  TURNSTILE_SECRET?: string;
  ACCESS_TEAM: string;
  ACCESS_AUD: string;
  /** Only in .dev.vars, which is never deployed. */
  LOCAL_ADMIN?: string;
}

/** So many may wait before nobody can add more. Nobody could look through more anyway. */
const MOST_WAITING = 3000;
const HERE = ["localhost", "127.0.0.1"];
/** Where the form is on the website, whose other pages are not from here. */
const FORM = "/report";

const say = (body: unknown, status = 200) => Response.json(body, { status, headers: { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" } });
const no = (status: number, error: string, message: string) => say({ error, message }, status);

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    // Without it a phone gives no position, and what is sent could be read on the way.
    if (url.protocol === "http:" && !HERE.includes(url.hostname)) return Response.redirect(`https://${url.host}${url.pathname}${url.search}`, 308);
    if (url.pathname === FORM) return Response.redirect(`${url.origin}${FORM}/${url.search}`, 308);
    const inside = url.pathname.startsWith(`${FORM}/`);
    if (inside) url.pathname = url.pathname.slice(FORM.length);
    try {
      if (!inside && (url.pathname === "/admin" || url.pathname.startsWith("/admin/"))) return await admin(request, env, url);
      if (url.pathname.startsWith("/v1/")) return await open(request, env, url);
      // The review page is only at its own address, where one has to sign in.
      if (/^\/+admin/i.test(decodeURIComponent(url.pathname))) return no(404, "address", "沒有這個網址");
      const page = await env.ASSETS.fetch(new Request(url, request)), to = page.headers.get("Location");
      if (!inside || !to?.startsWith("/")) return page;
      const answer = new Response(page.body, page);
      answer.headers.set("Location", FORM + to);
      return answer;
    } catch (e) {
      if (e instanceof Wrong) return no(400, e.code, e.message);
      console.error(e);
      return no(500, "server", "伺服器出了問題，請稍後再試");
    }
  },
} satisfies ExportedHandler<Env>;

async function read(request: Request): Promise<unknown> {
  if (!request.headers.get("Content-Type")?.startsWith("application/json")) throw new Wrong("form", "要用 JSON 送出");
  if (Number(request.headers.get("Content-Length") ?? 0) > MAX_BODY) throw new Wrong("size", "內容太長");
  const text = await request.text();
  if (text.length > MAX_BODY) throw new Wrong("size", "內容太長");
  try { return JSON.parse(text); } catch { throw new Wrong("form", "內容不是 JSON"); }
}

/** For everybody. The id of a report is a secret of the phone that made it: who knows it may look at it and take it back. */
async function open(request: Request, env: Env, url: URL): Promise<Response> {
  const [, , what, id, more] = url.pathname.split("/");
  if (more !== undefined) return no(404, "address", "沒有這個網址");
  const address = request.headers.get("CF-Connecting-IP");
  if (!(await (request.method === "POST" ? env.LIMIT : env.LOOK).limit({ key: address ?? "unknown" })).success)
    return no(429, "often", "送得太頻繁，請過一分鐘再試");

  if (what === "points" && id && request.method === "GET") {
    const point = await env.DB.prepare("SELECT json FROM points WHERE id = ?").bind(id).first<{ json: string }>();
    return point ? say(JSON.parse(point.json)) : no(404, "point", "沒有這個執法點");
  }
  if (what !== "reports") return no(404, "address", "沒有這個網址");

  if (!id && request.method === "POST") {
    const said = await read(request), report = check(said);
    const there = await env.DB.prepare("SELECT status FROM reports WHERE id = ?").bind(report.id).first<{ status: string }>();
    // Sent again because the answer got lost.
    if (there) return say({ id: report.id, status: there.status });
    if (report.point && !(await env.DB.prepare("SELECT 1 FROM points WHERE id = ?").bind(report.point).first())) return no(400, "point", "沒有這個執法點");
    const waiting = await env.DB.prepare("SELECT count(*) AS n FROM reports WHERE status = 'pending'").first<{ n: number }>();
    if (waiting!.n >= MOST_WAITING) return no(503, "full", "待審的回報太多，請過幾天再試");
    if (!(await env.GATE.get(env.GATE.idFromName(household(address))).take())) return no(429, "often", "送得太頻繁，請過一分鐘再試");
    // Last, as a token is good only once.
    const person = await human((said as { token?: unknown }).token, env.TURNSTILE_SECRET, address);
    if (person === "no") return no(403, "robot", "沒有通過機器人檢查，請再送出一次");
    if (person === "unsure") return no(503, "check", "機器人檢查暫時不能用，請稍後再試");
    await env.DB.prepare("INSERT INTO reports (id, point, type, received, body) VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING")
      .bind(report.id, report.point, report.type, today(), JSON.stringify(report)).run();
    return say({ id: report.id, status: "pending" }, 201);
  }
  if (id && request.method === "GET") {
    const row = await env.DB.prepare("SELECT status, (SELECT reason FROM reviews WHERE report = reports.id ORDER BY n DESC LIMIT 1) AS reason FROM reports WHERE id = ?")
      .bind(id).first<{ status: string; reason: string | null }>();
    return row ? say({ id, ...row }) : no(404, "report", "沒有這筆回報");
  }
  if (id && request.method === "DELETE") {
    const done = await env.DB.batch([
      env.DB.prepare("DELETE FROM reviews WHERE report IN (SELECT id FROM reports WHERE id = ? AND status IN ('pending', 'rejected'))").bind(id),
      env.DB.prepare("DELETE FROM reports WHERE id = ? AND status IN ('pending', 'rejected')").bind(id),
    ]);
    return done[1].meta.changes ? say({ id, status: "deleted" }) : no(409, "report", "沒有這筆回報，或已經核准");
  }
  return no(405, "method", "不能這樣用");
}

type Row = { id: string; point: string | null; status: string; received: string; body: string };

async function admin(request: Request, env: Env, url: URL): Promise<Response> {
  const here = env.LOCAL_ADMIN === "yes" && HERE.includes(url.hostname);
  if (!here && !(await allowed(request, env.ACCESS_TEAM, env.ACCESS_AUD))) return no(403, "access", "沒有權限");
  if (!url.pathname.startsWith("/admin/api/")) {
    const page = await env.ASSETS.fetch(request), answer = new Response(page.body, page);
    answer.headers.set("Content-Security-Policy", "default-src 'self'; img-src 'self' data: https://tile.openstreetmap.org; style-src 'self' 'unsafe-inline'; frame-src https://www.google.com https://maps.google.com; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");
    answer.headers.set("Cache-Control", "no-store");
    return answer;
  }
  const [, , , what, id, action] = url.pathname.split("/");

  if (request.method === "GET" && what === "reports" && !id) {
    const status = url.searchParams.get("status") ?? "pending";
    const { results } = await env.DB.prepare("SELECT reports.*, points.json AS now FROM reports LEFT JOIN points ON points.id = reports.point WHERE status = ? ORDER BY received, reports.rowid LIMIT 200").bind(status).all<Row & { now: string | null }>();
    const counts = await env.DB.prepare("SELECT status, count(*) AS n FROM reports GROUP BY status").all<{ status: string; n: number }>();
    return say({ reports: results.map(r => ({ ...JSON.parse(r.body), status: r.status, received: r.received, now: r.now && JSON.parse(r.now) })), counts: Object.fromEntries(counts.results.map(c => [c.status, c.n])) });
  }
  if (request.method === "GET" && what === "reports" && id && !action) {
    const row = await env.DB.prepare("SELECT * FROM reports WHERE id = ?").bind(id).first<Row>();
    if (!row) return no(404, "report", "沒有這筆回報");
    const report: Report = JSON.parse(row.body);
    const point = row.point ? await env.DB.prepare("SELECT json FROM points WHERE id = ?").bind(row.point).first<{ json: string }>() : null;
    const now = point && JSON.parse(point.json), lat = report.lat ?? now?.lat, lng = report.lng ?? now?.lng;
    const near = lat == null ? [] : (await env.DB.prepare("SELECT json FROM points WHERE lat BETWEEN ? AND ? AND lng BETWEEN ? AND ?")
      .bind(lat - 0.002, lat + 0.002, lng - 0.0022, lng + 0.0022).all<{ json: string }>()).results.map(p => JSON.parse(p.json)).filter(p => p.id !== row.point);
    const same = row.point ? (await env.DB.prepare("SELECT body, status, received FROM reports WHERE point = ? AND id <> ? ORDER BY received DESC LIMIT 20").bind(row.point, id).all<Row>()).results : [];
    const reviews = (await env.DB.prepare("SELECT action, changed, reason, at FROM reviews WHERE report = ? ORDER BY n").bind(id).all<{ action: string; changed: string | null; reason: string | null; at: string }>()).results;
    return say({
      report, status: row.status, received: row.received, point: now, near, reviews: reviews.map(v => ({ ...v, changed: v.changed && JSON.parse(v.changed) })),
      same: same.map(s => ({ ...JSON.parse(s.body), status: s.status, received: s.received })),
    });
  }
  if (request.method === "GET" && what === "export") {
    const { results } = await env.DB.prepare(
      "SELECT body, received, (SELECT changed FROM reviews WHERE report = reports.id AND action = 'approve' ORDER BY n DESC LIMIT 1) AS changed FROM reports WHERE status = 'approved' ORDER BY received, id",
    ).all<{ body: string; received: string; changed: string | null }>();
    return say({ reports: results.map(r => ({ ...JSON.parse(r.changed ?? r.body), received: r.received })) });
  }
  if (request.method === "POST" && what === "reports" && id && action) {
    // Another site must not be able to press the buttons of somebody who is signed in.
    if (request.headers.get("Origin") !== url.origin) return no(403, "origin", "只能從審核頁操作");
    const said = await read(request) as { changed?: object; reason?: string };
    const row = await env.DB.prepare("SELECT * FROM reports WHERE id = ?").bind(id).first<Row>();
    if (!row) return no(404, "report", "沒有這筆回報");
    const [from, to] = action === "approve" ? ["pending", "approved"] : action === "reject" ? ["pending", "rejected"] : action === "undo" ? [row.status === "approved" ? "approved" : "rejected", "pending"] : ["", ""];
    if (!to) return no(404, "address", "沒有這個網址");
    const reason = typeof said.reason === "string" ? said.reason.trim().slice(0, 200) : "";
    if (action === "reject" && !reason) return no(400, "reason", "要寫退回的原因");
    const old: Report = JSON.parse(row.body);
    const changed = action === "approve" && said.changed ? JSON.stringify(check({ ...old, ...said.changed, id, point: old.point, type: old.type, seen: old.seen }, Date.parse(row.received))) : null;
    // Both or neither, and only if nobody was faster.
    const done = await env.DB.batch([
      env.DB.prepare("INSERT INTO reviews (report, action, changed, reason, at) SELECT id, ?, ?, ?, ? FROM reports WHERE id = ? AND status = ?").bind(action, changed, reason || null, new Date().toISOString(), id, from),
      env.DB.prepare("UPDATE reports SET status = ? WHERE id = ? AND status = ?").bind(to, id, from),
    ]);
    return done[1].meta.changes ? say({ id, status: to }) : no(409, "status", "這筆已經處理過了");
  }
  return no(404, "address", "沒有這個網址");
}
