/* Roz Budget website: progressive enhancement only. Every section reads fine without this file. */
(() => {
  'use strict';

  const $ = (s, root = document) => root.querySelector(s);
  const $$ = (s, root = document) => Array.from(root.querySelectorAll(s));
  const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const finePointer = matchMedia('(hover: hover) and (pointer: fine)').matches;
  const ICONS = '/assets/img/icons.svg#';
  const hasIO = 'IntersectionObserver' in window;

  /** Calls fn once when el first comes into view (or right away without IntersectionObserver). */
  const onceVisible = (el, fn, rootMargin = '0px 0px -10% 0px') => {
    if (!el) return;
    if (!hasIO) { fn(); return; }
    const io = new IntersectionObserver((entries) => {
      if (entries.some((e) => e.isIntersecting)) { io.disconnect(); fn(); }
    }, { rootMargin });
    io.observe(el);
  };

  /** Toggles .is-off on elements while they are off screen, so their looping animations pause. */
  const pauseOffscreen = (els) => {
    if (!hasIO) return;
    const io = new IntersectionObserver((entries) => {
      for (const e of entries) e.target.classList.toggle('is-off', !e.isIntersecting);
    });
    els.forEach((el) => io.observe(el));
  };

  const pressed = (buttons, active) => buttons.forEach((b) => b.setAttribute('aria-pressed', String(b === active)));

  /* ---------- Header and menu ---------- */
  const header = $('[data-header]');
  if (header) {
    const onScroll = () => header.classList.toggle('is-scrolled', window.scrollY > 8);
    onScroll();
    addEventListener('scroll', onScroll, { passive: true });

    const btn = $('[data-menu]', header);
    const nav = $('.nav', header);
    if (btn && nav) {
      const setOpen = (open) => {
        btn.setAttribute('aria-expanded', String(open));
        nav.classList.toggle('is-open', open);
        header.classList.toggle('is-open', open);
      };
      btn.addEventListener('click', () => setOpen(btn.getAttribute('aria-expanded') !== 'true'));
      nav.addEventListener('click', (e) => { if (e.target.closest('a')) setOpen(false); });
      addEventListener('keydown', (e) => {
        if (e.key === 'Escape' && btn.getAttribute('aria-expanded') === 'true') { setOpen(false); btn.focus(); }
      });
      matchMedia('(min-width: 901px)').addEventListener('change', (e) => { if (e.matches) setOpen(false); });
    }

    const here = location.pathname.replace(/\.html$/, '').replace(/\/$/, '') || '/';
    $$('.nav__list a', header).forEach((a) => {
      const url = new URL(a.href, location.href);
      const path = url.pathname.replace(/\/$/, '') || '/';
      if (!url.hash && path === here) a.setAttribute('aria-current', 'page');
    });
  }

  /* ---------- Reveal on scroll ---------- */
  $$('[data-stagger]').forEach((group) => {
    const step = Number(group.dataset.stagger) || 80;
    $$(':scope > [data-reveal]', group).forEach((el, i) => el.style.setProperty('--d', `${i * step}ms`));
  });
  const reveals = $$('[data-reveal]');
  if (hasIO && !reduce) {
    const io = new IntersectionObserver((entries) => {
      for (const e of entries) {
        if (e.isIntersecting) { e.target.classList.add('is-in'); io.unobserve(e.target); }
      }
    }, { rootMargin: '0px 0px -10% 0px' });
    reveals.forEach((el) => io.observe(el));
  } else {
    reveals.forEach((el) => el.classList.add('is-in'));
  }
  addEventListener('beforeprint', () => reveals.forEach((el) => el.classList.add('is-in')));

  /* ---------- Cursor glow on cards ---------- */
  if (finePointer) {
    document.addEventListener('pointermove', (e) => {
      const card = e.target instanceof Element ? e.target.closest('.glow') : null;
      if (!card) return;
      const r = card.getBoundingClientRect();
      card.style.setProperty('--mx', `${(e.clientX - r.left).toFixed(0)}px`);
      card.style.setProperty('--my', `${(e.clientY - r.top).toFixed(0)}px`);
    }, { passive: true });
  }

  /* ---------- Hero: tilt, spotlight, particles ---------- */
  const hero = $('.hero');
  const stage = $('[data-stage]');
  const spot = $('.hero__spot');
  if (hero && stage && finePointer && !reduce) {
    let frame = 0;
    let px = 0;
    let py = 0;
    const apply = () => {
      frame = 0;
      stage.style.setProperty('--px', px.toFixed(3));
      stage.style.setProperty('--py', py.toFixed(3));
      if (spot) {
        spot.style.setProperty('--sx', `${((px + 1) * 50).toFixed(1)}%`);
        spot.style.setProperty('--sy', `${((py + 1) * 50).toFixed(1)}%`);
      }
    };
    hero.addEventListener('pointermove', (e) => {
      const r = hero.getBoundingClientRect();
      px = Math.max(-1, Math.min(1, ((e.clientX - r.left) / r.width) * 2 - 1));
      py = Math.max(-1, Math.min(1, ((e.clientY - r.top) / r.height) * 2 - 1));
      if (!frame) frame = requestAnimationFrame(apply);
    }, { passive: true });
    hero.addEventListener('pointerleave', () => { px = 0; py = 0; if (!frame) frame = requestAnimationFrame(apply); });
  }

  const canvas = $('[data-particles]');
  if (canvas && !reduce && canvas.getContext) {
    const ctx = canvas.getContext('2d');
    let w = 0;
    let h = 0;
    let parts = [];
    let running = false;
    let visible = true;
    let rafId = 0;
    let last = 0;
    const spawn = (anywhere) => ({
      x: Math.random() * w,
      y: anywhere ? Math.random() * h : h + 8,
      r: Math.random() * 1.5 + 0.4,
      vx: (Math.random() - 0.5) * 0.12,
      vy: -(Math.random() * 0.32 + 0.1),
      a: Math.random() * 0.55 + 0.15,
      t: Math.random() * Math.PI * 2,
      sky: Math.random() < 0.18,
    });
    const resize = () => {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      w = canvas.clientWidth;
      h = canvas.clientHeight;
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      const count = Math.round(Math.min(80, (w * h) / 17000));
      parts = Array.from({ length: count }, () => spawn(true));
    };
    const tick = (now) => {
      rafId = 0;
      if (!running) return;
      const dt = last ? Math.min(3, (now - last) / 16.7) : 1;
      last = now;
      ctx.clearRect(0, 0, w, h);
      for (const p of parts) {
        p.x += p.vx * dt;
        p.y += p.vy * dt;
        p.t += 0.03 * dt;
        if (p.y < -8) Object.assign(p, spawn(false));
        const fade = Math.min(1, p.y / (h * 0.3));
        const alpha = Math.max(0, p.a * (0.55 + 0.45 * Math.sin(p.t)) * fade);
        ctx.fillStyle = p.sky ? `rgba(56,189,248,${alpha.toFixed(3)})` : `rgba(185,243,74,${alpha.toFixed(3)})`;
        ctx.beginPath();
        ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2);
        ctx.fill();
      }
      rafId = requestAnimationFrame(tick);
    };
    const update = () => {
      const should = visible && !document.hidden;
      if (should && !running) { running = true; last = 0; rafId = requestAnimationFrame(tick); }
      if (!should && running) { running = false; if (rafId) cancelAnimationFrame(rafId); rafId = 0; }
    };
    if ('ResizeObserver' in window) new ResizeObserver(resize).observe(canvas); else resize();
    if (hasIO) new IntersectionObserver(([e]) => { visible = e.isIntersecting; update(); }).observe(canvas);
    document.addEventListener('visibilitychange', update);
    update();
  }

  pauseOffscreen($$('.hero, .ticker, .cats, .wall, .flow'));

  /* ---------- Add expense keypad demo ---------- */
  const pad = $('[data-keypad]');
  if (pad) {
    const exprEl = $('[data-kd-expr]', pad);
    const amountEl = $('[data-kd-amount]', pad);
    const catBox = $('[data-kd-cat]', pad);
    const catName = $('[data-kd-cat-name]', pad);
    const catGroup = $('[data-kd-cat-group]', pad);
    const catIcon = $('[data-kd-cat-icon]', pad);
    const toast = $('[data-kd-toast]', pad);
    const chips = $$('.kchip', pad);
    const keys = new Map($$('[data-k]', pad).map((b) => [b.dataset.k, b]));
    const saveBtn = keys.get('save');
    const nf = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 });
    const MAX_DIGITS = 7;
    const MAX_TERMS = 8;

    let terms = ['450', '120'];
    let chip = chips.find((c) => c.getAttribute('aria-pressed') === 'true') || null;
    let toastTimer = 0;

    const termValue = (t) => (t === '' || t === '.' ? 0 : Number(t));
    const showTerm = (t) => {
      if (t === '') return '';
      const [int, frac] = t.split('.');
      const head = nf.format(Number(int || '0'));
      return frac === undefined ? head : `${head}.${frac}`;
    };
    const total = () => terms.reduce((sum, t) => sum + termValue(t), 0);

    const render = () => {
      const sum = Math.round(total() * 100) / 100;
      exprEl.textContent = terms.length > 1 ? terms.map(showTerm).join(' + ').trimEnd() : '';
      amountEl.textContent = `Rs ${terms.length === 1 && terms[0] !== '' ? showTerm(terms[0]) : nf.format(sum)}`;
      amountEl.classList.remove('is-bump');
      void amountEl.offsetWidth;
      amountEl.classList.add('is-bump');
      saveBtn.disabled = !(sum > 0 && chip);
    };

    const setChip = (next) => {
      chip = next;
      pressed(chips, next);
      catBox.classList.toggle('is-empty', !next);
      catName.textContent = next ? next.dataset.cat : 'Choose a category';
      catGroup.textContent = next ? next.dataset.group : 'Suggested below';
      const colour = next ? [...next.classList].find((c) => c.startsWith('c-')) : 'c-slate';
      catIcon.className = `kd__cat-icon ${colour}`;
      $('use', catIcon).setAttribute('href', ICONS + (next ? next.dataset.icon : 'category'));
      saveBtn.disabled = !(total() > 0 && next);
    };

    const showToast = (text) => {
      toast.textContent = '';
      toast.append(document.createTextNode(text), Object.assign(document.createElement('span'), { textContent: 'Undo' }));
      toast.classList.add('is-on');
      clearTimeout(toastTimer);
      toastTimer = setTimeout(() => toast.classList.remove('is-on'), 2600);
    };

    const press = (k) => {
      const i = terms.length - 1;
      const cur = terms[i];
      const digits = cur.replace('.', '').length;
      switch (k) {
        case 'back':
          if (cur !== '') terms[i] = cur.slice(0, -1);
          else if (terms.length > 1) terms.pop();
          break;
        case 'plus':
          if (cur !== '' && cur !== '.' && terms.length < MAX_TERMS) terms.push('');
          break;
        case 'dot':
          if (!cur.includes('.')) terms[i] = (cur === '' ? '0' : cur) + '.';
          break;
        case 'save': {
          const sum = Math.round(total() * 100) / 100;
          if (!(sum > 0 && chip)) return;
          showToast(`Saved Rs ${nf.format(sum)} · ${chip.dataset.cat}`);
          terms = [''];
          break;
        }
        default: {
          if (cur.includes('.') && cur.split('.')[1].length + k.length > 2) return;
          if (!cur.includes('.') && digits + k.length > MAX_DIGITS) return;
          if ((cur === '' || cur === '0') && (k === '0' || k === '00')) { terms[i] = '0'; break; }
          terms[i] = cur === '0' ? k.replace(/^0+/, '') || '0' : cur + k;
        }
      }
      render();
    };

    const flash = (el) => {
      el.classList.add('is-pressed');
      setTimeout(() => el.classList.remove('is-pressed'), 140);
    };

    // A short demo plays until the visitor touches the keypad.
    let demoOn = !reduce;
    let demoTimer = 0;
    let demoVisible = false;
    const scripts = [
      ['4', '5', '0', 'plus', '1', '2', '0', 'Restaurants', 'save'],
      ['3', '2', '0', '0', 'Fuel', 'save'],
      ['8', '5', '0', 'plus', '2', '4', '0', 'Supermarkets', 'save'],
      ['1', '2', '5', '0', 'Office lunch', 'save'],
    ];
    let script = 0;
    let step = -1;
    const stopDemo = () => {
      if (!demoOn) return;
      demoOn = false;
      clearTimeout(demoTimer);
      toast.setAttribute('aria-live', 'polite');
    };
    const runDemo = () => {
      demoTimer = 0;
      if (!demoOn || !demoVisible) return;
      if (step === -1) {
        terms = [''];
        setChip(null);
        render();
        step = 0;
        demoTimer = setTimeout(runDemo, 700);
        return;
      }
      const s = scripts[script][step];
      const chipEl = chips.find((c) => c.dataset.cat === s);
      if (chipEl) { flash(chipEl); setChip(chipEl); } else { flash(keys.get(s)); press(s); }
      step += 1;
      if (step >= scripts[script].length) {
        step = -1;
        script = (script + 1) % scripts.length;
        demoTimer = setTimeout(runDemo, 2600);
      } else {
        demoTimer = setTimeout(runDemo, s === 'plus' || chipEl ? 520 : 300);
      }
    };
    if (hasIO && demoOn) {
      new IntersectionObserver(([e]) => {
        demoVisible = e.isIntersecting;
        if (demoVisible && demoOn && !demoTimer) demoTimer = setTimeout(runDemo, 900);
        if (!demoVisible) { clearTimeout(demoTimer); demoTimer = 0; }
      }, { threshold: 0.5 }).observe(pad);
    } else {
      toast.setAttribute('aria-live', 'polite');
    }
    pad.addEventListener('pointerdown', stopDemo);
    pad.addEventListener('focusin', stopDemo);

    pad.addEventListener('click', (e) => {
      const key = e.target.closest('[data-k]');
      const c = e.target.closest('.kchip');
      if (key && !key.disabled) { stopDemo(); press(key.dataset.k); }
      if (c) { stopDemo(); setChip(c === chip ? null : c); }
    });
    pad.addEventListener('keydown', (e) => {
      if (e.target.closest('.kchip') && (e.key === 'Enter' || e.key === ' ')) return;
      const map = { Backspace: 'back', '+': 'plus', '.': 'dot', Enter: 'save' };
      const k = /^[0-9]$/.test(e.key) ? e.key : map[e.key];
      if (!k || e.metaKey || e.ctrlKey || e.altKey) return;
      if (e.key === 'Enter' && e.target.closest('[data-k]')) return;
      e.preventDefault();
      stopDemo();
      const el = keys.get(k);
      if (el) flash(el);
      press(k);
    });

    render();
    setChip(chip);
  }

  /* ---------- Totals by period ---------- */
  const periods = $('[data-periods]');
  if (periods) {
    const bars = $('[data-bars]', periods);
    const avgLine = $('[data-avg]', periods);
    const avgLabel = $('[data-avg-label]', periods);
    const statAvg = $('[data-stat-avg]', periods);
    const statHigh = $('[data-stat-high]', periods);
    const statLow = $('[data-stat-low]', periods);
    const buttons = $$('[data-p]', periods);
    const nf = new Intl.NumberFormat('en-US');
    const rs = (n) => `Rs ${nf.format(Math.round(n))}`;

    // Deterministic made-up numbers, so every visitor sees the same chart.
    const rng = (seed) => () => {
      seed = (seed + 0x6d2b79f5) | 0;
      let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
    const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
    const series = {
      day: () => {
        const r = rng(7);
        return Array.from({ length: 14 }, (_, i) => {
          const day = 6 + i;
          const weekend = day % 7 === 5 || day % 7 === 6;
          const v = (weekend ? 15500 : 9000) * (0.55 + r() * 0.9);
          return { label: String(day), long: `${day} Dec`, v: i === 13 ? 4120 : v };
        });
      },
      week: () => {
        const r = rng(11);
        return Array.from({ length: 12 }, (_, i) => ({ label: `W${40 + i}`, long: `Week ${40 + i}`, v: i === 11 ? 31200 : 62000 + r() * 26000 }));
      },
      weekend: () => {
        const r = rng(23);
        const starts = ['3 Oct', '10 Oct', '17 Oct', '24 Oct', '31 Oct', '7 Nov', '14 Nov', '21 Nov', '28 Nov', '5 Dec', '12 Dec', '19 Dec'];
        return starts.map((d, i) => ({ label: d.split(' ')[0], long: `Weekend of ${d}`, v: i === 11 ? 9930 : 14000 + r() * 19000 }));
      },
      month: () => [307750, 316180, 332050, 298760, 361300, 284190, 360880, 280790, 256650, 321440, 290560, 213850]
        .map((v, i) => ({ label: months[i], long: `${months[i]} 2026`, v })),
      quarter: () => [[1, 2025, 905400], [2, 2025, 948200], [3, 2025, 921700], [4, 2025, 1003900], [1, 2026, 955980], [2, 2026, 944250], [3, 2026, 898320], [4, 2026, 825850]]
        .map(([q, y, v]) => ({ label: `Q${q} ’${String(y).slice(2)}`, long: `Q${q} ${y}`, v })),
      year: () => [[2022, 3412600], [2023, 3598900], [2024, 3802300], [2025, 3779200], [2026, 3624400]]
        .map(([y, v]) => ({ label: String(y), long: String(y), v })),
    };
    const noun = { day: 'day', week: 'week', weekend: 'weekend', month: 'month', quarter: 'quarter', year: 'year' };

    let shown = false;
    let current = 'month';
    const draw = (kind) => {
      current = kind;
      const data = series[kind]();
      const finished = data.slice(0, -1);
      const max = Math.max(...data.map((d) => d.v)) * 1.08;
      const avg = finished.reduce((s, d) => s + d.v, 0) / finished.length;
      const high = finished.reduce((a, b) => (b.v > a.v ? b : a));
      const low = finished.reduce((a, b) => (b.v < a.v ? b : a));
      bars.textContent = '';
      bars.setAttribute('aria-label', `Total per ${noun[kind]}, made-up numbers`);
      const fills = [];
      data.forEach((d, i) => {
        const li = document.createElement('li');
        const bar = document.createElement('span');
        bar.className = 'bar';
        if (i === data.length - 1) bar.classList.add('is-running');
        else if (d === high) bar.classList.add('is-high');
        else if (d === low) bar.classList.add('is-low');
        bar.dataset.tip = `${d.long} · ${rs(d.v)}${i === data.length - 1 ? ' so far' : ''}`;
        bar.style.setProperty('--i', String(i));
        bar.style.setProperty('--h', '0');
        const fill = document.createElement('span');
        fill.className = 'bar__fill';
        const label = document.createElement('span');
        label.className = 'bar__label';
        label.setAttribute('aria-hidden', 'true');
        label.textContent = d.label;
        const sr = document.createElement('span');
        sr.className = 'sr-only';
        sr.textContent = bar.dataset.tip;
        bar.append(fill, label, sr);
        li.append(bar);
        bars.append(li);
        fills.push([bar, d.v / max]);
      });
      avgLabel.textContent = `Average per finished ${noun[kind]}`;
      statAvg.textContent = rs(avg);
      const named = (d) => [Object.assign(document.createElement('span'), { textContent: d.long }), document.createTextNode(rs(d.v))];
      statHigh.replaceChildren(...named(high));
      statLow.replaceChildren(...named(low));
      const grow = () => {
        fills.forEach(([bar, hgt]) => bar.style.setProperty('--h', hgt.toFixed(4)));
        avgLine.style.setProperty('--avg', (avg / max).toFixed(4));
      };
      if (shown) requestAnimationFrame(() => requestAnimationFrame(grow));
      return grow;
    };
    const firstGrow = draw(current);
    onceVisible(periods, () => { shown = true; requestAnimationFrame(firstGrow); }, '0px 0px -20% 0px');
    buttons.forEach((b) => b.addEventListener('click', () => {
      if (b.dataset.p === current) return;
      pressed(buttons, b);
      draw(b.dataset.p);
    }));
  }

  /* ---------- Insights story ---------- */
  const story = $('[data-story]');
  if (story) {
    const steps = $$('[data-step]', story);
    const imgs = $$('.story__screens img', story);
    const scan = $('.scan', story);
    const num = $('[data-story-num]', story);
    let current = -1;
    const activate = (i) => {
      if (i === current || i < 0) return;
      imgs.forEach((img, k) => {
        img.classList.toggle('was-active', k === current);
        img.classList.remove('is-active');
      });
      void imgs[i].offsetWidth;
      imgs[i].classList.add('is-active');
      steps.forEach((s, k) => s.classList.toggle('is-active', k === i));
      if (num) num.textContent = String(i + 1).padStart(2, '0');
      if (scan && !reduce && current !== -1) {
        scan.classList.remove('is-running');
        void scan.offsetWidth;
        scan.classList.add('is-running');
      }
      current = i;
    };
    activate(0);
    if (hasIO) {
      const io = new IntersectionObserver((entries) => {
        for (const e of entries) if (e.isIntersecting) activate(steps.indexOf(e.target));
      }, { rootMargin: '-45% 0px -45% 0px' });
      steps.forEach((s) => io.observe(s));
    }
  }

  /* ---------- Widgets: launcher theme ---------- */
  const hs = $('[data-hs]');
  const hsButtons = $$('[data-hs-theme]');
  if (hs && hsButtons.length) {
    hsButtons.forEach((b) => b.addEventListener('click', () => {
      hs.dataset.theme = b.dataset.hsTheme;
      pressed(hsButtons, b);
    }));
  }

  /* ---------- Light and dark comparison ---------- */
  const cmp = $('[data-compare]');
  if (cmp) {
    const screen = $('.phone__screen', cmp);
    const range = $('.compare__range', cmp);
    let touched = false;
    const set = (v) => {
      const pct = Math.max(0, Math.min(100, v));
      screen.style.setProperty('--split', `${pct.toFixed(2)}%`);
      range.value = String(Math.round(pct));
    };
    const fromPointer = (e) => {
      const r = screen.getBoundingClientRect();
      set(((e.clientX - r.left) / r.width) * 100);
    };
    screen.addEventListener('pointerdown', (e) => {
      touched = true;
      screen.setPointerCapture(e.pointerId);
      fromPointer(e);
    });
    screen.addEventListener('pointermove', (e) => { if (screen.hasPointerCapture(e.pointerId)) fromPointer(e); });
    range.addEventListener('input', () => { touched = true; set(Number(range.value)); });
    set(50);
    if (!reduce) {
      onceVisible(cmp, () => {
        const start = performance.now();
        const frames = [[0, 50], [700, 22], [1500, 78], [2200, 50]];
        const ease = (t) => (t < 0.5 ? 4 * t * t * t : 1 - (-2 * t + 2) ** 3 / 2);
        const step = (now) => {
          if (touched) return;
          const t = now - start;
          for (let k = 1; k < frames.length; k++) {
            const [t1, v1] = frames[k];
            const [t0, v0] = frames[k - 1];
            if (t <= t1) { set(v0 + (v1 - v0) * ease((t - t0) / (t1 - t0))); requestAnimationFrame(step); return; }
          }
          set(50);
        };
        setTimeout(() => requestAnimationFrame(step), 500);
      }, '0px 0px -25% 0px');
    }
  }

  /* ---------- Payday months ---------- */
  const fmtDay = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' });
  const today = new Date();
  const payday = $('[data-payday]');
  if (payday) {
    const input = $('input[type="range"]', payday);
    const out = $('[data-payday-out]', payday);
    const from = $('[data-payday-from]', payday);
    const to = $('[data-payday-to]', payday);
    const update = () => {
      const s = Number(input.value);
      const y = today.getFullYear();
      const m = today.getMonth() - (today.getDate() >= s ? 0 : 1);
      const start = new Date(y, m, s);
      const end = new Date(y, m + 1, s - 1);
      out.textContent = String(s);
      from.textContent = fmtDay.format(start);
      to.textContent = fmtDay.format(end);
      input.style.setProperty('--fill', `${(((s - 1) / 27) * 100).toFixed(1)}%`);
      input.setAttribute('aria-valuetext', `Day ${s}: ${fmtDay.format(start)} to ${fmtDay.format(end)}`);
    };
    input.addEventListener('input', update);
    update();
  }

  /* ---------- Financial year ---------- */
  const fy = $('[data-fy]');
  if (fy) {
    const buttons = $$('[data-m]', fy);
    const out = $('[data-fy-out]', fy);
    const fmt = new Intl.DateTimeFormat('en-GB', { month: 'short', year: 'numeric' });
    const update = (b) => {
      pressed(buttons, b);
      const m = Number(b.dataset.m);
      const y = today.getFullYear() - (today.getMonth() >= m ? 0 : 1);
      const start = new Date(y, m, 1);
      const end = new Date(y, m + 11, 1);
      out.textContent = `${fmt.format(start)} – ${fmt.format(end)}`;
    };
    buttons.forEach((b) => b.addEventListener('click', () => update(b)));
    update(buttons.find((b) => b.getAttribute('aria-pressed') === 'true') || buttons[0]);
  }

  /* ---------- Digit grouping and currency symbol ---------- */
  const grouping = $('[data-grouping]');
  if (grouping) {
    const out = $('[data-group-out]', grouping);
    const groups = { g: $$('[data-g]', grouping), s: $$('[data-s]', grouping), dec: $$('[data-dec]', grouping) };
    const state = { g: 'en-IN', s: 'Rs', dec: 0 };
    const render = () => {
      const n = new Intl.NumberFormat(state.g, { minimumFractionDigits: state.dec, maximumFractionDigits: state.dec }).format(1250000);
      out.textContent = state.s.length > 1 ? `${state.s} ${n}` : `${state.s}${n}`;
      out.classList.remove('is-swap');
      void out.offsetWidth;
      out.classList.add('is-swap');
    };
    Object.entries(groups).forEach(([key, buttons]) => buttons.forEach((b) => b.addEventListener('click', () => {
      pressed(buttons, b);
      state[key] = key === 'dec' ? Number(b.dataset.dec) : b.dataset[key];
      render();
    })));
  }

  /* ---------- Weekend days ---------- */
  const weekend = $('[data-weekend]');
  if (weekend) {
    const buttons = $$('[data-d]', weekend);
    const out = $('[data-weekend-out]', weekend);
    const names = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
    const update = () => {
      const on = buttons.filter((b) => b.getAttribute('aria-pressed') === 'true').map((b) => names[Number(b.dataset.d)]);
      const list = on.length > 1 ? `${on.slice(0, -1).join(', ')} and ${on[on.length - 1]}` : on[0];
      out.textContent = on.length ? `Weekend: ${list}` : 'No weekend days';
    };
    buttons.forEach((b) => b.addEventListener('click', () => {
      b.setAttribute('aria-pressed', String(b.getAttribute('aria-pressed') !== 'true'));
      update();
    }));
    update();
  }

  /* ---------- Keypad layout ---------- */
  const layout = $('[data-layout]');
  if (layout) {
    const buttons = $$('[data-layout-btn]', layout);
    const mini = $('[data-minipad]', layout);
    buttons.forEach((b) => b.addEventListener('click', () => {
      pressed(buttons, b);
      mini.classList.toggle('is-calc', b.dataset.layoutBtn === 'calc');
    }));
  }

  /* ---------- Backup frequency ---------- */
  const freqButtons = $$('[data-freq]');
  const freqOut = $('[data-freq-out]');
  freqButtons.forEach((b) => b.addEventListener('click', () => {
    pressed(freqButtons, b);
    if (freqOut) freqOut.textContent = b.dataset.freq;
  }));

  /* ---------- Counting stats ---------- */
  if (!reduce) {
    $$('[data-count]').forEach((el) => {
      const target = Number(el.dataset.count);
      const decimals = (el.dataset.count.split('.')[1] || '').length;
      el.textContent = (0).toFixed(decimals);
      onceVisible(el, () => {
        const start = performance.now();
        const dur = 1400;
        const step = (now) => {
          const t = Math.min(1, (now - start) / dur);
          const eased = 1 - (1 - t) ** 4;
          el.textContent = (target * eased).toFixed(decimals);
          if (t < 1) requestAnimationFrame(step);
        };
        requestAnimationFrame(step);
      });
    });
  }

  /* ---------- Where your data goes: wires ---------- */
  const flow = $('[data-flow]');
  if (flow) {
    const svg = $('.flow__wires', flow);
    const hub = $('.flow__phone', flow);
    const nodes = $$('[data-wire]', flow);
    const cross = $('[data-wire-x]', flow);
    const draw = () => {
      if (getComputedStyle(svg).display === 'none') { flow.classList.remove('is-wired'); return; }
      const fr = flow.getBoundingClientRect();
      const hr = hub.getBoundingClientRect();
      const cx = hr.left + hr.width / 2 - fr.left;
      const cy = hr.top + hr.height / 2 - fr.top;
      svg.setAttribute('viewBox', `0 0 ${fr.width.toFixed(1)} ${fr.height.toFixed(1)}`);
      nodes.forEach((n) => {
        const r = n.getBoundingClientRect();
        const onLeft = r.left + r.width / 2 - fr.left < cx;
        const sx = onLeft ? cx - hr.width / 2 : cx + hr.width / 2;
        const ex = onLeft ? r.right - fr.left : r.left - fr.left;
        const ey = r.top + r.height / 2 - fr.top;
        const mx = (sx + ex) / 2;
        const path = svg.getElementById ? svg.getElementById(n.dataset.wire) : $(`#${n.dataset.wire}`, svg);
        path.setAttribute('d', `M${sx.toFixed(1)} ${cy.toFixed(1)} C ${mx.toFixed(1)} ${cy.toFixed(1)}, ${mx.toFixed(1)} ${ey.toFixed(1)}, ${ex.toFixed(1)} ${ey.toFixed(1)}`);
        if (n.dataset.wire === 'w-none' && cross) {
          const p = path.getPointAtLength(path.getTotalLength() / 2);
          cross.setAttribute('transform', `translate(${p.x.toFixed(1)} ${p.y.toFixed(1)})`);
        }
      });
      flow.classList.add('is-wired');
    };
    if ('ResizeObserver' in window) new ResizeObserver(() => requestAnimationFrame(draw)).observe(flow);
    else draw();
    if (reduce && svg.pauseAnimations) svg.pauseAnimations();
  }

  /* ---------- Copy the email address ---------- */
  $$('[data-copy]').forEach((btn) => {
    const label = $('[data-copy-label]', btn);
    const original = label.textContent;
    let timer = 0;
    btn.addEventListener('click', async () => {
      try {
        await navigator.clipboard.writeText(btn.dataset.copy);
        label.textContent = 'Copied to clipboard';
      } catch {
        label.textContent = btn.dataset.copy;
      }
      clearTimeout(timer);
      timer = setTimeout(() => { label.textContent = original; }, 2400);
    });
  });

  /* ---------- Document pages: table of contents ---------- */
  const toc = $('[data-toc]');
  if (toc) {
    const links = $$('a[href^="#"]', toc);
    const targets = links.map((a) => document.getElementById(decodeURIComponent(a.hash.slice(1)))).filter(Boolean);
    let frame = 0;
    let shown = -1;
    const update = () => {
      frame = 0;
      const line = window.innerHeight * 0.28;
      let active = 0;
      targets.forEach((t, i) => { if (t.getBoundingClientRect().top < line) active = i; });
      links.forEach((a, i) => (i === active ? a.setAttribute('aria-current', 'true') : a.removeAttribute('aria-current')));
      const list = links[active] && links[active].closest('ol');
      if (list && list.scrollWidth > list.clientWidth && active !== shown) {
        shown = active;
        list.scrollTo({ left: Math.max(0, links[active].offsetLeft - 24), behavior: reduce ? 'auto' : 'smooth' });
      }
    };
    addEventListener('scroll', () => { if (!frame) frame = requestAnimationFrame(update); }, { passive: true });
    update();
  }
})();
