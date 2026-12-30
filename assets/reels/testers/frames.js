// Style frames of reel A, settled: f=1, 2 or 6 at 1080 x 1920, and f=ui, the sideways surface alone at 1600 x 720.
(async () => {
  const f = new URLSearchParams(location.search).get('f') || 'ui';
  const canvas = document.getElementById('film-canvas');
  const [W, H] = f === 'ui' ? [1600, 720] : [1080, 1920];
  canvas.width = W;
  canvas.height = H;
  const ctx = canvas.getContext('2d');
  UI.init(ctx);
  const C = UI.C;
  await Promise.all(['400 40px Lato', '700 40px Lato', '900 40px Lato', '400 40px Outfit', '600 40px Outfit', "400 40px 'JetBrains Mono'", "700 40px 'JetBrains Mono'"].map((s) => document.fonts.load(s)));
  const headline = (s, y, size, color = C.ink, x = 540) => {
    ctx.save();
    ctx.font = `900 ${size}px Lato`;
    const fs = Math.min(size, (size * 776) / ctx.measureText(s.replaceAll('*', '')).width);
    ctx.font = `900 ${fs}px Lato`;
    ctx.shadowColor = 'rgba(0,0,0,0.75)';
    ctx.shadowBlur = 40;
    ctx.shadowOffsetY = 10;
    let px = x - ctx.measureText(s.replaceAll('*', '')).width / 2;
    s.split('*').forEach((part, i) => {
      UI.text(part, px, y, fs, i % 2 ? C.accent : color, 'Lato', 900, 'left');
      px += ctx.measureText(part).width;
    });
    ctx.restore();
  };
  const corners = (k, list, armed = false) => {
    for (const [ox, oy, sx, sy] of list) {
      UI.arm(ox, oy, sx, 0, k, { first: 88, majors: 2 });
      UI.arm(ox, oy, 0, sy, k, { first: 88 });
      UI.needle(ox, oy, sx, sy, k, armed);
    }
  };

  const frames = {
    ui: () => UI.sideways(),
    // The volume corner, four times the size, cropped by the top left; dragged past the last tick.
    1: () => {
      UI.ground(W, H, 2.4);
      const k = 4;
      UI.arm(0, 0, 1, 0, k, { first: 64, majors: 2, lit: true });
      UI.arm(0, 0, 0, 1, k, { first: 55, majors: 3, lit: true });
      // The last ticks of the scale, snapped off and fallen.
      for (const [x, y, a, len, w] of [[985, 92, 0.35, 80, 23], [1042, 180, 1.0, 30, 22], [930, 250, -0.6, 30, 20], [1010, 345, 0.8, 76, 23], [890, 455, 1.35, 28, 18]]) {
        ctx.save();
        ctx.translate(x, y);
        ctx.rotate(a);
        ctx.strokeStyle = C.accent;
        ctx.lineWidth = w;
        ctx.lineCap = 'round';
        ctx.beginPath();
        ctx.moveTo(0, -len / 2);
        ctx.lineTo(0, len / 2);
        ctx.stroke();
        ctx.restore();
      }
      UI.needle(0, 0, 1, 1, k, true);
      UI.label(470, 330, 'VOL', '100', 4);
      const trail = Array.from({ length: 14 }, (_, i) => [150 + i * 3, 900 - i * 34]);
      UI.finger(150, 900, 2.4, trail);
      corners(2.2, [[0, H, 1, -1], [W, H, -1, -1]]);
      headline('Help me', 1200, 230);
      headline('*break* it.', 1430, 230);
    },
    // The owner's desk; the phone's screen is the redrawn surface, fitted to its four corners.
    2: async () => {
      const load = new Image();
      load.src = '../../../site/public/setup-desk.jpg';
      await load.decode();
      const sx = 540, s = W / 675;
      ctx.drawImage(load, sx, 0, 675, 1200, 0, 0, W, H);
      ctx.fillStyle = 'rgba(0,0,0,0.34)';
      ctx.fillRect(0, 0, W, H);
      // The laptop's screen carries the owner's album art, so it is put to sleep.
      ctx.beginPath();
      [[1064, 366], [1576, 357], [1541, 636], [1055, 614]].forEach(([x, y], i) => ctx[i ? 'lineTo' : 'moveTo']((x - sx) * s, y * s));
      ctx.fillStyle = 'rgba(9,13,21,0.9)';
      ctx.fill();
      const off = document.createElement('canvas');
      off.width = 1600;
      off.height = 720;
      UI.init(off.getContext('2d'));
      UI.sideways();
      UI.init(ctx);
      const q = [[553, 778], [787, 775], [790, 878], [553, 884]].map(([x, y]) => [(x - sx) * s, y * s]);
      warp(off, q);
      const g = ctx.createLinearGradient(0, 0, 0, 900);
      g.addColorStop(0, 'rgba(8,9,12,0.92)');
      g.addColorStop(0.75, 'rgba(8,9,12,0.7)');
      g.addColorStop(1, 'rgba(8,9,12,0)');
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, W, 900);
      headline('A complete', 390, 180);
      headline('control', 570, 180);
      headline('*deck*', 750, 180);
    },
    // One real part misbehaves under each word.
    6: () => {
      UI.ground(W, H, 1.7);
      corners(1.9, [[0, 0, 1, 1], [W, 0, -1, 1], [0, H, 1, -1], [W, H, -1, -1]]);
      // Failed: play has dropped out of the transport row, leaving its gap.
      headline('Failed?', 420, 210);
      for (const [n, d] of [['back', -188], ['previous', -98], ['next', 98], ['forward', 188]]) UI.button(540 + d * 2, 540, 2, n);
      ctx.save();
      ctx.translate(575, 700);
      ctx.rotate(0.3);
      UI.button(0, 0, 2, 'play');
      ctx.restore();
      // Slow: the finger is far along the ruler, the needle trails behind it.
      headline('Slow?', 970, 210);
      for (let i = 0; i <= 24; i++) {
        const x = 130 + i * 34, major = i % 5 === 0;
        ctx.globalAlpha = major ? 0.85 : 0.45;
        ctx.fillStyle = C.ink;
        ctx.beginPath();
        ctx.roundRect(x - (major ? 5 : 6), 1030, major ? 10 : 12, major ? 66 : 12, 6);
        ctx.fill();
      }
      for (const [x, a] of [[250, 1], [320, 0.34], [390, 0.18], [460, 0.08]]) {
        ctx.globalAlpha = a;
        ctx.fillStyle = C.accent;
        ctx.beginPath();
        ctx.roundRect(x - 9, 1014, 18, 128, 9);
        ctx.fill();
      }
      ctx.globalAlpha = 1;
      UI.finger(880, 1078, 1.5, Array.from({ length: 12 }, (_, i) => [880 - i * 36, 1078]));
      // Ugly: the song card, crooked, its lines cut off.
      headline('Ugly?', 1350, 210);
      ctx.save();
      ctx.translate(560, 1545);
      ctx.rotate(-0.13);
      UI.card(-330, -130, 1.65, { title: 'Morning Loop (long edit)', sub: 'Music · 0:12 of 3:35', w: 400 });
      ctx.restore();
    },
  };

  // Draws `img` into the quadrilateral q (top left, top right, bottom right, bottom left) as a mesh of affine triangles.
  function warp(img, q) {
    const n = 12;
    const at = (u, v) => [0, 1].map((i) => (q[0][i] * (1 - u) + q[1][i] * u) * (1 - v) + (q[3][i] * (1 - u) + q[2][i] * u) * v);
    const tri = (src, dst) => {
      const [[x0, y0], [x1, y1], [x2, y2]] = src, [[u0, v0], [u1, v1], [u2, v2]] = dst;
      const det = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
      const a = ((u1 - u0) * (y2 - y0) - (u2 - u0) * (y1 - y0)) / det, c = ((u2 - u0) * (x1 - x0) - (u1 - u0) * (x2 - x0)) / det;
      const b = ((v1 - v0) * (y2 - y0) - (v2 - v0) * (y1 - y0)) / det, d = ((v2 - v0) * (x1 - x0) - (v1 - v0) * (x2 - x0)) / det;
      const mx = (u0 + u1 + u2) / 3, my = (v0 + v1 + v2) / 3;
      ctx.save();
      ctx.beginPath();
      // Grown by a hair from the middle, so no seam shows between neighbours.
      dst.forEach(([u, v], i) => ctx[i ? 'lineTo' : 'moveTo'](u + Math.sign(u - mx) * 0.7, v + Math.sign(v - my) * 0.7));
      ctx.clip();
      ctx.transform(a, b, c, d, u0 - a * x0 - c * y0, v0 - b * x0 - d * y0);
      ctx.drawImage(img, 0, 0);
      ctx.restore();
    };
    ctx.imageSmoothingQuality = 'high';
    for (let i = 0; i < n; i++)
      for (let j = 0; j < n; j++) {
        const s = (u, v) => [u * img.width, v * img.height];
        const p = [[i / n, j / n], [(i + 1) / n, j / n], [(i + 1) / n, (j + 1) / n], [i / n, (j + 1) / n]];
        for (const t of [[p[0], p[1], p[2]], [p[0], p[2], p[3]]]) tri(t.map(([u, v]) => s(u, v)), t.map(([u, v]) => at(u, v)));
      }
  }

  await frames[f]();
})().catch((e) => {
  document.title = 'error';
  const c = document.getElementById('film-canvas').getContext('2d');
  c.fillStyle = '#fff';
  c.font = '30px monospace';
  c.fillText(String(e && e.stack || e), 10, 60);
});
