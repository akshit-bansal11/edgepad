use std::sync::mpsc::Receiver;

use serde::{Deserialize, Serialize};

use crate::{Facing, Macro, MacroFolder, Quality, Scenario, Snapshot, Switch, Theme, Update};

/// The seam between the app and whatever talks to the phone: commands in, one stream of state out.
pub trait Engine: Send + Sync {
    fn dispatch(&self, command: Command) -> Result<(), EngineError>;

    /// The state now, and every update after it, with none lost in between.
    fn subscribe(&self) -> (Snapshot, Receiver<Update>);
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(
    tag = "type",
    rename_all = "camelCase",
    rename_all_fields = "camelCase"
)]
pub enum Command {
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
    Refresh,
    Marked {
        viewer: Option<String>,
    },
    Failed {
        what: Fault,
    },
    Quit,
    CheckUpdates,
    InstallUpdate,
    UpdateLater,
    UpdateSkip,
    RestartAsAdministrator,
    AllowFirewall,
    OpenLink {
        what: Target,
    },
    StopViewing,
    /// No paths means: ask which files.
    SendFiles {
        paths: Vec<String>,
    },
    SendFolder,
    PauseTransfer {
        id: u32,
        paused: bool,
    },
    StopTransfer {
        id: u32,
    },
    RetryTransfer,
    ShowTransfers,
    Reveal {
        id: u32,
    },
    Mirror {
        on: bool,
    },
    CameraLive {
        on: bool,
        facing: Facing,
    },
    ShowClipboard,
    ChangeHotkey,
    ChangeRemote,
    OpenSecurity,
    CloseSecurity,
    ChoosePin,
    SaveSecurity {
        level: u8,
    },
    ForgetDevice {
        id: String,
    },
    ForgetAll,
    ResetSecurity,
    OpenPairing,
    ClosePairing,
    OpenMacros,
    OpenIntegrations,
    OpenDevelopers,
    /// The page showing this picture is gone.
    CloseVideo {
        stream: u8,
    },
    VideoKeyframe {
        stream: u8,
    },
    /// This web view cannot decode, so the engine shows the pictures itself.
    VideoUnsupported,
    // Only the sample engine can do these.
    Retry,
    SetScenario {
        scenario: Scenario,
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
    // The pages Macros, Integrations and For developers.
    SaveMacros {
        revision: u32,
        items: Vec<Macro>,
        folders: Vec<MacroFolder>,
    },
    PickMacroTarget,
    PickMacroIcon,
    RecordShortcut {
        current: String,
    },
    PreviewMacro {
        target: String,
        icon: Option<String>,
    },
    SetStats {
        on: bool,
    },
    ConnectAgent {
        id: String,
    },
    DisconnectAgent {
        id: String,
    },
    RefreshAgents,
    CopyAgentCommands {
        id: String,
    },
    /// Never leaves the app.
    DragOver {
        over: bool,
    },
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Fault {
    Webview,
}

/// What the engine opens outside the app. The app never names a path or an address.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Target {
    Bluetooth,
    Docs,
    Discord,
    Support,
    Drivers,
    Log,
}

/// Why a command was refused. `key` is the sentence that tells the user.
#[derive(Clone, Copy, Debug, PartialEq, thiserror::Error)]
pub enum EngineError {
    #[error("no phone is connected")]
    NoPhone,
    #[error("the name is empty")]
    EmptyName,
    #[error("that item is gone")]
    NotFound,
    #[error("something else is open")]
    Busy,
    #[error("not possible here")]
    Unsupported,
    #[error("the command was not understood")]
    Invalid,
    #[error("it did not work")]
    Failed,
    #[error("a PIN is needed")]
    NeedsPin,
    #[error("security is not open")]
    NotHeld,
    #[error("it changed elsewhere")]
    Conflict,
    #[error("Bluetooth carries no video")]
    NeedsNetwork,
    #[error("the phone app is too old")]
    OldPhone,
}

const ERRORS: [(EngineError, &str, &str); 12] = [
    (EngineError::NoPhone, "noPhone", "error.noPhone"),
    (EngineError::EmptyName, "emptyName", "error.emptyName"),
    (EngineError::NotFound, "notFound", "error.notFound"),
    (EngineError::Busy, "busy", "error.busy"),
    (EngineError::Unsupported, "unsupported", "error.unsupported"),
    (EngineError::Invalid, "invalid", "error.invalid"),
    (EngineError::Failed, "failed", "error.failed"),
    (EngineError::NeedsPin, "needsPin", "error.needsPin"),
    (EngineError::NotHeld, "notHeld", "error.notHeld"),
    (EngineError::Conflict, "conflict", "error.conflict"),
    (
        EngineError::NeedsNetwork,
        "needsNetwork",
        "error.needsNetwork",
    ),
    (EngineError::OldPhone, "oldPhone", "error.oldPhone"),
];

impl EngineError {
    pub fn key(self) -> &'static str {
        ERRORS
            .iter()
            .find(|e| e.0 == self)
            .map_or("error.failed", |e| e.2)
    }

    /// The engine's word for it; a word it should not send is a plain failure.
    pub fn from_code(code: &str) -> Self {
        ERRORS
            .iter()
            .find(|e| e.1 == code)
            .map_or(EngineError::Failed, |e| e.0)
    }

    pub fn all() -> impl Iterator<Item = Self> {
        ERRORS.iter().map(|e| e.0)
    }
}
