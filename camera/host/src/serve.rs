//! `edgepad-camera-host.exe`: holds "Edgepad Camera" from its start until its input ends, and shows
//! in it what Edgepad sends. Both ways a frame is `kind: u8`, `length: u32` little endian, payload;
//! kind 1 is one JSON object, kind 2 one H.264 unit behind stream, flags and time in microseconds.

use std::io::{self, Read, Write};
use std::process::ExitCode;
use std::time::{Duration, Instant};

use crate::decode::MAX_UNIT;
use crate::{Need, Status, Turn, Webcam, status};

const JSON: u8 = 1;
const VIDEO: u8 = 2;
const VIDEO_HEADER: usize = 10;
const VIDEO_CAP: usize = MAX_UNIT + VIDEO_HEADER;
/// The most that may come in one JSON frame.
const JSON_CAP: usize = 8 * 1024 * 1024;
const COUNTED: Duration = Duration::from_secs(60);

#[derive(Debug, PartialEq)]
enum Frame {
    Json(Vec<u8>),
    Video(Vec<u8>),
}

/// What Edgepad may ask. It writes exactly these bytes, so no JSON reader is needed.
#[derive(Debug, PartialEq)]
enum Told {
    Mirror(bool),
    /// No more pictures: the camera's own placeholder follows by itself.
    Off,
}

fn told(payload: &[u8]) -> Option<Told> {
    match payload {
        br#"{"type":"mirror","on":true}"# => Some(Told::Mirror(true)),
        br#"{"type":"mirror","on":false}"# => Some(Told::Mirror(false)),
        br#"{"type":"off"}"# => Some(Told::Off),
        _ => None,
    }
}

/// One frame, refusing an unknown kind, an empty one and one over its cap before reading it.
fn read_frame(input: &mut impl Read) -> io::Result<Frame> {
    let bad = |why: &str| io::Error::new(io::ErrorKind::InvalidData, why);
    let mut header = [0u8; 5];
    input.read_exact(&mut header)?;
    let [kind, a, b, c, d] = header;
    let length = u32::from_le_bytes([a, b, c, d]) as usize;
    let cap = match kind {
        JSON => JSON_CAP,
        VIDEO => VIDEO_CAP,
        _ => return Err(bad("unknown kind of frame")),
    };
    if length == 0 || length > cap || (kind == VIDEO && length < VIDEO_HEADER) {
        return Err(bad("frame length"));
    }
    let mut payload = vec![0; length];
    input.read_exact(&mut payload)?;
    Ok(if kind == JSON {
        Frame::Json(payload)
    } else {
        Frame::Video(payload)
    })
}

/// Any thread: the lock on stdout keeps frames whole.
fn say(json: &str) {
    let Ok(length) = u32::try_from(json.len()) else {
        return;
    };
    let mut out = io::stdout().lock();
    // Nobody left to tell means the input ends too.
    let _ = out
        .write_all(&[JSON])
        .and_then(|()| out.write_all(&length.to_le_bytes()))
        .and_then(|()| out.write_all(json.as_bytes()))
        .and_then(|()| out.flush());
}

fn failed(why: &str) -> String {
    let why: String = why
        .chars()
        .filter(|c| !c.is_control() && !matches!(c, '"' | '\\'))
        .take(200)
        .collect();
    format!(r#"{{"type":"failed","why":"{why}"}}"#)
}

/// Waits for the end of the input, with no camera to show anything in.
fn idle(input: &mut impl Read, why: &str) -> ExitCode {
    say(why);
    while read_frame(input).is_ok() {}
    ExitCode::SUCCESS
}

/// The program: runs until the input ends.
pub fn serve() -> ExitCode {
    let mut input = io::stdin().lock();
    match status() {
        Status::Unsupported => return idle(&mut input, r#"{"type":"unsupported"}"#),
        Status::NotInstalled | Status::OtherVersion => {
            return idle(&mut input, r#"{"type":"notInstalled"}"#);
        }
        Status::Ready => {}
    }
    let webcam = match Webcam::by_picture(|used| {
        say(if used {
            r#"{"type":"inUse","on":true}"#
        } else {
            r#"{"type":"inUse","on":false}"#
        });
    }) {
        Ok(webcam) => webcam,
        Err(e) => {
            say(&failed(&e.message()));
            return ExitCode::FAILURE;
        }
    };
    say(r#"{"type":"ready"}"#);
    // A key frame is on its way.
    let mut asked = false;
    let (mut since, mut units) = (Instant::now(), 0u64);
    while let Ok(frame) = read_frame(&mut input) {
        match frame {
            Frame::Json(payload) => match told(&payload) {
                Some(Told::Mirror(on)) => webcam.mirror(on),
                Some(Told::Off) => {
                    webcam.lost();
                    asked = false;
                }
                None => {}
            },
            Frame::Video(payload) => {
                let Some((&[_, flags, time @ ..], unit)) =
                    payload.split_first_chunk::<VIDEO_HEADER>()
                else {
                    break;
                };
                let key = flags & 1 == 1;
                if key {
                    asked = false;
                }
                units += 1;
                // The phone sends the picture upright already.
                let need = webcam.push(unit, key, u64::from_le_bytes(time), Turn::None);
                if need == Need::KeyFrame && !asked {
                    asked = true;
                    say(r#"{"type":"keyframe"}"#);
                }
            }
        }
        if since.elapsed() >= COUNTED {
            // Edgepad logs this line: where pictures are lost or late shows here.
            eprintln!(
                "{units} units in, {} pictures out since the last line",
                webcam.take_shown()
            );
            (since, units) = (Instant::now(), 0);
        }
    }
    // It goes with the process if it will not go now.
    let _ = webcam.stop();
    ExitCode::SUCCESS
}

#[cfg(test)]
mod tests {
    use super::*;

    fn frame(kind: u8, payload: &[u8]) -> Vec<u8> {
        let mut out = vec![kind];
        out.extend_from_slice(&(payload.len() as u32).to_le_bytes());
        out.extend_from_slice(payload);
        out
    }

    #[test]
    fn frames_are_read_and_bad_ones_refused() {
        let read = |bytes: &[u8]| read_frame(&mut &bytes[..]);
        assert_eq!(read(&frame(1, b"{}")).unwrap(), Frame::Json(b"{}".to_vec()));
        let unit = [3, 1, 0, 0, 0, 0, 0, 0, 0, 0, 7];
        assert_eq!(read(&frame(2, &unit)).unwrap(), Frame::Video(unit.to_vec()));
        assert!(read(&frame(3, b"{}")).is_err());
        assert!(read(&frame(1, b"")).is_err());
        assert!(read(&frame(2, &unit[..9])).is_err());
        // Refused by its length alone, before anything is read or set aside.
        assert!(read(&[2, 255, 255, 255, 255]).is_err());
    }

    #[test]
    fn only_the_three_messages_are_heard() {
        assert_eq!(
            told(br#"{"type":"mirror","on":true}"#),
            Some(Told::Mirror(true))
        );
        assert_eq!(told(br#"{"type":"off"}"#), Some(Told::Off));
        assert_eq!(told(br#"{"type":"quit"}"#), None);
    }

    #[test]
    fn a_reason_cannot_break_the_message() {
        assert_eq!(failed("a\"b\\c\n"), r#"{"type":"failed","why":"abc"}"#);
    }
}
