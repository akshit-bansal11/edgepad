// The browser's copy of core/src/sample.rs, so the pages run without the app. Same data: sample.json.
export async function createSample(scenario, onUpdate) {
  const data = await (await fetch('sample.json')).json();
  let nextId = 100;

  const scene = (name) => {
    const s = structuredClone(data);
    s.settings.scenario = name;
    if (name === 'viewed' || name === 'attention') s.screen.viewer = s.phone.name;
    if (name === 'attention') {
      s.camera.live = true;
      s.notices = { update: '6.0.1', problems: ['network', 'firewall', 'bluetooth', 'admin'] };
      s.settings.firewallOpen = false;
    }
    if (name === 'loading') s.health.status = 'loading';
    if (name === 'error') s.health = { status: 'error', message: 'error.engine' };
    if (name === 'disconnected') {
      s.phone = null;
      s.files.transfers = [];
      s.devices[0].ago = 600;
    }
    if (name === 'empty') {
      s.phone = null;
      s.camera.captures = [];
      s.files.transfers = [];
      s.files.history = [];
      s.macros = [];
      s.devices = [];
    }
    return s;
  };

  const state = scene(scenario || 'connected');
  const theme = new URLSearchParams(location.search).get('theme');
  if (theme) state.settings.theme = theme;

  const publish = (next) => {
    for (const key of Object.keys(next)) {
      if (JSON.stringify(next[key]) !== JSON.stringify(state[key])) {
        onUpdate({ key, value: next[key] });
      }
    }
  };

  const capture = (s, kind) => {
    const id = ++nextId;
    const name = kind === 'photo' ? `Edgepad photo ${id}.jpg` : `Edgepad video ${id}.mp4`;
    s.camera.captures.unshift({ id, name, kind, ago: 0 });
  };

  const transfer = (s, name, size) => {
    s.files.transfers.push({ id: ++nextId, name, size, done: 0, direction: 'send', paused: false });
  };

  const refuse = (key) => Promise.reject(key);

  function send(c) {
    if (c.type === 'retry' || c.type === 'setScenario') {
      publish(scene(c.scenario || 'connected'));
      return Promise.resolve();
    }
    const s = structuredClone(state);
    const needsPhone = ['takePhoto', 'sendFiles', 'sendFolder'].includes(c.type) || (['mirror', 'cameraLive', 'record'].includes(c.type) && c.on);
    if (needsPhone && !s.phone) return refuse('error.noPhone');
    switch (c.type) {
      case 'setSwitch': s.settings.switches[c.key] = c.on; break;
      case 'setTheme': s.settings.theme = c.theme; break;
      case 'setLanguage': s.settings.language = c.language; break;
      case 'setSecurity': s.settings.security = Number(c.level); break;
      case 'mirror': s.screen.mirroring = c.on; break;
      case 'stopViewing': s.screen.viewer = null; break;
      case 'cameraLive':
        s.camera.live = c.on;
        if (!c.on) s.camera.recording = null;
        break;
      case 'setFacing': s.camera.facing = c.facing; break;
      case 'setQuality': s.camera.quality = c.quality; break;
      case 'takePhoto': capture(s, 'photo'); break;
      case 'record':
        if (c.on) {
          s.camera.live = true;
          s.camera.recording = 0;
        } else if (s.camera.recording !== null) {
          s.camera.recording = null;
          capture(s, 'video');
        }
        break;
      case 'sendFiles':
        if (c.paths.length === 0) transfer(s, 'Sample photo.jpg', 24e6);
        for (const path of c.paths) transfer(s, path.split(/[/\\]/).pop(), 48e6);
        break;
      case 'sendFolder': transfer(s, 'Sample folder', 120e6); break;
      case 'dragOver': s.files.dragging = c.over; break;
      case 'pauseTransfer': s.files.transfers.find((t) => t.id === c.id).paused = c.paused; break;
      case 'stopTransfer': s.files.transfers = s.files.transfers.filter((t) => t.id !== c.id); break;
      case 'saveMacro': {
        const item = { ...c.item, name: c.item.name.trim(), folder: c.item.folder.trim() };
        if (!item.name) return refuse('error.emptyName');
        if (item.id === 0) s.macros.push({ ...item, id: ++nextId });
        else s.macros = s.macros.map((m) => (m.id === item.id ? item : m));
        break;
      }
      case 'deleteMacro': s.macros = s.macros.filter((m) => m.id !== c.id); break;
      case 'renameDevice':
        if (!c.name.trim()) return refuse('error.emptyName');
        s.devices.find((d) => d.id === c.id).name = c.name.trim();
        break;
      case 'removeDevice': s.devices = s.devices.filter((d) => d.id !== c.id); break;
      case 'newPin': {
        const pin = 100000 + ((++nextId * 7919) % 900000);
        s.pairing.pin = `${Math.floor(pin / 1000)} ${String(pin % 1000).padStart(3, '0')}`;
        break;
      }
      case 'installUpdate':
      case 'laterUpdate':
      case 'skipUpdate': s.notices.update = null; break;
      case 'fixProblem': s.notices.problems = s.notices.problems.filter((p) => p !== c.problem); break;
      default: break;
    }
    publish(s);
    return Promise.resolve();
  }

  setInterval(() => {
    const s = structuredClone(state);
    if (s.camera.recording !== null) s.camera.recording += 1;
    for (const t of s.files.transfers) if (!t.paused) t.done = Math.min(t.size, t.done + 7.5e6);
    for (const t of s.files.transfers.filter((x) => x.done >= x.size)) {
      s.files.history.unshift({ id: t.id, name: t.name, size: t.size, direction: t.direction, ago: 0, failed: false });
    }
    s.files.transfers = s.files.transfers.filter((t) => t.done < t.size);
    publish(s);
  }, 1000);

  // The app applies each update to this same object.
  return { state, send };
}
