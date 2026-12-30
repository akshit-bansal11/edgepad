// Edgepad's surface as it looks on the phone, for the tester reel. The unit is one pixel of site/public/setup-screen.jpg
// (1600 x 720, the app sideways): positions are read off that photo, sizes checked against RulerPainter.kt (notch 11 dp,
// major every 5th, 3.2 dp major, 5 dp needle with a 12 dp glow) at 1.75 px per dp, colours from values-night.
(function () {
  const UI = (window.UI = {});
  const C = { ink: '#F2F3F5', dim: '#9A9CA3', accent: '#4DA3FF', onAccent: '#0B1A2E', cpu: '#4CC26A', gpu: '#FF8A8A', ram: '#4DA3FF', vram: '#F29D38', net: '#4FD1C5', up: '#E0A030' };
  UI.C = C;
  let ctx;
  UI.init = (c) => (ctx = c);
  const text = (s, x, y, size, color = C.ink, face = 'Lato', weight = 900, align = 'center') => {
    ctx.font = `${weight} ${size}px ${face}`;
    ctx.fillStyle = color;
    ctx.textAlign = align;
    ctx.textBaseline = 'alphabetic';
    ctx.fillText(s, x, y);
  };
  UI.text = text;
  const box = (x, y, w, h, r, fill) => {
    ctx.beginPath();
    ctx.roundRect(x, y, w, h, r);
    ctx.fillStyle = fill;
    ctx.fill();
  };
  const line = (x0, y0, x1, y1, color, width) => {
    ctx.beginPath();
    ctx.moveTo(x0, y0);
    ctx.lineTo(x1, y1);
    ctx.strokeStyle = color;
    ctx.lineWidth = width;
    ctx.lineCap = 'round';
    ctx.stroke();
  };
  const icon = (d, cx, cy, size, color, width = 1.75) => {
    ctx.save();
    ctx.translate(cx - size / 2, cy - size / 2);
    ctx.scale(size / 24, size / 24);
    ctx.lineWidth = width;
    ctx.lineCap = ctx.lineJoin = 'round';
    ctx.strokeStyle = color;
    ctx.stroke(new Path2D(d));
    ctx.restore();
  };
  // res/drawable/ic_controls, ic_set_keyboard, ic_settings, ic_lock, ic_laptop, ic_smartphone.
  const I = {
    controls: 'M5 3H8.5A2 2 0 0 1 10.5 5V8.5A2 2 0 0 1 8.5 10.5H5A2 2 0 0 1 3 8.5V5A2 2 0 0 1 5 3ZM15.5 3H19A2 2 0 0 1 21 5V8.5A2 2 0 0 1 19 10.5H15.5A2 2 0 0 1 13.5 8.5V5A2 2 0 0 1 15.5 3ZM5 13.5H8.5A2 2 0 0 1 10.5 15.5V19A2 2 0 0 1 8.5 21H5A2 2 0 0 1 3 19V15.5A2 2 0 0 1 5 13.5ZM15.5 13.5H19A2 2 0 0 1 21 15.5V19A2 2 0 0 1 19 21H15.5A2 2 0 0 1 13.5 19V15.5A2 2 0 0 1 15.5 13.5Z',
    keyboard: 'M5 5H19A3 3 0 0 1 22 8V16A3 3 0 0 1 19 19H5A3 3 0 0 1 2 16V8A3 3 0 0 1 5 5ZM6 9.75H7.25M11.4 9.75H12.6M16.75 9.75H18M7.5 14.5H16.5',
    settings: 'M9.27 5.23L10.02 2.71Q12 1.6 13.98 2.71L14.73 5.23A7.3 7.3 0 0 1 16.5 6.25L19.06 5.64Q21 6.8 21.04 9.07L19.23 10.98A7.3 7.3 0 0 1 19.23 13.02L21.04 14.93Q21 17.2 19.06 18.36L16.5 17.75A7.3 7.3 0 0 1 14.73 18.77L13.98 21.29Q12 22.4 10.02 21.29L9.27 18.77A7.3 7.3 0 0 1 7.5 17.75L4.94 18.36Q3 17.2 2.96 14.93L4.77 13.02A7.3 7.3 0 0 1 4.77 10.98L2.96 9.07Q3 6.8 4.94 5.64L7.5 6.25A7.3 7.3 0 0 1 9.27 5.23ZM9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z',
    lock: 'M7.5 10.5H16.5A2.5 2.5 0 0 1 19 13V18A2.5 2.5 0 0 1 16.5 20.5H7.5A2.5 2.5 0 0 1 5 18V13A2.5 2.5 0 0 1 7.5 10.5ZM8 10.5V7.5A4 4 0 0 1 16 7.5V10.5M12 14.5V16.5',
    laptop: 'M6 5H18A1.5 1.5 0 0 1 19.5 6.5V14A1.5 1.5 0 0 1 18 15.5H6A1.5 1.5 0 0 1 4.5 14V6.5A1.5 1.5 0 0 1 6 5ZM2.5 18.5H21.5',
    phone: 'M8 3H16A2 2 0 0 1 18 5V19A2 2 0 0 1 16 21H8A2 2 0 0 1 6 19V5A2 2 0 0 1 8 3ZM11 17.5H13',
  };

  // The gradient ground and the square pattern (Backdrop.kt), 32 dp cells.
  UI.ground = (w, h, k = 1) => {
    const g = ctx.createLinearGradient(0, 0, 0, h);
    g.addColorStop(0, '#101013');
    g.addColorStop(1, '#2B2D36');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, w, h);
    ctx.fillStyle = 'rgba(242,243,245,0.10)';
    for (let x = 56 * k; x < w; x += 56 * k) ctx.fillRect(x, 0, 1.75 * k, h);
    for (let y = 56 * k; y < h; y += 56 * k) ctx.fillRect(0, y, w, 1.75 * k);
  };

  // One arm of a corner ruler, from the corner (ox, oy) along (dx, dy): dots every notch, a major every fifth.
  UI.arm = (ox, oy, dx, dy, k, { first = 64, majors = 3, lit = false, alpha = 1 } = {}) => {
    const n = (majors - 1) * 5 + 2;
    for (let i = -1; i <= n - 1; i++) {
      const d = (first + i * 19.25) * k;
      if (d < 30 * k) continue;
      const major = i >= 0 && i % 5 === 0, fade = i > n - 2 ? 0.35 : 1;
      const at = (depth) => [ox + dx * d + (dx ? 0 : depth), oy + dy * d + (dy ? 0 : depth)];
      // Depth runs inward: away from the edge the arm lies on.
      const inward = dx ? (oy === 0 ? 1 : -1) : ox === 0 ? 1 : -1;
      ctx.globalAlpha = alpha * fade * (major ? (lit ? 1 : 0.85) : lit ? 0.95 : 0.42);
      if (major) line(...at(9.5 * k * inward), ...at(29 * k * inward), lit ? C.accent : C.ink, 5.6 * k);
      else {
        ctx.beginPath();
        ctx.arc(...at(12 * k * inward), 3 * k, 0, Math.PI * 2);
        ctx.fillStyle = lit ? C.accent : C.ink;
        ctx.fill();
      }
      ctx.globalAlpha = 1;
    }
  };
  // The needle across a corner: 5 dp of accent over a 12 dp glow. sx, sy point into the screen.
  UI.needle = (ox, oy, sx, sy, k, armed = false) => {
    const a = [ox + sx * 19 * k, oy + sy * 18 * k], b = [ox + sx * 49 * k, oy + sy * 48 * k];
    ctx.save();
    if (armed) {
      ctx.shadowColor = C.accent;
      ctx.shadowBlur = 40 * k;
    }
    line(...a, ...b, armed ? 'rgba(77,163,255,0.4)' : 'rgba(77,163,255,0.22)', (armed ? 30 : 21) * k);
    line(...a, ...b, C.accent, 9 * k);
    ctx.restore();
  };
  UI.finger = (x, y, k, trail = []) => {
    for (let i = 0; i < trail.length - 1; i++) {
      const f = 1 - i / trail.length;
      line(...trail[i], ...trail[i + 1], `rgba(242,243,245,${0.75 * f})`, 17 * k * f);
    }
    ctx.beginPath();
    ctx.arc(x, y, 30 * k, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(200,202,208,0.35)';
    ctx.fill();
    ctx.lineWidth = 3 * k;
    ctx.strokeStyle = 'rgba(242,243,245,0.8)';
    ctx.stroke();
  };
  UI.label = (x, y, name, value, k, sub = null) => {
    ctx.letterSpacing = `${1.2 * k}px`;
    text(name, x, y, (value === null ? 26 : 19) * k, value === null ? C.ink : '#D5D6DA', 'Lato', value === null ? 900 : 700);
    ctx.letterSpacing = '0px';
    if (value !== null) text(value, x, y + 46 * k, 45 * k, C.ink);
    if (sub) text(sub, x, y + 68 * k, 18 * k, C.dim, 'Lato', 700);
  };

  UI.rings = (cx, cy, k, parts = [[0.62, C.cpu], [0.13, C.gpu], [0.64, C.ram], [0.24, C.vram]]) => {
    parts.forEach(([v, color], i) => {
      const r = (92 - i * 17.5) * k;
      ctx.lineCap = 'round';
      ctx.lineWidth = 11 * k;
      for (const [sweep, c] of [[1, 'rgba(242,243,245,0.2)'], [v, color]]) {
        ctx.beginPath();
        ctx.arc(cx, cy, r, -Math.PI / 2, -Math.PI / 2 + sweep * Math.PI * 2);
        ctx.strokeStyle = c;
        ctx.stroke();
      }
    });
  };
  UI.clock = (x, y, size, hh = '15', mm = '39') => {
    ctx.font = `900 ${size}px Lato`;
    const gap = size * 0.28, a = ctx.measureText(hh).width, b = ctx.measureText(mm).width, left = x - (a + gap + b) / 2;
    text(hh, left, y, size, '#C9CACE', 'Lato', 900, 'left');
    text(mm, left + a + gap, y, size, '#4584C9', 'Lato', 900, 'left');
  };
  // The card face of now playing: art, title, one sub-line. `clip` cuts the lines where the card is too narrow for them.
  UI.card = (x, y, k, { title = 'Morning Loop', sub = 'Music · 0:12 of 3:35', w = 444, cursor = false } = {}) => {
    box(x, y, w * k, 160 * k, 26 * k, 'rgba(190,192,200,0.36)');
    const ax = x + 21 * k, ay = y + 21 * k;
    EP.mark(ctx, ax, ay, 118 * k, true);
    ctx.save();
    ctx.beginPath();
    ctx.rect(x, y, w * k - 14 * k, 160 * k);
    ctx.clip();
    text(title, x + 161 * k, y + 72 * k, 27 * k, '#FFFFFF', 'Outfit', 600, 'left');
    text(sub, x + 161 * k, y + 113 * k, 27 * k, '#D6D7DB', 'Outfit', 400, 'left');
    if (cursor) {
      ctx.font = `400 ${27 * k}px Outfit`;
      box(x + 161 * k + ctx.measureText(sub).width + 8 * k, y + 89 * k, 3.5 * k, 30 * k, 1, C.accent);
    }
    ctx.restore();
  };
  // The square transport: seek back, previous, play, next, seek forward. (cx, cy) is the button's middle. The glyphs are
  // TransportStyles.kt's, at 1.75 px a unit.
  function glyph(kind, cx, cy, k) {
    ctx.save();
    ctx.translate(cx, cy);
    ctx.scale(1.75 * k, 1.75 * k);
    if (kind === 'previous' || kind === 'forward') ctx.scale(-1, 1);
    ctx.strokeStyle = ctx.fillStyle = C.ink;
    ctx.lineCap = ctx.lineJoin = 'round';
    if (kind === 'previous' || kind === 'next') {
      ctx.lineWidth = 2;
      ctx.beginPath();
      ctx.moveTo(-7, -8);
      ctx.lineTo(5, 0);
      ctx.lineTo(-7, 8);
      ctx.closePath();
      ctx.stroke();
      ctx.lineWidth = 2.5;
      ctx.beginPath();
      ctx.moveTo(8.5, -8);
      ctx.lineTo(8.5, 8);
      ctx.stroke();
    } else {
      ctx.lineWidth = 2.25;
      ctx.beginPath();
      ctx.arc(0, 2, 13, -Math.PI / 2, Math.PI);
      ctx.stroke();
      ctx.lineWidth = 2;
      ctx.beginPath();
      ctx.moveTo(-7, -11);
      ctx.lineTo(0, -16.5);
      ctx.lineTo(0, -5.5);
      ctx.closePath();
      ctx.fill();
      ctx.stroke();
    }
    ctx.restore();
  }
  UI.button = (cx, cy, k, kind, glow = false) => {
    const play = kind === 'play', half = (play ? 46.5 : 38) * k;
    ctx.save();
    if (glow) {
      ctx.shadowColor = 'rgba(77,163,255,0.5)';
      ctx.shadowBlur = 24 * k;
    }
    box(cx - half, cy - half, half * 2, half * 2, (play ? 24 : 21) * k, play ? C.accent : 'rgba(190,192,200,0.2)');
    ctx.restore();
    if (play) for (const d of [-11, 5]) box(cx + d * k, cy - 17 * k, 6.5 * k, 34 * k, 2.5 * k, C.onAccent);
    else glyph(kind, cx, cy, k);
    if (kind === 'back' || kind === 'forward') text(kind === 'back' ? '5' : '10', cx, cy + 11.2 * k, 19 * k, C.ink, 'Lato', 900);
  };
  UI.transport = (cx, cy, k) => [['back', -188], ['previous', -98], ['play', 0], ['next', 98], ['forward', 188]].forEach(([n, d]) => UI.button(cx + d * k, cy, k, n));

  // The download and upload speeds: the arrow drawn heavy as on the phone, the figures fitted to its widths.
  UI.net = (x, y, k, down = '2.7 MB/s', up = '71 KB/s') => {
    const arrow = (ax, top, len, head, width, color) => {
      line(ax, top, ax, top + len, color, width);
      line(ax - head, top + len - head, ax, top + len, color, width);
      line(ax + head, top + len - head, ax, top + len, color, width);
    };
    arrow(x - 135 * k, y - 37 * k, 37 * k, 14 * k, 7 * k, C.net);
    ctx.font = `800 ${52 * k}px 'JetBrains Mono'`;
    ctx.fillStyle = C.net;
    ctx.textAlign = 'left';
    ctx.fillText(down, x - 97 * k, y, 251 * k);
    arrow(x - 44 * k, y + 32 * k, 16 * k, 5 * k, 3.5 * k, C.up);
    ctx.font = `700 ${22 * k}px 'JetBrains Mono'`;
    ctx.fillStyle = C.up;
    ctx.fillText(up, x - 30 * k, y + 47 * k, 82 * k);
  };
  UI.legend = (x, y, k, values = [62, 13, 64, 24]) => {
    [['CPU', C.cpu], ['GPU', C.gpu], ['RAM', C.ram], ['VRAM', C.vram]].forEach(([n, c], i) => {
      text(n, x, y + i * 37.5 * k, 30 * k, c, 'JetBrains Mono', 700, 'left');
      text(`${values[i]}%`, x + 96 * k, y + i * 37.5 * k, 30 * k, '#B7B9BF', 'JetBrains Mono', 400, 'left');
    });
  };
  UI.topIcons = (cx, cy, k) => ['controls', 'keyboard', 'settings', 'lock'].forEach((n, i) => icon(I[n], cx + (i - 1.5) * 98 * k, cy, 42 * k, C.dim, 1.6));

  function battery(x, device, k) {
    icon(I[device], x, 33 * k, 25 * k, C.dim, 1.5);
    ctx.strokeStyle = C.dim;
    ctx.lineWidth = 2.5 * k;
    ctx.beginPath();
    ctx.roundRect(x + 22 * k, 24 * k, 38 * k, 18 * k, 6 * k);
    ctx.stroke();
    box(x + 26 * k, 28 * k, 30 * k, 10 * k, 3 * k, C.accent);
    box(x + 62 * k, 29 * k, 3 * k, 8 * k, 1, C.dim);
    text('100%', x + 74 * k, 41 * k, 22 * k, C.ink, 'Lato', 900, 'left');
    ctx.beginPath();
    for (const [i, [px, py]] of [[148, 25], [139, 35], [144, 35], [142, 42], [152, 31], [146, 31]].entries()) ctx[i ? 'lineTo' : 'moveTo'](x + px * k, py * k);
    ctx.fillStyle = C.accent;
    ctx.fill();
  }

  // Both battery read-outs, their middle at cx.
  UI.batteries = (cx, cy, k) => {
    ctx.save();
    ctx.translate(cx - 801 * k, cy - 33 * k);
    battery(625 * k, 'laptop', k);
    battery(832 * k, 'phone', k);
    ctx.restore();
  };

  // The whole sideways surface, 1600 x 720. The owner's AI usage widget, headset name, song and art are left out.
  UI.sideways = ({ vol = 35, mm = '39', sec = 12, down = '2.7 MB/s', ring = [0.62, 0.13, 0.64, 0.24] } = {}) => {
    UI.ground(1600, 720);
    UI.arm(0, 0, 1, 0, 1, { first: 64, lit: true });
    UI.arm(0, 0, 0, 1, 1, { first: 55 });
    UI.arm(1600, 0, -1, 0, 1, { first: 109 });
    UI.arm(1600, 0, 0, 1, 1, { first: 108 });
    UI.arm(0, 720, 1, 0, 1, { first: 88 });
    UI.arm(0, 720, 0, -1, 1, { first: 129 });
    UI.arm(1600, 720, -1, 0, 1, { first: 109 });
    UI.arm(1600, 720, 0, -1, 1, { first: 109 });
    for (const [ox, oy, sx, sy] of [[0, 0, 1, 1], [1600, 0, -1, 1], [0, 720, 1, -1], [1600, 720, -1, -1]]) UI.needle(ox, oy, sx, sy, 1);
    line(13, 682, 32, 675, C.ink, 5);
    UI.batteries(801, 33, 1);
    UI.topIcons(800, 105, 1);
    UI.clock(801, 210, 61, '15', mm);
    UI.label(108, 77, 'VOL', String(vol), 1);
    UI.label(1500, 108, 'APPS', null, 1);
    UI.label(100, 598, 'ZOOM', '-1', 1);
    UI.label(1500, 626, 'TABS', null, 1);
    UI.net(335, 462, 1, down);
    UI.card(578, 403, 1, { sub: `Music · 0:${String(sec).padStart(2, '0')} of 3:35` });
    UI.transport(800, 630, 1);
    UI.rings(1281, 278, 1, ring.map((v, i) => [v, [C.cpu, C.gpu, C.ram, C.vram][i]]));
    UI.legend(1195, 426, 1, ring.map((v) => Math.round(v * 100)));
  };
})();
