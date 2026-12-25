use crate::{text, Command, Link, MediaStatus, Snapshot, Status, Switch, Target};

/// One line of the tray's right-click menu.
#[derive(Clone, Debug, PartialEq)]
pub enum Item {
    /// The status line: it says something and does nothing.
    Status(String),
    Button {
        id: &'static str,
        label: String,
        enabled: bool,
    },
    Check {
        id: &'static str,
        label: String,
        enabled: bool,
        on: bool,
    },
    Submenu {
        label: String,
        items: Vec<Item>,
    },
    Separator,
}

/// What a click on a tray row does.
#[derive(Debug, PartialEq)]
pub enum Action {
    /// Shows the window, on this page or where the user last was.
    Open(Option<&'static str>),
    Run(Command),
    OpenAndRun(&'static str, Command),
    /// The engine is asked to quit; only the sample app ends itself.
    Quit,
}

/// The switches in the tray, by their id. The app's pages show every one of them too.
const SWITCHES: [(&str, Switch, &str); 6] = [
    ("shareClipboard", Switch::ShareClipboard, "tray.clipboard"),
    (
        "phoneNotifications",
        Switch::PhoneNotifications,
        "tray.notifyPhone",
    ),
    (
        "transferNotices",
        Switch::TransferNotices,
        "tray.notifyTransfer",
    ),
    (
        "laptopNotifications",
        Switch::LaptopNotifications,
        "tray.notifyLaptop",
    ),
    ("wifiUsb", Switch::WifiUsb, "tray.wifiUsb"),
    ("secondPlayer", Switch::SecondPlayer, "tray.secondPlayer"),
];

fn button(id: &'static str, key: &str, enabled: bool) -> Item {
    Item::Button {
        id,
        label: text(key, ""),
        enabled,
    }
}

fn switch(state: &Snapshot, id: &str) -> Option<Item> {
    let (id, key, label) = SWITCHES.into_iter().find(|s| s.0 == id)?;
    Some(Item::Check {
        id,
        label: text(label, ""),
        enabled: state.health.status == Status::Ready,
        on: state.settings.is_on(key),
    })
}

fn submenu(state: &Snapshot, key: &str, ids: &[&str], last: Option<Item>) -> Item {
    let mut items: Vec<Item> = ids.iter().filter_map(|id| switch(state, id)).collect();
    items.extend(last);
    Item::Submenu {
        label: text(key, ""),
        items,
    }
}

fn camera_wanted(state: &Snapshot) -> bool {
    !matches!(
        state.camera.status,
        MediaStatus::Off | MediaStatus::Denied | MediaStatus::Locked | MediaStatus::Error
    )
}

/// The rows that are there only while they have something to say.
fn pressing(state: &Snapshot) -> Vec<Item> {
    let mut items = Vec::new();
    if let Some(viewer) = &state.screen.viewer {
        items.push(Item::Button {
            id: "stopViewing",
            label: text("tray.stopViewing", viewer),
            enabled: true,
        });
    }
    if state.camera.live || camera_wanted(state) {
        items.push(button("stopCamera", "tray.stopCamera", true));
    }
    if state.files.transfers.iter().any(|t| !t.finished) {
        items.push(button("transfers", "tray.transfers", true));
    }
    let alerts = &state.alerts;
    if let Some(update) = &alerts.update {
        let free = !update.installing;
        items.push(Item::Submenu {
            label: text("tray.update", &update.version),
            items: vec![
                Item::Button {
                    id: "install",
                    label: update.label.clone(),
                    enabled: free,
                },
                button("later", "tray.later", free),
                button("skip", "tray.skip", free),
            ],
        });
    }
    for (there, id, key) in [
        (
            alerts.network_problem.is_some(),
            "fixNetwork",
            "tray.network",
        ),
        (alerts.firewall, "fixFirewall", "tray.firewall"),
        (alerts.bluetooth_hint, "fixBluetooth", "tray.bluetooth"),
        (alerts.restart_admin, "fixAdmin", "tray.admin"),
    ] {
        if there {
            items.push(button(id, key, true));
        }
    }
    items
}

pub fn menu(state: &Snapshot) -> Vec<Item> {
    let ready = state.health.status == Status::Ready;
    let phone = state.phone.as_ref().filter(|_| ready);
    // Pictures need the network; Bluetooth is too slow for them.
    let pictures = phone.is_some_and(|p| p.link == Link::Network);
    let status = match state.health.status {
        Status::Loading => text("tray.starting", ""),
        Status::Error => text("tray.error", ""),
        Status::Ready => state.status.text.clone(),
    };

    let mut items = if ready { pressing(state) } else { Vec::new() };
    if !items.is_empty() {
        items.push(Item::Separator);
    }
    let share = state.settings.is_on(Switch::ShareClipboard);
    let notices: &[&str] = if state.settings.laptop_notify_available {
        &[
            "phoneNotifications",
            "transferNotices",
            "laptopNotifications",
        ]
    } else {
        &["phoneNotifications", "transferNotices"]
    };
    items.extend([
        Item::Status(status),
        Item::Separator,
        button("open", "tray.open", true),
        button("send", "tray.send", phone.is_some()),
        button("screen", "tray.showScreen", pictures),
        Item::Check {
            id: "camera",
            label: text("tray.useCamera", ""),
            enabled: pictures,
            on: camera_wanted(state),
        },
        button("pair", "tray.pair", ready),
        Item::Separator,
        submenu(
            state,
            "tray.clipboardGroup",
            &["shareClipboard"],
            Some(button("history", "tray.history", ready && share)),
        ),
        submenu(state, "tray.notifications", notices, None),
        submenu(
            state,
            "tray.connections",
            &["wifiUsb", "secondPlayer"],
            None,
        ),
        Item::Separator,
        button("check", "tray.check", ready),
        button("settings", "tray.settings", true),
        button("quit", "tray.quit", true),
    ]);
    items
}

/// What the row `id` does, given the state the menu was drawn from.
pub fn action(id: &str, state: &Snapshot) -> Option<Action> {
    let facing = state.camera.facing;
    if let Some((_, key, _)) = SWITCHES.into_iter().find(|s| s.0 == id) {
        let on = !state.settings.is_on(key);
        return Some(Action::Run(Command::SetSwitch { key, on }));
    }
    let open = |what| Action::Run(Command::OpenLink { what });
    let camera_off = Action::Run(Command::CameraLive { on: false, facing });
    Some(match id {
        "stopViewing" => Action::Run(Command::StopViewing),
        "stopCamera" => camera_off,
        "transfers" => Action::Run(Command::ShowTransfers),
        "install" => Action::Run(Command::InstallUpdate),
        "later" => Action::Run(Command::UpdateLater),
        "skip" => Action::Run(Command::UpdateSkip),
        "fixNetwork" => open(Target::Log),
        "fixFirewall" => Action::Run(Command::AllowFirewall),
        "fixBluetooth" => open(Target::Bluetooth),
        "fixAdmin" => Action::Run(Command::RestartAsAdministrator),
        "open" => Action::Open(None),
        "send" => Action::Run(Command::SendFiles { paths: Vec::new() }),
        "screen" => Action::OpenAndRun("screen", Command::Mirror { on: true }),
        "camera" if camera_wanted(state) => camera_off,
        "camera" => Action::OpenAndRun("camera", Command::CameraLive { on: true, facing }),
        "pair" => Action::Open(Some("devices/pair")),
        "history" => Action::Run(Command::ShowClipboard),
        "check" => Action::Run(Command::CheckUpdates),
        "settings" => Action::Open(Some("settings")),
        "quit" => Action::Quit,
        _ => return None,
    })
}

/// The viewer while someone views this screen, else the status line; Windows cuts a tooltip at 63.
pub fn tooltip(state: &Snapshot) -> String {
    let line = match &state.screen.viewer {
        Some(viewer) => text("screen.viewing", viewer),
        None => state.status.text.clone(),
    };
    match line.is_empty() {
        true => "Edgepad".into(),
        false => line.chars().take(63).collect(),
    }
}

/// The marks on the tray icon, where the old app puts them.
#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Dots {
    /// Bottom right.
    pub connected: bool,
    /// Top left and larger: someone is looking at this screen.
    pub viewed: bool,
    /// Top right.
    pub update: bool,
}

/// Paints the dots over an RGBA icon, each with a ring of the taskbar's shade around it.
pub fn mark_icon(rgba: &mut [u8], width: u32, dots: Dots, dark: bool) {
    let w = width as f32;
    let size = (w * 0.42).max(4.0);
    let large = size * 1.35;
    let (danger, accent, ring) = match dark {
        true => ([0xFF, 0x69, 0x61], [0x4D, 0xA3, 0xFF], [0, 0, 0]),
        false => ([0xD7, 0x00, 0x15], [0x00, 0x68, 0xD6], [255, 255, 255]),
    };
    let spots = [
        (
            dots.connected,
            w - size / 2.0,
            w - size / 2.0,
            size,
            [0x22, 0xA5, 0x59],
        ),
        (dots.viewed, large / 2.0, large / 2.0, large, danger),
        (dots.update, w - size / 2.0, size / 2.0, size, accent),
    ];
    for (_, cx, cy, across, colour) in spots.into_iter().filter(|s| s.0) {
        let radius = across / 2.0;
        for (i, pixel) in rgba.as_chunks_mut::<4>().0.iter_mut().enumerate() {
            let x = (i as u32 % width) as f32 + 0.5 - cx;
            let y = (i as u32 / width) as f32 + 0.5 - cy;
            let from_centre = (x * x + y * y).sqrt();
            let paint = match from_centre {
                d if d <= radius => colour,
                d if d <= radius + 1.2 => ring,
                _ => continue,
            };
            *pixel = [paint[0], paint[1], paint[2], 0xFF];
        }
    }
}
