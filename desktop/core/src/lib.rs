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

pub use captures::Writing;
pub use engine::{Command, Engine, EngineError, Fault, Target};
pub use pipe::{Event, PipeEngine, Started};
pub use sample::SampleEngine;
pub use state::*;
pub use strings::{set_strings, text};
pub use tray::{action, mark_icon, menu, tooltip, Action, Dots, Item};
pub use video::{Gate, Stage, Verdict, VideoState, VideoUnit};
