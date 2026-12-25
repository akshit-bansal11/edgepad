//! What the desktop app knows, without a window: the state, the engine seam and the tray menu.

mod engine;
mod pipe;
pub mod protocol;
mod sample;
mod sample_pages;
mod state;
mod strings;
mod tray;

pub use engine::{Command, Engine, EngineError, Fault, Target};
pub use pipe::{Event, PipeEngine};
pub use sample::SampleEngine;
pub use state::*;
pub use strings::{set_strings, text};
pub use tray::{action, mark_icon, menu, tooltip, Action, Dots, Item};
