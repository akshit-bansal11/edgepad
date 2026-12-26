//! The Devices page, as ui/pages/devices.js draws it.

use egui::Ui;

use super::{Btn, Kind, Page, GAP};

/// What only the window knows about this page.
#[derive(Default)]
pub struct State {}

impl State {
    /// A page was arrived at or the window left this one.
    pub(super) fn arrive(&mut self) {}
}

impl Page<'_> {
    pub(super) fn devices(&mut self, ui: &mut Ui) {
        self.heading(ui, &self.model.t("nav.devices"), 36.0);
        ui.add_space(GAP);
    }

    pub(super) fn pair_dialog(&mut self, ui: &mut Ui) {
        let close = [Btn::new(self.model.t("common.close"), Kind::Primary)];
        let title = self.model.t("tray.pair");
        if self.modal(ui, &title, |_, _| {}, &close).is_some() {
            self.close_dialog(ui);
        }
    }
}
