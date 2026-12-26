//! The Settings page.

use edgepad_core::{Command, Scenario, Snapshot, Switch, Target, Theme};
use egui::{pos2, vec2, Rect, Ui};

use super::{Act, Kind, Page, BODY, GAP, TITLE};
use crate::text::Weight;

/// What only the window knows about this page.
#[derive(Default)]
pub struct State {
    search: String,
}

/// The languages the engine has words for, each named in itself.
pub const LANGUAGES: [(&str, &str); 15] = [
    ("en", "English"),
    ("zh-Hans", "简体中文"),
    ("es", "español"),
    ("hi", "हिन्दी"),
    ("de", "Deutsch"),
    ("fr", "français"),
    ("pt-BR", "português (Brasil)"),
    ("ja", "日本語"),
    ("ar", "العربية"),
    ("ru", "русский"),
    ("ko", "한국어"),
    ("it", "italiano"),
    ("nl", "Nederlands"),
    ("tr", "Türkçe"),
    ("pl", "polski"),
];

const SCENES: [(Scenario, &str); 7] = [
    (Scenario::Connected, "settings.sceneConnected"),
    (Scenario::Viewed, "settings.sceneViewed"),
    (Scenario::Attention, "settings.sceneAttention"),
    (Scenario::Empty, "settings.sceneEmpty"),
    (Scenario::Disconnected, "settings.sceneDisconnected"),
    (Scenario::Loading, "settings.sceneLoading"),
    (Scenario::Error, "settings.sceneError"),
];

/// What a row holds beside its label.
#[derive(Clone, Copy)]
enum Item {
    Switch(Switch),
    Theme,
    Language,
    Firewall,
    Admin,
    History,
    Hotkey,
    Stats,
    Developers,
    Scene,
    Check,
    Link(Target, &'static str),
    Words(&'static str),
}

/// The rows of a group, each under the key of the text it is searched by.
type Rows = Vec<(&'static str, Item)>;

fn groups(state: &Snapshot) -> [(&'static str, Rows); 7] {
    let s = &state.settings;
    let sw = |key, label| (label, Item::Switch(key));

    let mut general = vec![
        sw(Switch::StartWithWindows, "settings.startWithWindows"),
        sw(Switch::DropCircle, "settings.dropCircle"),
        sw(Switch::ContextMenu, "settings.contextMenu"),
        ("settings.theme", Item::Theme),
        ("settings.language", Item::Language),
        ("settings.firewall", Item::Firewall),
    ];
    if state.alerts.can_restart_admin {
        general.push(("alert.admin", Item::Admin));
    }

    let mut clipboard = vec![sw(Switch::ShareClipboard, "tray.clipboard")];
    if s.is_on(Switch::ShareClipboard) {
        clipboard.push(("tray.history", Item::History));
    }
    clipboard.push(("settings.clipboardShortcut", Item::Hotkey));

    let mut notifications = vec![
        sw(Switch::PhoneNotifications, "tray.notifyPhone"),
        sw(Switch::TransferNotices, "tray.notifyTransfer"),
    ];
    if s.laptop_notify_available {
        notifications.push(sw(Switch::LaptopNotifications, "tray.notifyLaptop"));
    }

    let mut developers = vec![
        sw(Switch::Developer, "settings.developer"),
        ("settings.developers", Item::Developers),
        ("settings.log", Item::Link(Target::Log, "file")),
    ];
    // Only the sample engine names a scenario.
    if s.scenario.is_some() {
        developers.push(("settings.scene", Item::Scene));
    }

    [
        ("settings.general", general),
        ("tray.clipboardGroup", clipboard),
        ("tray.notifications", notifications),
        (
            "settings.integrations",
            vec![("settings.stats", Item::Stats)],
        ),
        ("settings.developers", developers),
        (
            "settings.updates",
            vec![
                sw(Switch::AutoUpdate, "settings.autoUpdate"),
                ("tray.check", Item::Check),
            ],
        ),
        (
            "settings.about",
            vec![
                ("settings.docs", Item::Link(Target::Docs, "info")),
                ("settings.discord", Item::Link(Target::Discord, "info")),
                ("settings.support", Item::Link(Target::Support, "send")),
                ("settings.licence", Item::Words("settings.mit")),
                ("settings.credits", Item::Words("settings.creditList")),
            ],
        ),
    ]
}

/// The rows the search keeps: all of a group whose title matches, else those whose text does.
pub fn matching<T>(needle: &str, title: &str, mut rows: Vec<(String, T)>) -> Vec<(String, T)> {
    let needle = needle.trim().to_lowercase();
    if !title.to_lowercase().contains(&needle) {
        rows.retain(|(text, _)| text.to_lowercase().contains(&needle));
    }
    rows
}

impl Page<'_> {
    pub(super) fn settings(&mut self, ui: &mut Ui) {
        let m = self.model;
        self.heading(ui, &m.t("nav.settings"), 36.0);
        ui.add_space(GAP);
        let mut search = std::mem::take(&mut self.view.settings.search);
        let _ = self.search_field(ui, &m.t("settings.search"), &mut search);
        let needle = search.clone();
        self.view.settings.search = search;
        ui.add_space(GAP);
        self.notices(ui);

        let mut found = false;
        for (key, rows) in groups(&m.state) {
            let title = m.t(key);
            let rows = rows.into_iter().map(|(k, item)| (m.t(k), item)).collect();
            let rows = matching(&needle, &title, rows);
            if rows.is_empty() {
                continue;
            }
            if found {
                ui.add_space(GAP);
            }
            found = true;
            self.heading(ui, &title, TITLE);
            ui.add_space(12.0);
            self.card(ui, |page, ui| {
                for (i, (label, item)) in rows.into_iter().enumerate() {
                    if i > 0 {
                        page.rule(ui);
                    }
                    ui.push_id((key, label.as_str()), |ui| {
                        page.settings_row(ui, &label, item);
                    });
                }
            });
        }
        if !found {
            self.blank(ui, "search", &m.t("common.noMatch"));
        }
    }

    fn settings_row(&mut self, ui: &mut Ui, label: &str, item: Item) {
        let m = self.model;
        let s = &m.state.settings;
        let open = m.t("common.open");
        match item {
            Item::Switch(key) => self.switch(ui, key, label),
            Item::Theme => {
                let options = [
                    (Theme::System, m.t("settings.system")),
                    (Theme::Light, m.t("settings.light")),
                    (Theme::Dark, m.t("settings.dark")),
                ];
                self.setting(ui, label, 240.0, |page, ui, at| {
                    if let Some(theme) = page.drop_down(ui, at, label, &options, s.theme) {
                        page.acts.push(Act::Send(Command::SetTheme { theme }));
                    }
                });
            }
            Item::Language => {
                let mut options = vec![("system", m.t("settings.system"))];
                options.extend(
                    LANGUAGES
                        .iter()
                        .map(|&(code, name)| (code, name.to_string())),
                );
                let chosen = options
                    .iter()
                    .find(|o| o.0 == s.language)
                    .map_or("system", |o| o.0);
                self.setting(ui, label, 240.0, |page, ui, at| {
                    if let Some(code) = page.drop_down(ui, at, label, &options, chosen) {
                        let language = code.to_string();
                        page.acts.push(Act::Send(Command::SetLanguage { language }));
                    }
                });
            }
            Item::Scene => {
                let options = SCENES.map(|(scene, key)| (scene, m.t(key)));
                let chosen = s.scenario.unwrap_or(Scenario::Connected);
                self.setting(ui, label, 240.0, |page, ui, at| {
                    if let Some(scenario) = page.drop_down(ui, at, label, &options, chosen) {
                        let command = Command::SetScenario { scenario };
                        page.acts.push(Act::Send(command));
                    }
                });
            }
            Item::Firewall => {
                if s.firewall_open {
                    self.trail(ui, label, &[m.t("settings.allowed")], None);
                } else {
                    let words = [m.t("settings.blocked")];
                    let button = m.t("tray.firewall");
                    if self.trail(ui, label, &words, Some((&button, None))) {
                        self.acts.push(Act::Send(Command::AllowFirewall));
                    }
                }
            }
            Item::Admin => {
                let button = m.t("tray.admin");
                if self.trail(ui, label, &[], Some((&button, Some("shield")))) {
                    self.acts.push(Act::Send(Command::RestartAsAdministrator));
                }
            }
            Item::History => {
                if self.trail(ui, label, &[], Some((&open, Some("clipboard")))) {
                    self.acts.push(Act::Send(Command::ShowClipboard));
                }
            }
            Item::Hotkey => {
                let mut words = vec![s.hotkey.clone()];
                if s.hotkey_taken {
                    words.push(m.t("settings.hotkeyTaken"));
                }
                let button = m.t("devices.setUp");
                if self.trail(ui, label, &words, Some((&button, None))) {
                    self.acts.push(Act::Send(Command::ChangeHotkey));
                }
            }
            Item::Stats => {
                if self.trail(ui, label, &[], Some((&open, Some("chart-column")))) {
                    self.acts.push(Act::Go("integrations"));
                }
            }
            Item::Developers => {
                if self.trail(ui, label, &[], Some((&open, Some("square-terminal")))) {
                    self.acts.push(Act::Go("developers"));
                }
            }
            Item::Check => {
                let version = m.t("settings.version").replace("{version}", &s.version);
                let button = m.t("tray.check");
                if self.trail(ui, &version, &[], Some((&button, Some("refresh-cw")))) {
                    self.acts.push(Act::Send(Command::CheckUpdates));
                }
            }
            Item::Link(what, glyph) => {
                if self.trail(ui, label, &[], Some((&open, Some(glyph)))) {
                    self.acts.push(Act::Send(Command::OpenLink { what }));
                }
            }
            Item::Words(key) => {
                self.trail(ui, label, &[m.t(key)], None);
            }
        }
    }

    /// A row with dim words and perhaps a button at its far end; true when the button was pressed.
    /// Words that do not fit beside each other go on lines of their own under the row.
    fn trail(
        &mut self,
        ui: &mut Ui,
        label: &str,
        words: &[String],
        button: Option<(&str, Option<&str>)>,
    ) -> bool {
        let style = self.style(BODY, Weight::Regular, self.c.dim);
        // A point to spare, so that rounding never breaks a word onto a second line.
        let widths: Vec<f32> = words
            .iter()
            .map(|w| self.width(ui, w, style) + 1.0)
            .collect();
        let pressable = button.map_or(0.0, |(text, glyph)| {
            self.button_width(ui, text, glyph, false)
        });
        let parts = widths.len() + usize::from(button.is_some());
        let gaps = 12.0 * parts.saturating_sub(1) as f32;
        let total = widths.iter().sum::<f32>() + pressable + gaps;
        let beside = total <= ui.available_width();
        let wide = if beside { total } else { pressable };
        let mut pressed = false;
        self.setting(ui, label, wide, |page, ui, at| {
            if beside {
                let mut x = at.left();
                for (word, width) in words.iter().zip(&widths) {
                    let rect = Rect::from_min_size(pos2(x, at.top()), vec2(*width, at.height()));
                    let rect = page.flip(rect, at);
                    page.put(ui, rect, word, style);
                    x += width + 12.0;
                }
            }
            if let Some((text, glyph)) = button {
                let rect = Rect::from_min_max(pos2(at.right() - pressable, at.top()), at.max);
                let rect = page.flip(rect, at);
                pressed = page.button(ui, rect, text, glyph, Kind::Plain, true, false);
            }
        });
        if !beside {
            for word in words {
                self.paragraph(ui, word, style, false);
            }
        }
        pressed
    }
}
