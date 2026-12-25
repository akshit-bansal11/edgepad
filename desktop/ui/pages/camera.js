import { ago, blank, button, canShow, clock, esc, icon, isSample, select, t, toggle, waiting } from '../ui.js';

const scene = (label, mirrored) =>
  `<svg class="viewfinder${mirrored ? ' mirrored' : ''}" viewBox="0 0 160 90" preserveAspectRatio="xMidYMid slice" role="img" aria-label="${esc(label)}"><rect width="160" height="90" fill="var(--faint)"/><circle cx="118" cy="24" r="9" fill="var(--accent)"/><path d="M0 90L48 38L82 72L108 52L160 90Z" fill="var(--edge)"/></svg>`;

export function camera(state) {
  const { camera, phone } = state;
  const { status, facing } = camera;
  const sample = isSample(state);
  const start = { type: 'cameraLive', on: true, facing };
  const stop = { type: 'cameraLive', on: false, facing };
  const other = facing === 'back' ? 'front' : 'back';
  let stage;
  if (!phone) stage = blank('unplug', t('state.noPhone'), button({ label: t('tray.pair'), go: 'devices/pair', kind: 'primary' }));
  else if (status === 'live') stage = sample ? scene(t('camera.preview'), state.settings.switches.mirrorCamera) : blank('video', t('media.window'));
  else if (status !== 'off') stage = waiting(status, start, stop);
  else if (!canShow(state)) stage = blank('wifi', t('state.needNetwork'));
  else stage = blank('camera', t('camera.off'), button({ label: t('camera.start'), glyph: 'play', cmd: start, kind: 'primary' }));

  // Recording and photos exist only in the sample engine.
  const recording = camera.recording !== null;
  const record = sample
    ? `${button({ label: recording ? t('camera.stopRecording') : t('camera.record'), glyph: recording ? 'square' : 'circle-dot', cmd: { type: 'record', on: !recording }, kind: recording ? 'danger' : '', off: !phone })}${
        recording ? `<span class="row" role="timer"><span class="live-dot"></span><span class="num">${clock(camera.recording)}</span></span>` : ''
      }${button({ label: t('camera.photo'), glyph: 'image', cmd: { type: 'takePhoto' }, off: !phone })}`
    : '';
  const controls = `<div class="row">${record}<span class="grow"></span>
${button({ label: t('camera.flip'), glyph: 'switch-camera', cmd: { type: 'cameraLive', on: camera.live, facing: other }, off: !phone, iconOnly: true })}
${camera.live ? button({ label: t('tray.stopCamera'), glyph: 'x', cmd: stop, iconOnly: true }) : ''}</div>`;
  const quality = sample
    ? select(t('camera.quality'), 'setQuality', 'quality', camera.quality, [['low', t('camera.low')], ['full', t('camera.full')], ['ultra', t('camera.ultra')]])
    : '';
  const side = `<label class="switch"><span>${esc(t('camera.facing'))}</span><select class="field" data-facing="${camera.live}">${[['back', t('camera.back')], ['front', t('camera.front')]]
    .map(([v, text]) => `<option value="${v}"${v === facing ? ' selected' : ''}>${esc(text)}</option>`)
    .join('')}</select></label>`;
  const options = `<div class="card settings">${toggle(state, 'mirrorCamera', t('camera.mirror'))}${phone ? side : ''}${quality}</div>`;
  const captures = camera.captures.length
    ? `<ul class="captures">${camera.captures
        .map((c) => `<li data-key="${c.id}"><span class="tile">${icon(c.kind === 'photo' ? 'image' : 'video')}</span><div class="grow"><p class="clip">${esc(c.name)}</p><p class="small dim">${esc(ago(c.ago))}</p></div></li>`)
        .join('')}</ul>`
    : blank('image', t('camera.none'));
  const shots = sample
    ? `<section class="section" aria-labelledby="shots"><h2 id="shots">${esc(t('camera.captures'))}</h2>${captures}</section>`
    : '';
  return `<div class="page" data-key="camera"><div class="head"><h1>${esc(t('nav.camera'))}</h1></div>
<div class="section"><div class="stage">${stage}</div>${controls}</div>${options}${shots}</div>`;
}
