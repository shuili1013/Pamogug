// What moves on the pages of text: the route down the left side, the markers on it, things coming in, the capsule and the dots.
(() => {
  const still = matchMedia('(prefers-reduced-motion: reduce)'), main = document.querySelector('main');
  const held = () => document.documentElement.classList.contains('dye');

  // ---- the route draws itself as far as one has come: not on a phone, which has none --------------
  const phone = matchMedia('(max-width: 799px)');
  const way = document.createElement('div');
  way.id = 'way';
  way.setAttribute('aria-hidden', 'true');
  const me = document.createElement('div');
  me.id = 'me';
  me.className = 'down';
  me.setAttribute('aria-hidden', 'true');
  me.innerHTML = '<svg><use href="#i-here"/></svg>';
  const marks = [...document.querySelectorAll('.mark:not(.first)')];
  let pieces = [], from = 0, to = 0, tip = null, frame = 0, down = true;
  /** The middle of a marker, down from the top of the page's main part, wherever it is while it comes in. */
  function mid(e) {
    let y = e.closest('h2') ? 0 : e.offsetHeight / 2;
    for (; e && e !== main; e = e.offsetParent) y += e.offsetTop;
    return y;
  }
  function lay() {
    for (const p of pieces) p.e.remove();
    pieces = [];
    const first = document.querySelector('.first'), last = document.querySelector('.arrived h2 .mark');
    from = mid(first);
    to = mid(last);
    const zone = document.querySelector('.in-zone'), stops = [from];
    if (zone) stops.push(mid(zone.querySelector('.mark')), mid(zone.querySelector('.zone-end')));
    stops.push(to);
    for (let i = 1; i < stops.length; i++) {
      const e = document.createElement('i');
      e.className = zone && i === 2 ? 'zone' : '';
      e.style.top = stops[i - 1] + 'px';
      e.style.height = stops[i] - stops[i - 1] + 'px';
      way.append(e);
      pieces.push({ e, a: stops[i - 1], b: stops[i] });
    }
    for (const m of marks) m.at = mid(m);
    ask();
  }
  function target() {
    const room = document.documentElement.scrollHeight - innerHeight, part = room > 0 ? Math.min(1, scrollY / room) : 1;
    return Math.max(from, Math.min(to, scrollY - main.offsetTop + innerHeight * (0.3 + 0.55 * part)));
  }
  function step() {
    frame = 0;
    if (held()) return ask();
    const goal = still.matches ? to : target();
    if (tip === null) tip = from;
    const gap = goal - tip;
    // Far away after a jump: be there at once, less one screen.
    if (Math.abs(gap) > innerHeight * 1.5) tip = goal - Math.sign(gap) * innerHeight * 0.6;
    tip = still.matches || Math.abs(goal - tip) < 0.4 ? goal : tip + (goal - tip) * 0.14;
    if (Math.abs(gap) > 3 && (gap > 0) !== down) me.classList.toggle('down', down = gap > 0);
    me.style.transform = `translateY(${still.matches ? from : tip}px)`;
    for (const p of pieces) {
      const k = Math.max(0, Math.min(1, (tip - p.a) / (p.b - p.a)));
      if (k !== p.k) p.e.style.transform = `scaleY(${p.k = k})`;
    }
    for (const m of marks) if (!m.met && tip >= m.at - 24) { m.met = true; m.classList.add('met'); }
    if (tip !== goal) ask();
  }
  const ask = () => { if (!frame) frame = requestAnimationFrame(step); };
  const size = new ResizeObserver(lay);
  function route() {
    if (phone.matches) {
      removeEventListener('scroll', ask); size.disconnect(); cancelAnimationFrame(frame);
      frame = 0; tip = null; way.remove(); me.remove();
    } else { main.append(way, me); addEventListener('scroll', ask, { passive: true }); size.observe(main); }
  }
  route();
  phone.addEventListener('change', route);
  still.addEventListener('change', () => { if (!phone.matches) ask(); });

  // ---- things come in as one gets to them -----------------------------------------------------
  const coming = document.querySelectorAll('.hero > :not(.mark, h1), .hero-screens .same > div, section:not(.hero) h2, .words > :not(h2), section > .lead, .same > div, .rail > *, .drive, .clip, .wide > div, .lists h3, .lists li, .know > p, .island, .fetch, figcaption, details');
  const done = e => e.classList.add('done');
  if (!still.matches && 'IntersectionObserver' in window) {
    const eye = new IntersectionObserver(all => {
      let n = 0;
      for (const e of all) {
        if (!e.isIntersecting && e.boundingClientRect.top > 0) continue;
        eye.unobserve(e.target);
        if (e.boundingClientRect.bottom > 0) e.target.style.setProperty('--wait', Math.min(n++ * 70, 350) + 'ms');
        e.target.classList.add('seen');
        setTimeout(done, 1300, e.target);
      }
    }, { rootMargin: '0px 0px -5% 0px' });
    for (const e of coming) if (!e.closest('.in') && !e.querySelector('.in')) { e.classList.add('in'); eye.observe(e); }
    // Whatever goes wrong, the text is there.
    addEventListener('beforeprint', () => coming.forEach(e => e.classList.add('seen')));
  }

  // ---- numbers count up -----------------------------------------------------------------------
  const write = (e, n) => { e.textContent = n.toLocaleString('en-US'); };
  if (!still.matches) {
    const eye = new IntersectionObserver(all => {
      for (const { target: e, isIntersecting } of all) {
        if (!isIntersecting) continue;
        eye.unobserve(e);
        const goal = Number(e.dataset.to), begun = performance.now();
        requestAnimationFrame(function up(t) {
          const k = Math.max(0, Math.min(1, (t - begun) / 1100));
          write(e, Math.round(goal * (1 - (1 - k) ** 3)));
          if (k < 1) requestAnimationFrame(up);
        });
      }
    });
    for (const e of document.querySelectorAll('.count')) eye.observe(e);
  }

  /** Calls [draw] each frame while [e] can be seen. */
  function whileSeen(e, draw) {
    let on = false, id = 0, lost = 0, stop = 0;
    // The time held does not count: it goes on from where it was.
    const turn = t => { id = 0; if (on) { if (held()) stop ||= t; else { if (stop) { lost += t - stop; stop = 0; } draw(t - lost); } id = requestAnimationFrame(turn); } };
    new IntersectionObserver(all => { on = all[all.length - 1].isIntersecting; if (on && !id) id = requestAnimationFrame(turn); }).observe(e);
  }

  // ---- the capsule at work --------------------------------------------------------------------
  const gauge = document.querySelector('.gauge');
  if (gauge) {
    const far = gauge.querySelector('.g-far'), speed = gauge.querySelector('.g-speed');
    let left = 0, before = 0, rest = 0, said = 0;
    const put = (e, t) => { if (e.textContent !== t) e.textContent = t; };
    const drive = t => {
      const dt = Math.min(0.1, (t - before) / 1000);
      before = t;
      if (rest > 0) { rest -= dt; if (rest <= 0) left = 480; }
      else { left -= dt * 48; if (left <= 0) rest = 2.6; }
      const on = rest <= 0, x = (480 - left) / 480;
      const kmh = on ? 54 + 13 * Math.max(0, Math.sin(Math.min(1, Math.max(0, (x - 0.25) / 0.5)) * Math.PI)) + Math.sin(t / 700) : 54;
      gauge.classList.toggle('past', !on);
      gauge.classList.toggle('hot', on && Math.round(kmh) > 60);
      if (on) { const r = left >= 300 ? 50 : 10; put(far, String(Math.round(left / r) * r)); }
      if (t - said > 420) { said = t; put(speed, String(Math.round(kmh))); }
    };
    if (!still.matches) { left = 480; whileSeen(gauge, drive); }
  }

  // ---- Taiwan, made of the points -------------------------------------------------------------
  const canvas = document.querySelector('.island canvas');
  if (canvas && window.DOTS) {
    const g = canvas.getContext('2d'), { dots, coast } = window.DOTS, W = 119.25, E = 122.15, N = 25.42, S = 21.8, SQUASH = Math.cos(23.6 * Math.PI / 180);
    let w = 0, h = 0, k = 1, x0 = 0, begun = 0, colours = [], pings = [], soon = 0, whole = false;
    const X = lng => x0 + (lng - W) * SQUASH * k, Y = lat => (N - lat) * k;
    const read = () => { const s = getComputedStyle(document.documentElement); colours = ['--camera', '--enforcement', '--zone', '--quiet'].map(n => s.getPropertyValue(n).trim()); };
    let last = 0;
    function draw(t) {
      if (!w) return;
      last = t;
      begun ||= t;
      // A front goes from north to south and lights what it passes.
      const front = still.matches || whole ? 99 : (t - begun) / 1700 * (N - S + 0.5);
      if (front > N - S + 0.5) whole = true;
      g.clearRect(0, 0, w, h);
      g.save();
      g.beginPath(); g.rect(0, 0, w, Math.min(h, front * k)); g.clip();
      g.strokeStyle = colours[3]; g.globalAlpha = .35; g.lineWidth = 1; g.lineJoin = 'round';
      g.beginPath();
      for (const ring of coast) { ring.forEach(([lat, lng], i) => i ? g.lineTo(X(lng), Y(lat)) : g.moveTo(X(lng), Y(lat))); }
      g.stroke();
      g.restore();
      const size = Math.max(1.5, w / 260);
      for (const [lat, lng, kind] of dots) {
        const since = front - (N - lat);
        if (since <= 0) continue;
        const p = Math.min(1, since / 0.45);
        g.globalAlpha = 0.35 + 0.5 * p;
        g.fillStyle = colours[kind];
        g.beginPath(); g.arc(X(lng), Y(lat), size * (kind === 2 ? 1.5 : 1) * (p < 1 ? 1 + 2.4 * Math.sin(p * Math.PI) : 1), 0, 7); g.fill();
      }
      if (whole && !still.matches) {
        if (t > soon) { soon = t + 520; pings.push([dots[Math.floor(Math.random() * dots.length)], t]); }
        pings = pings.filter(p => t - p[1] < 1500);
        g.lineWidth = 2;
        for (const [[lat, lng, kind], at] of pings) {
          const p = (t - at) / 1500;
          g.globalAlpha = 1 - p; g.strokeStyle = colours[kind];
          g.beginPath(); g.arc(X(lng), Y(lat), size + p * w / 14, 0, 7); g.stroke();
        }
      }
      g.globalAlpha = 1;
    }
    new ResizeObserver(() => {
      const d = Math.min(2, devicePixelRatio || 1);
      w = canvas.clientWidth; h = canvas.clientHeight;
      canvas.width = w * d; canvas.height = h * d; g.setTransform(d, 0, 0, d, 0, 0);
      k = Math.min(h / (N - S), w / ((E - W) * SQUASH)); x0 = (w - (E - W) * SQUASH * k) / 2;
      read();
      if (still.matches || whole) draw(performance.now());
    }).observe(canvas);
    addEventListener('look', () => { read(); if (still.matches || last) draw(last); });
    if (!still.matches) whileSeen(canvas, draw);
  }
})();
