use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::thread;
use std::time::Duration;

use crate::*;

/// The same data the browser copy of the app reads.
const SAMPLE: &str = include_str!("../../ui/sample.json");

/// A believable phone that is not there.
#[derive(Clone)]
pub struct SampleEngine(Arc<Mutex<World>>);

struct World {
    state: Snapshot,
    listeners: Vec<Sender<Update>>,
    next_id: u32,
}

impl SampleEngine {
    pub fn new(scenario: Scenario) -> Self {
        SampleEngine(Arc::new(Mutex::new(World {
            state: scene(scenario),
            listeners: Vec::new(),
            next_id: 100,
        })))
    }

    /// Moves transfers, the pictures and the clocks on, once a second.
    pub fn start_clock(&self) {
        let engine = self.clone();
        thread::spawn(move || loop {
            thread::sleep(Duration::from_secs(1));
            engine.tick();
        });
    }

    pub fn tick(&self) {
        let mut world = self.world();
        let before = world.state.clone();
        let state = &mut world.state;
        if let Some(seconds) = &mut state.camera.recording {
            *seconds += 1;
        }
        state.screen.status = next(state.screen.status);
        state.screen.mirroring = state.screen.status == MediaStatus::Live;
        state.camera.status = next(state.camera.status);
        state.camera.live = state.camera.status == MediaStatus::Live;
        if let Some(left) = &mut state.pairing.expires_in {
            *left = left.saturating_sub(1);
            if *left == 0 {
                state.pairing.qr.clear();
                state.pairing.expires_in = None;
            }
        }
        let files = &mut state.files;
        for t in files.transfers.iter_mut().filter(|t| !t.paused) {
            t.done = t.size.min(t.done + t.bytes_per_second);
            t.percent = (t.done * 100).checked_div(t.size).unwrap_or(100) as u8;
        }
        let (finished, running): (Vec<_>, Vec<_>) =
            files.transfers.drain(..).partition(|t| t.done >= t.size);
        files.transfers = running;
        for t in finished {
            let done = Finished {
                id: t.id,
                name: t.name,
                size: t.size,
                direction: t.direction,
                ago: 0,
                failed: false,
            };
            files.history.insert(0, done);
        }
        world.publish(&before);
    }

    fn world(&self) -> MutexGuard<'_, World> {
        self.0.lock().unwrap_or_else(PoisonError::into_inner)
    }
}

/// The phone is asked, then starts.
fn next(status: MediaStatus) -> MediaStatus {
    match status {
        MediaStatus::Asking => MediaStatus::Starting,
        MediaStatus::Starting => MediaStatus::Live,
        other => other,
    }
}

impl Engine for SampleEngine {
    fn dispatch(&self, command: Command) -> Result<(), EngineError> {
        let mut world = self.world();
        let before = world.state.clone();
        world.run(command)?;
        world.publish(&before);
        Ok(())
    }

    fn subscribe(&self) -> (Snapshot, Receiver<Update>) {
        let (sender, receiver) = channel();
        let mut world = self.world();
        world.listeners.push(sender);
        (world.state.clone(), receiver)
    }
}

impl World {
    fn publish(&mut self, before: &Snapshot) {
        for update in self.state.changes_since(before) {
            self.listeners.retain(|l| l.send(update.clone()).is_ok());
        }
    }

    fn id(&mut self) -> u32 {
        self.next_id += 1;
        self.next_id
    }

    fn need_phone(&self) -> Result<(), EngineError> {
        match self.state.phone {
            Some(_) => Ok(()),
            None => Err(EngineError::NoPhone),
        }
    }

    /// What changes security is refused unless it is held open.
    fn need_held(&self) -> Result<(), EngineError> {
        match self.state.security.open {
            true => Ok(()),
            false => Err(EngineError::NotHeld),
        }
    }

    fn send(&mut self, name: String, size: u64) {
        let id = self.id();
        self.state.files.transfers = vec![Transfer {
            id,
            name,
            size,
            index: 1,
            total: 1,
            bytes_per_second: 7_500_000,
            ..Transfer::default()
        }];
    }

    fn transfer(&mut self, id: u32) -> Result<&mut Transfer, EngineError> {
        let found = self.state.files.transfers.iter_mut().find(|t| t.id == id);
        found.ok_or(EngineError::NotFound)
    }

    fn offered(&self) -> Result<(), EngineError> {
        match self.state.alerts.update {
            Some(_) => Ok(()),
            None => Err(EngineError::NotFound),
        }
    }

    fn run(&mut self, command: Command) -> Result<(), EngineError> {
        match command {
            Command::Retry => self.state = scene(Scenario::Connected),
            Command::SetScenario { scenario } => self.state = scene(scenario),
            Command::SetSwitch { key, on } => {
                self.state.settings.switches.insert(key, on);
            }
            Command::SetTheme { theme } => self.state.settings.theme = theme,
            Command::SetLanguage { language } => self.state.settings.language = language,
            // Nothing outside the window exists here.
            Command::Refresh
            | Command::Marked { .. }
            | Command::Failed { .. }
            | Command::Quit
            | Command::CheckUpdates
            | Command::OpenLink { .. }
            | Command::ShowTransfers
            | Command::Reveal { .. }
            | Command::ShowClipboard
            | Command::ChangeHotkey
            | Command::OpenMacros
            | Command::OpenIntegrations
            | Command::OpenDevelopers
            // The sample has no pictures of its own; the browser's copy makes them.
            | Command::VideoKeyframe { .. }
            | Command::VideoUnsupported => {}
            Command::CloseVideo { stream } => match stream {
                2 => self.state.screen.status = MediaStatus::Off,
                _ => self.state.camera.status = MediaStatus::Off,
            },
            Command::InstallUpdate | Command::UpdateLater | Command::UpdateSkip => {
                self.offered()?;
                self.state.alerts.update = None;
            }
            Command::RestartAsAdministrator => self.state.alerts.restart_admin = false,
            Command::AllowFirewall => {
                self.state.alerts.firewall = false;
                self.state.settings.firewall_open = true;
            }
            Command::ChangeRemote => {
                self.state.settings.remote_access = !self.state.settings.remote_access;
            }
            Command::StopViewing => self.state.screen.viewer = None,
            Command::Mirror { on } => {
                if on {
                    self.need_phone()?;
                }
                self.state.screen.mirroring = false;
                self.state.screen.status = asked(on);
            }
            Command::CameraLive { on, facing } => {
                if on {
                    self.need_phone()?;
                } else {
                    self.state.camera.recording = None;
                }
                self.state.camera.facing = facing;
                // A camera already running only changes sides.
                if !(on && self.state.camera.live) {
                    self.state.camera.live = false;
                    self.state.camera.status = asked(on);
                }
            }
            Command::SetFacing { facing } => self.state.camera.facing = facing,
            Command::SetQuality { quality } => self.state.camera.quality = quality,
            Command::TakePhoto => {
                self.need_phone()?;
                self.capture(CaptureKind::Photo);
            }
            Command::Record { on } => {
                if on {
                    self.need_phone()?;
                    self.state.camera.live = true;
                    self.state.camera.status = MediaStatus::Live;
                    self.state.camera.recording = Some(0);
                } else if self.state.camera.recording.take().is_some() {
                    self.capture(CaptureKind::Video);
                }
            }
            Command::SendFiles { paths } => {
                self.need_phone()?;
                let name = match paths.as_slice() {
                    [] => "Sample photo.jpg".to_string(),
                    [path] => path
                        .rsplit(['/', '\\'])
                        .next()
                        .unwrap_or_default()
                        .to_string(),
                    many => format!("{} files", many.len()),
                };
                self.send(name, 48_000_000);
            }
            Command::SendFolder => {
                self.need_phone()?;
                self.send("Sample folder".into(), 120_000_000);
            }
            Command::DragOver { over } => self.state.files.dragging = over,
            Command::PauseTransfer { id, paused } => self.transfer(id)?.paused = paused,
            Command::StopTransfer { id } => {
                self.transfer(id)?;
                self.state.files.transfers.clear();
            }
            Command::RetryTransfer => return Err(EngineError::NotFound),
            Command::OpenSecurity => self.state.security.open = true,
            Command::CloseSecurity => {
                self.state.security.open = false;
                self.state.security.pin_staged = false;
            }
            Command::ChoosePin => {
                self.need_held()?;
                self.state.security.pin_staged = true;
            }
            Command::SaveSecurity { level } => {
                self.need_held()?;
                let security = &mut self.state.security;
                if level > 1 && !security.pin_set && !security.pin_staged {
                    return Err(EngineError::NeedsPin);
                }
                security.pin_set |= security.pin_staged;
                security.pin_staged = false;
                security.level = level.clamp(1, 3);
            }
            Command::ForgetDevice { id } => {
                self.need_held()?;
                let before = self.state.devices.len();
                self.state.devices.retain(|d| d.id != id);
                if self.state.devices.len() == before {
                    return Err(EngineError::NotFound);
                }
            }
            Command::ForgetAll => {
                self.need_held()?;
                self.state.devices.clear();
            }
            Command::ResetSecurity => {
                self.need_held()?;
                self.state.devices.clear();
                self.state.security = Security {
                    level: 1,
                    ..Security::default()
                };
            }
            Command::OpenPairing => {
                let pairing = &mut self.state.pairing;
                if !pairing.qr_allowed || !pairing.listening {
                    return Err(EngineError::Unsupported);
                }
                pairing.qr = sample_qr();
                pairing.expires_in = Some(120);
            }
            Command::ClosePairing => {
                self.state.pairing.qr.clear();
                self.state.pairing.expires_in = None;
            }
            Command::SaveMacro { mut item } => {
                item.name = item.name.trim().to_string();
                item.folder = item.folder.trim().to_string();
                if item.name.is_empty() {
                    return Err(EngineError::EmptyName);
                }
                if item.id == 0 {
                    item.id = self.id();
                    self.state.macros.push(item);
                } else {
                    let slot = self.state.macros.iter_mut().find(|m| m.id == item.id);
                    *slot.ok_or(EngineError::NotFound)? = item;
                }
            }
            Command::DeleteMacro { id } => self.state.macros.retain(|m| m.id != id),
        }
        Ok(())
    }

    fn capture(&mut self, kind: CaptureKind) {
        let id = self.id();
        let name = match kind {
            CaptureKind::Photo => format!("Edgepad photo {id}.jpg"),
            CaptureKind::Video => format!("Edgepad video {id}.mp4"),
        };
        let capture = Capture {
            id,
            name,
            kind,
            ago: 0,
        };
        self.state.camera.captures.insert(0, capture);
    }
}

fn asked(on: bool) -> MediaStatus {
    match on {
        true => MediaStatus::Asking,
        false => MediaStatus::Off,
    }
}

// The file is built into the binary and a test reads it, so neither can fail on a user's machine.
fn sample_qr() -> Vec<String> {
    #[derive(serde::Deserialize)]
    #[serde(rename_all = "camelCase")]
    struct Extra {
        sample_qr: Vec<String>,
    }
    serde_json::from_str::<Extra>(SAMPLE)
        .expect("ui/sample.json")
        .sample_qr
}

fn scene(scenario: Scenario) -> Snapshot {
    let mut state: Snapshot = serde_json::from_str(SAMPLE).expect("ui/sample.json");
    state.settings.scenario = Some(scenario);
    let phone = state.phone.as_ref().map(|p| p.name.clone());
    match scenario {
        Scenario::Connected => {}
        Scenario::Viewed => state.screen.viewer = phone,
        Scenario::Attention => {
            state.screen.viewer = phone;
            state.camera.live = true;
            state.camera.status = MediaStatus::Live;
            state.alerts = Alerts {
                network_problem: Some("Phones may not find this laptop.".into()),
                firewall: true,
                bluetooth_hint: true,
                restart_admin: true,
                can_restart_admin: true,
                driver_missing: true,
                update: Some(Offer {
                    version: "6.0.1".into(),
                    label: "Install Edgepad 6.0.1".into(),
                    installing: false,
                }),
            };
            state.settings.firewall_open = false;
        }
        Scenario::Empty | Scenario::Disconnected => {
            state.phone = None;
            state.status = StatusLine {
                text: "Waiting for a phone".into(),
                ..StatusLine::default()
            };
            state.files.transfers.clear();
            for device in &mut state.devices {
                device.connected = false;
                device.ago = device.ago.or(Some(600));
            }
            if scenario == Scenario::Empty {
                state.camera.captures.clear();
                state.files.history.clear();
                state.macros.clear();
                state.devices.clear();
            }
        }
        Scenario::Loading => state.health.status = Status::Loading,
        Scenario::Error => {
            state.health.status = Status::Error;
            state.health.message = Some("error.engine".into());
        }
    }
    state
}
