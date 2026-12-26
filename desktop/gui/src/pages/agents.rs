//! The Integrations and For developers pages, as ui/pages/agents.js draws them.

use egui::Ui;

use super::{Page, GAP};

/// What only the window knows about these pages.
#[derive(Default)]
pub struct State {}

impl Page<'_> {
    pub(super) fn integrations(&mut self, ui: &mut Ui) {
        self.heading(ui, &self.model.t("nav.integrations"), 36.0);
        ui.add_space(GAP);
    }

    pub(super) fn developers(&mut self, ui: &mut Ui) {
        self.heading(ui, &self.model.t("nav.developers"), 36.0);
        ui.add_space(GAP);
    }
}
