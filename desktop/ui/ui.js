// Small pieces every page uses. Pages are functions from (state, view) to HTML; app.js patches the DOM.
import { ICONS } from './icons.js';

let strings = {};
let locale = 'en';

export async function loadStrings(language) {
  strings = await (await fetch(`strings/${language}.json`)).json();
  locale = language;
}

export const t = (key, vars = {}) => (strings[key] ?? key).replace(/\{(\w+)\}/g, (all, name) => vars[name] ?? all);

export const esc = (value) =>
  String(value).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);

export const icon = (name) => `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true">${ICONS[name] ?? ''}</svg>`;

export const json = (value) => esc(JSON.stringify(value));

/** A button. `cmd` goes to the engine, `act` stays in the page, `go` opens another page. */
export function button({ label, glyph, cmd, act, go, kind = '', off = false, pressed, iconOnly = false }) {
  const attrs = [
    'type="button"',
    `class="btn ${kind}${iconOnly ? ' round' : ''}"`,
    cmd ? `data-cmd="${json(cmd)}"` : '',
    act ? `data-act="${json(act)}"` : '',
    go ? `data-go="${go}"` : '',
    off ? 'disabled' : '',
    pressed === undefined ? '' : `aria-pressed="${pressed}"`,
    iconOnly ? `aria-label="${esc(label)}" title="${esc(label)}"` : '',
  ].join(' ');
  return `<button ${attrs}>${glyph ? icon(glyph) : ''}${iconOnly ? '' : esc(label)}</button>`;
}

export const toggle = (state, key, label) =>
  `<label class="switch" data-key="${key}"><span>${esc(label)}</span><input type="checkbox" role="switch" data-switch="${key}"${
    state.settings.switches[key] ? ' checked' : ''
  }></label>`;

export const select = (label, command, field, value, options) =>
  `<label class="switch"><span>${esc(label)}</span><select class="field" data-change="${command}" data-field="${field}">${options
    .map(([v, text]) => `<option value="${v}"${v === value ? ' selected' : ''}>${esc(text)}</option>`)
    .join('')}</select></label>`;

export const blank = (glyph, title, action = '') => `<div class="blank">${icon(glyph)}<h2>${esc(title)}</h2>${action}</div>`;

export const size = (bytes) => {
  const units = ['kilobyte', 'megabyte', 'gigabyte'];
  let value = bytes / 1000;
  let unit = 0;
  while (value >= 1000 && unit < units.length - 1) {
    value /= 1000;
    unit += 1;
  }
  return new Intl.NumberFormat(locale, { style: 'unit', unit: units[unit], maximumFractionDigits: 1 }).format(value);
};

export const ago = (seconds) => {
  const [value, unit] =
    seconds < 3600 ? [Math.round(seconds / 60), 'minute'] : seconds < 86400 ? [Math.round(seconds / 3600), 'hour'] : [Math.round(seconds / 86400), 'day'];
  return new Intl.RelativeTimeFormat(locale, { numeric: 'auto' }).format(-value, unit);
};

export const clock = (seconds) => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;

const qr = (rows, label) => {
  const path = rows.flatMap((row, y) => [...row].map((bit, x) => (bit === '1' ? `M${x} ${y}h1v1h-1z` : ''))).join('');
  return `<svg class="qr" viewBox="0 0 ${rows.length} ${rows.length}" role="img" aria-label="${esc(label)}"><path d="${path}"/></svg>`;
};

/** A stand-in for the phone's picture until the engine supplies one. */
export const phonePicture = (label) => {
  const apps = Array.from({ length: 16 }, (_, i) => `<rect x="${10 + (i % 4) * 22}" y="${66 + Math.floor(i / 4) * 24}" width="14" height="14" rx="4" fill="${i % 5 === 0 ? 'var(--accent)' : 'var(--edge)'}"/>`).join('');
  return `<div class="handset"><svg viewBox="0 0 100 210" role="img" aria-label="${esc(label)}"><rect width="100" height="210" fill="var(--faint)"/><rect x="28" y="24" width="44" height="14" rx="4" fill="var(--ink)"/><rect x="36" y="44" width="28" height="5" rx="2" fill="var(--dim)"/>${apps}<rect x="10" y="182" width="80" height="18" rx="9" fill="var(--card)"/></svg></div>`;
};

/** The QR code and the PIN: on Home with no phone, and in the pairing dialog. */
export const pairing = (state) =>
  `<div class="pair">${state.settings.switches.qrPairing ? qr(state.pairing.qr, t('devices.qr')) : ''}<div class="section">${
    state.settings.switches.qrPairing ? `<h2>${esc(t('devices.scan'))}</h2><p class="dim">${esc(t('devices.orPin'))}</p>` : `<h2>${esc(t('devices.typePin'))}</h2>`
  }<p class="pin num">${esc(state.pairing.pin)}</p>${button({ label: t('devices.newPin'), glyph: 'refresh-cw', cmd: { type: 'newPin' } })}</div></div>`;

const PROBLEMS = {
  network: ['label.fixNetwork', 'label.fixNetworkShort'],
  firewall: ['label.firewallProblem', 'label.fixFirewall'],
  bluetooth: ['label.bluetoothProblem', 'label.fixBluetooth'],
  admin: ['label.adminProblem', 'label.fixAdmin'],
};

/** The same things the top of the tray menu says, each with its fix. */
export const notices = (state) => {
  const rows = state.notices.problems.map((problem) => {
    const [what, fix] = PROBLEMS[problem];
    return `<li data-key="${problem}">${icon('circle-alert')}<p class="grow">${esc(t(what))}</p>${button({ label: t(fix), cmd: { type: 'fixProblem', problem } })}</li>`;
  });
  const version = state.notices.update;
  if (version) {
    rows.unshift(`<li data-key="update">${icon('download')}<p class="grow">${esc(t('tray.update', { name: version }))}</p>${button({ label: t('label.skip'), cmd: { type: 'skipUpdate' }, kind: 'ghost' })}${button({ label: t('label.later'), cmd: { type: 'laterUpdate' }, kind: 'ghost' })}${button({ label: t('label.install', { name: version }), cmd: { type: 'installUpdate' }, kind: 'primary' })}</li>`);
  }
  return rows.length ? `<ul class="card list notice" data-key="notices">${rows.join('')}</ul>` : '';
};
