import { blank, button, esc, icon, size, t } from '../ui.js';
import { transferRow } from './home.js';

const running = (item) =>
  `<li data-key="${item.id}"><span class="tile">${icon(item.direction === 'send' ? 'upload' : 'download')}</span><div class="grow"><p class="clip">${esc(item.name)}</p><progress max="${item.size}" value="${item.done}" aria-label="${esc(item.name)}"></progress><p class="small dim num">${esc(size(item.done))} / ${esc(size(item.size))}${item.paused ? ` · ${esc(t('files.paused'))}` : ''}</p></div>${button({ label: item.paused ? t('files.resume') : t('files.pause'), glyph: item.paused ? 'play' : 'pause', cmd: { type: 'pauseTransfer', id: item.id, paused: !item.paused }, kind: 'ghost', iconOnly: true })}${button({ label: t('files.stop'), glyph: 'x', cmd: { type: 'stopTransfer', id: item.id }, kind: 'ghost', iconOnly: true })}</li>`;

export function files(state) {
  const { transfers, history, dragging } = state.files;
  const off = !state.phone;
  const title = off ? t('state.noPhone') : t('files.drop', { name: state.phone.name });
  return `<div class="page" data-key="files"><div class="head"><h1>${esc(t('nav.files'))}</h1></div>
<div class="drop${dragging ? ' over' : ''}">${icon(off ? 'unplug' : 'folder-up')}<h2>${esc(title)}</h2><div class="row">${button({ label: t('home.send'), glyph: 'file', cmd: { type: 'sendFiles', paths: [] }, kind: 'primary', off })}${button({ label: t('files.sendFolder'), glyph: 'folder', cmd: { type: 'sendFolder' }, off })}</div></div>
${transfers.length ? `<section class="section" data-key="running" aria-labelledby="running"><h2 id="running">${esc(t('files.running'))}</h2><ul class="card list">${transfers.map(running).join('')}</ul></section>` : ''}
<section class="section" data-key="history" aria-labelledby="history"><h2 id="history">${esc(t('files.history'))}</h2>${
    history.length ? `<ul class="card list">${history.map(transferRow).join('')}</ul>` : blank('folder', t('files.none'))
  }</section></div>`;
}
