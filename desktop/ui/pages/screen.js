import { blank, button, esc, phonePicture, t, toggle } from '../ui.js';

export function screen(state) {
  const { phone } = state;
  const on = state.screen.mirroring && phone;
  const onTop = state.settings.switches.keepOnTop;
  let stage;
  if (!phone) stage = blank('unplug', t('state.noPhone'), button({ label: t('label.pair'), go: 'devices/pair', kind: 'primary' }));
  else if (on) stage = phonePicture(t('screen.picture', { name: phone.name }));
  else stage = blank('monitor', t('screen.off'), button({ label: t('screen.start'), glyph: 'play', cmd: { type: 'mirror', on: true }, kind: 'primary' }));
  const controls = on
    ? `<div class="row">${button({ label: t('screen.stop'), glyph: 'square', cmd: { type: 'mirror', on: false } })}${button({ label: t('screen.full'), glyph: 'maximize', act: { do: 'fullscreen' } })}${button({ label: t('screen.onTop'), glyph: 'pin', cmd: { type: 'setSwitch', key: 'keepOnTop', on: !onTop }, pressed: onTop })}</div>`
    : '';
  const { viewer } = state.screen;
  const who = viewer
    ? `<span class="live-dot"></span><p class="grow">${esc(t('screen.viewing', { name: viewer }))}</p>${button({ label: t('screen.stopViewing'), cmd: { type: 'stopViewing' }, kind: 'danger' })}`
    : `<p class="dim">${esc(t('screen.nobody'))}</p>`;
  return `<div class="page" data-key="screen"><div class="head"><h1>${esc(t('nav.screen'))}</h1></div>
<div class="section"><div class="stage" id="stage">${stage}</div>${controls}</div>
<section class="section" aria-labelledby="mine"><h2 id="mine">${esc(t('screen.mine'))}</h2><div class="card settings"><div class="switch">${who}</div>${toggle(state, 'allowViewing', t('screen.allow'))}</div></section></div>`;
}
