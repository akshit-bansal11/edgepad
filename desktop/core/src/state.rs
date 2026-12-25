use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};

/// Everything the pages and the tray show. There is no other copy of the truth.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Snapshot {
    pub health: Health,
    pub phone: Option<Phone>,
    pub screen: Screen,
    pub camera: Camera,
    pub files: Files,
    pub macros: Vec<Macro>,
    pub devices: Vec<Device>,
    pub pairing: Pairing,
    pub notices: Notices,
    pub settings: Settings,
}

/// One section of the snapshot, replaced whole. `key` is the field's name, so the page applies it as
/// `state[key] = value`.
#[derive(Clone, Debug, PartialEq, Serialize)]
#[serde(tag = "key", content = "value", rename_all = "camelCase")]
pub enum Update {
    Health(Health),
    Phone(Option<Phone>),
    Screen(Screen),
    Camera(Camera),
    Files(Files),
    Macros(Vec<Macro>),
    Devices(Vec<Device>),
    Pairing(Pairing),
    Notices(Notices),
    Settings(Settings),
}

impl Snapshot {
    pub fn apply(&mut self, update: Update) {
        match update {
            Update::Health(v) => self.health = v,
            Update::Phone(v) => self.phone = v,
            Update::Screen(v) => self.screen = v,
            Update::Camera(v) => self.camera = v,
            Update::Files(v) => self.files = v,
            Update::Macros(v) => self.macros = v,
            Update::Devices(v) => self.devices = v,
            Update::Pairing(v) => self.pairing = v,
            Update::Notices(v) => self.notices = v,
            Update::Settings(v) => self.settings = v,
        }
    }

    /// The sections that differ from `before`, as updates.
    pub fn changes_since(&self, before: &Snapshot) -> Vec<Update> {
        let mut out = Vec::new();
        if self.health != before.health {
            out.push(Update::Health(self.health.clone()));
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
        if self.devices != before.devices {
            out.push(Update::Devices(self.devices.clone()));
        }
        if self.pairing != before.pairing {
            out.push(Update::Pairing(self.pairing.clone()));
        }
        if self.notices != before.notices {
            out.push(Update::Notices(self.notices.clone()));
        }
        if self.settings != before.settings {
            out.push(Update::Settings(self.settings.clone()));
        }
        out
    }
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Health {
    pub status: Status,
    /// A key in en.json that says what went wrong.
    pub message: Option<String>,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Status {
    Loading,
    Ready,
    Error,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Phone {
    pub name: String,
    pub battery: u8,
    pub charging: bool,
    pub link: Link,
    pub delay_ms: u32,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Link {
    Wifi,
    Usb,
    Bluetooth,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Screen {
    /// The phone's picture is showing on this laptop.
    pub mirroring: bool,
    /// The name of the phone viewing this laptop's screen.
    pub viewer: Option<String>,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Camera {
    pub live: bool,
    pub facing: Facing,
    pub quality: Quality,
    /// Seconds recorded so far.
    pub recording: Option<u32>,
    pub captures: Vec<Capture>,
    /// The phone is showing this laptop's camera.
    pub laptop_in_use: bool,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Facing {
    Front,
    Back,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Quality {
    Low,
    Full,
    Ultra,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Capture {
    pub id: u32,
    pub name: String,
    pub kind: CaptureKind,
    /// Seconds since it was taken.
    pub ago: u64,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum CaptureKind {
    Photo,
    Video,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Files {
    pub transfers: Vec<Transfer>,
    pub history: Vec<Finished>,
    /// Files are being dragged over the window.
    pub dragging: bool,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Transfer {
    pub id: u32,
    pub name: String,
    pub size: u64,
    pub done: u64,
    pub direction: Direction,
    pub paused: bool,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Direction {
    Send,
    Receive,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Finished {
    pub id: u32,
    pub name: String,
    pub size: u64,
    pub direction: Direction,
    pub ago: u64,
    pub failed: bool,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Macro {
    /// 0 for a macro not saved yet.
    pub id: u32,
    pub name: String,
    pub folder: String,
    pub steps: Vec<String>,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Device {
    pub id: u32,
    pub name: String,
    /// Seconds since it was last seen; 0 while connected.
    pub ago: u64,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Pairing {
    pub pin: String,
    /// The QR code's modules, one string of 0 and 1 per row.
    pub qr: Vec<String>,
}

/// What wants the user's attention.
#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
pub struct Notices {
    /// The version of a newer Edgepad, when there is one.
    pub update: Option<String>,
    pub problems: Vec<Problem>,
}

/// Something that stops a phone from working fully, and has a fix.
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Problem {
    Network,
    Firewall,
    Bluetooth,
    Admin,
}

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Settings {
    pub switches: BTreeMap<Switch, bool>,
    pub theme: Theme,
    pub language: String,
    pub firewall_open: bool,
    /// 1 trusts on this laptop, 2 also asks a PIN once, 3 asks it every time.
    pub security: u8,
    pub version: String,
    pub scenario: Scenario,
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
    RemoteAccess,
    ShareClipboard,
    PhoneNotifications,
    TransferNotices,
    ClaudePrompts,
    Github,
    AiLimits,
    AutoUpdate,
    SecondPlayer,
    AllowViewing,
    KeepOnTop,
    MirrorCamera,
    Webcam,
    LaptopCamera,
    LaptopNotifications,
    QrPairing,
    ClipboardShortcut,
}

#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub enum Theme {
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
