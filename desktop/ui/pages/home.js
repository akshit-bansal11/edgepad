import { ago, blank, button, esc, icon, json, notices, pairing, phonePicture, size, t } from '../ui.js';

const LINK = { wifi: ['wifi', 'conn.wifi'], usb: ['usb', 'conn.usb'], bluetooth: ['bluetooth', 'conn.bluetooth'] };

const action = (glyph, label, go, cmd) =>
  `<button type="button" class="action" data-go="${go}"${cmd ? ` data-cmd="${json(cmd)}"` : ''}>${icon(glyph)}<span>${esc(label)}</span></button>`;

export const transferRow = (item) => {
  const what = item.failed ? t('files.failed') : item.direction === 'send' ? t('files.sent') : t('files.received');
  return `<li data-key="${item.id}"><span class="tile">${icon(item.direction === 'send' ? 'upload' : 'download')}</span><div class="grow"><p class="clip">${esc(item.name)}</p><p class="small ${item.failed ? 'bad' : 'dim'}">${esc(what)} · ${esc(size(item.size))} · ${esc(ago(item.ago))}</p></div>${button({ label: t('files.open'), glyph: 'file', cmd: { type: 'open', id: item.id }, kind: 'ghost', iconOnly: true, off: item.failed })}${button({ label: t('files.reveal'), glyph: 'folder-open', cmd: { type: 'reveal', id: item.id }, kind: 'ghost', iconOnly: true, off: item.failed })}</li>`;
};

export function home(state) {
  const { phone } = state;
  if (!phone) {
    return `<div class="page" data-key="home-none">${notices(state)}<div class="head" data-key="head"><h1>${esc(t('home.pairTitle'))}</h1></div>${pairing(state)}</div>`;
  }
  const [glyph, link] = LINK[phone.link];
  const recent = state.files.history.slice(0, 3);
  return `<div class="page" data-key="home">${notices(state)}
<div class="hero" data-key="hero">${phonePicture(t('home.phone'))}<div><h1>${esc(phone.name)}</h1><ul class="facts num">
<li>${icon(phone.charging ? 'battery-charging' : 'battery')}<span class="sr">${esc(t('home.battery'))}</span>${phone.battery}%</li>
<li>${icon(glyph)}${esc(t(link))}</li>
<li>${esc(t('home.delay', { ms: phone.delayMs }))}</li></ul></div></div>
<div class="actions">
${action('monitor', t('label.showScreen'), 'screen', { type: 'mirror', on: true })}
${action('camera', t('label.useCamera'), 'camera', { type: 'cameraLive', on: true })}
${action('send', t('home.send'), 'files', { type: 'sendFiles', paths: [] })}
${action('qr-code', t('label.pair'), 'devices/pair')}
</div>
<section class="section" aria-labelledby="recent"><h2 id="recent">${esc(t('home.recent'))}</h2>${
    recent.length ? `<ul class="card list">${recent.map(transferRow).join('')}</ul>` : blank('folder', t('files.none'))
  }</section></div>`;
}
