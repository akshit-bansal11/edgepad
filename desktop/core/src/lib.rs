//! What the desktop app knows, without a window: the state, the engine seam and the tray menu.

mod captures;
mod engine;
mod pipe;
pub mod protocol;
mod sample;
mod sample_pages;
mod state;
mod strings;
mod tray;
mod video;
mod webcam;
#[cfg(windows)]
mod webcam_windows;

pub use captures::Writing;
pub use engine::{Command, Engine, EngineError, Fault, Target};
pub use pipe::{Event, PipeEngine, Started, Tap, Tapped};
pub use sample::SampleEngine;
pub use state::*;
pub use strings::{set_strings, text};
pub use tray::{action, mark_icon, menu, tooltip, Action, Dots, Item};
pub use video::{closing, Gate, Stage, Verdict, VideoState, VideoUnit};
pub use webcam::{
    Camera, Installed, Said, Setup, System, WebcamHandle, WebcamState, CAMERA_STREAM,
};
#[cfg(windows)]
pub use webcam_windows::{sha256_of, RealSystem};
