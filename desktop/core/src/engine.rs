use std::sync::mpsc::Receiver;

use serde::Deserialize;

use crate::{Facing, Macro, Problem, Quality, Scenario, Snapshot, Switch, Theme, Update};

/// The seam between the app and whatever talks to the phone: commands in, one stream of state out.
pub trait Engine: Send + Sync {
    fn dispatch(&self, command: Command) -> Result<(), EngineError>;

    /// The state now, and every update after it, with none lost in between.
    fn subscribe(&self) -> (Snapshot, Receiver<Update>);
}

#[derive(Clone, Debug, PartialEq, Deserialize)]
#[serde(
    tag = "type",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum Command {
    Retry,
    SetSwitch {
        key: Switch,
        on: bool,
    },
    SetTheme {
        theme: Theme,
    },
    SetLanguage {
        language: String,
    },
    Mirror {
        on: bool,
    },
    StopViewing,
    CameraLive {
        on: bool,
    },
    SetFacing {
        facing: Facing,
    },
    SetQuality {
        quality: Quality,
    },
    TakePhoto,
    Record {
        on: bool,
    },
    /// No paths means: ask which files.
    SendFiles {
        paths: Vec<String>,
    },
    SendFolder,
    DragOver {
        over: bool,
    },
    PauseTransfer {
        id: u32,
        paused: bool,
    },
    StopTransfer {
        id: u32,
    },
    Open {
        id: u32,
    },
    Reveal {
        id: u32,
    },
    SaveMacro {
        item: Macro,
    },
    DeleteMacro {
        id: u32,
    },
    RenameDevice {
        id: u32,
        name: String,
    },
    RemoveDevice {
        id: u32,
    },
    NewPin,
    CheckUpdates,
    InstallUpdate,
    LaterUpdate,
    SkipUpdate,
    FixProblem {
        problem: Problem,
    },
    ClipboardHistory,
    SetSecurity {
        level: u8,
    },
    OpenLink {
        link: Link,
    },
    SetScenario {
        scenario: Scenario,
    },
}

/// A thing outside the window that the app opens.
#[derive(Clone, Copy, Debug, PartialEq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Link {
    Stats,
    Log,
    Docs,
    Discord,
    Support,
}

/// Why a command was refused. `key` is the sentence in en.json that tells the user.
#[derive(Debug, PartialEq, thiserror::Error)]
pub enum EngineError {
    #[error("no phone is connected")]
    NoPhone,
    #[error("the name is empty")]
    EmptyName,
    #[error("that item is gone")]
    NotFound,
}

impl EngineError {
    pub fn key(&self) -> &'static str {
        match self {
            EngineError::NoPhone => "error.noPhone",
            EngineError::EmptyName => "error.emptyName",
            EngineError::NotFound => "error.notFound",
        }
    }
}
