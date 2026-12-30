import { TYPES, ITEMS, KINDS, WINDS, LANES, el, limits, heading, things, map, dot } from "./words.js";

const asked = new URLSearchParams(location.search), main = document.getElementById("main");
let n = (asked.get("lang") ?? navigator.language).startsWith("zh") ? 0 : 1;
const t = (zh, en) => [zh, en][n];
const said = { type: null, to: [], items: [], limit: "", limit_slow: "", lane: "", note: "", at_pole: false, lat: null, lng: null, accuracy: null };
// The same when it is sent again, so that a lost answer does not make two of it.
let id = crypto.randomUUID(), point = null, problem = null, sent = false, busy = false, chart = null;

const button = document.getElementById("language");
button.onclick = () => { n = 1 - n; draw(); };

const wanted = asked.get("point");
if (wanted) try {
  const answer = await fetch(`v1/points/${encodeURIComponent(wanted)}`);
  if (answer.ok) point = await answer.json(); else problem = ["找不到這個執法點，可以改成回報少一支。", "This point was not found. You can report a missing one."];
} catch { problem = ["連不上，請檢查網路後重新整理。", "No connection. Check it and load this page again."]; }
if (point) { said.lat = point.lat; said.lng = point.lng; } else said.type = "missing";
draw();

function chips(name, words, many, now, change) {
  return el("div", { class: "chips" }, Object.entries(words).map(([key, word]) =>
    el("label", {}, el("input", { type: many ? "checkbox" : "radio", name, value: key, checked: many ? now.includes(key) : now === key, onchange: e => change(key, e.target.checked) }), el("span", {}, word[n]))));
}

function draw() {
  document.documentElement.lang = t("zh-Hant", "en"); button.textContent = t("English", "中文"); document.title = t("回報執法點 · Pamogug", "Report a point · Pamogug");
  chart?.remove(); chart = null;
  if (sent) {
    main.replaceChildren(el("h1", {}, t("收到了，謝謝", "Received, thank you")), el("p", {}, t("我們看過之後才會更新到地圖上。", "It goes on the map after we have looked at it.")),
      el("p", {}, el("button", { class: "plain", type: "button", onclick: takeBack }, t("撤回這筆回報", "Take this report back"))), problem ? el("p", { class: "bad", role: "alert" }, problem[n]) : "");
    return;
  }
  const missing = said.type === "missing", placed = missing || said.type === "position", types = Object.fromEntries(Object.entries(TYPES).filter(([k]) => k !== "missing"));
  const parts = [
    el("div", {}, el("h1", {}, point ? t("回報這個執法點", "Report this point") : t("回報少的執法點", "Report a missing point")), el("p", { class: "quiet" }, t("請停好車再填。", "Please stop before you fill this in."))),
    point && el("div", { class: "card" }, el("h2", {}, KINDS[point.kind]?.[n] ?? ""), el("p", {}, point.address), el("p", {}, t("速限 ", "Limit "), limits(point, n)), el("p", {}, heading(point.dir?.to, point.dir?.way === "both", n)), el("p", { class: "quiet" }, things(point.items, n))),
    point && el("fieldset", {}, el("legend", {}, t("這一支的資料對嗎？", "Is this point correct?")), chips("type", types, false, said.type, key => { said.type = key; id = crypto.randomUUID(); draw(); document.querySelector(`[value=${key}]`).focus(); })),
  ];
  if (placed) parts.push(el("fieldset", {}, el("legend", {}, t("桿子在哪裡？", "Where is the pole?")), el("p", { class: "quiet" }, t("移動地圖，讓十字對準桿子。", "Move the map until the cross is on the pole.")),
    el("div", { style: "position:relative" }, el("div", { class: "map", id: "map" }), el("div", { "aria-hidden": "true", style: "position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);font:300 44px/1 sans-serif;color:#c5221f;pointer-events:none;text-shadow:0 0 4px #fff" }, "+")),
    el("div", { class: "row" }, el("button", { class: "plain", type: "button", onclick: locate }, t("用我現在的位置", "Use where I am now"))),
    el("label", { class: "tick" }, el("input", { type: "checkbox", checked: said.at_pole, onchange: e => { said.at_pole = e.target.checked; } }), t("我就站在桿子旁邊", "I am standing next to the pole"))));
  if (missing || said.type === "kind") parts.push(el("fieldset", {}, el("legend", {}, t("拍什麼？可以選多個", "What does it watch? Choose all that apply")), chips("items", ITEMS, true, said.items, (key, on) => { said.items = on ? [...said.items, key] : said.items.filter(i => i !== key); })));
  if (missing || said.type === "direction") parts.push(el("fieldset", {}, el("legend", {}, t("往哪個方向開的車會被拍？", "Which way are the cars going that it watches?")), el("p", { class: "quiet" }, t("雙向都拍就選兩個。", "Choose two if it watches both ways.") + (missing ? t("不知道可以不選。", " Leave it out if you do not know.") : "")),
    chips("to", Object.fromEntries(WINDS.map((w, i) => [i * 45 + "", w])), true, said.to.map(String), (key, on) => { said.to = on ? [...said.to, +key].slice(-2) : said.to.filter(d => d !== +key); for (const box of document.getElementsByName("to")) box.checked = said.to.includes(+box.value); })));
  if (missing || said.type === "limit") parts.push(el("fieldset", {}, el("legend", {}, t("速限", "Speed limit")), el("div", { class: "row" },
    el("label", {}, t("速限", "Limit"), el("input", { type: "number", inputmode: "numeric", min: 10, max: 120, step: 5, value: said.limit, oninput: e => { said.limit = e.target.value; } })),
    el("label", {}, t("慢車道速限，不同才填", "Slow lane, if different"), el("input", { type: "number", inputmode: "numeric", min: 10, max: 120, step: 5, value: said.limit_slow, oninput: e => { said.limit_slow = e.target.value; } }))),
    chips("lane", { "": ["快慢車道都拍", "All lanes"], ...LANES }, false, said.lane, key => { said.lane = key; })));
  if (said.type) parts.push(
    el("label", {}, el("h3", {}, t("備註，可以不填", "Note, if you like")), el("textarea", { maxlength: 200, oninput: e => { said.note = e.target.value; } }, said.note)),
    el("p", { class: "quiet" }, t("會送出：你選的內容、備註和今天的日期", "This is sent: what you chose, the note and today's date") + (placed ? t("，還有十字的位置。", ", and the place of the cross.") : t("。不會送出你的位置。", ". Not where you are.")) + t("不用留名字。", " No name is needed.")),
    problem && el("p", { class: "bad", role: "alert" }, problem[n]), el("div", {}, el("button", { class: "main", type: "button", disabled: busy, onclick: send }, busy ? t("送出中", "Sending") : t("送出", "Send"))));
  else if (problem) parts.push(el("p", { class: "bad", role: "alert" }, problem[n]));
  main.replaceChildren(...parts.filter(Boolean));
  if (placed) {
    chart = map("map", said.lat ?? 23.7, said.lng ?? 120.9, said.lat ? 18 : 7);
    if (point) dot(point.lat, point.lng, "#8430ce").addTo(chart);
    chart.on("moveend", () => { const c = chart.getCenter(); said.lat = c.lat; said.lng = c.lng; });
    // Moved by hand it is no longer what the phone measured.
    chart.on("dragstart", () => { said.accuracy = null; });
  }
}

function locate() {
  navigator.geolocation?.getCurrentPosition(p => { said.accuracy = Math.round(p.coords.accuracy); chart.setView([p.coords.latitude, p.coords.longitude], 18, { animate: false }); },
    () => { problem = ["拿不到你的位置，請直接移動地圖。", "Your position is not available. Move the map instead."]; draw(); }, { enableHighAccuracy: true, timeout: 15000 });
}

async function send() {
  const placed = said.type === "missing" || said.type === "position", number = v => v === "" ? null : Number(v);
  problem = said.type === "missing" && (chart?.getZoom() ?? 0) < 15 ? ["請把地圖放大，對準桿子的位置。", "Zoom in and put the cross on the pole."]
    : (said.type === "missing" || said.type === "kind") && !said.items.length ? ["請選拍什麼。", "Choose what it watches."]
    : said.type === "direction" && !said.to.length ? ["請選方向。", "Choose the direction."]
    : said.type === "limit" && !said.limit ? ["請填速限。", "Fill in the limit."] : null;
  if (problem) return draw();
  busy = true; draw();
  try {
    const answer = await fetch("v1/reports", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({
      ...said, id, point: point?.id ?? null, limit: number(said.limit), limit_slow: number(said.limit_slow), lane: said.lane || null, lat: placed ? said.lat : null, lng: placed ? said.lng : null, app: "web",
      seen: new Date(Date.now() + 8 * 3600e3).toISOString().slice(0, 10),
    }) });
    const back = await answer.json();
    if (answer.ok) sent = true; else problem = [back.message, `Not accepted (${back.error})`];
  } catch { problem = ["沒有送出，請檢查網路再按一次。", "Not sent. Check the connection and try again."]; }
  busy = false; draw();
}

async function takeBack() {
  try {
    const answer = await fetch(`v1/reports/${id}`, { method: "DELETE" });
    if (answer.ok) { sent = false; problem = null; id = crypto.randomUUID(); } else problem = ["已經處理過，不能撤回。", "It has been dealt with and cannot be taken back."];
  } catch { problem = ["連不上，請再試一次。", "No connection. Try again."]; }
  draw();
}
