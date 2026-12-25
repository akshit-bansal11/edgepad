import { ago, blank, button, esc, icon, pairing, select, t, toggle } from '../ui.js';

export function devices(state) {
  const pair = button({ label: t('label.pair'), glyph: 'qr-code', act: { do: 'dialog', dialog: { kind: 'pair' } }, kind: 'primary' });
  const rows = state.devices
    .map((d) => {
      const connected = state.phone && d.ago === 0;
      return `<li data-key="${d.id}"><span class="tile">${icon('smartphone')}</span><div class="grow"><p class="clip">${esc(d.name)}</p><p class="small dim">${esc(connected ? t('devices.connected') : t('devices.seen', { when: ago(d.ago) }))}</p></div>${button({ label: t('devices.rename'), glyph: 'pencil', act: { do: 'dialog', dialog: { kind: 'rename', id: d.id, name: d.name } }, kind: 'ghost', iconOnly: true })}${button({ label: t('common.remove'), glyph: 'trash', act: { do: 'dialog', dialog: { kind: 'remove', id: d.id } }, kind: 'ghost danger', iconOnly: true })}</li>`;
    })
    .join('');
  const levels = [
    [1, t('devices.level1')],
    [2, t('devices.level2')],
    [3, t('devices.level3')],
  ];
  return `<div class="page" data-key="devices"><div class="head"><h1>${esc(t('nav.devices'))}</h1>${pair}</div>
${rows ? `<ul class="card list">${rows}</ul>` : blank('smartphone', t('devices.none'))}
<div class="card settings">${select(t('devices.security'), 'setSecurity', 'level', state.settings.security, levels)}${toggle(state, 'qrPairing', t('devices.qrPairing'))}${toggle(state, 'secondPlayer', t('label.secondPlayer'))}</div></div>`;
}

const frame = (title, content, buttons) => `<h2 id="dialog-title">${esc(title)}</h2>${content}<div class="end">${buttons}</div>`;

/** The content of the one dialog, or null when what it was about is gone. */
export function deviceDialog(state, open) {
  const cancel = button({ label: t('common.cancel'), act: { do: 'close' } });
  if (open.kind === 'pair') {
    return frame(t('label.pair'), pairing(state), button({ label: t('common.close'), act: { do: 'close' }, kind: 'primary' }));
  }
  const remove = (label, command) => button({ label, act: { do: 'confirm', command }, kind: 'danger' });
  if (open.kind === 'deleteMacro') {
    const item = state.macros.find((m) => m.id === open.id);
    return item && frame(t('macros.deleteTitle', { name: item.name }), `<p>${esc(t('macros.deleteBody'))}</p>`, cancel + remove(t('common.delete'), { type: 'deleteMacro', id: item.id }));
  }
  const device = state.devices.find((d) => d.id === open.id);
  if (!device) return null;
  if (open.kind === 'rename') {
    return frame(t('devices.rename'), `<label class="stack">${esc(t('devices.name'))}<input class="field" data-draft="deviceName" value="${esc(open.name)}"></label>`, cancel + button({ label: t('common.save'), act: { do: 'rename' }, kind: 'primary' }));
  }
  return frame(t('devices.removeTitle', { name: device.name }), `<p>${esc(t('devices.removeBody'))}</p>`, cancel + remove(t('common.remove'), { type: 'removeDevice', id: device.id }));
}
