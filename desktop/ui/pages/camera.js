import { blank, button, canShow, clock, esc, icon, t, toggle, waiting } from '../ui.js';

// Each state of the webcam: its sentence, and the button that goes with it.
const WEBCAM = {
  unsupported: ['webcam.unsupported'],
  notInstalled: ['webcam.notInstalled', 'webcam.setUp'],
  otherVersion: ['webcam.otherVersion', 'webcam.update'],
  settingUp: ['webcam.settingUp'],
  refused: ['webcam.refused', 'webcam.setUp'],
  failed: ['webcam.failed', 'webcam.setUp'],
  restart: ['webcam.restart'],
  ready: ['webcam.ready', '', 'webcam.remove'],
  inUse: ['webcam.inUse'],
};

function webcam(status) {
  if (!WEBCAM[status]) return '';
  const [text, setUp, remove] = WEBCAM[status];
  const action = setUp
    ? button({ label: t(setUp), act: { do: 'webcamSetup' }, kind: 'primary' })
    : remove
      ? button({ label: t(remove), act: { do: 'dialog', dialog: { kind: 'removeWebcam' } } })
      : '';
  return `<section class="section" aria-labelledby="webcam"><h2 id="webcam">${esc(t('webcam.title'))}</h2><div class="card settings"><div class="switch"><p class="grow" role="status">${esc(t(text))}</p>${action}</div></div></section>`;
}

/** The other direction: a phone showing this laptop's camera. */
function laptop(state) {
  const who = state.camera.laptopUser;
  return `<div class="card settings">${toggle(state, 'laptopCamera', t('camera.laptopAllow'))}<div class="switch"><span class="dim" role="status">${esc(who ? t('camera.laptopUser', { name: who }) : t('camera.laptopHint'))}</span></div></div>`;
}

export function camera(state, view) {
  const { phone } = state;
  const { facing, live } = state.camera;
  const status = view.video.status(3, state.camera.status);
  const start = { type: 'cameraLive', on: true, facing };
  const stop = { type: 'cameraLive', on: false, facing };
  const other = facing === 'back' ? 'front' : 'back';
  let stage;
  if (!phone) stage = blank('unplug', t('state.noPhone'), button({ label: t('tray.pair'), go: 'devices/pair', kind: 'primary' }));
  else if (status === 'live') stage = `<div class="live" data-key="live" data-live="3" data-label="${esc(t('camera.preview'))}"></div>`;
  else if (status === 'window') stage = blank('video', t('media.window'));
  else if (status !== 'off') stage = waiting(status, start, stop);
  else if (!canShow(state)) stage = blank('wifi', t('state.needNetwork'));
  else stage = blank('camera', t('camera.off'), button({ label: t('camera.start'), glyph: 'play', cmd: start, kind: 'primary' }));

  const seconds = view.video.recorded();
  const recording = seconds !== null;
  const takes = phone && status === 'live'
    ? `${button({ label: recording ? t('camera.stopRecording') : t('camera.record'), glyph: recording ? 'square' : 'circle-dot', act: { do: 'record' }, kind: recording ? 'danger' : '' })}${
        recording ? `<span class="row"><span class="live-dot"></span><span class="num" role="timer">${clock(seconds)}</span><span class="dim">${esc(t('camera.noSound'))}</span></span>` : ''
      }${button({ label: t('camera.photo'), glyph: 'image', act: { do: 'photo' } })}`
    : '';
  const controls = `<div class="row">${takes}<span class="grow"></span>
${button({ label: t('camera.flip'), glyph: 'switch-camera', cmd: { type: 'cameraLive', on: live, facing: other }, off: !phone, iconOnly: true })}
${phone && status !== 'off' ? button({ label: t('tray.stopCamera'), glyph: 'x', cmd: stop, iconOnly: true }) : ''}</div>`;
  const side = `<label class="switch"><span>${esc(t('camera.facing'))}</span><select class="field" data-facing="${live}">${[['back', t('camera.back')], ['front', t('camera.front')]]
    .map(([v, text]) => `<option value="${v}"${v === facing ? ' selected' : ''}>${esc(text)}</option>`)
    .join('')}</select></label>`;
  const options = `<div class="card settings">${toggle(state, 'mirrorCamera', t('camera.mirror'))}${phone ? side : ''}</div>`;
  const captures = view.captures.length
    ? `<ul class="captures">${view.captures
        .map((c) => `<li data-key="${c.id}"><span class="tile">${icon(c.kind === 'photo' ? 'image' : 'video')}</span><p class="grow clip">${esc(c.name)}</p>${button({ label: t('files.reveal'), glyph: 'folder', act: { do: 'show', id: c.id }, iconOnly: true })}</li>`)
        .join('')}</ul>`
    : blank('image', t('camera.none'));
  return `<div class="page" data-key="camera"><div class="head"><h1>${esc(t('nav.camera'))}</h1></div>
<div class="section"><div class="stage">${stage}</div>${controls}</div>${options}${webcam(view.webcam)}${laptop(state)}
<section class="section" aria-labelledby="shots"><h2 id="shots">${esc(t('camera.captures'))}</h2>${captures}</section></div>`;
}
