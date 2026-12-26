//! The Devices page.

use edgepad_core::{Command, Device, Switch};
use egui::epaint::Mesh;
use egui::{pos2, vec2, Align, Color32, Rect, Role, Sense, Ui, UiBuilder, Vec2, WidgetInfo};

use super::{Act, Btn, Dialog, Kind, Page, BODY, GAP, SMALL, TITLE};
use crate::format;
use crate::text::{wrap, Weight};

/// What only the window knows about this page.
#[derive(Default)]
pub struct State {
    /// The level picked and not yet saved.
    level: Option<u8>,
}

impl State {
    /// A page was arrived at or the window left this one.
    pub(super) fn arrive(&mut self) {
        self.level = None;
    }
}

/// The key of a security level's words.
pub fn level_key(level: u8) -> &'static str {
    match level {
        2 => "devices.level2",
        3 => "devices.level3",
        _ => "devices.level1",
    }
}

/// The dark stretches of one row of the code, as where each starts and ends.
pub fn dark_runs(row: &str) -> Vec<(usize, usize)> {
    let mut runs: Vec<(usize, usize)> = Vec::new();
    for (x, _) in row.bytes().enumerate().filter(|(_, bit)| *bit == b'1') {
        match runs.last_mut() {
            Some(run) if run.1 == x => run.1 = x + 1,
            _ => runs.push((x, x + 1)),
        }
    }
    runs
}

impl Page<'_> {
    pub(super) fn devices(&mut self, ui: &mut Ui) {
        let m = self.model;
        let head = self.heading(ui, &m.t("nav.devices"), 36.0);
        let label = m.t("tray.pair");
        let width = self.button_width(ui, &label, Some("qr-code"), false);
        let rect = Rect::from_min_size(
            pos2(head.right() - width, head.center().y - 20.0),
            vec2(width, 40.0),
        );
        let rect = self.flip(rect, head);
        if self.button(
            ui,
            rect,
            &label,
            Some("qr-code"),
            Kind::Primary,
            true,
            false,
        ) {
            self.open_dialog(Dialog::Pair);
        }
        ui.add_space(GAP);

        if m.state.devices.is_empty() {
            self.blank(ui, "smartphone", &m.t("devices.none"));
        } else {
            self.card(ui, |page, ui| {
                for (i, device) in m.state.devices.iter().enumerate() {
                    if i > 0 {
                        page.rule(ui);
                    }
                    page.device_row(ui, device);
                }
            });
        }
        ui.add_space(GAP);

        self.heading(ui, &m.t("devices.security"), TITLE);
        ui.add_space(12.0);
        self.security(ui);
        ui.add_space(GAP);

        self.heading(ui, &m.t("devices.connections"), TITLE);
        ui.add_space(12.0);
        self.card(ui, |page, ui| {
            for (key, words) in [
                (Switch::WifiUsb, "tray.wifiUsb"),
                (Switch::QrPairing, "devices.qrPairing"),
                (Switch::SecondPlayer, "tray.secondPlayer"),
                (Switch::Wake, "devices.wake"),
            ] {
                page.switch(ui, key, &m.t(words));
                page.rule(ui);
            }
            let on = if m.state.settings.remote_access {
                "devices.on"
            } else {
                "devices.off"
            };
            let button = m.t("devices.setUp");
            let label = m.t("devices.remote");
            page.word_and_button(ui, &label, &m.t(on), button, Command::ChangeRemote);
        });
    }

    /// A row that says how something stands, with the button that changes it.
    fn word_and_button(
        &mut self,
        ui: &mut Ui,
        label: &str,
        word: &str,
        button: String,
        command: Command,
    ) {
        let style = self.style(BODY, Weight::Regular, self.c.dim);
        let said = self.width(ui, word, style);
        let pressed = self.button_width(ui, &button, None, false);
        self.setting(ui, label, said + 12.0 + pressed, |page, ui, at| {
            // `at` is already mirrored; inside it the word comes first.
            let room = (at.width() - pressed - 12.0).max(0.0);
            let first = Rect::from_min_size(at.min, vec2(room, 40.0));
            page.word(ui, page.flip(first, at), word);
            let last = Rect::from_min_max(pos2(at.right() - pressed, at.top()), at.max);
            let last = page.flip(last, at);
            if page.button(ui, last, &button, None, Kind::Plain, true, false) {
                page.acts.push(Act::Send(command));
            }
        });
    }

    fn device_row(&mut self, ui: &mut Ui, device: &Device) {
        let m = self.model;
        let c = self.c;
        let open = m.state.security.open;
        let seen = if device.connected {
            m.t("devices.connected")
        } else {
            device.ago.map_or_else(String::new, |ago| {
                let when = format::ago(&m.language, ago);
                m.t("devices.seen").replace("{when}", &when)
            })
        };
        let under = [device.way.as_str(), seen.as_str()]
            .into_iter()
            .filter(|s| !s.is_empty())
            .collect::<Vec<_>>()
            .join(" \u{B7} ");
        let name = self.style(BODY, Weight::Regular, c.ink);
        let small = self.style(SMALL, Weight::Regular, c.dim);
        let all = ui.available_width();
        let room = all - 48.0 - if open { 52.0 } else { 0.0 };
        let top = wrap(ui.painter(), &device.name, name, m.rtl, room).len() as f32 * BODY * 1.35;
        let bottom = wrap(ui.painter(), &under, small, m.rtl, room).len() as f32 * SMALL * 1.35;
        let (row, _) =
            ui.allocate_exact_size(vec2(all, (top + bottom + 16.0).max(56.0)), Sense::hover());
        let tile = Rect::from_min_size(pos2(row.left(), row.center().y - 18.0), Vec2::splat(36.0));
        self.tile(ui, self.flip(tile, row), "smartphone");
        let from = row.center().y - (top + bottom) / 2.0;
        let first = Rect::from_min_size(pos2(row.left() + 48.0, from), vec2(room, top));
        self.put(ui, self.flip(first, row), &device.name, name);
        let second = first.translate(vec2(0.0, top));
        let second = Rect::from_min_size(second.min, vec2(room, bottom));
        self.put(ui, self.flip(second, row), &under, small);
        if !open {
            return;
        }
        let at = Rect::from_min_size(
            pos2(row.right() - 40.0, row.center().y - 20.0),
            Vec2::splat(40.0),
        );
        let at = self.flip(at, row);
        let label = m.t("devices.forget");
        // Its own id, by the device and not by its place.
        let salt = UiBuilder::new().id_salt(("forget", &device.id));
        let mut keyed = ui.new_child(salt.max_rect(row));
        if self.button(
            &mut keyed,
            at,
            &label,
            Some("trash"),
            Kind::GhostDanger,
            true,
            true,
        ) {
            let id = device.id.clone();
            self.acts.push(Act::Send(Command::ForgetDevice { id }));
        }
    }

    /// Words a screen reader says when they appear.
    fn said(&self, ui: &mut Ui, text: &str) {
        let id = ui.scope_id().with(("said", text));
        ui.interact(ui.min_rect(), id, Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Status, true, text));
        ui.ctx().accesskit_node_builder(id, |node| {
            node.set_live(egui::accesskit::Live::Polite);
        });
    }

    fn security(&mut self, ui: &mut Ui) {
        let m = self.model;
        let security = &m.state.security;
        if !security.open {
            self.card(ui, |page, ui| {
                let word = m.t(level_key(security.level));
                let button = m.t("devices.change");
                let label = m.t("devices.level");
                page.word_and_button(ui, &label, &word, button, Command::OpenSecurity);
            });
            return;
        }
        let held = m.t("devices.held");
        let style = self.style(BODY, Weight::Regular, self.c.dim);
        self.paragraph(ui, &held, style, false);
        self.said(ui, &held);
        ui.add_space(12.0);
        let level = self.view.devices.level.unwrap_or(security.level);
        self.card(ui, |page, ui| {
            let label = m.t("devices.level");
            page.setting(ui, &label, 240.0, |page, ui, at| {
                let options = [1u8, 2, 3].map(|l| (l, m.t(level_key(l))));
                if let Some(picked) = page.drop_down(ui, at, &label, &options, level) {
                    page.view.devices.level = Some(picked);
                    ui.ctx().request_repaint();
                }
            });
            page.rule(ui);

            let pin = if security.pin_staged {
                "devices.pinStaged"
            } else if security.pin_set {
                "devices.pinSet"
            } else {
                "devices.pinNone"
            };
            let change = if security.pin_set || security.pin_staged {
                m.t("devices.changePin")
            } else {
                m.t("devices.setPin")
            };
            let wide = page.button_width(ui, &change, Some("key"), false);
            page.setting(ui, &m.t(pin), wide, |page, ui, at| {
                if page.button(ui, at, &change, Some("key"), Kind::Plain, true, false) {
                    page.acts.push(Act::Send(Command::ChoosePin));
                }
            });
            page.rule(ui);
            page.security_end(ui, level);
        });
    }

    /// Forget and reset at the start, save and done at the end; one line where both fit.
    fn security_end(&mut self, ui: &mut Ui, level: u8) {
        let m = self.model;
        let gone = [
            Btn::new(m.t("devices.forgetAll"), Kind::GhostDanger),
            Btn::new(m.t("devices.reset"), Kind::GhostDanger),
        ];
        let kept = [
            Btn::new(m.t("common.save"), Kind::Primary),
            Btn::new(m.t("devices.done"), Kind::Plain),
        ];
        let wide: f32 = gone
            .iter()
            .chain(&kept)
            .map(|b| self.button_width(ui, &b.label, None, false))
            .sum();
        ui.add_space(4.0);
        let all = ui.available_width();
        let (first, second) = if wide + 40.0 <= all {
            let (line, _) = ui.allocate_exact_size(vec2(all, 40.0), Sense::hover());
            let mut start = ui.new_child(UiBuilder::new().id_salt("gone").max_rect(line));
            let first = self.row(&mut start, &gone, Align::Min);
            let mut end = ui.new_child(UiBuilder::new().id_salt("kept").max_rect(line));
            (first, self.row(&mut end, &kept, Align::Max))
        } else {
            let first = self.row(ui, &gone, Align::Min);
            ui.add_space(8.0);
            (first, self.row(ui, &kept, Align::Max))
        };
        ui.add_space(4.0);
        let gone = first.and_then(|i| {
            [Command::ForgetAll, Command::ResetSecurity]
                .into_iter()
                .nth(i)
        });
        let kept = second.and_then(|i| {
            [Command::SaveSecurity { level }, Command::CloseSecurity]
                .into_iter()
                .nth(i)
        });
        for command in [gone, kept].into_iter().flatten() {
            self.acts.push(Act::Send(command));
        }
    }

    pub(super) fn pair_dialog(&mut self, ui: &mut Ui) {
        let close = [Btn::new(self.model.t("common.close"), Kind::Primary)];
        let title = self.model.t("tray.pair");
        let body = |page: &mut Self, ui: &mut Ui| page.pair_body(ui);
        if self.modal(ui, &title, body, &close).is_some() {
            self.close_dialog(ui);
        }
    }

    fn pair_body(&mut self, ui: &mut Ui) {
        let m = self.model;
        let pairing = &m.state.pairing;
        let style = self.style(BODY, Weight::Regular, self.c.ink);
        if !pairing.qr.is_empty() {
            self.code(ui, &pairing.qr);
            ui.add_space(GAP);
            self.paragraph(ui, &m.t("devices.scan"), style, true);
            if let Some(seconds) = pairing.expires_in {
                ui.add_space(GAP);
                let time = format::clock(u64::from(seconds));
                let text = m.t("devices.expires").replace("{time}", &time);
                let small = self.style(SMALL, Weight::Regular, self.c.dim);
                self.paragraph(ui, &text, small, true);
            }
        } else if !pairing.qr_allowed || !pairing.listening {
            self.paragraph(ui, &m.t("devices.noQr"), style, false);
        } else {
            let gone = m.t("devices.codeGone");
            self.paragraph(ui, &gone, style, true);
            self.said(ui, &gone);
            ui.add_space(GAP);
            if self.lone_button(ui, &m.t("devices.newCode"), Some("refresh-cw"), Kind::Plain) {
                self.acts.push(Act::Send(Command::OpenPairing));
            }
        }
    }

    /// The QR code, dark on white in both themes or cameras miss it. What it holds is a secret: it is
    /// painted and nothing else.
    fn code(&self, ui: &mut Ui, rows: &[String]) {
        let (line, _) = ui.allocate_exact_size(vec2(ui.available_width(), 184.0), Sense::hover());
        let ground = Rect::from_center_size(line.center(), Vec2::splat(184.0));
        ui.painter().rect_filled(ground, 16.0, Color32::WHITE);
        let area = ground.shrink(12.0);
        let module = area.width() / rows.len() as f32;
        let ink = Color32::from_rgb(0x16, 0x17, 0x1A);
        // A mesh is not feathered, so no seams show between the modules.
        let mut mesh = Mesh::default();
        for (y, row) in rows.iter().enumerate() {
            for (from, to) in dark_runs(row) {
                let min = area.min + vec2(from as f32, y as f32) * module;
                let size = vec2((to - from) as f32, 1.0) * module;
                mesh.add_colored_rect(Rect::from_min_size(min, size), ink);
            }
        }
        ui.painter().add(mesh);
        let name = self.model.t("devices.qr");
        ui.interact(ground, ui.scope_id().with("qr"), Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Image, true, &name));
    }
}
