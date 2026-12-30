// The two reels. One pure function per frame: frame(reel, beat, p, u, t). The approved still is beat(i) at p = key,
// and the film is the same function with p running 0..1, so what is approved is what is rendered.
// p: progress through the beat. u: seconds into the beat (the phone is carried from its last pose over 0.45 s).
(function () {
  const { clamp, lerp, seg, rgba } = EP;
  const INK = '#F2F3F5', GREY = '#9A9CA3', BLUE = '#4DA3FF', PILL = '#2B2D33', GROUND = '#1E2026';
  const ease = EP.easeInOut;
  const pal = EP.palette(0);
  let ctx, W, H, Z;

  const ZONES = {
    '1080x1350': { head: { x: 540, y: 64, w: 920, h: 300 }, up: { cx: 540, top: 560, s: 1.5 }, post: { sub: 420, url: 486, size: 122 } },
    '1600x900': { head: { x: 450, y: 190, w: 780, h: 400 }, up: { cx: 1215, top: 90, s: 1.3 }, post: { sub: 660, url: 740, size: 140 } },
    '1080x1920': { head: { x: 540, y: 236, w: 776, h: 300 }, mid: { x: 152, y: 560, w: 776, h: 400 }, cap: { x: 540, y: 1050 }, low: { x: 70, y: 1140, w: 940, h: 450 }, up: { cx: 540, top: 570, s: 1.45 }, zoom: { left: 33, top: 620, s: 2.6 }, peek: { cx: 540, top: 1150, s: 2.2 }, timer: { dy: 450, r: 270 }, rep: 540, pad: { cy: 808, s: 0.94 } },
    '1080x1440': { head: { x: 540, y: 84, w: 888, h: 250 }, mid: { x: 96, y: 350, w: 888, h: 400 }, cap: { x: 540, y: 850 }, low: { x: 70, y: 925, w: 940, h: 450 }, up: { cx: 540, top: 370, s: 1.1 }, zoom: { left: 96, top: 480, s: 2.3 }, peek: { cx: 540, top: 935, s: 2.1 }, timer: { dy: 416, r: 240 }, rep: 500 },
    '1920x1080': { head: { x: 510, y: 130, w: 780, h: 300 }, mid: { x: 120, y: 440, w: 780, h: 400 }, cap: { x: 510, y: 950 }, low: { x: 980, y: 200, w: 860, h: 680 }, up: { cx: 1420, top: 70, s: 1.12 }, zoom: { left: 960, top: 140, s: 2.3 }, peek: { cx: 1420, top: 260, s: 2.0 }, timer: { dy: 450, r: 250 }, rep: 540 },
  };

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

  // Headline: lines of text, *word* is the one blue key word. Shrinks to the zone's width.
  function headline(lines, { y = Z.head.y, size = 118, cursor = null } = {}) {
    const plain = lines.map((l) => l.replaceAll('*', ''));
    const widest = Math.max(...plain.map((l) => EP.measure(ctx, l, size, 'Black'))) + (cursor === null ? 0 : size * 0.45);
    const fs = Math.min(size, (size * Z.head.w) / widest);
    lines.forEach((l, i) => {
      const last = i === lines.length - 1;
      let x = Z.head.x - (EP.measure(ctx, plain[i], fs, 'Black') + (cursor !== null && last ? fs * 0.4 : 0)) / 2;
      const base = y + fs * 0.85 + i * fs * 1.08;
      l.split('*').forEach((part, k) => {
        txt(part, x, base, fs, k % 2 ? BLUE : INK, 'Black', 'left');
        x += EP.measure(ctx, part, fs, 'Black');
      });
      if (cursor && last) EP.fillRR(ctx, x + fs * 0.14, base - fs * 0.74, fs * 0.3, fs * 0.86, 6, INK);
    });
  }

  function caption(s) {
    if (!s) return;
    const size = 56, w = EP.measure(ctx, s, size, 'Bold') + 76;
    ctx.save();
    ctx.shadowColor = 'rgba(0,0,0,0.55)';
    ctx.shadowBlur = 30;
    ctx.shadowOffsetY = 10;
    EP.fillRR(ctx, Z.cap.x - w / 2, Z.cap.y - 48, w, 96, 48, PILL);
    ctx.restore();
    rr(Z.cap.x - w / 2, Z.cap.y - 48, w, 96, 48);
    stroke('#4A4D55', 2);
    txt(s, Z.cap.x, Z.cap.y + size * 0.35, size, INK, 'Bold');
  }

  // ---- where the app at 5.6.0 differs from the shared port ----
  const PAD_LABELS = { lstick: 'L stick', rstick: 'R stick', dpad: 'D-pad' };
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

  // ---- the phone, the one hero: a pose is {cx, cy, w, h (the screen in dp), s (px per dp)} ----
  const upright = () => ({ cx: Z.up.cx, cy: Z.up.top + (844 * Z.up.s) / 2, w: 390, h: 844, s: Z.up.s });
  const zoomed = () => ({ cx: Z.zoom.left + (390 * Z.zoom.s) / 2, cy: Z.zoom.top + (844 * Z.zoom.s) / 2, w: 390, h: 844, s: Z.zoom.s });
  // The phone's top, large, running off the bottom: the corner dials and the top row readable.
  const peek = () => ({ cx: Z.peek.cx, cy: Z.peek.top + (844 * Z.peek.s) / 2, w: 390, h: 844, s: Z.peek.s });
  const sideways = () => {
    const b = Z.low, s = Math.min(b.w / 870, b.h / 416);
    return { cx: b.x + b.w / 2, cy: b.y + b.h / 2, w: 844, h: 390, s };
  };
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

  // The trackpad surface (ported renderer): four corner dials, now playing, transport.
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
  const keyboard = (w, h) => {
    ctx.fillStyle = rgba(pal.bg);
    ctx.fillRect(0, 0, w, h);
    EP.screens.keyboard(ctx, w, h, pal, 0, { demo: false });
    // 5.6.0 has a dictation mic before the keyboard button (KeyboardScreen.kt).
    glyph('M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3ZM6 11a6 6 0 0 0 12 0M12 17v4', w - 124, 54, pal.accent);
  };
  const gamepad = (shrink = 1) => (w, h) => {
    ctx.fillStyle = rgba(pal.bg);
    ctx.fillRect(0, 0, w, h);
    const controls = EP.gamepadLayout('xbox', w, h).map((c) => {
      const small = ['start', 'back', 'l3', 'r3'].includes(c.id) ? 48 / 44 : 1; // GamepadLayout.kt START_SIZE_DP
      return { ...c, label: PAD_LABELS[c.id] || c.label, rw: c.rw * shrink * small, rh: c.rh * shrink * small };
    });
    EP.drawPad(ctx, w, h, pal, controls, {});
  };
  // A finger on the top-left corner dial, dragged down the left edge; the level stops at 100 while the finger goes on.
  const drag = (k) => {
    const y = lerp(34, 250, k), x = lerp(34, 22, Math.min(1, k * 2));
    const trail = Array.from({ length: 16 }, (_, i) => ({ x: lerp(x, 34, i / 20), y: Math.max(34, y - i * 9) }));
    return { fingers: [{ x, y }], trail };
  };

  // ---- the other objects ----
  function laptop(cx, y, w, { dim = 0, label = '', mark = null, a = 1, pointer = null, size = 46 } = {}) {
    const h = w * 0.6, x = cx - w / 2;
    ctx.save();
    ctx.globalAlpha *= a;
    EP.fillRR(ctx, x, y, w, h, 20, dim > 0.5 ? '#16181C' : '#262930');
    ctx.save();
    ctx.globalAlpha *= 1 - 0.65 * dim;
    rr(x, y, w, h, 20);
    stroke(INK, 7);
    line(x - w * 0.09, y + h + 18, x + w * 1.09, y + h + 18, INK, 12);
    ctx.restore();
    if (label) txt(label, cx, y + h + 34 + size, size, INK, 'Bold');
    const r = Math.min(58, h * 0.24);
    if (mark === 'tick' || mark === 'open') {
      ctx.beginPath();
      ctx.arc(cx, y + h / 2, r, 0, Math.PI * 2);
      if (mark === 'tick') {
        ctx.fillStyle = INK;
        ctx.fill();
        EP.icon(ctx, 'check', cx, y + h / 2, r * 1.5, GROUND);
      } else stroke(BLUE, 10);
    }
    if (pointer) {
      const px = x + w * pointer[0], py = y + h * pointer[1];
      ctx.beginPath();
      [[0, 0], [0, 44], [11, 34], [19, 52], [29, 48], [21, 31], [36, 30]].forEach(([dx, dy], i) => (i ? ctx.lineTo(px + dx, py + dy) : ctx.moveTo(px, py)));
      ctx.closePath();
      ctx.fillStyle = INK;
      ctx.fill();
    }
    ctx.restore();
  }
  // The link from the laptop to the phone, broken where the caption or a question mark sits.
  function link(x, y0, y1, gap0, gap1, k = 1) {
    ctx.save();
    ctx.setLineDash([4, 26]);
    line(x, y0, x, lerp(y0, gap0, k), GREY, 9);
    line(x, gap1, x, lerp(gap1, y1, k), GREY, 9);
    ctx.restore();
  }
  // The recurring dial, as a timer.
  function timer(cx, cy, r, k) {
    for (let i = 0; i < 60; i++) {
      const a = -Math.PI / 2 + (i / 60) * Math.PI * 2, major = i % 5 === 0, on = i / 60 <= k / 3;
      line(cx + Math.cos(a) * r, cy + Math.sin(a) * r, cx + Math.cos(a) * (r - (major ? 40 : 20)), cy + Math.sin(a) * (r - (major ? 40 : 20)), on ? BLUE : major ? INK : '#5C606A', major ? 9 : 5);
    }
    txt('20', cx, cy + r * 0.2, r * 0.82);
    txt('minutes', cx, cy + r * 0.52, r * 0.2, INK, 'Bold');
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
  // A report card: label, then a bar standing for what the tester writes (never invented words).
  function report(x, y, w, h, title, rows, k) {
    card(x, y, w, h);
    txt(title, x + 44, y + 78, 46, INK, 'Black', 'left');
    const step = (h - 130) / rows.length;
    rows.forEach((label, i) => {
      const ry = y + 130 + i * step;
      txt(label, x + 44, ry + 26, 34, GREY, 'Bold', 'left');
      const fill = clamp(k * rows.length - i);
      EP.fillRR(ctx, x + 44, ry + 46, w - 88, 18, 9, '#3A3D45');
      if (fill > 0) EP.fillRR(ctx, x + 44, ry + 46, (w - 88) * fill * [0.72, 0.56, 0.9][i % 3], 18, 9, INK);
    });
  }
  function mark(cx, y, size) {
    ctx.save();
    ctx.shadowColor = 'rgba(0,0,0,0.55)';
    ctx.shadowBlur = 30;
    ctx.shadowOffsetY = 12;
    EP.mark(ctx, cx - size / 2, y, size, false);
    ctx.restore();
  }
  // "Edgepad" under its white tile.
  function ident(name = '*Edgepad*') {
    mark(Z.head.x, Z.head.y, 150);
    headline([name], { y: Z.head.y + 176, size: 112 });
  }
  function modes(on) {
    const list = ['Trackpad', 'Keyboard', 'Gamepad', 'Media'];
    const cx = Z.mid.x + Z.mid.w / 2, y = Z.mid.y + 40;
    list.forEach((m, i) => {
      const w = 340, x = cx - w - 14 + (i % 2) * (w + 28), top = y + Math.floor(i / 2) * 150;
      EP.fillRR(ctx, x, top, w, 118, 59, i === on ? INK : PILL);
      txt(m, x + w / 2, top + 75, 46, i === on ? GROUND : INK, 'Bold');
    });
  }
  const mid = () => ({ cx: Z.mid.x + Z.mid.w / 2, y: Z.mid.y, w: Z.mid.w });
  const three = (marks, big) => {
    const m = mid();
    if (big === 'windows') {
      laptop(m.cx, m.y + 40, 320, { label: 'Windows', mark: marks[0] });
      laptop(m.cx - 290, m.y + 104, 180, { label: 'Mac', mark: marks[1], a: 0.75, size: 40 });
      laptop(m.cx + 290, m.y + 104, 180, { label: 'Linux', mark: marks[2], a: 0.75, size: 40 });
    } else {
      laptop(m.cx - 205, m.y + 50, 320, { label: 'Mac', mark: marks[1] });
      laptop(m.cx + 205, m.y + 50, 320, { label: 'Linux', mark: marks[2] });
    }
  };
  // Laptop to phone: down the middle when the frame is tall, across when it is wide.
  const reach = (m) => {
    if (W < H) return link(m.cx, m.y + 310, Z.low.y - 10, Z.cap.y - 62, Z.cap.y + 62);
    ctx.save();
    ctx.setLineDash([4, 26]);
    line(m.cx + 270, m.y + 140, Z.peek.cx - 195 * Z.peek.s - 30, m.y + 140, GREY, 9);
    ctx.restore();
  };

  // ---- the beats. pose(p) is the phone, screen(p) what is on it, art(p) everything else. ----
  const A = [
    { key: 0.75, cap: 'my app', pose: zoomed, screen: (p) => surface({ vol: lerp(70, 100, seg(p, 0, 0.45)), arm: 'VOL', ...drag(seg(p, 0.1, 0.8)) }), art: () => headline(['Help me', '*break* it.'], { size: 150 }) },
    { key: 0.62, cap: 'for your laptop', pose: () => sideways(), screen: (p) => (p < 0.25 ? surface() : p < 0.5 ? keyboard : p < 0.75 ? gamepad() : surface()), art: (p) => { ident(); modes(Math.min(3, Math.floor(p * 4))); } },
    { key: 0.7, cap: 'on a real', pose: peek, screen: () => surface(), art: (p) => { headline(['Windows: run on', 'a *real* laptop.']); three([p > 0.35 ? 'tick' : null, null, null], 'windows'); } },
    { key: 0.7, cap: 'need you', pose: peek, screen: () => surface(), art: () => { headline(['Mac + Linux:', 'still *testing.*']); three(['tick', 'open', 'open'], 'others'); } },
    { key: 0.8, cap: 'Give it twenty', pose: peek, screen: () => surface(), art: (p) => { headline(['Give it']); timer(mid().cx, Z.head.y + Z.timer.dy, Z.timer.r, seg(p, 0, 0.8)); } },
    { key: 0.6, cap: 'Turn Bluetooth off', pose: peek, screen: () => surface({ media: false }), art: (p) => { headline(['Does it', '*reconnect?*']); const m = mid(); laptop(m.cx, m.y, 440, { dim: seg(p, 0.3, 0.5) }); reach(m); } },
    { key: 0.66, cap: 'Turn a corner', pose: upright, screen: (p) => surface({ vol: lerp(40, 68, seg(p, 0.4, 0.8)), arm: 'VOL', ...(p < 0.5 ? drag(0.02) : drag(seg(p, 0.5, 0.75) * 0.45)) }), art: () => headline(['Scroll. Type.', '*Turn.* Send.']) },
    { key: 0.75, cap: 'tell me that', pose: () => (Z.pad ? { cx: Z.head.x, cy: Z.pad.cy, w: 844, h: 390, s: Z.pad.s } : sideways()), screen: (p) => gamepad(lerp(1, 0.5, seg(p, 0.2, 0.8))), art: (p) => { headline(['Ugly?', 'Cramped?', '*Slow?*'], { size: Z.pad ? 118 : 150 }); } },
    { key: 0.85, cap: 'and what went', pose: peek, screen: () => surface(), art: (p) => { headline(['*Send* me']); const m = mid(); report(m.cx - 360, Z.head.y + 175, 720, Z.rep, 'Test report', ['Your phone', 'Your laptop', 'What broke'], seg(p, 0.1, 0.9)); } },
    { key: 0.7, cap: 'in the release', pose: peek, screen: () => surface(), art: (p) => {
      headline(['Testers are', '*credited.*']);
      const m = mid(), x = m.cx - 360, y = Z.mid.y + 10 + (1 - ease(seg(p, 0, 0.3))) * 60;
      card(x, y, 720, 380);
      txt('Release notes', x + 44, y + 92, 56, INK, 'Black', 'left');
      line(x + 44, y + 134, x + 676, y + 134, '#4A4D55', 3);
      txt('Tested by', x + 44, y + 228, 44, GREY, 'Bold', 'left');
      line(x + 44, y + 320, x + 560, y + 320, INK, 6);
      EP.fillRR(ctx, x + 56, y + 252, 8, 54, 3, INK);
    } },
    // The last beat ends where the first began: same phone, same dial, finger back at the corner.
    { key: 0.4, cap: 'break it', pose: zoomed, screen: (p) => surface({ vol: lerp(100, 70, seg(p, 0.55, 1)), arm: 'VOL', ...drag(0.8 * (1 - seg(p, 0.55, 1))) }), art: () => { mark(Z.head.x, Z.head.y - 14, 128); headline(['get*edgepad*.com'], { y: Z.head.y + 140, size: 100 }); txt('Free and open source', Z.head.x, Z.head.y + 290, 42, GREY, 'Bold'); } },
  ];

  const linux = (p) => headline(['Does it', 'run on', '*Linux?*'], { y: Z.mid.y - 250, size: 180, cursor: Math.floor(p * 6) % 2 === 0 });
  const B = [
    { key: 0.7, cap: 'Does my app', pose: peek, screen: () => surface(), art: linux },
    { key: 0.7, cap: 'no one has', pose: peek, screen: () => surface(), art: () => { headline(['No Linux', '*report* yet.']); const m = mid(); laptop(m.cx, m.y + 10, 480, { label: 'A real Linux laptop', mark: 'open' }); } },
    { key: 0.55, cap: 'becomes the trackpad', pose: () => sideways(), screen: (p) => (p < 0.33 ? surface() : p < 0.75 ? keyboard : surface()), art: (p) => { ident(); modes(p < 0.33 ? 0 : p < 0.75 ? 1 : 3); } },
    { key: 0.75, cap: 'so I need', pose: peek, screen: () => surface(), art: (p) => { headline(['Mac: in', '*testing* too.']); const m = mid(); ctx.save(); laptop(m.cx - 205, m.y + 60, 320, { label: 'Linux', mark: 'open' }); laptop(m.cx + 205 + (1 - ease(seg(p, 0, 0.35))) * 200, m.y + 60, 320, { label: 'Mac', mark: 'open', a: seg(p, 0, 0.25) }); ctx.restore(); } },
    { key: 0.8, cap: 'and an Android', pose: peek, screen: () => surface(), art: (p) => { headline(['Mac or Linux?']); timer(mid().cx, Z.head.y + Z.timer.dy, Z.timer.r, seg(p, 0, 0.8)); } },
    { key: 0.7, cap: 'Turn the volume', pose: peek, screen: (p) => surface({ vol: lerp(34, 78, seg(p, 0.55, 0.95)), arm: 'VOL', fingers: [{ x: lerp(300, 520, seg(p, 0.15, 0.55)), y: lerp(230, 150, seg(p, 0.15, 0.55)) }].map((f) => (p > 0.55 ? { x: 16, y: lerp(36, 130, seg(p, 0.55, 0.95)) } : f)) }), art: (p) => { headline(['Pair. Move.', '*Turn.*']); laptop(mid().cx, mid().y + 10, 540, { pointer: [lerp(0.25, 0.65, seg(p, 0.15, 0.55)), lerp(0.6, 0.3, seg(p, 0.15, 0.55))] }); } },
    { key: 0.65, cap: 'wake it', pose: peek, screen: () => surface({ media: false }), art: (p) => {
      headline(['Sleep. Wake.', '*Reconnect?*']);
      const m = mid();
      laptop(m.cx, m.y, 440, { dim: p < 0.45 ? 1 : 0 });
      reach(m);
      txt('?', m.cx + 270, W < H ? Z.cap.y + 56 : m.y + 110, W < H ? 160 : 120, INK);
    } },
    { key: 0.75, cap: 'you saw', pose: peek, screen: () => surface(), art: (p) => { headline(['*Worked?*', 'Broke?']); const m = mid(), y = m.y + 10; report(m.cx - 388, y + 40, 374, 260, 'It worked', ['Your distro'], 0); report(m.cx + 14, y + 40, 374, 260, 'It broke', ['What you saw'], 0); } },
    { key: 0.85, cap: 'release notes', pose: peek, screen: () => surface(), art: (p) => { ['Free.', 'Open source.', 'Testers *credited.*'].forEach((s, i) => p * 1.4 >= i * 0.3 && headline([s], { y: Z.head.y + 90 + i * 200, size: 120 })); txt('getedgepad.com', Z.head.x, Z.head.y + 655, 52, GREY, 'Bold'); } },
    { key: 0.7, cap: 'You tell me', pose: peek, screen: () => surface(), art: (p) => { linux(p); txt('getedgepad.com', Z.head.x, Z.mid.y + 390, 52, GREY, 'Bold'); } },
  ];

  const REELS = { a: A, b: B };

  function ground() {
    ctx.fillStyle = GROUND;
    ctx.fillRect(0, 0, W, H);
    // Depth: a soft light behind the hero, falling off to the edges.
    const g = ctx.createRadialGradient(W / 2, H * 0.52, 0, W / 2, H * 0.52, Math.max(W, H) * 0.62);
    g.addColorStop(0, 'rgba(255,255,255,0.055)');
    g.addColorStop(1, 'rgba(0,0,0,0.22)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, W, H);
  }
  const mix = (a, b, k) => Object.fromEntries(Object.keys(b).map((n) => [n, lerp(a[n], b[n], k)]));

  EP.reels = {
    // The post image: the headline and the phone with a finger on its corner dial.
    post() {
      ground();
      const P = Z.post, x = Z.head.x;
      headline(['Help me', '*break* Edgepad.'], { size: P.size });
      txt('Testers wanted: Mac and Linux most', x, P.sub, 42, INK, 'Bold');
      txt('getedgepad.com', x, P.url, 42, GREY, 'Bold');
      phone(upright(), surface({ vol: 68, arm: 'VOL', ...drag(0.45) }));
    },
    count: (reel) => REELS[reel].length,
    init(canvas, w, h) {
      canvas.width = W = w;
      canvas.height = H = h;
      ctx = canvas.getContext('2d');
      Z = ZONES[`${w}x${h}`];
    },
    // cap: the words to show; undefined is the still's own.
    frame(reel, i, p, u = 9, cap) {
      const beats = REELS[reel], b = beats[i];
      ground();
      let pose = b.pose();
      const k = ease(clamp(u / 0.45));
      if (i > 0 && k < 1) pose = mix(beats[i - 1].pose(), pose, k);
      b.art(p);
      if (pose.s > 0.02) phone(pose, b.screen(p));
      caption(cap === undefined ? b.cap : cap);
    },
    still(reel, i) {
      this.frame(reel, i, REELS[reel][i].key);
    },
    // The cover: the first beat's picture with no caption.
    cover(reel) {
      this.frame(reel, 0, reel === 'a' ? 0.75 : 0.1, 9, '');
    },
  };
})();
