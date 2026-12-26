//! The Screen page, as ui/pages/screen.js draws it.

use egui::Ui;

use super::{Page, GAP};

/// What only the window knows about this page.
#[derive(Default)]
pub struct State {}

impl Page<'_> {
    pub(super) fn screen(&mut self, ui: &mut Ui) {
        self.heading(ui, &self.model.t("nav.screen"), 36.0);
        ui.add_space(GAP);
    }

    /// The picture alone, over the whole screen; Esc leaves.
    pub(super) fn full_screen(&mut self, _ui: &mut Ui) {}
}
