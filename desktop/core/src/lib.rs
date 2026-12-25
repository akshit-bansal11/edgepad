//! What the desktop app knows, without a window: the state, the engine seam and the tray menu.

mod engine;
mod sample;
mod state;
mod strings;
mod tray;

pub use engine::{Command, Engine, EngineError, Link as LinkTarget};
pub use sample::SampleEngine;
pub use state::*;
pub use strings::text;
pub use tray::{action, mark_icon, menu, Action, Item};
