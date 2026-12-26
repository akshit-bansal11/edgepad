//! The settings search, the last-heard text and the languages' names.
#![cfg(windows)]

use std::collections::BTreeMap;

use edgepad_gui::format::heard;
use edgepad_gui::pages::settings::{matching, LANGUAGES};
use edgepad_gui::pages::table;

fn rows() -> Vec<(String, u8)> {
    vec![("Start with Windows".into(), 1), ("Drop circle".into(), 2)]
}

fn kept(needle: &str) -> Vec<u8> {
    let found = matching(needle, "General", rows());
    found.into_iter().map(|row| row.1).collect()
}

#[test]
fn the_search_keeps_matching_rows_and_all_of_a_matching_group() {
    assert_eq!(kept(""), [1, 2]);
    assert_eq!(kept("  DROP "), [2]);
    assert_eq!(kept("gener"), [1, 2]);
    assert!(kept("zzz").is_empty());
}

#[test]
fn last_heard_is_the_time_today_and_the_date_before_midnight() {
    // 4 October 2024, 00:00 UTC.
    let midnight = 1_728_000_000;
    let said = |at, now| heard("en", Some("UTC"), "never", at, now);
    assert_eq!(said(None, midnight), "never");

    let today = said(Some(midnight), midnight + 86_399);
    assert!(today.contains("12:00"), "{today}");

    let yesterday = said(Some(midnight - 1), midnight);
    assert!(yesterday.contains("Oct"), "{yesterday}");
    assert!(yesterday.contains('3'), "{yesterday}");
    assert!(!yesterday.contains(':'), "{yesterday}");
}

#[test]
fn every_language_has_a_file_and_a_name() {
    for (code, name) in LANGUAGES {
        assert_eq!(table(code, &BTreeMap::new())["common.language"], code);
        assert!(!name.is_empty(), "{code}");
    }
}
