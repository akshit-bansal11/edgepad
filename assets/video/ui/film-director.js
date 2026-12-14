// The director's tracks and the calls the beats make on them (split out of film.js). film.js passes in the cut and the
// layout values the calls read; the returned D is window.DIRECTOR.
(function () {
  EP.filmDirector = function ({ CUT, CAM, LAPS, F, Track, CamTrack, TiltTrack, forward, CORNER, mediaAt }) {
  const D = {
    // ---- The 5.x additions (4.0 calls keep working). t is film time in seconds; every `o` below may be a plain object or a
    // function (t) => object. Beats read this block; nothing else describes them. ----
    // D.screen(t, key, o, anchors, land, fade = 0.35): as before, `o` may be a function of film time and `fade` is the
    //   cross-fade in seconds (0.12 for the three flashes).
    // D.lap(t, preset | {x, y, w, a}, dur = 0.9): the laptop's screen rect eases to a preset (centre x, y, width w, alpha a,
    //   height w / 1.6) or to the given fields (missing ones stay as they are). Presets (EP.LAPS): off (unseen), room (on its
    //   stand), roomWide, rest, race = raceSplit, split = split169, wide, talk.
    // D.lapScreen(t, kind, o): from t the laptop shows `kind` ('race', 'desktop', 'notes', 'slides', 'video', 'editor',
    //   'browser-pr', 'credits'; EP.laptopScreen) with o, cross-dissolved over 0.4 s from the one before (none for a first
    //   call at t < 0.05). o.tr defaults to D.raceAt(t); o.glint is always D.glint. The laptop is also the TV in the hook.
    // D.room (0 far .. 1 gone, as before) with D.roomFx.tv / .beam (0..1) and .lamp (1 normal .. 0.6 dimmed) Tracks; the
    //   laptop is drawn on the stand while D.room < 1 and eases into the D.lap pose as D.room runs 0.5 .. 1 (alpha too).
    //   D.dolly Track 0..1: the room and laptop scale 1 .. 1.06 about the page centre (roomWide's dolly-in).
    // D.hand Track 0..1: the soft hand behind the phone. D.tilt Track: M-TILT, a true 3D tilt of the whole phone with perspective.
    //   D.tilt.to(t0, t1, v) takes degrees (yaw) or {yaw, pitch}; yaw turns about the phone's vertical axis (positive: right
    //   edge toward the viewer), pitch about its horizontal axis (positive: top edge toward the viewer). At 0 the phone is
    //   drawn flat as usual; tilted, the hand fades out. D.tilt.at(t) is {yaw, pitch}. D.glint Track 0..1: a faint blurred shape on the laptop's screen and the phone's.
    //   D.sleep Track 0..1: the "Sleep when this ends" chip on the phone's media block.
    // D.ident(t0, {x, y, size}, o): EP.ident drawn from t0, centred on (x, y) (default the phone's centre at t0, size
    //   F.end.mark), with EP.ident's o (loop, a) and o.until (film time it fades out over 0.3 s; it holds otherwise).
    // D.handoff(t, corner = 'VOL'): M-HANDOFF for the latest D.ident: from t, 400 ms in-out, the mark shrinks and travels to
    //   the phone's top-left dial (corner 'VOL' | 'BRI' | 'ZOOM' | 'SCRUB' or 0..3), re-read from the camera each frame, and
    //   fades over the phone's own ruler in its last third. The phone must be upright.
    // D.fly(t0, from, to, draw, dur = 0.4): M-FLY. from / to are 'laptop' | 'phone' | {x, y} (page px, read at each frame);
    //   draw(ctx, k) paints the chip centred on the origin, k the eased 0..1 progress. A quadratic arc whose control point is
    //   18% of the distance above the midpoint, scale 1 -> 0.6 -> 1, a shadow deepening at the apex, then a 120 ms land
    //   squash (1.04 -> 1); gone after it.
    // D.line(t0, t1, from = 'phone', to = 'laptop'): a straight line draws on over 0.5 s from t0 between the phone and the
    //   laptop (or {x, y} points), a pulse travelling along it until t1, then it fades over 0.3 s.
    // D.dim(t0, t1, to = 0.4): the headline on screen at t0 fades to `to` over 0.3 s from t0 and back from t1.
    // D.race(t0, scale = 1): race time zero (the green light) at film time t0; D.raceAt(t) = (t - t0) / scale, negative on the
    //   grid. Later calls win from their t0 on; with none, D.raceAt(t) = t.
    // Beat fields: h may be an array ['text', 'text@word', ...]: each later entry replaces the one before at that word of the
    //   line, and the first appears at line start, or on its word when it is 'text@word'; '@word' alone shows nothing until
    //   the next entry. lap: true places the headline for the laptop band (below it in the tall cuts, above it in 16:9).
    cam: new CamTrack(CUT.startCam ? CAM[CUT.startCam] : CAM.off),
    turn: new Track(0),
    theme: new Track(0),
    bg: new Track(0),
    vol: new Track(31),
    bri: new Track(55),
    zoom: new Track(0),
    split: new Track(0),
    extra: new Track(0),
    room: new Track(CUT.still ? 1 : 0), // the hook's dark room: 0 far across it, 1 gone
    roomFx: { tv: new Track(0), beam: new Track(0), lamp: new Track(1) },
    dolly: new Track(0),
    lapT: new Track({ ...LAPS.off }),
    lapScreens: [{ t: -1, kind: 'desktop', o: {} }],
    hand: new Track(0),
    tilt: new TiltTrack({ yaw: 0, pitch: 0 }),
    glint: new Track(0),
    sleep: new Track(0),
    idents: [],
    flies: [],
    lines: [],
    dims: [],
    races: [],
    mediaA: new Track(1),
    mediaY: new Track(0.78),
    screens: [{ t: -1, key: 'surface', land: false, o: {}, anchors: null, fade: 0.35 }],
    armed: [],
    modes: [[-1, 'normal']],
    extraKinds: [[-1, undefined]], // the kinds in the four halves a split adds: [DEVICES, TABS, SIDE, DESK] ...
    scrubOn: [[-1, true]], // whether a scrub dial is on the pad (now playing then shows no time)
    presses: [],
    fingers: [],
    cards: [],
    media: [[-1, { app: 'Video', title: 'Mountain Lake Timelapse', dur: 612, pos: 298, playing: true }]],
    shaping: [],
    scrubOff: new Track(0),
    steps: {}, // stepper dials (ZOOM, DEVICES, ...): kind -> Track of steps taken
    // Seconds added to the playing position by a finger on the scrub dial, between t0 and t1.
    scrub(t0, t1, delta) {
      const m = mediaAt(t0);
      this.scrubOff.to(t0, t1, this.scrubOff.at(t0) + delta);
      this.armed.push([t0 - 0.12, t1 + 0.18, 'SCRUB']);
      this.fingers.push({ dial: 'SCRUB', t0, t1, from: 0, to: (delta / m.dur) * 100, trail: true });
    },
    // One more anchor on the latest screen: film time t shows that screen's own time lt.
    anchor(t, lt) {
      const s = this.screens[this.screens.length - 1];
      s.anchors = forward([...s.anchors, [t, lt]].sort((a, b) => a[0] - b[0]));
    },
    // A camera move to a preset (or a {x,y,s,r}) over dur seconds from t.
    move(t, preset, dur = 0.9) {
      this.cam.to(t, t + dur, typeof preset === 'string' ? CAM[preset] : preset);
    },
    // The phone shows `key` from t. anchors map film time to the screen's own clock, [[t, lt], ...].
    screen(t, key, o = {}, anchors = null, land = false, fade = 0.35) {
      this.screens.push({ t, key, o, anchors: forward(anchors || [[t, 0]]), land, fade });
      this.screens.sort((a, b) => a.t - b.t);
    },
    lap(t, preset, dur = 0.9) {
      this.lapT.to(t, t + dur, typeof preset === 'string' ? LAPS[preset] : { ...this.lapT.at(t), ...preset });
    },
    lapScreen(t, kind, o = {}) {
      this.lapScreens.push({ t, kind, o });
      this.lapScreens.sort((a, b) => a.t - b.t);
    },
    ident(t0, pos = {}, o = {}) {
      const cam = this.cam.at(t0);
      this.idents.push({ t0, x: pos.x ?? cam.x, y: pos.y ?? cam.y, size: pos.size ?? F.end.mark, o, hand: null });
    },
    handoff(t, corner = 'VOL') {
      this.idents[this.idents.length - 1].hand = { t, corner: CORNER[corner] ?? corner };
    },
    fly(t0, from, to, draw, dur = 0.4) {
      this.flies.push({ t0, from, to, draw, dur });
    },
    line(t0, t1, from = 'phone', to = 'laptop') {
      this.lines.push({ t0, t1, from, to });
    },
    dim(t0, t1, to = 0.4) {
      this.dims.push({ t0, t1, to });
    },
    race(t0, scale = 1) {
      this.races.push({ t0, scale });
      this.races.sort((a, b) => a.t0 - b.t0);
    },
    raceAt(t) {
      if (!this.races.length) return t;
      let r = this.races[0];
      for (const e of this.races) if (e.t0 <= t) r = e;
      return (t - r.t0) / r.scale;
    },
    mode(t, m) {
      this.modes.push([t, m]);
      this.modes.sort((a, b) => a[0] - b[0]);
    },
    kinds(t, list) {
      this.extraKinds.push([t, list]);
      this.extraKinds.sort((a, b) => a[0] - b[0]);
    },
    press(t, name) {
      this.presses.push([t, name]);
    },
    // A finger on the surface: keys [[t, x, y], ...] in the surface's dp, down from the first key to the last.
    touch(keys, trail = true) {
      this.fingers.push({ keys, trail });
    },
    tap(t, x, y, hold = 0.14) {
      this.fingers.push({ keys: [[t, x, y], [t + hold, x, y]], trail: false });
    },
    // A dial slid by a finger: the level eases from its value to `to` between t0 and t1 while it is armed.
    dial(kind, t0, t1, to, finger = true) {
      const tr = { VOL: this.vol, BRI: this.bri, ZOOM: this.zoom }[kind];
      const from = tr.at(t0);
      tr.to(t0, t1, to);
      this.armed.push([t0 - 0.12, t1 + 0.18, kind]);
      if (finger) this.fingers.push({ dial: kind, t0, t1, from, to, trail: true });
    },
    // A stepper dial (the half in `slot`) nudged by `delta` steps between t0 and t1, a finger riding its edge.
    step(kind, slot, t0, t1, delta) {
      const tr = (this.steps[kind] = this.steps[kind] || new Track(0));
      const from = tr.at(t0);
      tr.to(t0, t1, from + delta);
      this.armed.push([t0 - 0.12, t1 + 0.18, kind]);
      this.fingers.push({ dial: kind, slot, step: true, t0, t1, from, to: from + delta, trail: true });
    },
    // pos: where it sits (default F.card; EP.F.talk is the open stretch the phone leaves when it slides away).
    card(t0, t1, draw, pos) {
      this.cards.push({ t0, t1, draw, pos });
    },
    play(t, change) {
      const prev = mediaAt(t);
      this.media.push([t, { ...prev, ...change, base: this.scrubOff.at(t) }]);
      this.media.sort((a, b) => a[0] - b[0]);
    },
  };
  return D;
  };
})();
