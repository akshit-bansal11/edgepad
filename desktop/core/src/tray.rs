use crate::{text, Command, Link, Problem, Snapshot, Status, Switch};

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
    Quit,
}

/// The switches in the tray, by their id. The app's pages show every one of them too.
const SWITCHES: [(&str, Switch, &str); 6] = [
    (
        "shareClipboard",
        Switch::ShareClipboard,
        "label.shareClipboard",
    ),
    (
        "phoneNotifications",
        Switch::PhoneNotifications,
        "label.phoneNotifications",
    ),
    (
        "transferNotices",
        Switch::TransferNotices,
        "label.transferNotices",
    ),
    (
        "laptopNotifications",
        Switch::LaptopNotifications,
        "label.laptopNotifications",
    ),
    ("wifiUsb", Switch::WifiUsb, "label.wifiUsb"),
    ("secondPlayer", Switch::SecondPlayer, "label.secondPlayer"),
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
    if state.camera.live {
        items.push(button("stopCamera", "tray.stopCamera", true));
    }
    let running = state.files.transfers.len();
    if running > 0 {
        let key = if running == 1 {
            "tray.transfer"
        } else {
            "tray.transfers"
        };
        items.push(Item::Button {
            id: "transfers",
            label: text(key, &running.to_string()),
            enabled: true,
        });
    }
    if let Some(version) = &state.notices.update {
        items.push(Item::Submenu {
            label: text("tray.update", version),
            items: vec![
                Item::Button {
                    id: "install",
                    label: text("label.install", version),
                    enabled: true,
                },
                button("later", "label.later", true),
                button("skip", "label.skip", true),
            ],
        });
    }
    for problem in &state.notices.problems {
        items.push(match problem {
            Problem::Network => button("fixNetwork", "label.fixNetwork", true),
            Problem::Firewall => button("fixFirewall", "label.fixFirewall", true),
            Problem::Bluetooth => button("fixBluetooth", "label.fixBluetooth", true),
            Problem::Admin => button("fixAdmin", "label.fixAdmin", true),
        });
    }
    items
}

pub fn menu(state: &Snapshot) -> Vec<Item> {
    let ready = state.health.status == Status::Ready;
    let phone = state.phone.as_ref().filter(|_| ready);
    let status = match (state.health.status, phone) {
        (Status::Loading, _) => text("tray.starting", ""),
        (Status::Error, _) => text("tray.error", ""),
        (Status::Ready, None) => text("state.noPhone", ""),
        (Status::Ready, Some(phone)) => {
            let link = match phone.link {
                Link::Wifi => "conn.wifi",
                Link::Usb => "conn.usb",
                Link::Bluetooth => "conn.bluetooth",
            };
            format!("{} · {} · {}%", phone.name, text(link, ""), phone.battery)
        }
    };

    let mut items = if ready { pressing(state) } else { Vec::new() };
    if !items.is_empty() {
        items.push(Item::Separator);
    }
    items.extend([
        Item::Status(status),
        button("open", "tray.open", true),
        Item::Separator,
        button("send", "tray.send", phone.is_some()),
        button("screen", "label.showScreen", phone.is_some()),
        Item::Check {
            id: "camera",
            label: text("label.useCamera", ""),
            enabled: phone.is_some(),
            on: state.camera.live,
        },
        button("pair", "label.pair", ready),
        Item::Separator,
        submenu(
            state,
            "label.clipboard",
            &["shareClipboard"],
            Some(button("history", "label.clipboardHistory", ready)),
        ),
        submenu(
            state,
            "label.notifications",
            &[
                "phoneNotifications",
                "transferNotices",
                "laptopNotifications",
            ],
            None,
        ),
        submenu(
            state,
            "label.connections",
            &["wifiUsb", "secondPlayer"],
            None,
        ),
        Item::Separator,
        button("check", "label.checkNow", ready),
        button("settings", "nav.settings", true),
        button("quit", "tray.quit", true),
    ]);
    items
}

/// What the row `id` does, given the state the menu was drawn from.
pub fn action(id: &str, state: &Snapshot) -> Option<Action> {
    let fix = |problem| Action::Run(Command::FixProblem { problem });
    if let Some((_, key, _)) = SWITCHES.into_iter().find(|s| s.0 == id) {
        let on = !state.settings.is_on(key);
        return Some(Action::Run(Command::SetSwitch { key, on }));
    }
    Some(match id {
        "stopViewing" => Action::Run(Command::StopViewing),
        "stopCamera" => Action::Run(Command::CameraLive { on: false }),
        "transfers" => Action::Open(Some("files")),
        "install" => Action::Run(Command::InstallUpdate),
        "later" => Action::Run(Command::LaterUpdate),
        "skip" => Action::Run(Command::SkipUpdate),
        "fixNetwork" => fix(Problem::Network),
        "fixFirewall" => fix(Problem::Firewall),
        "fixBluetooth" => fix(Problem::Bluetooth),
        "fixAdmin" => fix(Problem::Admin),
        "open" => Action::Open(None),
        "send" => Action::OpenAndRun("files", Command::SendFiles { paths: Vec::new() }),
        "screen" => Action::OpenAndRun("screen", Command::Mirror { on: true }),
        "camera" if state.camera.live => Action::Run(Command::CameraLive { on: false }),
        "camera" => Action::OpenAndRun("camera", Command::CameraLive { on: true }),
        "pair" => Action::Open(Some("devices/pair")),
        "history" => Action::Run(Command::ClipboardHistory),
        "check" => Action::OpenAndRun("settings", Command::CheckUpdates),
        "settings" => Action::Open(Some("settings")),
        "quit" => Action::Quit,
        _ => return None,
    })
}

/// Paints the "being viewed" dot over the bottom right corner of an RGBA icon.
pub fn mark_icon(rgba: &mut [u8], width: u32) {
    let radius = width as f32 * 0.22;
    let centre = width as f32 - radius;
    for (i, pixel) in rgba.as_chunks_mut::<4>().0.iter_mut().enumerate() {
        let x = (i as u32 % width) as f32 + 0.5 - centre;
        let y = (i as u32 / width) as f32 + 0.5 - centre;
        if x * x + y * y <= radius * radius {
            *pixel = [0xFF, 0x69, 0x61, 0xFF];
        }
    }
}
