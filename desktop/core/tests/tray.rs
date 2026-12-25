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
        } => format!(
            "{label} [{}]{}",
            if *on { "x" } else { " " },
            off(enabled)
        ),
        Item::Submenu { label, items } => {
            let inner: Vec<String> = items.iter().map(line).collect();
            format!("{label} > {}", inner.join(" | "))
        }
        Item::Separator => "-".into(),
    }
}

fn lines(scenario: Scenario) -> Vec<String> {
    menu(&state(scenario)).iter().map(line).collect()
}

#[test]
fn connected() {
    assert_eq!(
        lines(Scenario::Connected),
        [
            "1 transfer under way",
            "-",
            "Pixel 8 · Wi-Fi · 82%",
            "Open Edgepad",
            "-",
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
fn what_needs_attention_is_at_the_top() {
    assert_eq!(
        lines(Scenario::Attention)[..10],
        [
            "Stop viewing: Pixel 8",
            "Stop phone camera",
            "1 transfer under way",
            "Update available: 6.0.1 > Install Edgepad 6.0.1 | Later | Skip this version",
            "Wi-Fi and USB: phones may not find this laptop",
            "Allow through Windows Firewall…",
            "Open Bluetooth settings",
            "Restart as administrator",
            "-",
            "Pixel 8 · Wi-Fi · 82%",
        ]
    );
}

#[test]
fn without_a_phone() {
    for (scenario, status) in [
        (Scenario::Empty, "No phone connected"),
        (Scenario::Disconnected, "No phone connected"),
        (Scenario::Loading, "Starting"),
        (Scenario::Error, "Edgepad has a problem"),
    ] {
        let lines = lines(scenario);
        assert_eq!(lines[0], status);
        assert!(lines.contains(&"Send a file to the phone… (off)".to_string()));
    }
}

fn check(items: &[Item], state: &Snapshot, pages: &str, switches: &mut u32) {
    for item in items {
        match item {
            Item::Button { id, .. } => assert!(action(id, state).is_some(), "{id}"),
            Item::Check { id, .. } => {
                assert!(action(id, state).is_some(), "{id}");
                // The camera is a button on its page, not a stored setting.
                if *id != "camera" {
                    assert!(pages.contains(&format!("'{id}'")), "{id} is not in the app");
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
    let folder = Path::new(env!("CARGO_MANIFEST_DIR")).join("../ui/pages");
    let pages: String = ["settings.js", "devices.js"]
        .iter()
        .map(|name| fs::read_to_string(folder.join(name)).unwrap())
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
fn the_dot_is_in_the_bottom_right() {
    let mut icon = vec![0u8; 16 * 16 * 4];
    mark_icon(&mut icon, 16);
    assert_eq!(icon[..4], [0, 0, 0, 0]);
    let at = (13 * 16 + 13) * 4;
    assert_eq!(icon[at..at + 4], [0xFF, 0x69, 0x61, 0xFF]);
}
