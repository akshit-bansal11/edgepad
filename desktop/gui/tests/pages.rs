//! What the Screen, Files and Devices pages work out without a window.
#![cfg(windows)]

use edgepad_core::{Command, Transfer};
use edgepad_gui::pages::devices::{dark_runs, level_key};
use edgepad_gui::pages::files::{facts, why_key, Drops};

#[test]
fn one_drop_of_several_files_is_one_command() {
    let mut drops = Drops::default();
    assert_eq!(drops.hover(), Some(Command::DragOver { over: true }));
    assert_eq!(drops.hover(), None);
    assert!(drops.take().is_empty());
    drops.dropped("a".into());
    drops.dropped("b".into());
    assert_eq!(
        drops.take(),
        [
            Command::DragOver { over: false },
            Command::SendFiles {
                paths: vec!["a".into(), "b".into()]
            },
        ]
    );
    assert!(drops.take().is_empty());
    assert_eq!(drops.cancel(), None);
}

#[test]
fn the_facts_line_says_what_applies() {
    let t = |key: &str| match key {
        "files.count" => "{index} of {total}".to_string(),
        "files.speed" => "{speed}/s".to_string(),
        other => other.to_string(),
    };
    let mut item = Transfer {
        index: 2,
        total: 3,
        ..Transfer::default()
    };
    let running = facts(t, "en", &item);
    assert!(running.contains("2 of 3") && running.ends_with("/s"));
    item.total = 1;
    item.paused = true;
    let paused = facts(t, "en", &item);
    assert!(!paused.contains(" of ") && !paused.contains("/s"));
    assert!(paused.ends_with("files.paused"));
}

#[test]
fn reasons_and_levels_have_their_words() {
    assert_eq!(why_key("linkLost"), Some("why.linkLost"));
    assert_eq!(why_key("something new"), None);
    assert_eq!(level_key(0), "devices.level1");
    assert_eq!(level_key(2), "devices.level2");
    assert_eq!(level_key(3), "devices.level3");
    assert_eq!(dark_runs("0110100"), [(1, 3), (4, 5)]);
}
