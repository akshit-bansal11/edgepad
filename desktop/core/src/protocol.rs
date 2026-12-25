//! The frames and messages between the C# engine and this app, over stdin and stdout.
//! `kind: u8`, `length: u32` little endian, then the payload. `desktop/protocol/*.json` is the contract.

use std::collections::BTreeMap;
use std::io::{self, Read, Write};

use serde::{Deserialize, Serialize};

use crate::{Command, Snapshot, Update, VideoState};

pub const PROTOCOL: u32 = 1;
/// The most the engine may send in one JSON frame.
pub const TO_APP_CAP: usize = 8 * 1024 * 1024;
/// The most the app may send.
pub const TO_ENGINE_CAP: usize = 1024 * 1024;
const VIDEO_HEADER: usize = 10;
const VIDEO_CAP: usize = 2 * 1024 * 1024 + VIDEO_HEADER;
const JSON: u8 = 1;
const VIDEO: u8 = 2;

#[derive(Debug, PartialEq)]
pub enum Frame {
    Json(Vec<u8>),
    Video {
        /// 2 is the phone's screen, 3 its camera.
        stream: u8,
        key: bool,
        /// As it came: stream, flags, time in microseconds, then the unit. The page takes it like this.
        payload: Vec<u8>,
    },
}

fn bad(why: &str) -> io::Error {
    io::Error::new(io::ErrorKind::InvalidData, why)
}

/// One frame, refusing an unknown kind, an empty one and one over its cap before reading it.
pub fn read_frame(input: &mut impl Read, cap: usize) -> io::Result<Frame> {
    let mut header = [0u8; 5];
    input.read_exact(&mut header)?;
    let [kind, a, b, c, d] = header;
    let length = u32::from_le_bytes([a, b, c, d]) as usize;
    let cap = match kind {
        JSON => cap,
        VIDEO => VIDEO_CAP,
        _ => return Err(bad("unknown kind of frame")),
    };
    if length == 0 || length > cap {
        return Err(bad("frame length"));
    }
    let mut payload = vec![0; length];
    input.read_exact(&mut payload)?;
    if kind == JSON {
        return Ok(Frame::Json(payload));
    }
    if length < VIDEO_HEADER || !matches!(payload[0], 2 | 3) {
        return Err(bad("video frame"));
    }
    Ok(Frame::Video {
        stream: payload[0],
        key: payload[1] & 1 == 1,
        payload,
    })
}

pub fn write_json(output: &mut impl Write, payload: &[u8]) -> io::Result<()> {
    if payload.is_empty() || payload.len() > TO_ENGINE_CAP {
        return Err(bad("frame length"));
    }
    let length = u32::try_from(payload.len()).map_err(|_| bad("frame length"))?;
    let mut frame = Vec::with_capacity(5 + payload.len());
    frame.push(JSON);
    frame.extend_from_slice(&length.to_le_bytes());
    frame.extend_from_slice(payload);
    output.write_all(&frame)?;
    output.flush()
}

/// Either way; `m` says which. Unknown fields are ignored, an unknown `m` is not.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(tag = "m", rename_all = "camelCase")]
pub enum Message {
    Hello {
        protocol: u32,
        version: String,
        /// The engine's hello carries these two; the app's does not.
        #[serde(default, skip_serializing_if = "Option::is_none")]
        rtl: Option<bool>,
        #[serde(default, skip_serializing_if = "Option::is_none")]
        strings: Option<BTreeMap<String, String>>,
    },
    State {
        state: Box<Snapshot>,
    },
    Update(Update),
    /// Where one of the phone's pictures stands.
    Video(VideoState),
    Strings {
        rtl: bool,
        strings: BTreeMap<String, String>,
    },
    Show {
        page: Option<String>,
    },
    Quit,
    Command {
        id: u32,
        command: Command,
    },
    Answer {
        id: u32,
        ok: bool,
        error: Option<String>,
    },
}

/// The pages the engine may ask for. The name goes into the window's address, so only these pass.
pub fn page(name: &str) -> Option<&'static str> {
    ["home", "files", "devices", "settings", "screen", "camera"]
        .into_iter()
        .find(|p| *p == name)
}
