// The browser's copy of core/src/sample_pages.rs: the macros' and agents' commands, on a copy of the state.
const bytes = (text) => new TextEncoder().encode(text).length;

function valid(items, folders, max) {
  const names = folders.map((f) => f.name.trim().toLowerCase());
  return (
    folders.length <= 12 &&
    items.length <= max &&
    folders.every((f, i) => names[i] && bytes(f.name) <= 16 && !f.name.includes('/') && names.indexOf(names[i]) === i) &&
    items.every((m) => bytes(m.name) <= 16 && m.target && m.target.length <= (m.kind === 'text' ? 1000 : 4096) && (m.folder === null || names.includes(m.folder.toLowerCase())))
  );
}

const pick = (s, what, value) => (s.macros.picked = { seq: (s.macros.picked?.seq ?? 0) + 1, what, value });

/** Changes `s` and returns the code of a refusal, or nothing. A command of no concern here changes nothing. */
export function runPageCommand(s, c) {
  if (c.type === 'saveMacros') {
    if (c.revision !== s.macros.revision) return 'conflict';
    if (!valid(c.items, c.folders, s.macros.max)) return 'invalid';
    Object.assign(s.macros, { items: structuredClone(c.items), folders: structuredClone(c.folders), revision: c.revision + 1 });
  }
  if (c.type === 'pickMacroTarget') pick(s, 'target', 'C:\\Sample\\Notes.exe');
  if (c.type === 'pickMacroIcon') pick(s, 'icon', 'C:\\Sample\\Notes.ico');
  if (c.type === 'recordShortcut') pick(s, 'shortcut', 'Ctrl+Shift+S');
  if (c.type === 'previewMacro') s.macros.preview = { target: c.target, icon: c.icon, png: null };
  if (c.type === 'setStats') s.integrations.stats = c.on;
  if (c.type === 'connectAgent' || c.type === 'disconnectAgent') {
    if (!s.settings.switches.developer) return 'unsupported';
    const agent = s.integrations.agents.find((a) => a.id === c.id);
    if (!agent) return 'notFound';
    const on = c.type === 'connectAgent';
    Object.assign(agent, { connected: on, state: on ? 'connected' : 'notConnected', commands: [], restart: on });
  }
  if (c.type === 'copyAgentCommands' && !s.integrations.agents.some((a) => a.id === c.id && a.state === 'manualSteps')) return 'notFound';
  return undefined;
}
