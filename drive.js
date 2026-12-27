// The drive one can try: an illustration, drawn here. The capsule, the badges and the markers have the sizes, colours and
// rules of the app (CameraAheadView, NativeCameraIcons, CameraAhead, ZoneTracker); the road and the speeds are made up.
(() => {
  const canvas = document.querySelector('.stage canvas');
  if (!canvas) return;
  const g = canvas.getContext('2d');
  const range = document.getElementById('where'), reading = document.querySelector('.reading');
  const still = matchMedia('(prefers-reduced-motion: reduce)');
  const FACE = '"Google Sans", "Noto Sans TC", "PingFang TC", "Microsoft JhengHei UI", system-ui, sans-serif';

  // ---- the road, in metres ------------------------------------------------------------------
  const LIMIT = 50, START = 700, CAMERA = 1750, END = 2700, ENFORCEMENT = 3150, LAST = 3500, STEP = 10;
  const BEFORE = 30, POINTS = (LAST + 1400) / STEP + BEFORE;
  const road = [];
  {
    let x = 0, y = -BEFORE * STEP;
    for (let i = 0; i < POINTS; i++) {
      const s = (i - BEFORE) * STEP;
      const a = 0.42 * Math.sin(s / 210) + 0.34 * Math.sin(s / 97 + 1.3) + 0.25 * Math.sin(s / 430 + 2);
      road.push({ x, y, a });
      x += Math.sin(a) * STEP;
      y += Math.cos(a) * STEP;
    }
  }
  const at = s => {
    const f = Math.max(0, Math.min(POINTS - 1.001, s / STEP + BEFORE)), i = Math.floor(f), t = f - i, p = road[i], q = road[i + 1];
    return { x: p.x + (q.x - p.x) * t, y: p.y + (q.y - p.y) * t, a: p.a + (q.a - p.a) * t };
  };
  /** A place beside the road. */
  const off = (s, side, along = 0) => {
    const p = at(s);
    return { x: p.x + Math.cos(p.a) * side + Math.sin(p.a) * along, y: p.y - Math.sin(p.a) * side + Math.cos(p.a) * along };
  };
  const river = [], lanes = [], houses = [];
  for (let s = -290; s < LAST + 1300; s += 30) river.push(off(s, -92 - 34 * Math.sin(s / 160) - 18 * Math.sin(s / 71)));
  for (let n = 0, s = -120; s < LAST + 1200; n++, s += 190 + 90 * Math.sin(n * 2.3)) {
    const side = n % 3 === 1 ? -1 : 1, lane = [];
    for (let k = 0; k <= 9; k++) lane.push(off(s, side * k * 42, 30 * Math.sin(k * 0.8 + n) + k * 9 * Math.cos(n * 1.7)));
    lanes.push(lane);
    for (let k = 1; k < 5; k++) {
      const c = off(s, side * (24 + k * 34), (n + k) % 2 ? 26 : -24), r = 7 + (n * 7 + k * 5) % 8, t = n + k * 0.3;
      if (side > 0) houses.push([[-1, -0.7], [1, -0.7], [1, 0.7], [-1, 0.7]].map(([u, v]) => ({ x: c.x + r * (u * Math.cos(t) - v * Math.sin(t)), y: c.y + r * (u * Math.sin(t) + v * Math.cos(t)) })));
    }
  }

  // ---- three ways to drive it ---------------------------------------------------------------
  const smooth = (s, from, to) => { const t = Math.max(0, Math.min(1, (s - from) / (to - from))); return t * t * (3 - 2 * t); };
  const wobble = s => 1.2 * Math.sin(s / 83) + 0.8 * Math.sin(s / 37);
  const SPEEDS = {
    keep: s => 47 + wobble(s),
    fast: s => 63 + wobble(s) * 1.5,
    late: s => 72 - 32 * smooth(s, 1600, 1820) + wobble(s),
  };
  const clocks = {};
  for (const [name, speed] of Object.entries(SPEEDS)) {
    const t = [0];
    for (let s = 0; s < LAST + STEP; s += STEP) t.push(t[t.length - 1] + STEP / (speed(s + STEP / 2) / 3.6));
    clocks[name] = s => { const i = Math.min(t.length - 2, Math.floor(s / STEP)); return t[i] + (t[i + 1] - t[i]) * (s / STEP - i); };
  }

  // ---- what the app shows there -------------------------------------------------------------
  let lang = 'zh', night = false, way = 'late', s = still.matches ? 1250 : 150;
  const zh = () => lang === 'zh';
  /** Rounded as Maps rounds the distance to a turn. */
  const away = metres => {
    if (metres < 975) { const step = metres >= 300 ? 50 : 10; return [String(Math.round(metres / step) * step), zh() ? '公尺' : 'm']; }
    return [(Math.max(10, Math.round(metres / 100)) / 10).toFixed(1), zh() ? '公里' : 'km'];
  };
  /** Shown for longer than in the app, where a drive is not over in half a minute. */
  const ENDED_M = 130, CARD_M = 230;

  function board() {
    const kmh = SPEEDS[way](s), speed = Math.round(kmh), ms = kmh / 3.6, clock = clocks[way];
    const b = { speed, limit: 0, zone: null, camera: null, average: null, card: null, inside: s >= START && s < END, ended: s >= END && s < END + ENDED_M };
    const reach = (place, seconds, least) => {
      const called = Math.max(least, ms * seconds), left = place - s;
      return { left, seen: left > 0 && left <= Math.max(kmh >= 60 ? 1000 : 500, called), called: left > 0 && left <= called, card: left > called - CARD_M };
    };
    const start = reach(START, 30, 300), camera = reach(CAMERA, 30, 300), law = reach(ENFORCEMENT, 20, 150);
    if (b.inside) {
      const seconds = clock(s) - clock(START), average = seconds > 1 ? (s - START) / seconds * 3.6 : kmh;
      b.limit = LIMIT;
      b.zone = { kind: 'zone', text: away(END - s) };
      b.average = { number: Math.round(average), label: seconds >= 5 ? (zh() ? '平均' : 'average') : (zh() ? '約平均' : 'approx.'), sure: seconds >= 5 };
      if (camera.called) { b.camera = { kind: 'camera', text: away(camera.left) }; if (camera.card) b.card = 'camera'; }
    } else if (start.seen) {
      b.limit = LIMIT;
      b.zone = { kind: 'zone', text: away(start.left) };
      if (start.called && start.card) b.card = 'zone';
    }
    if (b.ended) {
      b.limit = LIMIT;
      b.zone = { kind: 'zone', text: zh() ? ['區間', '結束'] : ['Zone', 'end'], words: true };
      b.average = { number: Math.round((END - START) / (clock(END) - clock(START)) * 3.6), label: zh() ? '平均' : 'average', sure: true };
    }
    if (!b.inside && s >= END && law.seen) {
      b.camera = { kind: 'enforcement', text: away(law.left) };
      if (law.called && law.card) b.card = 'enforcement';
    }
    if (b.average) b.average.over = b.average.number > LIMIT;
    b.hot = b.limit > 0 && speed > b.limit;
    return b;
  }

  function words(b) {
    const d = a => a.text.join(' '), more = b.camera?.kind === 'camera';
    if (b.ended) return zh() ? `已通過區間終點，平均車速 ${b.average.number} km/h。結果會保留 5 秒。` : `You have passed the end of the zone. Your average speed was ${b.average.number} km/h. The result stays for 5 seconds.`;
    if (b.inside) {
      const a = b.average, head = zh() ? `距離終點 ${d(b.zone)}，平均車速 ${a.number} km/h，目前車速 ${b.speed} km/h。` : `${d(b.zone)} to the end. Average speed ${a.number} km/h, current speed ${b.speed} km/h.`;
      const say = !a.sure ? ['剛進入區間，暫時顯示估算的平均車速。', 'You have just entered the zone, so an estimated average is shown for now.']
        : a.over && b.hot ? ['目前車速和平均車速皆超過速限，會以紅色提示。', 'Your current and average speeds are both over the limit and shown in red.']
        : a.over ? ['目前車速已降低，但平均車速仍超過速限。', 'You have slowed down, but your average is still over the limit.']
        : b.hot ? ['目前車速超過速限，平均車速仍在速限內。', 'You are over the limit right now, but your average is still within it.']
        : ['目前車速與平均車速皆符合速限。', 'Your current and average speeds are both within the limit.'];
      const extra = more ? (zh() ? '區間內另有測速照相，畫面上方會顯示對應提醒。' : ' There is also a speed camera inside the zone, with its own alert at the top.') : '';
      return zh() ? head + say[0] + extra : head + ' ' + say[1] + extra;
    }
    if (b.zone) return zh() ? `前方 ${d(b.zone)} 進入區間測速，速限 ${LIMIT} km/h，目前車速 ${b.speed} km/h。${b.hot ? '目前車速已超過速限。' : ''}` : `An average-speed zone starts in ${d(b.zone)}. Limit ${LIMIT} km/h, current speed ${b.speed} km/h.${b.hot ? ' You are over the limit.' : ''}`;
    if (b.camera) return zh() ? `前方 ${d(b.camera)} 有科技執法。此處未測速，因此僅顯示剩餘距離。` : `Technology enforcement in ${d(b.camera)}. Speed is not measured here, so only the distance is shown.`;
    return zh() ? `目前車速 ${b.speed} km/h，附近沒有執法點提醒。` : `Current speed ${b.speed} km/h. No enforcement point alerts nearby.`;
  }

  // ---- moving from one state to the next ----------------------------------------------------
  const slides = {};
  const ease = t => 1 - (1 - t) ** 2;
  function slide(name, to, ms) {
    const now = performance.now(), l = slides[name] ??= { from: to, to, begun: 0, ms };
    if (l.to !== to) { l.from = value(l, now); l.to = to; l.begun = now; l.ms = ms; }
    if (still.matches) { l.from = to; return to; }
    return value(l, now);
  }
  function value(l, now) { return l.from + (l.to - l.from) * ease(Math.min(1, (now - l.begun) / l.ms)); }
  const moving = () => !still.matches && Object.values(slides).some(l => performance.now() - l.begun < l.ms + 30);
  /** What was last there, while it goes. */
  const last = {};

  // ---- drawing ------------------------------------------------------------------------------
  let W = 0, H = 0, D = 60, K = 1, car = { x: 0, y: 0, a: 0 };
  const colour = kind => ({ zone: night ? '#5fe88a' : '#007982', enforcement: night ? '#8430ce' : '#6d1fb5', camera: night ? '#e8710a' : '#d45e00' })[kind];
  const ink = kind => kind === 'zone' && night ? '#0b2a12' : '#fff';
  const ground = () => night ? '#000' : '#fff', text = () => night ? '#e8eaed' : '#202124';
  const DEEP = 210;
  /** From metres to the canvas, seen from behind and above the car, which points up. */
  function see(p) {
    const dx = p.x - car.x, dy = p.y - car.y, c = Math.cos(car.a), n = Math.sin(car.a);
    const x = dx * c - dy * n, y = dx * n + dy * c, z = y + DEEP;
    if (z < 40) return null;
    const k = DEEP / z;
    // On a narrow stage the card goes over the top: what is far away has to be seen below it.
    return { x: W * (W > 700 ? 0.5 : 0.54) + x * k * K, y: W > 700 ? (0.94 * k - 0.12) * H : (0.76 * k + 0.03) * H, k, ahead: y };
  }
  /** A strip as wide as so many metres, narrower further away, as one shape: its edges stay smooth. */
  function band(points, metres, fill, least = 0) {
    g.fillStyle = fill;
    let run = [];
    const end = () => {
      if (run.length > 1) {
        const left = [], right = [];
        run.forEach((q, i) => {
          const a = run[Math.max(0, i - 1)], b = run[Math.min(run.length - 1, i + 1)], l = Math.hypot(b.x - a.x, b.y - a.y) || 1;
          const half = Math.max(least, metres * q.k * K) / 2, nx = -(b.y - a.y) / l * half, ny = (b.x - a.x) / l * half;
          left.push([q.x + nx, q.y + ny]);
          right.unshift([q.x - nx, q.y - ny]);
        });
        g.beginPath();
        [...left, ...right].forEach(([x, y], i) => i ? g.lineTo(x, y) : g.moveTo(x, y));
        g.closePath();
        g.fill();
      }
      run = [];
    };
    for (const p of points) {
      const q = see(p);
      if (!q || q.ahead > 1900 || q.y < -80) end(); else run.push(q);
    }
    end();
  }
  function part(from, to) {
    const out = [];
    for (let m = Math.max(from, s - 200); m < Math.min(to, s + 1500); m += STEP) out.push(at(m));
    if (out.length) out.push(at(Math.min(to, s + 1500)));
    return out;
  }
  const round = (x, y, w, h, r) => { g.beginPath(); g.roundRect(x, y, w, h, r); };
  function shade(on, blur = 6) { g.shadowColor = on ? (night ? 'rgba(255,255,255,.3)' : 'rgba(0,0,0,.35)') : 'transparent'; g.shadowBlur = on ? blur : 0; }
  const font = (size, weight = 600) => { g.font = `${weight} ${size}px ${FACE}`; };
  /** Written so that it is seen to end at [foot]. */
  function write(t, x, foot, size, room, weight = 500) {
    font(size, weight);
    const w = g.measureText(t).width;
    if (w > room) font(size * room / w, weight);
    g.textAlign = 'center';
    g.textBaseline = 'alphabetic';
    g.fillText(t, x, foot - Math.max(0, g.measureText(t).actualBoundingBoxDescent));
  }

  function icon(kind, x, y, size) {
    g.save();
    g.translate(x - size / 2, y - size / 2);
    g.scale(size / 24, size / 24);
    const c = colour(kind), i = ink(kind);
    g.fillStyle = c; g.beginPath(); g.arc(12, 12, 12, 0, 7); g.fill();
    g.strokeStyle = g.fillStyle = i; g.lineCap = g.lineJoin = 'round';
    if (kind === 'zone') {
      g.lineWidth = 1.6;
      g.beginPath(); g.arc(12, 9.6, 4.4, 0, 7); g.stroke();
      g.beginPath(); g.moveTo(12, 7.2); g.lineTo(12, 9.7); g.lineTo(13.8, 10.8); g.moveTo(6, 17.6); g.lineTo(18, 17.6); g.moveTo(5.4, 15.9); g.lineTo(5.4, 19.3); g.moveTo(18.6, 15.9); g.lineTo(18.6, 19.3); g.stroke();
    } else if (kind === 'camera') {
      round(4.4, 8.2, 9.8, 8.4, 1.5); g.fill(); round(7, 6.8, 4.6, 2.7, 0.8); g.fill();
      g.fillStyle = c; g.beginPath(); g.arc(9.3, 12.4, 2.6, 0, 7); g.fill();
      g.fillStyle = i; g.beginPath(); g.arc(9.3, 12.4, 1.3, 0, 7); g.fill();
      g.lineWidth = 1.5;
      for (const r of [2.7, 5.5]) { g.beginPath(); g.arc(14, 12.4, r, -0.733, 0.733); g.stroke(); }
    } else {
      g.save(); g.translate(11, 9.5); g.rotate(-0.349); g.translate(-11, -9.5);
      round(4.6, 6.2, 13, 5.4, 1.1); g.fill();
      g.fillStyle = c; g.beginPath(); g.arc(7.6, 8.9, 1.15, 0, 7); g.fill();
      g.restore();
      g.lineWidth = 1.7;
      g.beginPath(); g.moveTo(12.6, 12); g.lineTo(13.8, 15.9); g.lineTo(18.6, 15.9); g.moveTo(18.9, 13.4); g.lineTo(18.9, 18.4); g.stroke();
    }
    g.restore();
  }

  /** A camera on the road, with the metres to it. */
  function place(kind, where, called) {
    const p = see(at(where)), left = where - s;
    if (!p || left < 0 || left > 1200) return;
    const h = 32, t = called ? away(left).join(' ') : '';
    font(16);
    // Without room for it the badge at the speed still tells.
    if (t && p.x + h / 2 + g.measureText(t).width + 18 < W) {
      shade(true); g.fillStyle = ground(); round(p.x - h / 2, p.y - h / 2, h + g.measureText(t).width + 18, h, h / 2); g.fill(); shade(false);
      g.fillStyle = text(); g.textAlign = 'left'; g.textBaseline = 'middle'; g.fillText(t, p.x + h / 2 + 5, p.y + 1);
    } else { shade(true); g.fillStyle = '#fff'; g.beginPath(); g.arc(p.x, p.y, h / 2 - 1, 0, 7); g.fill(); shade(false); }
    icon(kind, p.x, p.y, h - 6);
  }

  const PILL = 34;
  function zoneStart() {
    const p = see(at(START));
    if (!p || START - s < -40 || START - s > 1200) return;
    const h = PILL, t = zh() ? '區間起點' : 'Zone start', c = colour('zone');
    font(16);
    g.fillStyle = c; shade(true); round(p.x - h / 2, p.y - h / 2, h + g.measureText(t).width + 18, h, h / 2); g.fill(); shade(false);
    g.fillStyle = ink('zone'); g.beginPath(); g.arc(p.x, p.y, h / 2 - 4, 0, 7); g.fill();
    g.textAlign = 'left'; g.textBaseline = 'middle'; g.fillText(t, p.x + h / 2 + 5, p.y + 1);
    g.save(); g.translate(p.x, p.y); g.scale(h / 24, h / 24);
    g.strokeStyle = g.fillStyle = c; g.lineWidth = 1.5; g.lineCap = 'round';
    g.beginPath(); g.moveTo(-3.2, -5); g.lineTo(-3.2, 5.4); g.stroke();
    g.beginPath(); g.moveTo(-3.2, -5.6); g.lineTo(5, -2.3); g.lineTo(-3.2, 1); g.fill();
    g.restore();
  }

  /** A round flag before the zone; inside, once it can be seen, it opens: first what it is, then how far. */
  function zoneEnd(b) {
    const p = see(at(END)), left = END - s;
    if (!p || left < -40 || left > 1300) return;
    const h = PILL, half = h / 2, line = 2.15, c = colour('zone');
    const name = zh() ? '區間終點' : 'Zone end';
    const mode = !b.inside || left > 640 || p.x > W - 115 ? 0 : left > 460 ? 1 : 2;
    if (mode === 1) last.end = name; else if (mode === 2) last.end = away(left).join(' ');
    font(16);
    const wide = slide('end', mode ? h + g.measureText(last.end).width + 18 : h, 500), full = h + g.measureText(last.end || '').width + 18;
    const shown = slide('end text ' + mode, mode ? 1 : 0, 500);
    if (mode === 1) delete slides['end text 2']; else if (mode === 2) delete slides['end text 1'];
    g.fillStyle = c; shade(true); round(p.x - half, p.y - half, wide, h, half); g.fill(); shade(false);
    g.fillStyle = ground(); round(p.x - half + line, p.y - half + line, wide - 2 * line, h - 2 * line, half - line); g.fill();
    if (wide > h + 4 && last.end) {
      g.save();
      g.beginPath(); g.rect(p.x + half, p.y - half, Math.max(0, wide - h - 8), h); g.clip();
      g.globalAlpha = mode ? Math.max(0, Math.min(1, (wide - h) / (full - h))) : shown;
      g.fillStyle = c; g.textAlign = 'left'; g.textBaseline = 'middle'; g.fillText(last.end, p.x + half + 5, p.y + 1);
      g.restore();
    }
    g.fillStyle = '#fff'; g.beginPath(); g.arc(p.x, p.y, half - line, 0, 7); g.fill();
    g.fillStyle = c; g.beginPath(); g.arc(p.x, p.y, half - 2 * line, 0, 7); g.fill();
    g.save(); g.translate(p.x, p.y); g.scale(h / 24, h / 24);
    g.fillStyle = g.strokeStyle = ink('zone');
    g.fillRect(-4.5, -5.2, 1.2, 11);
    for (let i = 0; i < 4; i++) for (let j = 0; j < 3; j++) if ((i + j) % 2 === 0) g.fillRect(-3.3 + i * 2.15, -5.2 + j * 2.15, 2.15, 2.15);
    g.lineWidth = 0.45; g.strokeRect(-3.3, -5, 8.6, 6.25);
    g.restore();
  }

  // The proportions of CameraAheadView, all of the diameter.
  const ROOM = 0.136, TEXT_ROOM = 0.168, LINE = -0.025, TALLER = 1.018, AVERAGE = 0.92, GAP = 0.14;

  function plate(x, y, w, h) {
    g.fillStyle = ground();
    shade(true, 7); round(x, y, w, h, D / 2); g.fill(); shade(false);
  }

  function badge(x, y, b, shown) {
    if (shown <= 0.01 || !b) return;
    g.save();
    g.globalAlpha = shown;
    g.translate(x + D / 2, y + D / 2); g.scale(0.8 + 0.2 * shown, 0.8 + 0.2 * shown); g.translate(-D / 2, -D / 2);
    plate(0, 0, D, D);
    icon(b.kind, D / 2, D * 0.245, D * 0.26);
    g.fillStyle = text();
    if (b.words) { write(b.text[0], D / 2, D * 0.635, D * 0.19, D * 0.8); write(b.text[1], D / 2, D * 0.86, D * 0.19, D * 0.5); }
    else { write(b.text[0], D / 2, D * 0.68, D * 0.33, D * 0.76); write(b.text[1], D / 2, D * 0.88, D * (zh() ? 0.16 : 0.18), D * 0.5); }
    g.restore();
  }

  function capsule(b) {
    const x = W > 700 ? W - D - 26 : 16, base = H - D - (W > 700 ? 26 : 20);
    if (b.limit) last.limit = b.limit;
    if (b.average) last.average = b.average;
    if (b.zone) last.zone = b.zone;
    if (b.camera) last.camera = b.camera;
    const grown = slide('limit', b.limit ? 1 : 0, 280), opened = slide('average', b.average ? 1 : 0, 280), hot = slide('hot', b.hot ? 1 : 0, 220);
    const top = base - (grown * TALLER + opened * AVERAGE) * D, line = base + D * LINE, late = v => Math.max(0, (v - 0.55) / 0.45);
    plate(x, top, D, base + D - top);
    if (hot > 0) {
      const red = g.createLinearGradient(0, line, 0, base + D);
      red.addColorStop(0, 'rgba(217,48,37,0)'); red.addColorStop(0.5, 'rgba(217,48,37,.45)'); red.addColorStop(1, 'rgba(217,48,37,1)');
      g.globalAlpha = hot; g.fillStyle = red; round(x, top, D, base + D - top, D / 2); g.fill(); g.globalAlpha = 1;
    }
    const middle = x + D / 2, rule = y => { g.fillStyle = night ? 'rgba(255,255,255,.25)' : 'rgba(0,0,0,.2)'; const h = Math.max(1, D * 0.014); g.fillRect(x + D * ROOM, y - h / 2, D * (1 - 2 * ROOM), h); };
    if (late(grown)) {
      g.globalAlpha = late(grown);
      const r = D * (1 - 2 * ROOM) / 2, y = top + D / 2;
      g.fillStyle = '#fff'; g.beginPath(); g.arc(middle, y, r, 0, 7); g.fill();
      g.strokeStyle = '#d93025'; g.lineWidth = r * 0.2; g.beginPath(); g.arc(middle, y, r * 0.9 - (night ? 1 : 0), 0, 7); g.stroke();
      g.fillStyle = '#000'; font(D * 0.4, 500); g.textAlign = 'center'; g.textBaseline = 'alphabetic';
      const m = g.measureText(String(last.limit));
      g.fillText(last.limit, middle, y + (m.actualBoundingBoxAscent - m.actualBoundingBoxDescent) / 2);
      rule(line);
      g.globalAlpha = 1;
    }
    if (late(opened)) {
      g.globalAlpha = late(opened);
      g.fillStyle = !last.average.over ? text() : night ? '#ff6b61' : '#c5221f';
      write(String(last.average.number), middle, line - D * (AVERAGE - 0.504), D * 0.44, D * 0.74);
      write(last.average.label, middle, line - D * TEXT_ROOM, D * 0.155, D * 0.74);
      rule(line - D * AVERAGE);
      g.globalAlpha = 1;
    }
    g.fillStyle = text();
    // In the capsule the digits stand a little higher than in the circle alone.
    write(String(b.speed), middle, base + D * (0.537 - 0.055 * grown), D * 0.44, D * 0.74);
    write('km/h', middle, base + D * 0.8, D * 0.17, D * 0.6, 700);
    const zone = slide('zone', b.zone ? 1 : 0, 220), camera = slide('camera', b.camera ? 1 : 0, 220), step = D * (1 + GAP);
    badge(x, top - step, last.zone, zone);
    badge(x, top - step - zone * step, last.camera, camera);
  }

  function card(b) {
    if (b.card) last.card = b.card;
    const there = slide('card', b.card ? 1 : 0, 260);
    if (there < 0.01 || !last.card) return;
    const kind = last.card, t = zh() ? { zone: '區間測速 速限 50', camera: '測速照相 速限 50', enforcement: '科技執法 闖紅燈' }[kind] : { zone: 'Average speed check 50', camera: 'Speed camera 50', enforcement: 'Enforcement: red light' }[kind];
    const h = W > 700 ? 60 : 52, w = Math.min(W - 24, 340), x = W > 700 ? 26 : 12, y = (W > 700 ? 26 : 12) - (1 - there) * 20;
    g.save(); g.globalAlpha = there;
    g.fillStyle = ground(); shade(true, 10); round(x, y, w, h, 18); g.fill(); shade(false);
    icon(kind, x + 32, y + h / 2, 34);
    g.fillStyle = text(); font(zh() ? 20 : 18); g.textAlign = 'left'; g.textBaseline = 'middle'; g.fillText(t, x + 60, y + h / 2 + 1, w - 74);
    g.restore();
  }

  function arrow() {
    const p = see(car), r = 17;
    g.fillStyle = night ? 'rgba(111,233,247,.28)' : 'rgba(255,255,255,.75)';
    g.beginPath(); g.ellipse(p.x, p.y, r * 1.9, r * 1.2, 0, 0, 7); g.fill();
    g.fillStyle = night ? '#fff' : '#17201f';
    g.beginPath(); g.moveTo(p.x, p.y - r); g.lineTo(p.x + r * 0.8, p.y + r * 0.62); g.lineTo(p.x, p.y + r * 0.22); g.lineTo(p.x - r * 0.8, p.y + r * 0.62); g.closePath(); g.fill();
  }

  function draw() {
    const b = board(), here = at(s);
    // The map turns with the road as it goes on from here, not with each bend.
    const next = at(s + 60);
    car = { x: here.x, y: here.y, a: Math.atan2(next.x - here.x, next.y - here.y) };
    g.fillStyle = night ? '#16343a' : '#e3ece2'; g.fillRect(0, 0, W, H);
    band(river, 40, night ? '#0d2226' : '#b9d9e4');
    g.fillStyle = night ? '#21464d' : '#d2ddd2';
    for (const h of houses) {
      const q = h.map(see);
      if (q.some(p => !p) || q[0].ahead > 900) continue;
      g.beginPath(); q.forEach((p, i) => i ? g.lineTo(p.x, p.y) : g.moveTo(p.x, p.y)); g.fill();
    }
    for (const l of lanes) band(l, 7, night ? '#3b6169' : '#ffffff', 1.5);
    band(part(-300, LAST + 1300), 21, night ? '#3b6169' : '#aab5b1', 3);
    const route = night ? ['#065a80', '#01e8ff'] : ['#0e0158', '#4710fb'], zone = night ? ['#1d6b3a', '#5fe88a'] : ['#003f44', '#007982'];
    const ways = [[s, START, route], [Math.max(s, START), END, zone], [Math.max(s, END), LAST + 1300, route]].filter(([from, to]) => from < to);
    for (const [from, to, c] of ways) band(part(from, to), 19, c[0], 5);
    for (const [from, to, c] of ways) band(part(from, to), 13, c[1], 3);
    // The furthest first.
    place('enforcement', ENFORCEMENT, b.camera?.kind === 'enforcement');
    zoneEnd(b);
    place('camera', CAMERA, b.camera?.kind === 'camera');
    zoneStart();
    arrow();
    capsule(b);
    card(b);
    return b;
  }

  // ---- by itself, and by hand ----------------------------------------------------------------
  let frame = 0, seen = false, held = 0, over = 0, before = 0, said = '', wrote = 0;
  const TIMES = 7, WAIT = 2600;
  const free = now => seen && !still.matches && !document.hidden && now >= held;
  function tick(now) {
    frame = 0;
    // The circle of day and night has the page to itself.
    if (document.documentElement.classList.contains('dye')) { before = now; ask(); return; }
    const running = free(now);
    if (running) {
      if (s < LAST) s = Math.min(LAST, s + SPEEDS[way](s) / 3.6 * TIMES * Math.min(0.1, (now - before) / 1000));
      else if (!over) over = now + 1500;
      else if (now > over) { over = 0; s = 0; }
      range.value = s;
    }
    before = now;
    const b = draw();
    // Read at leisure: by itself the text changes twice a second at most.
    if (!running || now - wrote > 500) {
      const t = words(b).replace(/ (?=(?:km\/h|km|m|公尺|公里)(?![a-z]))/g, '\u00a0'); // a number and its unit stay on one line
      if (t !== said) {
        said = t; wrote = now;
        reading.textContent = t;
        range.setAttribute('aria-valuetext', t);
      }
    }
    if (seen && !still.matches || moving()) ask();
  }
  function ask() { if (!frame) frame = requestAnimationFrame(tick); }
  /** Somebody has the slider: it goes on by itself a little after they let go. */
  function hold(ms = WAIT) { held = performance.now() + ms; over = 0; ask(); }
  range.max = LAST;
  range.value = s;
  range.style.setProperty('--from', START / LAST * 100 + '%');
  range.style.setProperty('--to', END / LAST * 100 + '%');
  for (const [id, m] of Object.entries({ 'at-start': START, 'at-camera': CAMERA, 'at-end': END, 'at-law': ENFORCEMENT })) {
    // Where the middle of the thumb is there, which does not go all the way to the ends.
    document.getElementById(id).style.left = `calc(16px + (100% - 32px) * ${m / LAST})`;
  }
  // A finger that comes down on the slider but goes up or down scrolls the page: the car stays where it was.
  let was = s;
  range.addEventListener('pointerdown', () => { was = s; hold(1e9); });
  range.addEventListener('pointercancel', () => { s = was; range.value = s; });
  for (const e of ['pointerup', 'pointercancel', 'lostpointercapture']) range.addEventListener(e, () => hold());
  range.addEventListener('input', () => { s = Number(range.value); if (held < performance.now() + 1e8) hold(); ask(); });
  range.addEventListener('keydown', () => hold(6000));
  for (const r of document.querySelectorAll('input[name="way"]')) {
    if (r.checked) way = r.value;
    r.addEventListener('change', () => { way = r.value; ask(); });
  }
  addEventListener('look', e => { lang = e.detail.lang; night = e.detail.night; draw(); said = ''; ask(); });
  lang = document.documentElement.lang === 'en' ? 'en' : 'zh';
  night = document.documentElement.dataset.theme === 'night';
  new ResizeObserver(() => {
    const d = Math.min(3, devicePixelRatio || 1);
    W = canvas.clientWidth; H = canvas.clientHeight;
    canvas.width = Math.round(W * d); canvas.height = Math.round(H * d);
    g.setTransform(d, 0, 0, d, 0, 0);
    D = Math.max(60, Math.min(84, H * 0.14));
    K = Math.min(H / 330, W / 290);
    tick(performance.now());
  }).observe(canvas);
  // Nothing to see, nothing to draw.
  new IntersectionObserver(e => { seen = e[e.length - 1].isIntersecting; before = performance.now(); if (seen) ask(); }, { threshold: 0.35 }).observe(canvas);
  document.addEventListener('visibilitychange', () => { before = performance.now(); ask(); });
})();
