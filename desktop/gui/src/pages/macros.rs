//! The Macros page, as ui/pages/macros.js draws it: the list, the editor beside it, the folders dialog.
//! Nothing here runs a macro. The engine checks every value again, and a save says which list it
//! started from.
//!
//! A command has no answer here, so a save is done when the list arrives as it was sent. A refused one
//! leaves everything as it was typed.

use std::collections::HashMap;

use edgepad_core::{Command, Macro, MacroFolder, MacroKind, MacroList, Pick};
use egui::{
    pos2, vec2, Color32, CursorIcon, EventFilter, Id, Key, Modifiers, Rect, Role, Sense, Stroke,
    StrokeKind, TextureHandle, TextureOptions, Ui, UiBuilder, Vec2, WidgetInfo,
};

use super::{Act, Btn, Dialog, Kind, Page, BODY, GAP, SMALL};
use crate::icons;
use crate::text::{line, wrap, Style, Weight};

const MAX_NAME_BYTES: usize = 16;
const MAX_FOLDERS: usize = 12;
const MAX_TARGET: usize = 4096;
const MAX_TEXT: usize = 1000;

fn kind_key(kind: MacroKind) -> &'static str {
    match kind {
        MacroKind::Open => "macros.open",
        MacroKind::Shortcut => "macros.shortcut",
        MacroKind::Text => "macros.text",
        MacroKind::Command => "macros.command",
    }
}

fn missing_key(kind: MacroKind) -> &'static str {
    match kind {
        MacroKind::Open => "macros.noTarget",
        MacroKind::Shortcut => "macros.noKeys",
        MacroKind::Text => "macros.noText",
        MacroKind::Command => "macros.noCommand",
    }
}

/// At most 16 bytes, never half of a character.
pub fn cut(text: &str) -> String {
    let mut end = text.len().min(MAX_NAME_BYTES);
    while !text.is_char_boundary(end) {
        end -= 1;
    }
    text[..end].to_string()
}

/// What the list calls a macro; `new` when it has nothing to be called by.
pub fn label(item: &Macro, new: &str) -> String {
    [item.name.as_str(), item.target.as_str(), new]
        .into_iter()
        .find(|s| !s.is_empty())
        .unwrap_or_default()
        .to_string()
}

/// The places of the macros in `folder` (empty: all) whose label has `needle` in it.
pub fn filtered(items: &[Macro], folder: &str, needle: &str, new: &str) -> Vec<usize> {
    let needle = needle.to_lowercase();
    items
        .iter()
        .enumerate()
        .filter(|(_, m)| folder.is_empty() || m.folder.as_deref() == Some(folder))
        .filter(|(_, m)| label(m, new).to_lowercase().contains(&needle))
        .map(|(i, _)| i)
        .collect()
}

/// The list with the macro at `from` put at `to`, or nothing when that changes nothing.
pub fn moved(items: &[Macro], from: usize, to: usize) -> Option<Vec<Macro>> {
    if from == to || from >= items.len() || to >= items.len() {
        return None;
    }
    let mut items = items.to_vec();
    let item = items.remove(from);
    items.insert(to, item);
    Some(items)
}

/// The macro being edited.
#[derive(Clone, Debug, PartialEq)]
pub struct Draft {
    /// Its place in the list when it was opened; none for a new one.
    pub index: Option<usize>,
    pub original: Macro,
    pub item: Macro,
}

impl Draft {
    pub fn is_dirty(&self) -> bool {
        self.item != self.original
    }

    /// Where the macro being edited is now; none when it is new or gone.
    pub fn place(&self, items: &[Macro]) -> Option<usize> {
        let index = self.index?;
        if items.get(index) == Some(&self.original) {
            return Some(index);
        }
        items.iter().position(|item| *item == self.original)
    }
}

/// A folder as the dialog holds it.
#[derive(Clone, Debug, PartialEq)]
pub struct Row {
    id: usize,
    /// Its name in the list, none for a new one.
    was: Option<String>,
    pub name: String,
    pub scene: bool,
    pub close_others: bool,
}

#[derive(Debug, Default)]
pub struct Folders {
    pub rows: Vec<Row>,
    next: usize,
    /// The question whether to save what was changed is up.
    asking: bool,
}

fn rows_of(folders: &[MacroFolder]) -> Vec<Row> {
    folders
        .iter()
        .enumerate()
        .map(|(id, f)| Row {
            id,
            was: Some(f.name.clone()),
            name: f.name.clone(),
            scene: f.scene,
            close_others: f.close_others,
        })
        .collect()
}

impl Folders {
    pub fn of(folders: &[MacroFolder]) -> Self {
        Folders {
            rows: rows_of(folders),
            next: folders.len(),
            asking: false,
        }
    }

    pub fn is_dirty(&self, folders: &[MacroFolder]) -> bool {
        self.rows != rows_of(folders)
    }

    /// A new folder under a name no other has; `word` is "Folder" in the user's language.
    pub fn add(&mut self, word: &str) {
        if self.rows.len() >= MAX_FOLDERS {
            return;
        }
        let taken = |name: &str| {
            let name = name.to_lowercase();
            self.rows.iter().any(|f| f.name.to_lowercase() == name)
        };
        let mut name = cut(word);
        let short: String = cut(word).chars().take(12).collect();
        let mut n = 2;
        while taken(&name) {
            name = cut(&format!("{short} {n}"));
            n += 1;
        }
        self.rows.push(Row {
            id: self.next,
            was: None,
            name,
            scene: false,
            close_others: false,
        });
        self.next += 1;
    }

    /// Every folder has its own name, without "/".
    fn named_well(&self) -> bool {
        let names: Vec<String> = self
            .rows
            .iter()
            .map(|f| f.name.trim().to_lowercase())
            .collect();
        names
            .iter()
            .enumerate()
            .all(|(i, n)| !n.is_empty() && !n.contains('/') && !names[..i].contains(n))
    }

    fn built(&self) -> Vec<MacroFolder> {
        self.rows
            .iter()
            .map(|f| MacroFolder {
                name: f.name.trim().to_string(),
                scene: f.scene,
                close_others: f.scene && f.close_others,
            })
            .collect()
    }

    /// Old name to new, for the folders that stay.
    fn renames(&self) -> HashMap<String, String> {
        self.rows
            .iter()
            .filter_map(|f| Some((f.was.clone()?, f.name.trim().to_string())))
            .collect()
    }
}

/// A renamed folder keeps its macros; a deleted one frees them.
fn follow(item: &mut Macro, renames: &HashMap<String, String>) {
    item.folder = item.folder.take().and_then(|f| renames.get(&f).cloned());
}

/// What was to be done when the question about unsaved work came.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub enum After {
    /// The editor is left.
    #[default]
    Stay,
    /// Another macro is opened; none: a new one.
    Show(Option<usize>),
    /// The window was to be closed.
    Window,
    /// The app was to quit.
    Quit,
}

/// A save that was sent and has not come back yet.
#[derive(Debug)]
struct Saving {
    revision: u32,
    items: Vec<Macro>,
    folders: Vec<MacroFolder>,
    draft: bool,
    renames: Option<HashMap<String, String>>,
    after: After,
}

/// One of the engine's dialogs that was asked for.
#[derive(Debug)]
struct Asked {
    what: Pick,
    after: u32,
    draft: u32,
}

/// What only the window knows about this page.
#[derive(Default)]
pub struct State {
    search: String,
    folder: String,
    pub draft: Option<Draft>,
    /// Goes up with every macro opened, so that the fields and a late choice know which one they are of.
    draft_id: u32,
    pub folders: Option<Folders>,
    after: After,
    problem: Option<&'static str>,
    shortened: bool,
    asked: Option<Asked>,
    saving: Option<Saving>,
    /// The moved macro, whose handle takes the keyboard once the list has it there.
    focus_row: Option<(usize, Macro)>,
    /// The dialog's content changed: its first button takes the keyboard.
    refocus: bool,
    /// The target and icon whose picture was last asked for.
    previewed: Option<(String, Option<String>)>,
    /// The base64 text and what it decodes to.
    picture: Option<(String, Option<TextureHandle>)>,
}

impl State {
    /// Something typed is not saved.
    pub fn unsaved(&self, list: &MacroList) -> bool {
        self.draft.as_ref().is_some_and(Draft::is_dirty)
            || self
                .folders
                .as_ref()
                .is_some_and(|f| f.is_dirty(&list.folders))
    }

    /// The app is to quit or the window to close. True: something is unsaved, and the app is to put the
    /// question up instead.
    pub fn hold(&mut self, list: &MacroList, then: After) -> bool {
        if !self.unsaved(list) {
            return false;
        }
        self.after = then;
        true
    }

    fn preview(&mut self) -> Option<Command> {
        let item = &self.draft.as_ref()?.item;
        if item.kind != MacroKind::Open {
            return None;
        }
        let (target, icon) = (item.target.clone(), item.icon.clone());
        self.previewed = Some((target.clone(), icon.clone()));
        Some(Command::PreviewMacro { target, icon })
    }

    /// Opens a macro in the editor, or a new one.
    pub fn show(&mut self, list: &MacroList, index: Option<usize>) -> Option<Command> {
        let item = match index {
            Some(i) => list.items.get(i).cloned(),
            None => Some(Macro {
                folder: Some(self.folder.clone())
                    .filter(|f| list.folders.iter().any(|g| g.name == *f)),
                ..Macro::default()
            }),
        };
        self.draft = item.map(|item| Draft {
            index,
            original: item.clone(),
            item,
        });
        self.draft_id += 1;
        self.problem = None;
        self.shortened = false;
        self.asked = None;
        self.preview()
    }

    fn close_draft(&mut self) {
        self.draft = None;
        self.problem = None;
        self.shortened = false;
    }

    /// What the question, or the save, was holding back.
    fn carry_on(&mut self, list: &MacroList, after: After) -> Option<Command> {
        match after {
            After::Stay | After::Window => None,
            After::Show(index) => self.show(list, index),
            After::Quit => Some(Command::Quit),
        }
    }

    fn discard(&mut self, list: &MacroList) -> Option<Command> {
        let after = self.after;
        self.close_draft();
        if matches!(after, After::Window | After::Quit) {
            self.folders = None;
        }
        self.carry_on(list, after)
    }

    /// Sends the list with the draft, the dialog's folders, or both, in it.
    pub fn save(
        &mut self,
        list: &MacroList,
        dialog: &mut Option<Dialog>,
        (draft, folders): (bool, bool),
        after: After,
    ) -> Vec<Command> {
        let mut items = list.items.clone();
        let mut built = list.folders.clone();
        let mut renames = None;
        if let Some(open) = self.folders.as_mut().filter(|_| folders) {
            if !open.named_well() {
                open.asking = false;
                self.problem = Some("macros.folderNames");
                *dialog = Some(Dialog::Folders);
                return Vec::new();
            }
            let map = open.renames();
            items.iter_mut().for_each(|item| follow(item, &map));
            built = open.built();
            renames = Some(map);
        }
        if let Some(open) = self.draft.as_ref().filter(|_| draft) {
            if open.item.target.trim().is_empty() {
                self.problem = Some(missing_key(open.item.kind));
                *dialog = None;
                return Vec::new();
            }
            let place = open.place(&list.items);
            let mut item = open.item.clone();
            if item.kind != MacroKind::Open {
                item.arguments = None;
            }
            if let Some(map) = &renames {
                follow(&mut item, map);
            }
            match place.and_then(|at| items.get_mut(at)) {
                Some(slot) => *slot = item,
                None => items.push(item),
            }
        }
        // The folders' dialog stays until its save is back.
        if !folders {
            *dialog = None;
        }
        let saving = Saving {
            revision: list.revision,
            items,
            folders: built,
            draft,
            renames,
            after,
        };
        if saving.items == list.items && saving.folders == list.folders {
            return self.saved(list, dialog, saving).into_iter().collect();
        }
        let command = Command::SaveMacros {
            revision: saving.revision,
            items: saving.items.clone(),
            folders: saving.folders.clone(),
        };
        self.saving = Some(saving);
        vec![command]
    }

    fn saved(
        &mut self,
        list: &MacroList,
        dialog: &mut Option<Dialog>,
        saving: Saving,
    ) -> Option<Command> {
        if saving.draft {
            self.close_draft();
        }
        if let Some(map) = &saving.renames {
            self.folder = map.get(&self.folder).cloned().unwrap_or_default();
            if let Some(draft) = &mut self.draft {
                follow(&mut draft.original, map);
                follow(&mut draft.item, map);
            }
            self.folders = None;
            self.problem = None;
            if *dialog == Some(Dialog::Folders) {
                *dialog = None;
            }
        }
        self.carry_on(list, saving.after)
    }

    /// Takes in what the list now says: a save that came back, and what was chosen in one of the
    /// engine's dialogs. The draft stays whatever else changed.
    pub fn heard(&mut self, list: &MacroList, dialog: &mut Option<Dialog>) -> Vec<Command> {
        let mut told = Vec::new();
        if let Some(saving) = self.saving.take() {
            if list.revision == saving.revision {
                self.saving = Some(saving);
            } else if list.items == saving.items && list.folders == saving.folders {
                told.extend(self.saved(list, dialog, saving));
            }
        }
        let Some(picked) = &list.picked else {
            return told;
        };
        let answered = |a: &Asked| picked.seq > a.after && picked.what == a.what;
        if !self.asked.as_ref().is_some_and(answered) {
            return told;
        }
        let asked = self.asked.take();
        if asked.is_none_or(|a| a.draft != self.draft_id) {
            return told;
        }
        let Some(draft) = &mut self.draft else {
            return told;
        };
        let item = &mut draft.item;
        if picked.what == Pick::Icon {
            item.icon = Some(picked.value.clone());
        } else {
            item.target = picked.value.clone();
        }
        // The file's own name is nearly always the right label.
        if picked.what == Pick::Target && item.name.is_empty() {
            let file = picked.value.rsplit(['/', '\\']).next().unwrap_or_default();
            item.name = cut(file.rsplit_once('.').map_or(file, |p| p.0));
        }
        self.problem = None;
        told.extend(self.preview());
        told
    }
}

/// Standard base64, as the engine writes it; anything else is skipped.
fn unbase64(text: &str) -> Vec<u8> {
    let mut out = Vec::with_capacity(text.len() / 4 * 3);
    let (mut held, mut bits) = (0_u32, 0_u32);
    for c in text.bytes() {
        let value = match c {
            b'A'..=b'Z' => c - b'A',
            b'a'..=b'z' => c - b'a' + 26,
            b'0'..=b'9' => c - b'0' + 52,
            b'+' => 62,
            b'/' => 63,
            _ => continue,
        };
        held = (held << 6) | u32::from(value);
        bits += 6;
        if bits >= 8 {
            bits -= 8;
            out.push((held >> bits).to_le_bytes()[0]);
        }
    }
    out
}

/// A PNG through Windows' own decoder.
fn decoded(png: &[u8]) -> windows::core::Result<egui::ColorImage> {
    use windows::Win32::Graphics::Imaging::{
        CLSID_WICImagingFactory, GUID_WICPixelFormat32bppRGBA, IWICImagingFactory, IWICPalette,
        WICBitmapDitherTypeNone, WICBitmapPaletteTypeCustom, WICDecodeMetadataCacheOnDemand,
    };
    use windows::Win32::System::Com::{
        CoCreateInstance, CoInitializeEx, CLSCTX_INPROC_SERVER, COINIT_APARTMENTTHREADED,
    };

    // SAFETY: the bytes outlive the stream, and every buffer is as long as it is said to be.
    unsafe {
        let _ = CoInitializeEx(None, COINIT_APARTMENTTHREADED);
        let factory: IWICImagingFactory =
            CoCreateInstance(&CLSID_WICImagingFactory, None, CLSCTX_INPROC_SERVER)?;
        let stream = factory.CreateStream()?;
        stream.InitializeFromMemory(png)?;
        let decoder = factory.CreateDecoderFromStream(
            &stream,
            std::ptr::null(),
            WICDecodeMetadataCacheOnDemand,
        )?;
        let frame = decoder.GetFrame(0)?;
        let converter = factory.CreateFormatConverter()?;
        converter.Initialize(
            &frame,
            &GUID_WICPixelFormat32bppRGBA,
            WICBitmapDitherTypeNone,
            None::<&IWICPalette>,
            0.0,
            WICBitmapPaletteTypeCustom,
        )?;
        let (mut width, mut height) = (0, 0);
        converter.GetSize(&mut width, &mut height)?;
        // An icon is small; anything larger is not one.
        let (width, height) = (width.min(512), height.min(512));
        let mut pixels = vec![0; width as usize * height as usize * 4];
        let whole = windows::Win32::Graphics::Imaging::WICRect {
            X: 0,
            Y: 0,
            Width: i32::try_from(width).unwrap_or(0),
            Height: i32::try_from(height).unwrap_or(0),
        };
        converter.CopyPixels(&whole, width * 4, &mut pixels)?;
        let size = [width as usize, height as usize];
        Ok(egui::ColorImage::from_rgba_unmultiplied(size, &pixels))
    }
}

/// What a press in the list or the editor asks for.
enum Do {
    Open(Option<usize>),
    Leave,
    AskDelete,
    Save,
    Pick(Pick),
    OwnIcon,
    Preview,
    Move(usize, usize),
    Folders,
}

impl Page<'_> {
    /// One line that ends in "…" where it does not fit, at the start side of `rect`.
    fn clipped(&self, ui: &Ui, rect: Rect, text: &str, style: Style) {
        let mut shown = text.replace(['\n', '\r'], " ");
        if self.width(ui, &shown, style) > rect.width() {
            let fits = |s: &str| self.width(ui, &format!("{s}…"), style) <= rect.width();
            let ends: Vec<usize> = shown.char_indices().map(|c| c.0).collect();
            let at = ends.partition_point(|&end| fits(&shown[..end]));
            let end = ends.get(at.saturating_sub(1)).copied().unwrap_or(0);
            shown = format!("{}…", &shown[..end]);
        }
        let galley = line(ui.painter(), &shown, style, self.model.rtl);
        let x = if self.model.rtl {
            rect.right() - galley.size().x
        } else {
            rect.left()
        };
        let at = pos2(x, rect.center().y - galley.size().y / 2.0);
        ui.painter().galley(at, galley, style.colour);
    }

    /// Buttons from the start of the line, going on to further lines. Gives the one pressed.
    fn flow(&self, ui: &mut Ui, buttons: &[Btn]) -> Option<usize> {
        let wide = ui.available_width();
        let mut rects = Vec::new();
        let (mut x, mut y) = (0.0, 0.0);
        for b in buttons {
            let width = self.button_width(ui, &b.label, b.glyph, false).min(wide);
            if x > 0.0 && x + width > wide {
                x = 0.0;
                y += 52.0;
            }
            rects.push(Rect::from_min_size(pos2(x, y), vec2(width, 40.0)));
            x += width + 12.0;
        }
        let (area, _) = ui.allocate_exact_size(vec2(wide, y + 40.0), Sense::hover());
        let mut pressed = None;
        for (i, (b, rect)) in buttons.iter().zip(rects).enumerate() {
            let rect = self.flip(rect.translate(area.min.to_vec2()), area);
            if self.button(ui, rect, &b.label, b.glyph, b.kind, b.enabled, false) {
                pressed = Some(i);
            }
        }
        pressed
    }

    fn strong(&self, ui: &mut Ui, text: &str) {
        self.paragraph(ui, text, self.style(BODY, Weight::Bold, self.c.ink), false);
        ui.add_space(4.0);
    }

    pub(super) fn macros(&mut self, ui: &mut Ui) {
        let mut state = std::mem::take(&mut self.view.macros);
        let told = state.heard(&self.model.state.macros, &mut self.view.dialog);
        self.acts.extend(told.into_iter().map(Act::Send));
        if let Some(what) = self.macro_page(ui, &mut state) {
            self.macro_do(&mut state, what);
            ui.ctx().request_repaint();
        }
        self.view.macros = state;
    }

    fn macro_do(&mut self, state: &mut State, what: Do) {
        let list = &self.model.state.macros;
        let dialog = &mut self.view.dialog;
        let mut told = Vec::new();
        match what {
            Do::Open(index) => {
                if state.draft.as_ref().is_some_and(Draft::is_dirty) {
                    state.after = After::Show(index);
                    *dialog = Some(Dialog::Unsaved);
                } else {
                    told.extend(state.show(list, index));
                }
            }
            Do::Leave => {
                if state.draft.as_ref().is_some_and(Draft::is_dirty) {
                    state.after = After::Stay;
                    *dialog = Some(Dialog::Unsaved);
                } else {
                    state.close_draft();
                }
            }
            Do::AskDelete => {
                if let Some(at) = state.draft.as_ref().and_then(|d| d.place(&list.items)) {
                    *dialog = Some(Dialog::DeleteMacro(at));
                }
            }
            Do::Save => told = state.save(list, dialog, (true, false), After::Stay),
            Do::Pick(what) => {
                if let Some(draft) = &state.draft {
                    state.asked = Some(Asked {
                        what,
                        after: list.picked.as_ref().map_or(0, |p| p.seq),
                        draft: state.draft_id,
                    });
                    told.push(match what {
                        Pick::Target => Command::PickMacroTarget,
                        Pick::Icon => Command::PickMacroIcon,
                        Pick::Shortcut => Command::RecordShortcut {
                            current: draft.item.target.clone(),
                        },
                    });
                }
            }
            Do::OwnIcon => {
                if let Some(draft) = &mut state.draft {
                    draft.item.icon = None;
                }
                told.extend(state.preview());
            }
            Do::Preview => told.extend(state.preview()),
            Do::Move(from, to) => {
                if let Some(items) = moved(&list.items, from, to) {
                    state.focus_row = items.get(to).map(|m| (to, m.clone()));
                    if let Some(draft) = &mut state.draft {
                        if draft.index.is_some() && list.items.get(from) == Some(&draft.original) {
                            draft.index = Some(to);
                        }
                    }
                    told.push(Command::SaveMacros {
                        revision: list.revision,
                        items,
                        folders: list.folders.clone(),
                    });
                }
            }
            Do::Folders => {
                state
                    .folders
                    .get_or_insert_with(|| Folders::of(&list.folders))
                    .asking = false;
                state.problem = None;
                *dialog = Some(Dialog::Folders);
            }
        }
        self.acts.extend(told.into_iter().map(Act::Send));
    }

    fn macro_page(&mut self, ui: &mut Ui, state: &mut State) -> Option<Do> {
        let m = self.model;
        let list = &m.state.macros;
        let mut what = self.macro_head(ui, list);
        ui.add_space(GAP);
        if list.items.is_empty() && state.draft.is_none() {
            self.blank(ui, "zap", &m.t("macros.none"));
            return what;
        }
        let all = ui.available_width();
        if ui.ctx().content_rect().width() < 900.0 {
            what = self.macro_list(ui, state).or(what);
            ui.add_space(24.0);
            return self.macro_editor(ui, state).or(what);
        }
        let first = ((all - 24.0) / 2.4).max(220.0);
        let top = ui.cursor().min;
        let whole = Rect::from_min_size(top, vec2(all, f32::INFINITY));
        let start = Rect::from_min_size(top, vec2(first, f32::INFINITY));
        let end = Rect::from_min_size(
            pos2(top.x + first + 24.0, top.y),
            vec2(all - first - 24.0, f32::INFINITY),
        );
        let start = self.flip(start, whole);
        let end = self.flip(end, whole);
        let mut left = ui.new_child(UiBuilder::new().id_salt("macro-list").max_rect(start));
        what = self.macro_list(&mut left, state).or(what);
        let mut right = ui.new_child(UiBuilder::new().id_salt("macro-editor").max_rect(end));
        what = self.macro_editor(&mut right, state).or(what);
        let bottom = left.min_rect().bottom().max(right.min_rect().bottom());
        ui.allocate_rect(
            Rect::from_min_max(top, pos2(top.x + all, bottom)),
            Sense::hover(),
        );
        what
    }

    fn macro_head(&self, ui: &mut Ui, list: &MacroList) -> Option<Do> {
        let m = self.model;
        let c = self.c;
        let max = list.max.to_string();
        let title = m.t("nav.macros");
        let count = m
            .t("macros.count")
            .replace("{count}", &list.items.len().to_string())
            .replace("{max}", &max);
        let full = list.items.len() >= list.max as usize;
        let folders = m.t("macros.folders");
        let new = if full {
            m.t("macros.full").replace("{max}", &max)
        } else {
            m.t("macros.new")
        };
        let big = self.style(36.0, Weight::Black, c.ink);
        let small = self.style(BODY, Weight::Regular, c.dim);
        let title_wide = self.width(ui, &title, big) + 1.0;
        let count_wide = self.width(ui, &count, small) + 1.0;
        let folders_wide = self.button_width(ui, &folders, Some("folder"), false);
        let new_wide = self.button_width(ui, &new, Some("plus"), false);
        let all = ui.available_width();
        let buttons = folders_wide + 12.0 + new_wide;
        let one = title_wide + count_wide + buttons + 24.0 <= all;
        let height = if one { 45.0 } else { 97.0 };
        let (area, _) = ui.allocate_exact_size(vec2(all, height), Sense::hover());
        let row = Rect::from_min_size(area.min, vec2(all, 45.0));
        let at = Rect::from_min_size(row.min, vec2(title_wide, 45.0));
        self.put(ui, self.flip(at, row), &title, big);
        let at = Rect::from_min_size(
            pos2(row.left() + title_wide + 12.0, row.top()),
            vec2(count_wide, 45.0),
        );
        self.put(ui, self.flip(at, row), &count, small);
        let low = Rect::from_min_max(pos2(area.left(), area.bottom() - 45.0), area.max);
        let y = low.center().y - 20.0;
        let mut what = None;
        let at = Rect::from_min_size(pos2(low.right() - new_wide, y), vec2(new_wide, 40.0));
        let at = self.flip(at, low);
        if self.button(ui, at, &new, Some("plus"), Kind::Primary, !full, false) {
            what = Some(Do::Open(None));
        }
        let x = low.right() - new_wide - 12.0 - folders_wide;
        let at = Rect::from_min_size(pos2(x, y), vec2(folders_wide, 40.0));
        let at = self.flip(at, low);
        if self.button(ui, at, &folders, Some("folder"), Kind::Plain, true, false) {
            what = Some(Do::Folders);
        }
        what
    }

    fn macro_list(&mut self, ui: &mut Ui, state: &mut State) -> Option<Do> {
        let m = self.model;
        let c = self.c;
        let list = &m.state.macros;
        self.search_field(ui, &m.t("macros.search"), &mut state.search);
        ui.add_space(12.0);
        let chosen = if list.folders.iter().any(|f| f.name == state.folder) {
            state.folder.clone()
        } else {
            String::new()
        };
        let names: Vec<&str> = std::iter::once("")
            .chain(list.folders.iter().map(|f| f.name.as_str()))
            .collect();
        let chips: Vec<Btn> = names
            .iter()
            .map(|name| {
                let text = if name.is_empty() {
                    m.t("macros.all")
                } else {
                    (*name).to_string()
                };
                let kind = if *name == chosen {
                    Kind::Pressed
                } else {
                    Kind::Plain
                };
                Btn::new(text, kind)
            })
            .collect();
        if let Some(name) = self.flow(ui, &chips).and_then(|i| names.get(i)) {
            state.folder = (*name).to_string();
            ui.ctx().request_repaint();
        }
        ui.add_space(12.0);
        let new = m.t("macros.new");
        let shown = filtered(&list.items, &chosen, &state.search, &new);
        if shown.is_empty() {
            self.blank(ui, "search", &m.t("common.noMatch"));
            return None;
        }
        let hint = m.t("macros.reorderHint");
        let open = state.draft.as_ref().and_then(|d| d.place(&list.items));
        let wanted = state
            .focus_row
            .as_ref()
            .filter(|(at, item)| list.items.get(*at) == Some(item))
            .map(|(at, _)| *at);
        let mut what = None;
        let mut rows = Vec::new();
        let mut dropped = None;
        for (place, &index) in shown.iter().enumerate() {
            let Some(item) = list.items.get(index) else {
                continue;
            };
            let name = label(item, &new);
            let kind = m.t(kind_key(item.kind));
            // What a Text macro types is not shown in the list: it can be a password.
            let under = if item.kind == MacroKind::Text {
                kind
            } else {
                format!("{kind}: {}", item.target)
            };
            let (row, _) =
                ui.allocate_exact_size(vec2(ui.available_width(), 56.0), Sense::hover());
            rows.push((row, index));
            let grip = Rect::from_min_size(pos2(row.left(), row.top() + 8.0), vec2(32.0, 40.0));
            let grip = self.flip(grip, row);
            let body = Rect::from_min_max(pos2(row.left() + 36.0, row.top()), row.max);
            let body = self.flip(body, row);

            let id = ui.scope_id().with(("grip", index));
            let response = ui.interact(grip, id, Sense::click_and_drag());
            let spoken = m.t("macros.reorder").replace("{name}", &name);
            response.widget_info(|| WidgetInfo::labeled(Role::Button, true, &spoken));
            ui.ctx().accesskit_node_builder(id, |node| {
                node.set_description(hint.clone());
            });
            if wanted == Some(index) {
                response.request_focus();
                state.focus_row = None;
                ui.ctx().request_repaint();
            }
            if response.hovered() || response.dragged() {
                ui.painter().rect_filled(grip, 10.0, c.faint);
            }
            let at = Rect::from_center_size(grip.center(), Vec2::splat(20.0));
            icons::icon(ui.painter(), "grip", at, c.dim);
            self.ring(ui, &response, grip, 10.0);
            if response.drag_stopped() {
                dropped = ui
                    .input(|i| i.pointer.interact_pos())
                    .map(|at| (index, at));
            }
            let mut step = self.arrows(ui, &response, Modifiers::NONE);
            if response.dragged() {
                ui.ctx().set_cursor_icon(CursorIcon::Grabbing);
            } else {
                response.on_hover_cursor(CursorIcon::Grab);
            }

            let id = ui.scope_id().with(("pick", index));
            let spoken = format!("{name}, {under}");
            let response = self.press(ui, body, id, &spoken, true);
            let current = open == Some(index);
            if current {
                response
                    .widget_info(|| WidgetInfo::selected(Role::Button, true, true, &spoken));
                ui.painter().rect_filled(body, 10.0, c.accent_soft);
            } else if response.hovered() {
                ui.painter().rect_filled(body, 10.0, c.faint);
            }
            self.ring(ui, &response, body, 10.0);
            let inner = body.shrink2(vec2(12.0, 8.0));
            let top = Rect::from_min_size(inner.min, vec2(inner.width(), 22.0));
            self.clipped(ui, top, &name, self.style(BODY, Weight::Regular, c.ink));
            let low = Rect::from_min_max(pos2(inner.left(), top.bottom()), inner.max);
            self.clipped(ui, low, &under, self.style(SMALL, Weight::Regular, c.dim));
            step = step.or(self.arrows(ui, &response, Modifiers::ALT));
            if response.clicked() {
                what = Some(Do::Open(Some(index)));
            }
            // Past a neighbour among the rows that are shown.
            if let Some(down) = step {
                let other = if down {
                    Some(place + 1)
                } else {
                    place.checked_sub(1)
                };
                if let Some(&to) = other.and_then(|p| shown.get(p)) {
                    what = Some(Do::Move(index, to));
                }
            }
        }
        if let Some((from, at)) = dropped {
            if let Some(&(_, to)) = rows.iter().find(|(row, _)| row.contains(at)) {
                what = Some(Do::Move(from, to));
            }
        }
        what
    }

    /// The arrows on a row that has the keyboard: true for down.
    fn arrows(&self, ui: &Ui, response: &egui::Response, with: Modifiers) -> Option<bool> {
        if !response.has_focus() {
            return None;
        }
        // Or egui moves the keyboard to the next control instead.
        let filter = EventFilter {
            vertical_arrows: true,
            ..EventFilter::default()
        };
        ui.memory_mut(|m| m.set_focus_lock_filter(response.id, filter));
        ui.input_mut(|i| {
            if with == Modifiers::ALT && !i.modifiers.alt {
                None
            } else if i.consume_key(with, Key::ArrowUp) {
                Some(false)
            } else if i.consume_key(with, Key::ArrowDown) {
                Some(true)
            } else {
                None
            }
        })
    }

    fn macro_editor(&mut self, ui: &mut Ui, state: &mut State) -> Option<Do> {
        let m = self.model;
        if state.draft.is_none() {
            self.card(ui, |page, ui| page.blank(ui, "zap", &m.t("macros.pick")));
            return None;
        }
        let mut what = None;
        let id = state.draft_id;
        self.card(ui, |page, ui| {
            ui.add_space(16.0);
            ui.push_id(("edit", id), |ui| what = page.macro_fields(ui, state));
            ui.add_space(16.0);
        });
        what
    }

    fn macro_fields(&mut self, ui: &mut Ui, state: &mut State) -> Option<Do> {
        let m = self.model;
        let c = self.c;
        let list = &m.state.macros;
        let mut draft = state.draft.take()?;
        let before = draft.item.clone();
        let item = &mut draft.item;
        let mut what = None;
        let body = self.style(BODY, Weight::Regular, c.ink);

        self.strong(ui, &m.t("macros.kind"));
        let kinds = [
            MacroKind::Open,
            MacroKind::Shortcut,
            MacroKind::Text,
            MacroKind::Command,
        ]
        .map(|k| (k, m.t(kind_key(k))));
        let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
        let field = Rect::from_min_size(row.min, vec2(row.width().min(240.0), 40.0));
        let field = self.flip(field, row);
        if let Some(kind) = self.drop_down(ui, field, &m.t("macros.kind"), &kinds, item.kind) {
            if kind != item.kind {
                // What the old kind held means nothing to the new one.
                item.kind = kind;
                item.target.clear();
                item.arguments = None;
                item.icon = None;
                what = Some(Do::Preview);
            }
        }
        ui.add_space(16.0);

        self.strong(ui, &m.t("macros.folder"));
        let folders: Vec<(usize, String)> = std::iter::once(m.t("macros.noFolder"))
            .chain(list.folders.iter().map(|f| f.name.clone()))
            .enumerate()
            .collect();
        let chosen = item
            .folder
            .as_ref()
            .and_then(|name| list.folders.iter().position(|f| f.name == *name))
            .map_or(0, |at| at + 1);
        let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
        let field = Rect::from_min_size(row.min, vec2(row.width().min(240.0), 40.0));
        let field = self.flip(field, row);
        if let Some(at) = self.drop_down(ui, field, &m.t("macros.folder"), &folders, chosen) {
            item.folder = at
                .checked_sub(1)
                .and_then(|at| list.folders.get(at))
                .map(|f| f.name.clone());
        }
        ui.add_space(16.0);

        self.text_field(ui, &m.t("macros.name"), "", &mut item.name, 200, 1);
        if item.name != before.name {
            let kept = cut(&item.name);
            state.shortened = kept != item.name;
            item.name = kept;
        }
        if state.shortened {
            ui.add_space(4.0);
            self.note(ui, &m.t("macros.shortened"));
        }
        ui.add_space(16.0);

        match item.kind {
            MacroKind::Shortcut => {
                self.strong(ui, &m.t("macros.shortcut"));
                let keys = if item.target.is_empty() {
                    m.t("macros.noShortcut")
                } else {
                    item.target.clone()
                };
                let style = self.style(BODY, Weight::Bold, c.ink);
                let lines = wrap(ui.painter(), &keys, style, m.rtl, ui.available_width() - 24.0);
                let tall = lines.len() as f32 * BODY * 1.35 + 8.0;
                let wide = lines.iter().map(|l| l.size().x).fold(0.0, f32::max) + 24.0;
                let (row, _) =
                    ui.allocate_exact_size(vec2(ui.available_width(), tall), Sense::hover());
                let at = Rect::from_min_size(row.min, vec2(wide, tall));
                let at = self.flip(at, row);
                ui.painter().rect_filled(at, 10.0, c.faint);
                let inner = at.shrink2(vec2(12.0, 4.0));
                self.lines(ui, inner, inner.top(), lines, style);
                ui.interact(at, ui.scope_id().with("keys"), Sense::hover())
                    .widget_info(|| WidgetInfo::labeled(Role::Label, true, &keys));
                ui.add_space(12.0);
                if self
                    .flow(ui, &[Btn::new(m.t("macros.record"), Kind::Plain)])
                    .is_some()
                {
                    what = Some(Do::Pick(Pick::Shortcut));
                }
            }
            MacroKind::Text => {
                let label = m.t("macros.text");
                self.text_field(ui, &label, "", &mut item.target, MAX_TEXT, 6);
            }
            MacroKind::Command => {
                let label = m.t("macros.command");
                self.text_field(ui, &label, "", &mut item.target, MAX_TARGET, 1);
            }
            MacroKind::Open => {
                let label = m.t("macros.opens");
                let target = self.text_field(ui, &label, "", &mut item.target, MAX_TARGET, 1);
                ui.add_space(12.0);
                let mut browse = Btn::new(m.t("macros.browse"), Kind::Plain);
                browse.glyph = Some("folder-open");
                if self.flow(ui, &[browse]).is_some() {
                    what = Some(Do::Pick(Pick::Target));
                }
                ui.add_space(16.0);
                let mut arguments = item.arguments.clone().unwrap_or_default();
                let label = m.t("macros.arguments");
                self.text_field(ui, &label, "", &mut arguments, MAX_TARGET, 1);
                item.arguments = Some(arguments).filter(|a| !a.is_empty());
                ui.add_space(16.0);
                // The picture follows the target once the typing stops, not on every key.
                let shown = (item.target.clone(), item.icon.clone());
                if target.lost_focus() && state.previewed.as_ref() != Some(&shown) {
                    what = Some(Do::Preview);
                }

                self.strong(ui, &m.t("macros.icon"));
                let preview = list
                    .preview
                    .as_ref()
                    .filter(|p| p.target == item.target && p.icon == item.icon)
                    .and_then(|p| p.png.as_ref());
                let (row, _) =
                    ui.allocate_exact_size(vec2(ui.available_width(), 36.0), Sense::hover());
                let tile = Rect::from_min_size(row.min, Vec2::splat(36.0));
                let tile = self.flip(tile, row);
                if let Some(png) = preview {
                    if state.picture.as_ref().is_none_or(|p| p.0 != *png) {
                        let texture = decoded(&unbase64(png)).ok().map(|image| {
                            ui.ctx()
                                .load_texture("macro-icon", image, TextureOptions::LINEAR)
                        });
                        state.picture = Some((png.clone(), texture));
                    }
                }
                let texture = preview
                    .and_then(|_| state.picture.as_ref())
                    .and_then(|p| p.1.as_ref());
                if let Some(texture) = texture {
                    let uv = Rect::from_min_max(pos2(0.0, 0.0), pos2(1.0, 1.0));
                    ui.painter().image(texture.id(), tile, uv, Color32::WHITE);
                    let name = m.t("macros.icon");
                    ui.interact(tile, ui.scope_id().with("icon"), Sense::hover())
                        .widget_info(|| WidgetInfo::labeled(Role::Image, true, &name));
                } else {
                    self.tile(ui, tile, "image");
                }
                ui.add_space(12.0);
                let mut own = Btn::new(m.t("macros.ownIcon"), Kind::Ghost);
                own.enabled = item.icon.is_some();
                let buttons = [Btn::new(m.t("macros.chooseIcon"), Kind::Plain), own];
                match self.flow(ui, &buttons) {
                    Some(0) => what = Some(Do::Pick(Pick::Icon)),
                    Some(_) => what = Some(Do::OwnIcon),
                    None => {}
                }
                if let Some(path) = &item.icon {
                    let (row, _) =
                        ui.allocate_exact_size(vec2(ui.available_width(), 20.0), Sense::hover());
                    self.clipped(ui, row, path, self.style(SMALL, Weight::Regular, c.dim));
                    ui.interact(row, ui.scope_id().with("icon-path"), Sense::hover())
                        .widget_info(|| WidgetInfo::labeled(Role::Label, true, path));
                }
            }
        }

        if draft.item != before {
            state.problem = None;
            // What is on its way is no longer what is typed.
            state.saving = None;
        }
        if let Some(problem) = state.problem {
            ui.add_space(16.0);
            let style = Style {
                colour: c.danger,
                ..body
            };
            self.paragraph(ui, &m.t(problem), style, false);
        }
        ui.add_space(16.0);
        let is_new = draft.index.is_none();
        state.draft = Some(draft);

        let cancel = m.t("common.cancel");
        let save = m.t("common.save");
        let delete = m.t("common.delete");
        let cancel_wide = self.button_width(ui, &cancel, None, false);
        let save_wide = self.button_width(ui, &save, None, false);
        let delete_wide = self.button_width(ui, &delete, Some("trash"), false);
        let all = ui.available_width();
        let one = is_new || delete_wide + cancel_wide + save_wide + 24.0 <= all;
        let height = if one { 40.0 } else { 92.0 };
        let (area, _) = ui.allocate_exact_size(vec2(all, height), Sense::hover());
        if !is_new {
            let at = Rect::from_min_size(area.min, vec2(delete_wide, 40.0));
            let at = self.flip(at, area);
            if self.button(ui, at, &delete, Some("trash"), Kind::Danger, true, false) {
                what = Some(Do::AskDelete);
            }
        }
        let y = area.bottom() - 40.0;
        let x = area.right() - save_wide;
        let at = Rect::from_min_size(pos2(x, y), vec2(save_wide, 40.0));
        let at = self.flip(at, area);
        if self.button(ui, at, &save, None, Kind::Primary, true, false) {
            what = Some(Do::Save);
        }
        let at = Rect::from_min_size(pos2(x - 12.0 - cancel_wide, y), vec2(cancel_wide, 40.0));
        let at = self.flip(at, area);
        if self.button(ui, at, &cancel, None, Kind::Plain, true, false) {
            what = Some(Do::Leave);
        }
        what
    }

    pub(super) fn macro_dialog(&mut self, ui: &mut Ui, dialog: Dialog) {
        let mut state = std::mem::take(&mut self.view.macros);
        if std::mem::take(&mut state.refocus) {
            self.view.fresh = true;
        }
        match dialog {
            Dialog::DeleteMacro(index) => self.delete_dialog(ui, &mut state, index),
            Dialog::Folders => self.folders_dialog(ui, &mut state),
            _ => self.unsaved_dialog(ui, &mut state),
        }
        self.view.macros = state;
    }

    fn question(&mut self, ui: &mut Ui, title: &str, body: &str, buttons: &[Btn]) -> Option<usize> {
        let text = |page: &mut Self, ui: &mut Ui| {
            let style = page.style(BODY, Weight::Regular, page.c.ink);
            page.paragraph(ui, body, style, false);
        };
        self.modal(ui, title, text, buttons)
    }

    fn delete_dialog(&mut self, ui: &mut Ui, state: &mut State, index: usize) {
        let m = self.model;
        let list = &m.state.macros;
        let Some(item) = list.items.get(index) else {
            self.close_dialog(ui);
            return;
        };
        let name = label(item, &m.t("macros.new"));
        let title = m.t("macros.deleteTitle").replace("{name}", &name);
        let buttons = [
            Btn::new(m.t("common.cancel"), Kind::Plain),
            Btn::new(m.t("common.delete"), Kind::Danger),
        ];
        let body = m.t("macros.deleteBody");
        let Some(pressed) = self.question(ui, &title, &body, &buttons) else {
            return;
        };
        if pressed == 1 {
            let mut items = list.items.clone();
            items.remove(index);
            state.saving = Some(Saving {
                revision: list.revision,
                items: items.clone(),
                folders: list.folders.clone(),
                draft: true,
                renames: None,
                after: After::Stay,
            });
            self.acts.push(Act::Send(Command::SaveMacros {
                revision: list.revision,
                items,
                folders: list.folders.clone(),
            }));
        }
        self.close_dialog(ui);
    }

    fn unsaved_buttons(&self) -> [Btn; 3] {
        let m = self.model;
        [
            Btn::new(m.t("common.cancel"), Kind::Plain),
            Btn::new(m.t("macros.discard"), Kind::Danger),
            Btn::new(m.t("common.save"), Kind::Primary),
        ]
    }

    fn unsaved_dialog(&mut self, ui: &mut Ui, state: &mut State) {
        let m = self.model;
        let list = &m.state.macros;
        let buttons = self.unsaved_buttons();
        let title = m.t("macros.unsavedTitle");
        let body = m.t("macros.unsavedBody");
        let Some(pressed) = self.question(ui, &title, &body, &buttons) else {
            return;
        };
        let told: Vec<Command> = match pressed {
            1 => {
                self.close_dialog(ui);
                state.discard(list).into_iter().collect()
            }
            2 => {
                let after = state.after;
                let held = matches!(after, After::Window | After::Quit);
                let folders = held
                    && state
                        .folders
                        .as_ref()
                        .is_some_and(|f| f.is_dirty(&list.folders));
                let draft = !held || state.draft.as_ref().is_some_and(Draft::is_dirty);
                let dialog = &mut self.view.dialog;
                *dialog = None;
                state.save(list, dialog, (draft, folders), after)
            }
            _ => {
                self.close_dialog(ui);
                Vec::new()
            }
        };
        self.acts.extend(told.into_iter().map(Act::Send));
        ui.ctx().request_repaint();
    }

    fn folders_dialog(&mut self, ui: &mut Ui, state: &mut State) {
        let m = self.model;
        let list = &m.state.macros;
        let open = state
            .folders
            .get_or_insert_with(|| Folders::of(&list.folders));
        if open.asking {
            let buttons = self.unsaved_buttons();
            let title = m.t("macros.unsavedTitle");
            let body = m.t("macros.unsavedBody");
            let pressed = self.question(ui, &title, &body, &buttons);
            match pressed {
                Some(0) => {
                    open.asking = false;
                    state.refocus = true;
                }
                Some(1) => {
                    state.folders = None;
                    state.problem = None;
                    self.close_dialog(ui);
                }
                Some(_) => {
                    let dialog = &mut self.view.dialog;
                    let told = state.save(list, dialog, (false, true), After::Stay);
                    self.acts.extend(told.into_iter().map(Act::Send));
                }
                // Esc on the question goes back to the folders.
                None if self.view.dialog.is_none() => {
                    open.asking = false;
                    state.refocus = true;
                    self.view.dialog = Some(Dialog::Folders);
                }
                None => return,
            }
            ui.ctx().request_repaint();
            return;
        }
        let problem = state.problem;
        let buttons = [
            Btn::new(m.t("common.cancel"), Kind::Plain),
            Btn::new(m.t("common.save"), Kind::Primary),
        ];
        let body = |page: &mut Self, ui: &mut Ui| page.folder_rows(ui, open, problem);
        let pressed = self.modal(ui, &m.t("macros.folders"), body, &buttons);
        if pressed == Some(1) {
            let dialog = &mut self.view.dialog;
            let told = state.save(list, dialog, (false, true), After::Stay);
            self.acts.extend(told.into_iter().map(Act::Send));
        } else if pressed == Some(0) || self.view.dialog.is_none() {
            // Cancel, Esc and a press outside: what was changed is asked about.
            if open.is_dirty(&list.folders) {
                open.asking = true;
                state.refocus = true;
                self.view.dialog = Some(Dialog::Folders);
            } else {
                state.folders = None;
                state.problem = None;
                self.view.dialog = None;
            }
        } else {
            return;
        }
        ui.ctx().request_repaint();
    }

    fn folder_rows(&mut self, ui: &mut Ui, open: &mut Folders, problem: Option<&'static str>) {
        let m = self.model;
        let mut removed = None;
        for (at, row) in open.rows.iter_mut().enumerate() {
            ui.push_id(("folder", row.id), |ui| {
                let (line, _) =
                    ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
                let field = Rect::from_min_max(line.min, pos2(line.right() - 48.0, line.bottom()));
                let field = self.flip(field, line);
                let mut child = ui.new_child(UiBuilder::new().id_salt("name").max_rect(field));
                let before = row.name.clone();
                self.search_field(&mut child, &m.t("macros.folderName"), &mut row.name);
                if row.name != before {
                    row.name = cut(&row.name);
                }
                let trash =
                    Rect::from_min_size(pos2(line.right() - 40.0, line.top()), Vec2::splat(40.0));
                let trash = self.flip(trash, line);
                let spoken = m.t("macros.removeFolder").replace("{name}", &row.name);
                if self.button(ui, trash, &spoken, Some("trash"), Kind::Ghost, true, true) {
                    removed = Some(at);
                }
                if self.check(ui, &m.t("macros.scene"), row.scene, true) {
                    row.scene = !row.scene;
                }
                if self.check(ui, &m.t("macros.closeOthers"), row.close_others, row.scene) {
                    row.close_others = !row.close_others;
                }
            });
            ui.add_space(12.0);
        }
        if let Some(at) = removed {
            open.rows.remove(at);
        }
        let mut add = Btn::new(m.t("macros.addFolder"), Kind::Plain);
        add.glyph = Some("plus");
        add.enabled = open.rows.len() < MAX_FOLDERS;
        if self.flow(ui, &[add]).is_some() {
            open.add(&m.t("macros.folderName"));
        }
        if let Some(problem) = problem {
            ui.add_space(12.0);
            let style = self.style(BODY, Weight::Regular, self.c.danger);
            self.paragraph(ui, &m.t(problem), style, false);
        }
    }

    /// A check box with its label. True when it was pressed.
    fn check(&self, ui: &mut Ui, label: &str, on: bool, enabled: bool) -> bool {
        let c = self.c;
        let ink = if enabled { c.ink } else { c.dim };
        let style = self.style(BODY, Weight::Regular, ink);
        let wide = ui.available_width();
        let lines = wrap(ui.painter(), label, style, self.model.rtl, wide - 28.0);
        let words = BODY * 1.35 * lines.len() as f32;
        let (row, _) = ui.allocate_exact_size(vec2(wide, (words + 8.0).max(28.0)), Sense::hover());
        let sense = if enabled {
            Sense::click()
        } else {
            Sense::hover()
        };
        let id: Id = ui.scope_id().with(("check", label));
        let response = ui.interact(row, id, sense);
        response.widget_info(|| WidgetInfo::selected(Role::CheckBox, enabled, on, label));
        let square = Rect::from_min_size(pos2(row.left(), row.center().y - 9.0), Vec2::splat(18.0));
        let square = self.flip(square, row);
        let fill = if on && enabled { c.accent } else { c.card };
        ui.painter().rect(
            square,
            4.0,
            fill,
            Stroke::new(1.0, c.edge),
            StrokeKind::Inside,
        );
        if on {
            let at = square.center();
            let tick = if enabled { c.on_accent } else { c.dim };
            let stroke = Stroke::new(2.0, tick);
            ui.painter()
                .line_segment([at + vec2(-5.0, 0.0), at + vec2(-1.0, 4.0)], stroke);
            ui.painter()
                .line_segment([at + vec2(-1.0, 4.0), at + vec2(5.0, -4.0)], stroke);
        }
        let text = Rect::from_min_max(pos2(row.left() + 28.0, row.top()), row.max);
        let text = self.flip(text, row);
        self.lines(ui, text, row.center().y - words / 2.0, lines, style);
        self.ring(ui, &response, square, 4.0);
        enabled && response.on_hover_cursor(CursorIcon::PointingHand).clicked()
    }
}
