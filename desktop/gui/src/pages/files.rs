//! The Files page.

use edgepad_core::{Command, Direction, Transfer};
use egui::{pos2, vec2, Align, Color32, Pos2, Rect, Sense, Shape, Stroke, Ui, UiBuilder, Vec2};

use super::{Btn, Kind, Page, BODY, GAP, SMALL, TITLE};
use crate::text::{wrap, Weight};
use crate::{format, icons};

/// What only the window knows about this page.
#[derive(Default)]
pub struct State {
    pub drops: Drops,
}

/// Files dragged over the window. The window system tells of one file at a time.
#[derive(Default)]
pub struct Drops {
    paths: Vec<String>,
    over: bool,
}

impl Drops {
    /// A file is over the window. Says so once for all of them.
    pub fn hover(&mut self) -> Option<Command> {
        let was = std::mem::replace(&mut self.over, true);
        (!was).then_some(Command::DragOver { over: true })
    }

    /// The files went away again.
    pub fn cancel(&mut self) -> Option<Command> {
        let was = std::mem::replace(&mut self.over, false);
        was.then_some(Command::DragOver { over: false })
    }

    /// One file of a drop.
    pub fn dropped(&mut self, path: String) {
        self.paths.push(path);
    }

    /// What one whole drop asks for, once all its files have arrived.
    pub fn take(&mut self) -> Vec<Command> {
        if self.paths.is_empty() {
            return Vec::new();
        }
        let paths = std::mem::take(&mut self.paths);
        let mut told: Vec<Command> = self.cancel().into_iter().collect();
        told.push(Command::SendFiles { paths });
        told
    }
}

/// The key of the sentence for why a file failed.
pub fn why_key(why: &str) -> Option<&'static str> {
    Some(match why {
        "refused" => "why.refused",
        "damaged" => "why.damaged",
        "writeFailed" => "why.writeFailed",
        "busy" => "why.busy",
        "timedOut" => "why.timedOut",
        "linkLost" => "why.linkLost",
        "unreadable" => "why.unreadable",
        "cancelled" => "why.cancelled",
        "notSent" => "why.notSent",
        "stopped" => "why.stopped",
        "noPhone" => "why.noPhone",
        _ => return None,
    })
}

/// The line under a running transfer's bar. `t` gives the words for a key.
pub fn facts(t: impl Fn(&str) -> String, language: &str, item: &Transfer) -> String {
    let size = |bytes| format::size(language, bytes);
    let mut facts = vec![format!("{} / {}", size(item.done), size(item.size))];
    if item.total > 1 {
        let count = t("files.count")
            .replace("{index}", &item.index.to_string())
            .replace("{total}", &item.total.to_string());
        facts.push(count);
    }
    if !item.paused && !item.finished {
        facts.push(t("files.speed").replace("{speed}", &size(item.bytes_per_second)));
    }
    for (on, key) in [
        (item.paused, "files.paused"),
        (item.cancelling, "files.cancelling"),
        (item.finished, "files.finished"),
    ] {
        if on {
            facts.push(t(key));
        }
    }
    facts.join(" \u{B7} ")
}

/// The outline of a rectangle with rounded corners, closed, for a dashed line.
fn outline(rect: Rect, radius: f32) -> Vec<Pos2> {
    const STEPS: u8 = 8;
    let inner = rect.shrink(radius);
    let corners = [
        inner.right_bottom(),
        inner.left_bottom(),
        inner.left_top(),
        inner.right_top(),
    ];
    let mut points = Vec::new();
    for (quarter, centre) in (0u8..).zip(corners) {
        for step in 0..=STEPS {
            let turn = f32::from(quarter) + f32::from(step) / f32::from(STEPS);
            let angle = turn * std::f32::consts::FRAC_PI_2;
            points.push(centre + radius * vec2(angle.cos(), angle.sin()));
        }
    }
    points.extend(points.first().copied());
    points
}

impl Page<'_> {
    pub(super) fn files(&mut self, ui: &mut Ui) {
        let m = self.model;
        self.heading(ui, &m.t("nav.files"), 36.0);
        ui.add_space(GAP);
        self.drop_area(ui);
        ui.add_space(GAP);

        let files = &m.state.files;
        if !files.transfers.is_empty() {
            let head = self.heading(ui, &m.t("files.running"), TITLE);
            let label = m.t("files.card");
            let width = self.button_width(ui, &label, None, false);
            let rect = Rect::from_min_max(pos2(head.right() - width, head.top()), head.max);
            let rect = self.flip(rect, head);
            if self.button(ui, rect, &label, None, Kind::Ghost, true, false) {
                self.acts.push(super::Act::Send(Command::ShowTransfers));
            }
            ui.add_space(12.0);
            self.card(ui, |page, ui| {
                for (i, item) in m.state.files.transfers.iter().enumerate() {
                    if i > 0 {
                        page.rule(ui);
                    }
                    page.transfer_row(ui, item);
                }
            });
            ui.add_space(GAP);
        }

        self.heading(ui, &m.t("files.history"), TITLE);
        ui.add_space(12.0);
        if files.history.is_empty() {
            self.blank(ui, "folder", &m.t("files.none"));
            return;
        }
        self.card(ui, |page, ui| {
            for (i, item) in m.state.files.history.iter().enumerate() {
                if i > 0 {
                    page.rule(ui);
                }
                page.history_row(ui, item);
            }
        });
    }

    fn drop_area(&mut self, ui: &mut Ui) {
        let m = self.model;
        let c = self.c;
        let off = m.state.phone.is_none();
        let title = m
            .state
            .phone
            .as_ref()
            .map_or_else(|| m.t("state.noPhone"), |p| m.named("files.drop", &p.name));
        let background = ui.painter().add(Shape::Noop);
        let outer = ui.available_rect_before_wrap();
        let content = outer.shrink2(vec2(24.0, 0.0)).translate(vec2(0.0, 48.0));
        let mut child = ui.new_child(UiBuilder::new().id_salt("drop").max_rect(content));
        let (icon, _) =
            child.allocate_exact_size(vec2(child.available_width(), 40.0), Sense::hover());
        let at = Rect::from_center_size(icon.center(), Vec2::splat(40.0));
        let glyph = if off { "unplug" } else { "folder-up" };
        icons::icon(child.painter(), glyph, at, c.accent);
        child.add_space(16.0);
        let style = self.style(TITLE, Weight::Black, c.ink);
        self.paragraph(&mut child, &title, style, true);
        child.add_space(16.0);
        let button = |key: &str, glyph, kind| Btn {
            glyph: Some(glyph),
            enabled: !off,
            ..Btn::new(m.t(key), kind)
        };
        let buttons = [
            button("home.send", "file", Kind::Primary),
            button("files.sendFolder", "folder", Kind::Plain),
        ];
        match self.row(&mut child, &buttons, Align::Center) {
            Some(0) => {
                let paths = Vec::new();
                self.acts
                    .push(super::Act::Send(Command::SendFiles { paths }));
            }
            Some(_) => self.acts.push(super::Act::Send(Command::SendFolder)),
            None => {}
        }
        let bottom = child.min_rect().bottom() + 48.0;
        let area = Rect::from_min_max(outer.min, pos2(outer.right(), bottom));
        let (edge, fill) = if m.state.files.dragging {
            (c.accent, c.accent_soft)
        } else {
            (c.edge, Color32::TRANSPARENT)
        };
        let mut shapes = vec![Shape::rect_filled(area, 24.0, fill)];
        let line = outline(area.shrink(1.0), 23.0);
        shapes.extend(Shape::dashed_line(&line, Stroke::new(2.0, edge), 6.0, 4.0));
        ui.painter().set(background, Shape::Vec(shapes));
        ui.allocate_rect(area, Sense::hover());
    }

    fn transfer_row(&mut self, ui: &mut Ui, item: &Transfer) {
        let m = self.model;
        let c = self.c;
        let mut controls = Vec::new();
        if item.can_retry {
            let label = m.t("files.retry");
            controls.push((
                label,
                "refresh-cw",
                Kind::Plain,
                false,
                Command::RetryTransfer,
            ));
        }
        if !item.finished {
            let (key, glyph) = if item.paused {
                ("files.resume", "play")
            } else {
                ("files.pause", "pause")
            };
            let pause = Command::PauseTransfer {
                id: item.id,
                paused: !item.paused,
            };
            controls.push((m.t(key), glyph, Kind::Ghost, true, pause));
            let stop = Command::StopTransfer { id: item.id };
            controls.push((m.t("files.stop"), "x", Kind::Ghost, true, stop));
        }
        let widths: Vec<f32> = controls
            .iter()
            .map(|b| self.button_width(ui, &b.0, Some(b.1), b.3))
            .collect();
        let end: f32 = widths.iter().map(|w| w + 12.0).sum();

        let outer = ui.available_rect_before_wrap();
        let column = Rect::from_min_max(
            pos2(outer.left() + 48.0, outer.top() + 8.0),
            pos2(outer.right() - end, f32::INFINITY),
        );
        let column = self.flip(column, outer);
        let mut child = ui.new_child(
            UiBuilder::new()
                .id_salt(("transfer", item.id))
                .max_rect(column),
        );
        let style = self.style(BODY, Weight::Regular, c.ink);
        self.paragraph(&mut child, &item.name, style, false);
        child.add_space(4.0);
        self.progress(&mut child, item.percent, &item.name);
        child.add_space(4.0);
        let line = facts(|key| m.t(key), &m.language, item);
        let style = self.style(SMALL, Weight::Regular, c.dim);
        self.paragraph(&mut child, &line, style, false);
        for file in &item.failed {
            let why = why_key(&file.why).map_or_else(|| file.why.clone(), |key| m.t(key));
            let bad = self.style(SMALL, Weight::Regular, c.danger);
            let name = self.style(BODY, Weight::Regular, c.ink);
            let all = child.available_width();
            let wide = self.width(&child, &why, bad).min(all / 2.0);
            let room = all - wide - 12.0;
            let tall =
                (wrap(child.painter(), &file.name, name, m.rtl, room).len() as f32 * BODY * 1.35)
                    .max(wrap(child.painter(), &why, bad, m.rtl, wide).len() as f32 * SMALL * 1.35);
            let (row, _) = child.allocate_exact_size(vec2(all, tall + 2.0), Sense::hover());
            let left = Rect::from_min_size(row.min, vec2(room, row.height()));
            self.put(&mut child, self.flip(left, row), &file.name, name);
            let right = Rect::from_min_max(pos2(row.right() - wide, row.top()), row.max);
            self.put(&mut child, self.flip(right, row), &why, bad);
        }

        let height = (child.min_rect().bottom() + 8.0 - outer.top()).max(56.0);
        let row = Rect::from_min_size(outer.min, vec2(outer.width(), height));
        ui.allocate_rect(row, Sense::hover());
        let tile = Rect::from_min_size(pos2(row.left(), row.center().y - 18.0), Vec2::splat(36.0));
        let glyph = match item.direction {
            Direction::Send => "upload",
            Direction::Receive => "download",
        };
        self.tile(ui, self.flip(tile, row), glyph);
        // Their own ids, by the transfer and not by its place.
        let salt = UiBuilder::new().id_salt(("controls", item.id));
        let mut keyed = ui.new_child(salt.max_rect(row));
        let mut x = row.right() - end + 12.0;
        for ((label, glyph, kind, round, command), width) in controls.into_iter().zip(widths) {
            let at = Rect::from_min_size(pos2(x, row.center().y - 20.0), vec2(width, 40.0));
            x += width + 12.0;
            let at = self.flip(at, row);
            let enabled = !round || !item.cancelling;
            if self.button(&mut keyed, at, &label, Some(glyph), kind, enabled, round) {
                self.acts.push(super::Act::Send(command));
            }
        }
    }
}
