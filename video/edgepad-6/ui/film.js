// The four films: one canvas, a pure function of time. Scenes, words and cue beats come from cuts.json (window.CUT.data);
// this file draws them. Beats are the only clock: t = beat * 60 / bpm.
(function () {
  const { clamp, lerp, ease, easeOut, seg, rr, fillRR, text, measure, icon, rgba } = EP;
  const CUT = window.CUT;
  const F = CUT.data;
  const B = 60 / F.bpm;
  const W = CUT.w, H = CUT.h, TALL = CUT.shape === 'portrait';
  const PAL = EP.palette(0);
  const BLUE = '#4DA3FF', INK = '#F2F3F5', GREY = '#9A9CA3', GROUND = '#1E2026';
  const S = EP.screens;
  const PI = Math.PI;

  const canvas = document.getElementById('film-canvas');
  const main = canvas.getContext('2d');
  const buffer = (w, h) => {
    const c = document.createElement('canvas');
    c.width = w;
    c.height = h;
    return [c, c.getContext('2d')];
  };
  const [phoneA, pa] = buffer(1600, 720);
  const [phoneB, pb] = buffer(1600, 720);
  const [lapA, la] = buffer(1280, 800);
  const [lapB, lb2] = buffer(1280, 800);

  // ---- laptop pictures (1280 x 800) ----
  const lap = (ctx, kind, s, o = {}) => EP.laptopScreen(ctx, 1280, 800, s, kind, o);
  const card = (ctx, x, y, w, h, fill = '#23262E') => fillRR(ctx, x, y, w, h, 20, fill);
  function volumeCard(ctx, v) {
    card(ctx, 360, 560, 560, 130);
    icon(ctx, 'volume', 420, 625, 52, INK);
    fillRR(ctx, 480, 616, 290, 18, 9, '#3A3C45');
    fillRR(ctx, 480, 616, 290 * v / 100, 18, 9, BLUE);
    text(ctx, String(Math.round(v)), 890, 648, { size: 64, w: 'Black', color: INK, align: 'right' });
  }
  function filePage(ctx, x, y, s, name) {
    ctx.save();
    ctx.translate(x, y);
    ctx.scale(s, s);
    fillRR(ctx, -50, -62, 100, 124, 14, INK);
    fillRR(ctx, -32, -24, 64, 9, 4, '#9A9CA3');
    fillRR(ctx, -32, -2, 64, 9, 4, '#9A9CA3');
    fillRR(ctx, -32, 20, 44, 9, 4, BLUE);
    if (name) text(ctx, name, 0, 100, { size: 30, w: 'Bold', color: INK, align: 'center' });
    ctx.restore();
  }
  function caller(ctx, s) {
    ctx.fillStyle = '#15161A';
    ctx.fillRect(0, 0, 1280, 800);
    card(ctx, 120, 70, 1040, 660);
    text(ctx, 'Video call', 170, 136, { size: 38, w: 'Bold', color: INK });
    const g = ctx.createLinearGradient(0, 170, 0, 620);
    g.addColorStop(0, '#3B4A63');
    g.addColorStop(1, '#2A2F3C');
    ctx.fillStyle = g;
    rr(ctx, 170, 170, 940, 440, 14);
    ctx.fill();
    const bob = Math.sin(s * 4) * 16;
    // a waving hand
    ctx.fillStyle = '#C9CBD1';
    ctx.beginPath();
    const hx = 850 + Math.sin(s * 7) * 40, hy = 330 + Math.abs(Math.cos(s * 7)) * 14;
    ctx.arc(hx, hy, 36, 0, PI * 2);
    ctx.fill();
    ctx.strokeStyle = '#C9CBD1';
    ctx.lineWidth = 34;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(750, 520);
    ctx.quadraticCurveTo(850, 500, hx, hy);
    ctx.stroke();
    ctx.fillStyle = '#C9CBD1';
    ctx.beginPath();
    ctx.arc(640, 330 + bob, 80, 0, PI * 2);
    ctx.fill();
    ctx.beginPath();
    ctx.roundRect(480, 430 + bob, 320, 180 - bob, [150, 150, 0, 0]);
    ctx.fill();
    fillRR(ctx, 170, 636, 620, 66, 12, '#33363F');
    icon(ctx, 'camera', 214, 669, 36, BLUE);
    text(ctx, 'Camera: Edgepad Camera', 250, 681, { size: 34, w: 'Bold', color: INK });
  }

  // ---- phone pictures (800 x 360 dp) ----
  const onSurface = (ctx, draw) => {
    const orig = EP.drawSurface;
    EP.drawSurface = () => {
      EP.drawSurface = orig;
      EP6.surface(ctx, {});
    };
    draw();
    EP.drawSurface = orig;
  };
  const ground = (ctx) => {
    ctx.fillStyle = rgba(PAL.bg);
    ctx.fillRect(0, 0, 800, 360);
  };
  function pad(ctx, s) {
    ground(ctx);
    S.gamepad(ctx, 800, 360, PAL, s, { input: EP.game.input(s) });
  }
  const race = (ctx, s) => {
    ctx.save();
    EP.game.draw(ctx, 1280, 800, s, 'race');
    ctx.restore();
  };
  const path2 = (pts, k) => {
    const n = (pts.length - 1) * clamp(k), i = Math.min(pts.length - 2, Math.floor(n)), f = n - i;
    return [lerp(pts[i][0], pts[i + 1][0], f), lerp(pts[i][1], pts[i + 1][1], f)];
  };

  // ---- the hero: one corner dial (the mark's geometry: arc radius r, ticks from 1.47 r to 2.28 r about its pivot) ----
  const ANGLE = { tl: 0, tr: PI / 2, br: PI, bl: PI * 1.5 };
  const dial = (x, y, r, corner, o = {}) => ({ x, y, r, a0: ANGLE[corner], a1: ANGLE[corner] + PI / 2, w: r * 0.09, o: 1, tk: 1, rot: 0, t0: 1.14, t1: 1.38, ...o });
  const ring = (x, y, r, sweep, o = {}) => ({ x, y, r, a0: -PI / 2, a1: -PI / 2 + PI * 2 * sweep, w: 12, o: 1, tk: 0, rot: 0, t0: 1.14, t1: 1.38, ...o });
  // an arc from p to q bulging by `bulge` of the chord
  function bridge(p, q, bulge, o = {}) {
    const dx = q[0] - p[0], dy = q[1] - p[1], c = Math.hypot(dx, dy), h = c * Math.abs(bulge), r = (c * c) / (8 * h) + h / 2;
    const mx = (p[0] + q[0]) / 2, my = (p[1] + q[1]) / 2, sign = (dx >= 0 ? 1 : -1) * Math.sign(bulge);
    const x = mx + (dy / c) * (r - h) * sign, y = my - (dx / c) * (r - h) * sign;
    let a0 = Math.atan2(p[1] - y, p[0] - x), a1 = Math.atan2(q[1] - y, q[0] - x);
    while (a1 - a0 > PI) a1 -= PI * 2;
    while (a0 - a1 > PI) a1 += PI * 2;
    return { x, y, r, a0, a1, w: 12, o: 1, tk: 0, rot: 0, t0: 1.14, t1: 1.38, ...o };
  }
  const bridgeAt = (a, k) => {
    const t = lerp(a.a0, a.a1, clamp(k));
    return [a.x + Math.cos(t) * a.r, a.y + Math.sin(t) * a.r];
  };
  const four = (list) => [0, 1, 2, 3].map((i) => list[i] || { ...list[0], o: 0, tk: 0 });
  function drawArc(ctx, a, draw = 1) {
    if (a.o <= 0.01) return;
    ctx.save();
    ctx.globalAlpha *= a.o;
    ctx.lineCap = 'round';
    ctx.strokeStyle = BLUE;
    ctx.lineWidth = a.w;
    ctx.shadowColor = 'rgba(77,163,255,0.6)';
    ctx.shadowBlur = 26;
    ctx.beginPath();
    ctx.arc(a.x, a.y, a.r, a.a0, lerp(a.a0, a.a1, draw), a.a1 < a.a0);
    ctx.stroke();
    ctx.shadowBlur = 0;
    if (a.tk > 0.01) {
      const span = a.a1 - a.a0;
      for (let i = 0; i < 5; i++) {
        const k = (((i / 4 + a.rot) % 1.25) + 1.25) % 1.25;
        if (k > 1.001) continue;
        const t = a.a0 + span * k, needle = Math.abs(k - 0.5) < 0.13;
        ctx.strokeStyle = needle ? BLUE : INK;
        ctx.globalAlpha = a.o * a.tk;
        ctx.beginPath();
        ctx.moveTo(a.x + Math.cos(t) * a.r * a.t0, a.y + Math.sin(t) * a.r * a.t0);
        ctx.lineTo(a.x + Math.cos(t) * a.r * a.t1, a.y + Math.sin(t) * a.r * a.t1);
        ctx.stroke();
      }
    }
    ctx.restore();
  }
  const mixArc = (a, b, p) => {
    const o = {};
    for (const k in a) o[k] = lerp(a[k], b[k], p);
    return o;
  };

  // ---- layouts: [centre x, centre y, width] ----
  const L = (p, l) => (TALL ? p : l);
  const STD = () => ({ lap: L([540, 815, 740], [515, 610, 850]), ph: L([540, 1340, 776], [1425, 630, 832]) });
  const PHONE = () => ({ lap: L([540, 730, 540], [390, 610, 610]), ph: L([540, 1270, 776], [1270, 625, 1090]) });
  const LAPTOP = () => ({ lap: L([540, 890, 776], [755, 620, 1070]), ph: L([540, 1390, 600], [1575, 720, 530]) });

  // Upright, a scene may show a close-up: the part `c` [x, y, w, h] dp of the phone's screen in a window 776 px wide.
  const FULL = [-100, -100, W + 100, H + 100];
  const close = (s, c) => {
    if (!TALL) return s;
    const k = 776 / c[2], top = 1596 - c[3] * k;
    return { ...s, ph: [152 - c[0] * k + 400 * k, top - c[1] * k + 180 * k, 824 * k], clip: [152, top, 928, top + c[3] * k] };
  };

  // box of a device on the page
  const phoneBox = ([x, y, w]) => {
    const k = w / 824;
    return { k, x: x - w / 2, y: y - 192 * k, w, h: 384 * k, sx: x - w / 2 + 12 * k, sy: y - 180 * k, sw: 800 * k, sh: 360 * k };
  };
  const onPhone = (at, dx, dy) => {
    const b = phoneBox(at);
    return [b.sx + dx * b.k, b.sy + dy * b.k];
  };
  const lapBox = ([x, y, w]) => ({ x: x - w / 2, y: y - (w * 0.625) / 2, w, h: w * 0.625 });
  const onLap = (at, dx, dy) => {
    const b = lapBox(at);
    return [b.x + (dx / 1280) * b.w, b.y + (dy / 800) * b.h];
  };
  const cornerDial = (at, corner, r = 0.25, o) => {
    const b = phoneBox(at);
    const x = corner[1] === 'l' ? b.sx + 10 * b.k : b.sx + b.sw - 10 * b.k;
    const y = corner[0] === 't' ? b.sy + 10 * b.k : b.sy + b.sh - 10 * b.k;
    return dial(x, y, b.sh * r, corner, o);
  };
  // four dials just outside the phone's corners, each opening away from it
  const outward = (at, r, o) => {
    const b = phoneBox(at);
    return [[b.x, b.y, 'br'], [b.x + b.w, b.y, 'bl'], [b.x + b.w, b.y + b.h, 'tl'], [b.x, b.y + b.h, 'tr']].map(([x, y, q]) => dial(x, y, b.sh * r, q, o));
  };
  // the arc from the phone to the laptop: upright it bows out to the right of both, clear of the close-up
  const link = (l, on, to, bulge) =>
    TALL ? bridge([862, l.clip ? l.clip[1] + 4 : onPhone(l.ph, 400, 0)[1]], onLap(l.lap, 1180, 560), 0.22) : bridge(onPhone(l.ph, ...on), onLap(l.lap, ...to), bulge);
  const OUTLINE = [200, 1120, 880, 1480];
  const VOLS = [32, 40, 48, 54, 60, 66, 72, 76];
  const volAt = (lb) => VOLS[clamp(Math.floor((lb - 0.5) * 2), 0, VOLS.length - 1)];
  const MEDIA = (lb, from) => ({ a: 1, playing: lb >= from, time: lb >= from ? `3:${String(12 + Math.floor((lb - from) * B)).padStart(2, '0')}` : '3:12' });

  const POINT = (lb) => ({ x: 0.3 + 0.25 * Math.sin(lb * 1.3), y: 0.35 + 0.15 * Math.sin(lb * 0.9) });

  // ---- the scenes ----
  const SCENES = {
    hook: {
      at: () => ({ lap: L([540, 720, 420], [520, 520, 520]), ph: L([540, 1300, 776], [1345, 690, 900]) }),
      sofa: true,
      phone: (ctx) => EP6.surface(ctx, { vol: 32, media: { a: 1, playing: true } }),
      laptop: (ctx, c) => lap(ctx, 'video', c.s, { pos: 0.2 + c.s * 0.03 }),
      arc: (l, c) => four([cornerDial(l.ph, 'tl', 0.2, { rot: c.lb * 0.125 })]),
    },
    volume: {
      at: () => close(PHONE(), [0, 0, 320, 200]),
      phone: (ctx, c) => EP6.surface(ctx, { vol: volAt(c.lb), armed: 'VOL', finger: [46, lerp(112, 30, seg(c.lb, 0.5, 4.5))], media: MEDIA(c.lb, 0) }),
      laptop: (ctx, c) => {
        lap(ctx, 'video', c.s, { pos: 0.3 + c.s * 0.02 });
        volumeCard(ctx, volAt(c.lb));
      },
      arc: (l, c) => {
        // a meter in the empty part of the surface, clear of the app's own readout
        const [x, y] = onPhone(l.ph, 300, 196);
        return four([dial(x, y, 60 * phoneBox(l.ph).k, 'br', { ...{ rot: Math.floor(c.lb * 2) * 0.0625 * (c.lb < 4.5 ? 1 : 0) + (c.lb < 4.5 ? 0 : 0.25) }, a1: ANGLE.br + (PI / 2) * (volAt(c.lb) / 100) })]);
      },
    },
    corners: {
      at: PHONE,
      phone: (ctx, c) => {
        if (c.lb < 5) EP6.surface(ctx, { vol: 76, armed: ['VOL', 'APPS', 'SCRUB', 'BRI'][clamp(Math.floor(c.lb), 0, 3)] });
        else {
          const style = c.lb < 6 ? 0 : c.lb < 7 ? 1 : c.lb < 8 ? 2 : 3;
          EP6.corners(ctx, { style, slide: style - (style ? 1 - ease((c.lb - (5 + style)) / 0.25) : 0) });
        }
      },
      laptop: (ctx, c) => lap(ctx, 'desktop', c.s, {}),
      arc: (l, c) => ['tl', 'tr', 'br', 'bl'].map((k, i) => cornerDial(l.ph, k, 0.2, { o: c.lb >= 5 ? 0.25 : clamp((c.lb - i) * 4 + 1) * (i <= c.lb + 0.25 ? 1 : 0), rot: c.lb * 0.125, tk: c.lb >= 5 ? 0 : 1 })),
    },
    trackpad: {
      at: () => close(STD(), [200, 130, 400, 230]),
      phone: (ctx, c) => {
        const f = c.lb < 2.5 ? path2([[250, 250], [470, 140]], easeOut(c.lb / 2)) : c.lb < 3 ? null : path2([[470, 140], [400, 315]], ease((c.lb - 3) / 1));
        EP6.surface(ctx, { media: MEDIA(c.lb, 4), finger: c.lb < 5 ? f : null });
      },
      laptop: (ctx, c) => {
        if (c.lb < 2) lap(ctx, 'desktop', c.s, { pointer: { x: lerp(0.3, 0.62, easeOut(c.lb / 2)), y: lerp(0.75, 0.42, easeOut(c.lb / 2)) } });
        else lap(ctx, 'video', c.s, { pos: 0.25 + Math.max(0, c.lb - 4) * 0.02 });
      },
      arc: (l) => four([link(l, [400, 10], [900, 760], 0.16)]),
    },
    keyboard: {
      at: () => close(STD(), [125, 60, 550, 300]),
      phone: (ctx, c) => {
        ground(ctx);
        const t = c.data.type;
        const keys = [...t.text].map((ch, i) => [(t.start + i * t.step) * B, ch === ' ' ? 'Space' : ch.toUpperCase()]);
        S.keyboard(ctx, 800, 360, PAL, c.s, { demo: false, keys });
      },
      laptop: (ctx, c) => {
        const t = c.data.type;
        const n = clamp(Math.floor((c.lb - t.start) / t.step) + 1, 0, t.text.length);
        lap(ctx, 'notes', c.s, { text: t.text.slice(0, n), caret: true });
      },
      arc: (l) => four([link(l, [60, 8], [140, 700], -0.14)]),
    },
    controls: {
      at: PHONE,
      phone: (ctx, c) => EP6.controls(ctx, { page: c.lb >= 2 && c.lb < 4 ? 1 : 0, press: c.lb >= 6.75 ? 'Macros' : null, vol: 76, finger: c.lb >= 6 ? path2([[420, 250], [268, 126]], ease(c.lb - 6)) : null }),
      laptop: (ctx, c) => lap(ctx, 'desktop', c.s, {}),
      arc: (l, c) => {
        const [x, y] = onPhone(l.ph, 268, 136);
        const b = phoneBox(l.ph);
        const k = easeOut((c.lb - 5) / 2);
        if (c.lb < 5) return four([cornerDial(l.ph, 'tl', 0.16, { rot: c.lb * 0.125 })]);
        return four([ring(x, y, b.sh * 0.17, Math.max(0.001, k), { w: 9 })]);
      },
    },
    present: {
      at: STD,
      phone: (ctx, c) => {
        if (c.lb < 6) {
          ground(ctx);
          S.presenter(ctx, 800, 360, PAL, c.s, { next: [2 * B, 4 * B], thumb: c.lb > 4.5 ? { x: lerp(0.3, 0.6, seg(c.lb, 4.5, 6)), y: 0.45 } : null });
        } else EP6.controls(ctx, { press: 'Annotate', finger: c.lb >= 7 && c.lb < 8.5 ? [497, 222] : null });
      },
      laptop: (ctx, c) => {
        const laser = c.lb > 4.5 && c.lb < 6 ? { x: lerp(0.3, 0.6, seg(c.lb, 4.5, 6)), y: 0.45 } : null;
        lap(ctx, 'slides', c.s, { slide: c.lb < 6 ? ease((c.lb - 1.5) / 0.5) * (1 - ease((c.lb - 5.5) / 0.5)) : 0, laser });
      },
      arc: (l, c) => {
        if (c.lb < 6) return four([bridge(onPhone(l.ph, 700, 10), onLap(l.lap, 1100, 760), 0.18)]);
        const [x, y] = onLap(l.lap, 440, 260);
        return four([ring(x, y, lapBox(l.lap).w * 0.3, Math.max(0.001, seg(c.lb, 8, 10)), { w: 10 })]);
      },
    },
    stats: {
      at: () => close(STD(), [470, 80, 330, 200]),
      phone: (ctx, c) => EP6.surface(ctx, { stats: 0.001 + ease(c.lb / 4), vol: 76 }),
      laptop: (ctx, c) => lap(ctx, 'editor', c.s, {}),
      arc: (l, c) => {
        const [x, y] = onPhone(l.ph, 640, 139);
        const k = phoneBox(l.ph).k;
        return [0.7, 0.12, 0.69, 0.22].map((v, i) => ring(x, y, (78 - i * 9.4) * k, v * ease(c.lb / 4) + 0.001, { w: 4, o: i ? 0.9 : 1 }));
      },
    },
    macros: {
      at: PHONE,
      phone: (ctx, c) => {
        const count = c.data.fill.filter((b) => b <= c.lb + 0.2).length;
        const f = c.data.fire;
        const i = c.lb >= f.start ? Math.floor((c.lb - f.start) / f.step) : -1;
        EP6.macros(ctx, { count, press: i >= 0 && i < f.count ? (i * 7) % 15 : -1 });
      },
      laptop: (ctx, c) => {
        lap(ctx, 'desktop', c.s, {});
        const f = c.data.fire;
        const n = clamp(Math.floor((c.lb - f.start) / f.step) + 1, 0, f.count);
        for (let j = 0; j < n; j++) {
          const i = (j * 7) % 15, x = 60 + (j % 4) * 250, y = 60 + Math.floor(j / 4) * 180 + (j % 4) * 24;
          card(ctx, x, y, 400, 260, j % 2 ? '#2C303A' : '#23262E');
          text(ctx, EP6.MACROS[i][0], x + 30, y + 52, { size: 34, w: 'Bold', color: INK });
          icon(ctx, EP6.MACROS[i][1], x + 200, y + 150, 80, BLUE);
        }
      },
      arc: (l, c) => {
        const b = phoneBox(l.ph);
        const k = seg(c.lb, 0, 15);
        const a = bridge([b.x + 40, b.y - 22], [b.x + b.w - 40, b.y - 22], -0.04, { w: 14 });
        return four([{ ...a, a1: lerp(a.a0, a.a1, Math.max(0.02, k)) }]);
      },
    },
    gamepad: {
      at: LAPTOP,
      phone: (ctx, c) => pad(ctx, c.s),
      laptop: (ctx, c) => race(ctx, c.s),
      arc: (l, c) => four([cornerDial(l.ph, 'tr', 0.2, { rot: c.lb * 0.25 })]),
    },
    send: {
      at: () => close(STD(), [200, 120, 600, 250]),
      phone: (ctx, c) => {
        if (c.lb < 4) {
          onSurface(ctx, () => S.clipboard(ctx, 800, 360, PAL, c.s, { rows: [{ text: 'see you at eight', src: 'laptop', age: 'Just now' }] }));
        } else {
          onSurface(ctx, () => S.xfer(ctx, 800, 360, PAL, c.s, { name: 'holiday-plan.pdf', index: 1, count: 1, pct: 100 * seg(c.lb, 4, 6), done: seg(c.lb, 6, 6.25) }));
        }
      },
      laptop: (ctx, c) => {
        if (c.lb < 4) lap(ctx, 'notes', c.s, { text: c.lb >= 2 ? 'see you at eight' : '', caret: true });
        else {
          lap(ctx, 'desktop', c.s, {});
          if (c.lb >= 6) filePage(ctx, 640, 420, 1.4, 'holiday-plan.pdf');
        }
      },
      arc: (l) => four([link(l, [400, 10], [640, 560], 0.22)]),
      over: (ctx, c, arcs) => {
        if (c.lb >= 4 && c.lb < 6) filePage(ctx, ...bridgeAt(arcs[0], ease(seg(c.lb, 4, 6))), 1.1);
      },
    },
    mirror: {
      at: () => close(PHONE(), [112, 0, 576, 360]),
      phone: (ctx, c) => {
        const z = 1 + 1.6 * ease(seg(c.lb, 4, 6));
        const spread = lerp(36, 110, ease(seg(c.lb, 4, 6)));
        EP6.mirror(ctx, (x, w, h) => EP.laptopScreen(x, w, h, c.s, 'editor', { pointer: POINT(c.lb) }), { zoom: z, fx: 0.3, fy: 0.35, fingers: c.lb >= 3.5 && c.lb < 6.5 ? [[420 - spread, 200 + spread * 0.5], [420 + spread, 200 - spread * 0.5]] : [] });
      },
      laptop: (ctx, c) => lap(ctx, 'editor', c.s, { pointer: POINT(c.lb) }),
      arc: (l) => outward(l.ph, 0.16, { tk: 0 }),
    },
    pinch: {
      at: () => close(PHONE(), [112, 0, 576, 360]),
      phone: (ctx, c) => {
        const k = ease(seg(c.lb, 0, 2));
        const spread = lerp(36, 120, k);
        EP6.mirror(ctx, (x, w, h) => EP.laptopScreen(x, w, h, c.s, 'editor', {}), { zoom: 1 + 2.4 * k, fx: 0.3, fy: 0.3, fingers: c.lb < 3 ? [[420 - spread, 200 + spread * 0.5], [420 + spread, 200 - spread * 0.5]] : [] });
      },
      laptop: (ctx, c) => lap(ctx, 'editor', c.s, {}),
      arc: (l, c) => {
        const [x, y] = onPhone(l.ph, 400, 190);
        return four([ring(x, y, phoneBox(l.ph).sh * lerp(0.18, 0.42, ease(seg(c.lb, 0, 2))), 1, { w: 7, o: c.lb < 3 ? 1 : 0.35 })]);
      },
    },
    phone: {
      at: LAPTOP,
      phone: (ctx, c) => EP6.surface(ctx, { media: MEDIA(c.lb, 3), finger: c.lb >= 2.5 && c.lb < 3.5 ? [400, 315] : null }),
      laptop: (ctx, c) => {
        lap(ctx, 'desktop', c.s, {});
        EP6.phoneWindow(ctx, 300, 120, 680, (x) => EP6.surface(x, { media: MEDIA(c.lb, 3) }), 1);
        const [px, py] = path2([[1050, 700], [640, 120 + (315 / 800) * 680]], easeOut(seg(c.lb, 1, 3)));
        ctx.fillStyle = INK;
        ctx.strokeStyle = '#000';
        ctx.lineWidth = 3;
        ctx.beginPath();
        [[0, 0], [0, 42], [11, 32], [19, 50], [28, 46], [20, 29], [34, 29]].forEach(([x, y], i) => ctx[i ? 'lineTo' : 'moveTo'](px + x, py + y));
        ctx.closePath();
        ctx.fill();
        ctx.stroke();
      },
      arc: (l) => four([bridge(onPhone(l.ph, 400, 6), onLap(l.lap, 1000, 640), TALL ? 0.2 : -0.18)]),
    },
    webcam: {
      at: () => ({ lap: L([540, 790, 776], [720, 620, 1000]), back: L([540, 1350, 440], [1560, 610, 720]) }),
      laptop: (ctx, c) => caller(ctx, c.s),
      arc: (l, c) => {
        const [x, y, h] = l.back;
        const lx = x, ly = y - h / 2 + h * 0.17;
        const k = easeOut(c.lb / 2);
        return [1, 1.55].map((m, i) => ring(lx, ly, h * 0.085 * m, k * 0.82, { w: i ? 5 : 10, a0: c.lb * (i ? -0.9 : 1.3), a1: c.lb * (i ? -0.9 : 1.3) + PI * 2 * 0.82 * k })).concat([{ ...ring(lx, ly, 1, 1), o: 0 }, { ...ring(lx, ly, 1, 1), o: 0 }]);
      },
    },
    gamepads: {
      at: () => ({ lap: L([540, 780, 580], [960, 500, 800]), ph: L([540, 1155, 600], [430, 885, 600]), ph2: L([540, 1450, 600], [1490, 885, 600]) }),
      phone: (ctx, c) => pad(ctx, c.s),
      phone2: (ctx, c) => pad(ctx, c.s + 1.3),
      laptop: (ctx, c) => race(ctx, c.s),
      arc: (l, c) => [cornerDial(l.ph, 'tl', 0.24, { rot: c.lb * 0.25 }), cornerDial(l.ph2, 'br', 0.24, { rot: -c.lb * 0.25 })].concat(four([ring(0, 0, 1, 1)]).slice(2).map((a) => ({ ...a, o: 0 }))),
    },
    dials: {
      at: () => ({ ph: L([540, 820, 776], [960, 660, 1300]) }),
      phone: (ctx, c) => {
        const style = clamp(Math.floor(c.lb / 2), 0, 3);
        EP6.corners(ctx, { style, slide: style - (style ? 1 - ease((c.lb - style * 2) / 0.25) : 0) });
      },
      arc: (l, c) => {
        if (!TALL) return outward(l.ph, 0.14, { w: 8, rot: c.lb * 0.125 });
        // upright: the four dials on a large outline of the phone, where each style puts them
        const style = clamp(Math.floor(c.lb / 2), 0, 3);
        const [x0, y0, x1, y1] = OUTLINE;
        const corners = [[x0, y0, 'tl'], [x1, y0, 'tr'], [x1, y1, 'br'], [x0, y1, 'bl']];
        if (style === 0 || style === 3) return corners.map(([x, y, q]) => dial(x, y, style ? 130 : 96, q, { w: 16, tk: style ? 1 : 0, rot: c.lb * 0.125 }));
        return corners.map(([x, y], i) => {
          const sx = i === 0 || i === 3 ? 1 : -1, sy = i < 2 ? 1 : -1;
          return style === 1 ? bridge([x, y + sy * 30], [x, y + sy * 180], 0.05, { w: 18 }) : bridge([x + sx * 30, y], [x + sx * 250, y], 0.05, { w: 18 });
        });
      },
      over: (ctx) => {
        if (!TALL) return;
        const [x0, y0, x1, y1] = OUTLINE;
        rr(ctx, x0 - 16, y0 - 16, x1 - x0 + 32, y1 - y0 + 32, 70);
        ctx.strokeStyle = '#4A4E59';
        ctx.lineWidth = 4;
        ctx.stroke();
      },
    },
    end: {
      at: () => ({}),
      arc: (l, c) => {
        const m = markBox();
        const k = m.size / 1024;
        // the dial becomes the mark; two large ones keep turning at the corners of the frame
        const far = TALL ? { o: 0.3, w: 16, rot: c.lb * 0.2 } : { o: 0.55, w: 26, rot: c.lb * 0.5 };
        const fr = H * (TALL ? 0.12 : 0.22);
        return four([dial(m.x + 881.8 * k, m.y + 881.8 * k, 288 * k, 'br', { w: 88 * k, t0: 1.47, t1: 2.28 }), dial(0, H, fr, 'tr', { ...far, a0: -PI / 2, a1: 0 }), dial(W, 0, fr, 'bl', far)]);
      },
      over: (ctx, c) => {
        const m = markBox();
        EP.mark(ctx, m.x, m.y, m.size, true, ease(seg(c.lb, 1, 2)));
        const name = CUT.film === 'short' ? 'Edgepad 6' : 'Edgepad';
        const y = m.y + m.size + (TALL ? 170 : 140);
        text(ctx, name, W / 2, y, { size: TALL ? 150 : 128, w: 'Black', color: INK, align: 'center', a: ease(seg(c.lb, 1.5, 2)) });
        text(ctx, 'getedgepad.com', W / 2, y + (TALL ? 100 : 86), { size: TALL ? 58 : 52, w: 'Bold', color: BLUE, align: 'center', a: ease(seg(c.lb, 2.5, 3)) });
      },
    },
  };
  const markBox = () => {
    const size = TALL ? 360 : 300;
    return { size, x: (W - size) / 2, y: TALL ? 640 : 230 };
  };

  // ---- the timeline ----
  let at = 0;
  const list = F.scenes.map((data) => {
    const def = SCENES[data.id];
    const s = { data, def, from: at, len: data.beats, layout: def.at() };
    at += data.beats;
    return s;
  });
  const TOTAL = at;
  const ctxFor = (scene, lb) => ({ lb: Math.max(0, lb), s: Math.max(0, lb) * B, data: scene.data, len: scene.len });

  // ---- words ----
  const HEAD = { size: TALL ? 96 : 92, max: TALL ? 770 : 1600, y: TALL ? 330 : 165, lead: 1.08 };
  const END_HEAD = { size: TALL ? 62 : 54, y: TALL ? 1440 : 930 };
  const tokens = (s) => s.split('*').flatMap((part, i) => part.split(' ').filter(Boolean).map((w) => ({ w, blue: i % 2 === 1, part })));
  // punctuation that follows a closing * joins the word before it
  const words = (s) => tokens(s).reduce((out, t) => {
    if (/^[.,!?]+$/.test(t.w) && out.length) out[out.length - 1].tail = t.w;
    else out.push({ ...t });
    return out;
  }, []);
  const HEADS = list.flatMap((s) => s.data.head.map(([b, str]) => ({ beat: s.from + b, words: words(str), scene: s })));
  function drawHead(ctx, beat) {
    let noteLines = 1;
    HEADS.forEach((h, n) => {
      const next = HEADS[n + 1];
      const start = h.beat === 0 ? -1 : h.beat - 0.5;
      const prev = HEADS[n - 1];
      const keep = (words0, words1, i) => words0 && words1.slice(0, i + 1).every((w, j) => words0[j] && words0[j].w === w.w);
      const grows = next && next.words.length > h.words.length && keep(next.words, h.words, h.words.length - 1);
      const end = next ? (grows ? next.beat - 0.5 : next.beat - 0.25) : TOTAL + 1;
      if (beat < start || beat >= end) return;
      const ending = h.scene.data.id === 'end';
      const spec = ending ? END_HEAD : HEAD;
      let size = spec.size;
      const space = () => measure(ctx, ' ', size, 'Black');
      const width = (w) => measure(ctx, w.w + (w.tail || ''), size, 'Black');
      const wrap = () => {
        const lines = [[]];
        let used = 0;
        h.words.forEach((w, i) => {
          const need = width(w);
          if (used && used + space() + need > (ending ? 940 : HEAD.max)) lines.push([]), (used = 0);
          used += (used ? space() : 0) + need;
          lines[lines.length - 1].push([w, i]);
        });
        return lines;
      };
      let lines = wrap();
      while (lines.length > (TALL ? 2 : 1) && size > 58) (size -= 4), (lines = wrap());
      noteLines = lines.length;
      const out = next && !grows ? 1 - seg(beat, next.beat - 0.55, next.beat - 0.25) : 1;
      lines.forEach((line, li) => {
        const total = line.reduce((sum, [w]) => sum + width(w), 0) + space() * (line.length - 1);
        let x = W / 2 - total / 2;
        const y = spec.y + li * size * HEAD.lead;
        line.forEach(([w, i]) => {
          const old = prev && keep(prev.words, h.words, i);
          const k = old || h.beat === 0 ? 1 : easeOut(seg(beat, h.beat - 0.5, h.beat));
          const dy = (1 - k) * 36;
          text(ctx, w.w, x, y + dy, { size, w: 'Black', color: w.blue ? BLUE : INK, a: k * out });
          if (w.tail) text(ctx, w.tail, x + measure(ctx, w.w, size, 'Black'), y + dy, { size, w: 'Black', color: INK, a: k * out });
          x += width(w) + space();
        });
      });
    });
    const cur = list.find((s) => beat < s.from + s.len) || list[list.length - 1];
    if (cur.data.note) {
      const a = ease(seg(beat, cur.from + (cur.from ? 0.5 : -1), cur.from + (cur.from ? 1 : 0))) * (1 - seg(beat, cur.from + cur.len - 0.4, cur.from + cur.len - 0.1));
      const y = TALL ? HEAD.y + HEAD.size * HEAD.lead * (noteLines - 1) + 70 : HEAD.y + 70;
      text(ctx, cur.data.note, W / 2, y, { size: TALL ? 36 : 34, w: 'Bold', color: GREY, align: 'center', a });
    }
  }

  // ---- devices ----
  function drawPhone(ctx, place, alpha, screen, next, mix, clip = FULL) {
    if (alpha <= 0.01) return;
    const b = phoneBox(place);
    const cut = [clip[0], clip[1], clip[2] - clip[0], clip[3] - clip[1]];
    ctx.save();
    rr(ctx, ...cut, 36);
    ctx.clip();
    ctx.globalAlpha *= alpha;
    ctx.translate(b.x, b.y);
    ctx.scale(b.k, b.k);
    ctx.shadowColor = 'rgba(0,0,0,0.55)';
    ctx.shadowBlur = 60;
    ctx.shadowOffsetY = 24;
    fillRR(ctx, 0, 0, 824, 384, 54, '#0B0C0F');
    ctx.shadowColor = 'transparent';
    rr(ctx, 1.5, 1.5, 821, 381, 53);
    const rim = ctx.createLinearGradient(0, 0, 824, 384);
    rim.addColorStop(0, '#5B5F6B');
    rim.addColorStop(0.5, '#23252B');
    rim.addColorStop(1, '#484C57');
    ctx.strokeStyle = rim;
    ctx.lineWidth = 3;
    ctx.stroke();
    ctx.save();
    rr(ctx, 12, 12, 800, 360, 42);
    ctx.clip();
    ctx.drawImage(screen, 12, 12, 800, 360);
    if (next && mix > 0) {
      ctx.globalAlpha *= mix;
      ctx.drawImage(next, 12, 12, 800, 360);
    }
    ctx.restore();
    ctx.fillStyle = '#000';
    ctx.beginPath();
    ctx.arc(30, 192, 7, 0, PI * 2);
    ctx.fill();
    ctx.restore();
    if (clip[0] > 0) {
      ctx.save();
      ctx.globalAlpha *= alpha;
      rr(ctx, ...cut, 36);
      ctx.strokeStyle = '#3F434E';
      ctx.lineWidth = 3;
      ctx.stroke();
      ctx.restore();
    }
  }
  function drawBack(ctx, [x, y, h], alpha) {
    if (alpha <= 0.01) return;
    const w = h * 0.47;
    ctx.save();
    ctx.globalAlpha *= alpha;
    ctx.shadowColor = 'rgba(0,0,0,0.55)';
    ctx.shadowBlur = 60;
    fillRR(ctx, x - w / 2, y - h / 2, w, h, w * 0.16, '#2B2E36');
    ctx.shadowColor = 'transparent';
    const ly = y - h / 2 + h * 0.17;
    [[0.07, '#0B0C0F'], [0.045, '#16233A'], [0.018, '#4DA3FF']].forEach(([r, c]) => {
      ctx.fillStyle = c;
      ctx.beginPath();
      ctx.arc(x, ly, h * r, 0, PI * 2);
      ctx.fill();
    });
    EP.mark(ctx, x - w * 0.14, y + h * 0.12, w * 0.28, true);
    ctx.restore();
  }
  function paint(buf, ctx, scale, w, h, draw) {
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.clearRect(0, 0, buf.width, buf.height);
    ctx.setTransform(scale, 0, 0, scale, 0, 0);
    ctx.save();
    draw(ctx);
    ctx.restore();
    return buf;
  }

  function background(ctx, beat, focus) {
    ctx.fillStyle = GROUND;
    ctx.fillRect(0, 0, W, H);
    const g = ctx.createRadialGradient(focus[0], focus[1], 0, focus[0], focus[1], Math.max(W, H) * 0.6);
    g.addColorStop(0, 'rgba(77,163,255,0.16)');
    g.addColorStop(1, 'rgba(77,163,255,0)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, W, H);
    ctx.fillStyle = 'rgba(242,243,245,0.07)';
    const step = 72, drift = (beat * 14) % step;
    for (let x = -step + drift; x < W + step; x += step) for (let y = -step + drift * 0.5; y < H + step; y += step) ctx.fillRect(x, y, 3, 3);
  }
  function sofa(ctx, alpha) {
    if (alpha <= 0.01) return;
    ctx.save();
    ctx.globalAlpha *= alpha;
    const floor = TALL ? 960 : 850;
    ctx.fillStyle = '#17181D';
    ctx.fillRect(0, floor, W, H - floor);
    // the table the laptop stands on, and the sofa the viewer sits in
    fillRR(ctx, TALL ? 270 : 210, floor - 14, TALL ? 540 : 620, 22, 11, '#2E313B');
    fillRR(ctx, -60, H - (TALL ? 400 : 210), W + 120, 600, 120, '#2A2D38');
    fillRR(ctx, -90, H - (TALL ? 520 : 330), 260, 700, 110, '#333745');
    fillRR(ctx, W - 170, H - (TALL ? 520 : 330), 260, 700, 110, '#333745');
    ctx.restore();
  }

  function frame(t) {
    const beat = t / B;
    const i = Math.max(0, list.findIndex((s) => beat < s.from + s.len - 1));
    const index = list.findIndex((s) => beat < s.from + s.len - 1) < 0 ? list.length - 1 : i;
    // The move into the next scene takes the last beat of this one and lands on the downbeat.
    let cur = list[index];
    let next = null, p = 0;
    if (beat >= cur.from + cur.len - 1 && index + 1 < list.length) (next = list[index + 1]), (p = ease(seg(beat, cur.from + cur.len - 1, cur.from + cur.len)));
    else if (index > 0 && beat < cur.from) (next = cur), (cur = list[index - 1]), (p = ease(seg(beat, next.from - 1, next.from)));
    const cc = ctxFor(cur, beat - cur.from);
    const nc = next && ctxFor(next, beat - next.from);
    const la0 = cur.layout, lb0 = next ? next.layout : cur.layout;
    const place = (key) => {
      const a = la0[key], b = lb0[key];
      if (!a && !b) return [null, 0];
      if (a && b) return [a.map((v, j) => lerp(v, b[j], p)), 1];
      return a ? [a, 1 - p] : [b, p];
    };
    const ctx = main;
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.globalAlpha = 1;
    const [ph, phA] = place('ph');
    const [lp, lpA] = place('lap');
    const [ph2, ph2A] = place('ph2');
    const [back, backA] = place('back');
    background(ctx, beat, ph || back || [W / 2, H * 0.45]);

    // camera: a slow push over the scene, and one kick on the drop
    const live = next && p >= 1 ? next : cur;
    const lb = beat - live.from;
    let zoom = 1 + 0.045 * clamp(lb / live.len) * (1 - p);
    const drop = live.data.id === 'gamepad' || live.data.id === 'gamepads';
    if (drop && lb >= 0) zoom += 0.07 * (1 - easeOut(lb / 2));
    ctx.save();
    ctx.translate(W / 2, H * 0.6);
    ctx.scale(zoom, zoom);
    ctx.translate(-W / 2, -H * 0.6);

    sofa(ctx, (cur.def.sofa ? 1 - p : 0) + (next && next.def.sofa ? p : 0));

    if (lpA > 0.01) {
      const b = lapBox(lp);
      const a = cur.def.laptop && paint(lapA, la, 1, 1280, 800, (x) => cur.def.laptop(x, cc));
      const z = next && next.def.laptop && paint(lapB, lb2, 1, 1280, 800, (x) => next.def.laptop(x, nc));
      EP.laptop(ctx, b.x, b.y, b.w, b.h, (x, w, h) => {
        if (a) x.drawImage(a, 0, 0, w, h);
        if (z) {
          x.globalAlpha *= a ? p : 1;
          x.drawImage(z, 0, 0, w, h);
        }
      }, { a: lpA });
    }
    const screens = (key, ac, bc, bufs) => {
      const a = cur.def[key] && paint(phoneA, pa, 2, 800, 360, (x) => cur.def[key](x, ac));
      const z = next && next.def[key] && paint(phoneB, pb, 2, 800, 360, (x) => next.def[key](x, bc));
      return [a || z, a ? z : null];
    };
    if (ph) {
      const [a, z] = screens('phone', cc, nc);
      const ca = la0.clip || FULL, cb = lb0.clip || FULL;
      if (a) drawPhone(ctx, ph, phA, a, z, p, ca.map((v, j) => lerp(v, cb[j], p)));
    }
    if (ph2) {
      const key = cur.def.phone2 ? cur : next;
      paint(phoneA, pa, 2, 800, 360, (x) => key.def.phone2(x, key === cur ? cc : nc));
      drawPhone(ctx, ph2, ph2A, phoneA);
    }
    if (back) drawBack(ctx, back, backA);

    const from = cur.def.arc(cur.layout, cc);
    const arcs = next ? next.def.arc(next.layout, nc).map((b, j) => mixArc(from[j], b, p)) : from;
    // in the last scene the dial hands over to the mark
    const fade = live.data.id === 'end' ? 1 - ease(seg(beat - live.from, 1, 2)) : 1;
    arcs.forEach((a, j) => drawArc(ctx, { ...a, o: a.o * (j && live.data.id === 'end' ? 1 : fade) }));
    // a signal travels every linking arc, once a beat
    if (!next && ['trackpad', 'keyboard', 'present', 'phone'].includes(live.data.id) && arcs[0].tk === 0 && Math.abs(arcs[0].a1 - arcs[0].a0) < PI) {
      const [dx, dy] = bridgeAt(arcs[0], (beat % 1) / 0.9);
      ctx.fillStyle = INK;
      ctx.beginPath();
      ctx.arc(dx, dy, 11, 0, PI * 2);
      ctx.fill();
    }
    if (live.def.over) live.def.over(ctx, ctxFor(live, beat - live.from), arcs);
    ctx.restore();

    if (drop && lb >= 0 && lb < 2) {
      ctx.save();
      ctx.globalAlpha = 0.7 * (1 - lb / 2);
      ctx.strokeStyle = BLUE;
      ctx.lineWidth = 10;
      ctx.beginPath();
      ctx.arc(W / 2, H * 0.6, easeOut(lb / 2) * Math.max(W, H), 0, PI * 2);
      ctx.stroke();
      ctx.restore();
    }
    // a soft shade behind the words, so a device never competes with them
    const shade = ctx.createLinearGradient(0, 0, 0, TALL ? 560 : 300);
    shade.addColorStop(0, 'rgba(30,32,38,0.92)');
    shade.addColorStop(0.65, 'rgba(30,32,38,0.6)');
    shade.addColorStop(1, 'rgba(30,32,38,0)');
    ctx.fillStyle = shade;
    ctx.fillRect(0, 0, W, TALL ? 560 : 300);
    drawHead(ctx, beat);
  }

  window.__timelines ||= {};
  const ready = Promise.all(['400', '700', '900'].map((w) => document.fonts.load(`${w} 40px Lato`))).then(() => {
    const clock = { t: 0 };
    const duration = TOTAL * B;
    const tl = gsap.timeline({ paused: true });
    tl.to(clock, { t: duration, duration, ease: 'none', onUpdate: () => frame(clock.t) });
    frame(0);
    window.__timelines[CUT.id] = tl;
    window.__hfForceTimelineRebind?.();
    return tl;
  });
  window.__filmReady = ready;
  window.__frame = frame;
})();
