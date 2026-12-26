//! The Integrations and For developers pages, as ui/pages/agents.js draws them. Both show the AI tools;
//! developer mode decides whether they can be used.

use std::collections::HashSet;
use std::time::{SystemTime, UNIX_EPOCH};

use edgepad_core::{Agent, AgentState, Command, Switch};
use egui::{pos2, vec2, FontId, Rect, Role, Sense, Ui, Vec2, WidgetInfo};

use super::{Act, Kind, Page, BODY, GAP, SMALL, TITLE};
use crate::format;
use crate::text::{regular, wrap, Weight};

/// What only the window knows about these pages.
#[derive(Default)]
pub struct State {
    /// The tools whose how-to is folded open.
    how: HashSet<String>,
}

fn state_key(state: AgentState) -> &'static str {
    match state {
        AgentState::NotConnected => "agents.notConnected",
        AgentState::Connected => "agents.connected",
        AgentState::NotFound => "agents.notFound",
        AgentState::UpdateCodex => "agents.updateCodex",
        AgentState::AwaitingTrust => "agents.awaitingTrust",
        AgentState::ManualSteps => "agents.manualSteps",
    }
}

impl Page<'_> {
    pub(super) fn integrations(&mut self, ui: &mut Ui) {
        let m = self.model;
        self.heading(ui, &m.t("nav.integrations"), 36.0);
        ui.add_space(GAP);
        let dim = self.style(BODY, Weight::Regular, self.c.dim);
        self.paragraph(ui, &m.t("agents.intro"), dim, false);
        ui.add_space(GAP);
        let on = m.state.integrations.stats;
        self.card(ui, |page, ui| {
            let command = Command::SetStats { on: !on };
            page.toggle(ui, &m.t("agents.stats"), on, command);
        });
        ui.add_space(GAP);
        if !m.state.settings.is_on(Switch::Developer) {
            self.need_developer(ui);
            let label = m.t("nav.developers");
            if self.start_button(ui, &label, None, true) {
                self.acts.push(Act::Go("developers"));
            }
            ui.add_space(GAP);
        }
        self.agents(ui);
    }

    pub(super) fn developers(&mut self, ui: &mut Ui) {
        let m = self.model;
        self.heading(ui, &m.t("nav.developers"), 36.0);
        ui.add_space(GAP);
        let dim = self.style(BODY, Weight::Regular, self.c.dim);
        self.paragraph(ui, &m.t("agents.subtitle"), dim, false);
        ui.add_space(GAP);
        self.card(ui, |page, ui| {
            page.switch(ui, Switch::Developer, &m.t("settings.developer"));
        });
        ui.add_space(GAP);
        if !m.state.settings.is_on(Switch::Developer) {
            self.need_developer(ui);
        }
        self.agents(ui);
    }

    fn need_developer(&self, ui: &mut Ui) {
        let strong = self.style(BODY, Weight::Bold, self.c.ink);
        self.paragraph(ui, &self.model.t("agents.needDeveloper"), strong, false);
        ui.add_space(GAP);
    }

    /// A button on a line of its own, at the start side.
    fn start_button(&self, ui: &mut Ui, label: &str, glyph: Option<&str>, enabled: bool) -> bool {
        let all = ui.available_width();
        let width = self.button_width(ui, label, glyph, false).min(all);
        let (row, _) = ui.allocate_exact_size(vec2(all, 40.0), Sense::hover());
        let rect = Rect::from_min_size(row.min, vec2(width, 40.0));
        let rect = self.flip(rect, row);
        self.button(ui, rect, label, glyph, Kind::Plain, enabled, false)
    }

    fn agents(&mut self, ui: &mut Ui) {
        let m = self.model;
        self.heading(ui, &m.t("agents.ai"), TITLE);
        ui.add_space(12.0);
        let list = &m.state.integrations.agents;
        if list.is_empty() {
            self.blank(ui, "plug", &m.t("agents.none"));
            return;
        }
        self.card(ui, |page, ui| {
            for (i, agent) in list.iter().enumerate() {
                if i > 0 {
                    page.rule(ui);
                }
                ui.push_id(&agent.id, |ui| page.agent(ui, agent));
            }
        });
    }

    fn agent(&mut self, ui: &mut Ui, agent: &Agent) {
        let developer = self.model.state.settings.is_on(Switch::Developer);
        ui.add_space(8.0);
        self.agent_head(ui, agent, developer);
        ui.add_space(12.0);
        let open = self.agent_status(ui, agent, developer);
        if open {
            let style = self.style(SMALL, Weight::Regular, self.c.ink);
            ui.add_space(12.0);
            for step in agent.steps.lines() {
                self.paragraph(ui, step, style, false);
            }
        }
        if !agent.busy {
            let trust = (agent.state == AgentState::AwaitingTrust).then_some("agents.trust");
            let restart = agent.restart.then_some("agents.restart");
            for key in trust.into_iter().chain(restart) {
                let style = self.style(SMALL, Weight::Regular, self.c.ink);
                ui.add_space(12.0);
                self.paragraph(ui, &self.model.t(key), style, false);
            }
        }
        if !agent.busy && !agent.commands.is_empty() {
            ui.add_space(12.0);
            self.commands(ui, &agent.commands.join("\n"));
            ui.add_space(12.0);
            let label = self.model.t("agents.copy");
            if self.start_button(ui, &label, Some("clipboard"), developer) {
                let id = agent.id.clone();
                self.acts
                    .push(Act::Send(Command::CopyAgentCommands { id }));
            }
        }
        ui.add_space(8.0);
    }

    /// The tool's name, and at the far end the way to connect or disconnect it.
    fn agent_head(&mut self, ui: &mut Ui, agent: &Agent, developer: bool) {
        let id = agent.id.clone();
        let (key, kind, command) = if agent.connected {
            let command = Command::DisconnectAgent { id };
            ("agents.disconnect", Kind::Plain, command)
        } else {
            let command = Command::ConnectAgent { id };
            ("agents.connect", Kind::Primary, command)
        };
        let label = self.model.t(key);
        let all = ui.available_width();
        let wide = self.button_width(ui, &label, None, false).min(all);
        let style = self.style(TITLE, Weight::Black, self.c.ink);
        let beside = wide + 132.0 <= all;
        let room = if beside { all - wide - 12.0 } else { all };
        let lines = wrap(ui.painter(), &agent.name, style, self.model.rtl, room).len();
        let words = (TITLE * 1.35 * lines as f32).max(40.0);
        let height = if beside { words } else { words + 52.0 };
        let (row, _) = ui.allocate_exact_size(vec2(all, height), Sense::hover());
        let name = Rect::from_min_size(row.min, vec2(room, words));
        let name = self.flip(name, row);
        self.put(ui, name, &agent.name, style);
        let middle = if beside {
            row.center().y
        } else {
            row.bottom() - 20.0
        };
        let at = Rect::from_min_size(pos2(row.right() - wide, middle - 20.0), vec2(wide, 40.0));
        let at = self.flip(at, row);
        let enabled = !agent.busy && developer;
        if self.button(ui, at, &label, None, kind, enabled, false) {
            self.acts.push(Act::Send(command));
        }
    }

    /// Where the tool stands, said aloud when it changes, and the button that folds the how-to open.
    /// Gives whether it is open.
    fn agent_status(&mut self, ui: &mut Ui, agent: &Agent, developer: bool) -> bool {
        let m = self.model;
        let status = if agent.busy {
            m.t("agents.working")
        } else {
            let now = SystemTime::now()
                .duration_since(UNIX_EPOCH)
                .map_or(0, |d| d.as_secs());
            let never = m.t("agents.never");
            let when = format::heard(&m.language, None, &never, agent.last_heard, now);
            m.named(state_key(agent.state), &agent.name)
                .replace("{when}", &when)
        };
        let how = !agent.connected && !agent.busy;
        let open = how && self.view.agents.how.contains(&agent.id);
        let dot = if !agent.busy && agent.state == AgentState::Connected {
            20.0
        } else {
            0.0
        };
        let style = self.style(SMALL, Weight::Regular, self.c.dim);
        let label = m.t("agents.how");
        let all = ui.available_width();
        let button = if how {
            self.button_width(ui, &label, None, false).min(all)
        } else {
            0.0
        };
        let natural = self.width(ui, &status, style) + 1.0;
        let beside = how && dot + natural + 12.0 + button <= all;
        let room = if beside { natural } else { all - dot };
        let lines = wrap(ui.painter(), &status, style, m.rtl, room);
        let words = SMALL * 1.35 * lines.len() as f32;
        let height = if beside { 40.0 } else { words.max(24.0) };
        let (row, _) = ui.allocate_exact_size(vec2(all, height), Sense::hover());
        if dot > 0.0 {
            let at = Rect::from_min_size(pos2(row.left(), row.center().y - 4.0), Vec2::splat(8.0));
            let centre = self.flip(at, row).center();
            ui.painter().circle_filled(centre, 4.0, self.c.accent);
        }
        let text = Rect::from_min_size(pos2(row.left() + dot, row.top()), vec2(room, height));
        let text = self.flip(text, row);
        self.lines(ui, text, text.center().y - words / 2.0, lines, style);
        let said = ui.scope_id().with("status");
        ui.interact(text, said, Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Status, true, &status));
        ui.ctx().accesskit_node_builder(said, |node| {
            node.set_live(egui::accesskit::Live::Polite);
        });
        if !how {
            return false;
        }
        let at = if beside {
            let left = row.left() + dot + natural + 12.0;
            Rect::from_min_size(pos2(left, row.top()), vec2(button, 40.0))
        } else {
            let (under, _) = ui.allocate_exact_size(vec2(all, 40.0), Sense::hover());
            Rect::from_min_size(under.min, vec2(button, 40.0))
        };
        let at = self.flip(at, row);
        let spoken = m.named("agents.howName", &agent.name);
        let look = (label.as_str(), None, Kind::Ghost);
        let response = self.button_response(ui, at, look, developer, false);
        response.widget_info(|| WidgetInfo::labeled(Role::Button, developer, &spoken));
        ui.ctx().accesskit_node_builder(response.id, |node| {
            node.set_expanded(open);
        });
        if response.clicked() {
            if !self.view.agents.how.remove(&agent.id) {
                self.view.agents.how.insert(agent.id.clone());
            }
            ui.ctx().request_repaint();
        }
        open
    }

    /// The commands to run by hand, with their line breaks, left to right in every language.
    fn commands(&self, ui: &mut Ui, text: &str) {
        // egui's fixed-width font has no letters for most scripts.
        let font = if text.is_ascii() {
            FontId::monospace(SMALL)
        } else {
            FontId::new(SMALL, regular())
        };
        let all = ui.available_width();
        let ink = self.c.ink;
        let galley = ui.painter().layout(text.to_string(), font, ink, all - 24.0);
        let tall = galley.size().y + 24.0;
        let (rect, _) = ui.allocate_exact_size(vec2(all, tall), Sense::hover());
        ui.painter().rect_filled(rect, 10.0, self.c.faint);
        ui.painter().galley(rect.min + vec2(12.0, 12.0), galley, ink);
        ui.interact(rect, ui.scope_id().with("commands"), Sense::hover())
            .widget_info(|| WidgetInfo::labeled(Role::Label, true, text));
    }
}
