// The phone's 6.0.0 screens at 1 unit = 1 dp, on a sideways 800 x 360 panel. Loads after assets/video/ui (copied to lib/ by CI).
// Each block names what it follows: the Kotlin or drawable, and the layout of the build 190 screens at 2 px per dp.
(function () {
  const { text, textMid, icon, fillRR, rr, rgba, clamp, lerp } = EP;
  const W = 800, H = 360;
  const PAL = EP.palette(0);
  const C = { popover: '#222328', tile: '#25262B', card: '#1B1C20', seg: '#25262A', pill: '#3A3C45', green: '#4CAF6A', pink: '#D9777A', blue: '#4A90D9', orange: '#D08B3A', teal: '#47B0A8' };
  const EP6 = (window.EP6 = { W, H });

  // A 24-grid path stroked or filled, centred on (cx, cy).
  const cache = {};
  function path(ctx, d, cx, cy, size, style, fill, alpha = 1) {
    const p = (cache[d] ||= new Path2D(d));
    ctx.save();
    ctx.globalAlpha *= alpha;
    ctx.translate(cx - size / 2, cy - size / 2);
    ctx.scale(size / 24, size / 24);
    ctx.lineWidth = 1.75;
    ctx.lineCap = ctx.lineJoin = 'round';
    if (fill) (ctx.fillStyle = style), ctx.fill(p);
    else (ctx.strokeStyle = style), ctx.stroke(p);
    ctx.restore();
  }

  // ---- Controls tiles' two-colour icons: screens/ControlIcons.kt, drawables ic_set_*, ic_macro, ic_clipboard, ic_system, ic_send ... ----
  const box = (x, y, w, h, r) => `M${x + r} ${y}H${x + w - r}A${r} ${r} 0 0 1 ${x + w} ${y + r}V${y + h - r}A${r} ${r} 0 0 1 ${x + w - r} ${y + h}H${x + r}A${r} ${r} 0 0 1 ${x} ${y + h - r}V${y + r}A${r} ${r} 0 0 1 ${x + r} ${y}Z`;
  const circle = (cx, cy, r) => `M${cx - r} ${cy}a${r} ${r} 0 1 0 ${2 * r} 0a${r} ${r} 0 1 0 ${-2 * r} 0Z`;
  const keyDots = [[4.8, 7.8], [8.5, 7.8], [12.3, 7.8], [16, 7.8], [6.3, 11.5], [10, 11.5], [13.8, 11.5], [17.5, 11.5]].map(([x, y]) => box(x, y, 1.7, 1.7, 0.6)).join('');
  const PAD = 'M7.5 6H16.5C19 6 20.4 7.6 20.9 10.2L21.9 15.8C22.3 18 21.2 19.5 19.6 19.5C18.4 19.5 17.6 18.8 16.8 17.6L15.6 15.8H8.4L7.2 17.6C6.4 18.8 5.6 19.5 4.4 19.5C2.8 19.5 1.7 18 2.1 15.8L3.1 10.2C3.6 7.6 5 6 7.5 6Z';
  const TRI = 'M15 12a1 1 0 0 1 1.52-.86l5 3a1 1 0 0 1 0 1.72l-5 3a1 1 0 0 1-1.52-.86Z';
  const CAM = 'M4 7H7L8.5 4.5H15.5L17 7H20A1.5 1.5 0 0 1 21.5 8.5V18A1.5 1.5 0 0 1 20 19.5H4A1.5 1.5 0 0 1 2.5 18V8.5A1.5 1.5 0 0 1 4 7Z';
  const SECOND = box(8.7, 9.8, 13.3, 8.9, 1.75);
  const ART = {
    Keyboard: { fill: box(2, 4, 20, 16, 3), ink: box(2, 4, 20, 16, 3) + keyDots, blue: 'M9.75 16.1H14.25' },
    Macros: { fill: TRI, ink: 'M21 5H3M10 12H3M10 19H3', blue: TRI },
    Gamepad: { fill: PAD, ink: PAD + 'M8 8.75V12.25M6.25 10.5H9.75', blue: 'M15 12h0.01M17.5 9.5h0.01' },
    Presenter: { fill: box(10, 3, 12, 18, 2), ink: box(10, 3, 12, 18, 2) + 'M6 5V19', blue: 'M2 7V17' },
    Capture: { fill: CAM, ink: CAM, blue: circle(12, 13, 3.5) },
    Annotate: { fill: box(2, 4, 20, 16, 2.5), ink: box(2, 4, 20, 16, 2.5), blue: 'M6 15C8 8 11 8 11 12C11 16 14 15 18 9' },
    Clipboard: { ink: 'M18.8 8.8A4 4 0 1 0 13.2 3.2L4.8 11.8A6 6 0 1 0 13.3 20.2L21.6 11.7', blue: 'M16 6L7.6 14.6A2 2 0 0 0 10.4 17.4L18.8 8.8' },
    Send: { dart: 'M21 3L3 9.5L9.3 12.2L16.2 7.8Z', ink: 'M21 3L3 9.5L9.3 12.2L16.2 7.8Z', blue: 'M21 3L16.2 7.8L11.8 14.7L14.5 21Z', solid: true },
    Stats: { fill: box(2, 4, 20, 13, 2.5), ink: box(2, 4, 20, 13, 2.5) + 'M12 17V21M8 21H16', blue: 'M6 11H9L11 7.5L13.5 13.5L15 11H18' },
    Mirror: { fill: SECOND, ink: 'M15.5 7.1V7A1.75 1.75 0 0 0 13.75 5.25H3.75A1.75 1.75 0 0 0 2 7V12.5A1.75 1.75 0 0 0 3.75 14.25H5.9', blue: SECOND },
    Camera: { fill: circle(12, 10, 7), ink: circle(12, 10, 7) + 'M12 17V20M7.5 20.5H16.5', blue: circle(12, 10, 3) },
    Power: { ink: 'M17.7 6.5A8.5 8.5 0 1 1 6.3 6.5', blue: 'M12 2.5V11.5' },
  };
  EP6.art = (ctx, name, cx, cy, size) => {
    const a = ART[name], ink = rgba(PAL.ink), blue = rgba(PAL.accent);
    if (a.fill) path(ctx, a.fill, cx, cy, size, blue, true, 0.3);
    if (a.dart) path(ctx, a.dart, cx, cy, size, ink, true);
    path(ctx, a.ink, cx, cy, size, ink);
    path(ctx, a.blue, cx, cy, size, blue);
    if (a.solid) path(ctx, a.blue, cx, cy, size, blue, true);
  };

  // ---- the 6.0.0 surface: battery strip, Controls / Type / Settings / Lock, the clock, the sound device by the volume, the media card. ----
  // o: vol 0..100, bri, scrub, armed (a dial kind), media {a, playing}, stats 0..1, device, split, extra, horiz, dialA.
  EP6.surface = (ctx, o = {}) => {
    const vol = o.vol ?? 40, bri = o.bri ?? 70;
    const dial = (v, armed) => ({ ruler: EP.levelToRuler(v), text: String(Math.round(v)), armed });
    EP.drawSurface(ctx, W, H, {
      pal: PAL, radius: 40, chrome: 0, fingers: [], trail: [], split: o.split || 0, extra: o.extra || 0, horiz: o.horiz,
      dials: { VOL: dial(vol, o.armed === 'VOL'), BRI: dial(bri, o.armed === 'BRI'), ZOOM: { ruler: 0, text: String(o.zoom ?? 0), armed: o.armed === 'ZOOM' }, SCRUB: { ruler: EP.levelToRuler(o.scrub ?? 35), text: '3:12', armed: o.armed === 'SCRUB' }, APPS: { ruler: 0, text: '' }, SCROLL: { ruler: 0, text: '' }, RATE: { ruler: 0, text: '120' }, ZOOM2: { ruler: 0, text: '0' } },
    });
    // battery strip: the laptop, then the phone
    const strip = (x, glyph, pct) => {
      icon(ctx, glyph, x, 16, 11, PAL.dim);
      rr(ctx, x + 10, 12, 19, 9, 2.5);
      ctx.strokeStyle = rgba(PAL.dim);
      ctx.lineWidth = 1;
      ctx.stroke();
      fillRR(ctx, x + 12, 14, 15 * pct / 100, 5, 1, rgba(PAL.accent));
      text(ctx, `${pct}%`, x + 36, 20, { size: 11, w: 'Bold', color: PAL.ink });
    };
    strip(314, 'laptop', 82);
    strip(399, 'smartphone', 64);
    // the button row
    ['controls', 'keyboard', 'settings', 'lock'].forEach((name, i) => {
      const x = 400 + (i - 1.5) * 49;
      if (o.press === name) {
        ctx.fillStyle = rgba(PAL.faint);
        ctx.beginPath();
        ctx.arc(x, 52, 22, 0, Math.PI * 2);
        ctx.fill();
      }
      icon(ctx, name, x, 52, 21, PAL.dim);
    });
    if (o.clock !== false) {
      text(ctx, '20', 397, 106, { size: 31, w: 'Black', color: PAL.ink, align: 'right' });
      text(ctx, '15', 404, 106, { size: 31, w: 'Black', color: PAL.accent });
    }
    if (!o.split) {
      path(ctx, 'M4 14v-2a8 8 0 0 1 16 0v2M4 14h3v6H5a1 1 0 0 1-1-1zM20 14h-3v6h2a1 1 0 0 0 1-1z', 89, 58, 12, rgba(PAL.accent));
      text(ctx, o.device || 'Headphones', 98, 62, { size: 10, w: 'Bold', color: PAL.dim });
    }
    const m = o.media;
    if (m && m.a > 0) {
      ctx.save();
      ctx.globalAlpha *= m.a;
      fillRR(ctx, 279, 201, 242, 81, 12, 'rgba(255,255,255,0.16)');
      fillRR(ctx, 289, 212, 60, 60, 8, 'rgba(255,255,255,0.2)');
      icon(ctx, 'play', 319, 242, 26, PAL.ink, 1, true);
      icon(ctx, 'chevron_left', 268, 241, 18, PAL.ink);
      text(ctx, 'Sunday video', 360, 237, { size: 16, w: 'Bold', color: PAL.ink });
      text(ctx, 'Media player · ' + (m.time || '3:12') + ' of 8:40', 360, 258, { size: 12, color: PAL.ink, a: 0.75 });
      const skip = (cx, n, flip) => {
        ctx.save();
        ctx.translate(cx, 315);
        ctx.scale(flip ? -1 : 1, 1);
        path(ctx, 'M12 4a8.5 8.5 0 1 1-8 5.6M12 4L9 1.5M12 4L9 6.8', 0, 0, 22, rgba(PAL.ink));
        ctx.restore();
        text(ctx, n, cx, 319.5, { size: 8, w: 'Black', color: PAL.ink, align: 'center' });
      };
      [305.5, 350.5, 449, 494].forEach((x) => fillRR(ctx, x - 19, 296, 38, 38, 10, 'rgba(255,255,255,0.10)'));
      fillRR(ctx, 377, 292, 46, 46, 12, rgba(PAL.accent));
      skip(305.5, '5', true);
      icon(ctx, 'skip_back', 350.5, 315, 20, PAL.ink, 1, true);
      icon(ctx, m.playing ? 'pause' : 'play', 400, 315, 23, PAL.onAccent, 1, true);
      icon(ctx, 'skip_forward', 449, 315, 20, PAL.ink, 1, true);
      skip(494, '10', false);
      ctx.restore();
    }
    // Stats overlay: CPU, GPU, RAM, VRAM rings with their names.
    if (o.stats > 0) {
      const rows = [['CPU', 0.7, C.green], ['GPU', 0.12, C.pink], ['RAM', 0.69, C.blue], ['VRAM', 0.22, C.orange]];
      ctx.save();
      ctx.lineWidth = 5.5;
      ctx.lineCap = 'round';
      rows.forEach(([n, v, col], i) => {
        const r = 47 - i * 9.4;
        ctx.strokeStyle = 'rgba(255,255,255,0.14)';
        ctx.beginPath();
        ctx.arc(640, 139, r, 0, Math.PI * 2);
        ctx.stroke();
        ctx.strokeStyle = col;
        ctx.beginPath();
        ctx.arc(640, 139, r, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * v * clamp(o.stats));
        ctx.stroke();
        ctx.font = '600 15px monospace';
        ctx.fillStyle = col;
        ctx.textAlign = 'left';
        ctx.globalAlpha = clamp(o.stats * 3 - i * 0.4);
        ctx.fillText(n, 598, 214 + i * 18.5);
        ctx.fillStyle = rgba(PAL.ink);
        ctx.fillText(Math.round(v * 100 * clamp(o.stats)) + '%', 646, 214 + i * 18.5);
        ctx.globalAlpha = 1;
      });
      ctx.restore();
      const a = clamp(o.stats);
      text(ctx, '↓ 12 MB/s', 160, 228, { size: 30, w: 'Black', color: C.teal, align: 'center', a });
      text(ctx, '↑ 2 MB/s', 160, 254, { size: 12, w: 'Bold', color: C.orange, align: 'center', a });
    }
    if (o.finger) EP.tapDot(ctx, o.finger[0], o.finger[1], 1);
  };

  // ---- Controls popup (screens/ControlsPopup.kt): heading, gear, pencil, four tiles to a row sideways, two pages of dots. ----
  const PAGES = [['Keyboard', 'Macros', 'Gamepad', 'Presenter', 'Capture', 'Annotate', 'Clipboard', 'Send'], ['Stats', 'Developer', 'Mirror', 'Camera', 'Power']];
  EP6.controls = (ctx, o = {}) => {
    const open = clamp(o.open ?? 1), page = o.page || 0;
    EP6.surface(ctx, { press: 'controls', vol: o.vol });
    ctx.save();
    ctx.globalAlpha *= open;
    ctx.fillStyle = 'rgba(0,0,0,0.6)';
    ctx.fillRect(0, 0, W, H);
    const k = lerp(0.9, 1, open);
    ctx.translate(326, 52);
    ctx.scale(k, k);
    ctx.translate(-326, -52);
    fillRR(ctx, 32, 54, 736, 252, 16, C.popover);
    textMid(ctx, 'Controls', 46, 75, { size: 17, w: 'Bold', color: PAL.ink });
    icon(ctx, 'settings', 705, 75, 19, PAL.ink);
    icon(ctx, 'tool_pen', 746, 75, 17, PAL.ink);
    PAGES[page].forEach((name, i) => {
      const x = 46 + (i % 4) * 178.6, y = 96 + Math.floor(i / 4) * 91;
      fillRR(ctx, x, y, 172, 84, 12, o.press === name ? '#34363D' : C.tile);
      if (name === 'Developer') icon(ctx, 'terminal', x + 86, y + 31, 30, PAL.accent);
      else EP6.art(ctx, name, x + 86, y + 31, 31);
      textMid(ctx, name, x + 86, y + 62, { size: 12.5, w: 'Bold', color: PAL.ink, align: 'center' });
    });
    fillRR(ctx, page ? 385 : 382, 278, page ? 9 : 19, 9, 4.5, page ? '#6B6E76' : rgba(PAL.accent));
    fillRR(ctx, page ? 398 : 409, 278, page ? 19 : 9, 9, 4.5, page ? rgba(PAL.accent) : '#6B6E76');
    if (o.finger) EP.tapDot(ctx, o.finger[0], o.finger[1], 1);
    ctx.restore();
  };

  // ---- Corners page (screens/CornersScreen.kt): bar, title, the Dial style control, "Pick a corner" and "Assign to". o.style 0..3 ----
  const STYLES = ['Corners', 'Vertical', 'Horizontal', 'All 8'];
  const NAMES = ['Top left', 'Top right', 'Bottom right', 'Bottom left'];
  const HELD4 = ['VOL · Volume', 'APPS · App switcher', 'TABS · Browser tabs', 'ZOOM · Zoom'];
  const SLOTS = [['Top left · left', 0, 0.5, 'VOL · Volume'], ['Top left · top', 0.5, 0, 'APPS · App switcher'], ['Top right · top', 0.5, 0, 'SCROLL · Vertical scroll'], ['Top right · right', 1, 0.5, 'BRI · Brightness'], ['Bottom right · right', 1, 0.5, 'ZOOM · Zoom'], ['Bottom right · bottom', 0.5, 1, 'RATE · Refresh rate'], ['Bottom left · bottom', 0.5, 1, 'ZOOM · Zoom'], ['Bottom left · left', 0, 0.5, 'SCRUB · Media scrub']];
  const KINDS = ['Off', 'VOL · Volume', 'BRI · Brightness', 'ZOOM · Zoom', 'SCRUB · Media scrub', 'APPS · App switcher', 'RATE · Refresh rate', 'SCROLL · Vertical scroll'];
  EP6.corners = (ctx, o = {}) => {
    const style = o.style || 0;
    ctx.fillStyle = '#0E0F12';
    ctx.fillRect(0, 0, W, H);
    icon(ctx, 'chevron_left', 14, 20, 18, PAL.accent);
    textMid(ctx, 'Dials', 30, 21, { size: 15, w: 'Bold', color: PAL.accent });
    textMid(ctx, 'Corners', 17, 64, { size: 29, w: 'Black', color: PAL.ink });
    fillRR(ctx, 14, 84, 772, 42, 12, C.card);
    fillRR(ctx, 28, 91, 744, 28, 7, C.seg);
    fillRR(ctx, 29.5 + (o.slide ?? style) * 185.4, 92.5, 184, 25, 6, C.pill);
    STYLES.forEach((s, i) => textMid(ctx, s, 122 + i * 185.4, 105, { size: 12, w: i === style ? 'Bold' : 'Regular', color: PAL.ink, align: 'center' }));
    textMid(ctx, 'Pick a corner', 20, 143, { size: 13, w: 'Bold', color: PAL.dim });
    textMid(ctx, 'Assign to: ' + (style === 3 ? SLOTS[0][0] : NAMES[0]), 414, 143, { size: 13, w: 'Bold', color: PAL.dim });
    fillRR(ctx, 14, 156, 378, 196, 12, C.card);
    // Where each corner's dial lies in its 20 dp tile: at the corner, or at the middle of an edge.
    const spot = [[[0, 0], [1, 0], [1, 1], [0, 1]], [[0, 0.3], [1, 0.3], [1, 0.7], [0, 0.7]], [[0.3, 0], [0.7, 0], [0.7, 1], [0.3, 1]]];
    const rows = style === 3 ? SLOTS.map(([n, x, y, v]) => [n, [x, y], v]) : NAMES.map((n, i) => [n, spot[style][i], HELD4[i]]);
    const h = 196 / rows.length;
    rows.forEach(([name, [fx, fy], value], i) => {
      const cy = 156 + h * (i + 0.5);
      if (i === 0) fillRR(ctx, 18, 158, 370, h - 2, 8, C.seg);
      fillRR(ctx, 28, cy - 9, 18, 18, 5, '#2B2D33');
      fillRR(ctx, 30 + fx * 7, cy - 7 + fy * 7, 7, 7, 2, i ? rgba(PAL.dim) : rgba(PAL.accent));
      textMid(ctx, name, 56, cy, { size: 11.5, w: 'Bold', color: PAL.ink });
      textMid(ctx, value, 380, cy, { size: 11, color: PAL.dim, align: 'right' });
    });
    fillRR(ctx, 408, 156, 378, 196, 12, C.card);
    KINDS.forEach((k, i) => {
      const cy = 170 + i * 24;
      textMid(ctx, k, 424, cy, { size: 12, color: PAL.ink });
      if (i === 1) icon(ctx, 'check', 764, cy, 16, PAL.accent);
    });
  };

  // ---- Macros (screens/MacroGrid.kt): one grid, up to 15 to a page, search beside the gear. o.count shown, o.press index ----
  const MACROS = [['Notes', 'note'], ['Terminal', 'terminal'], ['Browser', 'globe'], ['Projects', 'docs'], ['Calculator', 'calc'], ['Code', 'terminal'], ['Photos', 'image'], ['Music', 'music'], ['Slides', 'dashboard'], ['Mail', 'note'], ['Downloads', 'download'], ['Camera', 'scan'], ['Docs', 'docs'], ['Lock', 'lock'], ['Sleep', 'power']];
  EP6.MACROS = MACROS;
  EP6.macros = (ctx, o = {}) => {
    ctx.fillStyle = '#0E0F12';
    ctx.fillRect(0, 0, W, H);
    icon(ctx, 'chevron_left', 14, 24, 20, PAL.accent);
    textMid(ctx, 'Controls', 30, 25, { size: 16, w: 'Bold', color: PAL.accent });
    textMid(ctx, 'Macros', 400, 25, { size: 17, w: 'Bold', color: PAL.ink, align: 'center' });
    path(ctx, circle(10.5, 10.5, 6.5) + 'M15.5 15.5L20 20', 724, 24, 22, rgba(PAL.accent));
    icon(ctx, 'settings', 768, 24, 22, PAL.accent);
    MACROS.forEach(([name, glyph], i) => {
      const show = clamp((o.count ?? 15) - i);
      if (show <= 0) return;
      const x = 14 + (i % 5) * 155.6, y = 52 + Math.floor(i / 5) * 99;
      ctx.save();
      ctx.globalAlpha *= show;
      const pressed = o.press === i;
      fillRR(ctx, x, y + (1 - show) * 8, 148, 91, 14, pressed ? rgba(PAL.accent) : C.card);
      icon(ctx, glyph, x + 74, y + 35, 30, pressed ? PAL.onAccent : PAL.ink);
      textMid(ctx, name, x + 74, y + 68, { size: 13, w: 'Bold', color: pressed ? PAL.onAccent : PAL.ink, align: 'center' });
      ctx.restore();
    });
  };

  // A soft shadow under a button drawn over the laptop's picture (screens/DisplayScreen.kt).
  const floating = (ctx, cx, cy, draw) => {
    const g = ctx.createRadialGradient(cx, cy, 4, cx, cy, 30);
    g.addColorStop(0, 'rgba(0,0,0,0.65)');
    g.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = g;
    ctx.fillRect(cx - 30, cy - 30, 60, 60);
    draw();
  };
  const SPEAKER = 'M11 5L6 9H3v6h3l5 4zM16 9a5 5 0 0 1 0 6';
  const CAST = box(3, 3, 12, 18, 2) + 'M18 9a5 5 0 0 1 0 6M21 7a9 9 0 0 1 0 10';
  // ---- Mirror (screens/DisplayScreen.kt): the laptop's picture letterboxed on black, Back, the phone button and the speaker. ----
  // screen(ctx, w, h) paints the laptop; o.zoom 1..5 about (o.fx, o.fy) in 0..1 of the picture; o.fingers [[x, y]] in dp.
  EP6.mirror = (ctx, screen, o = {}) => {
    ctx.fillStyle = '#000000';
    ctx.fillRect(0, 0, W, H);
    const w = 576, h = 360, x = (W - w) / 2, z = o.zoom || 1;
    ctx.save();
    ctx.beginPath();
    ctx.rect(x, 0, w, h);
    if (z > 1) ctx.rect(0, 0, W, H);
    ctx.clip();
    const fx = x + w * (o.fx ?? 0.5), fy = h * (o.fy ?? 0.5);
    ctx.translate(fx, fy);
    ctx.scale(z, z);
    ctx.translate(-fx, -fy);
    ctx.translate(x, 0);
    screen(ctx, w, h);
    ctx.restore();
    floating(ctx, 28, 28, () => icon(ctx, 'chevron_left', 28, 28, 24, PAL.ink));
    floating(ctx, 728, 28, () => path(ctx, CAST, 728, 28, 22, rgba(PAL.ink)));
    floating(ctx, 772, 28, () => path(ctx, SPEAKER, 772, 28, 22, rgba(PAL.ink)));
    (o.fingers || []).forEach(([px, py]) => EP.tapDot(ctx, px, py, 1));
  };

  // ---- the phone's window on a Windows laptop (windows/.../Ui/PhoneBar.cs), in the laptop screen's 1280 x 800 space. ----
  EP6.phoneWindow = (ctx, x, y, w, screen, a = 1) => {
    const h = (w * H) / W;
    ctx.save();
    ctx.globalAlpha *= a;
    ctx.shadowColor = 'rgba(0,0,0,0.55)';
    ctx.shadowBlur = 40;
    fillRR(ctx, x - 10, y - 48, w + 20, h + 130, 16, '#23262E');
    ctx.shadowColor = 'transparent';
    text(ctx, 'Edgepad', x + 8, y - 16, { size: 24, w: 'Bold', color: PAL.ink });
    icon(ctx, 'close', x + w - 14, y - 24, 22, PAL.dim);
    ctx.save();
    ctx.translate(x, y);
    ctx.scale(w / W, w / W);
    rr(ctx, 0, 0, W, H, 18);
    ctx.clip();
    screen(ctx);
    ctx.restore();
    const bar = [
      'M15 5L7 12l8 7z', circle(12, 12, 7), box(5, 5, 14, 14, 2),
      'M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 21h4',
      SPEAKER, circle(12, 12, 4) + 'M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2',
      CAM + circle(12, 13, 3), 'M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5',
    ];
    bar.forEach((d, i) => path(ctx, d, x + 36 + i * ((w - 72) / bar.length), y + h + 40, 32, rgba(PAL.ink)));
    path(ctx, SPEAKER, x + w - 30, y + h + 40, 32, rgba(PAL.accent));
    ctx.restore();
  };
})();
