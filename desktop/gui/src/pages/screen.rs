//! The Screen page.

use edgepad_core::{Command, Switch};
use egui::{pos2, vec2, Align, Rect, Sense, Ui, Vec2};

use super::{Btn, Kind, Page, StageSays, BODY, GAP, TITLE};
use crate::text::{wrap, Weight};

/// What only the window knows about this page.
#[derive(Default)]
pub struct State {
    /// The pictures cannot be decoded here, so the engine shows them in a window of its own.
    pub in_window: bool,
}

impl Page<'_> {
    pub(super) fn screen(&mut self, ui: &mut Ui) {
        let m = self.model;
        self.heading(ui, &m.t("nav.screen"), 36.0);
        ui.add_space(GAP);
        let height = (ui.ctx().content_rect().height() * 0.56).clamp(280.0, 520.0);
        let (stage, _) = ui.allocate_exact_size(vec2(ui.available_width(), height), Sense::hover());
        let status = self.screen_stage(ui, stage, 24.0);
        if m.state.phone.is_some() && matches!(status, "live" | "window") {
            ui.add_space(12.0);
            self.screen_controls(ui, status);
        }
        ui.add_space(GAP);

        self.heading(ui, &m.t("screen.mine"), TITLE);
        ui.add_space(12.0);
        self.card(ui, |page, ui| page.viewer(ui));
    }

    /// The picture alone, over the whole screen; Esc leaves.
    pub(super) fn full_screen(&mut self, ui: &mut Ui) {
        let window = ui.ctx().content_rect();
        self.screen_stage(ui, window, 0.0);
    }

    fn screen_status(&self) -> &'static str {
        let status = self.status(2);
        let live = self.model.state.screen.status == edgepad_core::MediaStatus::Live;
        if self.view.screen.in_window && live {
            return "window";
        }
        status
    }

    fn screen_stage(&mut self, ui: &mut Ui, stage: Rect, radius: f32) -> &'static str {
        let m = self.model;
        ui.painter().rect_filled(stage, radius, self.c.card);
        let status = self.screen_status();
        let start = Command::Mirror { on: true };
        let stop = Command::Mirror { on: false };
        let says: StageSays = if let Some(phone) = &m.state.phone {
            match status {
                "live" => {
                    if let Some(texture) = &m.pictures[0] {
                        let name = m.named("screen.picture", &phone.name);
                        self.picture(ui, stage, 2, texture, &name);
                        return status;
                    }
                    ("smartphone", m.t("media.starting"), None)
                }
                "window" => ("monitor", m.t("media.window"), None),
                "off" if !self.can_show() => ("wifi", m.t("state.needNetwork"), None),
                "off" => {
                    let button = (
                        m.t("screen.start"),
                        Some("play"),
                        Kind::Primary,
                        Some(start),
                    );
                    ("monitor", m.t("screen.off"), Some(button))
                }
                _ => self.waiting(status, start, stop),
            }
        } else {
            let pair = (m.t("tray.pair"), None, Kind::Primary, None);
            ("unplug", m.t("state.noPhone"), Some(pair))
        };
        self.stage_says(ui, stage, says);
        status
    }

    fn screen_controls(&mut self, ui: &mut Ui, status: &str) {
        let m = self.model;
        let on_top = m.state.settings.is_on(Switch::KeepOnTop);
        let button = |key: &str, glyph, kind| Btn {
            glyph: Some(glyph),
            ..Btn::new(m.t(key), kind)
        };
        let mut buttons = vec![button("screen.stop", "square", Kind::Plain)];
        let mut acts = vec![super::Act::Send(Command::Mirror { on: false })];
        if status == "live" {
            buttons.push(button("screen.full", "maximize", Kind::Plain));
            acts.push(super::Act::FullScreen(true));
        }
        let kind = if on_top { Kind::Pressed } else { Kind::Plain };
        buttons.push(button("screen.onTop", "pin", kind));
        acts.push(super::Act::Send(Command::SetSwitch {
            key: Switch::KeepOnTop,
            on: !on_top,
        }));
        if let Some(pressed) = self.row(ui, &buttons, Align::Min) {
            self.acts.extend(acts.into_iter().nth(pressed));
        }
    }

    /// Who is viewing this laptop's screen, and the way to stop it.
    fn viewer(&mut self, ui: &mut Ui) {
        let m = self.model;
        let c = self.c;
        let viewer = m.state.screen.viewer.as_deref();
        let text = viewer.map_or_else(
            || m.t("screen.nobody"),
            |name| m.named("screen.viewing", name),
        );
        let stop = m.t("screen.stopViewing");
        let button = viewer.map_or(0.0, |_| self.button_width(ui, &stop, None, false));
        let ink = if viewer.is_some() { c.ink } else { c.dim };
        let style = self.style(BODY, Weight::Regular, ink);
        let all = ui.available_width();
        let taken = viewer.map_or(0.0, |_| 22.0 + button + 16.0);
        let lines = wrap(ui.painter(), &text, style, m.rtl, all - taken).len();
        let height = (lines as f32 * BODY * 1.35 + 8.0).max(48.0);
        let (row, _) = ui.allocate_exact_size(vec2(all, height), Sense::hover());
        let start = if viewer.is_some() { 22.0 } else { 0.0 };
        let at = pos2(row.left() + start, row.top());
        let words = Rect::from_min_size(at, vec2(all - taken, height));
        self.put(ui, self.flip(words, row), &text, style);
        if viewer.is_none() {
            return;
        }
        let dot = Rect::from_min_size(pos2(row.left(), row.center().y - 5.0), Vec2::splat(10.0));
        ui.painter()
            .circle_filled(self.flip(dot, row).center(), 5.0, c.danger);
        let at = Rect::from_min_size(
            pos2(row.right() - button, row.center().y - 20.0),
            vec2(button, 40.0),
        );
        let at = self.flip(at, row);
        if self.button(ui, at, &stop, None, Kind::Danger, true, false) {
            self.acts.push(super::Act::Send(Command::StopViewing));
        }
    }
}
