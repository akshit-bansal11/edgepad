//! Capture names, a recording's start at a key frame, its stop on leaving, and the tray's icons.
#![cfg(windows)]

use edgepad_gui::capture::{goes_on, parameters, stem, turned, Step, Timeline};
use edgepad_gui::ico;
use egui::{Color32, ColorImage};

const KEY: [u8; 17] = [0, 0, 0, 1, 0x67, 1, 2, 0, 0, 1, 0x68, 3, 0, 0, 1, 0x65, 4];
const DELTA: [u8; 5] = [0, 0, 1, 0x41, 9];

#[test]
fn a_capture_is_named_as_before() {
    let name = stem("photo", [2026, 1, 2, 3, 4, 5]);
    assert_eq!(name, "Edgepad photo 2026-01-02 03-04-05");
}

#[test]
fn the_parameters_are_the_two_sets_alone() {
    let both = [0, 0, 0, 1, 0x67, 1, 2, 0, 0, 0, 1, 0x68, 3];
    assert_eq!(parameters(&KEY), Some(both.to_vec()));
    assert_eq!(parameters(&DELTA), None);
}

#[test]
fn a_recording_starts_at_a_key_frame() {
    let mut line = Timeline::default();
    assert_eq!(line.push(false, 10, &DELTA), Step::Nothing);
    assert!(matches!(line.push(true, 100, &KEY), Step::Open(_)));
    let Step::Write(first) = line.push(false, 133, &DELTA) else {
        panic!("the key frame is written once its length is known");
    };
    assert_eq!((first.key, first.time, first.duration), (true, 0, 330));
    assert_eq!(line.last().map(|s| (s.key, s.time)), Some((false, 330)));
}

#[test]
fn other_parameters_end_a_recording() {
    let mut line = Timeline::default();
    assert!(matches!(line.push(true, 0, &KEY), Step::Open(_)));
    let mut other = KEY;
    other[5] = 7;
    assert_eq!(line.push(true, 33, &other), Step::Changed);
}

#[test]
fn leaving_stops_a_recording() {
    let began = (640, 480, 0);
    assert!(goes_on(true, Some(began), began));
    assert!(!goes_on(false, Some(began), began), "page left or closed");
    assert!(!goes_on(true, None, began), "the picture is gone");
    assert!(!goes_on(true, Some((480, 640, 0)), began), "another size");
}

#[test]
fn a_photo_is_turned_clockwise() {
    let red = Color32::from_rgb(1, 0, 0);
    let blue = Color32::from_rgb(0, 0, 2);
    let image = ColorImage::new([2, 1], vec![red, blue]);
    assert_eq!(turned(&image, 90), (vec![0, 0, 1, 2, 0, 0], 1, 2));
    assert_eq!(turned(&image, 180), (vec![2, 0, 0, 0, 0, 1], 2, 1));
    assert_eq!(turned(&image, 270), (vec![2, 0, 0, 0, 0, 1], 1, 2));
}

#[test]
fn the_shipped_tray_icons_are_read_at_every_scale() {
    let files: [&[u8]; 2] = [
        include_bytes!("../../../windows/src/Edgepad/Assets/tray-dark.ico"),
        include_bytes!("../../../windows/src/Edgepad/Assets/tray-light.ico"),
    ];
    for file in files {
        for (wanted, got) in [(16, 16), (20, 20), (24, 24), (28, 32), (32, 32), (64, 48)] {
            let read = ico::rgba(file, wanted).map(|(rgba, side)| (rgba.len(), side));
            assert_eq!(read, Some(((got * got * 4) as usize, got)), "{wanted}");
        }
    }
}
