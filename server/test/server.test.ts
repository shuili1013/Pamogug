import assert from "node:assert/strict";
import { execFileSync, spawn, type ChildProcess } from "node:child_process";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { after, before, test } from "node:test";
import { today } from "../src/check.ts";

// The real Worker with a database of its own, once as on this computer and once as it is without a sign-in.
const root = join(import.meta.dirname, ".."), wrangler = join(root, "node_modules/wrangler/bin/wrangler.js"), kept = mkdtempSync(join(tmpdir(), "reports-"));
const at = "http://127.0.0.1:8798", shut = "http://127.0.0.1:8799", running: ChildProcess[] = [];
const run = (...args: string[]) => execFileSync(process.execPath, [wrangler, ...args, "--persist-to", kept], { cwd: root, stdio: "pipe", env: { ...process.env, CI: "1", WRANGLER_SEND_METRICS: "false" } });

before(async () => {
  run("d1", "migrations", "apply", "DB", "--local");
  run("d1", "execute", "DB", "--local", "--command", `INSERT INTO points VALUES ('tw-aaaa', 25, 121.5, '{"id":"tw-aaaa","lat":25,"lng":121.5,"limit":50}'), ('tw-bbbb', 25.0005, 121.5, '{"id":"tw-bbbb","lat":25.0005,"lng":121.5}'), ('tw-cccc', 25.1, 121.5, '{"id":"tw-cccc","lat":25.1,"lng":121.5}')`);
  for (const [port, admin] of [["8798", "yes"], ["8799", "no"]]) {
    running.push(spawn(process.execPath, [wrangler, "dev", "--port", port, "--inspector-port", `${+port + 100}`, "--persist-to", admin === "yes" ? kept : join(kept, "shut"), "--var", `LOCAL_ADMIN:${admin}`], { cwd: root, stdio: "ignore", env: { ...process.env, CI: "1", WRANGLER_SEND_METRICS: "false" } }));
  }
  for (const address of [at, shut]) for (let i = 0; ; i++) {
    try { await fetch(address); break; } catch (e) { if (i > 150) throw e; await new Promise(r => setTimeout(r, 200)); }
  }
});
after(async () => {
  for (const p of running) if (process.platform === "win32") execFileSync("taskkill", ["/pid", `${p.pid}`, "/t", "/f"], { stdio: "ignore" }); else p.kill();
  await new Promise(r => setTimeout(r, 500));
  try { rmSync(kept, { recursive: true, force: true }); } catch { /* Windows may still hold it. */ }
});

const report = (more: object = {}) => ({ id: crypto.randomUUID(), point: "tw-aaaa", type: "limit", limit: 60, limit_slow: 40, seen: today(), app: "3.0.0", ...more });
const send = (body: unknown) => fetch(`${at}/v1/reports`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) });
const act = (id: string, action: string, body: object = {}, origin = at) => fetch(`${at}/admin/api/reports/${id}/${action}`, { method: "POST", headers: { "Content-Type": "application/json", Origin: origin }, body: JSON.stringify(body) });
const get = async (path: string) => (await fetch(at + path)).json() as Promise<any>;

test("from sending to the export", async () => {
  const one = report();
  assert.equal((await send(one)).status, 201);
  assert.equal((await send(one)).status, 200, "sent again it is the same one");
  assert.equal((await get("/admin/api/reports")).reports.length, 1);
  const seen = await get(`/admin/api/reports/${one.id}`);
  assert.equal(seen.point.limit, 50); assert.deepEqual(seen.near.map((p: any) => p.id), ["tw-bbbb"]);
  assert.equal((await act(one.id, "approve", {}, "https://evil.example")).status, 403);
  assert.equal((await act(one.id, "approve", { changed: { limit: 55 } })).status, 200);
  assert.equal((await act(one.id, "approve")).status, 409, "only once");
  assert.equal((await get("/admin/api/export")).reports[0].limit, 55);
  assert.equal((await get(`/v1/reports/${one.id}`)).status, "approved");
  assert.equal((await fetch(`${at}/v1/reports/${one.id}`, { method: "DELETE" })).status, 409, "what was approved stays");
  assert.equal((await act(one.id, "undo")).status, 200);
  assert.deepEqual((await get("/admin/api/export")).reports, []);
  assert.equal((await act(one.id, "reject")).status, 400, "with a reason");
  assert.equal((await act(one.id, "reject", { reason: "看錯了" })).status, 200);
  assert.equal((await get(`/v1/reports/${one.id}`)).reason, "看錯了");
  assert.deepEqual((await get(`/admin/api/reports/${one.id}`)).reviews.map((r: any) => r.action), ["approve", "undo", "reject"]);
});

test("taking back, and what is refused", async () => {
  const one = report();
  assert.equal((await send(one)).status, 201);
  assert.equal((await fetch(`${at}/v1/reports/${one.id}`, { method: "DELETE" })).status, 200);
  assert.equal((await fetch(`${at}/v1/reports/${one.id}`)).status, 404);
  assert.equal((await send(report({ point: "tw-zzzz" }))).status, 400);
  assert.equal((await send(report({ note: "x".repeat(9000) }))).status, 400);
  assert.equal((await fetch(`${at}/v1/reports`)).status, 405);
});

test("without a sign-in nothing of the review page is given out", async () => {
  for (const path of ["/admin", "/admin/", "/admin/index.html", "/admin/admin.js", "/admin/api/reports", "/admin/api/export"]) assert.equal((await fetch(shut + path)).status, 403, path);
  assert.equal((await fetch(shut + "/")).status, 200);
});

test("too many in a minute are stopped", async () => {
  const answers = await Promise.all(Array.from({ length: 30 }, () => send({})));
  assert.ok(answers.some(a => a.status === 429)); assert.ok(answers.every(a => a.status === 429 || a.status === 400));
});

test("an address without encryption leads to the encrypted one", async () => {
  const { default: worker } = await import("../src/index.ts"), env = { ASSETS: { fetch: async () => new Response("page") } } as any;
  const away = await worker.fetch(new Request("http://reports.example/?point=tw-aaaa"), env);
  assert.equal(away.status, 308); assert.equal(away.headers.get("Location"), "https://reports.example/?point=tw-aaaa");
  for (const address of ["https://reports.example/", "http://127.0.0.1:8787/"]) assert.equal((await worker.fetch(new Request(address), env)).status, 200);
});
