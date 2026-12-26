//! The queue of pictures and the capture files.

use std::fs;

use edgepad_core::{Gate, Verdict, Writing};

#[test]
fn nothing_passes_before_a_key_frame_and_it_is_asked_for_once() {
    let mut gate = Gate::default();
    assert_eq!(gate.offer(false), Verdict::Ask);
    assert_eq!(gate.offer(false), Verdict::Drop);
    assert_eq!(gate.offer(true), Verdict::Pass);
}

#[test]
fn a_third_unit_is_dropped_and_so_is_all_up_to_the_next_key_frame() {
    let mut gate = Gate::default();
    assert_eq!(gate.offer(true), Verdict::Pass);
    assert_eq!(gate.offer(false), Verdict::Pass);
    assert_eq!(gate.offer(false), Verdict::Ask);
    gate.taken();
    assert_eq!(gate.offer(false), Verdict::Drop);
    assert_eq!(gate.offer(true), Verdict::Pass);
    gate.taken();
    assert_eq!(gate.offer(false), Verdict::Pass);
}

#[test]
fn a_capture_never_writes_over_another() {
    let folder = std::env::temp_dir().join(format!("edgepad-captures-{}", std::process::id()));
    let take = |data: &[u8]| {
        let mut writing = Writing::start(&folder, "Edgepad photo", "jpg").unwrap();
        writing.write(data).unwrap();
        writing.finish().unwrap()
    };
    let first = take(b"one");
    let second = take(b"two");
    assert_eq!(first.file_name().unwrap(), "Edgepad photo.jpg");
    assert_eq!(second.file_name().unwrap(), "Edgepad photo (2).jpg");
    assert_eq!(fs::read(&first).unwrap(), b"one");

    let empty = Writing::start(&folder, "Edgepad video", "mp4").unwrap();
    assert!(empty.finish().is_err());
    assert_eq!(
        fs::read_dir(&folder).unwrap().count(),
        2,
        "no temporary file stays"
    );
    fs::remove_dir_all(folder).unwrap();
}
