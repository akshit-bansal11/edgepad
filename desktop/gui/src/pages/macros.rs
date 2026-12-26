//! The Macros page, as ui/pages/macros.js draws it.

use egui::Ui;

use super::{Btn, Dialog, Kind, Page, GAP};

/// What only the window knows about this page.
#[derive(Default)]
pub struct State {}

impl Page<'_> {
    pub(super) fn macros(&mut self, ui: &mut Ui) {
        self.heading(ui, &self.model.t("nav.macros"), 36.0);
        ui.add_space(GAP);
    }

    pub(super) fn macro_dialog(&mut self, ui: &mut Ui, dialog: Dialog) {
        let cancel = [Btn::new(self.model.t("common.cancel"), Kind::Plain)];
        let title = self.model.t(match dialog {
            Dialog::Folders => "macros.folders",
            _ => "macros.unsavedTitle",
        });
        if self.modal(ui, &title, |_, _| {}, &cancel).is_some() {
            self.close_dialog(ui);
        }
    }
}
