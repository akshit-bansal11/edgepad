use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};

/// Everything the pages and the tray show. There is no other copy of the truth.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Snapshot {
    pub health: Health,
    pub status: StatusLine,
    pub phone: Option<Phone>,
    pub alerts: Alerts,
    pub screen: Screen,
    pub camera: Camera,
    pub files: Files,
    pub macros: MacroList,
    pub integrations: Integrations,
    pub devices: Vec<Device>,
    pub security: Security,
    pub pairing: Pairing,
    pub settings: Settings,
}

/// One section of the snapshot, replaced whole. `key` is the field's name, so the page applies it as
/// `state[key] = value`.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(tag = "key", content = "value", rename_all = "camelCase")]
pub enum Update {
    Health(Health),
    Status(StatusLine),
    Phone(Option<Phone>),
    Alerts(Alerts),
    Screen(Screen),
    Camera(Camera),
    Files(Files),
    Macros(MacroList),
    Integrations(Integrations),
    Devices(Vec<Device>),
    Security(Security),
    Pairing(Pairing),
    Settings(Settings),
}

impl Snapshot {
    pub fn apply(&mut self, update: Update) {
        match update {
            Update::Health(v) => self.health = v,
            Update::Status(v) => self.status = v,
            Update::Alerts(v) => self.alerts = v,
            Update::Security(v) => self.security = v,
            Update::Phone(v) => self.phone = v,
            Update::Screen(v) => self.screen = v,
            Update::Camera(v) => self.camera = v,
            Update::Files(v) => self.files = v,
            Update::Macros(v) => self.macros = v,
            Update::Integrations(v) => self.integrations = v,
            Update::Devices(v) => self.devices = v,
            Update::Pairing(v) => self.pairing = v,
            Update::Settings(v) => self.settings = v,
        }
    }

    /// The sections that differ from `before`, as updates.
    pub fn changes_since(&self, before: &Snapshot) -> Vec<Update> {
        let mut out = Vec::new();
        if self.health != before.health {
            out.push(Update::Health(self.health.clone()));
        }
        if self.status != before.status {
            out.push(Update::Status(self.status.clone()));
        }
        if self.alerts != before.alerts {
            out.push(Update::Alerts(self.alerts.clone()));
        }
        if self.security != before.security {
            out.push(Update::Security(self.security.clone()));
        }
        if self.phone != before.phone {
            out.push(Update::Phone(self.phone.clone()));
        }
        if self.screen != before.screen {
            out.push(Update::Screen(self.screen.clone()));
        }
        if self.camera != before.camera {
            out.push(Update::Camera(self.camera.clone()));
        }
        if self.files != before.files {
            out.push(Update::Files(self.files.clone()));
        }
        if self.macros != before.macros {
            out.push(Update::Macros(self.macros.clone()));
        }
        if self.integrations != before.integrations {
            out.push(Update::Integrations(self.integrations.clone()));
        }
        if self.devices != before.devices {
            out.push(Update::Devices(self.devices.clone()));
        }
        if self.pairing != before.pairing {
            out.push(Update::Pairing(self.pairing.clone()));
        }
        if self.settings != before.settings {
            out.push(Update::Settings(self.settings.clone()));
        }
        out
    }
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Health {
    pub status: Status,
    /// A key in en.json that says what went wrong.
    pub message: Option<String>,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Status {
    #[default]
    Loading,
    Ready,
    Error,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Phone {
    pub name: String,
    pub link: Link,
    pub battery: Option<u8>,
    pub charging: Option<bool>,
    pub delay_ms: Option<u32>,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Link {
    Bluetooth,
    Network,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Screen {
    /// The phone's picture is showing on this laptop.
    pub mirroring: bool,
    /// The name of the phone viewing this laptop's screen.
    pub viewer: Option<String>,
    pub status: MediaStatus,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Camera {
    pub live: bool,
    pub status: MediaStatus,
    pub facing: Facing,
    pub quality: Quality,
    /// Seconds recorded so far.
    pub recording: Option<u32>,
    pub captures: Vec<Capture>,
    /// The phone showing this laptop's camera.
    pub laptop_user: Option<String>,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Facing {
    Front,
    #[default]
    Back,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Quality {
    Low,
    #[default]
    Full,
    Ultra,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Capture {
    pub id: u32,
    pub name: String,
    pub kind: CaptureKind,
    /// Seconds since it was taken.
    pub ago: u64,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum CaptureKind {
    #[default]
    Photo,
    Video,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Files {
    pub transfers: Vec<Transfer>,
    pub history: Vec<Finished>,
    /// Files are being dragged over the window.
    pub dragging: bool,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Transfer {
    pub id: u32,
    pub name: String,
    pub size: u64,
    pub done: u64,
    pub direction: Direction,
    pub paused: bool,
    /// Which file of the batch, from 1.
    pub index: u32,
    pub total: u32,
    pub percent: u8,
    pub bytes_per_second: u64,
    pub finished: bool,
    pub cancelling: bool,
    pub can_retry: bool,
    pub failed: Vec<FailedFile>,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Direction {
    #[default]
    Send,
    Receive,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Finished {
    pub id: u32,
    pub name: String,
    pub size: u64,
    pub direction: Direction,
    pub ago: u64,
    pub failed: bool,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct MacroList {
    /// Goes up with every change of the list; a save says which one it started from.
    pub revision: u32,
    pub max: u32,
    pub folders: Vec<MacroFolder>,
    pub items: Vec<Macro>,
    /// What was last chosen in one of the engine's dialogs.
    pub picked: Option<Picked>,
    pub preview: Option<Preview>,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MacroFolder {
    pub name: String,
    pub scene: bool,
    pub close_others: bool,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Macro {
    pub name: String,
    pub kind: MacroKind,
    pub target: String,
    pub arguments: Option<String>,
    pub icon: Option<String>,
    pub folder: Option<String>,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum MacroKind {
    #[default]
    Open,
    Shortcut,
    Text,
    Command,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Picked {
    pub seq: u32,
    pub what: Pick,
    pub value: String,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Pick {
    #[default]
    Target,
    Icon,
    Shortcut,
}

/// The picture of a macro with this target and icon, as base64 PNG.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Preview {
    pub target: String,
    pub icon: Option<String>,
    pub png: Option<String>,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Integrations {
    pub stats: bool,
    pub developer: bool,
    pub agents: Vec<Agent>,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Agent {
    pub id: String,
    pub name: String,
    pub state: AgentState,
    pub connected: bool,
    pub busy: bool,
    pub restart: bool,
    /// What the owner has to run by hand.
    pub commands: Vec<String>,
    pub steps: String,
    /// Seconds since 1970 of the last message from it.
    pub last_heard: Option<u64>,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum AgentState {
    #[default]
    NotConnected,
    Connected,
    NotFound,
    UpdateCodex,
    AwaitingTrust,
    ManualSteps,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Device {
    /// The phone's address.
    pub id: String,
    pub name: String,
    pub way: String,
    /// Seconds since it was last seen, when that is known.
    pub ago: Option<u64>,
    pub connected: bool,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Pairing {
    pub qr_allowed: bool,
    pub listening: bool,
    /// The QR code's modules, one string of 0 and 1 per row; empty unless pairing is open.
    pub qr: Vec<String>,
    /// Seconds until the code stops working.
    pub expires_in: Option<u32>,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Settings {
    pub switches: BTreeMap<Switch, bool>,
    pub theme: Theme,
    pub language: String,
    pub firewall_open: bool,
    pub version: String,
    /// The clipboard shortcut as words.
    pub hotkey: String,
    pub remote_access: bool,
    pub laptop_notify_available: bool,
    /// Another program holds the clipboard shortcut.
    #[serde(default)]
    pub hotkey_taken: bool,
    /// Only the sample engine has one.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub scenario: Option<Scenario>,
}

impl Settings {
    pub fn is_on(&self, key: Switch) -> bool {
        self.switches.get(&key).copied().unwrap_or(false)
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Switch {
    StartWithWindows,
    DropCircle,
    ContextMenu,
    WifiUsb,
    Wake,
    ShareClipboard,
    PhoneNotifications,
    TransferNotices,
    Developer,
    AutoUpdate,
    SecondPlayer,
    KeepOnTop,
    MirrorCamera,
    LaptopCamera,
    LaptopNotifications,
    QrPairing,
}

#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Theme {
    #[default]
    System,
    Light,
    Dark,
}

/// Which made-up world the sample engine shows, so that every page state can be reached.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Scenario {
    Connected,
    Viewed,
    Attention,
    Empty,
    Disconnected,
    Loading,
    Error,
}

/// The line at the top of the tray, in the engine's words.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct StatusLine {
    pub text: String,
    pub problem: bool,
    pub connected: bool,
}

/// What wants the user's attention.
#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Alerts {
    pub network_problem: Option<String>,
    pub firewall: bool,
    pub bluetooth_hint: bool,
    pub restart_admin: bool,
    pub can_restart_admin: bool,
    pub driver_missing: bool,
    pub update: Option<Offer>,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct Offer {
    pub version: String,
    /// What the install row says now.
    pub label: String,
    pub installing: bool,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Security {
    /// 1 trusts on this laptop, 2 also asks a PIN once, 3 asks it every time.
    pub level: u8,
    pub pin_set: bool,
    pub pin_staged: bool,
    /// Held open for changes; phones are disconnected meanwhile.
    pub open: bool,
}

/// Where the phone's picture, screen or camera, stands.
#[derive(Clone, Copy, Debug, Default, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum MediaStatus {
    #[default]
    Off,
    /// The phone waits for its person to allow it.
    Asking,
    Starting,
    Live,
    Denied,
    Locked,
    Error,
}

#[derive(Clone, Debug, Default, PartialEq, Serialize, Deserialize)]
pub struct FailedFile {
    pub name: String,
    pub why: String,
}
