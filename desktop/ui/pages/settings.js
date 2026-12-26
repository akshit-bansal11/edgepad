import { blank, button, esc, isSample, line, notices, select, t, toggle, word } from '../ui.js';

// The languages the engine has words for.
const LANGUAGES = ['en', 'zh-Hans', 'es', 'hi', 'de', 'fr', 'pt-BR', 'ja', 'ar', 'ru', 'ko', 'it', 'nl', 'tr', 'pl'];

const SCENES = [
  ['connected', 'settings.sceneConnected'],
  ['viewed', 'settings.sceneViewed'],
  ['attention', 'settings.sceneAttention'],
  ['empty', 'settings.sceneEmpty'],
  ['disconnected', 'settings.sceneDisconnected'],
  ['loading', 'settings.sceneLoading'],
  ['error', 'settings.sceneError'],
];

// Each row is [text to search, html].
const sw = (state, key, label) => [t(label), toggle(state, key, t(label))];
const row = (label, value) => [label, line(label, value)];
const press = (label, text, glyph, cmd) => row(t(label), button({ label: t(text), glyph, cmd }));
const link = (label, what, glyph) => press(label, 'common.open', glyph, { type: 'openLink', what });

const language = (tag) => new Intl.DisplayNames([tag], { type: 'language' }).of(tag);

function groups(state) {
  const s = state.settings;
  const themes = [['system', t('settings.system')], ['light', t('settings.light')], ['dark', t('settings.dark')]];
  const languages = [['system', t('settings.system')], ...LANGUAGES.map((tag) => [tag, language(tag)])];
  return [
    ['general', '', 'settings.general', [
      sw(state, 'startWithWindows', 'settings.startWithWindows'),
      sw(state, 'dropCircle', 'settings.dropCircle'),
      sw(state, 'contextMenu', 'settings.contextMenu'),
      [t('settings.theme'), select(t('settings.theme'), 'setTheme', 'theme', s.theme, themes)],
      [t('settings.language'), select(t('settings.language'), 'setLanguage', 'language', s.language, languages)],
      row(t('settings.firewall'), s.firewallOpen ? word(t('settings.allowed')) : `<span class="row">${word(t('settings.blocked'))}${button({ label: t('tray.firewall'), cmd: { type: 'allowFirewall' } })}</span>`),
      ...(state.alerts.canRestartAdmin ? [press('alert.admin', 'tray.admin', 'shield', { type: 'restartAsAdministrator' })] : []),
    ]],
    ['clipboard', 'tray.clipboardGroup', 'tray.clipboardGroup', [
      sw(state, 'shareClipboard', 'tray.clipboard'),
      ...(s.switches.shareClipboard ? [press('tray.history', 'common.open', 'clipboard', { type: 'showClipboard' })] : []),
      row(t('settings.clipboardShortcut'), `<span class="row">${word(s.hotkey)}${s.hotkeyTaken ? `<span class="dim">${esc(t('settings.hotkeyTaken'))}</span>` : ''}${button({ label: t('devices.setUp'), cmd: { type: 'changeHotkey' } })}</span>`),
    ]],
    ['notifications', 'tray.notifications', 'tray.notifications', [
      sw(state, 'phoneNotifications', 'tray.notifyPhone'),
      sw(state, 'transferNotices', 'tray.notifyTransfer'),
      ...(s.laptopNotifyAvailable ? [sw(state, 'laptopNotifications', 'tray.notifyLaptop')] : []),
    ]],
    ['integrations', 'settings.integrations', 'settings.integrations', [
      row(t('settings.stats'), button({ label: t('common.open'), glyph: 'chart-column', go: 'integrations' })),
    ]],
    ['developers', 'settings.developers', 'settings.developers', [
      sw(state, 'developer', 'settings.developer'),
      row(t('settings.developers'), button({ label: t('common.open'), glyph: 'square-terminal', go: 'developers' })),
      link('settings.log', 'log', 'file'),
      ...(isSample(state) ? [[t('settings.scene'), select(t('settings.scene'), 'setScenario', 'scenario', s.scenario, SCENES.map(([v, key]) => [v, t(key)]))]] : []),
    ]],
    ['updates', 'settings.updates', 'settings.updates', [
      sw(state, 'autoUpdate', 'settings.autoUpdate'),
      [t('tray.check'), line(t('settings.version', { version: s.version }), button({ label: t('tray.check'), glyph: 'refresh-cw', cmd: { type: 'checkUpdates' } }))],
    ]],
    ['about', 'settings.about', 'settings.about', [
      link('settings.docs', 'docs', 'info'),
      link('settings.discord', 'discord', 'info'),
      link('settings.support', 'support', 'send'),
      row(t('settings.licence'), word(t('settings.mit'))),
      row(t('settings.credits'), word(t('settings.creditList'))),
    ]],
  ];
}

export function settings(state, view) {
  const needle = view.search.trim().toLowerCase();
  const html = groups(state)
    .map(([id, , title, rows]) => {
      const whole = t(title).toLowerCase().includes(needle);
      const shown = rows.filter(([text]) => whole || text.toLowerCase().includes(needle)).map(([, markup]) => markup);
      return shown.length
        ? `<section class="section" data-key="${id}" aria-labelledby="set-${id}"><h2 id="set-${id}">${esc(t(title))}</h2><div class="card settings">${shown.join('')}</div></section>`
        : '';
    })
    .join('');
  return `<div class="page" data-key="settings"><div class="head"><h1>${esc(t('nav.settings'))}</h1></div>
<input class="field" type="search" data-draft="search" value="${esc(view.search)}" placeholder="${esc(t('settings.search'))}" aria-label="${esc(t('settings.search'))}">
${notices(state)}${html || blank('search', t('common.noMatch'))}</div>`;
}
