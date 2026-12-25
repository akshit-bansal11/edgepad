import { blank, button, esc, notices, select, t, toggle } from '../ui.js';

const GROUPS = [
  ['general', 'settings.general', [
    ['startWithWindows', 'settings.startWithWindows'],
    ['dropCircle', 'settings.dropCircle'],
    ['contextMenu', 'settings.contextMenu'],
  ]],
  ['connections', 'label.connections', [
    ['wifiUsb', 'label.wifiUsb'],
    ['wake', 'settings.wake'],
    ['remoteAccess', 'settings.remoteAccess'],
  ]],
  ['clipboard', 'label.clipboard', [
    ['shareClipboard', 'label.shareClipboard'],
    ['clipboardShortcut', 'settings.clipboardShortcut'],
  ]],
  ['notifications', 'label.notifications', [
    ['phoneNotifications', 'label.phoneNotifications'],
    ['transferNotices', 'label.transferNotices'],
    ['laptopNotifications', 'label.laptopNotifications'],
  ]],
  ['integrations', 'settings.integrations', [
    ['claudePrompts', 'settings.claudePrompts'],
    ['github', 'settings.github'],
    ['aiLimits', 'settings.aiLimits'],
  ]],
  ['developers', 'settings.developers', []],
  ['updates', 'settings.updates', [['autoUpdate', 'settings.autoUpdate']]],
  ['about', 'settings.about', []],
];

const SCENES = [
  ['connected', 'settings.sceneConnected'],
  ['viewed', 'settings.sceneViewed'],
  ['attention', 'settings.sceneAttention'],
  ['empty', 'settings.sceneEmpty'],
  ['disconnected', 'settings.sceneDisconnected'],
  ['loading', 'settings.sceneLoading'],
  ['error', 'settings.sceneError'],
];

const line = (label, value) => `<div class="switch"><span>${esc(label)}</span>${value}</div>`;

/** A row with one button: [text to search, html]. */
const press = (key, command, glyph) => [t(key), line(t(key), button({ label: t('common.open'), glyph, cmd: command }))];

/** The rows of a group that are not plain switches: [text to search, html]. */
function extras(state, id) {
  const s = state.settings;
  switch (id) {
    case 'general':
      return [
        [t('settings.theme'), select(t('settings.theme'), 'setTheme', 'theme', s.theme, [['system', t('settings.system')], ['light', t('settings.light')], ['dark', t('settings.dark')]])],
        [t('settings.language'), select(t('settings.language'), 'setLanguage', 'language', s.language, [['en', t('settings.english')]])],
        press('settings.stats', { type: 'openLink', link: 'stats' }, 'info'),
      ];
    case 'connections':
      return [[t('settings.firewall'), line(t('settings.firewall'), `<span class="dim">${esc(s.firewallOpen ? t('settings.allowed') : t('settings.blocked'))}</span>`)]];
    case 'developers':
      return [
        [t('settings.scene'), select(t('settings.scene'), 'setScenario', 'scenario', s.scenario, SCENES.map(([v, key]) => [v, t(key)]))],
        press('settings.log', { type: 'openLink', link: 'log' }, 'file'),
      ];
    case 'updates':
      return [[t('label.checkNow'), line(t('settings.version', { version: s.version }), button({ label: t('label.checkNow'), glyph: 'refresh-cw', cmd: { type: 'checkUpdates' } }))]];
    case 'about':
      return [
        press('settings.docs', { type: 'openLink', link: 'docs' }, 'info'),
        press('settings.discord', { type: 'openLink', link: 'discord' }, 'info'),
        press('settings.support', { type: 'openLink', link: 'support' }, 'send'),
        [t('settings.licence'), line(t('settings.licence'), `<span class="dim">${esc(t('settings.mit'))}</span>`)],
        [t('settings.credits'), line(t('settings.credits'), `<span class="dim">${esc(t('settings.creditList'))}</span>`)],
      ];
    default:
      return [];
  }
}

export function settings(state, view) {
  const needle = view.search.trim().toLowerCase();
  const groups = GROUPS.map(([id, title, switches]) => {
    const whole = t(title).toLowerCase().includes(needle);
    const rows = [...switches.map(([key, label]) => [t(label), toggle(state, key, t(label))]), ...extras(state, id)]
      .filter(([text]) => whole || text.toLowerCase().includes(needle))
      .map(([, html]) => html);
    return rows.length
      ? `<section class="section" data-key="${id}" aria-labelledby="set-${id}"><h2 id="set-${id}">${esc(t(title))}</h2><div class="card settings">${rows.join('')}</div></section>`
      : '';
  }).join('');
  return `<div class="page" data-key="settings"><div class="head"><h1>${esc(t('nav.settings'))}</h1></div>
<input class="field" type="search" data-draft="search" value="${esc(view.search)}" placeholder="${esc(t('settings.search'))}" aria-label="${esc(t('settings.search'))}">
${notices(state)}${groups || blank('search', t('common.noMatch'))}</div>`;
}
