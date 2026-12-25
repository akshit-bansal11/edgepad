//! The phone's pictures on their way to the page: what they say of themselves, and how many may wait.

use serde::{Deserialize, Serialize};

/// The largest side of a picture.
const MAX_SIDE: u32 = 8192;
/// Units sent to the page and not yet taken by it.
const MOST_WAITING: u8 = 2;

/// Where one stream stands.
/// The pictures a page that is gone had up, which the engine is told to close. The camera's stays where it
/// goes on to a webcam.
pub fn closing<'a>(videos: impl Iterator<Item = &'a VideoState>, webcam: bool) -> Vec<u8> {
    videos
        .filter(|v| v.state != Stage::Off && !(webcam && v.stream == crate::CAMERA_STREAM))
        .map(|v| v.stream)
        .collect()
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Stage {
    Live,
    Waiting,
    Locked,
    Asking,
    Lost,
    Off,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
pub struct VideoState {
    /// 2 is the phone's screen, 3 its camera.
    pub stream: u8,
    pub state: Stage,
    /// 0 while the size is not known.
    pub width: u32,
    pub height: u32,
    /// Degrees to turn the picture clockwise: 0, 90, 180 or 270.
    pub turn: u16,
}

impl VideoState {
    pub fn valid(&self) -> bool {
        matches!(self.stream, 2 | 3)
            && self.width <= MAX_SIDE
            && self.height <= MAX_SIDE
            && matches!(self.turn, 0 | 90 | 180 | 270)
    }
}

/// One encoded picture, as the page takes it.
#[derive(Debug, PartialEq)]
pub struct VideoUnit {
    pub stream: u8,
    pub payload: Vec<u8>,
}

#[derive(Debug, PartialEq)]
pub enum Verdict {
    Pass,
    Drop,
    /// Dropped, and a key frame has to be asked for.
    Ask,
}

/// One stream's queue. After a drop nothing passes until a key frame, which needs no picture before it.
#[derive(Debug, Default)]
pub struct Gate {
    waiting: u8,
    flowing: bool,
    asked: bool,
}

impl Gate {
    pub fn offer(&mut self, key: bool) -> Verdict {
        if key {
            self.asked = false;
        }
        if (self.flowing || key) && self.waiting < MOST_WAITING {
            self.waiting += 1;
            self.flowing = true;
            return Verdict::Pass;
        }
        self.flowing = false;
        if self.asked {
            return Verdict::Drop;
        }
        self.asked = true;
        Verdict::Ask
    }

    pub fn taken(&mut self) {
        self.waiting = self.waiting.saturating_sub(1);
    }
}
