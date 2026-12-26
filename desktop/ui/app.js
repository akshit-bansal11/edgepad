import { connect } from './bridge.js';
import { createVideo } from './video.js';
import { blank, button, esc, icon, isSample, loadStrings, t, useStrings } from './ui.js';
import { camera } from './pages/camera.js';
import { devices, dialogContent } from './pages/devices.js';
import { files } from './pages/files.js';
import { home } from './pages/home.js';
import { macroDialog, macroPage, macros } from './pages/macros.js';
import { agentEvents, developers, integrations } from './pages/agents.js';
import { screen } from './pages/screen.js';
import { settings } from './pages/settings.js';

const PAGES = [
  ['home', 'house', 'nav.home', home],
  ['screen', 'monitor-smartphone', 'nav.screen', screen],
  ['camera', 'camera', 'nav.camera', camera],
  ['files', 'folder-up', 'nav.files', files],
  ['macros', 'zap', 'nav.macros', macros],
  ['devices', 'smartphone', 'nav.devices', devices],
  ['integrations', 'plug', 'nav.integrations', integrations],
  ['developers', 'code', 'nav.developers', developers],
  ['settings', 'settings', 'nav.settings', settings],
];

// What only the window cares about: searches, the open tab, a half-written macro, the open dialog.
const view = { search: '', folder: '', macroSearch: '', draft: null, level: null, dialog: null, video: null, captures: [], how: {}, webcam: null };
const main = document.getElementById('main');
const nav = document.getElementById('nav');
const dialog = document.getElementById('dialog');
const toast = document.getElementById('toast');
const dark = matchMedia('(prefers-color-scheme: dark)');
let app;
let video;
let front = '';
let toastTimer;

const current = () => PAGES.find(([id]) => `#${id}` === location.hash) ?? PAGES[0];

/** Changes `from` into `to` in place, so that focus, scroll and typing survive an update. */
function morph(from, to) {
  const old = [...from.childNodes];
  const next = [...to.childNodes];
  next.forEach((node, i) => {
    const have = old[i];
    if (!have) return from.append(node);
    if (have.nodeName !== node.nodeName || have.getAttribute?.('data-key') !== node.getAttribute?.('data-key')) {
      return have.replaceWith(node);
    }
    if (have.nodeType !== Node.ELEMENT_NODE) {
      if (have.data !== node.data) have.data = node.data;
      return undefined;
    }
    for (const { name } of [...have.attributes]) if (!node.hasAttribute(name)) have.removeAttribute(name);
    for (const { name, value } of [...node.attributes]) if (have.getAttribute(name) !== value) have.setAttribute(name, value);
    // A picture's holder keeps its canvas, which no template knows of.
    if (have.hasAttribute('data-live')) return undefined;
    const wanted = node.matches('input, textarea, select') ? { value: node.value, checked: node.checked } : null;
    morph(have, node);
    if (wanted) {
      if (have.value !== wanted.value) have.value = wanted.value;
      have.checked = wanted.checked;
    }
    return undefined;
  });
  old.slice(next.length).forEach((node) => node.remove());
}

function paint(target, html) {
  const template = document.createElement('template');
  template.innerHTML = html;
  morph(target, template.content);
}

function body(page) {
  const { health } = app.state;
  if (health.status === 'loading') {
    return `<div class="page" data-key="loading" role="status" aria-live="polite"><h1>${esc(t(page[2]))}</h1><span class="sr">${esc(t('state.loading'))}</span><div class="bone tall"></div><div class="bone line"></div><div class="bone line"></div></div>`;
  }
  if (health.status === 'error') {
    // Only the sample engine can start over.
    const again = isSample(app.state) ? button({ label: t('common.retry'), glyph: 'refresh-cw', cmd: { type: 'retry' }, kind: 'primary' }) : '';
    return `<div class="page" data-key="error"><h1>${esc(t(page[2]))}</h1><div role="alert">${blank('circle-alert', t(health.message), again)}</div></div>`;
  }
  return page[3](app.state, view);
}

function render() {
  const page = current();
  const chosen = app.state.settings.theme;
  document.documentElement.dataset.theme = chosen === 'system' ? (dark.matches ? 'dark' : 'light') : chosen;
  document.getElementById('skip').textContent = t('common.skip');
  nav.setAttribute('aria-label', t('common.pages'));
  paint(nav, `<div class="brand"><img src="logo.svg" alt=""><span>${esc(t('common.app'))}</span></div>${PAGES.map(
    ([id, glyph, label]) =>
      `<a href="#${id}" title="${esc(t(label))}"${id === page[0] ? ' aria-current="page"' : ''}>${icon(glyph)}<span>${esc(t(label))}</span></a>`,
  ).join('')}`);
  paint(main, body(page));
  video.mount(main, app.state.settings.switches.mirrorCamera);
  const content = view.dialog && (macroDialog(app.state, view) ?? dialogContent(app.state, view.dialog));
  if (content) {
    paint(dialog, content);
    if (!dialog.open) dialog.showModal();
  } else if (dialog.open) {
    dialog.close();
  }
  editing.painted(main);
}

function fail(key) {
  toast.textContent = t(String(key));
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (toast.textContent = ''), 6000);
}

const STREAM = { mirror: 2, cameraLive: 3 };

function send(command) {
  const id = STREAM[command.type];
  if (id) {
    if (command.on) video.retry(id);
    else video.stop(id);
  }
  return app.send(command).then(() => true, (key) => (fail(key), false));
}

const editing = macroPage({ state: () => app.state, view, send, render: () => render(), unsaved: (dirty) => app.host.unsaved(dirty) });
agentEvents(view, send, () => render());

const ACTIONS = {
  folder: (a) => (view.folder = a.folder),
  ...editing.actions,
  dialog: (a) => (view.dialog = a.dialog),
  pair: () => openPairing(),
  close: () => dropDialog(),
  confirm: async (a) => {
    if (await send(a.command)) view.dialog = null;
  },
  fullscreen: () => document.getElementById('stage')?.requestFullscreen(),
  photo: () => video.takePhoto(),
  record: () => (video.recorded() === null ? video.record() : video.stopRecording()),
  show: (a) => app.host.show(a.id).catch(fail),
  // Setup runs only from these two clicks.
  webcamSetup: () => app.host.webcamSetup(false).catch(fail),
  webcamRemove: () => {
    view.dialog = null;
    return app.host.webcamSetup(true).catch(fail);
  },
};

// The code is a secret: it is asked for only while the dialog is up.
function openPairing() {
  view.dialog = { kind: 'pair' };
  const { qrAllowed, listening } = app.state.pairing;
  if (qrAllowed && listening) send({ type: 'openPairing' });
}

// Whatever way the dialog goes, the code goes with it.
function dropDialog() {
  if (view.dialog?.kind === 'pair') send({ type: 'closePairing' });
  view.dialog = null;
}

/** A picture goes with its page: it is cleared, and the engine hears that nobody shows it. */
function leave(page) {
  const id = { screen: 2, camera: 3 }[page];
  if (!id) return;
  // An installed webcam goes on without its page, which only stops decoding.
  if (id === 3 && ['ready', 'inUse'].includes(view.webcam)) return video.hide(id);
  const told = id === 2 ? app.state.screen.status : app.state.camera.status;
  if (!video.isOn(id) && told === 'off') return;
  video.stop(id);
  send({ type: 'closeVideo', stream: id });
}

/** `#devices/pair`, from the tray or Home, is the Devices page with the pairing dialog up. */
function arrive() {
  const pair = location.hash === '#devices/pair';
  if (pair) history.replaceState(null, '', '#devices');
  dropDialog();
  if (pair) openPairing();
  // Security is held open only while its page is in front.
  if (current()[0] !== 'devices' && app.state.security.open) send({ type: 'closeSecurity' });
  view.level = null;
  if (front !== current()[0]) leave(front);
  front = current()[0];
  app.remember(current()[0]);
  // As the old windows did on opening: a plugin an update left behind is brought up to date.
  if (['integrations', 'developers'].includes(current()[0])) send({ type: 'refreshAgents' });
  render();
  main.scrollTop = 0;
}

document.addEventListener('click', async (event) => {
  const el = event.target.closest('[data-cmd], [data-act], [data-go], #skip');
  if (!el) return;
  if (el.id === 'skip') {
    event.preventDefault();
    main.focus();
    return;
  }
  const { go, cmd, act } = el.dataset;
  if (go) location.hash = go;
  if (cmd) await send(JSON.parse(cmd));
  if (act) {
    const action = JSON.parse(act);
    await ACTIONS[action.do](action);
  }
  render();
});

document.addEventListener('change', (event) => {
  const el = event.target;
  if (el.dataset.level !== undefined) {
    view.level = Number(el.value);
    render();
  }
  // Switching sides leaves a stopped camera stopped.
  if (el.dataset.facing) send({ type: 'cameraLive', on: el.dataset.facing === 'true', facing: el.value });
  if (el.dataset.switch) send({ type: 'setSwitch', key: el.dataset.switch, on: el.checked });
  if (el.dataset.change) send({ type: el.dataset.change, [el.dataset.field]: el.value });
});

document.addEventListener('input', (event) => {
  const el = event.target;
  const name = el.dataset.draft;
  if (!name) return;
  if (name === 'search' || name === 'macroSearch') view[name] = el.value;
  render();
});

dialog.addEventListener('close', dropDialog);

// In the app the operating system hands dropped files to Rust; these only fire in a browser.
for (const type of ['dragover', 'dragleave', 'drop']) {
  document.addEventListener(type, (event) => {
    if (!['home', 'files'].includes(current()[0])) return;
    event.preventDefault();
    const over = type === 'dragover';
    if (app.state.files.dragging !== over) send({ type: 'dragOver', over });
    if (type === 'drop') send({ type: 'sendFiles', paths: [...event.dataTransfer.files].map((f) => f.name) });
  });
}

addEventListener('hashchange', arrive);
dark.addEventListener('change', () => render());

function hear({ key, value }) {
  if (key === 'strings') useStrings(value.strings, value.rtl).then(() => render());
  else if (key === 'refused') fail(value);
  else if (key === 'video') video.set(value);
  else if (key === 'captures') view.captures = value;
  else if (key === 'finish') video.stopRecording();
  // The app holds a quit or a close while something typed here is not saved.
  else if (key === 'unsaved') {
    dropDialog();
    editing.ask(value);
  }
  else if (key === 'webcam') view.webcam = value;
  else app.state[key] = value;
  if (key === 'phone' && !value) {
    video.stop(2);
    video.stop(3);
  }
  if (key === 'macros') editing.heard();
  render();
}

await loadStrings('en');
const early = [];
// The pictures need the app's host, which is there once connect has answered.
app = await connect(
  (update) => (video ? hear(update) : early.push(update)),
  (unit) => video?.unit(unit),
);
video = createVideo({ host: app.host, send, page: () => current()[0], changed: () => render(), fail });
view.video = video;
view.captures = app.captures;
view.webcam = app.webcam;
for (const said of app.videos) video.set(said);
await useStrings(app.strings, app.rtl);
for (const update of early) hear(update);
if (app.page && !location.hash) history.replaceState(null, '', `#${app.page}`);
arrive();
document.addEventListener('fullscreenchange', () => app.host.fullScreen(!!document.fullscreenElement));
app.start();
