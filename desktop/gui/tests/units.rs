//! Writes the test picture as H.264 for the pictures CI takes of the Camera page.
#![cfg(windows)]

#[rustfmt::skip]
#[path = "../../../camera/host/tests/support/encoder.rs"]
mod encoder;

/// Each unit as its length, a byte that says whether it is a key frame, and the unit.
#[test]
fn write_the_test_units() {
    let Ok(path) = std::env::var("EDGEPAD_UNITS") else {
        return;
    };
    let mut out = Vec::new();
    for unit in encoder::encode(encoder::BASELINE, 1280, 720, 30).unwrap() {
        out.extend_from_slice(&(unit.data.len() as u32).to_le_bytes());
        out.push(u8::from(unit.key));
        out.extend_from_slice(&unit.data);
    }
    std::fs::write(path, out).unwrap();
}
