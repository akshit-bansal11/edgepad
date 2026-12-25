import { blank, button, esc, icon, size, t } from '../ui.js';
import { transferRow } from './home.js';

const WHY = {
  refused: 'why.refused',
  damaged: 'why.damaged',
  writeFailed: 'why.writeFailed',
  busy: 'why.busy',
  timedOut: 'why.timedOut',
  linkLost: 'why.linkLost',
  unreadable: 'why.unreadable',
  cancelled: 'why.cancelled',
  notSent: 'why.notSent',
  stopped: 'why.stopped',
  noPhone: 'why.noPhone',
};

function running(item) {
  const facts = [
    `${size(item.done)} / ${size(item.size)}`,
    item.total > 1 ? t('files.count', { index: item.index, total: item.total }) : '',
    item.paused || item.finished ? '' : t('files.speed', { speed: size(item.bytesPerSecond) }),
    item.paused ? t('files.paused') : '',
    item.cancelling ? t('files.cancelling') : '',
    item.finished ? t('files.finished') : '',
  ].filter(Boolean);
  const controls = item.finished
    ? ''
    : `${button({ label: item.paused ? t('files.resume') : t('files.pause'), glyph: item.paused ? 'play' : 'pause', cmd: { type: 'pauseTransfer', id: item.id, paused: !item.paused }, kind: 'ghost', iconOnly: true, off: item.cancelling })}${button({ label: t('files.stop'), glyph: 'x', cmd: { type: 'stopTransfer', id: item.id }, kind: 'ghost', iconOnly: true, off: item.cancelling })}`;
  const failed = item.failed
    .map((f) => `<li><span class="grow clip">${esc(f.name)}</span><span class="small bad">${esc(WHY[f.why] ? t(WHY[f.why]) : f.why)}</span></li>`)
    .join('');
  const retry = item.canRetry ? button({ label: t('files.retry'), glyph: 'refresh-cw', cmd: { type: 'retryTransfer' } }) : '';
  return `<li data-key="${item.id}"><span class="tile">${icon(item.direction === 'send' ? 'upload' : 'download')}</span><div class="grow"><p class="clip">${esc(item.name)}</p><progress max="100" value="${item.percent}" aria-label="${esc(item.name)}"></progress><p class="small dim num">${esc(facts.join(' · '))}</p>${failed ? `<ul class="failed">${failed}</ul>` : ''}</div>${retry}${controls}</li>`;
}

export function files(state) {
  const { transfers, history, dragging } = state.files;
  const off = !state.phone;
  const title = off ? t('state.noPhone') : t('files.drop', { name: state.phone.name });
  const card = button({ label: t('files.card'), cmd: { type: 'showTransfers' }, kind: 'ghost' });
  return `<div class="page" data-key="files"><div class="head"><h1>${esc(t('nav.files'))}</h1></div>
<div class="drop${dragging ? ' over' : ''}">${icon(off ? 'unplug' : 'folder-up')}<h2>${esc(title)}</h2><div class="row">${button({ label: t('home.send'), glyph: 'file', cmd: { type: 'sendFiles', paths: [] }, kind: 'primary', off })}${button({ label: t('files.sendFolder'), glyph: 'folder', cmd: { type: 'sendFolder' }, off })}</div></div>
${transfers.length ? `<section class="section" data-key="running" aria-labelledby="running"><div class="head"><h2 id="running">${esc(t('files.running'))}</h2>${card}</div><ul class="card list">${transfers.map(running).join('')}</ul></section>` : ''}
<section class="section" data-key="history" aria-labelledby="history"><h2 id="history">${esc(t('files.history'))}</h2>${
    history.length ? `<ul class="card list">${history.map(transferRow).join('')}</ul>` : blank('folder', t('files.none'))
  }</section></div>`;
}
