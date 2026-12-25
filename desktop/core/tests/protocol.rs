//! The fixtures in desktop/protocol are the contract with the C# engine.

use std::fs;
use std::path::Path;

use edgepad_core::protocol::{read_frame, write_json, Frame, Message, TO_APP_CAP, TO_ENGINE_CAP};
use serde_json::Value;

#[test]
fn every_fixture_round_trips() {
    let folder = Path::new(env!("CARGO_MANIFEST_DIR")).join("../protocol");
    let mut count = 0;
    for entry in fs::read_dir(folder).unwrap() {
        let path = entry.unwrap().path();
        let json = fs::read_to_string(&path).unwrap();
        let message: Message =
            serde_json::from_str(&json).unwrap_or_else(|e| panic!("{}: {e}", path.display()));
        assert_eq!(
            serde_json::to_value(&message).unwrap(),
            serde_json::from_str::<Value>(&json).unwrap(),
            "{}",
            path.display()
        );
        count += 1;
    }
    assert!(count > 50, "only {count} fixtures");
}

fn frame(kind: u8, length: u32, payload: &[u8]) -> Vec<u8> {
    let mut out = vec![kind];
    out.extend_from_slice(&length.to_le_bytes());
    out.extend_from_slice(payload);
    out
}

#[test]
fn a_frame_round_trips() {
    let mut wire = Vec::new();
    write_json(&mut wire, b"{}").unwrap();
    let read = read_frame(&mut wire.as_slice(), TO_APP_CAP).unwrap();
    assert_eq!(read, Frame::Json(b"{}".to_vec()));
}

#[test]
fn a_video_frame_is_taken_apart() {
    let mut payload = vec![3, 1];
    payload.extend_from_slice(&7u64.to_le_bytes());
    payload.extend_from_slice(&[9, 9]);
    let wire = frame(2, 12, &payload);
    let read = read_frame(&mut wire.as_slice(), TO_APP_CAP).unwrap();
    let expected = Frame::Video {
        stream: 3,
        key: true,
        time_us: 7,
        data: vec![9, 9],
    };
    assert_eq!(read, expected);
}

#[test]
fn broken_frames_are_refused() {
    let broken = [
        ("kind 0", frame(0, 1, b"x")),
        ("kind 3", frame(3, 1, b"x")),
        ("empty", frame(1, 0, b"")),
        ("over the cap", frame(1, TO_APP_CAP as u32 + 1, b"")),
        ("absurd length", frame(1, u32::MAX, b"")),
        ("cut header", vec![1, 2, 0]),
        ("cut payload", frame(1, 10, b"abc")),
        ("short video", frame(2, 3, b"\x02\x00\x00")),
        ("video stream 9", frame(2, 10, &[9; 10])),
        ("video over its cap", frame(2, 3 * 1024 * 1024, b"")),
    ];
    for (name, wire) in broken {
        assert!(
            read_frame(&mut wire.as_slice(), TO_APP_CAP).is_err(),
            "{name}"
        );
    }
    let too_big = vec![b'x'; TO_ENGINE_CAP + 1];
    assert!(write_json(&mut Vec::new(), &too_big).is_err());
    assert!(write_json(&mut Vec::new(), b"").is_err());
}

#[test]
fn broken_messages_are_refused_and_extra_fields_are_not() {
    for json in [
        "",
        "[]",
        "{}",
        r#"{"m":"reboot"}"#,
        r#"{"m":"answer","id":-1,"ok":true}"#,
        r#"{"m":"update","key":"nothing","value":1}"#,
        r#"{"m":"update","key":"screen","value":{"mirroring":"yes"}}"#,
        r#"{"m":"state","state":{}}"#,
        &"[".repeat(100_000),
    ] {
        assert!(serde_json::from_str::<Message>(json).is_err(), "{json:.60}");
    }
    let extra = r#"{"m":"show","page":"home","later":{"a":1}}"#;
    assert!(serde_json::from_str::<Message>(extra).is_ok());
}
