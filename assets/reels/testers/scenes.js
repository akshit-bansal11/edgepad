// The two reels as timelines: every frame is a function of the time t. A still is a frame of the film, so what is approved
// is what is rendered. Hit times come from window.TIMING (sound.py): one cue list per reel drives picture and sound.
// The rule of every move: it ENDS on its hit, fastest just before, then still. No bounce, overshoot or pulse.
(function () {
  const { clamp, lerp, seg, rgba } = EP;
  const INK = '#F2F3F5', GREY = '#A9ACB4', BLUE = '#4DA3FF', PILL = '#2B2D33', GROUND = '#101116', DIM = '#5C606A';
  const inout = EP.easeInOut;
  const hitEase = (k) => Math.pow(clamp(k), 2.4);
  const pal = EP.palette(0);
  let ctx, W, H, T, still = false, C = {};

  // ---- drawing ----
  const rr = (x, y, w, h, r) => EP.rr(ctx, x, y, w, h, r);
  const txt = (s, x, y, size, color = INK, weight = 'Black', align = 'center') => EP.text(ctx, s, x, y, { size, w: weight, color, align, track: size > 60 ? -0.01 : 0 });
  const stroke = (color, width = 6) => {
    ctx.strokeStyle = color;
    ctx.lineWidth = width;
    ctx.lineCap = ctx.lineJoin = 'round';
    ctx.stroke();
  };
  const line = (x0, y0, x1, y1, color, width) => {
    ctx.beginPath();
    ctx.moveTo(x0, y0);
    ctx.lineTo(x1, y1);
    stroke(color, width);
  };

  // ---- where the app at 5.6.0 differs from the shared port ----
  // A 24 x 24 icon of the app's, stroke 1.75, centred on (cx, cy).
  function glyph(d, cx, cy, color) {
    ctx.save();
    ctx.translate(cx - 12, cy - 12);
    ctx.lineWidth = 1.75;
    ctx.lineCap = ctx.lineJoin = 'round';
    ctx.strokeStyle = rgba(color);
    ctx.stroke(new Path2D(d));
    ctx.restore();
  }
  // ControlSurface.kt: Controls, Type (ic_set_keyboard), Settings, Lock.
  function topRow(w) {
    EP.icon(ctx, 'controls', w / 2 - 72, 40, 24, pal.dim);
    glyph('M5 5H19A3 3 0 0 1 22 8V16A3 3 0 0 1 19 19H5A3 3 0 0 1 2 16V8A3 3 0 0 1 5 5ZM6 9.75H7.25M11.4 9.75H12.6M16.75 9.75H18M7.5 14.5H16.5', w / 2 - 24, 40, pal.dim);
    EP.icon(ctx, 'settings', w / 2 + 24, 40, 24, pal.dim);
    EP.icon(ctx, 'lock', w / 2 + 72, 40, 24, pal.dim);
  }

  function caption(s, [cx, cy]) {
    const size = 56, w = EP.measure(ctx, s, size, 'Bold') + 76;
    ctx.save();
    ctx.shadowColor = 'rgba(0,0,0,0.55)';
    ctx.shadowBlur = 30;
    ctx.shadowOffsetY = 10;
    EP.fillRR(ctx, cx - w / 2, cy - 48, w, 96, 48, PILL);
    ctx.restore();
    rr(cx - w / 2, cy - 48, w, 96, 48);
    stroke('#4A4D55', 2);
    txt(s, cx, cy + size * 0.35, size, INK, 'Bold');
  }

  // ---- materials ----
  const lin = (x0, y0, x1, y1, ...stops) => {
    const g = ctx.createLinearGradient(x0, y0, x1, y1);
    stops.forEach((c, i) => g.addColorStop(i / (stops.length - 1), c));
    return g;
  };
  function glow(x, y, r, color, sx = 1, sy = 1) {
    ctx.save();
    ctx.translate(x, y);
    ctx.scale(sx, sy);
    const g = ctx.createRadialGradient(0, 0, 0, 0, 0, r);
    g.addColorStop(0, color);
    g.addColorStop(1, color.replace(/[\d.]+\)$/, '0)'));
    ctx.fillStyle = g;
    ctx.fillRect(-r, -r, r * 2, r * 2);
    ctx.restore();
  }
  function shadowed(blur, dy, draw, a = 0.6) {
    ctx.save();
    ctx.shadowColor = `rgba(0,0,0,${a})`;
    ctx.shadowBlur = blur;
    ctx.shadowOffsetY = dy;
    draw();
    ctx.restore();
  }
  // A thick solid bar with a lit edge.
  function bar(x0, y0, x1, y1, w, color) {
    const len = Math.hypot(x1 - x0, y1 - y0) || 1, nx = -(y1 - y0) / len, ny = (x1 - x0) / len;
    const side = ny > 0 ? -1 : 1, o = w * 0.22 * side;
    line(x0, y0, x1, y1, color, w);
    line(x0 - nx * o, y0 - ny * o, x1 - nx * o, y1 - ny * o, 'rgba(0,0,0,0.28)', w * 0.34);
    line(x0 + nx * o, y0 + ny * o, x1 + nx * o, y1 + ny * o, 'rgba(255,255,255,0.45)', w * 0.22);
  }

  // ---- the phone: a pose is {cx, cy, w, h (the screen in dp), s (px per dp)} ----
  function phone(pose, screen) {
    const { cx, cy, w, h, s } = pose;
    ctx.save();
    ctx.translate(cx, cy);
    ctx.scale(s, s);
    ctx.translate(-w / 2, -h / 2);
    ctx.save();
    shadowed(90, 40, () => EP.fillRR(ctx, -13, -13, w + 26, h + 26, 57, '#08090B'), 0.75);
    rr(-13, -13, w + 26, h + 26, 57);
    stroke(lin(0, 0, w, h * 0.6, '#8C93A3', '#2C2F37', '#565C6A'), 4);
    rr(0, 0, w, h, 44);
    ctx.clip();
    screen(w, h);
    ctx.restore();
    ctx.restore();
  }
  // The main surface (ported renderer): four corner dials, now playing, transport. The media pieces can be placed anywhere in
  // the app (MediaPiece.kt), so `at` and `transport` may move them up into a cropped frame.
  function surface(o = {}) {
    return (w, h) => {
      const vol = o.vol ?? 62;
      const dial = (v, text, armed) => ({ ruler: EP.levelToRuler(v), text, armed });
      EP.drawSurface(ctx, w, h, {
        chrome: 0, // the port's top row is out of date: topRow draws 5.6.0's
        pal, radius: 44, trail: o.trail, fingers: o.fingers || [],
        dials: { VOL: dial(vol, String(Math.round(vol)), o.arm === 'VOL'), BRI: dial(o.bri ?? 70, String(o.bri ?? 70), false), ZOOM: { ruler: 0, text: '', armed: false }, SCRUB: dial(38, '1:12', false) },
        media: { a: 1, playing: true, app: 'Music', title: 'Morning Loop', sub: 'Music', at: o.at, transport: o.transport },
      });
      topRow(w);
    };
  }
  // A finger on the top-left corner dial, dragged down the left edge.
  const drag = (k) => {
    const y = lerp(34, 250, k), x = lerp(34, 22, Math.min(1, k * 2));
    const trail = Array.from({ length: 16 }, (_, i) => ({ x: lerp(x, 34, i / 20), y: Math.max(34, y - i * 9) }));
    return { fingers: [{ x, y }], trail };
  };
  // A phone whose screen starts at (cx - 195 s, top).
  const phoneAt = (cx, top, s, o, screen) => {
    if (o <= 0.01) return;
    ctx.save();
    ctx.globalAlpha *= o;
    phone({ cx, cy: top + 422 * s, w: 390, h: 844, s }, screen);
    ctx.restore();
  };

  // ---- a solid laptop, no logo: lid from `top`, a keyboard deck in perspective below; 0.8 w tall in all ----
  function laptop(cx, top, w, { a = 1, dim = 0, screen = null, empty = false, blur = 0 } = {}) {
    if (a <= 0.01) return;
    const h = w * 0.62, x = cx - w / 2, y1 = top + h, d = w * 0.15, x0 = cx - w * 0.6, x1 = cx + w * 0.6;
    ctx.save();
    ctx.globalAlpha *= a;
    if (blur) ctx.filter = `blur(${blur}px)`;
    glow(cx, y1 + d + w * 0.03, w * 0.72, 'rgba(0,0,0,0.8)', 1, 0.14);
    EP.fillRR(ctx, x, top, w, h, w * 0.035, lin(x, top, x + w, y1, '#565C69', '#2A2D35', '#1A1C22'));
    line(x + w * 0.035, top + 2, x + w * 0.965, top + 2, 'rgba(210,225,255,0.75)', Math.max(2, w * 0.006));
    const m = w * 0.028, sx = x + m, sy = top + m, sw = w - 2 * m, sh = h - 2 * m;
    ctx.save();
    rr(sx, sy, sw, sh, w * 0.016);
    ctx.fillStyle = empty ? lin(sx, sy, sx + sw, sy + sh, '#12151C', '#06070A') : lin(sx, sy, sx, sy + sh, '#26344F', '#121826');
    ctx.fill();
    ctx.clip();
    if (!empty) glow(cx, sy + sh * 0.2, sw * 0.6, 'rgba(77,163,255,0.20)');
    if (screen) screen(sx, sy, sw, sh);
    ctx.restore();
    ctx.beginPath();
    ctx.moveTo(x, y1);
    ctx.lineTo(x + w, y1);
    ctx.lineTo(x1, y1 + d);
    ctx.lineTo(x0, y1 + d);
    ctx.closePath();
    ctx.fillStyle = lin(0, y1, 0, y1 + d, '#24262D', '#4A4F5B');
    ctx.fill();
    for (let r = 0; r < 4; r++) {
      const ky = y1 + d * (0.08 + r * 0.145), half = w * (0.43 + r * 0.018), kw = (half * 2) / 12;
      for (let n = 0; n < 12; n++) EP.fillRR(ctx, cx - half + n * kw + kw * 0.08, ky, kw * 0.84, d * 0.11, kw * 0.14, '#14161B');
    }
    EP.fillRR(ctx, cx - w * 0.15, y1 + d * 0.69, w * 0.3, d * 0.24, d * 0.05, 'rgba(255,255,255,0.09)');
    EP.fillRR(ctx, x0, y1 + d, x1 - x0, w * 0.028, w * 0.014, lin(0, y1 + d, 0, y1 + d + w * 0.028, '#8A91A0', '#16181D'));
    if (dim > 0) {
      ctx.globalAlpha *= dim;
      EP.fillRR(ctx, x0, top, x1 - x0, h + d + w * 0.03, w * 0.035, GROUND);
    }
    ctx.restore();
  }
  // A solid page of release notes, tilted by `rot` and `skew`, 960 x 900, top centre at (cx, top).
  function page(cx, top, rot, skew, draw) {
    ctx.save();
    ctx.translate(cx, top + 450);
    ctx.transform(1, 0, skew, 1, 0, 0);
    ctx.rotate(rot);
    ctx.translate(-480, -450);
    shadowed(100, 50, () => EP.fillRR(ctx, 0, 0, 960, 900, 34, '#2A2D35'), 0.7);
    EP.fillRR(ctx, 0, 0, 960, 900, 34, lin(0, 0, 960, 900, '#3A3E49', '#262930', '#1C1E24'));
    line(36, 3, 924, 3, 'rgba(210,225,255,0.6)', 5);
    draw();
    ctx.restore();
  }
  const lines3 = (k) => [0, 1, 2].forEach((n) => EP.fillRR(ctx, 90, 200 + n * 90, [700, 560, 640][n] * k, 26, 13, '#6A6F7B'));
  function mark(cx, y, size) {
    shadowed(30, 12, () => EP.mark(ctx, cx - size / 2, y, size, false), 0.55);
  }
  // Below the content the picture falls into the dark, so a cropped hero never runs under the caption.
  function scrim() {
    ctx.fillStyle = lin(0, 1340, 0, 1452, 'rgba(16,17,22,0)', 'rgba(16,17,22,1)');
    ctx.fillRect(-3000, 1340, 7000, 112);
    ctx.fillStyle = GROUND;
    ctx.fillRect(-3000, 1451, 7000, 3000);
  }

  // ---- time ----
  const hit = (n) => T.hits[n];
  // 0 until `dur` before the hit, 1 from the hit on.
  const land = (t, n, dur = 0.4, e = hitEase, off = 0) => e((t - (hit(n) + off - dur)) / dur);
  // Where each scene's picture starts: with its line, except reel B's phone, which needs time to be drawn.
  const starts = () => T.lines.map((l, i) => (T.id === 'b' && i === 2 ? hit('phone') - 0.6 : i ? l.start - 0.2 : 0));
  const sceneAt = (t) => starts().filter((s) => t >= s).length - 1;

  // ---- type ----
  let shown = []; // the headlines drawn in this frame, so a caption that only repeats one is dropped
  const plainText = (s) => s.toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
  const fit = (s, size, width) => Math.min(size, (size * width) / EP.measure(ctx, s, size, 'Black'));
  // A line with *one blue word*, centred. k wipes it in from the left while it rises to rest.
  function words(s, x, y, size, k = 1, { width = 776, color = INK } = {}) {
    if (k <= 0) return;
    const plain = s.replaceAll('*', ''), fs = fit(plain, size, width), w = EP.measure(ctx, plain, fs, 'Black');
    let px = x - w / 2;
    ctx.save();
    if (ctx.globalAlpha > 0.5) shown.push(plain);
    if (k < 1) {
      ctx.beginPath();
      ctx.rect(x - w / 2 - 20, y - fs, (w + 40) * k, fs * 1.4);
      ctx.clip();
      ctx.translate(0, (1 - k) * fs * 0.25);
    }
    ctx.shadowColor = 'rgba(0,0,0,0.6)';
    ctx.shadowBlur = 36;
    ctx.shadowOffsetY = 10;
    s.split('*').forEach((part, i) => {
      txt(part, px, y, fs, i % 2 ? BLUE : color, 'Black', 'left');
      px += EP.measure(ctx, part, fs, 'Black');
    });
    ctx.restore();
  }

  // ---- reel A's hero: a dial of 60 ticks and a needle, always a true arc; every scene gives it new measures ----
  const N = 60, HALF = Math.PI / 2;
  const dialAt = (cx, cy, r, a0, a1, v, len, w, extra = {}) => ({ cx, cy, r, a0, a1, v, len, w, sy: 1, o: 1, n0: 0.45, n1: 1.04, ...extra });
  const P = (d, r, a) => [d.cx + Math.cos(a) * r, d.cy + Math.sin(a) * r * d.sy];
  const mixD = (p, q, k) => Object.fromEntries(Object.keys(q).map((n) => [n, typeof q[n] === 'number' ? lerp(p[n], q[n], k) : k < 0.5 ? p[n] : q[n]]));
  const tickOf = (d, i) => {
    const k = i / (N - 1), a = lerp(d.a0, d.a1, k), major = i % 5 === 0;
    return { a: P(d, d.r, a), b: P(d, d.r - (major ? d.len : d.len * (d.minor ?? 0.6)), a), color: k <= d.v + 1e-6 ? d.lit || INK : DIM, w: major ? d.w : d.w * 0.62 };
  };
  const needleOf = (d) => [...P(d, d.r * d.n0, lerp(d.a0, d.a1, d.v)), ...P(d, d.r * d.n1, lerp(d.a0, d.a1, d.v)), d.w * 2.1, d.needle || INK];
  function drawDial(d) {
    if (d.o <= 0.01) return;
    ctx.save();
    ctx.globalAlpha *= d.o;
    for (let i = 0; i < N; i++) {
      const s = tickOf(d, i);
      bar(...s.a, ...s.b, s.w, s.color);
    }
    bar(...needleOf(d));
    ctx.restore();
  }

  // ---- reel A ----
  // 1: macro. The curve runs off both sides; on "break" the end of the scale cracks off and stays apart in depth.
  const macroD = (v) => dialAt(0, 300, 1110, 0.15, 1.66, v, 180, 34);
  function macro(t) {
    const push = land(t, 'break', 0.55), c = land(t, 'break', 0.09);
    const d = macroD(lerp(0.74, 0.9, push));
    for (let i = 0; i < N; i++) {
      const s = tickOf(d, i), n = i - 47;
      if (n < 0 || c <= 0) {
        bar(...s.a, ...s.b, s.w, s.color);
        continue;
      }
      const dx = c * (((n * 53) % 7) - 3) * 22 - c * n * 4, dy = c * (((n * 31) % 5) * 26 - 30), turn = c * (((n * 17) % 9) - 4) * 0.22;
      const mx = (s.a[0] + s.b[0]) / 2 + dx, my = (s.a[1] + s.b[1]) / 2 + dy, a = Math.atan2(s.a[1] - s.b[1], s.a[0] - s.b[0]) + turn;
      const l = Math.hypot(s.a[0] - s.b[0], s.a[1] - s.b[1]) / 2;
      ctx.save();
      if (c > 0.5 && n % 3) ctx.filter = `blur(${n % 3 === 1 ? 5 : 11}px)`;
      bar(mx - Math.cos(a) * l, my - Math.sin(a) * l, mx + Math.cos(a) * l, my + Math.sin(a) * l, s.w * (n % 3 === 2 ? 1.5 : 1), s.color);
      ctx.restore();
    }
    bar(...needleOf(d));
  }
  const volA = (t) => lerp(0.3, 0.78, land(t, 'turn', 0.8));
  // 2: the phone in front, the laptop behind it with its volume bar.
  const PHONE_A = { cx: 464, top: 960, s: 1.6 };
  const cornerD = (cx, top, s, v) => dialAt(cx - 151 * s, top + 44 * s, 78 * s, Math.PI, Math.PI * 1.5, v, 14 * s, 6);
  const volumeScreen = (v) => (x, y, w, h) => {
    EP.icon(ctx, 'volume', x + 70, y + 64, 72, INK);
    txt(String(Math.round(v * 100)), x + w - 40, y + 96, 96, INK, 'Black', 'right');
    EP.fillRR(ctx, x + 30, y + 120, w - 60, 56, 28, '#3A4052');
    EP.fillRR(ctx, x + 30, y + 120, (w - 60) * v, 56, 28, INK);
  };
  // 3: TESTERS WANTED, 340 px a line; the D is a stem and the dial's ticks for its bowl.
  function wanted() {
    const fs = fit('WANTED', 400, 776), fs2 = fit('TESTERS', 400, 776);
    const pre = EP.measure(ctx, 'WANTE', fs, 'Black'), all = EP.measure(ctx, 'WANTED', fs, 'Black');
    return { fs, fs2, pre, x: 540 - all / 2, tall: 340 / (0.72 * fs), tall2: 340 / (0.72 * fs2) };
  }
  function bowlD() {
    const g = wanted(), r = g.fs * 0.36;
    return dialAt(g.x + g.pre + g.fs * 0.29, 1180 - g.fs * 0.36 * g.tall, r, -HALF, HALF, 0.62, g.fs * 0.17, g.fs * 0.05,
      { sy: g.tall, lit: BLUE, needle: BLUE, v: 1, minor: 1, n0: 0.4, n1: 0.5 });
  }
  function testers(t) {
    const g = wanted(), k = land(t, 'testers', 0.3), s = starts();
    if (k <= 0) return;
    // It moves up to be the next scene's header, and stays whole until 1.2 s after its hit.
    const m = inout(seg(t, s[3] - 0.1, hit('win'))), out = seg(t, hit('most') - 0.6, hit('most') - 0.35);
    if (out >= 1) return;
    ctx.save();
    ctx.globalAlpha = 1 - out;
    ctx.translate(540, lerp(450, 260, m) - out * 120);
    ctx.scale(lerp(1, 0.5, m), lerp(1, 0.5, m));
    ctx.translate(-540, -450 - (1 - k) * -180);
    ctx.globalAlpha *= k;
    shown.push('testers wanted');
    ctx.save();
    ctx.translate(0, 790);
    ctx.scale(1, g.tall2);
    txt('TESTERS', 540, 0, g.fs2);
    ctx.restore();
    ctx.save();
    ctx.translate(0, 1180);
    ctx.scale(1, g.tall);
    txt('WANTE', g.x, 0, g.fs, INK, 'Black', 'left');
    const x = g.x + g.pre + g.fs * 0.07;
    EP.fillRR(ctx, x, -g.fs * 0.72, g.fs * 0.17, g.fs * 0.72, 2, INK);
    for (const y of [-g.fs * 0.72, -g.fs * 0.15 / g.tall * 1.4]) EP.fillRR(ctx, x + g.fs * 0.1, y, g.fs * 0.14, (g.fs * 0.21) / g.tall, 0, INK);
    ctx.restore();
    drawDial(bowlD());
    ctx.restore();
  }
  // 4: the needle low and huge; three laptops in depth.
  const LAP = { win: [230, 800], mac: [540, 680], linux: [850, 800] };
  function pointerD(t) {
    const angle = (p) => Math.atan2(p[1] + 120 - 1760, p[0] - 540);
    let a = angle(LAP.win) - 0.16;
    for (const n of ['win', 'mac', 'linux']) a = lerp(a, angle(LAP[n]), land(t, n, 0.26));
    a = lerp(a, -HALF, land(t, 'most', 0.3));
    return dialAt(540, 1760, 540, -Math.PI, 0, clamp((a + Math.PI) / Math.PI), 90, 18, { n0: 0.2, n1: 1.16 });
  }
  const nameScreen = (name) => (x, y, w, h) => txt(name, x + w / 2, y + h / 2 + w * 0.08, Math.max(90, w * 0.22) * (w < 400 ? 0.85 : 1));
  function platforms(t) {
    const big = land(t, 'most', 0.45, inout);
    const win = () => laptop(LAP.win[0] + big * 310, lerp(LAP.win[1], 720, big), lerp(330, 300, big), { a: land(t, 'win', 0.3), dim: 0.5 * big, blur: 6 * big, screen: nameScreen('Windows') });
    win();
    laptop(lerp(LAP.mac[0], 292, big), lerp(LAP.mac[1], 860, big), lerp(330, 450, big), { a: land(t, 'mac', 0.3), screen: nameScreen('Mac') });
    laptop(lerp(LAP.linux[0], 788, big), lerp(LAP.linux[1], 860, big), lerp(330, 450, big), { a: land(t, 'linux', 0.3), screen: nameScreen('Linux') });
  }
  const timerD = (v) => dialAt(540, 860, 440, -HALF, Math.PI * 1.5, v, 100, 17, { n0: 0.6, n1: 1.0, lit: INK, needle: BLUE });
  // 5 and the start of 6: the timer, the snapped tick flying at the camera, then its ticks fall and become the ground.
  function timer(t) {
    const k = land(t, 'twenty', 1.3), s4 = starts()[4];
    const d = mixD(pointerD(t), timerD(k), inout(seg(t, s4, s4 + 0.35)));
    const s = land(t, 'snap', 0.45, inout), fall = land(t, 'failed', 0.45, inout);
    ctx.save();
    ctx.globalAlpha = 1 - fall;
    txt(String(Math.round(20 * k)), 540, 985 + fall * 300, 440);
    txt('minutes', 540, 1120 + fall * 300, 90, GREY, 'Bold');
    ctx.restore();
    for (let i = 0; i < N; i++) {
      const a = tickOf(d, i), row = i % 2, x = -90 + Math.floor(i / 2) * 43;
      const to = [[x, row ? 1372 : 1290], [x, row ? 1420 : 1322]];
      const drop = clamp(fall * 1.3 - ((i * 7) % 10) * 0.03);
      const p = mixP(a.a, to[0], drop), q = mixP(a.b, to[1], drop);
      if (i === 10 && s > 0) continue;
      bar(...p, ...q, lerp(a.w, row ? 14 : 9, drop), drop > 0.5 ? (row ? GREY : DIM) : a.color);
    }
    if (fall < 1) bar(...needleOf(d).slice(0, 4), d.w * 2.1 * (1 - fall), BLUE);
    if (s > 0 && fall < 1) {
      const a = tickOf(d, 10), p = mixP(a.a, [1120, 1180], s), q = mixP(a.b, [800, 1420], s);
      ctx.save();
      ctx.globalAlpha = 1 - fall;
      ctx.filter = `blur(${Math.round(s * 9)}px)`;
      bar(...p, ...q, lerp(a.w, 80, s), INK);
      ctx.restore();
    }
  }
  // 6: the three words act out their meaning.
  function complaints(t) {
    const a = land(t, 'failed', 0.22);
    if (a > 0) {
      ctx.save();
      ctx.translate(lerp(540, 556, a), lerp(330, 540, a));
      ctx.rotate(a * 0.07);
      words('FAILED?', 0, 0, 250, 1);
      ctx.restore();
    }
    const sl = land(t, 'slow', 0.7);
    if (sl > 0) {
      ctx.save();
      ctx.globalAlpha = 0.16;
      for (const n of [2, 1]) txt('SLOW?', 540 - (1 - sl) * 600 - n * 34, 870, 240);
      ctx.restore();
      words('SLOW?', 540 - (1 - sl) * 600, 870, 240, 1);
    }
    const u = land(t, 'ugly', 0.16);
    if (u > 0) {
      const fs = 250, dy = [0, -30, 18, -12, 34], gap = [0, 2, 40, 44, 84], w = EP.measure(ctx, 'UGLY?', fs, 'Black') + 84, k = Math.min(1, 776 / w);
      shown.push('ugly');
      ctx.save();
      ctx.translate(540, 1190);
      ctx.rotate(-0.08);
      ctx.scale(k, k);
      ctx.translate(-w / 2, 0);
      ctx.globalAlpha = u;
      shadowed(36, 10, () => [...'UGLY?'].forEach((c, n) => txt(c, EP.measure(ctx, 'UGLY?'.slice(0, n), fs, 'Black') + gap[n], dy[n], fs, BLUE, 'Black', 'left')));
      ctx.restore();
    }
  }
  const urlD = () => dialAt(540, 1100, 560, -Math.PI, 0, 0.8, 100, 20, { n0: 0.5 });

  function reelA(t, place) {
    const i = sceneAt(t), s = starts();
    const hook = () => {
      words('Help me', 540, 430, 220);
      words('*break* it.', 540, 640, 220);
    };
    if (i <= 1 || (i === 2 && t < hit('testers') - 0.2)) {
      const k = land(t, 'deck', 0.5, inout), gone = seg(t, hit('testers') - 0.45, hit('testers') - 0.2);
      if (k > 0) {
        place('hero', () => {
          ctx.globalAlpha = 1 - gone;
          laptop(668, lerp(900, 720, k), 700, { a: seg(k, 0.3, 1), screen: volumeScreen(volA(t)) });
          const cx = lerp(1010, PHONE_A.cx, k), top = lerp(250, PHONE_A.top, k), sc = lerp(3.6, PHONE_A.s, k);
          phoneAt(cx, top, sc, seg(k, 0, 0.45) * (1 - gone), surface({ vol: Math.round(volA(t) * 100), arm: 'VOL' }));
          ctx.globalAlpha = 1 - seg(k, 0, 0.35);
          if (ctx.globalAlpha > 0) macro(t);
          ctx.globalAlpha = 1;
          drawDial({ ...mixD(macroD(0.9), cornerD(cx, top, sc, volA(t)), k), o: seg(k, 0, 0.35) * (1 - seg(k, 0.75, 1)) });
          scrim();
        });
        place('type', () => {
          ctx.globalAlpha = 1 - gone;
          words('A complete', 540, 390, 170, land(t, 'deck', 0.3, hitEase, 0.35));
          words('control', 540, 540, 170, land(t, 'deck', 0.3, hitEase, 0.62));
          words('*deck*', 540, 705, 170, land(t, 'deck', 0.3, hitEase, 0.62));
        });
      } else place('hero', () => macro(t));
      if (i === 0 || t < hit('deck') - 0.4) place('type', () => {
        ctx.globalAlpha = 1 - seg(t, hit('deck') - 0.55, hit('deck') - 0.4);
        hook();
      });
    }
    if (i === 2 || i === 3 || (i === 1 && t > hit('testers') - 0.45)) place('full', () => testers(t));
    if (i === 3) {
      place('hero', () => {
        platforms(t);
        const k = seg(t, hit('testers') + 1.2, hit('testers') + 1.5);
        if (k > 0) drawDial({ ...pointerD(t), o: k });
        scrim();
      });
      place('type', () => {
        const k = land(t, 'most', 0.3);
        words('Mac +', 540, 360, 170, k);
        words('Linux', 540, 520, 170, k);
        words('*most.*', 540, 680, 170, k);
      });
    }
    if (i === 4 || (i === 5 && t < hit('failed'))) place('full', () => timer(t));
    if (i === 5 && t >= hit('failed') - 0.25) {
      if (t >= hit('failed')) place('full', () => timer(t));
      place('full', () => complaints(t));
    }
    if (i === 6 || (i === 7 && t < hit('url'))) {
      const k = land(t, 'note', 0.5, inout), away = land(t, 'url', 0.45, inout), type = land(t, 'thanks', 0.4);
      if (i === 6 && k < 1) place('full', () => {
        ctx.globalAlpha = 1 - k;
        timer(hit('failed') + 1);
        // The three words flatten into plain lines.
        ctx.translate(0, 870);
        ctx.scale(1, lerp(1, 0.08, k));
        ctx.translate(0, -870);
        complaints(t);
      });
      place('hero', () => {
        ctx.globalAlpha = k;
        page(540 + away * 1400, lerp(900, 670, k), -0.045, -0.04, () => {
          txt('Release notes', 90, 130, 96, INK, 'Black', 'left');
          lines3(k);
          txt('Thanks to', 90, 570, 156, INK, 'Black', 'left');
          EP.fillRR(ctx, lerp(100, 800, type), 440, 26, 165, 6, INK);
        });
        scrim();
      });
      place('type', () => {
        ctx.globalAlpha = 1 - away;
        words('Testers are', 540, 380, 170, land(t, 'note', 0.3));
        words('*credited.*', 540, 560, 170, land(t, 'note', 0.3));
      });
    }
    if (i === 7) {
      const k = land(t, 'url', 0.45, inout), back = seg(t, T.duration - 0.45, T.duration - 0.1);
      place('full', () => {
        ctx.globalAlpha = (1 - back) * seg(k, 0.1, 0.6);
        drawDial({ ...urlD(), cy: urlD().cy + (1 - k) * 500, o: 1 });
        mark(540, 250 - (1 - k) * 80, 240);
        ctx.globalAlpha = (1 - back) * k;
        words('get*edgepad*.com', 540, 1280 + (1 - k) * 200, 112, 1);
        ctx.globalAlpha *= 1;
        txt('Free and open source', 540, 1390 + (1 - k) * 200, 60, GREY, 'Bold');
      });
      if (back > 0) {
        place('hero', () => {
          ctx.globalAlpha = back;
          macro(0);
        });
        place('type', () => {
          ctx.globalAlpha = back;
          hook();
        });
      }
    }
  }

  // ---- reel B: one block cursor, and what it draws ----
  const mono = (s, x, y, size, color = INK) => {
    ctx.font = `700 ${size}px 'JetBrains Mono', monospace`;
    ctx.fillStyle = color;
    ctx.textAlign = 'left';
    ctx.textBaseline = 'alphabetic';
    ctx.fillText(s, x, y);
    return ctx.measureText(s).width;
  };
  const block = (r, color = BLUE, o = 1) => {
    if (o <= 0) return;
    ctx.save();
    ctx.globalAlpha *= o;
    ctx.shadowColor = color;
    ctx.shadowBlur = 40;
    EP.fillRR(ctx, r[0], r[1], r[2], r[3], Math.min(8, r[2] / 2), color);
    ctx.restore();
  };
  // A terminal window seen close, running off the right of the frame.
  function shell(x, y, w, h) {
    shadowed(100, 45, () => EP.fillRR(ctx, x, y, w, h, 40, '#0C0E13'), 0.75);
    ctx.save();
    rr(x, y, w, h, 40);
    ctx.clip();
    ctx.fillStyle = lin(x, y, x + w, y + h, '#1A2233', '#0C0E13', '#090A0E');
    ctx.fillRect(x, y, w, h);
    glow(x, y + h * 0.5, h * 0.55, 'rgba(77,163,255,0.14)', 0.5, 1);
    ctx.fillStyle = '#2A2E39';
    ctx.fillRect(x, y, w, 96);
    for (const n of [0, 1, 2]) {
      ctx.beginPath();
      ctx.arc(x + 60 + n * 60, y + 48, 17, 0, Math.PI * 2);
      ctx.fillStyle = '#6A6F7B';
      ctx.fill();
    }
    ctx.restore();
    rr(x, y, w, h, 40);
    stroke(lin(x, y, x + w * 0.5, y + h, '#9DB4D8', '#2C2F37', '#3C4250'), 4);
  }
  // The question typed as it is spoken; returns where the cursor stands after it.
  function terminal(t, full = false, o = 1) {
    const n = full ? 99 : 1 + ['k2', 'k3', 'k4', 'k5'].filter((k) => t >= hit(k)).length;
    const rows = [['Does', 'it'], ['run', 'on'], ['Linux?']];
    let used = 0, at = [170, 608, 84, 160];
    ctx.save();
    ctx.globalAlpha *= o;
    shell(90, 340, 1320, 1100);
    mono('$', 170, 560, 110, GREY);
    rows.forEach((row, r) => {
      const part = row.slice(0, Math.max(0, n - used));
      used += row.length;
      if (!part.length) return;
      const y = 750 + r * 220, w = mono(part.join(' '), 170, y, 160, r === 2 ? BLUE : INK);
      at = [170 + w + 20, y - 130, 84, 160];
    });
    ctx.restore();
    if (o > 0.5) shown.push('does it run on linux');
    return at;
  }
  const poly = (pts, k, color = INK, width = 9) => {
    const len = pts.slice(1).map((p, i) => Math.hypot(p[0] - pts[i][0], p[1] - pts[i][1]));
    let left = len.reduce((a, b) => a + b, 0) * clamp(k), end = pts[0];
    ctx.beginPath();
    ctx.moveTo(...pts[0]);
    for (let i = 0; i < len.length && left > 0; i++) {
      end = mixP(pts[i], pts[i + 1], Math.min(1, left / len[i]));
      ctx.lineTo(...end);
      left -= len[i];
    }
    if (k > 0) stroke(color, width);
    return end;
  };
  const LID = [[100, 1246], [100, 700], [980, 700], [980, 1246], [1068, 1378], [12, 1378], [100, 1246], [980, 1246]];
  const PHONE_B = { cx: 540, top: 760, s: 1.95 };
  const OUTLINE = [[945, 1470], [945, 790], [925, 748], [880, 732], [200, 732], [155, 748], [135, 790], [135, 1470]];
  const rect = (p, q, k) => p.map((v, i) => lerp(v, q[i], k));
  const CURSOR_B2 = [508, 900, 64, 140];
  // 4: top half a Linux terminal, bottom half a plain Mac-like desktop.
  function halves(t) {
    const x = -1200, w = 3500;
    ctx.fillStyle = lin(0, 0, 0, 955, '#141A26', '#0B0D12');
    ctx.fillRect(x, -600, w, 1555);
    ['$ uname -s', 'Linux', '$ lsb_release -d', '$ echo $XDG_SESSION_TYPE', 'wayland', '$'].forEach((l, n) => mono(l, 60, 120 + n * 150, 58, 'rgba(169,172,180,0.2)'));
    ctx.fillStyle = lin(0, 965, 0, 1920, '#3A4766', '#1B2234', '#12141C');
    ctx.fillRect(x, 965, w, 1600);
    glow(820, 1100, 620, 'rgba(160,180,230,0.16)');
    ctx.fillStyle = 'rgba(10,12,18,0.55)';
    ctx.fillRect(x, 965, w, 60);
    for (const [dx, dw] of [[60, 90], [180, 70], [280, 70], [860, 150]]) EP.fillRR(ctx, dx, 985, dw, 20, 10, 'rgba(242,243,245,0.5)');
    EP.fillRR(ctx, 180, 1610, 720, 140, 40, 'rgba(255,255,255,0.13)');
    for (let n = 0; n < 6; n++) EP.fillRR(ctx, 204 + n * 114, 1630, 100, 100, 24, ['#6E7788', '#8790A3', '#545C6E', '#9AA2B3', '#646D80', '#7B8496'][n]);
    ctx.fillStyle = INK;
    ctx.fillRect(x, 952, w, 14);
  }
  function fields(t, out = 0) {
    const a = land(t, 'worked', 0.25), b = land(t, 'broke', 0.25);
    [[540, 'Your distro'], [1090, 'What you saw']].forEach(([y, label], n) => {
      const on = n ? b : a * (1 - b);
      shadowed(60, 24, () => EP.fillRR(ctx, 90, y, 900, 250, 40, '#1D2029'), 0.6);
      rr(90, y, 900, 250, 40);
      stroke(on > 0.5 ? INK : '#4A4F5C', on > 0.5 ? 9 : 4);
      txt(label, 230, y + 150, 72, GREY, 'Bold', 'left');
    });
    words('Worked?', 540, 480, 200, a);
    words('Broke?', 540, 1030, 200, b);
    block(rect([150, 590, 34, 150], [150, 1140, 34, 150], inout(b)), BLUE, a * (1 - out));
  }

  function reelB(t, place) {
    const i = sceneAt(t), s = starts();
    if (i === 0) place('full', () => block(terminal(t)));
    if (i === 1) {
      place('hero', () => {
        const k = land(t, 'lid', 1.2, inout), solid = seg(t, hit('lid') - 0.3, hit('lid'));
        if (solid < 1) poly(LID, k / 0.8, rgba([242, 243, 245], 1 - solid), 10);
        laptop(540, 700, 880, { a: solid, empty: true });
        const tip = k < 0.8 ? poly(LID, k / 0.8, 'rgba(0,0,0,0)') : LID[LID.length - 1];
        const r = [tip[0] - 32, tip[1] - 70, 64, 140];
        block(rect(r, CURSOR_B2, land(t, 'lid', 0.3, inout)), INK);
      });
      place('type', () => {
        words('No Linux', 540, 420, 180, land(t, 'lid', 0.3));
        words('*report* yet.', 540, 610, 180, land(t, 'lid', 0.3));
      });
    }
    if (i === 2) {
      place('hero', () => {
        const k = land(t, 'phone', 0.55, inout), real = seg(t, hit('phone') - 0.22, hit('phone')), v = land(t, 'turn', 0.8);
        laptop(540, 700, 880, { a: 1 - seg(k, 0, 0.5), empty: true });
        if (real < 1) poly(OUTLINE, k / 0.7, rgba([242, 243, 245], 1 - real), 11);
        phoneAt(PHONE_B.cx, PHONE_B.top, PHONE_B.s, real, surface({ vol: Math.round(lerp(40, 72, v)), arm: 'VOL', ...drag(v * 0.45) }));
        // The cursor flies to the corner and turns into the dial's needle.
        const c = inout(seg(t, hit('phone') - 0.55, hit('phone'))), to = [PHONE_B.cx - 172 * PHONE_B.s, PHONE_B.top + 22 * PHONE_B.s];
        if (c < 1) {
          ctx.save();
          ctx.translate(...mixP([540, 970], to, c));
          ctx.rotate(-Math.PI / 4 * c);
          block([-lerp(32, 9, c), -lerp(70, 40, c), lerp(64, 18, c), lerp(140, 80, c)], c > 0.6 ? BLUE : INK);
          ctx.restore();
        }
        scrim();
      });
      place('type', () => {
        words('A complete', 540, 390, 170, land(t, 'phone', 0.3, hitEase, 0.35));
        words('control', 540, 540, 170, land(t, 'phone', 0.3, hitEase, 0.62));
        words('*deck*', 540, 690, 170, land(t, 'phone', 0.3, hitEase, 0.62));
      });
    }
    if (i === 3) {
      place('full', () => halves(t));
      place('full', () => {
        const a = land(t, 'need1', 0.3), b = land(t, 'need2', 0.3), mac = seg(t, hit('need1') + 0.2, hit('need1') + 0.5);
        words('Linux', 540, 390, 180);
        words('testers.', 540, 570, 180);
        words('I NEED YOU', 540 - (1 - a) * 1400, 820, 200, a > 0 ? 1 : 0);
        ctx.globalAlpha = mac;
        words('Mac', 540 + (1 - mac) * 120, 1140, 170);
        words('testers.', 540 + (1 - mac) * 120, 1285, 160);
        ctx.globalAlpha = 1;
        words('*I NEED YOU*', 540 + (1 - b) * 1400, 1430, 200, b > 0 ? 1 : 0);
      });
    }
    if (i === 4) place('full', () => {
      // The split line turns upright and becomes the hand.
      const up = inout(seg(t, s[4], s[4] + 0.22)), v = land(t, 'clock', 1.1), a = -HALF + v * Math.PI * 2;
      const d = { cx: 540, cy: 820, sy: 1 };
      for (let n = 0; n < 60; n++) {
        const g = -HALF + (n / 60) * Math.PI * 2;
        ctx.globalAlpha = up;
        bar(...P(d, 440, g), ...P(d, n % 5 ? 395 : 355, g), n % 5 ? 10 : 17, n / 60 <= v ? INK : DIM);
      }
      ctx.globalAlpha = seg(t, s[4] + 0.15, s[4] + 0.3);
      txt('20', 540, 1150, 440);
      txt('minutes', 540, 1390, 100, BLUE, 'Black');
      ctx.globalAlpha = 1;
      if (up < 1) bar(...mixP([-60, 960], [540, 820], up), ...mixP([1140, 960], [540, 450], up), lerp(14, 46, up), INK);
      else bar(540, 820, ...P(d, 370, a), 46, INK);
    });
    if (i === 5) place('full', () => {
      ctx.globalAlpha = seg(t, s[5], s[5] + 0.25);
      ctx.translate(0, (1 - inout(seg(t, s[5], s[5] + 0.3))) * 200);
      fields(t);
    });
    if (i === 6 || (i === 7 && t < s[7] + 0.4)) {
      const k = land(t, 'note', 0.5, inout);
      if (i === 6 && k < 1) place('full', () => {
        ctx.translate(-k * 1300, 0);
        fields(t, k);
      });
      place('hero', () => {
        page(540 + (1 - k) * 1300, 700, 0.11, 0.05, () => {
          txt('Release notes', 90, 130, 96, INK, 'Black', 'left');
          lines3(1);
          txt('Thanks to', 90, 560, 156, INK, 'Black', 'left');
          EP.fillRR(ctx, 800, 430, 26, 165, 6, INK);
        });
        scrim();
      });
      place('type', () => {
        words('Testers are', 540, 380, 170, land(t, 'note', 0.3));
        words('*credited.*', 540, 560, 170, land(t, 'note', 0.3));
      });
    }
    if (i === 7) {
      // Into the light of the cursor, out at the terminal of the first scene.
      const into = inout(seg(t, s[7], s[7] + 0.4)), out = inout(seg(t, s[7] + 0.4, hit('tell'))), said = seg(t, hit('tell') - 0.35, hit('tell'));
      const wipe = seg(t, T.duration - 0.45, T.duration - 0.1);
      if (t >= s[7] + 0.4) place('full', () => {
        const at = terminal(t, true, lerp(0.22, 1, wipe));
        block(at, BLUE, wipe);
        ctx.globalAlpha = 1 - wipe;
        words('YOU', 540, 640, 260, said);
        words('TELL ME.', 540, 890, 260, said);
        txt('getedgepad.com', 540, 1300, 76, INK, 'Bold');
      });
      const light = t < s[7] + 0.4 ? into : 1 - out;
      if (light > 0) place('full', () => {
        ctx.globalCompositeOperation = 'lighter';
        glow(540, 900, 200 + light * 1100, `rgba(77,163,255,${0.7 * light})`);
        glow(540, 900, 100 + light * 420, `rgba(215,235,255,${0.55 * light})`);
      });
    }
  }

  // ---- the frame ----
  // Where the design groups sit in each shape: [scale, dx, dy], and the caption. `full` is for scenes with one group.
  const SHAPES = {
    '1080x1920': { type: [1, 0, 0], hero: [1, 0, 0], full: [1, 0, 0], cap: [540, 1500] },
    '1080x1440': { type: [0.86, 76, -110], hero: [0.86, 76, -110], full: [0.86, 76, -110], cap: [540, 1330] },
    '1920x1080': { type: [0.8, 70, 110], hero: [0.76, 990, -250], full: [0.75, 555, -100], cap: [960, 1000] },
  };
  // The hero's light in each scene, in design units.
  const LIGHTS = {
    a: [[300, 1000], [600, 1000], [540, 800], [540, 1200], [540, 860], [540, 900], [430, 1100], [540, 1000]],
    b: [[500, 850], [540, 950], [540, 1100], [540, 960], [540, 820], [300, 800], [620, 1100], [540, 850]],
  };
  const layers = {};
  function layer(key, w, h, draw) {
    if (!layers[key]) {
      const c = document.createElement('canvas');
      c.width = w;
      c.height = h;
      const main = ctx;
      ctx = c.getContext('2d');
      draw();
      ctx = main;
      layers[key] = c;
    }
    return layers[key];
  }
  // Far layer, out of focus: huge dial ticks in A, faint terminal lines in B.
  const far = (reel) => layer(`far${reel}${W}x${H}`, W, H, () => {
    ctx.filter = 'blur(9px)';
    if (reel === 'a') {
      for (const [cx, cy, r, a0] of [[W * 1.05, H * 0.12, W * 0.62, 1.4], [-W * 0.1, H * 0.86, W * 0.7, -1.4]]) {
        for (let n = 0; n < 26; n++) {
          const a = a0 + n * 0.085, len = n % 5 ? 70 : 130;
          line(cx + Math.cos(a) * r, cy + Math.sin(a) * r, cx + Math.cos(a) * (r - len), cy + Math.sin(a) * (r - len), 'rgba(200,215,245,0.11)', n % 5 ? 16 : 26);
        }
      }
    } else {
      const l = ['$ adb devices', '$ uname -r', '> connected', '$ edgepad', '$ ls ~/.config', '> waiting'];
      for (let n = 0; n * 190 < H; n++) mono(l[n % l.length], n % 2 ? W * 0.5 : 30, 90 + n * 190, 52, 'rgba(200,215,245,0.10)');
    }
  });
  // Near the camera, blurred and cut by the edge: a tick in A, a cursor in B.
  const near = (reel) => layer(`near${reel}`, 520, 520, () => {
    ctx.filter = 'blur(26px)';
    if (reel === 'a') bar(140, 390, 390, 130, 96, '#59606F');
    else EP.fillRR(ctx, 180, 90, 150, 330, 20, '#39485F');
  });
  function ground(lx, ly) {
    ctx.fillStyle = GROUND;
    ctx.fillRect(0, 0, W, H);
    glow(lx, ly, Math.max(W, H) * 0.7, 'rgba(35,38,46,1)');
    glow(lx, ly, Math.min(W, H) * 0.85, 'rgba(77,163,255,0.20)');
  }
  // Captions: one to three words, broken after punctuation.
  function captions() {
    const out = [];
    for (const l of T.lines) {
      let group = [];
      l.words.forEach((w, i) => {
        group.push(w);
        if (group.length === 3 || /[.,?!:]$/.test(w[0]) || i === l.words.length - 1) {
          out.push([group[0][1], group.at(-1)[2], group.map((x) => x[0]).join(' ').replace(/[.,:]$/, '')]);
          group = [];
        }
      });
    }
    return out;
  }
  const mixP = (p, q, k) => [lerp(p[0], q[0], k), lerp(p[1], q[1], k)];
  function film(reel, t, { noCaption = false } = {}) {
    const shape = SHAPES[`${W}x${H}`];
    const s = starts(), i = sceneAt(t), end = i + 1 < s.length ? s[i + 1] : T.duration;
    const spot = mixP(LIGHTS[reel][Math.max(0, i - 1)], LIGHTS[reel][i], i ? inout(seg(t, s[i], s[i] + 0.4)) : 1);
    const [hk, hx, hy] = shape.full;
    shown = [];
    ctx.save();
    ground(spot[0] * hk + hx, spot[1] * hk + hy);
    ctx.drawImage(far(reel), 0, 0);
    // One slow push during each scene, eased back as the next one starts. Off while motion is measured.
    const loop = i === 0 || i === s.length - 1;
    const drift = still || loop ? 1 : 1 + 0.03 * seg(t, s[i], end) * (1 - seg(t, end - 0.3, end));
    const place = (group, draw) => {
      const [k, dx, dy] = shape[group];
      ctx.save();
      ctx.translate(W / 2, H / 2);
      ctx.scale(drift, drift);
      ctx.translate(-W / 2, -H / 2);
      ctx.translate(dx, dy);
      ctx.scale(k, k);
      draw();
      ctx.restore();
    };
    (reel === 'a' ? reelA : reelB)(t, place);
    if (i % 2) ctx.drawImage(near(reel), -200, -210);
    else ctx.drawImage(near(reel), W - 330, H - 420);
    ctx.restore();
    if (noCaption) return;
    const c = C[reel].find(([a, b]) => t >= a - 0.05 && t < b + 0.12);
    if (c && !` ${plainText(shown.join(' '))} `.includes(` ${plainText(c[2])} `)) caption(c[2], shape.cap);
  }

  // ---- the post image: the headline, and the phone in front of a laptop ----
  const POSTS = {
    '1080x1350': { x: 540, y: 64, w: 920, up: { cx: 540, top: 596, s: 1.5 }, lap: [540, 700, 860], at: 0.36, id: 400, ask: 468, url: 532, size: 122, idSize: 42 },
    '1600x900': { x: 450, y: 190, w: 780, up: { cx: 1215, top: 90, s: 1.3 }, lap: [1215, 250, 620], at: 0.45, id: 570, ask: 644, url: 730, size: 140, idSize: 36 },
  };
  function post() {
    const p = POSTS[`${W}x${H}`];
    ground(p.up.cx, p.up.top + 300);
    ctx.drawImage(far('a'), 0, 0);
    laptop(...p.lap, { screen: volumeScreen(0.68) });
    phoneAt(p.up.cx, p.up.top, p.up.s, 1, surface({ vol: 68, arm: 'VOL', ...drag(0.45), at: [0.5, p.at], transport: [0.5, p.at + 0.11] }));
    words('Help me', p.x, p.y + p.size * 0.85, p.size, 1, { width: p.w });
    words('*break* Edgepad.', p.x, p.y + p.size * 1.93, p.size, 1, { width: p.w });
    txt('A complete control deck for your laptop.', p.x, p.id, p.idSize, INK, 'Bold');
    txt('Testers wanted. Mac and Linux most.', p.x, p.ask, p.idSize + 4, INK, 'Black');
    txt('getedgepad.com', p.x, p.url, 40, GREY, 'Bold');
    ctx.drawImage(near('a'), W - 330, H - 420);
  }

  // How far apart, in seconds, the picture's stop and each cue's time are, measured on the drawn frames: the last frame
  // near the hit that still differs from the one before it by more than a fifth of the biggest change there.
  function stops(reel, names) {
    const small = document.createElement('canvas');
    small.width = 270;
    small.height = 480;
    const g = small.getContext('2d', { willReadFrequently: true });
    const shot = (t) => {
      film(reel, t, { noCaption: true });
      g.drawImage(ctx.canvas, 0, 0, 270, 480);
      return g.getImageData(0, 0, 270, 480).data;
    };
    still = true;
    const out = {};
    for (const n of names) {
      // Only moves inside the cue's own scene: a scene change is a far bigger difference and would hide them.
      const t0 = Math.max(hit(n) - 0.4, starts()[sceneAt(hit(n))] + 0.02), diffs = [];
      let prev = shot(t0);
      for (let f = 1; t0 + f / 60 <= hit(n) + 0.07; f++) {
        const t = t0 + f / 60, now = shot(t);
        let d = 0;
        for (let p = 0; p < now.length; p += 4) d += Math.abs(now[p] - prev[p]);
        diffs.push([t, d]);
        prev = now;
      }
      const peak = Math.max(...diffs.map((x) => x[1]));
      film(reel, hit(n)); // with its caption, so a broken frame stops the job
      out[n] = peak < 2000 ? null : +diffs.filter((x) => x[1] > peak * 0.2).at(-1)[0].toFixed(3);
    }
    still = false;
    return out;
  }

  EP.reels = {
    init(canvas, w, h) {
      canvas.width = W = w;
      canvas.height = H = h;
      ctx = canvas.getContext('2d');
    },
    load(timing) {
      T = timing;
      C[T.id] = captions();
    },
    film,
    post,
    stops,
    cover(reel) {
      still = true;
      film(reel, reel === 'a' ? 0.02 : T.hits.k5 + 0.1, { noCaption: true });
      still = false;
    },
  };
})();
