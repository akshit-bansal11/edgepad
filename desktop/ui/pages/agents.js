// Integrations and For developers. Both show the AI tools; developer mode decides whether they can be used.
import { blank, button, esc, t, toggle, word } from '../ui.js';

const STATES = {
  notConnected: 'agents.notConnected',
  connected: 'agents.connected',
  notFound: 'agents.notFound',
  updateCodex: 'agents.updateCodex',
  awaitingTrust: 'agents.awaitingTrust',
  manualSteps: 'agents.manualSteps',
};

/** "never", the time when it was today, else the day and month. */
function heard(seconds) {
  if (seconds === null) return t('agents.never');
  const at = new Date(seconds * 1000);
  return at.toDateString() === new Date().toDateString()
    ? at.toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit' })
    : at.toLocaleDateString(undefined, { day: 'numeric', month: 'short' });
}

function row(agent, view, developer) {
  const status = agent.busy
    ? t('agents.working')
    : t(STATES[agent.state] ?? 'agents.notConnected', { name: agent.name, when: heard(agent.lastHeard) });
  const dot = !agent.busy && agent.state === 'connected' ? '<span class="on-dot" aria-hidden="true"></span>' : '';
  const action = agent.connected
    ? button({ label: t('agents.disconnect'), cmd: { type: 'disconnectAgent', id: agent.id }, off: agent.busy || !developer })
    : button({ label: t('agents.connect'), cmd: { type: 'connectAgent', id: agent.id }, kind: 'primary', off: agent.busy || !developer });
  const how = !agent.connected && !agent.busy;
  const open = how && !!view.how[agent.id];
  const notes = agent.busy ? [] : [agent.state === 'awaitingTrust' ? t('agents.trust') : '', agent.restart ? t('agents.restart') : ''].filter(Boolean);
  const manual = !agent.busy && agent.commands.length > 0;
  return `<li data-key="${esc(agent.id)}"><div class="grow section">
<div class="row"><h2 class="grow">${esc(agent.name)}</h2>${action}</div>
<p class="row small dim" role="status">${dot}<span>${esc(status)}</span>${how ? `<button type="button" class="btn ghost" data-how="${esc(agent.id)}" aria-expanded="${open}"${developer ? '' : ' disabled'} aria-label="${esc(t('agents.howName', { name: agent.name }))}">${esc(t('agents.how'))}</button>` : ''}</p>
${open ? `<p class="small steps">${esc(agent.steps)}</p>` : ''}
${notes.map((note) => `<p class="small">${esc(note)}</p>`).join('')}
${manual ? `<pre class="commands">${esc(agent.commands.join('\n'))}</pre><div>${button({ label: t('agents.copy'), glyph: 'clipboard', cmd: { type: 'copyAgentCommands', id: agent.id }, off: !developer })}</div>` : ''}
</div></li>`;
}

function agents(state, view) {
  const list = state.integrations.agents;
  const developer = state.settings.switches.developer;
  return `<section class="section" data-key="ai" aria-labelledby="ai"><h2 id="ai">${esc(t('agents.ai'))}</h2>${
    list.length ? `<ul class="card list">${list.map((a) => row(a, view, developer)).join('')}</ul>` : blank('plug', t('agents.none'))
  }</section>`;
}

const needDeveloper = () => `<p data-key="need"><strong>${esc(t('agents.needDeveloper'))}</strong></p>`;

export function integrations(state, view) {
  const on = state.integrations.stats;
  return `<div class="page" data-key="integrations"><div class="head"><h1>${esc(t('nav.integrations'))}</h1></div>
${word(t('agents.intro'))}
<div class="card settings" data-key="stats"><label class="switch"><span>${esc(t('agents.stats'))}</span><input type="checkbox" role="switch" data-stats${on ? ' checked' : ''}></label></div>
${state.settings.switches.developer ? '' : `${needDeveloper()}<div data-key="go">${button({ label: t('nav.developers'), go: 'developers' })}</div>`}
${agents(state, view)}</div>`;
}

export function developers(state, view) {
  return `<div class="page" data-key="developers"><div class="head"><h1>${esc(t('nav.developers'))}</h1></div>
${word(t('agents.subtitle'))}
<div class="card settings" data-key="switch">${toggle(state, 'developer', t('settings.developer'))}</div>
${state.settings.switches.developer ? '' : needDeveloper()}
${agents(state, view)}</div>`;
}

/** The two events of these pages that are not plain commands. */
export function agentEvents(view, send, render) {
  document.addEventListener('click', (event) => {
    const id = event.target.closest('[data-how]')?.dataset.how;
    if (!id) return;
    view.how[id] = !view.how[id];
    render();
  });
  document.addEventListener('change', ({ target }) => {
    if (target.dataset.stats !== undefined) send({ type: 'setStats', on: target.checked });
  });
}
