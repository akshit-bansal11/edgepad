//! The Macros page, as ui/pages/macros.js draws it.

use egui::Ui;

use super::{Page, GAP};

/// What only the window knows about this page.
#[derive(Default)]
pub struct State {}

impl Page<'_> {
    pub(super) fn macros(&mut self, ui: &mut Ui) {
        self.heading(ui, &self.model.t("nav.macros"), 36.0);
        ui.add_space(GAP);
    }
}
