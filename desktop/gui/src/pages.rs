//! The pages, drawn as ui/pages/*.js and ui/app.css draw them. A right-to-left language mirrors every
//! rectangle and aligns every line to the right.

use std::collections::{BTreeMap, HashMap};
use std::sync::Arc;

use edgepad_core::{
    CaptureKind, Command, Direction, Facing, Link, MediaStatus, Snapshot, Stage, Switch,
    VideoState, WebcamState,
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
    WebcamSetup,
    WebcamRemove,
}

macro_rules! languages {
    ($($code:literal),*) => {
        [$(($code, include_str!(concat!("../../ui/strings/", $code, ".json")))),*]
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

#[derive(Clone, Copy, PartialEq)]
enum Kind {
    Plain,
    Primary,
    Ghost,
}

/// An alert: its icon, its sentence and its buttons.
type Notice = (&'static str, String, Vec<(String, Command, Kind, bool)>);

/// What every part of a page needs: where it mirrors and in which colours.
struct Page<'a> {
    model: &'a Model,
    c: Colours,
    acts: Vec<Act>,
}

const GAP: f32 = 32.0;
const SMALL: f32 = 13.0;
const BODY: f32 = 15.0;
const TITLE: f32 = 20.0;

impl Page<'_> {
    fn style(&self, size: f32, weight: Weight, colour: Color32) -> Style {
        Style {
            size,
            weight,
            colour,
        }
    }

    /// `rect` as it lies in a right-to-left language inside `within`.
    fn flip(&self, rect: Rect, within: Rect) -> Rect {
        if !self.model.rtl {
            return rect;
        }
        let left = within.left() + (within.right() - rect.right());
        Rect::from_min_size(pos2(left, rect.top()), rect.size())
    }

    /// Text in `rect` from its start, centred on its height, and known to screen readers. What does not
    /// fit the width goes on the next line: nothing runs past its padding.
    fn put(&self, ui: &mut Ui, rect: Rect, text: &str, style: Style) {
        let lines = wrap(ui.painter(), text, style, self.model.rtl, rect.width());
        let step = style.size * 1.35;
        let top = rect.center().y - step * lines.len() as f32 / 2.0;
        self.lines(ui, rect, top, lines, style);
        let id = ui
            .scope_id()
            .with(("text", rect.left() as i32, rect.top() as i32, text));
        ui.interact(rect, id, Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Label, true, text));
    }

    /// Lines already broken, down from `top`, each at the start side of `rect`.
    fn lines(&self, ui: &Ui, rect: Rect, top: f32, lines: Vec<Arc<Galley>>, style: Style) {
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

    fn width(&self, ui: &Ui, text: &str, style: Style) -> f32 {
        line(ui.painter(), text, style, self.model.rtl).size().x
    }

    /// Lines of text down the page, in the width there is.
    fn paragraph(&self, ui: &mut Ui, text: &str, style: Style, centred: bool) {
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
    fn ring(&self, ui: &Ui, response: &Response, rect: Rect, radius: f32) {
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
    fn press(&self, ui: &mut Ui, rect: Rect, id: Id, name: &str, enabled: bool) -> Response {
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

    fn button_width(&self, ui: &Ui, label: &str, glyph: Option<&str>, icon_only: bool) -> f32 {
        if icon_only {
            return 40.0;
        }
        let style = self.style(BODY, Weight::Bold, self.c.ink);
        let icon = if glyph.is_some() { 28.0 } else { 0.0 };
        self.width(ui, label, style) + icon + 32.0
    }

    #[allow(clippy::too_many_arguments)]
    fn button(
        &self,
        ui: &mut Ui,
        rect: Rect,
        label: &str,
        glyph: Option<&str>,
        kind: Kind,
        enabled: bool,
        icon_only: bool,
    ) -> bool {
        let id = ui.scope_id().with(("button", label, rect.top() as i32));
        let response = self.press(ui, rect, id, label, enabled);
        let c = self.c;
        let hovered = enabled && response.hovered();
        let (mut fill, mut ink) = match kind {
            Kind::Plain => (c.faint, c.ink),
            Kind::Primary if enabled => (c.accent, c.on_accent),
            Kind::Primary => (c.faint, c.ink),
            Kind::Ghost if hovered => (c.faint, c.ink),
            Kind::Ghost => (Color32::TRANSPARENT, c.ink),
        };
        if hovered && kind != Kind::Ghost {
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
        response.clicked()
    }

    /// A button on a line of its own, centred.
    fn lone_button(&self, ui: &mut Ui, label: &str, glyph: Option<&str>, kind: Kind) -> bool {
        let width = self.button_width(ui, label, glyph, false);
        let (row, _) = ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
        let rect = Rect::from_center_size(row.center(), vec2(width, 40.0));
        self.button(ui, rect, label, glyph, kind, true, false)
    }

    /// A heading with what may be done about it at its far end.
    fn heading(&self, ui: &mut Ui, text: &str, size: f32) -> Rect {
        let (rect, _) = ui.allocate_exact_size(
            vec2(ui.available_width(), (size * 1.25).max(40.0)),
            Sense::hover(),
        );
        self.put(ui, rect, text, self.style(size, Weight::Black, self.c.ink));
        rect
    }

    fn blank(&self, ui: &mut Ui, glyph: &str, title: &str) {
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
    fn card(&mut self, ui: &mut Ui, inside: impl FnOnce(&mut Self, &mut Ui)) {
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
    fn rule(&self, ui: &mut Ui) {
        let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 1.0), Sense::hover());
        ui.painter().rect_filled(rect, 0.0, self.c.line);
    }

    fn tile(&self, ui: &Ui, rect: Rect, glyph: &str) {
        ui.painter().rect_filled(rect, 10.0, self.c.faint);
        let at = Rect::from_center_size(rect.center(), Vec2::splat(20.0));
        icons::icon(ui.painter(), glyph, at, self.c.dim);
    }

    /// A row of a card: a label and, at its far end, the switch.
    fn switch(&mut self, ui: &mut Ui, key: Switch, label: &str) {
        let on = self.model.state.settings.is_on(key);
        let style = self.style(BODY, Weight::Regular, self.c.ink);
        let wide = ui.available_width();
        let lines = wrap(ui.painter(), label, style, self.model.rtl, wide - 60.0);
        let words = BODY * 1.35 * lines.len() as f32;
        let (row, _) = ui.allocate_exact_size(vec2(wide, (words + 8.0).max(48.0)), Sense::hover());
        let response = ui.interact(row, ui.scope_id().with(label), Sense::click());
        response.widget_info(|| WidgetInfo::selected(Role::Switch, true, on, label));
        let text = Rect::from_min_max(row.min, pos2(row.right() - 60.0, row.bottom()));
        let text = self.flip(text, row);
        self.lines(ui, text, row.center().y - words / 2.0, lines, style);
        let track = Rect::from_min_size(
            pos2(row.right() - 44.0, row.center().y - 13.0),
            vec2(44.0, 26.0),
        );
        let track = self.flip(track, row);
        let (fill, edge, knob) = if on {
            (self.c.accent, self.c.accent, self.c.on_accent)
        } else {
            (self.c.card, self.c.edge, self.c.edge)
        };
        ui.painter().rect(
            track,
            13.0,
            fill,
            Stroke::new(1.0, edge),
            StrokeKind::Inside,
        );
        let from_start = if on { 31.0 } else { 13.0 };
        let x = if self.model.rtl {
            track.right() - from_start
        } else {
            track.left() + from_start
        };
        ui.painter()
            .circle_filled(pos2(x, track.center().y), 9.0, knob);
        self.ring(ui, &response, track, 13.0);
        if response.on_hover_cursor(CursorIcon::PointingHand).clicked() {
            self.acts
                .push(Act::Send(Command::SetSwitch { key, on: !on }));
        }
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
                self.acts.push(Act::Go("devices"));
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
            ("qr-code", "tray.pair", "devices", None, true),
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
                let (row, _) =
                    ui.allocate_exact_size(vec2(ui.available_width(), 56.0), Sense::hover());
                let sent = item.direction == Direction::Send;
                let tile =
                    Rect::from_min_size(pos2(row.left(), row.center().y - 18.0), Vec2::splat(36.0));
                let glyph = if sent { "upload" } else { "download" };
                page.tile(ui, page.flip(tile, row), glyph);
                let text = Rect::from_min_max(
                    pos2(row.left() + 48.0, row.top()),
                    pos2(row.right() - 52.0, row.bottom()),
                );
                let text = page.flip(text, row);
                let mut top = text.shrink2(vec2(0.0, 7.0));
                top.set_height(22.0);
                page.put(
                    ui,
                    top,
                    &item.name,
                    page.style(BODY, Weight::Regular, c.ink),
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
                page.put(ui, under, &note, page.style(SMALL, Weight::Regular, colour));
                let reveal = Rect::from_min_size(
                    pos2(row.right() - 40.0, row.center().y - 20.0),
                    Vec2::splat(40.0),
                );
                let reveal = page.flip(reveal, row);
                let name = m.t("files.reveal");
                if page.button(
                    ui,
                    reveal,
                    &name,
                    Some("folder-open"),
                    Kind::Ghost,
                    !item.failed,
                    true,
                ) {
                    page.acts.push(Act::Send(Command::Reveal { id: item.id }));
                }
            }
        });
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
    fn picture(&self, ui: &mut Ui, area: Rect, texture: &TextureHandle, name: &str) {
        let turn = self.model.videos.get(&3).map_or(0, |v| v.turn) / 90 % 4;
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
        let mirrored = self.model.state.settings.is_on(Switch::MirrorCamera);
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
    fn status(&self) -> &'static str {
        let told = self.model.state.camera.status;
        match self.model.videos.get(&3).map(|v| v.state) {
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
        let status = self.status();
        let facing = m.state.camera.facing;
        let start = Command::CameraLive { on: true, facing };
        let stop = Command::CameraLive { on: false, facing };
        if m.phone_is_live(status) {
            if let Some(texture) = &m.pictures[1] {
                self.picture(ui, stage, texture, &m.t("camera.preview"));
                return status;
            }
        }
        let (glyph, title, button) = if m.state.phone.is_none() {
            let go = Some((m.t("tray.pair"), None, Kind::Primary, None));
            ("unplug", m.t("state.noPhone"), go)
        } else if status == "live" {
            ("smartphone", m.t("media.starting"), None)
        } else if status != "off" {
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
            (glyph, m.t(&format!("media.{status}")), Some(button))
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
        let inner = Rect::from_center_size(stage.center(), vec2(stage.width() - 48.0, 200.0));
        let mut child = ui.new_child(egui::UiBuilder::new().max_rect(inner));
        self.blank(&mut child, glyph, &title);
        if let Some((label, glyph, kind, command)) = button {
            if self.lone_button(&mut child, &label, glyph, kind) {
                self.acts
                    .push(command.map_or(Act::Go("devices"), Act::Send));
            }
        }
        status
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
            for (key, glyph) in [("camera.record", "circle-dot"), ("camera.photo", "image")] {
                let label = m.t(key);
                let width = self.button_width(ui, &label, Some(glyph), false);
                let rect = Rect::from_min_size(pos2(x, row.top()), vec2(width, 40.0));
                x += width + 12.0;
                let rect = self.flip(rect, row);
                // ponytail: recording and photos come with the MF encoder, before app/ goes.
                self.button(ui, rect, &label, Some(glyph), Kind::Plain, false, false);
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
            page.facing(ui, page.flip(field, row));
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
            if self.button(ui, show, &name, Some("folder"), Kind::Plain, true, true) {
                self.acts.push(Act::Send(Command::Reveal { id: shot.id }));
            }
        }
    }

    /// Back or front, as a list that drops from the field.
    fn facing(&mut self, ui: &mut Ui, rect: Rect) {
        let m = self.model;
        let c = self.c;
        let facing = m.state.camera.facing;
        let live = m.state.camera.live;
        let word = |f: Facing| match f {
            Facing::Back => m.t("camera.back"),
            Facing::Front => m.t("camera.front"),
        };
        let name = format!("{}: {}", m.t("camera.facing"), word(facing));
        let response = self.press(ui, rect, ui.scope_id().with("facing"), &name, true);
        ui.painter().rect(
            rect,
            10.0,
            c.card,
            Stroke::new(1.0, c.edge),
            StrokeKind::Inside,
        );
        self.ring(ui, &response, rect, 10.0);
        let text = Rect::from_min_max(
            pos2(rect.left() + 12.0, rect.top()),
            pos2(rect.right() - 36.0, rect.bottom()),
        );
        let text = self.flip(text, rect);
        self.put(
            ui,
            text,
            &word(facing),
            self.style(BODY, Weight::Regular, c.ink),
        );
        let chevron = Rect::from_min_size(
            pos2(rect.right() - 28.0, rect.center().y - 8.0),
            Vec2::splat(16.0),
        );
        let at = self.flip(chevron, rect).center();
        let stroke = Stroke::new(1.5, c.ink);
        ui.painter()
            .line_segment([at + vec2(-4.0, -2.0), at + vec2(0.0, 2.0)], stroke);
        ui.painter()
            .line_segment([at + vec2(0.0, 2.0), at + vec2(4.0, -2.0)], stroke);
        egui::Popup::menu(&response).show(|ui| {
            ui.set_width(rect.width() - 16.0);
            for f in [Facing::Back, Facing::Front] {
                let (row, _) =
                    ui.allocate_exact_size(vec2(ui.available_width(), 36.0), Sense::hover());
                let kind = if f == facing {
                    Kind::Plain
                } else {
                    Kind::Ghost
                };
                if self.button(ui, row, &word(f), None, kind, true, false) {
                    self.acts.push(Act::Send(Command::CameraLive {
                        on: live,
                        facing: f,
                    }));
                }
            }
        });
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
                    page.acts.push(act);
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

/// ui/logo.svg: a dark rounded square with the needle and its scale, on a grid of 1024.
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
pub fn draw(ui: &mut Ui, model: &Model) -> Vec<Act> {
    let mut page = Page {
        model,
        c: colours(model.dark),
        acts: Vec::new(),
    };
    ui.style_mut().spacing.item_spacing = Vec2::ZERO;
    ui.visuals_mut().widgets.inactive.fg_stroke.color = page.c.ink;
    let window = ui.ctx().content_rect();
    ui.painter().rect_filled(window, 0.0, page.c.panel);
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
    egui::ScrollArea::vertical()
        .id_salt(model.page)
        .auto_shrink(false)
        .show(&mut child, |ui| {
            let (sides, top) = if narrow { (24.0, 24.0) } else { (48.0, 32.0) };
            let width = (ui.available_width() - 2.0 * sides).min(960.0);
            let left = ui.cursor().left() + (ui.available_width() - width) / 2.0;
            let column = Rect::from_min_size(
                pos2(left, ui.cursor().top() + top),
                vec2(width, f32::INFINITY),
            );
            let mut inner = ui.new_child(egui::UiBuilder::new().max_rect(column));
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
            let used = inner.min_rect().bottom() + 48.0 - ui.cursor().top();
            ui.allocate_space(vec2(ui.available_width(), used));
        });
    page.acts
}
