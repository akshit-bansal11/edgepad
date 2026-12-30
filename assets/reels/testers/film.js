// Reel A as a film: every frame is a function of the time t, drawn with ui.js. A still is a frame of the film. Times are
// audio/a-timing.js: a movement ENDS on the attack of its sound in the locked mix, fastest just before, then still.
(() => {
  const W = 1080, H = 1920, K = 1.08, C = UI.C, T = window.TIMING, at = T.at, END = T.duration;
  const clamp = (x) => Math.min(1, Math.max(0, x)), lerp = (a, b, k) => a + (b - a) * k, seg = (t, a, b) => clamp((t - a) / (b - a));
  const ease = (k) => ((k = clamp(k)) < 0.5 ? 4 * k * k * k : 1 - Math.pow(-2 * k + 2, 3) / 2);
  // 0 until `dur` before the cue, 1 from the cue on.
  const land = (t, cue, dur = 0.4) => Math.pow(clamp((t - (cue - dur)) / dur), 2.2);
  let ctx, shown = [];
  const use = (c) => {
    ctx = c;
    UI.init(c);
  };
  const layer = (w, h, draw) => {
    const c = document.createElement('canvas'), main = ctx;
    c.width = w;
    c.height = h;
    use(c.getContext('2d'));
    draw();
    use(main);
    return c;
  };
  const faded = (a, draw) => {
    if (a <= 0.01) return;
    ctx.save();
    ctx.globalAlpha *= a;
    draw();
    ctx.restore();
  };
  const moved = (x, y, s, rot, draw) => {
    ctx.save();
    ctx.translate(x, y);
    ctx.rotate(rot);
    ctx.scale(s, s);
    draw();
    ctx.restore();
  };
  const rr = (x, y, w, h, r, fill) => {
    ctx.beginPath();
    ctx.roundRect(x, y, w, h, r);
    ctx.fillStyle = fill;
    ctx.fill();
  };

  // A headline line, *one blue part*, centred on x. k wipes it in as it rises to rest.
  function head(s, y, size, k = 1, x = 540, width = 776) {
    if (k <= 0) return;
    const plain = s.replaceAll('*', '');
    ctx.save();
    ctx.font = `900 ${size}px Lato`;
    const fs = Math.min(size, (size * width) / ctx.measureText(plain).width);
    ctx.font = `900 ${fs}px Lato`;
    const w = ctx.measureText(plain).width;
    if (ctx.globalAlpha > 0.5) shown.push(plain);
    if (k < 1) {
      ctx.beginPath();
      ctx.rect(x - w / 2 - 30, y - fs, (w + 60) * k, fs * 1.4);
      ctx.clip();
      ctx.translate(0, (1 - k) * fs * 0.25);
    }
    ctx.shadowColor = 'rgba(0,0,0,0.75)';
    ctx.shadowBlur = 34;
    ctx.shadowOffsetY = 8;
    let px = x - w / 2;
    s.split('*').forEach((part, i) => {
      UI.text(part, px, y, fs, i % 2 ? C.accent : C.ink, 'Lato', 900, 'left');
      px += ctx.measureText(part).width;
    });
    ctx.restore();
  }

  // ---- the app, always a little alive ----
  const clockMinutes = (t) => (t > 13 && t < END - 0.3 ? '40' : '39');
  const songSecond = (t) => (t < END - 0.3 ? 12 + Math.floor(t) : 12);
  const netSpeed = (t) => ['2.7 MB/s', '2.9 MB/s', '2.4 MB/s', '3.1 MB/s'][t < END - 0.3 ? Math.floor(t / 1.3) % 4 : 0];
  const wob = (t, n) => (t < END - 0.3 ? Math.sin((t * Math.PI * 2) / 7 + n * 1.9) - Math.sin(n * 1.9) : 0);
  const load = (t) => [0.62, 0.13, 0.64, 0.24].map((v, i) => v + 0.04 * wob(t, i));
  const rings = (cx, cy, k, values) => UI.rings(cx, cy, k, values.map((v, i) => [v, [C.cpu, C.gpu, C.ram, C.vram][i]]));
  const song = (x, y, k, t, o = {}) => UI.card(x, y, k, { sub: `Music · 0:${String(songSecond(t)).padStart(2, '0')} of 3:35`, ...o });

  // Edge rulers and the three calm corners; the top left needle is the hero and is drawn last, by the film.
  function rulers(k = K, { topLeft = true, armed = 0 } = {}) {
    for (const [ox, oy, sx, sy] of [[0, 0, 1, 1], [W, 0, -1, 1], [0, H, 1, -1], [W, H, -1, -1]]) {
      const hero = !ox && !oy;
      if (!hero || topLeft) {
        UI.arm(ox, oy, sx, 0, k, { first: 88, majors: 2, lit: hero });
        UI.arm(ox, oy, 0, sy, k, { first: 88, lit: hero && armed > 0 });
      }
      if (hero) continue;
      UI.needle(ox, oy, sx, sy, k);
      faded(armed, () => UI.needle(ox, oy, sx, sy, k, true));
    }
  }
  // The supporting app: each part with its own strength.
  function support(t, { clock = 0, ring = 0, net = 0, card = 0, keys = 0, bar = 0 } = {}) {
    faded(bar, () => UI.batteries(540, 190, K));
    faded(clock, () => UI.clock(540, 320, 72, '15', clockMinutes(t)));
    faded(ring, () => {
      rings(850, 720, 0.85, load(t));
      UI.legend(790, 850, 0.85, load(t).map((v) => Math.round(v * 100)));
    });
    faded(net, () => UI.net(250, 750, 0.85, netSpeed(t)));
    faded(card, () => song(300, 1150, K, t));
    faded(keys, () => UI.transport(540, 1385, K));
  }

  // ---- 1: the volume corner, twice the size, dragged past its last tick ----
  const Q = 2.2;
  function volume(t) {
    const drag = land(t, at.break, 0.62), snap = land(t, at.break, 0.1), value = Math.round(lerp(80, 100, drag));
    rulers(K, { topLeft: false });
    faded(0.45, () => {
      rings(880, 540, 0.75, load(t));
      UI.legend(820, 650, 0.75, load(t).map((v) => Math.round(v * 100)));
    });
    faded(0.75, () => {
      song(300, 1130, K, t);
      UI.transport(540, 1375, K);
    });
    UI.arm(0, 0, 0, 1, Q, { first: 55, majors: 3, lit: true });
    UI.arm(0, 0, 1, 0, Q, { first: 64, majors: 3, lit: true });
    // The end of the scale: in place until the value reaches it, then snapped off.
    [[0, 620, 46], [1, 662, 26], [2, 705, 26], [3, 747, 26], [4, 790, 46]].forEach(([i, x, len]) => {
      const fall = [[30, 40, 0.5], [55, 150, 1.2], [-20, 205, -0.8], [70, 260, 0.9], [10, 330, 1.5]][i];
      const major = i === 0 || i === 4;
      moved(x + snap * fall[0], 42 + snap * fall[1], 1, snap * fall[2], () => {
        if (major) rr(-6, -len / 2, 12, len, 6, value > 96 ? C.accent : C.ink);
        else rr(-7, -7, 14, 14, 7, value > 96 ? C.accent : C.ink);
      });
    });
    UI.label(300, 190, 'VOL', String(value), Q);
    const fy = lerp(470, 760, drag);
    UI.finger(130, fy, 1.6, Array.from({ length: 12 }, (_, i) => [130 + i * 2, fy - i * 28 * drag]));
    head('Help me', 960, 128);
    head('*break* it.', 1100, 128);
  }

  // ---- 2: it was the owner's phone on the owner's desk ----
  let desk, front, phoneUI;
  const PH = [[553, 778], [787, 775], [790, 878], [553, 884]];
  const FS = 3.1, FX = 540 - 671 * FS, FY = 1000 - 829 * FS; // photo pixel -> frame pixel, for the sharp phone
  const phoneQuad = () => PH.map(([x, y]) => [x * FS + FX, y * FS + FY]);
  // Paints over the phone's screen in the photo, in photo pixels, a little past its corners.
  function blank() {
    ctx.beginPath();
    [[551, 776], [789, 773], [792, 880], [551, 886]].forEach(([x, y], i) => ctx[i ? 'lineTo' : 'moveTo'](x, y));
    ctx.fillStyle = '#121317';
    ctx.fill();
  }
  function buildDesk(photo) {
    // Behind: the monitor and part of the laptop, soft. The laptop's screen carries album art, so it sleeps.
    desk = layer(W, H, () => {
      ctx.fillStyle = '#07080b';
      ctx.fillRect(0, 0, W, H);
      const s = 1.65, x0 = 545, y0 = -20;
      ctx.save();
      ctx.scale(s, s);
      ctx.translate(-x0, -y0);
      ctx.filter = 'blur(5px) brightness(1.3)';
      ctx.drawImage(photo, 0, 0);
      ctx.filter = 'blur(2px)';
      ctx.beginPath();
      [[1064, 366], [1576, 357], [1541, 636], [1055, 614]].forEach(([x, y], i) => ctx[i ? 'lineTo' : 'moveTo'](x, y));
      ctx.fillStyle = 'rgb(16,24,38)';
      ctx.fill();
      blank();
      ctx.restore();
      const g = ctx.createLinearGradient(0, 1150, 0, 1600);
      g.addColorStop(0, 'rgba(7,8,11,0)');
      g.addColorStop(1, 'rgba(7,8,11,1)');
      ctx.fillStyle = g;
      ctx.fillRect(0, 1150, W, H);
    });
    // In front: the phone and the keyboard under it, sharp, their edges feathered into the soft desk.
    front = layer(W, H, () => {
      ctx.save();
      ctx.translate(FX, FY);
      ctx.scale(FS, FS);
      ctx.filter = 'brightness(1.3)';
      ctx.drawImage(photo, 0, 0);
      ctx.filter = 'none';
      blank();
      ctx.restore();
      ctx.globalCompositeOperation = 'destination-in';
      const g = ctx.createLinearGradient(0, 0, 0, H);
      for (const [y, a] of [[0, 0], [690, 0], [840, 1], [1370, 1], [1520, 0], [H, 0]]) g.addColorStop(y / H, `rgba(0,0,0,${a})`);
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, W, H);
    });
    phoneUI = document.createElement('canvas');
    phoneUI.width = 1600;
    phoneUI.height = 720;
  }
  // Draws `img` into the quadrilateral q (top left, top right, bottom right, bottom left) as a mesh of affine triangles.
  function warp(img, q) {
    const n = 10;
    const P = (u, v) => [0, 1].map((i) => lerp(lerp(q[0][i], q[1][i], u), lerp(q[3][i], q[2][i], u), v));
    const tri = (src, dst) => {
      const [[x0, y0], [x1, y1], [x2, y2]] = src, [[u0, v0], [u1, v1], [u2, v2]] = dst;
      const det = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
      const a = ((u1 - u0) * (y2 - y0) - (u2 - u0) * (y1 - y0)) / det, c = ((u2 - u0) * (x1 - x0) - (u1 - u0) * (x2 - x0)) / det;
      const b = ((v1 - v0) * (y2 - y0) - (v2 - v0) * (y1 - y0)) / det, d = ((v2 - v0) * (x1 - x0) - (v1 - v0) * (x2 - x0)) / det;
      const mx = (u0 + u1 + u2) / 3, my = (v0 + v1 + v2) / 3;
      ctx.save();
      ctx.beginPath();
      dst.forEach(([u, v], i) => ctx[i ? 'lineTo' : 'moveTo'](u + Math.sign(u - mx) * 0.7, v + Math.sign(v - my) * 0.7));
      ctx.clip();
      ctx.transform(a, b, c, d, u0 - a * x0 - c * y0, v0 - b * x0 - d * y0);
      ctx.drawImage(img, 0, 0);
      ctx.restore();
    };
    for (let i = 0; i < n; i++)
      for (let j = 0; j < n; j++) {
        const p = [[i / n, j / n], [(i + 1) / n, j / n], [(i + 1) / n, (j + 1) / n], [i / n, (j + 1) / n]];
        for (const t of [[p[0], p[1], p[2]], [p[0], p[2], p[3]]]) tri(t.map(([u, v]) => [u * 1600, v * 720]), t.map(([u, v]) => P(u, v)));
      }
  }
  const deskVol = (t) => Math.round(lerp(35, 70, land(t, at.turn, 0.8)));
  function onDesk(t) {
    const main = ctx;
    use(phoneUI.getContext('2d'));
    UI.sideways({ vol: deskVol(t), mm: clockMinutes(t), sec: songSecond(t), down: netSpeed(t), ring: load(t) });
    use(main);
    ctx.drawImage(desk, 0, 0);
    ctx.drawImage(front, 0, 0);
    warp(phoneUI, phoneQuad());
    const g = ctx.createLinearGradient(0, 0, 0, 720);
    g.addColorStop(0, 'rgba(7,8,11,0.85)');
    g.addColorStop(1, 'rgba(7,8,11,0)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, W, 720);
    head('A complete', 400, 128, land(t, at.deck + 0.55, 0.3));
    head('control *deck*', 545, 128, land(t, at.deck + 0.95, 0.3));
  }

  // ---- 3: TESTERS WANTED on the live surface ----
  function testersType(t, m) {
    const k = land(t, at.testers, 0.3);
    faded(k * (1 - m), () => {
      moved(0, (1 - k) * 160 - m * 420, 1, 0, () => {
        head('TESTERS', 800, 190);
        head('WANTED', 1000, 190);
      });
    });
  }
  function testers(t) {
    const lit = land(t, at.testers, 0.08);
    rulers(K, { armed: lit });
    support(t, { bar: 0.45, clock: 0.45, ring: 0.45 * (1 - land(t, at.testers, 0.3)), net: 0.45 * (1 - land(t, at.testers, 0.3)), card: 0.45, keys: 0.45 });
    testersType(t, 0);
  }

  // ---- 4: the Devices ruler; then it zooms until Mac and Linux fill the width ----
  const DEV = { win: 290, mac: 570, linux: 830 };
  const devZoom = (t) => land(t, at.most, 0.5);
  const devX = (t, x) => lerp(x, 540 + (x - 700) * 1.5, devZoom(t));
  const devNeedle = (t) => {
    let x = DEV.win;
    x = lerp(x, DEV.mac, land(t, at.mac, 0.3));
    x = lerp(x, DEV.linux, land(t, at.linux, 0.3));
    return lerp(x, 540, devZoom(t));
  };
  function devices(t) {
    const up = land(t, at.win, 0.45), z = devZoom(t), rise = (1 - up) * 520;
    rulers(K);
    support(t, { bar: 0.45, clock: 0.45, ring: 0.45 * (1 - land(t, at.most, 0.4)) * up });
    testersType(t, ease(seg(t, at.mac - 0.45, at.mac)));
    moved(0, rise, 1, 0, () => {
      for (let i = -40; i <= 70; i++) {
        const x = devX(t, 200 + i * 34);
        if (x < -20 || x > W + 20) continue;
        const major = i % 5 === 0;
        faded(major ? 0.85 : 0.45, () => rr(x - (major ? 4 : 5), major ? 1180 : 1198, major ? 8 : 10, major ? 62 : 10, 5, C.ink));
      }
      const size = lerp(46, 112, z);
      for (const [name, x, on] of [['WINDOWS', DEV.win, at.win], ['MAC', DEV.mac, at.mac], ['LINUX', DEV.linux, at.linux]]) {
        ctx.letterSpacing = `${size * 0.04}px`;
        faded(name === 'WINDOWS' ? 1 - z * 2 : 1, () => UI.text(name, devX(t, x), 1140, size, t >= on && (z < 0.5 || name !== 'WINDOWS') ? C.ink : C.dim));
        ctx.letterSpacing = '0px';
      }
      faded(z, () => {
        for (const x of [DEV.mac, DEV.linux]) UI.text('in testing', devX(t, x), 1310, 52, C.accent, 'Lato', 700);
      });

    });
    head('Mac + Linux', 540, 120, land(t, at.most, 0.3));
    head('*most.*', 685, 120, land(t, at.most, 0.3));
  }

  // ---- 5: twenty minutes, on the rings ----
  const sweep = (t) => load(t).map((v) => lerp(v, 0.999, land(t, at.twenty, 0.9)));
  const RING = [540, 860];
  function minutes(t) {
    rulers(K);
    support(t, { bar: 0.45, clock: 0.45 });
    const k = land(t, at.twenty, 0.9), snap = land(t, at.snap, 0.3);
    rings(RING[0], RING[1], 4, sweep(t));
    // One tick of the outer ring snaps off on "break it".
    if (snap > 0) {
      const a0 = -0.75, a1 = -0.5, r = 368;
      ctx.lineWidth = 50;
      ctx.lineCap = 'butt';
      ctx.strokeStyle = '#1b1c22';
      ctx.beginPath();
      ctx.arc(...RING, r, a0, a1);
      ctx.stroke();
      moved(RING[0] + Math.cos((a0 + a1) / 2) * r + snap * 95, RING[1] + Math.sin((a0 + a1) / 2) * r - snap * 85, 1, (a0 + a1) / 2 + Math.PI / 2 + snap * 0.9, () => rr(-40, -22, 80, 44, 10, C.cpu));
    }
    UI.text(String(Math.round(20 * k)), RING[0], RING[1] + 84, 240);
    head('*minutes*', 1330, 110, seg(t, at.twenty - 0.5, at.twenty - 0.2));
  }

  // ---- 6: a real part misbehaves under each word ----
  const slowX = (t) => lerp(170, 560, ease(seg(t, at.slow - 1.0, at.slow + 0.55)));
  const UGLY = { x: 556, y: 1275, k: 1.2, rot: -0.12 };
  function complaints(t, carry = false) {
    rulers(K);
    const f = land(t, at.failed, 0.22);
    for (const [n, d] of [['back', -188], ['previous', -98], ['next', 98], ['forward', 188]]) UI.button(540 + d * 1.5, 555, 1.5, n);
    moved(540 + f * 40, 555 + f * 66, 1, f * 0.3, () => UI.button(0, 0, 1.5, 'play', true));
    for (let i = 0; i <= 24; i++) {
      const major = i % 5 === 0;
      faded(major ? 0.85 : 0.45, () => rr(132 + i * 34 - (major ? 4 : 5), major ? 880 : 903, major ? 8 : 10, major ? 56 : 10, 5, C.ink));
    }
    const finger = lerp(250, 860, land(t, at.slow, 0.45));
    UI.finger(finger, 910, 1.1, Array.from({ length: 10 }, (_, i) => [finger - i * 30 * land(t, at.slow, 0.45), 910]));
    head('Failed?', 400, 122, land(t, at.failed, 0.25));
    head('Slow?', 810, 122, land(t, at.slow, 0.25));
    head('Ugly?', 1085, 122, land(t, at.ugly, 0.2));
    if (!carry) {
      const u = land(t, at.ugly, 0.16);
      moved(UGLY.x, lerp(1270, UGLY.y, u), 1, UGLY.rot * u, () => song(-222 * UGLY.k, -80 * UGLY.k, UGLY.k, t, { title: u > 0.5 ? 'Morning Loop (long edit)' : 'Morning Loop', w: lerp(444, 400, u) }));
    }
  }

  // ---- 7: the card becomes the release note ----
  const NOTE = { k: 1.71, x: 160, y: 760 };
  function cursorAt() {
    ctx.font = `400 ${27 * NOTE.k}px Outfit`;
    return [NOTE.x + 161 * NOTE.k + ctx.measureText('Thanks to').width + 16, NOTE.y + 101 * NOTE.k];
  }
  function credited(t) {
    const m = land(t, at.note, 0.5);
    faded(1 - m, () => complaints(t, true));
    faded(m, () => {
      rulers(K);
      support(t, { bar: 0.45 });
      UI.transport(540, 1210, 1.3);
    });
    const k = lerp(UGLY.k, NOTE.k, m), cx = lerp(UGLY.x, 540, m), cy = lerp(UGLY.y, NOTE.y + 80 * NOTE.k, m);
    moved(cx, cy, 1, UGLY.rot * (1 - m), () => UI.card(-222 * k, -80 * k, k, m > 0.5 ? { title: 'Release notes', sub: 'Thanks to' } : { title: 'Morning Loop (long edit)', w: lerp(400, 444, m) }));
    head('Testers are', 420, 122, land(t, at.note, 0.3));
    head('*credited.*', 565, 122, land(t, at.note, 0.3));
  }

  // ---- 8: the address ----
  function address(t) {
    rulers(K);
    support(t, { bar: 0.45, keys: 0.45 });
    EP.mark(ctx, 540 - 130, 500, 260, true);
    head('get*edgepad*.com', 960, 90);
    UI.text('Free and open source', 540, 1085, 52, C.dim, 'Lato', 700);
  }

  // ---- the hero needle: where it is in each scene: [x, y, angle, length, width] ----
  const corner = (k) => [34 * k, 33 * k, Math.PI / 4, 43 * k, 9 * k];
  function needlePose(i, t) {
    if (i === 0) return corner(Q);
    if (i === 1) {
      const q = phoneQuad(), s = (q[1][0] - q[0][0]) / 1600;
      return [q[0][0] + 34 * s, q[0][1] + 33 * s, Math.PI / 4, 43 * s, 11 * s];
    }
    if (i === 2) return corner(K);
    if (i === 3) return [devNeedle(t), 1211 + (1 - land(t, at.win, 0.45)) * 520, Math.PI / 2, lerp(130, 190, devZoom(t)), 18];
    if (i === 4) {
      const a = -Math.PI / 2 + sweep(t)[0] * Math.PI * 2;
      return [RING[0] + Math.cos(a) * 368, RING[1] + Math.sin(a) * 368, a, 110, 18];
    }
    if (i === 5) return [slowX(t), 910, Math.PI / 2, 128, 18];
    if (i === 6) {
      const to = cursorAt(), k = land(t, at.note - 0.3, 0.25);
      return [lerp(slowX(t), to[0], k), lerp(910, to[1], k), Math.PI / 2, lerp(128, 52, k), lerp(18, 8, k)];
    }
    return corner(K);
  }
  function needle([x, y, a, len, w]) {
    const dx = (Math.cos(a) * len) / 2, dy = (Math.sin(a) * len) / 2;
    ctx.save();
    ctx.lineCap = 'round';
    for (const [color, width] of [['rgba(77,163,255,0.24)', w * 2.3], [C.accent, w]]) {
      ctx.strokeStyle = color;
      ctx.lineWidth = width;
      ctx.beginPath();
      ctx.moveTo(x - dx, y - dy);
      ctx.lineTo(x + dx, y + dy);
      ctx.stroke();
    }
    ctx.restore();
  }

  // ---- scenes and the moves between them ----
  const SCENES = [volume, onDesk, testers, devices, minutes, complaints, credited, address];
  // [scene starts being it, the move into it ends, how long the move takes, the move]
  const MOVES = [
    null,
    [at.deck, 0.6, 'desk'],
    [at.testers - 0.3, 0.45, 'dive'],
    [at.testers + 0.55, 0, 'cut'],
    [at.twenty - 0.42, 0.45, 'left'],
    [at.failed - 0.45, 0.45, 'up'],
    [at.note - 0.5, 0, 'cut'],
    [at.url, 0.6, 'out'],
  ];
  const starts = MOVES.map((m) => (m ? m[0] - m[1] : 0));
  const LOOP = 0.6;

  function frame(i, t, dx = 0, dy = 0, s = 1, a = 1, pivot = [540, 960], held = false) {
    // One slow push while the scene holds, gone again before the next move.
    const from = i ? MOVES[i][0] : 0, to = i + 1 < starts.length ? starts[i + 1] : END - LOOP;
    const push = i === 0 ? 1 + 0.025 * seg(t, at.break, to) : i === 7 ? 1 + 0.025 * seg(t, from, to) : 1 + 0.03 * seg(t, from, to);
    faded(a, () => {
      ctx.translate(pivot[0] + dx, pivot[1] + dy);
      ctx.scale(s * push, s * push);
      ctx.translate(-pivot[0], -pivot[1]);
      SCENES[i](t);
      if (held) needle(needlePose(i, t));
    });
  }
  function ground(dx = 0, dy = 0) {
    ctx.save();
    ctx.translate(((dx % (56 * K)) - 56 * K * 2), (dy % (56 * K)) - 56 * K * 2);
    UI.ground(W + 56 * K * 4, H + 56 * K * 4, K);
    ctx.restore();
  }
  function scene(t) {
    let i = 0;
    while (i + 1 < starts.length && t >= starts[i + 1]) i++;
    const move = MOVES[i], k = move && move[1] ? Math.pow(clamp((t - starts[i]) / move[1]), 2) : 1;
    if (k >= 1) {
      ground();
      // A scene that starts on the same picture (a cut) still carries the needle over.
      const c = i ? ease(seg(t, starts[i], starts[i] + 0.45)) : 1;
      if (c >= 1) return frame(i, t, 0, 0, 1, 1, [540, 960], true);
      frame(i, t);
      return carried(i, t, c);
    }
    const type = move[2], e = ease((t - starts[i]) / move[1]);
    if (type === 'left' || type === 'up') {
      const dx = type === 'left' ? -W * e : 0, dy = type === 'up' ? -H * e : 0;
      ground(dx, dy);
      frame(i - 1, t, dx, dy);
      frame(i, t, type === 'left' ? W + dx : 0, type === 'up' ? H + dy : 0);
    } else if (type === 'desk') {
      // The surface shrinks into the phone, and the desk is there around it.
      ground();
      frame(i, t, 0, 0, lerp(1.35, 1, e), seg(e, 0.3, 0.9), [540, 1000]);
      frame(i - 1, t, 0, 40 * e, lerp(1, 0.34, e), 1 - seg(e, 0.1, 0.55), [540, 1000]);
    } else if (type === 'dive') {
      // Into the phone, and out as the surface itself.
      ground();
      frame(i - 1, t, 0, 0, lerp(1, 2.6, e), 1 - seg(e, 0.1, 0.55), [540, 1000]);
      frame(i, t, 0, 0, lerp(0.8, 1, e), seg(e, 0.45, 1));
    } else {
      ground();
      frame(i - 1, t, 0, 0, lerp(1, 0.7, e), 1 - seg(e, 0, 0.45));
      frame(i, t, 0, 0, lerp(1.3, 1, e), seg(e, 0.4, 1));
    }
    carried(i, t, e);
  }
  function carried(i, t, e) {
    const from = needlePose(i - 1, t), to = needlePose(i, t);
    needle(from.map((v, n) => lerp(v, to[n], i === 3 && n === 0 ? e ** 4 : e)));
  }

  // ---- captions: one to three words, broken after punctuation; dropped when a headline already says them ----
  const CAPS = [];
  for (const l of T.lines) {
    let group = [];
    l.words.forEach((w, i) => {
      group.push(w);
      if (group.length === 3 || /[.,?!:]$/.test(w[0]) || i === l.words.length - 1) {
        CAPS.push([group[0][1], group[group.length - 1][2], group.map((x) => x[0]).join(' ').replace(/[.,:]$/, '')]);
        group = [];
      }
    });
  }
  const said = (s) => s.toLowerCase().replace(/twenty/g, '20').replace(/[^a-z0-9]+/g, ' ').trim();
  function caption(t) {
    const c = CAPS.find(([a, b]) => t >= a - 0.05 && t < b + 0.12);
    if (!c || ` ${said(shown.join(' '))} `.includes(` ${said(c[2])} `)) return;
    ctx.save();
    ctx.font = '700 46px Lato';
    const w = ctx.measureText(c[2]).width + 66;
    ctx.shadowColor = 'rgba(0,0,0,0.6)';
    ctx.shadowBlur = 28;
    rr(540 - w / 2, 1500 - 40, w, 80, 40, '#2B2D33');
    ctx.restore();
    UI.text(c[2], 540, 1516, 46, C.ink, 'Lato', 700);
  }

  function draw(t) {
    shown = [];
    ctx.save();
    ctx.clearRect(0, 0, W, H);
    // The loop: the last moments travel back to the first frame, which the last frame then is.
    const back = ease(seg(t, END - LOOP, END - 0.08));
    if (back >= 1) scene(0);
    else {
      scene(t);
      if (back > 0) {
        faded(seg(back, 0, 0.5), () => ground());
        const first = layer(W, H, () => scene(0));
        faded(seg(back, 0.5, 1), () => ctx.drawImage(first, 0, 0));
      }
    }
    ctx.restore();
    if (back < 0.5) caption(t);
  }

  // ---- the post images ----
  const POSTS = {
    post45: { w: 1080, h: 1350, x: 540, width: 776, lines: [210, 350], size: 125, sub: [465, 525, 590], ui: [30, 760, 0.6375] },
    post169: { w: 1600, h: 900, x: 340, width: 600, lines: [260, 375], size: 110, sub: [490, 545, 615], ui: [670, 240, 0.5625] },
  };
  function post(name) {
    const p = POSTS[name];
    UI.ground(p.w, p.h, K);
    for (const [ox, oy, sx, sy] of [[0, 0, 1, 1], [p.w, 0, -1, 1], [0, p.h, 1, -1], [p.w, p.h, -1, -1]]) {
      UI.arm(ox, oy, sx, 0, K, { first: 88, majors: 2 });
      UI.arm(ox, oy, 0, sy, K, { first: 88, majors: 2 });
      UI.needle(ox, oy, sx, sy, K);
    }
    head('Help me', p.lines[0], p.size, 1, p.x, p.width);
    head('*break* Edgepad.', p.lines[1], p.size, 1, p.x, p.width);
    UI.text('A complete control deck for your laptop.', p.x, p.sub[0], name === 'post45' ? 40 : 30, C.ink, 'Lato', 700);
    UI.text('Testers wanted. Mac and Linux most.', p.x, p.sub[1], name === 'post45' ? 42 : 32, C.ink, 'Lato', 900);
    UI.text('getedgepad.com', p.x, p.sub[2], name === 'post45' ? 40 : 32, C.dim, 'Lato', 700);
    const ui = layer(1600, 720, () => UI.sideways({ vol: 68 }));
    const [x, y, s] = p.ui;
    ctx.save();
    ctx.shadowColor = 'rgba(0,0,0,0.75)';
    ctx.shadowBlur = 60;
    ctx.shadowOffsetY = 24;
    rr(x - 16, y - 16, 1600 * s + 32, 720 * s + 32, 46, '#07080a');
    ctx.restore();
    ctx.save();
    ctx.beginPath();
    ctx.roundRect(x, y, 1600 * s, 720 * s, 32);
    ctx.clip();
    ctx.drawImage(ui, x, y, 1600 * s, 720 * s);
    ctx.restore();
  }

  window.FILM = {
    duration: END,
    async load(canvas) {
      await Promise.all(['400 40px Lato', '700 40px Lato', '900 40px Lato', '400 40px Outfit', '600 40px Outfit', "400 40px 'JetBrains Mono'", "700 40px 'JetBrains Mono'", "800 40px 'JetBrains Mono'"].map((s) => document.fonts.load(s)));
      const photo = new Image();
      photo.src = '../../../site/public/setup-desk.jpg';
      await photo.decode();
      use(canvas.getContext('2d'));
      buildDesk(photo);
    },
    // Returns the size of what was drawn.
    still(canvas, what) {
      const p = POSTS[what], [w, h] = p ? [p.w, p.h] : what === 'surface' ? [1600, 720] : [W, H];
      canvas.width = w;
      canvas.height = h;
      shown = [];
      if (p) post(what);
      else if (what === 'surface') UI.sideways();
      else draw(Number(what));
    },
    draw,
  };
})();
