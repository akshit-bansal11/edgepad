// Reel A: one phone, one laptop, one block of text. Every frame is a function of the time t; a still is a frame of the film.
// The phone's screen is the app's own drawing (assets/video/ui). Words are timed by audio/a-timing.js, touches by audio/a2-cues.js.
(() => {
  // ---- tokens ----
  const W = 1080, H = 1920;
  const COLOR = {
    ground: '#F2F3F5', bloom: '#E4E7EC', ink: '#111318', muted: '#5A606B', accent: '#005FC4', hair: 'rgba(17,19,24,0.14)',
    sheet: '#FFFFFF', shadow: 'rgba(17,19,24,0.18)', body: '#0E0F12', key: '#2E3036', lens: '#1B2434',
    darkInk: '#F2F3F5', rim: '#5A606B', darkAccent: '#4DA3FF', pill: '#2B2D33', disc: 'rgba(0,0,0,0.55)',
  };
  const SIZE = { head: 104, item: 100, large: 72, lead: 56, second: 48, small: 40 };
  const LINE = 1.08;
  const DUR = { in: 0.28, out: 0.12, drift: 0.02 };
  const X = 152, RIGHT = 928, TEXT_TOP = 226;
  // big: under a two-line headline; mid: under three lines; end: back under the address on the dark ground.
  const POSE = { big: { x: 540, y: 1048, s: 1.285 }, mid: { x: 540, y: 1110, s: 960 / 868 }, front: { x: 801, y: 1344, s: 0.6 }, end: { x: 540, y: 1130, s: 900 / 868 }, peek: { x: 540, y: 1770, s: 960 / 868 }, full: { x: 540, y: 960, s: 3 } };
  const LAPTOP = { x: 196, y: 644, w: 640, h: 400 };
  const GROW = [21.8, 22.15];
  const RETURN = [22.8, 23.5];

  const { clamp, lerp, rgba } = EP;
  const seg = (t, a, b) => clamp((t - a) / (b - a));
  const ease = EP.easeInOut, out = EP.easeOut;
  const T = window.TIMING, C = window.CUES, END = T.duration;
  // The start of the nth spoken word of line `l` (1-based) that begins with `w`.
  const said = (l, w, n = 1) => T.lines[l - 1].words.filter((x) => x[0].toLowerCase().replace(/[^a-z0-9]/g, '').startsWith(w))[n - 1][1];

  // ---- where the phone is: [from, to, pose] ----
  const MOVES = [[2.3, 3.1, POSE.front], [5.8, 6.5, POSE.big], [6.7, 7.4, POSE.peek], [11.95, 12.7, POSE.big], [14.25, 15.0, POSE.peek], [19.9, 20.65, POSE.mid], [...GROW, POSE.full]];
  function pose(t) {
    let p = POSE.big, held = 0, drift = null;
    for (const [a, b, to] of MOVES) {
      if (t < a) { drift ??= seg(t, held, a); break; }
      const k = ease(seg(t, a, b));
      p = { x: lerp(p.x, to.x, k), y: lerp(p.y, to.y, k), s: lerp(p.s, to.s, k) };
      if (t < b) { drift = 1 - k; break; }
      held = b;
    }
    return { ...p, s: p.s * (1 + DUR.drift * (drift ?? seg(t, held, END))) };
  }

  // ---- what the app shows ----
  const per = new EP.Perimeter(390, 844, 44);
  const P = [0, 0, 0, 0];
  const VOL = { from: 40, to: 68, dp: 1 / (0.25 * 1.4) };
  const volume = (t) => lerp(VOL.from, VOL.to, ease(seg(t, ...C.volume)));
  const volFinger = (t) => {
    const a = seg(t, C.volume[0] - 0.15, C.volume[0]) * (1 - seg(t, C.volume[1], C.volume[1] + 0.15));
    if (a <= 0) return null;
    // Up the left edge into the corner, one dp inside the screen with its rim, short of the label and number.
    per.point(per.cornerMid[0] + (volume(t) - VOL.to) * VOL.dp - 20, P);
    return { x: P[0] + P[2] * 21, y: P[1] + P[3] * 21, a };
  };
  const dragFinger = (t) => EP.path(t, C.drag, true);
  const playFinger = (t) => EP.path(t, [[C.play - 0.08, 195, 760], [C.play + 0.1, 195, 760]]);
  const played = (t) => Math.max(0, t - C.play);
  const clock = (s) => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, '0')}`;
  const LENGTH = 40, START = 12;
  function surface(t, pal) {
    const vol = volume(t), sec = START + Math.min(played(t), LENGTH - START);
    const S = {
      pal, radius: 44, fingers: [], trail: [],
      dials: {
        VOL: { ruler: EP.levelToRuler(vol), text: String(Math.round(vol)), armed: t >= C.volume[0] && t <= C.volume[1] },
        BRI: { ruler: EP.levelToRuler(72), text: '72' },
        ZOOM: { ruler: 0, text: '0' },
        SCRUB: { ruler: EP.levelToRuler((sec / LENGTH) * 100), text: clock(sec) },
      },
      media: { a: 1, playing: t >= C.play, app: 'YouTube', title: 'Morning hills', sub: 'YouTube', press: Math.sin(Math.PI * seg(t, C.play, C.play + 0.3)) },
    };
    for (const path of [volFinger, dragFinger, playFinger]) {
      const f = path(t);
      if (!f) continue;
      S.fingers.push(f);
      if (path !== playFinger) S.trail = EP.trailOf((tt) => path(tt) || f, t);
    }
    return S;
  }
  // The surface, then the Controls popup opening from its button, then the Presenter screen its tile opens, then the surface again.
  // Between two screens the old one fades to the empty grid before the new one arrives, so they never overlap.
  function screen(ctx, t, pal) {
    const shut = C.tile + 0.1, opened = C.tile + 0.17, leave = 14.55, gone = 14.7;
    const faded = (a, paint) => {
      if (a <= 0) return;
      ctx.save();
      ctx.globalAlpha *= a;
      paint();
      ctx.restore();
    };
    const pad = () => EP.drawSurface(ctx, 390, 844, surface(t, pal));
    const popup = () => {
      const lt = EP.warp(t, [[C.controls - 0.2, -0.2], [C.controls, 0.18], [C.controls + 0.37, 0.6], [C.tile, 2.2], [shut, 2.35]]);
      EP.screens.controls(ctx, 390, 844, pal, lt, { under: surface(t, pal), press: 'Presenter' });
    };
    const presenter = () => EP.screens.presenter(ctx, 390, 844, pal, 0, {});
    if (t < C.controls - 0.2 || t >= gone + 0.15) return pad();
    if (t < shut) return popup();
    EP.drawBackdrop(ctx, 390, 844, pal);
    if (t < opened) faded(1 - seg(t, shut, opened), popup);
    else if (t < leave) faded(seg(t, opened, opened + 0.08), presenter);
    else if (t < gone) faded(1 - seg(t, leave, gone), presenter);
    else faded(seg(t, gone, gone + 0.15), pad);
  }

  // ---- the phone: a 390 x 844 dp screen, 12 dp of bezel, corners concentric with the screen's ----
  function phone(ctx, t, p, bare = 0, rim = false) {
    const pal = EP.palette(0);
    ctx.save();
    ctx.translate(p.x, p.y);
    ctx.scale(p.s, p.s);
    ctx.translate(-207, -434);
    EP.fillRR(ctx, 411, 200, 6, 70, 3, COLOR.key);
    EP.fillRR(ctx, 411, 296, 6, 118, 3, COLOR.key);
    ctx.save();
    ctx.shadowColor = COLOR.shadow;
    ctx.shadowBlur = 60;
    ctx.shadowOffsetY = 24;
    EP.fillRR(ctx, 0, 0, 414, 868, 56, COLOR.body);
    ctx.restore();
    if (rim) {
      EP.rr(ctx, 1, 1, 412, 866, 55);
      ctx.lineWidth = 2;
      ctx.strokeStyle = COLOR.rim;
      ctx.stroke();
    }
    ctx.translate(12, 12);
    EP.rr(ctx, 0, 0, 390, 844, 44);
    ctx.clip();
    screen(ctx, t, pal);
    if (bare < 1) {
      ctx.fillStyle = COLOR.body;
      ctx.beginPath();
      ctx.arc(195, 11, 6, 0, Math.PI * 2);
      ctx.fill();
      ctx.fillStyle = COLOR.lens;
      ctx.beginPath();
      ctx.arc(195, 11, 2.5, 0, Math.PI * 2);
      ctx.fill();
    }
    // The carry into the ending: the controls fade and only the app's grid ground is left.
    ctx.globalAlpha *= bare;
    if (bare > 0) EP.drawBackdrop(ctx, 390, 844, pal);
    ctx.restore();
  }

  // ---- the laptop: its pointer makes the finger's path at the same instant ----
  function laptop(ctx, t, r, o = {}) {
    const [t0, x0, y0] = C.drag[0];
    const f = EP.path(clamp(t, t0, C.drag[C.drag.length - 1][0]), C.drag, true) || { x: x0, y: y0 };
    const last = C.drag[C.drag.length - 1];
    const at = t >= last[0] ? { x: last[1], y: last[2] } : f;
    const pointer = o.pointer === false ? null : { x: (360 + (at.x - x0) * 2.6) / 1280, y: (500 + (at.y - y0) * 2.6) / 800 };
    EP.laptop(ctx, r.x, r.y, r.w, r.h, (c, w, h) => {
      EP.laptopScreen(c, w, h, t, 'video', { pos: (START + played(t)) / LENGTH, playing: t >= C.play, pointer });
      if (t < C.play) {
        c.fillStyle = COLOR.disc;
        c.beginPath();
        c.arc(w / 2, h / 2, w * 0.07, 0, Math.PI * 2);
        c.fill();
        EP.icon(c, 'play', w / 2 + w * 0.006, h / 2, w * 0.07, COLOR.darkInk, 1, true);
      }
    }, { glow: 'rgba(0,0,0,0)' });
  }

  // ---- text ----
  // One line, *one accent part*, left aligned; shrunk only if it would leave the safe area.
  function line(ctx, s, x, y, size, color, accent = COLOR.accent, a = 1, width = RIGHT - X) {
    if (a <= 0) return;
    const plain = s.replaceAll('*', '');
    const fit = Math.min(1, width / EP.measure(ctx, plain, size, 'Black'));
    let px = x;
    s.split('*').forEach((part, i) => {
      EP.text(ctx, part, px, y, { size: size * fit, w: 'Black', color: i % 2 ? accent : color, a });
      px += EP.measure(ctx, part, size * fit, 'Black');
    });
  }
  // Phrases on the voice's words. Each: [out by, lines]; a line is [appears, text, size, turns muted at, space above].
  const PHRASES = [
    [said(2, 'edgepad'), [[-1, 'Help me *break*', SIZE.head], [-1, 'my app.', SIZE.head]]],
    [said(2, 'for'), [[said(2, 'edgepad'), 'Edgepad is a', SIZE.head], [said(2, 'complete'), 'complete', SIZE.head], [said(2, 'control'), 'control deck', SIZE.head]]],
    [said(3, 'and'), [[said(2, 'for'), 'for your', SIZE.head], [said(2, 'laptop'), 'laptop,', SIZE.head], [said(2, 'on'), 'on your Android phone.', SIZE.second]]],
    [said(4, 'windows'), [[said(3, 'and'), 'And it needs', SIZE.head], [said(3, 'testers'), '*testers.*', SIZE.head]]],
    [said(4, 'mac', 2), [[said(4, 'windows'), 'Windows, Mac', SIZE.head], [said(4, 'or'), 'or Linux.', SIZE.head]]],
    [said(5, 'give'), [[said(4, 'mac', 2), 'Mac and Linux', SIZE.head], [said(4, 'most'), 'most.', SIZE.head], [said(4, 'because'), 'because they’re still in testing.', SIZE.second]]],
    [said(5, 'and'), [[said(5, 'give'), 'Give it 20', SIZE.head], [said(5, 'minutes'), 'minutes,', SIZE.head]]],
    [said(6, 'then'), [[said(5, 'and'), 'and try to', SIZE.head], [said(5, 'break'), 'break it.', SIZE.head]]],
    [said(7, 'testers'), [[said(6, 'then'), 'Then tell me', SIZE.lead], [said(6, 'what'), 'what failed,', SIZE.item, said(6, 'what', 2), 130],
      [said(6, 'what', 2), 'what felt slow,', SIZE.item, said(6, 'and'), 130], [said(6, 'and'), 'and what looked', SIZE.item, undefined, 130], [said(6, 'ugly'), 'ugly.', SIZE.item]]],
    [said(8, 'its'), [[said(7, 'testers'), 'Testers are', SIZE.head], [said(7, 'credited'), 'credited in the', SIZE.head], [said(7, 'release'), 'release notes.', SIZE.head]]],
    [GROW[0] + DUR.out, [[said(8, 'its'), 'It’s free,', SIZE.head], [said(8, 'and'), 'and open', SIZE.head], [said(8, 'and') + 0.14, 'source.', SIZE.head]]],
    [END + 1, [[GROW[0] + 0.12, 'Go on,', SIZE.head], [said(8, 'break'), '*break* it.', SIZE.head]], true],
  ];
  function words(ctx, t) {
    for (const [end, lines, dark] of PHRASES) {
      const leave = seg(t, end - DUR.out, end);
      let y = TEXT_TOP, before;
      for (const [at, s, size, mute, space] of lines) {
        y += space ?? (before && (before === SIZE.second) !== (size === SIZE.second) ? 18 : 0);
        before = size;
        const k = at < 0 ? 1 : out(seg(t, at, at + DUR.in)), a = k * (1 - leave);
        const m = mute === undefined ? 0 : seg(t, mute, mute + DUR.in);
        const base = y + size * 0.8 + (1 - k) * 16;
        line(ctx, s, X, base, size, dark ? COLOR.darkInk : COLOR.ink, dark ? COLOR.darkAccent : COLOR.accent, a * (1 - m));
        line(ctx, s, X, base, size, COLOR.muted, COLOR.muted, a * m);
        y += size * LINE;
      }
    }
  }

  // ---- the three rows, the release sheet, the address ----
  const enter = (ctx, t, at, gone, draw) => {
    const k = out(seg(t, at, at + DUR.in)), a = k * (1 - seg(t, gone - DUR.out, gone));
    if (a <= 0) return;
    ctx.save();
    ctx.globalAlpha *= a;
    ctx.translate(0, (1 - k) * 16);
    draw();
    ctx.restore();
  };
  const rule = (ctx, y, x = X, w = RIGHT - X) => {
    ctx.fillStyle = COLOR.hair;
    ctx.fillRect(x, y, w, 2);
  };
  function rows(ctx, t) {
    const gone = said(5, 'give'), muted = seg(t, said(4, 'most'), said(4, 'most') + DUR.in), tag = out(seg(t, said(4, 'still'), said(4, 'still') + DUR.in));
    [['Windows', said(4, 'windows')], ['Mac', said(4, 'mac')], ['Linux', said(4, 'linux')]].forEach(([name, at], i) => {
      const y = 770 + i * 170;
      enter(ctx, t, at, gone, () => {
        rule(ctx, y - 100);
        line(ctx, name, X, y, SIZE.large, COLOR.ink, COLOR.ink, i ? 1 : 1 - muted);
        if (!i) line(ctx, name, X, y, SIZE.large, COLOR.muted, COLOR.muted, muted);
        else EP.text(ctx, 'Still in testing', RIGHT, y, { size: SIZE.small, w: 'Bold', color: COLOR.muted, align: 'right', a: tag });
        rule(ctx, y + 68);
      });
    });
  }
  function sheet(ctx, t) {
    enter(ctx, t, said(7, 'testers'), said(8, 'its'), () => {
      ctx.save();
      ctx.shadowColor = COLOR.shadow;
      ctx.shadowBlur = 48;
      ctx.shadowOffsetY = 16;
      EP.fillRR(ctx, X, 660, RIGHT - X, 460, 32, COLOR.sheet);
      ctx.restore();
      line(ctx, 'Release notes', X + 56, 780, SIZE.large, COLOR.ink);
      rule(ctx, 836, X + 56, RIGHT - X - 112);
      EP.text(ctx, 'Thanks to the testers', X + 56, 930, { size: SIZE.second, w: 'Bold', color: COLOR.ink });
      const [at, step] = C.type, typed = '@you'.slice(0, Math.max(0, Math.floor((t - at) / step) + 1));
      EP.text(ctx, typed, X + 56, 1040, { size: SIZE.second, w: 'Black', color: COLOR.accent });
      ctx.fillStyle = COLOR.accent;
      ctx.fillRect(X + 60 + EP.measure(ctx, typed, SIZE.second, 'Black'), 998, 4, 52);
    });
  }
  const URL_TEXT = 'github.com/akshit-bansal11/edgepad';
  function pill(ctx, t) {
    enter(ctx, t, said(8, 'break') - 0.1, END + 1, () => {
      const w = Math.min(RIGHT - X, EP.measure(ctx, URL_TEXT, SIZE.small, 'Bold') + 72);
      EP.fillRR(ctx, X, 540, w, 96, 48, COLOR.pill);
      EP.textMid(ctx, URL_TEXT, X + w / 2, 588, { size: SIZE.small, w: 'Bold', color: COLOR.darkInk, align: 'center' });
    });
  }

  function ground(ctx, w, h) {
    ctx.fillStyle = COLOR.ground;
    ctx.fillRect(0, 0, w, h);
    for (const [x, y] of [[w * 0.1, h * 0.12], [w * 0.95, h * 0.82]]) {
      const g = ctx.createRadialGradient(x, y, 0, x, y, Math.max(w, h) * 0.5);
      g.addColorStop(0, COLOR.bloom);
      g.addColorStop(1, 'rgba(228,231,236,0)');
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, w, h);
    }
  }

  function draw(ctx, t) {
    ground(ctx, W, H);
    const up = out(seg(t, 2.95, 3.65)), gone = seg(t, 5.55, 5.85), g = lerp(0.85, 1, up);
    if (up > 0 && gone < 1) {
      ctx.save();
      ctx.globalAlpha = up * (1 - gone);
      laptop(ctx, t, { x: LAPTOP.x + (LAPTOP.w * (1 - g)) / 2, y: LAPTOP.y + LAPTOP.h * (1 - g) + 20 * (1 - up), w: LAPTOP.w * g, h: LAPTOP.h * g });
      ctx.restore();
    }
    const bare = seg(ease(seg(t, ...GROW)), 0, 0.35);
    phone(ctx, t, pose(t), bare);
    rows(ctx, t);
    sheet(ctx, t);
    words(ctx, t);
    pill(ctx, t);
    const back = ease(seg(t, ...RETURN));
    if (back > 0) phone(ctx, t, { ...POSE.end, y: lerp(H + 460, POSE.end.y, back), s: POSE.end.s * (1 + DUR.drift * seg(t, RETURN[1], END)) }, 0, true);
  }

  // ---- the post images ----
  const POSTS = {
    post45: { w: 1080, h: 1350, x: 96, head: [200, 312], sub: [410, 470], url: 1286, laptop: { x: 126, y: 580, w: 580, h: 362 }, phone: { x: 852, y: 923, s: 0.68 } },
    post169: { w: 1600, h: 900, x: 96, head: [270, 382], sub: [482, 542], url: 800, laptop: { x: 830, y: 220, w: 480, h: 300 }, phone: { x: 1436, y: 580, s: 0.6 } },
  };
  function post(ctx, p) {
    ground(ctx, p.w, p.h);
    laptop(ctx, C.play + 0.6, p.laptop, { pointer: false });
    phone(ctx, C.play + 0.6, p.phone);
    line(ctx, 'Help me *break*', p.x, p.head[0], SIZE.head, COLOR.ink);
    line(ctx, 'my app.', p.x, p.head[1], SIZE.head, COLOR.ink);
    EP.text(ctx, 'Windows, Mac or Linux.', p.x, p.sub[0], { size: SIZE.second, w: 'Bold', color: COLOR.ink });
    EP.text(ctx, 'Testers wanted.', p.x, p.sub[1], { size: SIZE.second, w: 'Bold', color: COLOR.muted });
    EP.text(ctx, URL_TEXT, p.x, p.url, { size: SIZE.small, w: 'Bold', color: COLOR.ink });
  }

  let main;
  window.FILM = {
    duration: END,
    async load(canvas) {
      await Promise.all(['400 40px Lato', '700 40px Lato', '900 40px Lato'].map((s) => document.fonts.load(s)));
      await EP.loadImages('../../video/brand/');
      main = canvas.getContext('2d');
    },
    // A time in seconds, or the name of a post image.
    still(canvas, what) {
      const p = POSTS[what];
      canvas.width = p ? p.w : W;
      canvas.height = p ? p.h : H;
      if (p) post(main, p);
      else draw(main, Number(what));
    },
    draw: (t) => draw(main, t),
  };
})();
