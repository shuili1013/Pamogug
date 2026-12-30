// The map of the points. Made after the project's own tool (patch/tools/camera_points/template.html), for the site.
"use strict";
(() => {
const $ = id => document.getElementById(id), root = document.documentElement;
const zh = () => root.lang !== "en", T = (a, b) => zh() ? a : b;
const calm = matchMedia("(prefers-reduced-motion: reduce)"), narrow = matchMedia("(max-width: 799px)");
const raw = window.POINTS, SOURCES = raw.sources;
const KINDS = ["speed", "enforcement", "zone"];
const KIND = { speed: ["測速照相", "Speed camera"], enforcement: ["科技執法", "Technology enforcement"], zone: ["區間測速", "Average-speed zone"] };
const ITEM = { speed: ["測速", "speed"], average: ["區間平均速率", "average speed"], red: ["闖紅燈", "red light"], pedestrian: ["未停讓行人", "not yielding to pedestrians"], wrongway: ["逆向行駛", "wrong way"], lane: ["未依標線行駛", "lane markings"], turn: ["違規轉彎", "illegal turn"],
  ban: ["禁行車種", "banned vehicles"], box: ["未淨空路口", "blocking the junction"], sidewalk: ["占用人行道", "on the sidewalk"], belt: ["未繫安全帶", "seat belt"], junction: ["路口違規（未寫明項目）", "junction offences, not specified"] };
const HOW = { users: ["依網友回報", "as reported by users"], text: ["依來源文字", "from the source’s wording"], km_posts: ["由里程推算", "worked out from the kilometres"], destination: ["由「往某地」的位置推算", "worked out from the place it leads to"], local_list: ["依縣市警察局的資料", "from the county police data"], ends: ["由起點往終點的方位", "from start to end"] };
const STATUS = { official: ["官方資料", "official data"], pending: ["待確認", "to be confirmed"], confirmed: ["已確認", "confirmed"], reported: ["網友回報，不在官方名單", "reported by users, not in the official lists"], maybe_removed: ["可能已移除", "may have been removed"] };
const LEVEL = { surface: ["平面", "street level"], elevated: ["高架", "elevated"], unknown: ["不明", "unknown"] };
const PLACE = { approximate: ["大概位置，不是桿子的準確位置", "approximate, not exactly where the pole is"], minutes_and_seconds: ["公布的座標是度分秒寫法，已換算", "published in minutes and seconds, converted"], swapped: ["公布的經緯度寫反，已對調", "published with latitude and longitude swapped, corrected"], junction: ["路口的位置，不是相機的位置", "the junction, not the camera itself"], km_posts: ["由國道里程樁推算，不是相機的位置", "worked out from kilometre posts, not the camera itself"] };
const PROBLEM = {
  no_position: [["位置不明", "來源座標錯誤或缺漏，無法標示於地圖"], ["Position unknown", "The source’s coordinates are wrong or missing, so it cannot be shown on the map"]],
  county_mismatch: [["座標與所屬縣市不符", "超出縣市界線 100 公尺以上"], ["Coordinates do not match the county", "More than 100 m outside its border"]],
  km_mismatch: [["座標與里程不符", "和同一條路其他測速點比較"], ["Coordinates do not match the kilometre mark", "Compared with other speed cameras on the same road"]],
  shared_position: [["不同地點共用座標", "至少一筆座標可能有誤"], ["Different places share coordinates", "The coordinates of at least one record may be wrong"]],
  position_reported: [["座標已修正", "公布的座標不對，改用網友回報的大概位置"], ["Coordinates corrected", "The published ones were wrong, so the approximate position reported by users is used instead"]],
  position_corrected: [["座標已修正", "公布的座標不對，改用查證後的位置"], ["Coordinates corrected", "The published ones were wrong, so a verified position is used instead"]],
  sources_disagree: [["資料來源不一致", "速限、方向、位置或里程不同"], ["Sources disagree", "Different limit, direction, position or kilometre mark"]],
  maybe_same: [["可能重複", "可能是同一設備，因尚未確認而保留兩筆資料"], ["Possible duplicate", "Possibly the same device. Both records are kept because this is not confirmed"]],
  zone_length_odd: [["區間長度可疑", "里程和兩端距離不合"], ["Questionable zone length", "The kilometre marks and the distance between the ends do not match"]],
  zone_open: [["區間缺起點或終點", "資料沒有兩端的位置"], ["Zone without start or end", "The data does not give the positions of both ends"]],
  delisted: [["可能已移除", "縣市警察局較新的公告已經沒有"], ["May have been removed", "No longer in the county police’s newer notice"]],
  unconfirmed: [["待確認", "不在目前的官方名單"], ["To be confirmed", "Not in the current official lists"]],
  not_active: [["目前沒有在取締", "還沒開始，或暫停使用"], ["Not enforced at present", "Not begun yet, or suspended"]],
  remark: [["公告有其他說明", "詳細內容請看來源"], ["Further remarks in the notice", "See the source for details"]],
  no_heading: [["沒有方向", "來源未提供，或無法判斷"], ["No direction", "The source does not give it, or it cannot be determined"]],
  no_limit: [["沒有速限", "來源未提供測速路段速限"], ["No speed limit", "The source does not give the limit of the section where speed is measured"]],
};
const USERS = ["網友回報", "Reported by users"];
const COUNTY = { 基隆市: "Keelung", 臺北市: "Taipei", 新北市: "New Taipei", 桃園市: "Taoyuan", 新竹市: "Hsinchu City", 新竹縣: "Hsinchu County", 苗栗縣: "Miaoli", 臺中市: "Taichung", 彰化縣: "Changhua", 南投縣: "Nantou", 雲林縣: "Yunlin", 嘉義市: "Chiayi City", 嘉義縣: "Chiayi County", 臺南市: "Tainan", 高雄市: "Kaohsiung", 屏東縣: "Pingtung", 宜蘭縣: "Yilan", 花蓮縣: "Hualien", 臺東縣: "Taitung", 澎湖縣: "Penghu", 金門縣: "Kinmen", 連江縣: "Lienchiang", 國道: "Freeways" };
const say = pair => pair ? T(pair[0], pair[1]) : "";
const eight = [["北", "north"], ["東北", "northeast"], ["東", "east"], ["東南", "southeast"], ["南", "south"], ["西南", "southwest"], ["西", "west"], ["西北", "northwest"]];
const compass = degrees => say(eight[Math.round(degrees / 45) % 8]);
const number = n => n.toLocaleString("en-US");
const plain = s => s.replace(/臺/g, "台").toLowerCase();

const points = raw.points.map(p => ({
  id: p.i, kind: KINDS[p.k], items: p.t, lat: p.a ?? null, lng: p.o ?? null, position: p.ps, dir: { way: p.w || "unknown", to: p.d || [], how: p.h }, limit: p.l || null, slow: p.f || null, lane: p.la, off: p.e, reported: Boolean(p.m), road: p.r || "", level: p.v || "unknown",
  county: p.c, town: p.n || "", address: p.x, sources: p.s, updated: p.u, status: p.st || "official", problems: (p.p || []).map(q => ({ code: q[0], with: q[1] })), zone: p.z, active: p.ac, known: p.a != null,
}));
const byId = new Map(points.map(p => [p.id, p]));
for (const p of points) p.text = plain([p.id, p.address, p.county, COUNTY[p.county] || "", p.town, p.road, ...p.items.flatMap(i => ITEM[i] || []), ...KIND[p.kind], ...(p.reported ? USERS : [])].join(" "));

function make(tag, attributes, ...children) {
  const svg = ["svg", "path", "circle", "g"].includes(tag);
  const e = svg ? document.createElementNS("http://www.w3.org/2000/svg", tag) : document.createElement(tag);
  for (const [k, v] of Object.entries(attributes || {})) {
    if (k.startsWith("on")) e.addEventListener(k.slice(2), v); else if (v === true) e.setAttribute(k, ""); else if (v !== false && v != null) e.setAttribute(k, v);
  }
  e.append(...children.flat(Infinity).filter(c => c != null && c !== ""));
  return e;
}

// ---- the icons: the glyphs of the app, each on a ground of its own shape, 24 by 24 -------------------------

const SHAPE = { speed: "M12 0.6a11.4 11.4 0 1 0 0 22.8a11.4 11.4 0 1 0 0-22.8z", enforcement: "M5 1.2h14a3.8 3.8 0 0 1 3.8 3.8v14a3.8 3.8 0 0 1-3.8 3.8h-14a3.8 3.8 0 0 1-3.8-3.8v-14a3.8 3.8 0 0 1 3.8-3.8z",
  zone: "M6.6 1.4h10.8l6 10.6l-6 10.6h-10.8l-6-10.6z" };
const GLYPH = {
  speed: [["fill", "M5.9 8.2h1.1v-.6a.8.8 0 0 1 .8-.8h3a.8.8 0 0 1 .8.8v.6h1.1a1.5 1.5 0 0 1 1.5 1.5v5.4a1.5 1.5 0 0 1-1.5 1.5h-6.8a1.5 1.5 0 0 1-1.5-1.5v-5.4a1.5 1.5 0 0 1 1.5-1.5zM9.3 9.8a2.6 2.6 0 1 0 0 5.2a2.6 2.6 0 1 0 0-5.2z"],
    ["fill", "M9.3 11.1a1.3 1.3 0 1 0 0 2.6a1.3 1.3 0 1 0 0-2.6z"], ["1.5", "M16 10.6a2.7 2.7 0 0 1 0 3.6"], ["1.5", "M18.1 8.7a5.5 5.5 0 0 1 0 7.4"]],
  enforcement: [["fill", "M4.4 10.2l11.7-4.3a1 1 0 0 1 1.3.6l1 2.8l-12.5 4.5a1 1 0 0 1-1.3-.6l-.8-2a.8.8 0 0 1 .6-1zM7.7 9.9a1.15 1.15 0 1 0 .02 0z"],
    ["1.7", "M12.6 12l1.2 3.9h4.8"], ["1.7", "M18.9 13.4v5"]],
  zone: [["1.6", "M12 5.2a4.4 4.4 0 1 0 0 8.8a4.4 4.4 0 1 0 0-8.8z"], ["1.6", "M12 7.2v2.5l1.8 1.1"], ["1.6", "M6.4 17.6h11.2M5.9 15.9v3.4M18.1 15.9v3.4"]],
};
const style = name => getComputedStyle($("main")).getPropertyValue("--" + name).trim();
const ink = kind => kind === "zone" ? "var(--zone-ink)" : "#fff";
const icon = (kind, size = 24) => make("svg", { width: size, height: size, viewBox: "0 0 24 24", "aria-hidden": "true" },
  make("path", { d: SHAPE[kind], fill: `var(--${kind})` }), ...GLYPH[kind].map(([w, d]) => w === "fill"
    ? make("path", { d, fill: ink(kind), "fill-rule": "evenodd" })
    : make("path", { d, fill: "none", stroke: ink(kind), "stroke-width": w, "stroke-linecap": "round", "stroke-linejoin": "round" })));

let sprites = {}, colours = {};
function prepare() {
  const ratio = devicePixelRatio || 1;
  colours = { speed: style("speed"), enforcement: style("enforcement"), zone: style("zone"), inkzone: style("zone-ink"), ring: style("route") };
  sprites = {};
  for (const kind of KINDS) for (const size of [8, 13, 26]) {
    const pad = 2, c = document.createElement("canvas"), g = c.getContext("2d");
    c.width = c.height = Math.ceil((size + 2 * pad) * ratio);
    g.scale(ratio, ratio); g.translate(pad, pad); g.scale(size / 24, size / 24);
    const shape = new Path2D(SHAPE[kind]);
    g.lineJoin = "round"; g.lineWidth = (size > 8 ? 3 : 2) * 24 / size; g.strokeStyle = "#fff"; g.stroke(shape);
    g.fillStyle = colours[kind]; g.fill(shape);
    if (size === 26) for (const [w, d] of GLYPH[kind]) {
      g.fillStyle = g.strokeStyle = kind === "zone" ? colours.inkzone : "#fff"; g.lineCap = "round";
      if (w === "fill") g.fill(new Path2D(d), "evenodd"); else { g.lineWidth = +w; g.stroke(new Path2D(d)); }
    }
    sprites[kind + size] = { image: c, size: size + 2 * pad };
  }
}

// ---- the map --------------------------------------------------------------------------------------------------

const map = L.map("map", { minZoom: 7, maxZoom: 19, maxBoundsViscosity: 0.6, zoomControl: false }).setView([23.8, 120.9], 8);
/** Whole steps leave Taiwan small on a large screen. There the map also reaches further than Taiwan, and must be allowed to. */
function frame() { map.options.zoomSnap = narrow.matches ? 1 : 0.5; map.setMaxBounds(narrow.matches ? [[20.5, 116.5], [27.2, 124]] : [[14, 103], [33, 139]]); }
frame();
/** What lies on the map at its sides, on a wide screen: what one is to see comes between. */
function sides() {
  const all = $("stage").getBoundingClientRect(), edge = all.right - $("lang").getBoundingClientRect().right;
  return { left: $("panel").getBoundingClientRect().right - all.left + 24, right: $("card").hidden ? Math.max(24, edge) : all.width - $("card").offsetLeft + 24 };
}
L.control.scale({ imperial: false, position: "bottomright" }).addTo(map);
const zoomer = L.control.zoom({ position: "bottomright" }).addTo(map);
map.attributionControl.setPrefix(false);

let loaded = 0, failed = 0;
/* The tiles of OpenStreetMap, within https://operations.osmfoundation.org/policies/tiles/: only what is looked at, kept by the
   browser as long as the server says, and never without telling who asks. A page from a website tells it with its Referer. One
   opened from a disk has none, and names itself in X-Requested-With, as https://wiki.openstreetmap.org/wiki/Referer says. */
const Named = L.TileLayer.extend({
  createTile(coords, done) {
    const tile = document.createElement("img");
    tile.alt = "";
    fetch(this.getTileUrl(coords), { headers: { "X-Requested-With": "Pamogug" } }).then(r => { if (!r.ok) throw new Error(r.status); return r.blob(); }).then(b => {
      const url = URL.createObjectURL(b);
      tile.onload = () => { URL.revokeObjectURL(url); done(null, tile); };
      tile.src = url;
    }).catch(e => done(e, tile));
    return tile;
  },
});
new (location.protocol === "file:" ? Named : L.TileLayer)("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
  maxZoom: 19, minZoom: 7, keepBuffer: 1, updateWhenZooming: false, referrerPolicy: "strict-origin-when-cross-origin",
  attribution: '© <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap contributors</a>',
}).on("tileload", () => { loaded++; $("offline").hidden = true; }).on("tileerror", () => { failed++; $("offline").hidden = loaded > 0 || failed < 3; }).addTo(map);

let shown = [], chosen = null, wave = null;
const sizeAt = zoom => zoom < 11 ? 8 : zoom < 14 ? 13 : 26;
/** Every point on one canvas, as the renderers of Leaflet do it. */
const Points = L.Renderer.extend({
  options: { padding: 0.25 },
  _initContainer() { this._container = document.createElement("canvas"); this._container.style.pointerEvents = "none"; },
  _destroyContainer() { this._container.remove(); this._container = null; },
  _updatePaths() {},
  _update() {
    if (this._map._animatingZoom && this._bounds) return;
    L.Renderer.prototype._update.call(this);
    const b = this._bounds, size = b.getSize(), c = this._container, ratio = devicePixelRatio || 1, w = Math.round(size.x * ratio), h = Math.round(size.y * ratio);
    L.DomUtil.setPosition(c, b.min);
    if (c.width !== w || c.height !== h) { c.width = w; c.height = h; c.style.width = size.x + "px"; c.style.height = size.y + "px"; }
    const g = c.getContext("2d");
    g.setTransform(ratio, 0, 0, ratio, 0, 0); g.clearRect(0, 0, size.x, size.y); g.translate(-b.min.x, -b.min.y);
    draw(g, b);
  },
});
const at = (lat, lng) => map.latLngToLayerPoint([lat, lng]);
/** The two directions of a stretch side by side, each on the right as people drive. */
function aside(a, b, by) {
  const d = Math.hypot(b.x - a.x, b.y - a.y) || 1, x = -(b.y - a.y) / d * by, y = (b.x - a.x) / d * by;
  return [L.point(a.x + x, a.y + y), L.point(b.x + x, b.y + y)];
}
function arrow(g, x, y, angle, size, colour) {
  g.save(); g.translate(x, y); g.rotate(angle);
  g.beginPath(); g.moveTo(0, -size); g.lineTo(size * 0.8, size * 0.7); g.lineTo(0, size * 0.3); g.lineTo(-size * 0.8, size * 0.7); g.closePath();
  g.lineJoin = "round"; g.lineWidth = 3; g.strokeStyle = "#fff"; g.stroke(); g.fillStyle = colour; g.fill(); g.restore();
}
function draw(g, view) {
  const zoom = map.getZoom(), size = sizeAt(zoom), order = { enforcement: 0, speed: 1, zone: 2 }, seen = [];
  // As they light up: from the top of what is seen to its bottom.
  const box = map.getSize(), high = map.containerPointToLayerPoint([0, 0]).y, front = wave === null ? 9 : wave * 1.35, grown = y => { const k = Math.min(1, (front - (y - high) / box.y) / 0.3); return k <= 0 ? 0 : k >= 1 ? 1 : k + 0.9 * Math.sin(k * Math.PI); };
  for (const p of shown) {
    if (!p.known) continue;
    p.spot = at(p.lat, p.lng);
    if (view.contains(p.spot)) seen.push(p);
  }
  for (const p of shown) {
    p.line = null;
    if (!p.zone || !p.zone.start || !p.zone.end) continue;
    const [a, b] = aside(at(...p.zone.start), at(...p.zone.end), 5);
    if (Math.max(a.x, b.x) < view.min.x || Math.min(a.x, b.x) > view.max.x || Math.max(a.y, b.y) < view.min.y || Math.min(a.y, b.y) > view.max.y) continue;
    p.line = [a, b];
    if (grown(a.y) < 1) continue;
    for (const [colour, width] of [["#fff", p === chosen ? 10 : 6], [colours.zone, p === chosen ? 6 : 2.5]]) {
      g.beginPath(); g.moveTo(a.x, a.y); g.lineTo(b.x, b.y);
      g.setLineDash(colour === "#fff" ? [] : [7, 5]); g.lineWidth = width; g.strokeStyle = colour; g.globalAlpha = colour === "#fff" ? .75 : 1; g.stroke();
    }
    g.setLineDash([]); g.globalAlpha = 1;
    if (zoom >= 11 && Math.hypot(b.x - a.x, b.y - a.y) > 60) arrow(g, a.x * .4 + b.x * .6, a.y * .4 + b.y * .6, Math.atan2(b.x - a.x, a.y - b.y), p === chosen ? 10 : 7, colours.zone);
    if (zoom < 11) continue;
    g.beginPath(); g.arc(b.x, b.y, 4, 0, 7); g.fillStyle = "#fff"; g.fill(); g.lineWidth = 2.5; g.strokeStyle = colours.zone; g.stroke();
  }
  // From afar neither of the two kinds may hide the other.
  seen.sort((a, b) => zoom < 11 ? (a.kind === "zone") - (b.kind === "zone") : order[a.kind] - order[b.kind]);
  if (size === 26) for (const p of seen) for (const to of p.dir.to) {
    if (grown(p.spot.y) < 1) continue;
    const r = to * Math.PI / 180, out = p === chosen ? 29 : 22;
    arrow(g, p.spot.x + Math.sin(r) * out, p.spot.y - Math.cos(r) * out, r, 5.5, colours[p.kind]);
  }
  for (const p of seen) {
    const s = sprites[p.kind + size], full = s.size * grown(p.spot.y);
    if (!full) continue;
    if (p.status === "pending" || p.status === "maybe_removed") g.globalAlpha = .5;
    g.drawImage(s.image, p.spot.x - full / 2, p.spot.y - full / 2, full, full);
    g.globalAlpha = 1;
  }
  if (chosen && chosen.known) {
    const spot = at(chosen.lat, chosen.lng);
    g.beginPath(); g.arc(spot.x, spot.y, size / 2 + 6, 0, 7); g.lineWidth = 6; g.strokeStyle = "#fff"; g.stroke(); g.lineWidth = 3; g.strokeStyle = colours.ring; g.stroke();
  }
}
const layer = new Points();
const redraw = () => { if (layer._map) layer._update(); };
let turn = 0;
function light(ms = 900) {
  if (calm.matches || document.hidden) { wave = null; redraw(); return; }
  const mine = ++turn, begun = performance.now();
  wave = 0;
  requestAnimationFrame(function go(t) {
    if (mine !== turn) return;
    wave = Math.max(0, (t - begun) / ms);
    if (wave >= 1) wave = null;
    redraw();
    if (wave !== null) requestAnimationFrame(go);
  });
}

const beat = L.marker([0, 0], { interactive: false, keyboard: false });
function pulse() {
  beat.remove();
  if (chosen && chosen.known) beat.setLatLng([chosen.lat, chosen.lng]).setIcon(L.divIcon({ className: "beat-at", html: '<div class="beat"></div>', iconSize: [76, 76] })).addTo(map);
}

function toLine(q, line) { return L.LineUtil.pointToSegmentDistance(q, line[0], line[1]); }
map.on("click", e => {
  const q = e.layerPoint, reach = Math.max(12, sizeAt(map.getZoom()) / 2 + 4);
  let hit = shown.filter(p => p.known && p.spot && p.spot.distanceTo(q) <= reach).sort((a, b) => a.spot.distanceTo(q) - b.spot.distanceTo(q));
  if (!hit.length) {
    hit = shown.filter(p => p.line && toLine(q, p.line) <= 9).sort((a, b) => toLine(q, a.line) - toLine(q, b.line));
    if (hit.length) hit = hit.filter(p => toLine(q, p.line) <= toLine(q, hit[0].line) + 3);
  }
  if (!hit.length) return choose(null);
  if (hit.length > 12 && map.getZoom() < 15) return map.flyTo(e.latlng, Math.min(16, map.getZoom() + 3), { duration: .5, animate: !calm.matches });
  hit.length === 1 ? choose(hit[0]) : several(hit);
  // Not under the card that has just opened.
  if (!narrow.matches) { const { left, right } = sides(); map.panInside(e.latlng, { paddingTopLeft: [left, 40], paddingBottomRight: [right, 40], animate: !calm.matches }); }
});
map.on("mousemove", e => {
  const near = shown.some(p => p.known && p.spot && p.spot.distanceTo(e.layerPoint) <= 12 || p.line && toLine(e.layerPoint, p.line) <= 9);
  map.getContainer().style.cursor = near ? "pointer" : "";
});

// ---- the card --------------------------------------------------------------------------------------------------

const county = c => zh() ? c : COUNTY[c] || c;
const title = p => p.kind === "enforcement" && p.items.length === 1 && ITEM[p.items[0]] ? T("科技執法 ", "Technology enforcement: ") + say(ITEM[p.items[0]]) : say(KIND[p.kind]);
const where = p => (p.county && !plain(p.address).startsWith(plain(p.county)) ? p.county + " " : "") + p.address;
const link = (url, text) => /^https:\/\//.test(url || "") ? make("a", { href: url, target: "_blank", rel: "noopener" }, text) : text;
const close = () => make("button", { id: "close", type: "button", "aria-label": T("關閉", "Close"), onclick: () => choose(null) }, "×");
const tag = p => p.reported ? make("span", { class: "tag" }, say(USERS)) : null;
const limits = p => p.slow ? T(`${p.limit}／慢車道 ${p.slow} km/h`, `${p.limit} / slow lane ${p.slow} km/h`) : `${p.limit} km/h`;
const row = p => make("li", null, make("button", { type: "button", onclick: () => goTo(p) }, icon(p.kind), make("span", null, make("span", { lang: "zh-Hant", class: "name" }, where(p)),
  make("small", null, [title(p), p.limit ? limits(p) : null, directionText(p.dir)].filter(Boolean).join(" · ")), tag(p))));

function directionText(d) {
  if (d.way === "both") return d.to.length === 2 && d.to[0] % 180 === 0 ? T("南北雙向", "both ways, north and south") : d.to.length === 2 && d.to[0] % 180 === 90 ? T("東西雙向", "both ways, east and west") : T("雙向", "both ways");
  if (d.way === "one") return d.to.length ? T("往", "to the ") + compass(d.to[0]) : T("單向，方向未確認", "one way, unknown which");
  return T("方向不明", "direction unknown");
}
function dial(d) {
  const g = make("svg", { width: 46, height: 46, viewBox: "-23 -23 46 46", "aria-hidden": "true" }, make("circle", { r: 21.5, fill: "var(--raised)", stroke: "var(--rule)" }));
  for (const to of d.to) g.append(make("g", { transform: `rotate(${to})` },
    make("path", { d: "M0 0L-10.5 -18.2A21 21 0 0 1 10.5 -18.2Z", fill: "var(--route)", opacity: .25 }), make("path", { d: `M0 ${d.to.length > 1 ? 0 : 12}V-10`, stroke: "var(--route)", "stroke-width": 2.6 }), make("path", { d: "M0 -18L5.5 -8H-5.5Z", fill: "var(--route)" })));
  return g;
}
/** How much of the map lies under a sheet, on a phone: the credit of the map stays above it. */
function cover() {
  // The room that the bar keeps free for a scroll bar, for the card that ends below its last button.
  const bar = document.querySelector(".bar");
  $("stage").style.setProperty("--gutter", bar.offsetWidth - bar.clientWidth + "px");
  const sheet = !narrow.matches ? null : document.body.classList.contains("open") ? $("body") : $("card").hidden ? null : $("card");
  $("stage").style.setProperty("--covered", (sheet ? sheet.offsetHeight : 0) + "px");
}
function appear(...content) {
  const card = $("card");
  card.hidden = false; card.replaceChildren(...content); card.scrollTop = 0;
  card.style.animation = "none"; void card.offsetWidth; card.style.animation = "";
  document.body.classList.remove("open"); mark(); cover();
}
let group = null;
function several(list) {
  chosen = null; group = list; redraw(); pulse();
  appear(make("header", null, make("h2", null, T(`此處有 ${list.length} 筆執法資料`, `${list.length} enforcement records here`)), close()), make("ul", { class: "list", style: "margin-top:6px" }, list.slice(0, 40).map(row)));
}
let records = null;
function rows(p, into) {
  const names = { Address: ["地址", "Address"], direct: ["拍攝方向", "Direction"], heading: ["方向角度", "Bearing"], limit: ["速限", "Limit"], limit_slow: ["慢車道速限", "Slow lane limit"], DeptNm: ["管轄警局", "Police"], BranchNm: ["管轄分局", "Precinct"], items: ["取締項目", "Offences"], Longitude: ["經度", "Longitude"], Latitude: ["緯度", "Latitude"] };
  const lists = { community: USERS, npa: ["警政署", "National Police Agency"], earlier: ["警政署（查詢網頁的匯出檔）", "National Police Agency (export of its search page)"], county: ["縣市警察局", "County police"], local: ["縣市警察局（整理後）", "County police (tidied)"] };
  records ??= new Promise((ok, no) => { const s = make("script", { src: "data/records.js?v=68432c63", onload: () => ok(window.RECORDS), onerror: no }); document.head.append(s); });
  records.then(all => into.replaceChildren(...(all[p.id] || []).map(([list, r]) => make("div", null, make("b", null, say(lists[list] || lists.local)),
    make("dl", null, Object.entries(names).filter(([k]) => r[k] !== undefined).map(([k, n]) => [make("dt", null, say(n)), make("dd", { lang: "zh-Hant", class: "name" }, r[k] || T("（空白）", "(empty)"))]))))),
  () => { records = null; into.textContent = T("暫時無法載入資料", "The data cannot be loaded right now"); });
}
function choose(p) {
  chosen = p; group = null; redraw(); pulse();
  history.replaceState(null, "", p ? "#" + p.id : location.pathname + location.search);
  if (!p) { $("card").hidden = true; return cover(); }
  const list = make("dl"), add = (name, ...value) => list.append(make("dt", null, name), make("dd", null, ...value)), z = p.zone, fixed = x => x.map(v => v.toFixed(5)).join(", ");
  if (p.kind !== "speed") add(T("取締項目", "Offences"), p.items.map(i => ITEM[i] ? say(ITEM[i]) : i).join(T("、", ", ")));
  add(T("速限", "Limit"), p.limit ? limits(p) : T("不明", "unknown"), p.lane ? make("small", null, p.lane === "fast" ? T("只拍快車道", "watches the fast lane only") : T("只拍慢車道", "watches the slow lane only")) : null);
  add(T("方向", "Direction"), make("div", { class: "way" }, p.dir.to.length ? dial(p.dir) : null, make("span", null, directionText(p.dir) + (zh() && p.dir.way === "one" && p.dir.to.length ? "的車流" : ""), HOW[p.dir.how] ? make("small", null, say(HOW[p.dir.how])) : null)));
  if (z) {
    add(T("長度", "Length"), z.length ? z.length >= 1000 ? (z.length / 1000).toFixed(2).replace(/0$/, "") + T(" 公里", " km") : Math.round(z.length) + T(" 公尺", " m") : T("不明", "unknown"), z.length ? make("small", null, z.length_how === "official" ? T("警察局公布的偵測距離", "as published by the police") : T("由起訖里程相減", "from its kilometres")) : null);
    if (z.km) add(T("里程", "Kilometres"), T(`${z.km[0]}K 至 ${z.km[1]}K`, `${z.km[0]} to ${z.km[1]}`));
    add(T("起點", "Start"), z.start ? fixed(z.start) : T("位置不明", "unknown"));
    add(T("終點", "End"), z.end ? fixed(z.end) : T("位置不明", "unknown"));
    add(T("路線", "Line"), z.start && z.end ? T("地圖上的虛線只是起點到終點的直線，不是實際道路", "The dashed line only joins start and end, it is not the road") : T("缺少起訖點座標，暫無法繪製", "Cannot be drawn for now, because the coordinates of the start or end are missing"));
  }
  add(T("地址", "Address"), make("span", { lang: "zh-Hant", class: "name" }, where(p), p.town && !p.address.includes(p.town) ? make("small", null, p.town) : null));
  if (p.road) add(T("道路", "Road"), make("span", { lang: "zh-Hant", class: "name" }, p.road));
  add(T("平面或高架", "Level"), say(LEVEL[p.level]) || T("不明", "unknown"));
  if (p.known) add(T("座標", "Position"), `${p.lat.toFixed(6)}, ${p.lng.toFixed(6)}`, PLACE[p.position] ? make("small", null, say(PLACE[p.position]) + (p.off ? T(`，可能差 ${p.off} 公尺左右`, `; it may be some ${p.off} m off`) : "")) : null, make("small", null, link(`https://www.google.com/maps/search/?api=1&query=${p.lat},${p.lng}`, T("在 Google 地圖中開啟", "Open in Google Maps"))));
  add(T("來源", "Source"), make("ul", { lang: "zh-Hant", class: "name" }, p.sources.map(i => { const s = SOURCES[i]; if (s.users) return make("li", null, make("span", { lang: zh() ? "zh-Hant" : "en" }, say(USERS)), make("small", { lang: zh() ? "zh-Hant" : "en" }, T("回報日期 ", "reported ") + p.updated));
    return make("li", null, link(s.url, `${s.agency} ${s.title}`), make("small", { lang: zh() ? "zh-Hant" : "en" }, s.updated ? T("更新 ", "updated ") + s.updated : T(`下載 ${s.fetched}（來源檔沒有附更新日期）`, `fetched ${s.fetched} (the file has no date)`))); })));
  add(T("更新日期", "Updated"), p.updated || T("不明", "unknown"));
  add(T("狀態", "Status"), say(STATUS[p.reported ? "reported" : p.status]) || T("不明", "unknown"), p.active ? make("small", null, p.active.suspended ? T("暫停使用", "suspended") : p.active.from ? T(`${p.active.from} 起才取締`, `enforced from ${p.active.from}`) : "") : null);
  add(T("編號", "Number"), p.id);
  const doubts = p.problems.filter(q => PROBLEM[q.code]).map(q => { const [name, about] = say(PROBLEM[q.code]); return make("div", { class: "warn" }, make("b", null, name), about, byId.has(q.with) ? [" ", make("button", { type: "button", onclick: () => goTo(byId.get(q.with)) }, T("看另一筆", "See the other one"))] : null); });
  const inside = make("div"), source = make("details", { ontoggle: e => { if (e.currentTarget.open) rows(p, inside); } }, make("summary", null, T("查看原始資料", "View the original data")), inside);
  appear(make("header", null, icon(p.kind, 32), make("h2", null, title(p), p.limit ? [p.slow ? null : " ", make("span", { class: p.slow ? "limit lanes" : "limit" }, limits(p))] : null, tag(p)), close()), ...doubts, list, source, p.known ? make("a", { class: "report", href: reportOf(p) }, T("回報這一支有問題", "Report a problem with this point")) : "");
}
// The form is in the language of this page.
const reportOf = p => "/report/?" + new URLSearchParams({ ...p && { point: p.id }, lang: zh() ? "zh" : "en" });
$("missing").addEventListener("click", e => { e.currentTarget.href = reportOf(); });
function goTo(p) {
  if (!shown.includes(p)) reset();
  choose(p);
  if (p.known) {
    const { left, right } = narrow.matches ? { left: 40, right: 40 } : sides(), z = p.zone, phone = narrow.matches, move = calm.matches ? { animate: false } : { duration: .9 };
    if (z && z.start && z.end) map.flyToBounds([z.start, z.end], { maxZoom: 16, paddingTopLeft: [left, 40], paddingBottomRight: [right, phone ? innerHeight * .45 : 40], ...move });
    else {
      const zoom = Math.max(16, map.getZoom());
      map.flyTo(map.unproject(map.project([p.lat, p.lng], zoom).add([(right - left) / 2, phone ? innerHeight * .2 : 0]), zoom), zoom, move);
    }
  }
}

// ---- filters ----------------------------------------------------------------------------------------------------

const state = { kinds: new Set(KINDS), county: "", item: "", source: "", query: "", problem: "", limit: 60 };
let tab = "filter";
function matches(p, but) {
  return (but === "kinds" || state.kinds.has(p.kind)) && (!state.county || p.county === state.county) && (!state.item || p.items.includes(state.item))
    && (!state.source || p.sources.includes(+state.source)) && state.query.split(/\s+/).every(w => p.text.includes(w))
    && (but === "problem" || !state.problem || p.problems.some(q => q.code === state.problem));
}
function refresh(lit = true) {
  shown = points.filter(p => matches(p));
  const kinds = points.filter(p => matches(p, "kinds"));
  const focus = document.activeElement?.dataset?.kind;
  $("kinds").replaceChildren(...KINDS.map(k => make("button", { type: "button", "data-kind": k, "aria-pressed": String(state.kinds.has(k)), onclick: () => { state.kinds.has(k) ? state.kinds.delete(k) : state.kinds.add(k); refresh(); } },
    icon(k), make("span", null, say(KIND[k])), make("span", { class: "number" }, number(kinds.filter(p => p.kind === k).length)))));
  if (focus) $("kinds").querySelector(`[data-kind="${focus}"]`).focus();
  const open = points.filter(p => matches(p, "problem"));
  $("codes").replaceChildren(...Object.entries(PROBLEM).map(([code, texts]) => [code, say(texts), open.filter(p => p.problems.some(q => q.code === code)).length]).filter(([code, , n]) => n || state.problem === code)
    .map(([code, [name, about], n]) => make("button", { type: "button", "aria-pressed": String(state.problem === code), onclick: () => { state.problem = state.problem === code ? "" : code; state.limit = 60; refresh(); fit(); } },
      make("span", null, name, make("small", null, about)), make("span", { class: "number" }, number(n)))));
  const list = () => [make("h2", null, T(`${number(shown.length)} 筆`, shown.length === 1 ? '1 entry' : `${number(shown.length)} entries`)), make("ul", { class: "list" }, shown.slice(0, state.limit).map(row)),
    shown.length > state.limit ? make("button", { type: "button", class: "more", onclick: () => { state.limit += 100; refresh(false); } }, T("載入更多（100 筆）", "Load 100 more")) : null].filter(Boolean);
  const narrowed = state.county || state.item || state.source || state.query || state.problem || state.kinds.size < 3;
  document.body.classList.toggle("finding", Boolean(state.query));
  $("results").replaceChildren(...(state.query || state.county || state.item || state.source ? list() : []));
  const pressed = $("codes").querySelector("[aria-pressed=true]");
  if (pressed) pressed.after(make("div", { style: "padding: 0 0 18px 14px" }, list()));
  $("count").firstElementChild.textContent = T(`顯示 ${number(shown.length)} / ${number(points.length)} 筆`, `${number(shown.length)} of ${number(points.length)} shown`);
  $("reset").hidden = !narrowed;
  if (chosen && !shown.includes(chosen)) choose(null);
  if (lit) light(); else redraw();
}
function reset() {
  Object.assign(state, { kinds: new Set(KINDS), county: "", item: "", source: "", query: "", problem: "", limit: 60 });
  for (const id of ["county", "item", "source", "search"]) $(id).value = "";
  refresh();
}
function fit() {
  const all = shown.filter(p => p.known).map(p => [p.lat, p.lng]);
  const { left, right } = narrow.matches ? { left: 40, right: 40 } : sides();
  if (all.length) map.flyToBounds(all, { maxZoom: 15, duration: .8, animate: !calm.matches, paddingTopLeft: [left, 40], paddingBottomRight: [right, narrow.matches && document.body.classList.contains("open") ? $("body").offsetHeight + 20 : 40] });
}
function mark() {
  for (const b of $("tabs").children) b.setAttribute("aria-selected", String(b.dataset.tab === tab && (!narrow.matches || document.body.classList.contains("open"))));
  for (const id of ["filter", "problems", "about"]) $(id).hidden = id !== tab;
}
for (const b of $("tabs").children) b.addEventListener("click", () => {
  const same = tab === b.dataset.tab; tab = b.dataset.tab;
  document.body.classList.toggle("open", !(same && document.body.classList.contains("open")));
  $("body").scrollTop = 0; mark(); cover();
});
const count = of => { const m = new Map(); for (const p of points) for (const k of of(p)) m.set(k, (m.get(k) || 0) + 1); return m; };
const NORTH = Object.keys(COUNTY), counties = count(p => [p.county]), items = count(p => p.items), sources = count(p => p.sources);
const options = (id, all, entries) => { $(id).replaceChildren(make("option", { value: "" }, all), ...entries); $(id).value = state[id]; };
for (const id of ["county", "item", "source"]) $(id).addEventListener("change", () => { state[id] = $(id).value; state.limit = 60; refresh(); if (state[id]) fit(); });
let typing;
$("search").addEventListener("input", () => { clearTimeout(typing); typing = setTimeout(() => {
  state.query = plain($("search").value.trim()); state.limit = 60; refresh();
  if (state.query) { tab = "filter"; document.body.classList.add("open"); $("body").scrollTop = 0; mark(); fit(); }
  cover();
}, 250); });
$("reset").addEventListener("click", reset);

// ---- all that is written, in the language of the page -------------------------------------------------------------

function speak() {
  const brackets = (name, n) => T(`${name}（${number(n)}）`, `${name} (${number(n)})`);
  options("county", T("全部縣市", "All counties and cities"), [...counties].sort((a, b) => NORTH.indexOf(a[0]) - NORTH.indexOf(b[0])).map(([c, n]) => make("option", { value: c }, brackets(county(c), n))));
  options("item", T("全部項目", "All offences"), Object.keys(ITEM).filter(i => items.has(i)).map(i => make("option", { value: i }, brackets(say(ITEM[i]), items.get(i)))));
  const agencies = new Map();
  SOURCES.forEach((s, i) => agencies.set(s.agency, [...agencies.get(s.agency) || [], i]));
  options("source", T("全部來源", "All sources"), [...agencies].map(([agency, ids]) => make("optgroup", { label: SOURCES[ids[0]].users ? say(USERS) : agency }, ids.map(i => make("option", { value: i }, brackets(SOURCES[i].users ? T("新的執法點，或對官方資料的更正", "New points, or corrections to the official data") : SOURCES[i].title, sources.get(i) || 0))))));
  $("search").placeholder = T("搜尋地址、路名、縣市或編號", "Search address, road, county or number");
  zoomer._zoomInButton.title = T("放大", "Zoom in"); zoomer._zoomOutButton.title = T("縮小", "Zoom out");
  for (const b of [zoomer._zoomInButton, zoomer._zoomOutButton]) b.setAttribute("aria-label", b.title);
  const mixed = points.filter(p => p.kind === "enforcement" && p.items.includes("speed")).length, sample = (...c) => make("svg", { width: 24, height: 24, viewBox: "0 0 24 24", "aria-hidden": "true" }, ...c), get = document.querySelector(".get");
  $("about").replaceChildren(
    make("ul", { class: "legend" },
      make("li", null, icon("speed"), T("測速照相", "Speed camera")), make("li", null, icon("enforcement"), T(`科技執法：闖紅燈、標線等。其中 ${number(mixed)} 筆也測速`, `Technology enforcement: red lights, lane markings and so on. ${number(mixed)} of them also measure speed`)), make("li", null, icon("zone"), T("區間測速，每個方向各一筆", "Average-speed zone, one entry for each direction")),
      make("li", null, sample(make("path", { d: "M1 12H23", stroke: "var(--zone)", "stroke-width": 3, "stroke-dasharray": "6 4" })), T("虛線僅連接區間起點與終點，並非實際道路。小圓圈代表終點。", "The dashed line only joins the start and end of a zone and is not the actual road. The small circle marks the end.")),
      make("li", null, sample(make("path", { d: "M12 4L19 19L12 16L5 19Z", fill: "var(--quiet)" })), T("箭頭代表取締方向，放大地圖後即可查看；未顯示箭頭表示方向不明。", "Arrows show the direction being enforced. Zoom in to see them. No arrow means the direction is unknown.")),
      make("li", null, sample(make("circle", { cx: 12, cy: 12, r: 9, fill: "var(--camera)", opacity: .5 })), T("半透明：待確認或可能已移除", "Semi-transparent: to be confirmed, or may have been removed")),
      make("li", null, icon("speed"), make("span", null, make("span", { class: "tag" }, say(USERS)), " ", T("有這個標記的執法點不在官方名單，由使用者回報，位置可能是大概的。", "Points with this mark are not in the official lists. Users reported them, and the position may be approximate.")))),
    make("h2", null, T("使用前，請先了解", "Please read before use")),
    make("p", null, T("資料可能有更新落差或缺漏，行車請以現場標誌、號誌及速限為準。各資料提供機關並未為本地圖背書。", "The data may be behind or incomplete. Always follow the signs, signals and speed limits on the road. The agencies providing the data do not endorse this map.")),
    make("p", null, T(`資料日期 ${raw.generated}，由公開資料和網友回報整理、合併同一地點並換算方向。`, `Data of ${raw.generated}, compiled from public data and reports by users, with records of the same place merged and directions worked out.`)),
    make("p", null, make("a", { href: document.querySelector('.bar a[href^="notice"]').getAttribute("href").split("#")[0] + "#data" }, T("全部資料來源和授權", "All sources and licences"))),
    make("h2", null, T("底圖", "Base map")),
    make("p", null, "© ", link("https://www.openstreetmap.org/copyright", T("OpenStreetMap 貢獻者", "OpenStreetMap contributors")), T("，資料依 ODbL 授權。打開這一頁時，瀏覽器會向 OpenStreetMap 的伺服器讀底圖。程式用 Leaflet 1.9.4。", ", data under the ODbL. This page makes your browser load the base map from OpenStreetMap’s servers. Drawn with Leaflet 1.9.4.")),
    make("h2", null, "Pamogug"),
    make("p", null, make("a", { href: get.href }, T("下載", "Download")), make("br"), T(get.dataset.titleZh || get.title, get.dataset.titleEn)));
}

// ---- begin -------------------------------------------------------------------------------------------------------------

prepare(); layer.addTo(map); speak(); refresh(false); mark();
let spoken = root.lang;
addEventListener("look", () => {
  prepare();
  // Other colours only: the texts, lists and points stay as they are.
  if (spoken === root.lang) { turn++; wave = null; redraw(); return; }
  spoken = root.lang; speak(); refresh(false);
  // Not anew: what is open stays open, in the other language.
  if (!$("card").hidden) { const y = $("card").scrollTop; if (chosen) choose(chosen); else if (group) several(group); $("card").scrollTop = y; }
});
addEventListener("keydown", e => { if (e.key === "Escape") choose(null); });
narrow.addEventListener("change", () => { frame(); mark(); cover(); });
new ResizeObserver(cover).observe($("body"));
new ResizeObserver(cover).observe($("card"));
new ResizeObserver(() => map.invalidateSize({ animate: false })).observe($("map"));
const asked = byId.get(location.hash.slice(1));
cover();
{
  const { left, right } = narrow.matches ? { left: 0, right: 0 } : sides(), y = narrow.matches ? 0 : 14;
  map.fitBounds([[21.9, 119.4], [25.3, 122.0]], { animate: false, paddingTopLeft: [left, y], paddingBottomRight: [right, y] });
}
if (asked) goTo(asked); else light(1500);
})();
