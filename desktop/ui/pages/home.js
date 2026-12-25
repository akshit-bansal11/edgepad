import { ago, blank, button, canShow, esc, icon, json, notices, phonePicture, size, t } from '../ui.js';

const LINK = { network: ['wifi', 'conn.network'], bluetooth: ['bluetooth', 'conn.bluetooth'] };

const action = (glyph, label, go, cmd, off = false) =>
  `<button type="button" class="action" data-go="${go}"${cmd ? ` data-cmd="${json(cmd)}"` : ''}${off ? ' disabled' : ''}>${icon(glyph)}<span>${esc(label)}</span></button>`;

export const transferRow = (item) => {
  const what = item.failed ? t('files.failed') : item.direction === 'send' ? t('files.sent') : t('files.received');
  return `<li data-key="h${item.id}"><span class="tile">${icon(item.direction === 'send' ? 'upload' : 'download')}</span><div class="grow"><p class="clip">${esc(item.name)}</p><p class="small ${item.failed ? 'bad' : 'dim'}">${esc(what)} · ${esc(size(item.size))} · ${esc(ago(item.ago))}</p></div>${button({ label: t('files.reveal'), glyph: 'folder-open', cmd: { type: 'reveal', id: item.id }, kind: 'ghost', iconOnly: true, off: item.failed })}</li>`;
};

export function home(state) {
  const { phone, status } = state;
  const problem = status.problem ? `<p class="bad" data-key="status" role="status">${esc(status.text)}</p>` : '';
  if (!phone) {
    return `<div class="page" data-key="home-none">${notices(state)}<div class="head" data-key="head"><h1>${esc(t('home.pairTitle'))}</h1></div>${problem}${blank('qr-code', status.text, button({ label: t('tray.pair'), glyph: 'qr-code', go: 'devices/pair', kind: 'primary' }))}</div>`;
  }
  const [glyph, link] = LINK[phone.link];
  const facts = [
    phone.battery === null ? '' : `<li>${icon(phone.charging ? 'battery-charging' : 'battery')}<span class="sr">${esc(t('home.battery'))}</span>${phone.battery}%</li>`,
    `<li>${icon(glyph)}${esc(t(link))}</li>`,
    phone.delayMs === null ? '' : `<li>${esc(t('home.delay', { ms: phone.delayMs }))}</li>`,
  ].join('');
  const recent = state.files.history.slice(0, 3);
  const off = !canShow(state);
  const history = state.settings.switches.shareClipboard
    ? button({ label: t('tray.history'), glyph: 'clipboard', cmd: { type: 'showClipboard' }, kind: 'ghost' })
    : '';
  return `<div class="page" data-key="home">${notices(state)}
<div class="hero" data-key="hero">${phonePicture(t('home.phone'))}<div><h1>${esc(phone.name)}</h1><ul class="facts num">${facts}</ul></div></div>
${problem}
<div class="actions" data-key="actions">
${action('monitor', t('tray.showScreen'), 'screen', { type: 'mirror', on: true }, off)}
${action('camera', t('tray.useCamera'), 'camera', { type: 'cameraLive', on: true, facing: state.camera.facing }, off)}
${action('send', t('home.send'), 'files', { type: 'sendFiles', paths: [] })}
${action('qr-code', t('tray.pair'), 'devices/pair')}
</div>
<section class="section" data-key="recent" aria-labelledby="recent"><div class="head"><h2 id="recent">${esc(t('home.recent'))}</h2>${history}</div>${
    recent.length ? `<ul class="card list">${recent.map(transferRow).join('')}</ul>` : blank('folder', t('files.none'))
  }</section></div>`;
}
