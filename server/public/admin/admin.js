import { TYPES, ITEMS, KINDS, WINDS, LANES, el, limits, heading, things, map, dot, way, wind } from "/words.js";

const $ = id => document.getElementById(id), STATES = { pending: "待審", approved: "已核准", rejected: "已退回", published: "已發布" }, ACTS = { approve: "核准", reject: "退回", undo: "復原" };
let state = "pending", rows = [], chosen = null, chart = null;

async function ask(path, body) {
  const answer = await fetch(`/admin/api/${path}`, body && { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) });
  const back = await answer.json();
  if (!answer.ok) throw new Error(back.message);
  return back;
}
const wrong = e => $("one").prepend(el("p", { class: "bad", role: "alert" }, e.message || "連不上，請重新整理。"));

async function list(next) {
  const back = await ask(`reports?status=${state}`);
  rows = back.reports;
  $("tabs").replaceChildren(...Object.entries(STATES).map(([key, word]) => el("button", { type: "button", "aria-current": key === state && "true", onclick: () => { state = key; list().catch(wrong); } }, `${word} ${back.counts[key] ?? 0}`)));
  chosen = rows[next ?? 0]?.id ?? rows.at(-1)?.id ?? null;
  $("desk").classList.remove("open");
  names();
  if (chosen) await show(); else { chart?.remove(); chart = null; $("one").replaceChildren(el("p", { class: "quiet" }, state === "pending" ? "沒有待審的回報。" : "這裡沒有回報。")); }
}
const names = () => $("list").replaceChildren(...rows.map(r => el("button", { type: "button", "aria-current": r.id === chosen && "true", onclick: () => { chosen = r.id; $("desk").classList.add("open"); names(); show().catch(wrong); } },
  el("b", {}, TYPES[r.type][0]), el("div", { class: "quiet" }, `${r.received} · ${r.app === "web" ? "網頁" : "App " + r.app}${r.point ? " · " + r.point : ""}`), r.note && el("div", {}, r.note.slice(0, 40)))));

async function show() {
  const { report: r, status, point, near, same, reviews, received } = await ask(`reports/${chosen}`);
  if (r.id !== chosen) return;
  const has = { lat: r.lat, to: r.to.length, limit: r.limit, items: r.items.length };
  const lines = [
    ["種類", point && `${KINDS[point.kind]?.[0]}（${things(point.items, 0)}）`, has.items ? things(r.items, 0) : null],
    ["速限", point && limits(point, 0), has.limit ? limits(r, 0) : null],
    ["方向", point && heading(point.dir?.to, point.dir?.way === "both", 0), has.to ? heading(r.to, false, 0) : null],
    ["位置", point && `${point.lat}, ${point.lng}`, has.lat ? `${r.lat}, ${r.lng}${point ? `（差 ${Math.round(L.latLng(point).distanceTo(r))} 公尺）` : ""}${r.at_pole ? "，人在桿子旁" : ""}${r.accuracy != null ? `，誤差約 ${r.accuracy} 公尺` : ""}` : null],
  ];
  const lat = r.lat ?? point?.lat, lng = r.lng ?? point?.lng, reason = el("input", { type: "text", maxlength: 200, placeholder: "退回的原因", "aria-label": "退回的原因" });
  const act = (action, body = {}) => async e => {
    e.target.disabled = true;
    try { const at = rows.findIndex(x => x.id === r.id); await ask(`reports/${r.id}/${action}`, body); await list(at); } catch (x) { e.target.disabled = false; wrong(x); }
  };
  const edit = el("details", { class: "card" }, el("summary", {}, "改過再核准"), form(r, changed => act("approve", { changed })));
  $("one").replaceChildren(...[
    el("button", { class: "plain back", type: "button", onclick: () => $("desk").classList.remove("open") }, "回到清單"),
    el("div", {}, el("h1", {}, TYPES[r.type][0]), el("p", {}, point?.address ?? "新的點"), el("p", { class: "quiet" }, `看到的日期 ${r.seen} · 收到 ${received} · ${r.point ?? "沒有編號"}`)),
    r.note && el("div", { class: "card" }, el("h3", {}, "備註"), el("p", {}, r.note)),
    el("table", {}, el("thead", {}, el("tr", {}, el("th", {}), point && el("th", {}, "現在的資料"), el("th", {}, "回報的內容"))), el("tbody", {}, lines.map(([name, old, now]) => el("tr", {}, el("th", {}, name), point && el("td", {}, old ?? ""), el("td", { class: now && now !== old && "other" }, now ?? "沒有提到"))))),
    lat != null && el("div", { class: "map", id: "map" }),
    lat != null && el("p", { class: "quiet" }, "橘色是回報的內容，紫色是現在的資料，灰色是附近的其他點。箭頭是車子開的方向。", el("a", { href: `https://www.openstreetmap.org/?mlat=${lat}&mlon=${lng}#map=19/${lat}/${lng}`, target: "_blank", rel: "noreferrer" }, "在 OpenStreetMap 打開")),
    near.length > 0 && el("div", {}, el("h3", {}, "附近的其他點，看看是不是重複"), near.map(p => el("p", {}, `${KINDS[p.kind]?.[0]} · ${p.address} · 速限 ${limits(p, 0)} · ${heading(p.dir?.to, p.dir?.way === "both", 0)} · ${Math.round(L.latLng(p).distanceTo([lat, lng]))} 公尺 · ${p.id}`))),
    same.length > 0 && el("div", {}, el("h3", {}, "同一點的其他回報"), same.map(s => el("p", {}, `${s.received} · ${TYPES[s.type][0]} · ${STATES[s.status]}${s.limit ? " · 速限 " + limits(s, 0) : ""}${s.to.length ? " · " + heading(s.to, false, 0) : ""}${s.note ? " · " + s.note : ""}`))),
    reviews.length > 0 && el("div", {}, el("h3", {}, "審核紀錄"), reviews.map(v => el("p", { class: "quiet" }, `${new Date(v.at).toLocaleString("zh-TW", { timeZone: "Asia/Taipei" })} ${ACTS[v.action]}${v.changed ? "（有修改）" : ""}${v.reason ? "：" + v.reason : ""}`))),
    status === "pending" ? [el("div", { class: "acts" }, el("button", { class: "main", type: "button", onclick: act("approve") }, "核准")), edit, el("div", { class: "acts" }, reason, el("button", { class: "plain", type: "button", onclick: e => act("reject", { reason: reason.value })(e) }, "退回"))]
      : status !== "published" && el("div", { class: "acts" }, el("button", { class: "plain", type: "button", onclick: act("undo") }, "復原成待審")),
  ].flat().filter(Boolean));
  chart?.remove(); chart = null;
  if (lat != null) {
    chart = map("map", lat, lng, 18);
    for (const p of near) dot(p.lat, p.lng, "#7a8784", 7).bindTooltip(p.address).addTo(chart);
    for (const d of point?.dir?.to ?? []) way(point.lat, point.lng, d, "#8430ce").addTo(chart);
    for (const d of r.to) way(lat, lng, d, "#d45e00").addTo(chart);
    if (point) dot(point.lat, point.lng, "#8430ce").bindTooltip("現在的資料").addTo(chart);
    if (r.lat != null) dot(r.lat, r.lng, "#d45e00").bindTooltip("回報的位置").addTo(chart);
  }
}

/** Only what this kind of report can say. */
function form(r, done) {
  const all = r.type === "missing", box = {}, field = (name, word, value) => el("label", {}, word, box[name] = el("input", { type: "text", inputmode: "decimal", value: value ?? "" }));
  const ticks = (name, words, now) => el("div", { class: "chips" }, Object.entries(words).map(([k, w]) => el("label", {}, el("input", { type: "checkbox", name, value: k, checked: now.includes(k) }), el("span", {}, w[0]))));
  const winds = Object.fromEntries(WINDS.map((w, i) => [i * 45, w]));
  // One that the app measured more exactly than the eight winds stays as it is.
  for (const d of r.to) if (!(d in winds)) winds[d] = [`畫的方向（${wind(d)[0]}，${d}°）`];
  const inside = el("div", {},
    (all || r.type === "position") && el("div", { class: "row" }, field("lat", "緯度", r.lat), field("lng", "經度", r.lng)),
    (all || r.type === "limit") && el("div", { class: "row" }, field("limit", "速限", r.limit), field("limit_slow", "慢車道速限", r.limit_slow), el("label", {}, "車道", box.lane = el("select", {}, el("option", { value: "" }, "都拍"), Object.entries(LANES).map(([k, w]) => el("option", { value: k, selected: r.lane === k }, w[0]))))),
    (all || r.type === "direction") && ticks("to", winds, r.to.map(String)), (all || r.type === "kind") && ticks("items", ITEMS, r.items));
  const read = () => {
    const changed = {};
    for (const [k, b] of Object.entries(box)) changed[k] = b.value.trim() === "" ? null : k === "lane" ? b.value : Number(b.value);
    for (const name of ["to", "items"]) if (inside.querySelector(`[name=${name}]`)) changed[name] = [...inside.querySelectorAll(`[name=${name}]:checked`)].map(b => name === "to" ? +b.value : b.value);
    return changed;
  };
  return el("div", {}, inside.childElementCount ? inside : el("p", { class: "quiet" }, "這種回報沒有可以改的內容。"), inside.childElementCount > 0 && el("p", {}, el("button", { class: "plain", type: "button", onclick: e => done(read())(e) }, "用改過的內容核准")));
}

list().catch(wrong);
