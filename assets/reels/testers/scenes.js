// The two reels as timelines: every frame is a function of the time t. A still is a frame of the film, so what is approved
// is what is rendered. Hit times come from window.TIMING (sound.py): one cue list per reel drives picture and sound.
// The rule of every move: it ENDS on its hit, fastest just before, then still. No bounce, overshoot or pulse.
(function () {
  const { clamp, lerp, seg, rgba } = EP;
  const INK = '#F2F3F5', GREY = '#9A9CA3', BLUE = '#4DA3FF', PILL = '#2B2D33', GROUND = '#1E2026', DIM = '#5C606A';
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

  // ---- the phone, the one hero: a pose is {cx, cy, w, h (the screen in dp), s (px per dp)} ----
  function phone(pose, screen) {
    const { cx, cy, w, h, s } = pose;
    ctx.save();
    ctx.translate(cx, cy);
    ctx.scale(s, s);
    ctx.translate(-w / 2, -h / 2);
    ctx.save();
    ctx.shadowColor = 'rgba(0,0,0,0.6)';
    ctx.shadowBlur = 60;
    ctx.shadowOffsetY = 24;
    EP.fillRR(ctx, -11, -11, w + 22, h + 22, 55, '#08090B');
    ctx.restore();
    rr(-11, -11, w + 22, h + 22, 55);
    stroke('rgba(255,255,255,0.22)', 2);
    rr(0, 0, w, h, 44);
    ctx.clip();
    screen(w, h);
    ctx.restore();
  }

  // The main surface (ported renderer): four corner dials, now playing, transport.
  function surface(o = {}) {
    return (w, h) => {
      const vol = o.vol ?? 62;
      const dial = (v, text, armed) => ({ ruler: EP.levelToRuler(v), text, armed });
      EP.drawSurface(ctx, w, h, {
        chrome: 0, // the port's top row is out of date: topRow draws 5.6.0's
        pal, radius: 44, trail: o.trail, fingers: o.fingers || [],
        dials: { VOL: dial(vol, String(Math.round(vol)), o.arm === 'VOL'), BRI: dial(o.bri ?? 70, String(o.bri ?? 70), false), ZOOM: { ruler: 0, text: '', armed: false }, SCRUB: dial(38, '1:12', false) },
        media: o.media === false ? null : { a: 1, playing: true, app: 'Music', title: 'Morning Loop', sub: 'Music' },
      });
      topRow(w);
    };
  }
  // A finger on the top-left corner dial, dragged down the left edge; the level stops at 100 while the finger goes on.
  const drag = (k) => {
    const y = lerp(34, 250, k), x = lerp(34, 22, Math.min(1, k * 2));
    const trail = Array.from({ length: 16 }, (_, i) => ({ x: lerp(x, 34, i / 20), y: Math.max(34, y - i * 9) }));
    return { fingers: [{ x, y }], trail };
  };

  // ---- the other objects ----
  function laptop(cx, y, w, { dim = 0, label = '', mark = null, a = 1, size = 46, level = null, lit = false } = {}) {
    const h = w * 0.6, x = cx - w / 2;
    ctx.save();
    ctx.globalAlpha *= a;
    EP.fillRR(ctx, x, y, w, h, 20, dim > 0.5 ? '#16181C' : '#262930');
    ctx.save();
    ctx.globalAlpha *= 1 - 0.65 * dim;
    rr(x, y, w, h, 20);
    stroke(lit ? BLUE : INK, lit ? 10 : 7);
    line(x - w * 0.09, y + h + 18, x + w * 1.09, y + h + 18, lit ? BLUE : INK, 12);
    ctx.restore();
    if (label) txt(label, cx, y + h + 34 + size, size, lit ? BLUE : INK, 'Bold');
    if (mark === 'open') {
      ctx.beginPath();
      ctx.arc(cx, y + h / 2, Math.min(58, h * 0.24), 0, Math.PI * 2);
      stroke(BLUE, 10);
    }
    if (level !== null) {
      EP.fillRR(ctx, x + w * 0.14, y + h / 2 - 14, w * 0.72, 28, 14, '#3A3D45');
      EP.fillRR(ctx, x + w * 0.14, y + h / 2 - 14, w * 0.72 * level, 28, 14, BLUE);
    }
    ctx.restore();
  }
  function card(x, y, w, h) {
    ctx.save();
    ctx.shadowColor = 'rgba(0,0,0,0.5)';
    ctx.shadowBlur = 40;
    ctx.shadowOffsetY = 16;
    EP.fillRR(ctx, x, y, w, h, 36, PILL);
    ctx.restore();
    rr(x, y, w, h, 36);
    stroke('#4A4D55', 2);
  }
  function mark(cx, y, size) {
    ctx.save();
    ctx.shadowColor = 'rgba(0,0,0,0.55)';
    ctx.shadowBlur = 30;
    ctx.shadowOffsetY = 12;
    EP.mark(ctx, cx - size / 2, y, size, false);
    ctx.restore();
  }

  // ---- time ----
  const hit = (n) => T.hits[n];
  // 0 until `dur` before the hit, 1 from the hit on.
  const land = (t, n, dur = 0.4, e = hitEase, off = 0) => e((t - (hit(n) + off - dur)) / dur);
  const starts = () => T.lines.map((l, i) => (i ? l.start - 0.2 : 0));
  const sceneAt = (t) => starts().filter((s) => t >= s).length - 1;

  // ---- type ----
  const fit = (s, size, width) => Math.min(size, (size * width) / EP.measure(ctx, s, size, 'Black'));
  // A line with *one blue word*, centred. k wipes it in from the left while it rises to rest.
  function words(s, x, y, size, k = 1, { width = 776, color = INK } = {}) {
    if (k <= 0) return;
    const plain = s.replaceAll('*', ''), fs = fit(plain, size, width), w = EP.measure(ctx, plain, fs, 'Black');
    let px = x - w / 2;
    ctx.save();
    if (k < 1) {
      ctx.beginPath();
      ctx.rect(x - w / 2 - 20, y - fs, (w + 40) * k, fs * 1.4);
      ctx.clip();
      ctx.translate(0, (1 - k) * fs * 0.25);
    }
    s.split('*').forEach((part, i) => {
      txt(part, px, y, fs, i % 2 ? BLUE : color, 'Black', 'left');
      px += EP.measure(ctx, part, fs, 'Black');
    });
    ctx.restore();
  }

  // ---- the hero of reel A: a dial of 60 ticks and a needle. Every scene gives the same segments a new shape. ----
  const N = 60;
  const P = (cx, cy, r, a) => [cx + Math.cos(a) * r, cy + Math.sin(a) * r];
  const tick = (a, b, color, w, o = 1) => ({ a, b, color, w, o });
  // An arc of ticks from angle a0 to a1 (radians), the first `lit` share blue; the needle at share v.
  function arc(cx, cy, r, a0, a1, v, { len = 70, w = 10, o = 1, needle = 1.04, lit = v, minor = 0.55 } = {}) {
    const ticks = Array.from({ length: N }, (_, i) => {
      const k = i / (N - 1), a = lerp(a0, a1, k), major = i % 5 === 0;
      return tick(P(cx, cy, r, a), P(cx, cy, r - (major ? len : len * minor), a), k <= lit + 1e-6 ? BLUE : major ? INK : DIM, major ? w : w * 0.6, o);
    });
    const a = lerp(a0, a1, v);
    return { ticks, needle: tick(P(cx, cy, r * 0.22, a), P(cx, cy, r * needle, a), BLUE, w * 2.2, o) };
  }
  const mixP = (p, q, k) => [lerp(p[0], q[0], k), lerp(p[1], q[1], k)];
  const mixT = (s, d, k) => (k <= 0 ? s : k >= 1 ? d : tick(mixP(s.a, d.a, k), mixP(s.b, d.b, k), d.color, lerp(s.w, d.w, k), lerp(s.o, d.o, k)));
  const morph = (s, d, k) => ({ ticks: s.ticks.map((x, i) => mixT(x, d.ticks[i], k)), needle: mixT(s.needle, d.needle, k) });
  function drawDial(d) {
    for (const s of [...d.ticks, d.needle]) {
      if (s.o <= 0.01) continue;
      ctx.globalAlpha = s.o;
      line(s.a[0], s.a[1], s.b[0], s.b[1], s.color, s.w);
    }
    ctx.globalAlpha = 1;
  }

  // ---- reel A ----
  const HALF = Math.PI / 2;
  // 1: macro, a quarter dial dragged past its last tick; the end of the scale cracks off and stays apart.
  function macro(t) {
    const push = land(t, 'break', 0.55);
    const d = arc(170, 640, 720, 0, HALF, lerp(0.8, 1.06, push), { len: 130, w: 18, lit: Math.min(1, lerp(0.8, 1.06, push)) });
    const c = land(t, 'break', 0.09);
    d.ticks = d.ticks.map((s, i) => {
      if (i < 50) return s;
      const dx = -c * (i - 49) * 13, dy = c * (20 + ((i * 37) % 5) * 16);
      return tick([s.a[0] + dx, s.a[1] + dy], [s.b[0] + dx - c * ((i % 3) - 1) * 30, s.b[1] + dy], s.color, s.w);
    });
    return d;
  }
  const phoneA = { x: 560, y: 600, s: 1.05 };
  const corner = (p, v, o) => arc(p.x + 44 * p.s, p.y + 44 * p.s, 78 * p.s, Math.PI, Math.PI * 1.5, v, { len: 14 * p.s, w: 5, o });
  const volA = (t) => lerp(0.3, 0.78, land(t, 'turn', 0.8));
  // 3: the D of WANTED is a stem and this bowl of ticks.
  function wanted() {
    const fs = fit('WANTED', 300, 776), pre = EP.measure(ctx, 'WANTE', fs, 'Black'), all = EP.measure(ctx, 'WANTED', fs, 'Black');
    return { fs, pre, x: 540 - all / 2, base: 990, dw: all - pre };
  }
  const TALL = 1.45, tall = (y) => 900 + (y - 900) * TALL;
  function bowl() {
    const g = wanted(), r = g.fs * 0.36, cx = g.x + g.pre + g.fs * 0.29, cy = g.base - g.fs * 0.36;
    const d = arc(cx, cy, r, -HALF, HALF, 0.62, { len: g.fs * 0.16, w: g.fs * 0.034, lit: 1, needle: 0.62, minor: 1 });
    for (const x of [...d.ticks, d.needle]) {
      x.a = [x.a[0], tall(x.a[1])];
      x.b = [x.b[0], tall(x.b[1])];
    }
    return d;
  }
  const LAP = { win: [220, 800], mac: [540, 660], linux: [860, 800] };
  function pointer(t) {
    const angle = (p) => Math.atan2(p[1] + 80 - 1330, p[0] - 540);
    let a = angle(LAP.win) - 0.25;
    for (const n of ['win', 'mac', 'linux']) a = lerp(a, angle(LAP[n]), land(t, n, 0.26));
    a = lerp(a, -HALF, land(t, 'most', 0.3));
    return arc(540, 1330, 250, -Math.PI, 0, clamp((a + Math.PI) / Math.PI), { len: 44, w: 9, needle: 1.18 });
  }
  function timerDial(t) {
    const v = land(t, 'twenty', 1.3);
    const d = arc(540, 920, 380, -HALF, Math.PI * 1.5, v, { len: 66, w: 11, needle: 0.98 });
    d.needle.a = P(540, 920, 235, lerp(-HALF, Math.PI * 1.5, v));
    const s = land(t, 'snap', 0.14), x = d.ticks[10];
    d.ticks[10] = tick([x.a[0] + s * 70, x.a[1] + s * 46], [x.b[0] + s * 30, x.b[1] + s * 110], x.color, x.w);
    return d;
  }
  // 6: three rulers under the three words.
  const ROW = [520, 840, 1160];
  function rulers() {
    const ticks = Array.from({ length: N }, (_, i) => {
      const row = Math.floor(i / 20), x = 190 + (i % 20) * 36.8, y = ROW[row] + 60;
      return tick([x, y], [x, y + (i % 5 ? 22 : 40)], row === 2 && i % 20 > 9 ? BLUE : i % 5 ? DIM : INK, 7);
    });
    return { ticks, needle: tick([190, 1270], [190, 1270], BLUE, 12, 0) };
  }
  // 7: the rulers become the ruled lines of the note, the needle its text cursor.
  function noteLines(t) {
    const ys = [790, 940, 1090];
    const ticks = Array.from({ length: N }, (_, i) => {
      const row = Math.floor(i / 20), x = 210 + (i % 20) * 33, y = ys[row] + 44;
      return tick([x, y], [x + 34, y], '#4A4D55', 5);
    });
    const x = 210 + 290 * land(t, 'thanks', 0.4) + 14;
    return { ticks, needle: tick([x, 1190], [x, 1262], BLUE, 12) };
  }
  // The shapes in order: from `start` to `end` of each move the dial travels from the last one.
  function dialA(t) {
    const s = starts();
    const keys = [
      [hit('deck'), 0.5, () => corner(phoneA, volA(t), 1 - seg(t, hit('deck') - 0.1, hit('deck') + 0.25))],
      [hit('testers'), 0.45, bowl],
      [s[3] + 0.15, 0.4, () => pointer(t)],
      [s[4] + 0.15, 0.4, () => timerDial(t)],
      [s[5] + 0.4, 0.4, rulers],
      [hit('note'), 0.5, () => noteLines(t)],
      // The last shape is the first frame again.
      [hit('url'), 0.5, () => arc(540, 1010, 210, -Math.PI, 0, 0.8, { len: 40, w: 8 })],
      [T.duration - 0.05, 0.4, () => macro(0)],
    ];
    let d = macro(t);
    for (const [end, dur, shape] of keys) {
      const k = (t - (end - dur)) / dur;
      if (k > 0) d = morph(d, shape(), inout(k));
    }
    return d;
  }

  const phoneAt = (p, o, screen) => {
    if (o <= 0.01) return;
    ctx.save();
    ctx.globalAlpha = o;
    phone({ cx: p.x + 195 * p.s, cy: p.y + 422 * p.s, w: 390, h: 844, s: p.s }, screen);
    ctx.restore();
  };

  // Each reel draws its type and its hero; `place` puts the two groups into the frame's shape.
  function reelA(t, place) {
    const i = sceneAt(t), s = starts();
    if (i <= 2) place('hero', () => {
      const k = land(t, 'deck', 0.5);
      if (k > 0) {
        // The camera pulls back: the phone arrives from around the corner the dial is in, the laptop from behind it.
        const p = { x: lerp(90, phoneA.x, k), y: lerp(600, phoneA.y, k), s: lerp(2.6, phoneA.s, k) };
        const lk = seg(k, 0.35, 1);
        laptop(340, lerp(720, 780, lk), 500, { level: volA(t), a: lk * (1 - seg(t, hit('testers') - 0.5, hit('testers') - 0.2)) });
        phoneAt(p, seg(k, 0, 0.4) * (1 - seg(t, hit('testers') - 0.5, hit('testers') - 0.2)), surface({ vol: Math.round(volA(t) * 100), arm: 'VOL' }));
      }
    });
    if (i === 2 || (i === 1 && t > hit('testers') - 0.45)) place('type', () => {
      const g = wanted(), k = land(t, 'testers', 0.3);
      if (k <= 0) return;
      ctx.translate(0, 900);
      ctx.scale(1, TALL);
      ctx.translate(0, -900);
      words('TESTERS', 540, g.base - g.fs * 0.94 - (1 - k) * 180, 300, k);
      const ink = rgba([242, 243, 245], k), dy = (1 - k) * 180, x = g.x + g.pre + g.fs * 0.13;
      txt('WANTE', g.x, g.base + dy, g.fs, ink, 'Black', 'left');
      // The D: its stem and two arms; the bowl is the dial's ticks.
      EP.fillRR(ctx, x - g.fs * 0.075, g.base - g.fs * 0.72 + dy, g.fs * 0.15, g.fs * 0.72, 2, ink);
      for (const y of [g.base - g.fs * 0.72, g.base - g.fs * 0.15]) EP.fillRR(ctx, x, y + dy, g.fs * 0.17, g.fs * 0.15, 0, ink);
    });
    if (i === 3) place('hero', () => {
      const big = land(t, 'most', 0.45, inout);
      laptop(LAP.win[0], LAP.win[1] + big * 180, lerp(250, 170, big), { label: 'Windows', a: land(t, 'win', 0.3) * (1 - 0.65 * big), size: 46 });
      laptop(lerp(LAP.mac[0], 330, big), lerp(LAP.mac[1], 660, big), lerp(250, 340, big), { label: 'Mac', a: land(t, 'mac', 0.3), lit: big > 0.98, size: 52 });
      laptop(lerp(LAP.linux[0], 760, big), lerp(LAP.linux[1], 660, big), lerp(250, 340, big), { label: 'Linux', a: land(t, 'linux', 0.3), lit: big > 0.98, size: 52 });
    });
    if (i === 3) place('type', () => {
      words('Mac + Linux', 540, 350, 150, land(t, 'most', 0.3));
      words('*most.*', 540, 510, 170, land(t, 'most', 0.3));
    });
    if (i === 4) place('hero', () => {
      const k = land(t, 'twenty', 1.3);
      ctx.globalAlpha = seg(t, s[4] + 0.1, s[4] + 0.2);
      txt(String(Math.round(20 * k)), 540, 985, 280, INK);
      txt('minutes', 540, 1085, 64, BLUE, 'Bold');
      ctx.globalAlpha = 1;
    });
    if (i === 5) place('type', () => {
      const a = land(t, 'failed', 0.22);
      if (a > 0) {
        ctx.save();
        ctx.translate(lerp(540, 575, a), ROW[0] - 40 + a * 70);
        ctx.rotate(a * 0.07);
        words('Failed?', 0, 0, 190, 1);
        ctx.restore();
      }
      words('Slow?', 540, ROW[1], 190, land(t, 'slow', 0.7));
      const u = land(t, 'ugly', 0.16);
      if (u > 0) {
        const fs = 190, dy = [0, -26, 14, -8, 30], gap = [0, 4, 58, 62, 118];
        ctx.save();
        ctx.translate(540 - (EP.measure(ctx, 'Ugly?', fs, 'Black') + 118) / 2, ROW[2]);
        ctx.rotate(-0.11);
        ctx.globalAlpha = u;
        [...'Ugly?'].forEach((c, n) => txt(c, EP.measure(ctx, 'Ugly?'.slice(0, n), fs, 'Black') + gap[n], dy[n], fs, BLUE, 'Black', 'left'));
        ctx.restore();
      }
    });
    if (i >= 6) {
      const away = land(t, 'url', 0.45, inout, -0.05);
      place('hero', () => {
        ctx.save();
        ctx.translate(away * 1100, 0);
        const k = land(t, 'note', 0.5, inout);
        ctx.globalAlpha = k;
        card(150, 610, 780, 700);
        txt('Release notes', 210, 700, 64, INK, 'Black', 'left');
        ['Failed', 'Slow', 'Ugly'].forEach((w, n) => txt(w, 210, 810 + n * 150, 56, GREY, 'Bold', 'left'));
        txt('Thanks to', 210, 1248, 58, INK, 'Bold', 'left');
        ctx.restore();
      });
      place('type', () => {
        if (i === 6) {
          words('Testers are', 540, 360, 130, land(t, 'note', 0.3));
          words('*credited.*', 540, 500, 130, land(t, 'note', 0.3));
          return;
        }
        const back = seg(t, T.duration - 0.45, T.duration - 0.1);
        const k = land(t, 'url', 0.35);
        ctx.globalAlpha = 1 - back;
        if (k > 0) {
          mark(540, 560 - (1 - k) * 80, 170);
          words('get*edgepad*.com', 540, 1140, 110, k);
          txt('Free and open source', 540, 1225, 48, GREY, 'Bold');
        }
        ctx.globalAlpha = 1;
      });
    }
    // Headlines that belong to the first frame (and come back for the loop) and to the deck.
    const hook = i <= 1 ? 1 - seg(t, hit('deck') - 0.55, hit('deck') - 0.4) : i === 7 ? seg(t, T.duration - 0.4, T.duration - 0.05) : 0;
    if (hook > 0) place('type', () => {
      ctx.globalAlpha = hook;
      words('Help me', 540, 372, 170);
      words('*break* it.', 540, 540, 170);
      ctx.globalAlpha = 1;
    });
    if (i === 1 || (i === 2 && t < hit('testers') - 0.25)) place('type', () => {
      const out = 1 - seg(t, hit('testers') - 0.55, hit('testers') - 0.3);
      ctx.globalAlpha = out;
      words('A complete', 540, 340, 120, land(t, 'deck', 0.3, hitEase, 0.35));
      words('control *deck*', 540, 476, 120, land(t, 'deck', 0.3, hitEase, 0.62));
      ctx.globalAlpha = 1;
    });
    place('hero', () => drawDial(dialA(t)), i === 2 || (i === 1 && t > hit('testers') - 0.45) ? 'type' : null);
  }

  // ---- reel B: one block cursor, and lines it draws ----
  const mono = (s, x, y, size, color = INK) => {
    ctx.font = `700 ${size}px 'JetBrains Mono', monospace`;
    ctx.fillStyle = color;
    ctx.textAlign = 'left';
    ctx.textBaseline = 'alphabetic';
    ctx.fillText(s, x, y);
    return ctx.measureText(s).width;
  };
  // The question typed as it is spoken; returns where the cursor stands after it.
  function terminal(t, full = false) {
    const n = full ? 99 : 1 + ['k2', 'k3', 'k4', 'k5'].filter((k) => t >= hit(k)).length;
    const rows = [['Does', 'it'], ['run', 'on'], ['Linux?']];
    let used = 0, at = [190, 660, 80, 140];
    mono('$', 180, 560, 90, BLUE);
    rows.forEach((row, r) => {
      const shown = row.slice(0, Math.max(0, n - used));
      used += row.length;
      if (!shown.length) return;
      const y = 780 + r * 210, w = mono(shown.join(' '), 180, y, 150, r === 2 ? BLUE : INK);
      at = [180 + w + 22, y - 122, 74, 144];
    });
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
  const LID = [[190, 1180], [190, 660], [890, 660], [890, 1180], [100, 1180], [100, 1210], [980, 1210], [980, 1180], [890, 1180]];
  const phoneB = { x: 335, y: 600, s: 1.05 };
  const OUTLINE = [[756, 1180], [756, 620], [744, 600], [724, 589], [356, 589], [336, 600], [324, 620], [324, 1466], [336, 1486], [356, 1497], [724, 1497], [744, 1486], [756, 1466], [756, 1180]];
  const rect = (p, q, k) => p.map((v, i) => lerp(v, q[i], k));
  const block = (r, color = BLUE, o = 1) => {
    ctx.globalAlpha = o;
    EP.fillRR(ctx, r[0], r[1], r[2], r[3], Math.min(8, r[2] / 2), color);
    ctx.globalAlpha = 1;
  };

  function reelB(t, place) {
    const i = sceneAt(t), s = starts();
    if (i === 0) place('type', () => {
      block(terminal(t));
    });
    if (i === 1) {
      place('type', () => {
        words('No Linux', 540, 370, 140, land(t, 'lid', 0.3));
        words('*report* yet.', 540, 520, 140, land(t, 'lid', 0.3));
      });
      place('hero', () => {
        const k = land(t, 'lid', 1.2, inout);
        const tip = poly(LID, k);
        const drop = land(t, 'lid', 0.3, hitEase, -1.2);
        const rest = [509, 860, 62, 112];
        block(k < 1 ? rect([520, 500, 62, 112], [tip[0] - 31, tip[1] - 56, 62, 112], drop) : rect([tip[0] - 31, tip[1] - 56, 62, 112], rest, inout(seg(t, hit('lid'), hit('lid') + 0.4))));
      });
    }
    if (i === 2) {
      place('type', () => {
        words('A complete', 540, 340, 120, land(t, 'phone', 0.3, hitEase, 0.35));
        words('control *deck*', 540, 476, 120, land(t, 'phone', 0.3, hitEase, 0.62));
      });
      place('hero', () => {
        const k = land(t, 'phone', 0.9), real = seg(t, hit('phone'), hit('phone') + 0.45), v = land(t, 'turn', 0.8);
        poly(LID, 1, rgba([242, 243, 245], 1 - seg(k, 0.3, 1)));
        poly([[890, 1180], [756, 1180]], 1, rgba([242, 243, 245], 1 - seg(k, 0.3, 1)));
        if (k < 1 || real < 1) poly(OUTLINE, k, rgba([242, 243, 245], 1 - real));
        phoneAt(phoneB, real, surface({ vol: Math.round(lerp(40, 72, v)), arm: 'VOL', ...drag(v * 0.45) }));
      });
    }
    if (i === 3) {
      place('type', () => {
        const a = land(t, 'need1', 0.3), b = land(t, 'need2', 0.3);
        words('Linux *testers.*', 540, 340, 130);
        words('I NEED YOU', 540 - (1 - a) * 1100, 640, 220, a > 0 ? 1 : 0);
        if (W > H) ctx.translate(1418, -810);
        words('Mac testers.', 540, 1150, 130, seg(t, hit('need1') + 0.2, hit('need1') + 0.5));
        words('*I NEED YOU*', 540 + (1 - b) * 1100, 1420, 220, b > 0 ? 1 : 0);
      });
      place('type', () => block(rect([509, 860, 62, 112], W > H ? [1243, 214, 12, 820] : [80, 895, 920, 12], inout(seg(t, s[3], s[3] + 0.4))), INK));
    }
    if (i === 4) place('hero', () => {
      const up = inout(seg(t, s[4] - 0.1, s[4] + 0.25)), v = land(t, 'clock', 1.1), a = -HALF + v * Math.PI * 2;
      for (let n = 0; n < 60; n++) {
        const g = -HALF + (n / 60) * Math.PI * 2;
        ctx.globalAlpha = up;
        line(...P(540, 880, 380, g), ...P(540, 880, n % 5 ? 350 : 325, g), n / 60 <= v ? BLUE : DIM, n % 5 ? 6 : 10);
      }
      ctx.globalAlpha = 1;
      if (up < 1) line(...mixP([80, 901], [540, 880], up), ...mixP([1000, 901], [540, 540], up), INK, 12);
      else line(540, 880, ...P(540, 880, 340, a), INK, 12);
      ctx.globalAlpha = seg(t, s[4] + 0.15, s[4] + 0.3);
      txt('20', 540, 1100, 200, INK);
      txt('minutes', 540, 1400, 80, BLUE, 'Bold');
      ctx.globalAlpha = 1;
    });
    if (i === 5 || i === 6) {
      const k = i === 5 ? inout(seg(t, s[5], s[5] + 0.4)) : 1, slide = i === 6 ? land(t, 'note', 0.5, inout) : 0;
      place('hero', () => {
        if (slide > 0) {
          ctx.globalAlpha = slide;
          card(150, 640, 780, 640);
          txt('Release notes', 210, 740, 64, INK, 'Black', 'left');
          txt('Thanks to', 210, 1175, 62, INK, 'Bold', 'left');
          ctx.globalAlpha = 1;
        }
        const rows = [[rect([540, 880, 340, 12], [190, 800, 700, 10], k), [210, 850, 660, 10]], [rect([540, 880, 340, 12], [190, 1180, 700, 10], k), [210, 960, 660, 10]]];
        rows.forEach(([from, to]) => block(rect(from, to, slide), slide > 0.5 ? '#4A4D55' : INK));
        if (i === 5) {
          const a = land(t, 'worked', 0.25), b = land(t, 'broke', 0.25);
          words('*Worked?*', 540, 640, 150, a);
          if (a > 0) txt('Your distro', 190, 880, 56, GREY, 'Bold', 'left');
          words('Broke?', 540, 1040, 150, b);
          if (b > 0) txt('What you saw', 190, 1260, 56, GREY, 'Bold', 'left');
          block(rect([190, 690, 26, 96], [190, 1074, 26, 96], inout(b)), BLUE, a);
        } else block(rect([190, 1074, 26, 96], [520, 1112, 26, 82], slide));
      });
      if (i === 6) place('type', () => {
        words('Testers are', 540, 360, 130, land(t, 'note', 0.3));
        words('*credited.*', 540, 500, 130, land(t, 'note', 0.3));
      });
    }
    if (i === 7) place('type', () => {
      // Into the cursor, out at the terminal of the first scene.
      const into = inout(seg(t, s[7], s[7] + 0.4)), out = land(t, 'tell', 0.45);
      if (out <= 0) {
        block(rect([520, 1112, 26, 82], [330, 520, 420, 760], into));
        return;
      }
      const wipe = seg(t, T.duration - 0.45, T.duration - 0.1);
      let at;
      if (wipe < 0.5) {
        ctx.globalAlpha = 1 - wipe * 2;
        at = terminal(t, true);
        words('YOU TELL ME.', 540, 310, 110, 1);
        txt('getedgepad.com', 540, 1390, 56, GREY, 'Bold');
        ctx.globalAlpha = 1;
      } else at = terminal(0);
      block(rect([330, 520, 420, 760], at, out));
    });
  }

  // ---- the frame ----
  // Where the two design groups (type: y 214-1000, hero: y 600-1600) sit in each shape: [scale, dx, dy], and the caption.
  const SHAPES = {
    '1080x1920': { type: [1, 0, 0], hero: [1, 0, 0], cap: [540, 1550] },
    '1080x1440': { type: [0.76, 130, -60], hero: [0.76, 130, -20], cap: [540, 1330] },
    '1920x1080': { type: [0.72, 30, 0], hero: [0.8, 960, -250], cap: [1440, 90] },
  };
  function ground() {
    ctx.fillStyle = GROUND;
    ctx.fillRect(0, 0, W, H);
    ctx.strokeStyle = 'rgba(255,255,255,0.028)';
    ctx.lineWidth = 2;
    ctx.beginPath();
    for (let x = 60; x < W; x += 120) { ctx.moveTo(x, 0); ctx.lineTo(x, H); }
    for (let y = 60; y < H; y += 120) { ctx.moveTo(0, y); ctx.lineTo(W, y); }
    ctx.stroke();
    const g = ctx.createRadialGradient(W / 2, H * 0.48, 0, W / 2, H * 0.48, Math.max(W, H) * 0.62);
    g.addColorStop(0, 'rgba(255,255,255,0.075)');
    g.addColorStop(1, 'rgba(0,0,0,0.3)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, W, H);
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
  function film(reel, t, { noCaption = false } = {}) {
    const shape = SHAPES[`${W}x${H}`];
    ground();
    // One slow push during each scene, eased back as the next one starts. Off while motion is measured.
    const s = starts(), i = sceneAt(t), end = i + 1 < s.length ? s[i + 1] : T.duration;
    const loop = i === 0 || i === s.length - 1;
    const drift = still || loop ? 1 : 1 + 0.03 * seg(t, s[i], end) * (1 - seg(t, end - 0.3, end));
    const place = (group, draw, as) => {
      const [k, dx, dy] = shape[as || group];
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
    if (noCaption) return;
    const c = C[reel].find(([a, b]) => t >= a - 0.05 && t < b + 0.12);
    if (c) caption(c[2], shape.cap);
  }

  // ---- the post image: the headline and the phone with a finger on its corner dial ----
  const POSTS = {
    '1080x1350': { x: 540, y: 64, w: 920, up: { cx: 540, top: 596, s: 1.5 }, id: 400, ask: 468, url: 532, size: 122, idSize: 42 },
    '1600x900': { x: 450, y: 190, w: 780, up: { cx: 1215, top: 90, s: 1.3 }, id: 570, ask: 644, url: 730, size: 140, idSize: 36 },
  };
  function post() {
    const p = POSTS[`${W}x${H}`];
    ground();
    words('Help me', p.x, p.y + p.size * 0.85, p.size, 1, { width: p.w });
    words('*break* Edgepad.', p.x, p.y + p.size * 1.93, p.size, 1, { width: p.w });
    txt('A complete control deck for your laptop.', p.x, p.id, p.idSize, INK, 'Bold');
    txt('Testers wanted. Mac and Linux most.', p.x, p.ask, p.idSize + 4, BLUE, 'Black');
    txt('getedgepad.com', p.x, p.url, 40, GREY, 'Bold');
    phone({ cx: p.up.cx, cy: p.up.top + 422 * p.up.s, w: 390, h: 844, s: p.up.s }, surface({ vol: 68, arm: 'VOL', ...drag(0.45) }));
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
      const t0 = hit(n) - 0.4, diffs = [];
      let prev = shot(t0);
      for (let f = 1; f <= 28; f++) {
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
