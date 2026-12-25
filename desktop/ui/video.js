// The phone's pictures: decoded here and drawn on canvases that outlive every repaint of the page, and
// the photos and videos taken from them. A picture is only up while its stream is live.

const STREAMS = { 2: 'screen', 3: 'camera' };
/** Decoder errors in a row before the page says so. */
const GIVE_UP = 3;
/** Units the decoder may be behind before it starts again at a key frame. */
const BEHIND = 4;
const MP4 = ['video/mp4;codecs=avc1.640028', 'video/mp4;codecs=avc1', 'video/mp4'];

/** "avc1." and the profile, constraints and level of the unit's own sequence parameter set. */
function codecOf(unit) {
  for (let i = 0; i + 6 < unit.length; i += 1) {
    if (unit[i] === 0 && unit[i + 1] === 0 && unit[i + 2] === 1 && (unit[i + 3] & 0x1f) === 7) {
      return `avc1.${[...unit.subarray(i + 4, i + 7)].map((b) => b.toString(16).padStart(2, '0')).join('')}`;
    }
  }
  return '';
}

/** `host` saves files, `send` talks to the engine, `page` names the page in front, `changed` repaints. */
export function createVideo({ host, send, page, changed, fail }) {
  const stream = (id) => ({ id, state: 'off', turn: 0, canvas: document.createElement('canvas'), decoder: null, codec: '', errors: 0, broken: false, asked: false });
  const streams = { 2: stream(2), 3: stream(3) };
  let unsupported = false;
  let recording = null;
  // Every call about a recording goes through here, so that one ends before the next starts.
  let calls = Promise.resolve();

  const shown = (s) => document.visibilityState === 'visible' && page() === STREAMS[s.id];

  function stopRecording() {
    if (!recording) return;
    const { recorder, timer } = recording;
    recording = null;
    clearInterval(timer);
    if (recorder.state !== 'inactive') recorder.stop();
    changed();
  }

  function closeDecoder(s) {
    if (s.decoder && s.decoder.state !== 'closed') s.decoder.close();
    s.decoder = null;
    s.asked = false;
  }

  /** Nothing of the picture stays: no decoder, no recording, an empty canvas. */
  function clear(s) {
    if (s.id === 3) stopRecording();
    closeDecoder(s);
    s.canvas.width = 0;
    s.canvas.height = 0;
  }

  function ask(s) {
    if (s.asked) return;
    s.asked = true;
    send({ type: 'videoKeyframe', stream: s.id });
  }

  function failed(s) {
    closeDecoder(s);
    s.errors += 1;
    if (s.errors < GIVE_UP) return ask(s);
    s.broken = true;
    clear(s);
    return changed();
  }

  function draw(s, frame) {
    try {
      if (s.state !== 'live' || !shown(s)) return;
      const sideways = s.turn % 180 !== 0;
      const width = sideways ? frame.displayHeight : frame.displayWidth;
      const height = sideways ? frame.displayWidth : frame.displayHeight;
      const { canvas } = s;
      if (canvas.width !== width || canvas.height !== height) {
        // One video has one size.
        if (s.id === 3) stopRecording();
        canvas.width = width;
        canvas.height = height;
      }
      const pen = canvas.getContext('2d');
      pen.setTransform(1, 0, 0, 1, width / 2, height / 2);
      pen.rotate((s.turn * Math.PI) / 180);
      pen.drawImage(frame, -frame.displayWidth / 2, -frame.displayHeight / 2);
      s.errors = 0;
    } finally {
      frame.close();
    }
  }

  function decode(s, key, time, data) {
    if (s.state !== 'live' || s.broken || !shown(s)) return;
    if (s.decoder && s.decoder.decodeQueueSize > BEHIND) closeDecoder(s);
    if (key) {
      const codec = codecOf(data);
      if (!codec) return failed(s);
      s.asked = false;
      if (s.decoder && s.codec !== codec) closeDecoder(s);
      if (!s.decoder) {
        const decoder = new VideoDecoder({
          output: (frame) => draw(s, frame),
          // An old decoder's error says nothing about the one in use.
          error: () => decoder === s.decoder && failed(s),
        });
        s.decoder = decoder;
        s.codec = codec;
        try {
          decoder.configure({ codec, optimizeForLatency: true });
        } catch {
          return failed(s);
        }
      }
    } else if (!s.decoder) {
      return ask(s);
    }
    try {
      s.decoder.decode(new EncodedVideoChunk({ type: key ? 'key' : 'delta', timestamp: time, data }));
    } catch {
      return failed(s);
    }
  }

  async function takePhoto() {
    const blob = await new Promise((done) => streams[3].canvas.toBlob(done, 'image/jpeg', 0.92));
    if (!blob) return fail('error.capture');
    return host.savePhoto(new Uint8Array(await blob.arrayBuffer())).catch(fail);
  }

  function record() {
    const { canvas } = streams[3];
    const mimeType = MP4.find((type) => window.MediaRecorder?.isTypeSupported(type));
    if (recording || !mimeType || !canvas.width) return fail('error.capture');
    const recorder = new MediaRecorder(canvas.captureStream(30), { mimeType, videoBitsPerSecond: 8_000_000 });
    let lost = false;
    const give = (key) => {
      lost = true;
      fail(key);
      stopRecording();
    };
    const then = (call) => (calls = calls.then(() => lost || call()).catch(give));
    then(() => host.recordStart());
    recorder.ondataavailable = ({ data }) => data.size && then(async () => host.recordWrite(new Uint8Array(await data.arrayBuffer())));
    recorder.onstop = () => then(() => host.recordEnd());
    recorder.onerror = () => give('error.capture');
    recorder.start(500);
    recording = { recorder, started: Date.now(), timer: setInterval(changed, 1000) };
    return changed();
  }

  document.addEventListener('visibilitychange', () => {
    for (const s of Object.values(streams)) {
      if (s.state !== 'live') continue;
      if (document.visibilityState === 'visible') {
        if (shown(s)) ask(s);
      } else {
        if (s.id === 3) stopRecording();
        closeDecoder(s);
      }
    }
  });

  return {
    takePhoto,
    record,
    stopRecording,
    /** Seconds recorded so far, or null. */
    recorded: () => (recording ? Math.floor((Date.now() - recording.started) / 1000) : null),

    /** What the engine says of one stream. */
    set({ stream: id, state, turn }) {
      const s = streams[id];
      if (!s) return;
      const was = s.state;
      s.state = state;
      s.turn = turn;
      if (state !== 'live') return clear(s);
      if (was !== 'live') {
        s.errors = 0;
        s.broken = false;
        if (typeof VideoDecoder === 'undefined' && !unsupported) {
          unsupported = true;
          send({ type: 'videoUnsupported' });
        }
      }
    },

    /** One unit as it came from the engine: stream, flags, time, then H.264 with start codes. */
    unit(buffer) {
      const head = new DataView(buffer);
      const s = streams[head.getUint8(0)];
      if (!s) return;
      host.taken(s.id);
      if (!unsupported) decode(s, (head.getUint8(1) & 1) === 1, Number(head.getBigUint64(2, true)), new Uint8Array(buffer, 10));
    },

    /** The user stopped it, or the phone is gone: the picture goes now, not when the engine says so. */
    stop(id) {
      streams[id].state = 'off';
      streams[id].broken = false;
      clear(streams[id]);
    },

    /** Its page is gone but the stream goes on: decoding stops, and starts again at a key frame. */
    hide: (id) => clear(streams[id]),

    /** Asked to start again after giving up. */
    retry(id) {
      streams[id].errors = 0;
      streams[id].broken = false;
    },

    isOn: (id) => streams[id].state !== 'off',

    /** What the stage shows: `told` is the engine's status from before it sends any picture. */
    status(id, told) {
      const s = streams[id];
      if (unsupported) return told === 'live' ? 'window' : told;
      if (s.state === 'live') return s.broken ? 'broken' : 'live';
      if (s.state !== 'off') return s.state;
      return told === 'live' ? 'starting' : told;
    },

    /** Puts each canvas where the page left room for it. */
    mount(root, mirrored) {
      for (const holder of root.querySelectorAll('[data-live]')) {
        const s = streams[holder.dataset.live];
        if (s.canvas.parentNode !== holder) holder.replaceChildren(s.canvas);
        s.canvas.setAttribute('role', 'img');
        s.canvas.setAttribute('aria-label', holder.dataset.label);
        s.canvas.classList.toggle('mirrored', s.id === 3 && mirrored);
      }
    },
  };
}
