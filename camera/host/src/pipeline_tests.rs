//! H.264 in, fitted pictures out, through the real decoder.

use std::sync::mpsc::{Receiver, channel};
use std::time::{Duration, Instant};

use windows::Win32::System::ProcessStatus::{GetProcessMemoryInfo, PROCESS_MEMORY_COUNTERS};
use windows::Win32::System::Threading::GetCurrentProcess;

use crate::encoder::{BASELINE, HIGH, MAIN, Unit, encode};
use crate::fit::Turn;
use crate::player::{Need, Player};

fn player() -> (Player, Receiver<Vec<u8>>) {
    let (send, frames) = channel();
    let player = Player::new(1280, 720, move |frame, _, _| {
        let _ = send.send(frame.to_vec());
    })
    .unwrap();
    (player, frames)
}

/// Pushes one unit and waits for what comes of it, as a sender no faster than the decoder.
#[track_caller]
fn show(player: &Player, frames: &Receiver<Vec<u8>>, unit: &Unit, turn: Turn) -> Vec<u8> {
    assert_eq!(
        player.push(&unit.data, unit.key, unit.time_us, turn),
        Need::Nothing
    );
    // One unit in, one picture out: a decoder that holds pictures back fails here.
    let got = frames.recv_timeout(Duration::from_secs(5));
    got.expect("a picture")
}

fn luma(frame: &[u8], x: usize, y: usize) -> u8 {
    frame[y * 1280 + x]
}

#[test]
fn every_profile_and_size_decodes_with_the_picture_in_place() {
    for profile in [BASELINE, MAIN, HIGH] {
        for (width, height) in [(1280, 720), (1920, 1080)] {
            let units = encode(profile, width, height, 30).unwrap();
            let (player, frames) = player();
            let mut last = Vec::new();
            for unit in &units {
                last = show(&player, &frames, unit, Turn::None);
            }
            assert_eq!(units.len(), 30);
            assert!(luma(&last, 320, 180) > 200, "{profile} {width}x{height}");
            assert!(luma(&last, 960, 540) < 120, "{profile} {width}x{height}");
            // 1080p is stored as 1088 rows: the eight extra ones must not show up.
            assert!((60..120).contains(&luma(&last, 640, 719)));
            let figures = player.figures();
            println!(
                "RUNNER profile {profile} {width}x{height}: {:?} a picture, hardware {}",
                figures.decode_time / figures.pictures as u32,
                figures.hardware
            );
        }
    }
}

#[test]
fn an_upright_phone_stands_in_the_middle_and_turns_are_applied() {
    let units = encode(HIGH, 720, 1280, 5).unwrap();
    let (player, frames) = player();
    let frame = show(&player, &frames, &units[0], Turn::None);
    assert_eq!((luma(&frame, 430, 360), luma(&frame, 850, 360)), (16, 16));
    assert!(luma(&frame, 540, 180) > 200);
    assert!(luma(&frame, 740, 540) < 120);

    let units = encode(MAIN, 1280, 720, 4).unwrap();
    for (turn, (x, y)) in [
        (Turn::None, (320, 180)),
        (Turn::Quarter, (740, 180)),
        (Turn::Half, (960, 540)),
        (Turn::ThreeQuarters, (540, 540)),
    ] {
        let (player, frames) = self::player();
        let frame = show(&player, &frames, &units[0], turn);
        assert!(luma(&frame, x, y) > 200, "{turn:?}");
    }
}

#[test]
fn a_change_of_size_in_the_middle_is_followed() {
    let wide = encode(HIGH, 1280, 720, 8).unwrap();
    let tall = encode(HIGH, 720, 1280, 8).unwrap();
    let big = encode(HIGH, 1920, 1080, 8).unwrap();
    let (player, frames) = player();
    for (units, bar) in [(&wide, false), (&tall, true), (&big, false), (&tall, true)] {
        for unit in units.iter() {
            let frame = show(&player, &frames, unit, Turn::None);
            assert_eq!(luma(&frame, 100, 100) == 16, bar);
        }
    }
}

#[test]
fn a_broken_unit_asks_for_a_key_frame_and_recovers_at_it() {
    let units = encode(MAIN, 1280, 720, 6).unwrap();
    let (player, frames) = player();
    show(&player, &frames, &units[0], Turn::None);
    assert_eq!(player.push(&[9; 100], false, 1, Turn::None), Need::KeyFrame);
    for unit in &units[1..] {
        assert_eq!(
            player.push(&unit.data, false, 2, Turn::None),
            Need::KeyFrame
        );
    }
    assert!(frames.try_recv().is_err(), "nothing shown while waiting");
    show(&player, &frames, &units[0], Turn::None);
    assert_eq!(player.lost(), Need::KeyFrame);
    show(&player, &frames, &units[0], Turn::None);

    // Damage the decoder alone can see: a key frame cut short. Whatever it makes of it, the
    // next good key frame must show.
    let half = &units[0].data[..units[0].data.len() / 2];
    player.push(half, true, 3, Turn::None);
    std::thread::sleep(Duration::from_millis(500));
    player.lost();
    while frames.try_recv().is_ok() {}
    let frame = show(&player, &frames, &units[0], Turn::None);
    assert!(luma(&frame, 320, 180) > 200);
}

#[test]
fn a_sender_faster_than_the_decoder_never_builds_up_delay() {
    let units = encode(HIGH, 1920, 1080, 30).unwrap();
    let (player, frames) = player();
    let mut asked = false;
    for unit in units.iter().cycle().take(600) {
        asked |= player.push(&unit.data, unit.key, unit.time_us, Turn::None) == Need::KeyFrame;
    }
    assert!(asked);
    // Whatever was waiting is at most two units: it is all out almost at once.
    let start = Instant::now();
    let mut late = 0;
    while frames.recv_timeout(Duration::from_millis(500)).is_ok() {
        late += 1;
        assert!(start.elapsed() < Duration::from_secs(10));
    }
    println!(
        "{late} pictures read after the flood, {:?}",
        player.figures()
    );
}

fn private_bytes() -> usize {
    let mut counters = PROCESS_MEMORY_COUNTERS::default();
    // SAFETY: our own process and a struct of the size given.
    unsafe {
        GetProcessMemoryInfo(
            GetCurrentProcess(),
            &mut counters,
            size_of::<PROCESS_MEMORY_COUNTERS>() as u32,
        )
        .unwrap();
    }
    counters.PagefileUsage
}

/// Alone in its process (CI runs it by name), so that other tests do not move the figure.
#[test]
#[ignore = "measures process memory; CI runs it on its own"]
fn memory_does_not_grow_over_a_long_run_or_fifty_starts() {
    let units = encode(HIGH, 1280, 720, 30).unwrap();
    let run = |pictures: usize| {
        let (player, frames) = player();
        for unit in units.iter().cycle().take(pictures) {
            show(&player, &frames, unit, Turn::None);
        }
    };
    let grown = |before: usize| private_bytes().saturating_sub(before) >> 20;

    run(300);
    let before = private_bytes();
    run(3000);
    println!("3000 pictures: {} MiB more", grown(before));
    assert!(grown(before) < 40);

    for _ in 0..5 {
        run(3);
    }
    let before = private_bytes();
    for _ in 0..50 {
        run(3);
    }
    println!("50 starts and stops: {} MiB more", grown(before));
    assert!(grown(before) < 40);
}
