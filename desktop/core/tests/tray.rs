use std::fs;
use std::path::Path;

use edgepad_core::*;

fn state(scenario: Scenario) -> Snapshot {
    SampleEngine::new(scenario).subscribe().0
}

fn line(item: &Item) -> String {
    let off = |enabled: &bool| if *enabled { "" } else { " (off)" };
    match item {
        Item::Status(label) => label.clone(),
        Item::Button { label, enabled, .. } => format!("{label}{}", off(enabled)),
        Item::Check {
            label, enabled, on, ..
        } => format!("{label} [{}]{}", if *on { "x" } else { " " }, off(enabled)),
        Item::Submenu { label, items } => {
            let inner: Vec<String> = items.iter().map(line).collect();
            format!("{label} > {}", inner.join(" | "))
        }
        Item::Separator => "-".into(),
    }
}

fn lines(state: &Snapshot) -> Vec<String> {
    menu(state).iter().map(line).collect()
}

#[test]
fn connected() {
    assert_eq!(
        lines(&state(Scenario::Connected)),
        [
            "Transfers",
            "-",
            "Connected to Pixel 8",
            "-",
            "Open Edgepad",
            "Send a file to the phone…",
            "Show phone screen",
            "Use phone camera [ ]",
            "Pair a phone",
            "-",
            "Clipboard > Share clipboard [x] | Clipboard history",
            "Notifications > Show phone notifications [x] | \
             Show file transfer notifications [x] | \
             Send laptop notifications to phone [ ]",
            "Connections > Wi-Fi and USB connections [x] | Second phone joins as player 2 [x]",
            "-",
            "Check for updates now",
            "Settings",
            "Quit Edgepad",
        ]
    );
}

#[test]
fn a_viewer_is_at_the_top() {
    let lines = lines(&state(Scenario::Viewed));
    assert_eq!(lines[0], "Stop viewing: Pixel 8");
}

#[test]
fn what_needs_attention_is_at_the_top() {
    assert_eq!(
        lines(&state(Scenario::Attention))[..10],
        [
            "Stop viewing: Pixel 8",
            "Stop phone camera",
            "Transfers",
            "Update available: 6.0.1 > Install Edgepad 6.0.1 | Later | Skip this version",
            "Wi-Fi and USB",
            "Allow through Windows Firewall…",
            "Open Bluetooth settings",
            "Restart as administrator",
            "-",
            "Connected to Pixel 8",
        ]
    );
}

#[test]
fn an_update_being_installed_cannot_be_clicked() {
    let mut state = state(Scenario::Attention);
    state.alerts.update.as_mut().unwrap().installing = true;
    assert!(lines(&state).contains(
        &"Update available: 6.0.1 > Install Edgepad 6.0.1 (off) | Later (off) | \
          Skip this version (off)"
            .to_string()
    ));
}

#[test]
fn without_a_phone() {
    for (scenario, status) in [
        (Scenario::Empty, "Waiting for a phone"),
        (Scenario::Disconnected, "Waiting for a phone"),
        (Scenario::Loading, "Starting"),
        (Scenario::Error, "Edgepad has a problem"),
    ] {
        let lines = lines(&state(scenario));
        assert_eq!(lines[0], status);
        assert!(lines.contains(&"Send a file to the phone… (off)".to_string()));
    }
}

#[test]
fn over_bluetooth_there_are_no_pictures() {
    let mut state = state(Scenario::Connected);
    state.phone.as_mut().unwrap().link = Link::Bluetooth;
    let lines = lines(&state);
    assert!(lines.contains(&"Show phone screen (off)".to_string()));
    assert!(lines.contains(&"Use phone camera [ ] (off)".to_string()));
}

fn check(items: &[Item], state: &Snapshot, pages: &str, switches: &mut u32) {
    for item in items {
        match item {
            Item::Button { id, .. } => assert!(action(id, state).is_some(), "{id}"),
            Item::Check { id, .. } => {
                assert!(action(id, state).is_some(), "{id}");
                // The camera is a button on its page, not a stored setting.
                if *id != "camera" {
                    let Some(Action::Run(Command::SetSwitch { key, .. })) = action(id, state)
                    else {
                        panic!("{id} is not a switch");
                    };
                    let name = format!("Switch::{key:?}");
                    assert!(pages.contains(&name), "{id} is not in the app");
                    *switches += 1;
                }
            }
            Item::Submenu { items, .. } => check(items, state, pages, switches),
            Item::Status(_) | Item::Separator => {}
        }
    }
}

#[test]
fn every_row_does_something_and_every_switch_is_in_the_app_too() {
    let folder = Path::new(env!("CARGO_MANIFEST_DIR")).join("../gui/src");
    let pages: String = fs::read_dir(folder.join("pages"))
        .unwrap()
        .map(|entry| entry.unwrap().path())
        .chain([folder.join("pages.rs")])
        .map(|path| fs::read_to_string(path).unwrap())
        .collect();
    let state = state(Scenario::Attention);
    let mut switches = 0;
    check(&menu(&state), &state, &pages, &mut switches);
    assert_eq!(switches, 6);
}

#[test]
fn a_switch_click_flips_it() {
    assert_eq!(
        action("shareClipboard", &state(Scenario::Connected)),
        Some(Action::Run(Command::SetSwitch {
            key: Switch::ShareClipboard,
            on: false
        }))
    );
}

#[test]
fn the_dots_are_in_their_corners() {
    let blank = vec![0u8; 16 * 16 * 4];
    let mut icon = blank.clone();
    mark_icon(&mut icon, 16, Dots::default(), true);
    assert_eq!(icon, blank);
    let at = |x: usize, y: usize| (y * 16 + x) * 4;
    let all = Dots {
        connected: true,
        viewed: true,
        update: true,
    };
    mark_icon(&mut icon, 16, all, true);
    assert_eq!(icon[at(12, 12)..][..4], [0x22, 0xA5, 0x59, 0xFF]);
    assert_eq!(icon[at(4, 4)..][..4], [0xFF, 0x69, 0x61, 0xFF]);
    assert_eq!(icon[at(12, 3)..][..4], [0x4D, 0xA3, 0xFF, 0xFF]);
}
