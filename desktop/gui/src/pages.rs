//! The pages. A right-to-left language mirrors every
//! rectangle and aligns every line to the right.

use std::collections::{BTreeMap, HashMap};
use std::sync::Arc;

use edgepad_core::{
    CaptureKind, Command, Direction, Facing, Finished, Link, MediaStatus, Snapshot, Stage, Status,
    Switch, VideoState, WebcamState,
};
use egui::epaint::{Mesh, Vertex};
use egui::{
    pos2, vec2, Align2, Color32, CursorIcon, Galley, Id, Rect, Response, Role, Sense, Stroke,
    StrokeKind, TextureHandle, Ui, Vec2, WidgetInfo,
};

use crate::text::{line, wrap, Style, Weight};
use crate::theme::{colours, Colours};
use crate::{format, icons};

pub mod agents;
pub mod devices;
pub mod files;
pub mod macros;
pub mod screen;
pub mod settings;
pub mod widgets;

pub use widgets::{Btn, Kind};

pub const PAGES: [(&str, &str, &str); 9] = [
    ("home", "house", "nav.home"),
    ("screen", "monitor-smartphone", "nav.screen"),
    ("camera", "camera", "nav.camera"),
    ("files", "folder-up", "nav.files"),
    ("macros", "zap", "nav.macros"),
    ("devices", "smartphone", "nav.devices"),
    ("integrations", "plug", "nav.integrations"),
    ("developers", "code", "nav.developers"),
    ("settings", "settings", "nav.settings"),
];

/// What a page asks the app to do.
#[derive(Debug, PartialEq)]
pub enum Act {
    Send(Command),
    Go(&'static str),
    /// The screen's picture alone, or back.
    FullScreen(bool),
    /// A photo of the camera's picture.
    Photo,
    /// Start recording the camera, or stop.
    Record,
    ShowCapture(u32),
    WebcamSetup,
    WebcamRemove,
}

macro_rules! languages {
    ($($code:literal),*) => {
        [$(($code, include_str!(concat!("../strings/", $code, ".json")))),*]
    };
}

const LANGUAGES: [(&str, &str); 15] = languages!(
    "ar", "de", "en", "es", "fr", "hi", "it", "ja", "ko", "nl", "pl", "pt-BR", "ru", "tr",
    "zh-Hans"
);

/// The language's file with what the engine sent over it. A language without a file is said in English.
pub fn table(code: &str, sent: &BTreeMap<String, String>) -> BTreeMap<String, String> {
    let file = |code: &str| {
        LANGUAGES
            .iter()
            .find(|(c, _)| *c == code)
            .and_then(|(_, json)| serde_json::from_str::<BTreeMap<String, String>>(json).ok())
    };
    let mut table = file("en").unwrap_or_default();
    table.extend(file(code).unwrap_or_default());
    table.extend(sent.clone());
    table
}

pub struct Model {
    pub state: Snapshot,
    pub strings: BTreeMap<String, String>,
    /// The language's code, for sizes and times.
    pub language: String,
    pub rtl: bool,
    pub page: &'static str,
    pub dark: bool,
    /// The newest picture of the screen and of the camera.
    pub pictures: [Option<TextureHandle>; 2],
    pub videos: HashMap<u8, VideoState>,
    pub webcam: Option<WebcamState>,
}

impl Model {
    pub fn t(&self, key: &str) -> String {
        self.strings
            .get(key)
            .cloned()
            .unwrap_or_else(|| key.to_string())
    }

    fn named(&self, key: &str, name: &str) -> String {
        self.t(key).replace("{name}", name)
    }
}

/// An alert: its icon, its sentence and its buttons.
type Notice = (&'static str, String, Vec<(String, Command, Kind, bool)>);

/// What a stage with no picture says: its icon, its sentence, and a button with its label, icon, look and
/// command. A button without a command goes to pairing.
type StageSays = (
    &'static str,
    String,
    Option<(String, Option<&'static str>, Kind, Option<Command>)>,
);

/// What every part of a page needs: where it mirrors, in which colours, and what only the window knows.
pub struct Page<'a> {
    model: &'a Model,
    view: &'a mut View,
    c: Colours,
    acts: Vec<Act>,
}

/// The dialog that is open. There is only ever one.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Dialog {
    Pair,
    RemoveWebcam,
    /// The macro's place in the list.
    DeleteMacro(usize),
    Unsaved,
    Folders,
}

impl Dialog {
    /// The dialog of that name, for the pictures CI takes.
    pub fn named(name: &str) -> Option<Self> {
        match name {
            "pair" => Some(Dialog::Pair),
            "removeWebcam" => Some(Dialog::RemoveWebcam),
            "deleteMacro" => Some(Dialog::DeleteMacro(0)),
            "unsaved" => Some(Dialog::Unsaved),
            "folders" => Some(Dialog::Folders),
            _ => None,
        }
    }
}

/// What only the window knows. It goes when the window does.
#[derive(Default)]
pub struct View {
    pub screen: screen::State,
    pub files: files::State,
    pub macros: macros::State,
    pub devices: devices::State,
    pub agents: agents::State,
    pub settings: settings::State,
    pub dialog: Option<Dialog>,
    /// The window shows the screen's picture alone.
    pub full: bool,
    /// There is no decoder here: the engine is told, and a live picture is said to be elsewhere.
    pub window_only: bool,
    /// The decoder gave up on the screen's stream, or the camera's.
    pub broken: [bool; 2],
    /// The key of the sentence in the toast, and when by egui's clock it goes.
    toast: Option<(&'static str, Option<f64>)>,
    /// The dialog on screen and what had the keyboard before it.
    held: Option<(Dialog, Option<Id>)>,
    /// The dialog was not there a frame ago.
    fresh: bool,
    /// The page is to be shown from its top.
    top: bool,
    /// The skip link was pressed.
    skip: bool,
}

impl View {
    /// Says for six seconds why a command was refused.
    pub fn fail(&mut self, key: &'static str) {
        self.toast = Some((key, None));
    }
}

const TOAST: f64 = 6.0;

/// Goes to a page, and gives what the engine is to be told about arriving and leaving.
/// `devices/pair` is the Devices page with the pairing dialog up.
pub fn arrive(model: &mut Model, view: &mut View, to: &str) -> Vec<Command> {
    let pair = to == "devices/pair";
    let to = if pair { "devices" } else { to };
    let page = PAGES.iter().find(|p| p.0 == to).map_or("home", |p| p.0);
    let mut told = Vec::new();
    // Whatever way the dialog goes, the pairing code goes with it.
    if view.dialog.take() == Some(Dialog::Pair) {
        told.push(Command::ClosePairing);
    }
    if pair {
        view.dialog = Some(Dialog::Pair);
        // The code is a secret: it is asked for only while the dialog is up.
        let pairing = &model.state.pairing;
        if pairing.qr_allowed && pairing.listening {
            told.push(Command::OpenPairing);
        }
    }
    // Security is held open only while its page is in front.
    if page != "devices" && model.state.security.open {
        told.push(Command::CloseSecurity);
    }
    view.devices.arrive();
    if model.page != page {
        told.extend(leave(model));
        view.full = false;
    }
    model.page = page;
    view.top = true;
    // A plugin an update left behind is brought up to date.
    if matches!(page, "integrations" | "developers") {
        told.push(Command::RefreshAgents);
    }
    told
}

/// A picture goes with its page: it is cleared, and the engine hears that nobody shows it.
fn leave(model: &mut Model) -> Option<Command> {
    let (stream, told) = match model.page {
        "screen" => (2, model.state.screen.status),
        "camera" => (3, model.state.camera.status),
        _ => return None,
    };
    // An installed webcam goes on without its page.
    let webcam = matches!(model.webcam, Some(WebcamState::Ready | WebcamState::InUse));
    if stream == 3 && webcam {
        return None;
    }
    let on = model
        .videos
        .get(&stream)
        .is_some_and(|v| v.state != Stage::Off);
    if !on && told == MediaStatus::Off {
        return None;
    }
    model.videos.remove(&stream);
    model.pictures[usize::from(stream) - 2] = None;
    Some(Command::CloseVideo { stream })
}

impl Page<'_> {
    /// Opens a dialog. The pairing code is asked for as its dialog opens.
    pub fn open_dialog(&mut self, dialog: Dialog) {
        let pairing = &self.model.state.pairing;
        if dialog == Dialog::Pair && pairing.qr_allowed && pairing.listening {
            self.acts.push(Act::Send(Command::OpenPairing));
        }
        self.view.dialog = Some(dialog);
    }

    pub fn close_dialog(&mut self, ui: &Ui) {
        if self.view.dialog.take() == Some(Dialog::Pair) {
            self.acts.push(Act::Send(Command::ClosePairing));
        }
        // The next frame gives the keyboard back.
        ui.ctx().request_repaint();
    }

    /// Moves the keyboard into a dialog that came and back from one that went, and draws it.
    fn dialogs(&mut self, ui: &mut Ui) {
        let view = &mut *self.view;
        view.fresh = false;
        match (view.dialog, view.held) {
            (Some(now), None) => {
                view.held = Some((now, ui.memory(egui::Memory::focused)));
                view.fresh = true;
            }
            (Some(now), Some((before, back))) if now != before => {
                view.held = Some((now, back));
                view.fresh = true;
            }
            (None, Some((_, back))) => {
                view.held = None;
                if let Some(back) = back {
                    ui.memory_mut(|m| m.request_focus(back));
                }
            }
            _ => {}
        }
        match self.view.dialog {
            Some(Dialog::Pair) => self.pair_dialog(ui),
            Some(Dialog::RemoveWebcam) => self.webcam_dialog(ui),
            Some(dialog) => self.macro_dialog(ui, dialog),
            None => {}
        }
    }

    fn webcam_dialog(&mut self, ui: &mut Ui) {
        let m = self.model;
        let buttons = [
            Btn::new(m.t("common.cancel"), Kind::Plain),
            Btn::new(m.t("webcam.remove"), Kind::Danger),
        ];
        let body = |page: &mut Self, ui: &mut Ui| {
            let style = page.style(BODY, Weight::Regular, page.c.ink);
            page.paragraph(ui, &m.t("webcam.removeBody"), style, false);
        };
        if let Some(pressed) = self.modal(ui, &m.t("webcam.removeTitle"), body, &buttons) {
            if pressed == 1 {
                self.acts.push(Act::WebcamRemove);
            }
            self.close_dialog(ui);
        }
    }

    fn toast(&mut self, ui: &Ui) {
        let Some((key, until)) = self.view.toast else {
            return;
        };
        let now = ui.input(|i| i.time);
        let until = until.unwrap_or(now + TOAST);
        if now >= until {
            self.view.toast = None;
            return;
        }
        self.view.toast = Some((key, Some(until)));
        ui.ctx()
            .request_repaint_after(std::time::Duration::from_secs_f64(until - now));
        self.toast_box(ui, &self.model.t(key));
    }
}

const GAP: f32 = 32.0;
const SMALL: f32 = 13.0;
const BODY: f32 = 15.0;
const TITLE: f32 = 20.0;

impl Page<'_> {
    pub fn style(&self, size: f32, weight: Weight, colour: Color32) -> Style {
        Style {
            size,
            weight,
            colour,
        }
    }

    /// `rect` as it lies in a right-to-left language inside `within`.
    pub fn flip(&self, rect: Rect, within: Rect) -> Rect {
        if !self.model.rtl {
            return rect;
        }
        let left = within.left() + (within.right() - rect.right());
        Rect::from_min_size(pos2(left, rect.top()), rect.size())
    }

    /// Text in `rect` from its start, centred on its height, and known to screen readers. What does not
    /// fit the width goes on the next line: nothing runs past its padding.
    pub fn put(&self, ui: &mut Ui, rect: Rect, text: &str, style: Style) {
        let lines = wrap(ui.painter(), text, style, self.model.rtl, rect.width());
        let step = style.size * 1.35;
        let top = rect.center().y - step * lines.len() as f32 / 2.0;
        self.lines(ui, rect, top, lines, style);
        // Where it lies inside its own `ui`: the same after scrolling.
        let at = (rect.min - ui.max_rect().min).round();
        let id = ui
            .scope_id()
            .with(("text", at.x.to_bits(), at.y.to_bits(), text));
        ui.interact(rect, id, Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Label, true, text));
    }

    /// Lines already broken, down from `top`, each at the start side of `rect`.
    pub fn lines(&self, ui: &Ui, rect: Rect, top: f32, lines: Vec<Arc<Galley>>, style: Style) {
        let step = style.size * 1.35;
        for (i, galley) in lines.into_iter().enumerate() {
            let x = if self.model.rtl {
                rect.right() - galley.size().x
            } else {
                rect.left()
            };
            let middle = top + step * (i as f32 + 0.5);
            let at = pos2(x, middle - galley.size().y / 2.0);
            ui.painter().galley(at, galley, style.colour);
        }
    }

    pub fn width(&self, ui: &Ui, text: &str, style: Style) -> f32 {
        line(ui.painter(), text, style, self.model.rtl).size().x
    }

    /// Lines of text down the page, in the width there is.
    pub fn paragraph(&self, ui: &mut Ui, text: &str, style: Style, centred: bool) {
        let width = ui.available_width();
        for galley in wrap(ui.painter(), text, style, self.model.rtl, width) {
            let height = style.size * 1.5;
            let (rect, _) = ui.allocate_exact_size(vec2(width, height), Sense::hover());
            let x = if centred {
                rect.center().x - galley.size().x / 2.0
            } else if self.model.rtl {
                rect.right() - galley.size().x
            } else {
                rect.left()
            };
            let at = pos2(x, rect.center().y - galley.size().y / 2.0);
            ui.painter().galley(at, galley, style.colour);
        }
        let id = ui.scope_id().with(("paragraph", text));
        ui.interact(ui.min_rect(), id, Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Label, true, text));
    }

    /// The ring around whatever the keyboard is on.
    pub fn ring(&self, ui: &Ui, response: &Response, rect: Rect, radius: f32) {
        if response.has_focus() {
            ui.painter().rect_stroke(
                rect.expand(2.0),
                radius + 2.0,
                Stroke::new(2.0, self.c.accent),
                StrokeKind::Outside,
            );
        }
    }

    /// Something that can be pressed: named for screen readers, reachable by keyboard.
    pub fn press(&self, ui: &mut Ui, rect: Rect, id: Id, name: &str, enabled: bool) -> Response {
        let sense = if enabled {
            Sense::click()
        } else {
            Sense::hover()
        };
        let response = ui.interact(rect, id, sense);
        response.widget_info(|| WidgetInfo::labeled(Role::Button, enabled, name));
        if enabled {
            return response.on_hover_cursor(CursorIcon::PointingHand);
        }
        response
    }

    pub fn button_width(&self, ui: &Ui, label: &str, glyph: Option<&str>, icon_only: bool) -> f32 {
        if icon_only {
            return 40.0;
        }
        let style = self.style(BODY, Weight::Bold, self.c.ink);
        let icon = if glyph.is_some() { 28.0 } else { 0.0 };
        self.width(ui, label, style) + icon + 32.0
    }

    #[allow(clippy::too_many_arguments)]
    pub fn button(
        &self,
        ui: &mut Ui,
        rect: Rect,
        label: &str,
        glyph: Option<&str>,
        kind: Kind,
        enabled: bool,
        icon_only: bool,
    ) -> bool {
        let look = (label, glyph, kind);
        self.button_response(ui, rect, look, enabled, icon_only)
            .clicked()
    }

    fn button_response(
        &self,
        ui: &mut Ui,
        rect: Rect,
        (label, glyph, kind): (&str, Option<&str>, Kind),
        enabled: bool,
        icon_only: bool,
    ) -> Response {
        let id = ui.scope_id().with(("button", label));
        let response = self.press(ui, rect, id, label, enabled);
        let c = self.c;
        let hovered = enabled && response.hovered();
        let (mut fill, mut ink) = match kind {
            Kind::Plain => (c.faint, c.ink),
            Kind::Primary if enabled => (c.accent, c.on_accent),
            Kind::Primary => (c.faint, c.ink),
            Kind::Ghost if hovered => (c.faint, c.ink),
            Kind::Ghost => (Color32::TRANSPARENT, c.ink),
            Kind::Danger => (c.faint, c.danger),
            Kind::GhostDanger if hovered => (c.faint, c.danger),
            Kind::GhostDanger => (Color32::TRANSPARENT, c.danger),
            Kind::Pressed => (c.accent_soft, c.accent),
        };
        if kind == Kind::Pressed {
            response.widget_info(|| WidgetInfo::selected(Role::Button, enabled, true, label));
        }
        if hovered && !matches!(kind, Kind::Ghost | Kind::GhostDanger) {
            fill = fill.gamma_multiply(0.92);
        }
        if !enabled {
            ink = c.dim;
        }
        ui.painter().rect_filled(rect, 10.0, fill);
        self.ring(ui, &response, rect, 10.0);
        let style = self.style(BODY, Weight::Bold, ink);
        let text = if icon_only {
            0.0
        } else {
            self.width(ui, label, style)
        };
        let glyph_space = match glyph {
            Some(_) if icon_only => 20.0,
            Some(_) => 28.0,
            None => 0.0,
        };
        let inner = Rect::from_center_size(rect.center(), vec2(text + glyph_space, rect.height()));
        if let Some(glyph) = glyph {
            let at = Rect::from_min_size(
                pos2(inner.left(), inner.center().y - 10.0),
                Vec2::splat(20.0),
            );
            icons::icon(ui.painter(), glyph, self.flip(at, inner), ink);
        }
        if !icon_only {
            let at = Rect::from_min_max(pos2(inner.left() + glyph_space, inner.top()), inner.max);
            let galley = line(ui.painter(), label, style, self.model.rtl);
            let area = self.flip(at, inner);
            let place = Align2::CENTER_CENTER.anchor_size(area.center(), galley.size());
            ui.painter().galley(place.min, galley, ink);
        }
        response
    }

    /// A button on a line of its own, centred.
    pub fn lone_button(&self, ui: &mut Ui, label: &str, glyph: Option<&str>, kind: Kind) -> bool {
        let width = self.button_width(ui, label, glyph, false);
        let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
        let rect = Rect::from_center_size(row.center(), vec2(width, 40.0));
        self.button(ui, rect, label, glyph, kind, true, false)
    }

    /// A heading with what may be done about it at its far end.
    pub fn heading(&self, ui: &mut Ui, text: &str, size: f32) -> Rect {
        let (rect, _) = ui.allocate_exact_size(
            vec2(ui.available_width(), (size * 1.25).max(40.0)),
            Sense::hover(),
        );
        self.put(ui, rect, text, self.style(size, Weight::Black, self.c.ink));
        rect
    }

    pub fn blank(&self, ui: &mut Ui, glyph: &str, title: &str) {
        ui.add_space(48.0);
        let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
        let at = Rect::from_center_size(rect.center(), Vec2::splat(40.0));
        icons::icon(ui.painter(), glyph, at, self.c.dim);
        ui.add_space(12.0);
        self.paragraph(
            ui,
            title,
            self.style(TITLE, Weight::Black, self.c.ink),
            true,
        );
        ui.add_space(12.0);
    }

    /// A card drawn behind what `inside` lays out.
    pub fn card(&mut self, ui: &mut Ui, inside: impl FnOnce(&mut Self, &mut Ui)) {
        let background = ui.painter().add(egui::Shape::Noop);
        let outer = ui.available_rect_before_wrap();
        let mut content = outer.shrink2(vec2(24.0, 0.0));
        content.min.y += 8.0;
        let mut child = ui.new_child(egui::UiBuilder::new().max_rect(content));
        inside(self, &mut child);
        let used = Rect::from_min_max(
            outer.min,
            pos2(outer.right(), child.min_rect().bottom() + 8.0),
        );
        ui.painter().set(
            background,
            egui::Shape::rect_filled(used, 16.0, self.c.card),
        );
        ui.allocate_rect(used, Sense::hover());
    }

    /// A line between two rows of a card.
    pub fn rule(&self, ui: &mut Ui) {
        let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 1.0), Sense::hover());
        ui.painter().rect_filled(rect, 0.0, self.c.line);
    }

    pub fn tile(&self, ui: &Ui, rect: Rect, glyph: &str) {
        ui.painter().rect_filled(rect, 10.0, self.c.faint);
        let at = Rect::from_center_size(rect.center(), Vec2::splat(20.0));
        icons::icon(ui.painter(), glyph, at, self.c.dim);
    }

    /// A switch of the settings.
    pub fn switch(&mut self, ui: &mut Ui, key: Switch, label: &str) {
        let on = self.model.state.settings.is_on(key);
        self.toggle(ui, label, on, Command::SetSwitch { key, on: !on });
    }

    fn can_show(&self) -> bool {
        self.model
            .state
            .phone
            .as_ref()
            .is_some_and(|p| p.link == Link::Network)
    }

    /// The same things the top of the tray menu says, each with its fix.
    fn notices(&mut self, ui: &mut Ui) {
        let a = &self.model.state.alerts;
        let m = self.model;
        let mut rows: Vec<Notice> = Vec::new();
        let mut fix = |what: String, label: &str, cmd: Command| {
            rows.push((
                "circle-alert",
                what,
                vec![(m.t(label), cmd, Kind::Plain, true)],
            ));
        };
        use edgepad_core::Target;
        if let Some(problem) = &a.network_problem {
            let what = Target::Log;
            fix(
                problem.clone(),
                "alert.networkFix",
                Command::OpenLink { what },
            );
        }
        if a.firewall {
            fix(
                m.t("alert.firewall"),
                "tray.firewall",
                Command::AllowFirewall,
            );
        }
        if a.bluetooth_hint {
            let what = Target::Bluetooth;
            fix(
                m.t("alert.bluetooth"),
                "tray.bluetooth",
                Command::OpenLink { what },
            );
        }
        if a.restart_admin {
            fix(
                m.t("alert.admin"),
                "tray.admin",
                Command::RestartAsAdministrator,
            );
        }
        if a.driver_missing {
            let what = Target::Drivers;
            fix(
                m.t("alert.driver"),
                "alert.getDriver",
                Command::OpenLink { what },
            );
        }
        if let Some(offer) = &a.update {
            let on = !offer.installing;
            rows.insert(
                0,
                (
                    "download",
                    m.named("tray.update", &offer.version),
                    vec![
                        (m.t("tray.skip"), Command::UpdateSkip, Kind::Ghost, on),
                        (m.t("tray.later"), Command::UpdateLater, Kind::Ghost, on),
                        (
                            offer.label.clone(),
                            Command::InstallUpdate,
                            Kind::Primary,
                            on,
                        ),
                    ],
                ),
            );
        }
        if rows.is_empty() {
            return;
        }
        self.card(ui, |page, ui| {
            for (i, (glyph, what, buttons)) in rows.into_iter().enumerate() {
                if i > 0 {
                    page.rule(ui);
                }
                let colour = if glyph == "download" {
                    page.c.accent
                } else {
                    page.c.danger
                };
                ui.add_space(8.0);
                page.paragraph(
                    ui,
                    &what,
                    page.style(BODY, Weight::Regular, page.c.ink),
                    false,
                );
                let (row, _) =
                    ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
                let at =
                    Rect::from_min_size(pos2(row.left(), row.center().y - 10.0), Vec2::splat(20.0));
                icons::icon(ui.painter(), glyph, page.flip(at, row), colour);
                let mut right = row.right();
                for (label, command, kind, enabled) in buttons.into_iter().rev() {
                    let width = page.button_width(ui, &label, None, false);
                    let rect = Rect::from_min_max(
                        pos2(right - width, row.top()),
                        pos2(right, row.bottom()),
                    );
                    right -= width + 12.0;
                    let rect = page.flip(rect, row);
                    if page.button(ui, rect, &label, None, kind, enabled, false) {
                        page.acts.push(Act::Send(command));
                    }
                }
                ui.add_space(8.0);
            }
        });
        ui.add_space(GAP);
    }

    fn home(&mut self, ui: &mut Ui) {
        let m = self.model;
        let c = self.c;
        self.notices(ui);
        let problem = m.state.status.problem.then(|| m.state.status.text.clone());
        let Some(phone) = &m.state.phone else {
            self.heading(ui, &m.t("home.pairTitle"), 36.0);
            if let Some(problem) = problem {
                self.paragraph(
                    ui,
                    &problem,
                    self.style(BODY, Weight::Regular, c.danger),
                    false,
                );
            }
            self.blank(ui, "qr-code", &m.state.status.text);
            if self.lone_button(ui, &m.t("tray.pair"), Some("qr-code"), Kind::Primary) {
                self.acts.push(Act::Go("devices/pair"));
            }
            return;
        };

        // The phone, its name and what is known about it.
        ui.add_space(16.0);
        let width = ui.available_width();
        let (hero, _) = ui.allocate_exact_size(vec2(width, 253.0), Sense::hover());
        let handset = self.flip(Rect::from_min_size(hero.min, vec2(120.0, 253.0)), hero);
        self.handset(ui, handset, &m.t("home.phone"));
        let words = self.flip(
            Rect::from_min_max(pos2(hero.left() + 168.0, hero.top()), hero.max),
            hero,
        );
        let middle = words.center().y;
        let name =
            Rect::from_min_size(pos2(words.left(), middle - 56.0), vec2(words.width(), 64.0));
        self.put(
            ui,
            name,
            &phone.name,
            self.style(48.0, Weight::Black, c.ink),
        );
        let (glyph, link) = match phone.link {
            Link::Network => ("wifi", "conn.network"),
            Link::Bluetooth => ("bluetooth", "conn.bluetooth"),
        };
        let mut facts = Vec::new();
        if let Some(battery) = phone.battery {
            let glyph = if phone.charging == Some(true) {
                "battery-charging"
            } else {
                "battery"
            };
            facts.push((Some(glyph), format!("{battery}%")));
        }
        facts.push((Some(glyph), m.t(link)));
        if let Some(ms) = phone.delay_ms {
            facts.push((None, m.t("home.delay").replace("{ms}", &ms.to_string())));
        }
        let style = self.style(BODY, Weight::Regular, c.dim);
        let row = Rect::from_min_size(pos2(words.left(), middle + 20.0), vec2(words.width(), 24.0));
        let mut x = row.left();
        for (glyph, text) in facts {
            if let Some(glyph) = glyph {
                let at = Rect::from_min_size(pos2(x, row.top() + 2.0), Vec2::splat(20.0));
                icons::icon(ui.painter(), glyph, self.flip(at, row), c.dim);
                x += 28.0;
            }
            let wide = self.width(ui, &text, style);
            let at = Rect::from_min_size(pos2(x, row.top()), vec2(wide, 24.0));
            self.put(ui, self.flip(at, row), &text, style);
            x += wide + 24.0;
        }
        ui.add_space(16.0);
        if let Some(problem) = problem {
            self.paragraph(
                ui,
                &problem,
                self.style(BODY, Weight::Regular, c.danger),
                false,
            );
        }
        ui.add_space(GAP);

        // The four things done most.
        let can_show = self.can_show();
        let facing = m.state.camera.facing;
        let actions = [
            (
                "monitor",
                "tray.showScreen",
                "screen",
                Some(Command::Mirror { on: true }),
                can_show,
            ),
            (
                "camera",
                "tray.useCamera",
                "camera",
                Some(Command::CameraLive { on: true, facing }),
                can_show,
            ),
            (
                "send",
                "home.send",
                "files",
                Some(Command::SendFiles { paths: Vec::new() }),
                true,
            ),
            ("qr-code", "tray.pair", "devices/pair", None, true),
        ];
        let columns = if ui.ctx().content_rect().width() < 900.0 {
            2
        } else {
            4
        };
        let rows = actions.len().div_ceil(columns);
        let each = (ui.available_width() - 12.0 * (columns - 1) as f32) / columns as f32;
        let style = self.style(BODY, Weight::Bold, c.ink);
        let labels = actions
            .iter()
            .map(|a| wrap(ui.painter(), &m.t(a.1), style, m.rtl, each - 32.0).len())
            .max()
            .unwrap_or(1);
        // Padding, the icon, the space under it and the longest label.
        let tall = (80.0 + labels as f32 * BODY * 1.35).max(112.0);
        let (grid, _) = ui.allocate_exact_size(
            vec2(ui.available_width(), rows as f32 * (tall + 12.0) - 12.0),
            Sense::hover(),
        );
        for (i, (glyph, key, page, command, enabled)) in actions.into_iter().enumerate() {
            let at = vec2(
                (i % columns) as f32 * (each + 12.0),
                (i / columns) as f32 * (tall + 12.0),
            );
            let rect = self.flip(Rect::from_min_size(grid.min + at, vec2(each, tall)), grid);
            let label = m.t(key);
            let response = self.press(ui, rect, ui.scope_id().with(key), &label, enabled);
            let fill = if enabled && response.hovered() {
                c.accent_soft
            } else {
                c.card
            };
            ui.painter().rect_filled(rect, 16.0, fill);
            self.ring(ui, &response, rect, 16.0);
            let inner = rect.shrink(16.0);
            let icon = self.flip(Rect::from_min_size(inner.min, Vec2::splat(28.0)), inner);
            let (tint, ink) = if enabled {
                (c.accent, c.ink)
            } else {
                (c.dim, c.dim)
            };
            icons::icon(ui.painter(), glyph, icon, tint);
            let style = self.style(BODY, Weight::Bold, ink);
            let lines = wrap(ui.painter(), &label, style, m.rtl, inner.width());
            let top = inner.bottom() - BODY * 1.35 * lines.len() as f32;
            self.lines(ui, inner, top, lines, style);
            if response.clicked() {
                if let Some(command) = command {
                    self.acts.push(Act::Send(command));
                }
                self.acts.push(Act::Go(page));
            }
        }
        ui.add_space(GAP);

        // What was sent and received last.
        let head = self.heading(ui, &m.t("home.recent"), TITLE);
        if m.state.settings.is_on(Switch::ShareClipboard) {
            let label = m.t("tray.history");
            let width = self.button_width(ui, &label, Some("clipboard"), false);
            let rect = Rect::from_min_max(pos2(head.right() - width, head.top()), head.max);
            let rect = self.flip(rect, head);
            if self.button(
                ui,
                rect,
                &label,
                Some("clipboard"),
                Kind::Ghost,
                true,
                false,
            ) {
                self.acts.push(Act::Send(Command::ShowClipboard));
            }
        }
        ui.add_space(12.0);
        if m.state.files.history.is_empty() {
            self.blank(ui, "folder", &m.t("files.none"));
            return;
        }
        self.card(ui, |page, ui| {
            for (i, item) in m.state.files.history.iter().take(3).enumerate() {
                if i > 0 {
                    page.rule(ui);
                }
                page.history_row(ui, item);
            }
        });
    }

    /// One finished transfer, on Home and on Files.
    fn history_row(&mut self, ui: &mut Ui, item: &Finished) {
        let m = self.model;
        let c = self.c;
        let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 56.0), Sense::hover());
        let sent = item.direction == Direction::Send;
        let tile = Rect::from_min_size(pos2(row.left(), row.center().y - 18.0), Vec2::splat(36.0));
        let glyph = if sent { "upload" } else { "download" };
        self.tile(ui, self.flip(tile, row), glyph);
        let text = Rect::from_min_max(
            pos2(row.left() + 48.0, row.top()),
            pos2(row.right() - 52.0, row.bottom()),
        );
        let text = self.flip(text, row);
        let mut top = text.shrink2(vec2(0.0, 7.0));
        top.set_height(22.0);
        self.put(
            ui,
            top,
            &item.name,
            self.style(BODY, Weight::Regular, c.ink),
        );
        let what = match (item.failed, sent) {
            (true, _) => "files.failed",
            (false, true) => "files.sent",
            (false, false) => "files.received",
        };
        let note = format!(
            "{} · {} · {}",
            m.t(what),
            format::size(&m.language, item.size),
            format::ago(&m.language, item.ago)
        );
        let under = top.translate(vec2(0.0, 22.0));
        let colour = if item.failed { c.danger } else { c.dim };
        self.put(ui, under, &note, self.style(SMALL, Weight::Regular, colour));
        let reveal = Rect::from_min_size(
            pos2(row.right() - 40.0, row.center().y - 20.0),
            Vec2::splat(40.0),
        );
        let reveal = self.flip(reveal, row);
        let name = m.t("files.reveal");
        // Its own ids, by the row and not by its place.
        let salt = egui::UiBuilder::new().id_salt(("sent", item.id));
        let mut keyed = ui.new_child(salt.max_rect(row));
        if self.button(
            &mut keyed,
            reveal,
            &name,
            Some("folder-open"),
            Kind::Ghost,
            !item.failed,
            true,
        ) {
            self.acts.push(Act::Send(Command::Reveal { id: item.id }));
        }
    }

    /// A stand-in for the phone's picture until the engine supplies one.
    fn handset(&self, ui: &mut Ui, rect: Rect, name: &str) {
        let c = self.c;
        let painter = ui.painter();
        painter.rect(
            rect,
            24.0,
            c.card,
            Stroke::new(6.0, c.faint),
            StrokeKind::Inside,
        );
        let screen = rect.shrink(6.0);
        painter.rect_filled(screen, 18.0, c.faint);
        // The drawing is 100 by 210 and keeps its shape.
        let scale = (screen.width() / 100.0).min(screen.height() / 210.0);
        let origin = screen.center() - vec2(50.0, 105.0) * scale;
        let part = |x: f32, y: f32, w: f32, h: f32, r: f32, colour: Color32| {
            let at = Rect::from_min_size(origin + vec2(x, y) * scale, vec2(w, h) * scale);
            painter.rect_filled(at, r * scale, colour);
        };
        part(28.0, 24.0, 44.0, 14.0, 4.0, c.ink);
        part(36.0, 44.0, 28.0, 5.0, 2.0, c.dim);
        for i in 0..16 {
            let colour = if i % 5 == 0 { c.accent } else { c.edge };
            let x = 10.0 + (i % 4) as f32 * 22.0;
            let y = 66.0 + (i / 4) as f32 * 24.0;
            part(x, y, 14.0, 14.0, 4.0, colour);
        }
        part(10.0, 182.0, 80.0, 18.0, 9.0, c.card);
        ui.interact(rect, ui.scope_id().with("handset"), Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Image, true, name));
    }

    /// The picture, turned as the phone says and fitted into `area`.
    fn picture(&self, ui: &mut Ui, area: Rect, stream: u8, texture: &TextureHandle, name: &str) {
        let turn = self.model.videos.get(&stream).map_or(0, |v| v.turn) / 90 % 4;
        let mut size = texture.resolution_vec2();
        if turn % 2 == 1 {
            size = vec2(size.y, size.x);
        }
        let scale = (area.width() / size.x).min(area.height() / size.y);
        let at = Rect::from_center_size(area.center(), size * scale);
        let corners = [
            at.left_top(),
            at.right_top(),
            at.right_bottom(),
            at.left_bottom(),
        ];
        let uv = [
            pos2(0.0, 0.0),
            pos2(1.0, 0.0),
            pos2(1.0, 1.0),
            pos2(0.0, 1.0),
        ];
        // Only the camera is mirrored.
        let mirrored = stream == 3 && self.model.state.settings.is_on(Switch::MirrorCamera);
        let mut mesh = Mesh::with_texture(texture.id());
        for (i, pos) in corners.into_iter().enumerate() {
            // Which corner of the picture lands on corner `i` of the screen after the turn.
            let mut from = (i + 4 - usize::from(turn)) % 4;
            if mirrored {
                // Mirrored left to right as seen: swap the screen's left and right.
                from = ([1, 0, 3, 2][i] + 4 - usize::from(turn)) % 4;
            }
            mesh.vertices.push(Vertex {
                pos,
                uv: uv[from],
                color: Color32::WHITE,
            });
        }
        mesh.indices = vec![0, 1, 2, 0, 2, 3];
        ui.painter().add(mesh);
        ui.interact(at, ui.scope_id().with("picture"), Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Image, true, name));
    }

    /// What the stage shows: the engine's status until it sends a picture's state.
    fn status(&self, stream: u8) -> &'static str {
        let told = if stream == 2 {
            self.model.state.screen.status
        } else {
            self.model.state.camera.status
        };
        // Where the pictures cannot be decoded the engine shows them itself.
        let window = self.view.window_only;
        let video = self.model.videos.get(&stream).map(|v| v.state);
        match video.filter(|_| !window) {
            Some(Stage::Live) if self.view.broken[usize::from(stream == 3)] => return "broken",
            Some(Stage::Live) => return "live",
            Some(Stage::Waiting) => return "waiting",
            Some(Stage::Locked) => return "locked",
            Some(Stage::Asking) => return "asking",
            Some(Stage::Lost) => return "lost",
            Some(Stage::Off) | None => {}
        }
        match told {
            MediaStatus::Off => "off",
            MediaStatus::Asking => "asking",
            MediaStatus::Live if window => "window",
            MediaStatus::Starting | MediaStatus::Live => "starting",
            MediaStatus::Denied => "denied",
            MediaStatus::Locked => "locked",
            MediaStatus::Error => "error",
        }
    }

    fn stage(&mut self, ui: &mut Ui) -> &'static str {
        let m = self.model;
        let height = (ui.ctx().content_rect().height() * 0.56).clamp(280.0, 520.0);
        let (stage, _) = ui.allocate_exact_size(vec2(ui.available_width(), height), Sense::hover());
        ui.painter().rect_filled(stage, 24.0, self.c.card);
        let status = self.status(3);
        let facing = m.state.camera.facing;
        let start = Command::CameraLive { on: true, facing };
        let stop = Command::CameraLive { on: false, facing };
        if m.phone_is_live(status) {
            if let Some(texture) = &m.pictures[1] {
                self.picture(ui, stage, 3, texture, &m.t("camera.preview"));
                return status;
            }
        }
        let says: StageSays = if m.state.phone.is_none() {
            let go = Some((m.t("tray.pair"), None, Kind::Primary, None));
            ("unplug", m.t("state.noPhone"), go)
        } else if status == "live" {
            ("smartphone", m.t("media.starting"), None)
        } else if status == "window" {
            ("video", m.t("media.window"), None)
        } else if status != "off" {
            self.waiting(status, start, stop)
        } else if !self.can_show() {
            ("wifi", m.t("state.needNetwork"), None)
        } else {
            let button = (
                m.t("camera.start"),
                Some("play"),
                Kind::Primary,
                Some(start),
            );
            ("camera", m.t("camera.off"), Some(button))
        };
        self.stage_says(ui, stage, says);
        status
    }

    /// Every state of a picture that is neither off nor live, with the way on.
    fn waiting(&self, status: &str, start: Command, stop: Command) -> StageSays {
        let m = self.model;
        let failed = ["denied", "locked", "error", "lost", "broken"].contains(&status);
        let button = if failed {
            (
                m.t("common.retry"),
                Some("refresh-cw"),
                Kind::Primary,
                Some(start),
            )
        } else {
            (m.t("common.cancel"), None, Kind::Plain, Some(stop))
        };
        let glyph = if failed { "circle-alert" } else { "smartphone" };
        let title = match status {
            "waiting" => "media.waiting",
            "locked" => "media.locked",
            "asking" => "media.asking",
            "lost" => "media.lost",
            "denied" => "media.denied",
            "error" => "media.error",
            "broken" => "media.broken",
            _ => "media.starting",
        };
        (glyph, m.t(title), Some(button))
    }

    /// The words and the button in the middle of a stage.
    fn stage_says(&mut self, ui: &mut Ui, stage: Rect, (glyph, title, button): StageSays) {
        let inner = Rect::from_center_size(stage.center(), vec2(stage.width() - 48.0, 200.0));
        let mut child = ui.new_child(egui::UiBuilder::new().max_rect(inner));
        self.blank(&mut child, glyph, &title);
        if let Some((label, glyph, kind, command)) = button {
            if self.lone_button(&mut child, &label, glyph, kind) {
                self.acts
                    .push(command.map_or(Act::Go("devices/pair"), Act::Send));
            }
        }
    }

    fn camera(&mut self, ui: &mut Ui) {
        let m = self.model;
        let c = self.c;
        let camera = &m.state.camera;
        self.heading(ui, &m.t("nav.camera"), 36.0);
        ui.add_space(GAP);
        let status = self.stage(ui);
        ui.add_space(12.0);

        // What can be done with the picture.
        let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
        let mut x = row.left();
        if m.state.phone.is_some() && status == "live" {
            let seconds = camera.recording;
            let (key, glyph, kind) = match seconds {
                Some(_) => ("camera.stopRecording", "square", Kind::Danger),
                None => ("camera.record", "circle-dot", Kind::Plain),
            };
            let label = m.t(key);
            let width = self.button_width(ui, &label, Some(glyph), false);
            let rect = Rect::from_min_size(pos2(x, row.top()), vec2(width, 40.0));
            x += width + 12.0;
            let rect = self.flip(rect, row);
            if self.button(ui, rect, &label, Some(glyph), kind, true, false) {
                self.acts.push(Act::Record);
            }
            if let Some(seconds) = seconds {
                // The running time moves once a second.
                ui.ctx()
                    .request_repaint_after(std::time::Duration::from_secs(1));
                let dot = Rect::from_min_size(pos2(x, row.center().y - 4.0), Vec2::splat(8.0));
                ui.painter().rect_filled(self.flip(dot, row), 4.0, c.danger);
                x += 16.0;
                for (text, colour) in [
                    (format::clock(u64::from(seconds)), c.ink),
                    (m.t("camera.noSound"), c.dim),
                ] {
                    let style = self.style(BODY, Weight::Regular, colour);
                    let wide = self.width(ui, &text, style);
                    let at = Rect::from_min_size(pos2(x, row.top()), vec2(wide, 40.0));
                    self.put(ui, self.flip(at, row), &text, style);
                    x += wide + 12.0;
                }
            }
            let label = m.t("camera.photo");
            let width = self.button_width(ui, &label, Some("image"), false);
            let rect = Rect::from_min_size(pos2(x, row.top()), vec2(width, 40.0));
            let rect = self.flip(rect, row);
            if self.button(ui, rect, &label, Some("image"), Kind::Plain, true, false) {
                self.acts.push(Act::Photo);
            }
        }
        let facing = camera.facing;
        let other = match facing {
            Facing::Back => Facing::Front,
            Facing::Front => Facing::Back,
        };
        let mut ends = vec![(
            "camera.flip",
            "switch-camera",
            Command::CameraLive {
                on: camera.live,
                facing: other,
            },
            m.state.phone.is_some(),
        )];
        if m.state.phone.is_some() && status != "off" {
            ends.push((
                "tray.stopCamera",
                "x",
                Command::CameraLive { on: false, facing },
                true,
            ));
        }
        let mut right = row.right();
        for (key, glyph, command, enabled) in ends.into_iter().rev() {
            let rect = Rect::from_min_size(pos2(right - 40.0, row.top()), Vec2::splat(40.0));
            right -= 52.0;
            let rect = self.flip(rect, row);
            if self.button(ui, rect, &m.t(key), Some(glyph), Kind::Plain, enabled, true) {
                self.acts.push(Act::Send(command));
            }
        }
        ui.add_space(GAP);

        self.card(ui, |page, ui| {
            page.switch(ui, Switch::MirrorCamera, &m.t("camera.mirror"));
            if m.state.phone.is_none() {
                return;
            }
            page.rule(ui);
            let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 48.0), Sense::hover());
            let text = Rect::from_min_max(row.min, pos2(row.right() - 252.0, row.bottom()));
            let text = page.flip(text, row);
            page.put(
                ui,
                text,
                &m.t("camera.facing"),
                page.style(BODY, Weight::Regular, c.ink),
            );
            let field = Rect::from_min_size(
                pos2(row.right() - 240.0, row.center().y - 20.0),
                vec2(240.0, 40.0),
            );
            let options = [
                (Facing::Back, m.t("camera.back")),
                (Facing::Front, m.t("camera.front")),
            ];
            let field = page.flip(field, row);
            let picked = page.drop_down(ui, field, &m.t("camera.facing"), &options, facing);
            if let Some(facing) = picked {
                page.acts.push(Act::Send(Command::CameraLive {
                    on: camera.live,
                    facing,
                }));
            }
        });
        ui.add_space(GAP);

        self.webcam(ui);
        self.card(ui, |page, ui| {
            page.switch(ui, Switch::LaptopCamera, &m.t("camera.laptopAllow"));
            page.rule(ui);
            let note = match &m.state.camera.laptop_user {
                Some(who) => m.named("camera.laptopUser", who),
                None => m.t("camera.laptopHint"),
            };
            ui.add_space(12.0);
            page.paragraph(ui, &note, page.style(BODY, Weight::Regular, c.dim), false);
            ui.add_space(12.0);
        });
        ui.add_space(GAP);

        self.heading(ui, &m.t("camera.captures"), TITLE);
        ui.add_space(12.0);
        if camera.captures.is_empty() {
            self.blank(ui, "image", &m.t("camera.none"));
            return;
        }
        let columns = ((ui.available_width() + 12.0) / 252.0).floor().max(1.0) as usize;
        let each = (ui.available_width() - 12.0 * (columns - 1) as f32) / columns as f32;
        let rows = camera.captures.len().div_ceil(columns);
        let (grid, _) = ui.allocate_exact_size(
            vec2(ui.available_width(), rows as f32 * 76.0 - 12.0),
            Sense::hover(),
        );
        for (i, shot) in camera.captures.iter().enumerate() {
            let at = vec2(
                (i % columns) as f32 * (each + 12.0),
                (i / columns) as f32 * 76.0,
            );
            let item = self.flip(Rect::from_min_size(grid.min + at, vec2(each, 64.0)), grid);
            ui.painter().rect_filled(item, 16.0, c.card);
            let inner = item.shrink(12.0);
            let tile = Rect::from_min_size(
                pos2(inner.left(), inner.center().y - 18.0),
                Vec2::splat(36.0),
            );
            let glyph = match shot.kind {
                CaptureKind::Photo => "image",
                CaptureKind::Video => "video",
            };
            self.tile(ui, self.flip(tile, inner), glyph);
            let text = Rect::from_min_max(
                pos2(inner.left() + 48.0, inner.top()),
                pos2(inner.right() - 52.0, inner.bottom()),
            );
            let text = self.flip(text, inner);
            self.put(
                ui,
                text,
                &shot.name,
                self.style(BODY, Weight::Regular, c.ink),
            );
            let show = Rect::from_min_size(
                pos2(inner.right() - 40.0, inner.center().y - 20.0),
                Vec2::splat(40.0),
            );
            let show = self.flip(show, inner);
            let name = m.t("files.reveal");
            let salt = egui::UiBuilder::new().id_salt(("shot", &shot.id));
            let mut keyed = ui.new_child(salt.max_rect(item));
            if self.button(
                &mut keyed,
                show,
                &name,
                Some("folder"),
                Kind::Plain,
                true,
                true,
            ) {
                self.acts.push(Act::ShowCapture(shot.id));
            }
        }
    }

    fn webcam(&mut self, ui: &mut Ui) {
        let m = self.model;
        let Some(state) = m.webcam else {
            return;
        };
        let (text, set_up, remove) = match state {
            WebcamState::Unsupported => ("webcam.unsupported", None, false),
            WebcamState::NotInstalled => ("webcam.notInstalled", Some("webcam.setUp"), false),
            WebcamState::OtherVersion => ("webcam.otherVersion", Some("webcam.update"), false),
            WebcamState::SettingUp => ("webcam.settingUp", None, false),
            WebcamState::Refused => ("webcam.refused", Some("webcam.setUp"), false),
            WebcamState::Failed => ("webcam.failed", Some("webcam.setUp"), false),
            WebcamState::Restart => ("webcam.restart", None, false),
            WebcamState::Ready => ("webcam.ready", None, true),
            WebcamState::InUse => ("webcam.inUse", None, false),
        };
        self.heading(ui, &m.t("webcam.title"), TITLE);
        ui.add_space(12.0);
        self.card(ui, |page, ui| {
            ui.add_space(8.0);
            page.paragraph(
                ui,
                &m.t(text),
                page.style(BODY, Weight::Regular, page.c.ink),
                false,
            );
            let action = match set_up {
                Some(key) => Some((key, Kind::Primary, Act::WebcamSetup)),
                None => remove.then_some(("webcam.remove", Kind::Plain, Act::WebcamRemove)),
            };
            if let Some((key, kind, act)) = action {
                let label = m.t(key);
                let width = page.button_width(ui, &label, None, false);
                let (row, _) =
                    ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
                let rect = Rect::from_min_max(pos2(row.right() - width, row.top()), row.max);
                let rect = page.flip(rect, row);
                if page.button(ui, rect, &label, None, kind, true, false) {
                    if act == Act::WebcamRemove {
                        page.view.dialog = Some(Dialog::RemoveWebcam);
                    } else {
                        page.acts.push(act);
                    }
                }
            }
            ui.add_space(8.0);
        });
        ui.add_space(GAP);
    }

    /// The list of pages down the start side; only its icons in a narrow window.
    fn side(&mut self, ui: &mut Ui, area: Rect) {
        let m = self.model;
        let c = self.c;
        let narrow = area.width() < 100.0;
        let inner = area.shrink2(vec2(12.0, 16.0));
        let mark = Rect::from_min_size(
            pos2(
                if narrow {
                    inner.center().x - 14.0
                } else {
                    inner.left() + 12.0
                },
                inner.top() + 4.0,
            ),
            Vec2::splat(28.0),
        );
        logo(ui, self.flip(mark, area));
        if !narrow {
            let name = Rect::from_min_size(
                pos2(inner.left() + 52.0, inner.top() + 4.0),
                vec2(inner.width() - 52.0, 28.0),
            );
            let name = self.flip(name, area);
            self.put(
                ui,
                name,
                &m.t("common.app"),
                self.style(TITLE, Weight::Black, c.ink),
            );
        }
        let mut y = inner.top() + 56.0;
        for (id, glyph, key) in PAGES {
            let rect = Rect::from_min_size(pos2(inner.left(), y), vec2(inner.width(), 40.0));
            let rect = self.flip(rect, area);
            y += 44.0;
            let label = m.t(key);
            let response = self.press(ui, rect, ui.scope_id().with(id), &label, true);
            let current = id == m.page;
            if current {
                ui.painter().rect(
                    rect,
                    10.0,
                    c.card,
                    Stroke::new(1.0, c.line),
                    StrokeKind::Inside,
                );
            } else if response.hovered() {
                ui.painter().rect_filled(rect, 10.0, c.faint);
            }
            self.ring(ui, &response, rect, 10.0);
            let ink = if current || response.hovered() {
                c.ink
            } else {
                c.dim
            };
            let x = if narrow {
                rect.center().x - 10.0
            } else {
                rect.left() + 12.0
            };
            let icon = Rect::from_min_size(pos2(x, rect.center().y - 10.0), Vec2::splat(20.0));
            let icon = if narrow { icon } else { self.flip(icon, rect) };
            icons::icon(
                ui.painter(),
                glyph,
                icon,
                if current { c.accent } else { ink },
            );
            if !narrow {
                let text = Rect::from_min_max(pos2(rect.left() + 44.0, rect.top()), rect.max);
                let galley = line(
                    ui.painter(),
                    &label,
                    self.style(BODY, Weight::Bold, ink),
                    m.rtl,
                );
                let text = self.flip(text, rect);
                let x = if m.rtl {
                    text.right() - galley.size().x
                } else {
                    text.left()
                };
                ui.painter().galley(
                    pos2(x, rect.center().y - galley.size().y / 2.0),
                    galley,
                    ink,
                );
            }
            if response.clicked() {
                self.acts.push(Act::Go(id));
            }
        }
    }
}

impl Model {
    fn phone_is_live(&self, status: &str) -> bool {
        self.state.phone.is_some() && status == "live"
    }
}

/// The logo: a dark rounded square with the needle and its scale, on a grid of 1024.
fn logo(ui: &mut Ui, rect: Rect) {
    let painter = ui.painter();
    let scale = rect.width() / 1024.0;
    let at = |x: f32, y: f32| rect.min + vec2(x, y) * scale;
    painter.rect_filled(rect, 280.0 * scale, Color32::from_rgb(0x1B, 0x1C, 0x20));
    let white = Stroke::new(88.0 * scale, Color32::from_rgb(0xF2, 0xF3, 0xF5));
    let blue = Stroke::new(88.0 * scale, Color32::from_rgb(0x4D, 0xA3, 0xFF));
    for (points, closed) in icons::path("M593.8 881.8A288 288 0 0 1 881.8 593.8") {
        let points = points.into_iter().map(|p| at(p.x, p.y)).collect();
        painter.add(if closed {
            egui::Shape::closed_line(points, blue)
        } else {
            egui::Shape::line(points, blue)
        });
    }
    let lines = [
        (at(457.8, 881.8), at(225.8, 881.8), white),
        (at(490.075, 719.542), at(275.735, 630.76), white),
        (at(581.987, 581.987), at(372.683, 372.683), blue),
        (at(719.542, 490.075), at(630.76, 275.735), white),
        (at(881.8, 457.8), at(881.8, 225.8), white),
    ];
    for (a, b, stroke) in lines {
        painter.line_segment([a, b], stroke);
        painter.circle_filled(a, stroke.width / 2.0, stroke.color);
        painter.circle_filled(b, stroke.width / 2.0, stroke.color);
    }
}

/// Draws the whole window and says what was asked for.
pub fn draw(ui: &mut Ui, model: &Model, view: &mut View) -> Vec<Act> {
    let mut page = Page {
        model,
        view,
        c: colours(model.dark),
        acts: Vec::new(),
    };
    ui.style_mut().spacing.item_spacing = Vec2::ZERO;
    let visuals = ui.visuals_mut();
    visuals.widgets.inactive.fg_stroke.color = page.c.ink;
    visuals.selection.bg_fill = page.c.accent.gamma_multiply(0.3);
    visuals.text_cursor.stroke = Stroke::new(2.0, page.c.ink);
    let window = ui.ctx().content_rect();
    ui.painter().rect_filled(window, 0.0, page.c.panel);
    if page.view.full && model.page == "screen" {
        if ui.input_mut(|i| i.consume_key(egui::Modifiers::NONE, egui::Key::Escape)) {
            page.acts.push(Act::FullScreen(false));
        }
        page.full_screen(ui);
        return page.acts;
    }
    // Drawn first, so that Tab reaches it first.
    page.skip_link(ui);
    let narrow = window.width() < 900.0;
    let side = if narrow { 68.0 } else { 220.0 };
    let nav = Rect::from_min_size(window.min, vec2(side, window.height()));
    let nav = page.flip(nav, window);
    let mut child = ui.new_child(egui::UiBuilder::new().id_salt("side").max_rect(nav));
    page.side(&mut child, nav);
    let line_at = if model.rtl { nav.left() } else { nav.right() };
    ui.painter()
        .vline(line_at, window.y_range(), Stroke::new(1.0, page.c.line));
    let main = Rect::from_min_max(pos2(window.left() + side, window.top()), window.max);
    let main = page.flip(main, window);
    let mut child = ui.new_child(egui::UiBuilder::new().id_salt("main").max_rect(main));
    child.set_clip_rect(main);
    let mut scroll = egui::ScrollArea::vertical()
        .id_salt(model.page)
        .auto_shrink(false);
    if std::mem::take(&mut page.view.top) {
        scroll = scroll.vertical_scroll_offset(0.0);
    }
    scroll.show(&mut child, |ui| {
        let (sides, top) = if narrow { (24.0, 24.0) } else { (48.0, 32.0) };
        let width = (ui.available_width() - 2.0 * sides).min(960.0);
        let left = ui.cursor().left() + (ui.available_width() - width) / 2.0;
        let column = Rect::from_min_size(
            pos2(left, ui.cursor().top() + top),
            vec2(width, f32::INFINITY),
        );
        let mut inner = ui.new_child(egui::UiBuilder::new().max_rect(column));
        page.main_start(&mut inner);
        if model.state.health.status == Status::Ready {
            match model.page {
                "home" => page.home(&mut inner),
                "camera" => page.camera(&mut inner),
                "screen" => page.screen(&mut inner),
                "files" => page.files(&mut inner),
                "macros" => page.macros(&mut inner),
                "devices" => page.devices(&mut inner),
                "integrations" => page.integrations(&mut inner),
                "developers" => page.developers(&mut inner),
                "settings" => page.settings(&mut inner),
                _ => {}
            }
        } else {
            let key = PAGES.iter().find(|p| p.0 == model.page).map_or("", |p| p.2);
            page.body(&mut inner, key);
        }
        let used = inner.min_rect().bottom() + 48.0 - ui.cursor().top();
        ui.allocate_space(vec2(ui.available_width(), used));
    });
    page.dialogs(ui);
    page.toast(ui);
    page.acts
}
