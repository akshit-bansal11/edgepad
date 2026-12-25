import { ago, blank, button, clock, esc, icon, select, t, toggle } from '../ui.js';

const scene = (label, mirrored) =>
  `<svg class="viewfinder${mirrored ? ' mirrored' : ''}" viewBox="0 0 160 90" preserveAspectRatio="xMidYMid slice" role="img" aria-label="${esc(label)}"><rect width="160" height="90" fill="var(--faint)"/><circle cx="118" cy="24" r="9" fill="var(--accent)"/><path d="M0 90L48 38L82 72L108 52L160 90Z" fill="var(--edge)"/></svg>`;

function phoneCamera(state) {
  const { camera, phone } = state;
  let stage;
  if (!phone) stage = blank('unplug', t('state.noPhone'), button({ label: t('label.pair'), go: 'devices/pair', kind: 'primary' }));
  else if (camera.live) stage = scene(t('camera.preview'), state.settings.switches.mirrorCamera);
  else stage = blank('camera', t('camera.off'), button({ label: t('camera.start'), glyph: 'play', cmd: { type: 'cameraLive', on: true }, kind: 'primary' }));
  const recording = camera.recording !== null;
  const controls = `<div class="row">
${button({ label: recording ? t('camera.stopRecording') : t('camera.record'), glyph: recording ? 'square' : 'circle-dot', cmd: { type: 'record', on: !recording }, kind: recording ? 'danger' : '', off: !phone })}
${recording ? `<span class="row" role="timer"><span class="live-dot"></span><span class="num">${clock(camera.recording)}</span></span>` : ''}
${button({ label: t('camera.photo'), glyph: 'image', cmd: { type: 'takePhoto' }, off: !phone })}
<span class="grow"></span>
${button({ label: t('camera.flip'), glyph: 'switch-camera', cmd: { type: 'setFacing', facing: camera.facing === 'back' ? 'front' : 'back' }, off: !phone, iconOnly: true })}
${camera.live ? button({ label: t('tray.stopCamera'), glyph: 'x', cmd: { type: 'cameraLive', on: false }, iconOnly: true }) : ''}</div>`;
  const options = `<div class="card settings">${toggle(state, 'webcam', t('camera.webcam'))}${toggle(state, 'mirrorCamera', t('camera.mirror'))}${select(t('camera.facing'), 'setFacing', 'facing', camera.facing, [['back', t('camera.back')], ['front', t('camera.front')]])}${select(t('camera.quality'), 'setQuality', 'quality', camera.quality, [['low', t('camera.low')], ['full', t('camera.full')], ['ultra', t('camera.ultra')]])}</div>`;
  const captures = camera.captures.length
    ? `<ul class="captures">${camera.captures
        .map((c) => `<li data-key="${c.id}"><span class="tile">${icon(c.kind === 'photo' ? 'image' : 'video')}</span><div class="grow"><p class="clip">${esc(c.name)}</p><p class="small dim">${esc(ago(c.ago))}</p></div>${button({ label: t('files.open'), glyph: 'file', cmd: { type: 'open', id: c.id }, kind: 'ghost', iconOnly: true })}</li>`)
        .join('')}</ul>`
    : blank('image', t('camera.none'));
  return `<div class="section" data-key="phone"><div class="stage">${stage}</div>${controls}</div>${options}
<section class="section" aria-labelledby="shots"><h2 id="shots">${esc(t('camera.captures'))}</h2>${captures}</section>`;
}

function laptopCamera(state) {
  const { camera, phone } = state;
  let status = t('camera.notInUse');
  if (!phone) status = t('state.noPhone');
  else if (camera.laptopInUse) status = t('camera.inUse', { name: phone.name });
  return `<div class="section" data-key="laptop"><div class="stage">${blank('video', status)}</div><div class="card settings">${toggle(state, 'laptopCamera', t('camera.allowLaptop'))}</div></div>`;
}

export function camera(state, view) {
  const tab = (id, label) => button({ label, act: { do: 'tab', tab: id }, pressed: view.tab === id });
  return `<div class="page" data-key="camera"><div class="head"><h1>${esc(t('nav.camera'))}</h1><div class="segment">${tab('phone', t('camera.phoneTab'))}${tab('laptop', t('camera.laptopTab'))}</div></div>${
    view.tab === 'phone' ? phoneCamera(state) : laptopCamera(state)
  }</div>`;
}
