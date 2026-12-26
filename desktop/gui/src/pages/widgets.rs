//! The controls the pages share, looking as ui/app.css draws them and mirrored for right to left.
//!
//! A page that edits something of its own takes its state out while it draws, so that the widgets can
//! borrow the page and the value at once:
//! `let mut state = std::mem::take(&mut self.view.macros); ...; self.view.macros = state;`

use edgepad_core::Command;
use egui::{
    pos2, vec2, Align, Align2, Color32, CursorIcon, FontId, Frame, Id, Margin, Rect, Response,
    Role, ScrollArea, Sense, Stroke, StrokeKind, TextEdit, Ui, UiBuilder, Vec2, WidgetInfo,
};

use super::{Act, Page, BODY, SMALL, TITLE};
use crate::text::{regular, wrap, Weight};

/// How a button looks.
#[derive(Clone, Copy, PartialEq)]
pub enum Kind {
    Plain,
    Primary,
    Ghost,
    /// What cannot be taken back.
    Danger,
    GhostDanger,
    /// A choice or a switch that is held down.
    Pressed,
}

/// A button to be laid out with others.
pub struct Btn {
    pub label: String,
    pub glyph: Option<&'static str>,
    pub kind: Kind,
    pub enabled: bool,
}

impl Btn {
    pub fn new(label: String, kind: Kind) -> Self {
        Btn {
            label,
            glyph: None,
            kind,
            enabled: true,
        }
    }
}

impl Page<'_> {
    /// Buttons at the end of the line, going on to further lines where one is too narrow. Gives the
    /// place in `buttons` of the one that was pressed.
    pub fn end(&self, ui: &mut Ui, buttons: &[Btn]) -> Option<usize> {
        self.row(ui, buttons, Align::Max)
    }

    /// As `end`, with each line at the start, in the middle or at the end.
    pub fn row(&self, ui: &mut Ui, buttons: &[Btn], at: Align) -> Option<usize> {
        self.responses(ui, buttons, at)
            .iter()
            .position(Response::clicked)
    }

    fn responses(&self, ui: &mut Ui, buttons: &[Btn], at: Align) -> Vec<Response> {
        // ui/app.css: 8 between a dialog's buttons at its end, 12 in a row.
        let gap = if at == Align::Max { 8.0 } else { 12.0 };
        let wide = ui.available_width();
        let widths: Vec<f32> = buttons
            .iter()
            .map(|b| self.button_width(ui, &b.label, b.glyph, false).min(wide))
            .collect();
        let mut responses = Vec::new();
        let mut first = 0;
        while first < buttons.len() {
            let mut used = widths[first];
            let mut last = first + 1;
            while last < buttons.len() && used + gap + widths[last] <= wide {
                used += gap + widths[last];
                last += 1;
            }
            if first > 0 {
                ui.add_space(8.0);
            }
            let (row, _) = ui.allocate_exact_size(vec2(wide, 40.0), Sense::hover());
            let mut x = match at {
                Align::Min => row.left(),
                Align::Center => row.center().x - used / 2.0,
                Align::Max => row.right() - used,
            };
            for (b, width) in buttons[first..last].iter().zip(&widths[first..last]) {
                let rect = Rect::from_min_size(pos2(x, row.top()), vec2(*width, 40.0));
                x += width + gap;
                let rect = self.flip(rect, row);
                let look = (b.label.as_str(), b.glyph, b.kind);
                responses.push(self.button_response(ui, rect, look, b.enabled, false));
            }
            first = last;
        }
        responses
    }

    /// A word of less weight than what is around it.
    pub fn word(&self, ui: &mut Ui, rect: Rect, text: &str) {
        self.put(
            ui,
            rect,
            text,
            self.style(BODY, Weight::Regular, self.c.dim),
        );
    }

    /// A row of a card: a label, and at its far end what `content` draws into a rectangle `wide`
    /// across. Where both do not fit, the content goes under the label.
    pub fn setting(
        &mut self,
        ui: &mut Ui,
        label: &str,
        wide: f32,
        content: impl FnOnce(&mut Self, &mut Ui, Rect),
    ) {
        let style = self.style(BODY, Weight::Regular, self.c.ink);
        let all = ui.available_width();
        let wide = wide.min(all);
        let natural = self.width(ui, label, style);
        let beside = natural.min(160.0) + 16.0 + wide <= all;
        let room = if beside { all - wide - 16.0 } else { all };
        let lines = wrap(ui.painter(), label, style, self.model.rtl, room);
        let words = BODY * 1.35 * lines.len() as f32;
        let height = if beside {
            (words + 8.0).max(48.0)
        } else {
            words + 56.0
        };
        let (row, _) = ui.allocate_exact_size(vec2(all, height), Sense::hover());
        let text = Rect::from_min_size(
            row.min,
            vec2(room, if beside { height } else { words + 8.0 }),
        );
        let text = self.flip(text, row);
        self.lines(ui, text, text.center().y - words / 2.0, lines, style);
        ui.interact(text, ui.scope_id().with(("setting", label)), Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Label, true, label));
        let middle = if beside {
            row.center().y
        } else {
            row.bottom() - 24.0
        };
        let at = Rect::from_min_size(pos2(row.right() - wide, middle - 20.0), vec2(wide, 40.0));
        let at = self.flip(at, row);
        content(self, ui, at);
    }

    /// A row of a card with a switch that sends `command` when it is pressed.
    pub fn toggle(&mut self, ui: &mut Ui, label: &str, on: bool, command: Command) {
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
            self.acts.push(Act::Send(command));
        }
    }

    /// How far something has come, from the start side.
    pub fn progress(&self, ui: &mut Ui, percent: u8, name: &str) {
        let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 6.0), Sense::hover());
        ui.painter().rect_filled(rect, 3.0, self.c.faint);
        let done = rect.width() * f32::from(percent.min(100)) / 100.0;
        let bar = Rect::from_min_size(rect.min, vec2(done, rect.height()));
        ui.painter()
            .rect_filled(self.flip(bar, rect), 3.0, self.c.accent);
        let id = ui.scope_id().with(("progress", name));
        let response = ui.interact(rect, id, Sense::hover());
        response.widget_info(|| WidgetInfo::labeled(Role::ProgressIndicator, true, name));
        ui.ctx().accesskit_node_builder(id, |node| {
            node.set_numeric_value(f64::from(percent));
            node.set_min_numeric_value(0.0);
            node.set_max_numeric_value(100.0);
        });
    }

    /// The box of a field, and the ring when the keyboard is in it.
    fn well(&self, ui: &Ui, rect: Rect) -> egui::layers::ShapeIdx {
        ui.painter().rect(
            rect,
            10.0,
            self.c.card,
            Stroke::new(1.0, self.c.edge),
            StrokeKind::Inside,
        );
        ui.painter().add(egui::Shape::Noop)
    }

    /// What is typed, inside `inner`. `rows` above one makes a field of several lines.
    fn typed(
        &self,
        ui: &mut Ui,
        inner: Rect,
        (name, hint): (&str, &str),
        value: &mut String,
        (limit, rows): (usize, usize),
    ) -> Response {
        let align = match (self.model.rtl, rows > 1) {
            (false, false) => Align2::LEFT_CENTER,
            (true, false) => Align2::RIGHT_CENTER,
            (false, true) => Align2::LEFT_TOP,
            (true, true) => Align2::RIGHT_TOP,
        };
        let edit = if rows > 1 {
            TextEdit::multiline(value).desired_rows(rows)
        } else {
            TextEdit::singleline(value)
        };
        let edit = edit
            .id_salt(("field", name))
            .frame(Frame::NONE)
            .margin(Margin::ZERO)
            .font(FontId::new(BODY, regular()))
            .text_color(self.c.ink)
            .align(align)
            .desired_width(inner.width());
        let mut child = ui.new_child(UiBuilder::new().id_salt(name).max_rect(inner));
        child.set_clip_rect(inner.intersect(ui.clip_rect()));
        let response = if rows > 1 {
            ScrollArea::vertical()
                .id_salt(name)
                .show(&mut child, |ui| edit.show(ui).response.response)
                .inner
        } else {
            edit.show(&mut child).response.response
        };
        // ponytail: egui counts `char_limit` only on one line, so the rest is cut here.
        if let Some((end, _)) = value.char_indices().nth(limit) {
            value.truncate(end);
        }
        if value.is_empty() && !hint.is_empty() {
            let style = self.style(BODY, Weight::Regular, self.c.dim);
            let lines = wrap(ui.painter(), hint, style, self.model.rtl, inner.width());
            let top = if rows > 1 {
                inner.top()
            } else {
                inner.center().y - BODY * 1.35 * lines.len() as f32 / 2.0
            };
            self.lines(ui, inner, top, lines, style);
        }
        ui.ctx().accesskit_node_builder(response.id, |node| {
            node.set_label(name.to_string());
            if !hint.is_empty() {
                node.set_placeholder(hint.to_string());
            }
        });
        response
    }

    /// A field under its label. `rows` is 1 for one line.
    pub fn text_field(
        &self,
        ui: &mut Ui,
        label: &str,
        hint: &str,
        value: &mut String,
        limit: usize,
        rows: usize,
    ) -> Response {
        self.paragraph(ui, label, self.style(BODY, Weight::Bold, self.c.ink), false);
        ui.add_space(4.0);
        let height = (BODY * 1.35 * rows as f32 + 19.0).max(40.0);
        let height = if rows > 1 { height.max(160.0) } else { height };
        let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), height), Sense::hover());
        let ring = self.well(ui, rect);
        let inner = rect.shrink2(vec2(12.0, if rows > 1 { 8.0 } else { 10.0 }));
        let response = self.typed(ui, inner, (label, hint), value, (limit, rows));
        self.field_ring(ui, ring, &response, rect);
        response
    }

    /// The field that narrows a list; `label` is also what it shows while empty.
    pub fn search_field(&self, ui: &mut Ui, label: &str, value: &mut String) -> Response {
        let (rect, _) = ui.allocate_exact_size(vec2(ui.available_width(), 40.0), Sense::hover());
        let ring = self.well(ui, rect);
        let inner = rect.shrink2(vec2(12.0, 10.0));
        let response = self.typed(ui, inner, (label, label), value, (200, 1));
        self.field_ring(ui, ring, &response, rect);
        response
    }

    fn field_ring(&self, ui: &Ui, at: egui::layers::ShapeIdx, response: &Response, rect: Rect) {
        if response.has_focus() {
            let stroke = Stroke::new(2.0, self.c.accent);
            ui.painter().set(
                at,
                egui::Shape::rect_stroke(rect.expand(2.0), 12.0, stroke, StrokeKind::Outside),
            );
        }
    }

    /// A field that drops a list of `options`. Gives the one chosen just now.
    pub fn drop_down<T: Copy + PartialEq>(
        &self,
        ui: &mut Ui,
        rect: Rect,
        name: &str,
        options: &[(T, String)],
        chosen: T,
    ) -> Option<T> {
        let c = self.c;
        let shown = options
            .iter()
            .find(|o| o.0 == chosen)
            .map_or("", |o| o.1.as_str());
        let spoken = format!("{name}: {shown}");
        let id = ui.scope_id().with(("drop", name));
        let response = self.press(ui, rect, id, &spoken, true);
        ui.ctx().accesskit_node_builder(id, |node| {
            node.set_role(Role::ComboBox);
        });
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
        self.put(ui, text, shown, self.style(BODY, Weight::Regular, c.ink));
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
        let mut picked = None;
        egui::Popup::menu(&response).show(|ui| {
            ui.set_width(rect.width() - 16.0);
            ScrollArea::vertical().max_height(320.0).show(ui, |ui| {
                for (value, label) in options {
                    let (row, _) =
                        ui.allocate_exact_size(vec2(ui.available_width(), 36.0), Sense::hover());
                    let kind = if *value == chosen {
                        Kind::Plain
                    } else {
                        Kind::Ghost
                    };
                    if self.button(ui, row, label, None, kind, true, false) {
                        picked = Some(*value);
                    }
                }
            });
        });
        picked
    }

    /// The one dialog: a title, `body`, and buttons at its end. Esc and a press outside close it. Put
    /// the safe button first: it gets the keyboard. Gives the place of the button that was pressed.
    pub fn modal(
        &mut self,
        ui: &mut Ui,
        title: &str,
        body: impl FnOnce(&mut Self, &mut Ui),
        buttons: &[Btn],
    ) -> Option<usize> {
        let c = self.c;
        let screen = ui.ctx().content_rect();
        let width = (screen.width() - 32.0).min(440.0) - 50.0;
        let frame = Frame::new()
            .fill(c.raised)
            .stroke(Stroke::new(1.0, c.line))
            .corner_radius(24)
            .inner_margin(24);
        let fresh = self.view.fresh;
        let shown = egui::Modal::new(Id::unique("dialog"))
            .backdrop_color(c.scrim)
            .frame(frame)
            .show(ui.ctx(), |ui| {
                ui.style_mut().spacing.item_spacing = Vec2::ZERO;
                ui.set_width(width);
                ui.ctx().accesskit_node_builder(ui.unique_id(), |node| {
                    node.set_role(Role::Dialog);
                    node.set_label(title.to_string());
                });
                self.paragraph(ui, title, self.style(TITLE, Weight::Black, c.ink), false);
                ui.add_space(16.0);
                ScrollArea::vertical()
                    .max_height((screen.height() - 220.0).max(120.0))
                    .show(ui, |ui| body(self, ui));
                ui.add_space(16.0);
                let responses = self.responses(ui, buttons, Align::Max);
                if fresh {
                    if let Some(first) = responses.first() {
                        first.request_focus();
                    }
                }
                responses.iter().position(Response::clicked)
            });
        if shown.should_close() {
            self.close_dialog(ui);
        }
        shown.inner
    }

    /// A short sentence over the page's end corner, said aloud by screen readers.
    pub(super) fn toast_box(&self, ui: &Ui, text: &str) {
        let c = self.c;
        let screen = ui.ctx().content_rect();
        let style = self.style(BODY, Weight::Regular, c.ink);
        let id = Id::unique("toast");
        let area = egui::Area::new(id)
            .order(egui::Order::Tooltip)
            .interactable(false)
            .fade_in(false);
        let lines = wrap(ui.painter(), text, style, self.model.rtl, 328.0);
        let wide = lines.iter().map(|l| l.size().x).fold(0.0, f32::max) + 32.0;
        let tall = lines.len() as f32 * BODY * 1.35 + 24.0;
        let at = Rect::from_min_size(
            pos2(screen.right() - 24.0 - wide, screen.bottom() - 24.0 - tall),
            vec2(wide, tall),
        );
        let at = self.flip(at, screen);
        area.fixed_pos(at.min).show(ui.ctx(), |ui| {
            let (rect, _) = ui.allocate_exact_size(at.size(), Sense::hover());
            ui.painter().rect(
                rect,
                10.0,
                c.raised,
                Stroke::new(1.0, c.line),
                StrokeKind::Inside,
            );
            self.lines(
                ui,
                rect.shrink2(vec2(16.0, 0.0)),
                rect.top() + 12.0,
                lines,
                style,
            );
            let said = ui.scope_id().with("said");
            ui.interact(rect, said, Sense::hover())
                .widget_info(|| WidgetInfo::labeled(Role::Status, true, text));
            ui.ctx().accesskit_node_builder(said, |node| {
                node.set_live(egui::accesskit::Live::Polite);
            });
        });
    }

    /// The page's shape while the engine is not there yet, or what went wrong.
    pub(super) fn body(&mut self, ui: &mut Ui, key: &str) {
        let c = self.c;
        let health = &self.model.state.health;
        self.heading(ui, &self.model.t(key), 36.0);
        ui.add_space(super::GAP);
        if health.status == edgepad_core::Status::Loading {
            // ponytail: the placeholders do not breathe; that would draw frames for as long as it loads.
            for height in [240.0, 56.0, 56.0] {
                let (bone, _) =
                    ui.allocate_exact_size(vec2(ui.available_width(), height), Sense::hover());
                ui.painter().rect_filled(bone, 16.0, c.faint);
                ui.add_space(super::GAP);
            }
            let id = ui.scope_id().with("loading");
            let text = self.model.t("state.loading");
            ui.interact(ui.min_rect(), id, Sense::hover())
                .widget_info(|| WidgetInfo::labeled(Role::Status, true, &text));
            ui.ctx().accesskit_node_builder(id, |node| {
                node.set_live(egui::accesskit::Live::Polite);
            });
            return;
        }
        let message = self
            .model
            .t(health.message.as_deref().unwrap_or("error.engine"));
        self.blank(ui, "circle-alert", &message);
        ui.ctx().accesskit_node_builder(ui.unique_id(), |node| {
            node.set_role(Role::Alert);
            node.set_label(message.clone());
        });
        // Only the sample engine can start over.
        if self.model.state.settings.scenario.is_some()
            && self.lone_button(
                ui,
                &self.model.t("common.retry"),
                Some("refresh-cw"),
                Kind::Primary,
            )
        {
            self.acts.push(Act::Send(Command::Retry));
        }
    }

    /// The first thing Tab reaches: seen only while it has the keyboard.
    pub(super) fn skip_link(&mut self, ui: &mut Ui) {
        let screen = ui.ctx().content_rect();
        let label = self.model.t("common.skip");
        let style = self.style(BODY, Weight::Bold, self.c.ink);
        let wide = self.width(ui, &label, style) + 24.0;
        let rect = Rect::from_min_size(screen.min + vec2(12.0, 12.0), vec2(wide, 36.0));
        let rect = self.flip(rect, screen);
        let id = Id::unique("skip");
        let focused = ui.memory(|m| m.has_focus(id));
        let sense = if focused {
            Sense::click()
        } else {
            Sense::focusable_noninteractive()
        };
        let response = ui.interact(rect, id, sense);
        response.widget_info(|| WidgetInfo::labeled(Role::Button, true, &label));
        if response.clicked() {
            self.view.skip = true;
        }
        if response.has_focus() {
            let painter = ui.ctx().layer_painter(egui::LayerId::new(
                egui::Order::Foreground,
                Id::unique("skip-layer"),
            ));
            painter.rect(
                rect,
                10.0,
                self.c.raised,
                Stroke::new(2.0, self.c.accent),
                StrokeKind::Outside,
            );
            let galley = crate::text::line(&painter, &label, style, self.model.rtl);
            painter.galley(rect.center() - galley.size() / 2.0, galley, Color32::WHITE);
        }
    }

    /// Where the skip link leads: the start of the page, from which Tab goes on.
    pub(super) fn main_start(&mut self, ui: &mut Ui) {
        let id = Id::unique("main-start");
        let wanted = std::mem::take(&mut self.view.skip);
        if wanted || ui.memory(|m| m.has_focus(id)) {
            let rect = Rect::from_min_size(ui.cursor().min, vec2(1.0, 1.0));
            let response = ui.interact(rect, id, Sense::focusable_noninteractive());
            if wanted {
                response.request_focus();
                response.scroll_to_me(Some(Align::Min));
                ui.ctx().request_repaint();
            }
        }
    }

    /// Small print under a row.
    pub fn note(&self, ui: &mut Ui, text: &str) {
        self.paragraph(
            ui,
            text,
            self.style(SMALL, Weight::Regular, self.c.dim),
            false,
        );
    }
}
