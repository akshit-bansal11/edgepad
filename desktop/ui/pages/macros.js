// The Macros page: the list, the editor beside it, the folders dialog. Nothing here runs a macro. The engine
// checks every value again, and a save says which list it started from.
import { blank, button, esc, icon, json, t } from '../ui.js';

const MAX_NAME_BYTES = 16;
const MAX_FOLDERS = 12;
const KINDS = [['open', 'macros.open'], ['shortcut', 'macros.shortcut'], ['text', 'macros.text'], ['command', 'macros.command']];
const MISSING = { open: 'macros.noTarget', shortcut: 'macros.noKeys', text: 'macros.noText', command: 'macros.noCommand' };

const same = (a, b) => JSON.stringify(a) === JSON.stringify(b);
const bytes = (text) => new TextEncoder().encode(text).length;

/** At most 16 bytes, never half of a character. */
export function cut(text) {
  const kept = [...text];
  while (bytes(kept.join('')) > MAX_NAME_BYTES) kept.pop();
  return kept.join('');
}

const fresh = (folder) => ({ name: '', kind: 'open', target: '', arguments: null, icon: null, folder: folder || null });
const draftOf = (item, index) => ({ index, original: structuredClone(item), item: structuredClone(item) });
const isDirty = (draft) => !!draft && !same(draft.item, draft.original);
const label = (item) => item.name || item.target || t('macros.new');

/** Where the macro being edited is now, or -1 when it is new or gone. */
function placeOf(items, draft) {
  if (draft.index === null) return -1;
  if (items[draft.index] && same(items[draft.index], draft.original)) return draft.index;
  return items.findIndex((item) => same(item, draft.original));
}

const option = (value, text, chosen) => `<option value="${esc(value)}"${value === chosen ? ' selected' : ''}>${esc(text)}</option>`;
const input = (title, name, value, extra = '') =>
  `<label class="stack" data-key="${name}">${esc(title)}<input class="field" data-macro="${name}" value="${esc(value)}" ${extra}></label>`;

/** The fields that belong to the kind; the others are not there. */
function fields(state, view) {
  const { item } = view.draft;
  if (item.kind === 'shortcut') {
    return `<div class="stack" data-key="shortcut"><span>${esc(t('macros.shortcut'))}</span><span class="row"><kbd>${esc(item.target || t('macros.noShortcut'))}</kbd>${button({ label: t('macros.record'), act: { do: 'pick', what: 'shortcut' } })}</span></div>`;
  }
  if (item.kind === 'text') {
    return `<label class="stack" data-key="text">${esc(t('macros.text'))}<textarea class="field" data-macro="target" maxlength="1000" spellcheck="false">${esc(item.target)}</textarea></label>`;
  }
  if (item.kind === 'command') return input(t('macros.command'), 'target', item.target, 'maxlength="4096" spellcheck="false"');
  const preview = state.macros.preview;
  const pictured = preview && preview.png && preview.target === item.target && preview.icon === item.icon;
  return `${input(t('macros.opens'), 'target', item.target, 'maxlength="4096" spellcheck="false"')}
<div class="row" data-key="browse">${button({ label: t('macros.browse'), glyph: 'folder-open', act: { do: 'pick', what: 'target' } })}</div>
${input(t('macros.arguments'), 'arguments', item.arguments ?? '', 'maxlength="4096" spellcheck="false"')}
<div class="stack" data-key="icon"><span>${esc(t('macros.icon'))}</span><span class="row">${pictured ? `<canvas class="preview" data-png="${esc(preview.png)}" role="img" aria-label="${esc(t('macros.icon'))}"></canvas>` : `<span class="tile">${icon('image')}</span>`}${button({ label: t('macros.chooseIcon'), act: { do: 'pick', what: 'icon' } })}${button({ label: t('macros.ownIcon'), act: { do: 'ownIcon' }, kind: 'ghost', off: !item.icon })}</span>${item.icon ? `<span class="small dim clip">${esc(item.icon)}</span>` : ''}</div>`;
}

function editor(state, view) {
  const { draft } = view;
  if (!draft) return `<div class="card" data-key="none">${blank('zap', t('macros.pick'))}</div>`;
  const { item } = draft;
  const folders = state.macros.folders.map((f) => option(f.name, f.name, item.folder ?? '')).join('');
  const del = draft.index === null ? '' : button({ label: t('common.delete'), glyph: 'trash', act: { do: 'askDelete' }, kind: 'danger' });
  return `<div class="card editor" data-key="edit-${view.draftId}">
<label class="stack">${esc(t('macros.kind'))}<select class="field" data-macro="kind">${KINDS.map(([v, key]) => option(v, t(key), item.kind)).join('')}</select></label>
<label class="stack">${esc(t('macros.folder'))}<select class="field" data-macro="folder">${option('', t('macros.noFolder'), item.folder ?? '')}${folders}</select></label>
${input(t('macros.name'), 'name', item.name, 'data-limit')}
${view.shortened ? `<p class="small dim" role="status" data-key="shortened">${esc(t('macros.shortened'))}</p>` : ''}
${fields(state, view)}
${view.problem ? `<p class="bad" role="alert" data-key="problem">${esc(t(view.problem))}</p>` : ''}
<div class="end">${del}<span class="grow"></span>${button({ label: t('common.cancel'), act: { do: 'leaveDraft' } })}${button({ label: t('common.save'), act: { do: 'saveMacro' }, kind: 'primary' })}</div></div>`;
}

export function macros(state, view) {
  const { items, folders, max } = state.macros;
  const full = items.length >= max;
  const head = `<div class="head"><h1>${esc(t('nav.macros'))}</h1><span class="dim num">${esc(t('macros.count', { count: items.length, max }))}</span>
${button({ label: t('macros.folders'), glyph: 'folder', act: { do: 'folders' } })}${button({ label: full ? t('macros.full', { max }) : t('macros.new'), glyph: 'plus', act: { do: 'openMacro', index: null }, kind: 'primary', off: full })}</div>`;
  if (!items.length && !view.draft) {
    return `<div class="page" data-key="macros-none">${head}${blank('zap', t('macros.none'))}</div>`;
  }
  const chosen = folders.some((f) => f.name === view.folder) ? view.folder : '';
  const needle = view.macroSearch.toLowerCase();
  const rows = items
    .map((m, index) => [m, index])
    .filter(([m]) => (!chosen || m.folder === chosen) && label(m).toLowerCase().includes(needle))
    .map(([m, index]) => {
      const kind = t(KINDS.find(([v]) => v === m.kind)?.[1] ?? 'macros.open');
      const open = view.draft && view.draft.index !== null && placeOf(items, view.draft) === index;
      // What a Text macro types is not shown in the list: it can be a password.
      const what = m.kind === 'text' ? kind : `${kind}: ${m.target}`;
      return `<li data-key="${index}" data-row="${index}"><button type="button" class="grip" data-grip="${index}" aria-label="${esc(t('macros.reorder', { name: label(m) }))}" aria-describedby="reorder-hint">${icon('grip')}</button><button type="button" class="pick grow" data-pick="${index}" data-act="${json({ do: 'openMacro', index })}"${open ? ' aria-current="true"' : ''}><span class="clip">${esc(label(m))}</span><span class="small dim clip">${esc(what)}</span></button></li>`;
    })
    .join('');
  const chip = (folder, text) => button({ label: text, act: { do: 'folder', folder }, pressed: chosen === folder });
  return `<div class="page" data-key="macros">${head}<div class="split"><div class="section">
<input class="field" type="search" data-draft="macroSearch" value="${esc(view.macroSearch)}" placeholder="${esc(t('macros.search'))}" aria-label="${esc(t('macros.search'))}">
<div class="row">${chip('', t('macros.all'))}${folders.map((f) => chip(f.name, f.name)).join('')}</div>
<p class="sr" id="reorder-hint">${esc(t('macros.reorderHint'))}</p>
${rows ? `<ul class="macro-list">${rows}</ul>` : blank('search', t('common.noMatch'))}</div>${editor(state, view)}</div></div>`;
}

const frame = (title, content, buttons) => `<h2 id="dialog-title">${esc(title)}</h2>${content}<div class="end">${buttons}</div>`;
const close = () => button({ label: t('common.cancel'), act: { do: 'close' } });

function folderRows(view) {
  return view.folderDraft.rows
    .map((f, i) => `<li data-key="${f.id}"><input class="field" data-folder="name" data-at="${i}" value="${esc(f.name)}" aria-label="${esc(t('macros.folderName'))}">
<label><input type="checkbox" data-folder="scene" data-at="${i}"${f.scene ? ' checked' : ''}> ${esc(t('macros.scene'))}</label>
<label><input type="checkbox" data-folder="closeOthers" data-at="${i}"${f.closeOthers ? ' checked' : ''}${f.scene ? '' : ' disabled'}> ${esc(t('macros.closeOthers'))}</label>
${button({ label: t('macros.removeFolder', { name: f.name }), glyph: 'trash', act: { do: 'removeFolder', at: i }, iconOnly: true, kind: 'ghost' })}</li>`)
    .join('');
}

/** The macro dialogs' content, or null when the open dialog is not one of them. */
export function macroDialog(state, view) {
  const open = view.dialog;
  if (open.kind === 'deleteMacro') {
    const item = state.macros.items[open.index];
    return item && frame(t('macros.deleteTitle', { name: label(item) }), `<p>${esc(t('macros.deleteBody'))}</p>`, close() + button({ label: t('common.delete'), act: { do: 'deleteMacro' }, kind: 'danger' }));
  }
  if (open.kind === 'unsaved') {
    return frame(t('macros.unsavedTitle'), `<p>${esc(t('macros.unsavedBody'))}</p>`, close() + button({ label: t('macros.discard'), act: { do: 'discard', next: open.next, then: open.then }, kind: 'danger' }) + button({ label: t('common.save'), act: { do: 'saveMacro', next: open.next, then: open.then }, kind: 'primary' }));
  }
  if (open.kind !== 'folders' || !view.folderDraft) return null;
  if (open.asking) {
    return frame(t('macros.unsavedTitle'), `<p>${esc(t('macros.unsavedBody'))}</p>`, button({ label: t('common.cancel'), act: { do: 'folders' } }) + button({ label: t('macros.discard'), act: { do: 'discardFolders' }, kind: 'danger' }) + button({ label: t('common.save'), act: { do: 'saveFolders' }, kind: 'primary' }));
  }
  const add = button({ label: t('macros.addFolder'), glyph: 'plus', act: { do: 'addFolder' }, off: view.folderDraft.rows.length >= MAX_FOLDERS });
  const problem = view.problem ? `<p class="bad" role="alert">${esc(t(view.problem))}</p>` : '';
  return frame(t('macros.folders'), `<ul class="folder-rows">${folderRows(view)}</ul><div>${add}</div>${problem}`, button({ label: t('common.cancel'), act: { do: 'closeFolders' } }) + button({ label: t('common.save'), act: { do: 'saveFolders' }, kind: 'primary' }));
}

const rowsOf = (folders) => folders.map((f, id) => ({ id, was: f.name, name: f.name, scene: f.scene, closeOthers: f.closeOthers }));
const foldersDirty = (state, view) => !!view.folderDraft && !same(view.folderDraft.rows, rowsOf(state.macros.folders));

/**
 * What the page does. `ctx` is { state(), view, send(command) -> Promise<bool>, render() }. Returns the click actions
 * and hooks the rest of the events to the document.
 */
export function macroPage(ctx) {
  const { view, send } = ctx;
  view.draftId = 0;
  const list = () => ctx.state().macros;

  const save = (items, folders = list().folders) => send({ type: 'saveMacros', revision: list().revision, items, folders });

  function preview() {
    const item = view.draft?.item;
    if (item?.kind === 'open') send({ type: 'previewMacro', target: item.target, icon: item.icon });
  }

  function show(index) {
    const item = index === null ? fresh(view.folder) : list().items[index];
    view.draft = item ? draftOf(item, index) : null;
    view.draftId += 1;
    view.problem = view.shortened = view.pending = null;
    preview();
  }

  /** Does `next`, asking first when that would drop what was typed. */
  function leave(next) {
    if (isDirty(view.draft)) view.dialog = { kind: 'unsaved', next };
    else if (next === undefined) view.draft = null;
    else show(next);
  }

  async function saveDraft(next) {
    view.dialog = null;
    const { item } = view.draft;
    if (!item.target.trim()) {
      view.problem = MISSING[item.kind];
      return;
    }
    const items = list().items.slice();
    const at = placeOf(items, view.draft);
    const clean = { ...item, arguments: item.kind === 'open' && item.arguments ? item.arguments : null };
    if (at < 0) items.push(clean);
    else items[at] = clean;
    // Refused: the draft stays as it was typed, and the new list is already on its way.
    if (!(await save(items))) return;
    view.draft = null;
    view.problem = null;
    if (next !== undefined) show(next);
  }

  async function move(from, to) {
    const items = list().items.slice();
    if (from === to || !items[from] || !items[to]) return;
    const [moved] = items.splice(from, 1);
    items.splice(to, 0, moved);
    view.focusRow = { index: to, item: moved };
    if (view.draft && view.draft.index !== null && same(moved, view.draft.original)) view.draft.index = to;
    if (!(await save(items))) view.focusRow = null;
  }

  async function saveFolders() {
    const { rows } = view.folderDraft;
    const names = rows.map((f) => f.name.trim().toLowerCase());
    if (names.some((n, i) => !n || n.includes('/') || names.indexOf(n) !== i)) {
      view.problem = 'macros.folderNames';
      view.dialog = { kind: 'folders' };
      return;
    }
    // A renamed folder keeps its macros; a deleted one frees them.
    const renames = new Map(rows.filter((f) => f.was !== null).map((f) => [f.was, f.name.trim()]));
    const follow = (item) => ({ ...item, folder: item.folder === null ? null : (renames.get(item.folder) ?? null) });
    const folders = rows.map((f) => ({ name: f.name.trim(), scene: f.scene, closeOthers: f.scene && f.closeOthers }));
    const chosen = renames.get(view.folder) ?? '';
    if (!(await save(list().items.map(follow), folders))) return;
    view.folder = chosen;
    if (view.draft) view.draft = { ...view.draft, original: follow(view.draft.original), item: follow(view.draft.item) };
    view.folderDraft = view.dialog = view.problem = null;
  }

  function closeFolders() {
    if (foldersDirty(ctx.state(), view)) view.dialog = { kind: 'folders', asking: true };
    else view.folderDraft = view.dialog = view.problem = null;
  }

  /** Saves what is unsaved and then does what the app held back; a save that fails leaves it all on the screen. */
  async function saveAll(then) {
    view.dialog = null;
    if (foldersDirty(ctx.state(), view)) await saveFolders();
    if (!view.folderDraft && isDirty(view.draft)) await saveDraft();
    if (foldersDirty(ctx.state(), view) || isDirty(view.draft)) location.hash = 'macros';
    else if (then === 'quit') await send({ type: 'quit' });
  }

  /** The app was asked to quit or to close the window: the question comes first. */
  const ask = (then) => (view.dialog = { kind: 'unsaved', then });

  const actions = {
    openMacro: (a) => leave(a.index),
    leaveDraft: () => leave(undefined),
    discard: (a) => {
      view.dialog = view.draft = null;
      if (a.then) view.folderDraft = null;
      if (a.then === 'quit') return send({ type: 'quit' });
      if (a.next !== undefined) show(a.next);
    },
    saveMacro: (a) => (a.then ? saveAll(a.then) : saveDraft(a.next)),
    askDelete: () => {
      const at = placeOf(list().items, view.draft);
      if (at >= 0) view.dialog = { kind: 'deleteMacro', index: at };
    },
    deleteMacro: async () => {
      const items = list().items.filter((_, i) => i !== view.dialog.index);
      view.dialog = null;
      if (await save(items)) view.draft = null;
    },
    pick: (a) => {
      view.pending = { what: a.what, after: list().picked?.seq ?? 0, draft: view.draftId };
      const command = { target: 'pickMacroTarget', icon: 'pickMacroIcon', shortcut: 'recordShortcut' }[a.what];
      return send(a.what === 'shortcut' ? { type: command, current: view.draft.item.target } : { type: command });
    },
    ownIcon: () => {
      view.draft.item.icon = null;
      preview();
    },
    folders: () => {
      view.folderDraft ??= { rows: rowsOf(list().folders), next: list().folders.length };
      view.dialog = { kind: 'folders' };
      view.problem = null;
    },
    addFolder: () => {
      const { rows } = view.folderDraft;
      let name = cut(t('macros.folderName'));
      for (let n = 2; rows.some((f) => f.name.toLowerCase() === name.toLowerCase()); n += 1) name = `${cut(t('macros.folderName')).slice(0, 12)} ${n}`;
      rows.push({ id: view.folderDraft.next++, was: null, name: cut(name), scene: false, closeOthers: false });
    },
    removeFolder: (a) => view.folderDraft.rows.splice(a.at, 1),
    closeFolders,
    discardFolders: () => (view.folderDraft = view.dialog = view.problem = null),
    saveFolders,
  };

  function edit(el) {
    const name = el.dataset.macro;
    const { item } = view.draft;
    view.problem = null;
    if (name === 'name') {
      const kept = cut(el.value);
      view.shortened = kept !== el.value;
      item.name = kept;
    } else if (name === 'kind') {
      // What the old kind held means nothing to the new one.
      Object.assign(item, { kind: el.value, target: '', arguments: null, icon: null });
    } else if (name === 'folder') item.folder = el.value || null;
    else if (name === 'arguments') item.arguments = el.value || null;
    else item.target = el.value;
  }

  function editFolder(el) {
    const row = view.folderDraft.rows[el.dataset.at];
    const field = el.dataset.folder;
    row[field] = field === 'name' ? cut(el.value) : el.checked;
  }

  document.addEventListener('input', ({ target: el }) => {
    if (el.dataset.macro && view.draft) edit(el);
    else if (el.dataset.folder && view.folderDraft) editFolder(el);
    else return;
    ctx.render();
  });
  // The picture follows the target once the typing stops, not on every key.
  document.addEventListener('change', ({ target: el }) => {
    if (el.dataset.macro === 'target' || el.dataset.macro === 'kind') preview();
  });
  document.addEventListener('keydown', (event) => {
    const from = event.target.closest?.('[data-grip], [data-pick]');
    const step = { ArrowUp: -1, ArrowDown: 1 }[event.key];
    // The handle takes the arrows alone; the row takes them with Alt, as the old window did.
    if (!from || !step || (from.dataset.pick !== undefined && !event.altKey)) return;
    event.preventDefault();
    const row = from.closest('li');
    const other = step < 0 ? row.previousElementSibling : row.nextElementSibling;
    if (other) move(Number(row.dataset.row), Number(other.dataset.row)).then(ctx.render);
  });
  // Pointer events: in the app, the system's own drag and drop belongs to dropped files.
  let dragged = null;
  document.addEventListener('pointerdown', (event) => {
    const grip = event.target.closest('[data-grip]');
    if (grip && event.button === 0) dragged = Number(grip.dataset.grip);
  });
  document.addEventListener('pointerup', (event) => {
    if (dragged === null) return;
    const row = document.elementFromPoint(event.clientX, event.clientY)?.closest('[data-row]');
    const from = dragged;
    dragged = null;
    if (row) move(from, Number(row.dataset.row)).then(ctx.render);
  });
  document.addEventListener('pointercancel', () => (dragged = null));
  // Esc on the folders dialog asks like Cancel does.
  document.getElementById('dialog').addEventListener('cancel', (event) => {
    if (view.dialog?.kind !== 'folders' || !foldersDirty(ctx.state(), view)) return;
    event.preventDefault();
    closeFolders();
    ctx.render();
  });

  /** After an update: what was chosen in the engine's dialog goes into the macro that asked for it. */
  function heard() {
    const picked = list().picked;
    const asked = view.pending;
    if (!picked || !asked || picked.seq <= asked.after || picked.what !== asked.what) return;
    view.pending = null;
    if (!view.draft || asked.draft !== view.draftId) return;
    const { item } = view.draft;
    if (picked.what === 'icon') item.icon = picked.value;
    else item.target = picked.value;
    // The file's own name is nearly always the right label.
    if (picked.what === 'target' && !item.name) item.name = cut(picked.value.split(/[/\\]/).pop().replace(/\.[^.]*$/, ''));
    preview();
  }

  let told;
  /** After a paint: the app learns of unsaved work, the preview is drawn and a moved row keeps the focus. */
  function painted(root) {
    const dirty = isDirty(view.draft) || foldersDirty(ctx.state(), view);
    // Said again when a dialog comes or goes: that is how the app knows the page heard its question.
    const now = `${dirty} ${view.dialog?.kind}`;
    if (now !== told) {
      told = now;
      ctx.unsaved(dirty);
    }
    for (const canvas of root.querySelectorAll('canvas[data-png]')) {
      // A patched page loses the canvas's size, and its picture with it.
      if (canvas.drawn === canvas.dataset.png && canvas.hasAttribute('width')) continue;
      canvas.drawn = canvas.dataset.png;
      // Decoded here: the page's content policy loads no data: address.
      const raw = Uint8Array.from(atob(canvas.dataset.png), (c) => c.charCodeAt(0));
      createImageBitmap(new Blob([raw], { type: 'image/png' })).then((picture) => {
        canvas.width = picture.width;
        canvas.height = picture.height;
        canvas.getContext('2d').drawImage(picture, 0, 0);
      }, () => {});
    }
    const wanted = view.focusRow;
    if (wanted && same(list().items[wanted.index], wanted.item)) {
      view.focusRow = null;
      root.querySelector(`[data-grip="${wanted.index}"]`)?.focus();
    }
  }

  return { actions, ask, heard, painted };
}
