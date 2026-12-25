// The browser's copy of core/src/sample.rs, so the pages run without the app. Same data: sample.json.
// In the address: ?state=<scenario> &theme=light|dark &media=<status of both pictures>.
const AFTER = { asking: 'starting', starting: 'live' };

export async function createSample(params, onUpdate, onPicture) {
  const { sampleQr, ...data } = await (await fetch('sample.json')).json();
  let nextId = 100;

  const scene = (name) => {
    const s = structuredClone(data);
    s.settings.scenario = name;
    if (name === 'viewed' || name === 'attention') s.screen.viewer = s.phone.name;
    if (name === 'attention') {
      s.camera = { ...s.camera, live: true, status: 'live' };
      s.alerts = {
        networkProblem: 'Phones may not find this laptop.',
        firewall: true,
        bluetoothHint: true,
        restartAdmin: true,
        canRestartAdmin: true,
        driverMissing: true,
        update: { version: '6.0.1', label: 'Install Edgepad 6.0.1', installing: false },
      };
      s.settings.firewallOpen = false;
    }
    if (name === 'loading') s.health.status = 'loading';
    if (name === 'error') s.health = { status: 'error', message: 'error.engine' };
    if (name === 'disconnected' || name === 'empty') {
      s.phone = null;
      s.status = { text: 'Waiting for a phone', problem: false, connected: false };
      s.files.transfers = [];
      for (const device of s.devices) {
        device.connected = false;
        device.ago ??= 600;
      }
    }
    if (name === 'empty') {
      s.camera.captures = [];
      s.files.history = [];
      s.macros = [];
      s.devices = [];
    }
    return s;
  };

  const state = scene(params.get('state') || 'connected');
  if (params.get('theme')) state.settings.theme = params.get('theme');
  const media = params.get('media');
  if (media) {
    state.screen = { ...state.screen, status: media, mirroring: media === 'live' };
    state.camera = { ...state.camera, status: media, live: media === 'live' };
  }

  // A stand-in for the phone: H.264 made here, so no clip has to be kept or fetched.
  const clips = {};
  function clip(stream, width, height) {
    const canvas = new OffscreenCanvas(width, height);
    const pen = canvas.getContext('2d');
    const colour = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
    let count = 0;
    let key = true;
    const encoder = new VideoEncoder({
      output: (chunk) => {
        const unit = new Uint8Array(10 + chunk.byteLength);
        unit.set([stream, chunk.type === 'key' ? 1 : 0]);
        new DataView(unit.buffer).setBigUint64(2, BigInt(chunk.timestamp), true);
        chunk.copyTo(unit.subarray(10));
        onPicture(unit.buffer);
      },
      error: () => {},
    });
    encoder.configure({ codec: 'avc1.42001f', width, height, avc: { format: 'annexb' }, latencyMode: 'realtime' });
    const next = () => {
      pen.fillStyle = colour('--faint');
      pen.fillRect(0, 0, width, height);
      pen.fillStyle = colour('--accent');
      pen.fillRect(width / 8 + (count % 10), height / 8, width / 4, width / 4);
      pen.fillStyle = colour('--edge');
      pen.fillRect(0, (height * 3) / 4, width, height / 4);
      const frame = new VideoFrame(canvas, { timestamp: count * 200_000 });
      encoder.encode(frame, { keyFrame: key || count % 25 === 0 });
      frame.close();
      key = false;
      count += 1;
    };
    onUpdate({ key: 'video', value: { stream, state: 'live', width, height, turn: 0 } });
    next();
    const timer = setInterval(next, 200);
    return {
      key: () => (key = true),
      end: () => {
        clearInterval(timer);
        encoder.close();
        onUpdate({ key: 'video', value: { stream, state: 'off', width: 0, height: 0, turn: 0 } });
      },
    };
  }

  function pictures(s) {
    if (typeof VideoEncoder === 'undefined') return;
    for (const [stream, status, width, height] of [[2, s.screen.status, 360, 780], [3, s.camera.status, 640, 360]]) {
      if (status === 'live') clips[stream] ??= clip(stream, width, height);
      else if (clips[stream]) {
        clips[stream].end();
        delete clips[stream];
      }
    }
  }

  const publish = (next) => {
    pictures(next);
    for (const key of Object.keys(next)) {
      if (JSON.stringify(next[key]) !== JSON.stringify(state[key])) {
        onUpdate({ key, value: next[key] });
      }
    }
  };

  const transfer = (s, name, size) => {
    s.files.transfers = [{ id: ++nextId, name, size, done: 0, direction: 'send', paused: false, index: 1, total: 1, percent: 0, bytesPerSecond: 7.5e6, finished: false, cancelling: false, canRetry: false, failed: [] }];
  };

  const refuse = (code) => Promise.reject(`error.${code}`);

  function send(c) {
    if (c.type === 'retry' || c.type === 'setScenario') {
      publish(scene(c.scenario || 'connected'));
      return Promise.resolve();
    }
    const s = structuredClone(state);
    const needsPhone = ['sendFiles', 'sendFolder'].includes(c.type) || (['mirror', 'cameraLive'].includes(c.type) && c.on);
    if (needsPhone && !s.phone) return refuse('noPhone');
    if (['choosePin', 'saveSecurity', 'forgetDevice', 'forgetAll', 'resetSecurity'].includes(c.type) && !s.security.open) return refuse('notHeld');
    switch (c.type) {
      case 'setSwitch': s.settings.switches[c.key] = c.on; break;
      case 'setTheme': s.settings.theme = c.theme; break;
      case 'setLanguage': s.settings.language = c.language; break;
      case 'installUpdate':
      case 'updateLater':
      case 'updateSkip': s.alerts.update = null; break;
      case 'restartAsAdministrator': s.alerts.restartAdmin = false; break;
      case 'allowFirewall':
        s.alerts.firewall = false;
        s.settings.firewallOpen = true;
        break;
      case 'changeRemote': s.settings.remoteAccess = !s.settings.remoteAccess; break;
      case 'stopViewing': s.screen.viewer = null; break;
      case 'mirror': s.screen = { ...s.screen, mirroring: false, status: c.on ? 'asking' : 'off' }; break;
      case 'cameraLive':
        s.camera.facing = c.facing;
        if (!(c.on && s.camera.live)) s.camera = { ...s.camera, live: false, status: c.on ? 'asking' : 'off' };
        break;
      case 'videoKeyframe': clips[c.stream]?.key(); break;
      // Nobody shows the picture any more, so the sample stops it, as the engine would.
      case 'closeVideo':
        if (c.stream === 2) s.screen = { ...s.screen, mirroring: false, status: 'off' };
        else s.camera = { ...s.camera, live: false, status: 'off' };
        break;
      case 'sendFiles': {
        const [first] = c.paths;
        const name = c.paths.length > 1 ? `${c.paths.length} files` : first ? first.split(/[/\\]/).pop() : 'Sample photo.jpg';
        transfer(s, name, 48e6);
        break;
      }
      case 'sendFolder': transfer(s, 'Sample folder', 120e6); break;
      case 'dragOver': s.files.dragging = c.over; break;
      case 'pauseTransfer': s.files.transfers[0].paused = c.paused; break;
      case 'stopTransfer': s.files.transfers = []; break;
      case 'openSecurity': s.security.open = true; break;
      case 'closeSecurity': s.security = { ...s.security, open: false, pinStaged: false }; break;
      case 'choosePin': s.security.pinStaged = true; break;
      case 'saveSecurity':
        if (c.level > 1 && !s.security.pinSet && !s.security.pinStaged) return refuse('needsPin');
        s.security = { ...s.security, level: c.level, pinSet: s.security.pinSet || s.security.pinStaged, pinStaged: false };
        break;
      case 'forgetDevice': s.devices = s.devices.filter((d) => d.id !== c.id); break;
      case 'forgetAll': s.devices = []; break;
      case 'resetSecurity':
        s.devices = [];
        s.security = { level: 1, pinSet: false, pinStaged: false, open: false };
        break;
      case 'openPairing':
        if (!s.pairing.qrAllowed || !s.pairing.listening) return refuse('unsupported');
        s.pairing = { ...s.pairing, qr: sampleQr, expiresIn: 120 };
        break;
      case 'closePairing': s.pairing = { ...s.pairing, qr: [], expiresIn: null }; break;
      case 'saveMacro': {
        const item = { ...c.item, name: c.item.name.trim(), folder: c.item.folder.trim() };
        if (!item.name) return refuse('emptyName');
        if (item.id === 0) s.macros.push({ ...item, id: ++nextId });
        else s.macros = s.macros.map((m) => (m.id === item.id ? item : m));
        break;
      }
      case 'deleteMacro': s.macros = s.macros.filter((m) => m.id !== c.id); break;
      default: break;
    }
    publish(s);
    return Promise.resolve();
  }

  // Held still when a picture state was asked for in the address.
  if (!media) {
    setInterval(() => {
      const s = structuredClone(state);
      s.screen.status = AFTER[s.screen.status] ?? s.screen.status;
      s.screen.mirroring = s.screen.status === 'live';
      s.camera.status = AFTER[s.camera.status] ?? s.camera.status;
      s.camera.live = s.camera.status === 'live';
      if (s.pairing.expiresIn !== null) {
        s.pairing.expiresIn -= 1;
        if (s.pairing.expiresIn <= 0) s.pairing = { ...s.pairing, qr: [], expiresIn: null };
      }
      for (const t of s.files.transfers) {
        if (!t.paused) t.done = Math.min(t.size, t.done + t.bytesPerSecond);
        t.percent = Math.floor((t.done * 100) / t.size);
      }
      for (const t of s.files.transfers.filter((x) => x.done >= x.size)) {
        s.files.history.unshift({ id: t.id, name: t.name, size: t.size, direction: t.direction, ago: 0, failed: false });
      }
      s.files.transfers = s.files.transfers.filter((t) => t.done < t.size);
      publish(s);
    }, 1000);
  }

  // The app applies each update to this same object.
  // In the address, ?webcam=<state> shows any of them.
  const webcam = params.get('webcam') || 'notInstalled';
  const tell = (value) => onUpdate({ key: 'webcam', value });
  const webcamSetup = (remove) => {
    tell('settingUp');
    setTimeout(() => tell(remove ? 'notInstalled' : 'ready'), 1500);
    return Promise.resolve();
  };
  return { state, send, start: () => pictures(state), webcam, webcamSetup };
}
