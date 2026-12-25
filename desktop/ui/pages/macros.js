import { blank, button, esc, isSample, json, t } from '../ui.js';

function editor(draft) {
  if (!draft) return `<div class="card" data-key="none">${blank('zap', t('macros.pick'))}</div>`;
  const field = (label, name, value) => `<label class="stack">${esc(label)}<input class="field" data-draft="${name}" value="${esc(value)}"></label>`;
  return `<div class="card editor" data-key="edit-${draft.id}">${field(t('macros.name'), 'macroName', draft.name)}${field(t('macros.folder'), 'macroFolder', draft.folder)}
<label class="stack">${esc(t('macros.steps'))}<textarea class="field" data-draft="macroSteps" spellcheck="false">${esc(draft.steps.join('\n'))}</textarea></label>
<div class="end">${draft.id ? button({ label: t('common.delete'), glyph: 'trash', act: { do: 'dialog', dialog: { kind: 'deleteMacro', id: draft.id } }, kind: 'danger' }) : ''}<span class="grow"></span>${button({ label: t('common.cancel'), act: { do: 'cancelMacro' } })}${button({ label: t('common.save'), act: { do: 'saveMacro' }, kind: 'primary' })}</div></div>`;
}

export function macros(state, view) {
  // Until the engine sends the macros, they are edited in its own window.
  if (!isSample(state)) {
    return `<div class="page" data-key="macros-engine"><div class="head"><h1>${esc(t('nav.macros'))}</h1></div>${blank('zap', t('nav.macros'), button({ label: t('macros.editor'), cmd: { type: 'openMacros' }, kind: 'primary' }))}</div>`;
  }
  const add = button({ label: t('macros.new'), glyph: 'plus', act: { do: 'newMacro' }, kind: 'primary' });
  const head = `<div class="head"><h1>${esc(t('nav.macros'))}</h1>${add}</div>`;
  if (!state.macros.length && !view.draft) {
    return `<div class="page" data-key="macros-none">${head}${blank('zap', t('macros.none'))}</div>`;
  }
  const folders = [...new Set(state.macros.map((m) => m.folder).filter(Boolean))].sort();
  const needle = view.macroSearch.toLowerCase();
  const shown = state.macros.filter((m) => (!view.folder || m.folder === view.folder) && m.name.toLowerCase().includes(needle));
  const chip = (folder, label) => button({ label, act: { do: 'folder', folder }, pressed: view.folder === folder });
  const rows = shown
    .map((m) => `<li data-key="${m.id}"><button type="button" class="pick" data-act="${json({ do: 'editMacro', id: m.id })}"${view.draft?.id === m.id ? ' aria-current="true"' : ''}><span class="clip">${esc(m.name)}</span><span class="small dim clip">${esc(m.steps.join(', '))}</span></button></li>`)
    .join('');
  return `<div class="page" data-key="macros">${head}<div class="split"><div class="section">
<input class="field" type="search" data-draft="macroSearch" value="${esc(view.macroSearch)}" placeholder="${esc(t('macros.search'))}" aria-label="${esc(t('macros.search'))}">
<div class="row">${chip('', t('macros.all'))}${folders.map((f) => chip(f, f)).join('')}</div>
${rows ? `<ul>${rows}</ul>` : blank('search', t('common.noMatch'))}</div>${editor(view.draft)}</div></div>`;
}
