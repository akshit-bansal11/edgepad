import { blank, button, canShow, esc, t, waiting } from '../ui.js';

const start = { type: 'mirror', on: true };
const stop = { type: 'mirror', on: false };

export function screen(state, view) {
  const { phone } = state;
  const { viewer } = state.screen;
  const status = view.video.status(2, state.screen.status);
  const onTop = state.settings.switches.keepOnTop;
  const up = phone && (status === 'live' || status === 'window');
  let stage;
  if (!phone) stage = blank('unplug', t('state.noPhone'), button({ label: t('tray.pair'), go: 'devices/pair', kind: 'primary' }));
  else if (status === 'live') stage = `<div class="live" data-key="live" data-live="2" data-label="${esc(t('screen.picture', { name: phone.name }))}"></div>`;
  else if (status === 'window') stage = blank('monitor', t('media.window'));
  else if (status !== 'off') stage = waiting(status, start, stop);
  else if (!canShow(state)) stage = blank('wifi', t('state.needNetwork'));
  else stage = blank('monitor', t('screen.off'), button({ label: t('screen.start'), glyph: 'play', cmd: start, kind: 'primary' }));
  const controls = up
    ? `<div class="row">${button({ label: t('screen.stop'), glyph: 'square', cmd: stop })}${status === 'live' ? button({ label: t('screen.full'), glyph: 'maximize', act: { do: 'fullscreen' } }) : ''}${button({ label: t('screen.onTop'), glyph: 'pin', cmd: { type: 'setSwitch', key: 'keepOnTop', on: !onTop }, pressed: onTop })}</div>`
    : '';
  const who = viewer
    ? `<span class="live-dot"></span><p class="grow">${esc(t('screen.viewing', { name: viewer }))}</p>${button({ label: t('screen.stopViewing'), cmd: { type: 'stopViewing' }, kind: 'danger' })}`
    : `<p class="dim">${esc(t('screen.nobody'))}</p>`;
  return `<div class="page" data-key="screen"><div class="head"><h1>${esc(t('nav.screen'))}</h1></div>
<div class="section"><div class="stage" id="stage">${stage}</div>${controls}</div>
<section class="section" aria-labelledby="mine"><h2 id="mine">${esc(t('screen.mine'))}</h2><div class="card settings"><div class="switch">${who}</div></div></section></div>`;
}
