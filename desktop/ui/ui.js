// Small pieces every page uses. Pages are functions from (state, view) to HTML; app.js patches the DOM.
import { ICONS } from './icons.js';

let own = {};
let strings = {};
let locale = 'en';

export async function loadStrings(language) {
  own = await (await fetch(`strings/${language}.json`)).json();
  strings = own;
  locale = language;
}

/**
 * The engine's words, in the user's language, go before the page's file for that language, and English stands in
 * for whatever neither has. The engine says which language it is.
 */
export async function useStrings(table, rtl) {
  const code = table['common.language'] ?? 'en';
  // A language without a file is shown in English.
  const file = code === 'en' ? {} : await fetch(`strings/${code}.json`).then((r) => r.json()).catch(() => ({}));
  strings = { ...own, ...file, ...table };
  locale = code;
  document.documentElement.lang = code;
  document.documentElement.dir = rtl ? 'rtl' : 'ltr';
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

/** A stand-in for the phone's picture until the engine supplies one. */
export const phonePicture = (label) => {
  const apps = Array.from({ length: 16 }, (_, i) => `<rect x="${10 + (i % 4) * 22}" y="${66 + Math.floor(i / 4) * 24}" width="14" height="14" rx="4" fill="${i % 5 === 0 ? 'var(--accent)' : 'var(--edge)'}"/>`).join('');
  return `<div class="handset"><svg viewBox="0 0 100 210" role="img" aria-label="${esc(label)}"><rect width="100" height="210" fill="var(--faint)"/><rect x="28" y="24" width="44" height="14" rx="4" fill="var(--ink)"/><rect x="36" y="44" width="28" height="5" rx="2" fill="var(--dim)"/>${apps}<rect x="10" y="182" width="80" height="18" rx="9" fill="var(--card)"/></svg></div>`;
};

/** Only the sample engine names a scenario. */
export const isSample = (state) => state.settings.scenario !== undefined;

export const line = (label, value) => `<div class="switch"><span>${esc(label)}</span>${value}</div>`;

export const word = (text) => `<span class="dim">${esc(text)}</span>`;

/** Pictures need the network; Bluetooth is too slow for them. */
export const canShow = (state) => state.phone?.link === 'network';

const MEDIA = {
  asking: 'media.asking',
  starting: 'media.starting',
  denied: 'media.denied',
  locked: 'media.locked',
  error: 'media.error',
  waiting: 'media.waiting',
  lost: 'media.lost',
  broken: 'media.broken',
};

/** Every state of a picture that is neither off nor live, with the way on. */
export const waiting = (status, start, stop) => {
  const failed = ['denied', 'locked', 'error', 'lost', 'broken'].includes(status);
  const actions = failed
    ? button({ label: t('common.retry'), glyph: 'refresh-cw', cmd: start, kind: 'primary' })
    : button({ label: t('common.cancel'), cmd: stop });
  return `<div role="status" data-key="${status}">${blank(failed ? 'circle-alert' : 'smartphone', t(MEDIA[status]), actions)}</div>`;
};

/** The same things the top of the tray menu says, each with its fix. */
export const notices = (state) => {
  const a = state.alerts;
  const row = (key, what, buttons) => `<li data-key="${key}">${icon(key === 'update' ? 'download' : 'circle-alert')}<p class="grow">${esc(what)}</p>${buttons}</li>`;
  const fix = (key, what, label, cmd) => row(key, what, button({ label, cmd }));
  const rows = [];
  if (a.update) {
    const off = a.update.installing;
    rows.push(row('update', t('tray.update', { name: a.update.version }), `${button({ label: t('tray.skip'), cmd: { type: 'updateSkip' }, kind: 'ghost', off })}${button({ label: t('tray.later'), cmd: { type: 'updateLater' }, kind: 'ghost', off })}${button({ label: a.update.label, cmd: { type: 'installUpdate' }, kind: 'primary', off })}`));
  }
  if (a.networkProblem) rows.push(fix('network', a.networkProblem, t('alert.networkFix'), { type: 'openLink', what: 'log' }));
  if (a.firewall) rows.push(fix('firewall', t('alert.firewall'), t('tray.firewall'), { type: 'allowFirewall' }));
  if (a.bluetoothHint) rows.push(fix('bluetooth', t('alert.bluetooth'), t('tray.bluetooth'), { type: 'openLink', what: 'bluetooth' }));
  if (a.restartAdmin) rows.push(fix('admin', t('alert.admin'), t('tray.admin'), { type: 'restartAsAdministrator' }));
  if (a.driverMissing) rows.push(fix('driver', t('alert.driver'), t('alert.getDriver'), { type: 'openLink', what: 'drivers' }));
  return rows.length ? `<ul class="card list notice" data-key="notices">${rows.join('')}</ul>` : '';
};
