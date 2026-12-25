import { ago, blank, button, clock, esc, icon, line, select, t, toggle, word } from '../ui.js';

const LEVELS = ['devices.level1', 'devices.level2', 'devices.level3'];

function security(state, view) {
  const s = state.security;
  if (!s.open) {
    return `<div class="card settings">${line(t('devices.level'), `<span class="row">${word(t(LEVELS[s.level - 1] ?? LEVELS[0]))}${button({ label: t('devices.change'), cmd: { type: 'openSecurity' } })}</span>`)}</div>`;
  }
  const level = view.level ?? s.level;
  const pin = s.pinStaged ? t('devices.pinStaged') : s.pinSet ? t('devices.pinSet') : t('devices.pinNone');
  return `<p class="dim" data-key="held" role="status">${esc(t('devices.held'))}</p><div class="card settings" data-key="open">
<label class="switch"><span>${esc(t('devices.level'))}</span><select class="field" data-level>${LEVELS.map((key, i) => `<option value="${i + 1}"${i + 1 === level ? ' selected' : ''}>${esc(t(key))}</option>`).join('')}</select></label>
${line(pin, button({ label: s.pinSet || s.pinStaged ? t('devices.changePin') : t('devices.setPin'), glyph: 'key', cmd: { type: 'choosePin' } }))}
<div class="switch"><span class="row">${button({ label: t('devices.forgetAll'), cmd: { type: 'forgetAll' }, kind: 'ghost danger' })}${button({ label: t('devices.reset'), cmd: { type: 'resetSecurity' }, kind: 'ghost danger' })}</span><span class="row">${button({ label: t('common.save'), cmd: { type: 'saveSecurity', level }, kind: 'primary' })}${button({ label: t('devices.done'), cmd: { type: 'closeSecurity' } })}</span></div></div>`;
}

export function devices(state, view) {
  const { open } = state.security;
  const pair = button({ label: t('tray.pair'), glyph: 'qr-code', act: { do: 'pair' }, kind: 'primary' });
  const rows = state.devices
    .map((d) => {
      const seen = d.connected ? t('devices.connected') : d.ago === null ? '' : t('devices.seen', { when: ago(d.ago) });
      const forget = open ? button({ label: t('devices.forget'), glyph: 'trash', cmd: { type: 'forgetDevice', id: d.id }, kind: 'ghost danger', iconOnly: true }) : '';
      return `<li data-key="${esc(d.id)}"><span class="tile">${icon('smartphone')}</span><div class="grow"><p class="clip">${esc(d.name)}</p><p class="small dim">${esc([d.way, seen].filter(Boolean).join(' · '))}</p></div>${forget}</li>`;
    })
    .join('');
  const remote = line(t('devices.remote'), `<span class="row">${word(state.settings.remoteAccess ? t('devices.on') : t('devices.off'))}${button({ label: t('devices.setUp'), cmd: { type: 'changeRemote' } })}</span>`);
  return `<div class="page" data-key="devices"><div class="head"><h1>${esc(t('nav.devices'))}</h1>${pair}</div>
${rows ? `<ul class="card list">${rows}</ul>` : blank('smartphone', t('devices.none'))}
<section class="section" data-key="security" aria-labelledby="security"><h2 id="security">${esc(t('devices.security'))}</h2>${security(state, view)}</section>
<section class="section" data-key="connections" aria-labelledby="connections"><h2 id="connections">${esc(t('devices.connections'))}</h2><div class="card settings">${toggle(state, 'wifiUsb', t('tray.wifiUsb'))}${toggle(state, 'qrPairing', t('devices.qrPairing'))}${toggle(state, 'secondPlayer', t('tray.secondPlayer'))}${toggle(state, 'wake', t('devices.wake'))}${remote}</div></section></div>`;
}

const frame = (title, content, buttons) => `<h2 id="dialog-title">${esc(title)}</h2>${content}<div class="end">${buttons}</div>`;

const qr = (rows) => {
  const path = rows.flatMap((row, y) => [...row].map((bit, x) => (bit === '1' ? `M${x} ${y}h1v1h-1z` : ''))).join('');
  return `<svg class="qr" viewBox="0 0 ${rows.length} ${rows.length}" role="img" aria-label="${esc(t('devices.qr'))}"><path d="${path}"/></svg>`;
};

/** The content of the one dialog, or null when what it was about is gone. */
export function dialogContent(state, open) {
  if (open.kind === 'pair') {
    const { qr: rows, expiresIn, qrAllowed, listening } = state.pairing;
    const close = button({ label: t('common.close'), act: { do: 'close' }, kind: 'primary' });
    let body;
    if (rows.length) body = `<div class="pair">${qr(rows)}<p>${esc(t('devices.scan'))}</p>${expiresIn === null ? '' : `<p class="small dim num">${esc(t('devices.expires', { time: clock(expiresIn) }))}</p>`}</div>`;
    else if (!qrAllowed || !listening) body = `<p>${esc(t('devices.noQr'))}</p>`;
    else body = `<div class="pair" role="status"><p>${esc(t('devices.codeGone'))}</p>${button({ label: t('devices.newCode'), glyph: 'refresh-cw', cmd: { type: 'openPairing' } })}</div>`;
    return frame(t('tray.pair'), body, close);
  }
  if (open.kind === 'removeWebcam') {
    return frame(t('webcam.removeTitle'), `<p>${esc(t('webcam.removeBody'))}</p>`, button({ label: t('common.cancel'), act: { do: 'close' } }) + button({ label: t('webcam.remove'), act: { do: 'webcamRemove' }, kind: 'danger' }));
  }
  const item = state.macros.find((m) => m.id === open.id);
  return item && frame(t('macros.deleteTitle', { name: item.name }), `<p>${esc(t('macros.deleteBody'))}</p>`, button({ label: t('common.cancel'), act: { do: 'close' } }) + button({ label: t('common.delete'), act: { do: 'confirm', command: { type: 'deleteMacro', id: item.id } }, kind: 'danger' }));
}
