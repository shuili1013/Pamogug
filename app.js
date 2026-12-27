// Language, day and night, the pictures that go with them, and the bar: the same on every page.
(() => {
  const { narrow, shot, still } = Pics, root = document.documentElement, asked = new URLSearchParams(location.search), local = location.protocol === 'file:';
  const kept = key => { try { return localStorage.getItem('pamogug-' + key); } catch { return null; } };
  const keep = (key, value) => { try { localStorage.setItem('pamogug-' + key, value); } catch { /* not allowed here */ } };
  const dark = matchMedia('(prefers-color-scheme: dark)'), calm = matchMedia('(prefers-reduced-motion: reduce)');
  const TITLE = { zh: document.title, en: root.dataset.titleEn || document.body.dataset.titleEn };

  let lang = asked.get('lang') || kept('lang');
  if (lang !== 'en') lang = 'zh';
  let theme = asked.get('theme') || kept('theme');
  if (theme !== 'day' && theme !== 'night') theme = null;
  const now = () => theme || (dark.matches ? 'night' : 'day');

  // ---- pictures: a still first, and the moving one once it comes near ------------------------
  let circle = null;
  const near = new Set(), pictures = [...document.querySelectorAll('img[data-shot]')], ready = new Map();
  /** Loads and decodes a picture before it is shown; true once it can be shown without a gap. */
  function fetchAhead(src) {
    if (!ready.has(src)) {
      const i = new Image(), one = { i, done: false };
      i.src = src;
      one.wait = i.decode().then(() => { one.done = true; }, () => ready.delete(src));
      ready.set(src, one);
    }
    return ready.get(src);
  }
  const seen = (i, more) => { const r = i.getBoundingClientRect(); return r.bottom > -more && r.top < innerHeight + more; };
  function dress(i) {
    // On a narrow screen the moving one is a WebP: a sixth of the bytes.
    const at = still(i, now()), moves = 'gif' in i.dataset && near.has(i) && !calm.matches;
    const src = !moves ? at : narrow.matches && 'small' in i.dataset ? shot(i, '-small', now()) : at.replace('.webp', '.gif');
    i.dataset.want = src;
    const has = i.getAttribute('src');
    if (has === src) return;
    const put = s => { if (i.dataset.want === src) i.src = s; };
    // What is not to be seen loads when one comes to it. What is keeps its old picture until the new one is decoded.
    if (has !== at) {
      const next = has && i.complete && seen(i, 300) ? fetchAhead(at) : null;
      if (!next || next.done) i.src = at; else next.wait.then(() => { if (i.dataset.want === src && i.getAttribute('src') !== src) i.src = at; });
    }
    // The moving one waits until the circle of day and night has passed.
    if (moves) Promise.resolve(circle?.finished).catch(() => {}).then(() => setTimeout(() => { if (i.dataset.want === src) fetchAhead(src).wait.then(() => put(src)); }, 150));
  }
  if ('IntersectionObserver' in window) {
    const eye = new IntersectionObserver(all => {
      for (const e of all) { if (e.isIntersecting) near.add(e.target); else near.delete(e.target); dress(e.target); }
    }, { rootMargin: '350px 0px' });
    for (const i of pictures) if ('gif' in i.dataset) eye.observe(i);
  }
  for (const m of [calm, narrow]) m.addEventListener('change', () => pictures.forEach(dress));

  const tell = () => dispatchEvent(new CustomEvent('look', { detail: { lang, night: now() === 'night' } }));
  /** The links between files on a disk, where not every browser remembers, say language and colours as well. */
  function links() {
    if (local) for (const a of document.querySelectorAll('a[href]')) {
      const m = /^(\w+\.html)(?:\?[^#]*)?(#.*)?$/.exec(a.getAttribute('href'));
      if (m) a.setAttribute('href', m[1] + '?lang=' + lang + (theme ? '&theme=' + theme : '') + (m[2] || ''));
    }
  }
  /** Only the colours. */
  function recolour() {
    root.dataset.theme = now();
    pictures.forEach(dress);
    links();
    tell();
  }
  function show() {
    root.lang = lang === 'en' ? 'en' : 'zh-Hant';
    root.dataset.theme = now();
    if (TITLE.en) document.title = TITLE[lang];
    for (const e of document.querySelectorAll('[data-label-en]')) {
      e.dataset.labelZh ??= e.getAttribute('aria-label');
      e.setAttribute('aria-label', lang === 'en' ? e.dataset.labelEn : e.dataset.labelZh);
    }
    for (const e of document.querySelectorAll('[data-title-en]:not(body)')) {
      e.dataset.titleZh ??= e.title;
      e.title = lang === 'en' ? e.dataset.titleEn : e.dataset.titleZh;
    }
    name();
    document.getElementById('lang').setAttribute('aria-label', lang === 'en' ? '切換成中文' : 'Switch to English');
    for (const i of pictures) {
      dress(i);
      i.dataset.altZh ??= i.alt;
      i.alt = lang === 'en' ? i.dataset.altEn : i.dataset.altZh;
    }
    links();
    tell();
  }

  // ---- the menu on a phone ----------------------------------------------------------------------
  const lines = document.getElementById('lines'), menu = document.getElementById('menu'), wide = matchMedia('(min-width: 800px)'), isOpen = () => root.classList.contains('menu-open');
  function name() { lines.setAttribute('aria-label', lines.dataset[isOpen() ? 'close' : 'open'].split('|')[lang === 'en' ? 1 : 0]); }
  /** Opens or closes it. [back]: the focus goes back to the three lines. */
  function fold(open, back = true) {
    if (open === isOpen()) return;
    root.classList.toggle('menu-open', open);
    lines.setAttribute('aria-expanded', String(open));
    document.querySelector('main').inert = open;
    name();
    if (open) menu.querySelector('a').focus({ preventScroll: true }); else if (back) lines.focus({ preventScroll: true });
  }
  lines.addEventListener('click', () => fold(!isOpen()));
  menu.addEventListener('click', e => {
    const a = e.target.closest('a');
    if (!a || !isOpen()) return;
    // The page one is on already only needs the menu to go.
    if (a.hasAttribute('aria-current')) { e.preventDefault(); fold(false); }
    else if (!e.ctrlKey && !e.metaKey && !e.shiftKey) fold(false, false);
  });
  // The dimmed page belongs to the bar.
  document.querySelector('.bar').addEventListener('click', e => { if (e.target === e.currentTarget) fold(false); });
  document.addEventListener('keydown', e => {
    if (!isOpen()) return;
    if (e.key === 'Escape') { e.stopPropagation(); fold(false); }
    if (e.key !== 'Tab') return;
    const all = [lines, ...menu.querySelectorAll('a, button')], at = all.indexOf(document.activeElement);
    e.preventDefault();
    all[(at + (e.shiftKey ? -1 : 1) + all.length) % all.length].focus();
  }, true);
  wide.addEventListener('change', () => fold(false, false));
  addEventListener('pagehide', () => fold(false, false));

  // ---- day and night ---------------------------------------------------------------------------
  // The new colours spread from the button in a circle. All that takes time comes before its first frame: the pictures in view
  // are decoded from the moment the pointer is on the button, and texts, pictures and canvases change in one go. While the
  // circle grows (class "dye") nothing else on the page moves: see motion.js, drive.js and map.js.
  const button = document.getElementById('theme'), opposite = look => look === 'night' ? 'day' : 'night';
  const ahead = look => Promise.all(pictures.filter(i => seen(i, 0)).map(i => fetchAhead(still(i, look)).wait));
  for (const e of ['pointerenter', 'pointerdown', 'focus']) button.addEventListener(e, () => ahead(opposite(now())));
  const frame = () => new Promise(requestAnimationFrame);
  function change(look) { theme = look; keep('theme', look); recolour(); }
  async function spread(look) {
    root.classList.add('switching');
    if (calm.matches || !document.startViewTransition || document.hidden) change(look);
    else {
      const r = button.querySelector('svg').getBoundingClientRect(), x = r.left + r.width / 2, y = r.top + r.height / 2, at = ` at ${x}px ${y}px)`;
      root.style.setProperty('--dye', 'circle(1px' + at);
      root.classList.add('dye');
      circle = document.startViewTransition(() => change(look));
      let grow;
      try {
        await circle.ready;
        // Held at its first pixel by the style until the new page has been painted once.
        grow = root.animate({ clipPath: ['circle(1px' + at, `circle(${Math.ceil(Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y)))}px` + at] },
          { duration: 500, easing: 'cubic-bezier(.45, 0, .35, 1)', fill: 'both', pseudoElement: '::view-transition-new(root)' });
        grow.pause();
        await frame(); await frame();
        grow.play();
      } catch { /* skipped by the next click: the new colours are there */ }
      await circle.finished.catch(() => {});
      grow?.cancel();
      circle = null;
      root.classList.remove('dye');
    }
    await frame(); await frame();
    root.classList.remove('switching');
  }
  // A click during the circle ends it and turns back: what counts is what the last click asked for.
  let goal = null;
  button.addEventListener('click', async () => {
    const running = goal !== null;
    goal = opposite(goal ?? now());
    if (running) { circle?.skipTransition(); return; }
    while (goal !== now()) {
      const look = goal;
      await Promise.race([ahead(look), new Promise(ok => setTimeout(ok, 250))]);
      if (look === goal) await spread(look);
    }
    goal = null;
  });
  document.getElementById('lang').addEventListener('click', () => {
    // The text above changes its height with the language: stay at what is being read.
    const seen = [...document.querySelectorAll('main section')].find(s => s.getBoundingClientRect().bottom > innerHeight / 3);
    const part = seen && (innerHeight / 3 - seen.getBoundingClientRect().top) / seen.offsetHeight;
    lang = lang === 'en' ? 'zh' : 'en';
    keep('lang', lang);
    show();
    if (seen && scrollY > 0) scrollTo({ top: scrollY + seen.getBoundingClientRect().top + part * seen.offsetHeight - innerHeight / 3, behavior: 'instant' });
  });
  dark.addEventListener('change', recolour);
  addEventListener('DOMContentLoaded', show);
  addEventListener('storage', e => { if (e.key === 'pamogug-lang' && e.newValue) lang = e.newValue; else if (e.key === 'pamogug-theme' && e.newValue) theme = e.newValue; else return; show(); });
  show();

  // A change of page that cannot be shown smoothly is just a change of page.
  for (const n of ['pageswap', 'pagereveal']) addEventListener(n, e => e.viewTransition?.ready.catch(() => {}));

  const bar = document.querySelector('.bar');
  // The hairline under the bar comes once something passes below it.
  const under = () => bar.classList.toggle('below', scrollY > 4 || document.body.classList.contains('whole'));
  addEventListener('scroll', under, { passive: true });
  under();
})();
