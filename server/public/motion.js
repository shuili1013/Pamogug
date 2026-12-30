/* Movement for pages that are written anew at each change. What carries data-k is known again by it. */
export const calm = matchMedia("(prefers-reduced-motion: reduce)");
const GLIDE = "cubic-bezier(.2, .8, .2, 1)", LONG = 340, SHORT = 150;

const painted = e => { const s = e.matches("label") && e.querySelector("input + span"); if (!s) return null; const { backgroundColor, borderColor, color } = getComputedStyle(s); return { backgroundColor, borderColor, color }; };
const places = root => new Map([...root.querySelectorAll("[data-k]")].map(e => [e.dataset.k, { e, r: e.getBoundingClientRect(), up: e.parentElement.closest("[data-k]")?.dataset.k, paint: painted(e) }]));

/** Lets [write] change what is in [root]: what stays glides to its new place, what is new comes in, what is gone fades. */
export function glide(root, write) {
  if (calm.matches) return write();
  const old = places(root);
  write();
  const now = places(root), moved = new Map();
  let late = 0;
  for (const [k, { e, r, up, paint }] of now) {
    const was = old.get(k), [px, py] = moved.get(up) ?? [0, 0];
    if (was) {
      const x = was.r.left - r.left, y = was.r.top - r.top;
      moved.set(k, [x, y]);
      // Its parent takes it along already.
      if (Math.abs(x - px) > .5 || Math.abs(y - py) > .5) e.animate({ transform: [`translate(${x - px}px, ${y - py}px)`, "none"] }, { duration: LONG, easing: GLIDE });
      if (paint && was.paint && paint.backgroundColor !== was.paint.backgroundColor) e.querySelector("span").animate([{ ...was.paint, transform: "scale(.93)" }, { ...paint, transform: "none" }], { duration: 240, easing: "cubic-bezier(.2, .9, .3, 1.5)" });
    } else {
      moved.set(k, [px, py]);
      if (up !== undefined && !old.has(up)) continue;
      e.animate([{ opacity: 0, transform: "translateY(-14px) scale(.97)" }, { opacity: 1, transform: "none" }], { duration: LONG, delay: 40 + Math.min(late++, 8) * 35, easing: GLIDE, fill: "backwards" });
    }
  }
  for (const [k, { e, r, up }] of old) if (!now.has(k) && (up === undefined || now.has(up)) && r.width) fade(root, e, r);
}

/** What is gone stays where it was for as long as it takes to fade. */
function fade(root, e, r) {
  // Not to be found, pressed or counted as an answer any more.
  for (const i of [e, ...e.querySelectorAll("[data-k], [name], [id]")]) { i.removeAttribute("data-k"); i.removeAttribute("name"); i.removeAttribute("id"); }
  e.inert = true; e.setAttribute("aria-hidden", "true");
  Object.assign(e.style, { position: "fixed", left: `${r.left}px`, top: `${r.top}px`, width: `${r.width}px`, height: `${r.height}px`, margin: 0, pointerEvents: "none", zIndex: 1 });
  root.append(e);
  for (const a of e.getAnimations({ subtree: true })) try { a.finish(); } catch { /* one without an end */ }
  e.animate({ opacity: [1, 0], transform: ["none", "scale(.98)"] }, { duration: SHORT, easing: "ease-out", fill: "forwards" }).finished.then(() => e.remove(), () => e.remove());
}

/** Lets [write] change what is in [box], whose height follows. */
export function unfold(box, write) {
  const from = box.offsetHeight;
  write();
  const to = box.offsetHeight;
  if (!calm.matches && from && from !== to) box.animate([{ height: `${from}px`, overflow: "clip" }, { height: `${to}px`, overflow: "clip" }], { duration: 300, easing: GLIDE });
}

/** The words of [root] go, [write] puts others there, and they come in one after the other from above. */
export async function reword(root, button, write) {
  if (calm.matches) return write();
  // Of what has a shape of its own only the word changes.
  const words = () => [...root.querySelectorAll("h1, h2, h3, p, .link, .tick, textarea")].filter(e => !e.closest("[inert]") && !e.parentElement.closest("p")), shapes = () => [...root.querySelectorAll(".chips span, .main")].filter(e => !e.closest("[inert]"));
  const go = { duration: SHORT, easing: "ease-in", fill: "forwards" };
  const gone = [...words().map(e => e.animate({ opacity: 0, translate: "0 -8px", filter: "blur(3px)" }, go)), ...[...shapes(), button].map(e => e.animate({ color: "transparent" }, go))];
  await new Promise(done => setTimeout(done, SHORT));
  const wide = button.offsetWidth;
  write();
  for (const a of gone) a.cancel();
  const top = e => Math.min(Math.max(e.getBoundingClientRect().top, 0), innerHeight) / innerHeight * 180;
  for (const e of words()) e.animate([{ opacity: 0, translate: "0 10px", filter: "blur(3px)" }, { opacity: getComputedStyle(e).opacity, translate: "0 0", filter: "blur(0)" }], { duration: 320, delay: top(e), easing: GLIDE, fill: "backwards" });
  for (const e of shapes()) e.animate([{ color: "transparent" }, { color: getComputedStyle(e).color }], { duration: 260, delay: top(e), fill: "backwards" });
  button.animate([{ width: `${wide}px`, color: "transparent" }, { width: `${button.offsetWidth}px`, color: getComputedStyle(button).color }], { duration: 300, easing: GLIDE });
}
