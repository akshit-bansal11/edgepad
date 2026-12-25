//! Checks on files the compiler does not read: the texts the pages use and what the page may call.

use std::collections::BTreeMap;
use std::fs;
use std::path::{Path, PathBuf};

use edgepad_core::WebcamState;

fn root() -> PathBuf {
    Path::new(env!("CARGO_MANIFEST_DIR")).join("..")
}

fn read(path: &str) -> String {
    fs::read_to_string(root().join(path)).unwrap_or_else(|e| panic!("{path}: {e}"))
}

fn sources(folder: &Path, out: &mut Vec<String>) {
    for entry in fs::read_dir(folder).unwrap() {
        let path = entry.unwrap().path();
        let ext = path.extension().and_then(|e| e.to_str()).unwrap_or("");
        if path.is_dir() {
            sources(&path, out);
        } else if matches!(ext, "js" | "html" | "rs") {
            out.push(fs::read_to_string(path).unwrap());
        }
    }
}

/// Every quoted `section.name` in the pages and the tray, where `section` is one en.json has.
#[test]
fn every_key_used_exists_and_none_is_left_over() {
    let en: BTreeMap<String, String> = serde_json::from_str(&read("ui/strings/en.json")).unwrap();
    let sections: Vec<&str> = en.keys().filter_map(|k| k.split('.').next()).collect();
    let mut files = Vec::new();
    sources(&root().join("ui"), &mut files);
    sources(&root().join("core/src"), &mut files);
    sources(&root().join("app/src"), &mut files);

    let mut used = Vec::new();
    for source in &files {
        for part in source.split(['\'', '"']) {
            let Some((section, name)) = part.split_once('.') else {
                continue;
            };
            let word = !name.is_empty() && name.chars().all(|c| c.is_ascii_alphanumeric());
            if word && sections.contains(&section) {
                used.push(part.to_string());
            }
        }
        // A key built from pieces would slip past the check above. A name that only ends in t is not t.
        let built = source.match_indices("t(`").any(|(at, _)| {
            !source[..at].ends_with(|c: char| c.is_ascii_alphanumeric() || c == '_')
        });
        assert!(!built, "build no key from pieces");
    }
    let missing: Vec<_> = used.iter().filter(|k| !en.contains_key(*k)).collect();
    assert!(missing.is_empty(), "not in en.json: {missing:?}");
    let unused: Vec<_> = en.keys().filter(|k| !used.contains(k)).collect();
    assert!(unused.is_empty(), "never used: {unused:?}");
}

const COMMANDS: [&str; 12] = [
    "connect",
    "dispatch",
    "remember_page",
    "set_unsaved",
    "video_taken",
    "full_screen",
    "save_photo",
    "record_start",
    "record_write",
    "record_end",
    "show_capture",
    "webcam_setup",
];

/// Every state the webcam can be in has its sentence on the Camera page.
#[test]
fn every_webcam_state_has_its_text() {
    let en: BTreeMap<String, String> = serde_json::from_str(&read("ui/strings/en.json")).unwrap();
    let page = read("ui/pages/camera.js");
    for state in [
        WebcamState::Unsupported,
        WebcamState::NotInstalled,
        WebcamState::OtherVersion,
        WebcamState::SettingUp,
        WebcamState::Refused,
        WebcamState::Failed,
        WebcamState::Restart,
        WebcamState::Ready,
        WebcamState::InUse,
    ] {
        let name = serde_json::to_value(state).unwrap();
        let key = format!("webcam.{}", name.as_str().unwrap());
        assert!(en.contains_key(&key), "{key} is not in en.json");
        assert!(
            page.contains(&format!("'{key}'")),
            "{key} is not on the page"
        );
    }
}

#[test]
fn the_page_may_call_these_commands_and_nothing_else() {
    let capability: serde_json::Value =
        serde_json::from_str(&read("app/capabilities/default.json")).unwrap();
    let allowed: Vec<String> = COMMANDS
        .iter()
        .map(|c| format!("allow-{}", c.replace('_', "-")))
        .collect();
    assert_eq!(capability["permissions"], serde_json::json!(allowed));
    let build = read("app/build.rs");
    let main = read("app/src/main.rs");
    for command in COMMANDS {
        assert!(build.contains(&format!("\"{command}\"")), "{command}");
        assert!(main.contains(command), "{command}");
    }
}
