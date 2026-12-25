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

    /// Moves transfers and the recording clock on, once a second.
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
        let files = &mut state.files;
        for transfer in files.transfers.iter_mut().filter(|t| !t.paused) {
            transfer.done = transfer.size.min(transfer.done + 7_500_000);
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

    fn send(&mut self, name: String, size: u64) {
        let id = self.id();
        self.state.files.transfers.push(Transfer {
            id,
            name,
            size,
            done: 0,
            direction: Direction::Send,
            paused: false,
        });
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
            Command::Mirror { on } => {
                if on {
                    self.need_phone()?;
                }
                self.state.screen.mirroring = on;
            }
            Command::StopViewing => self.state.screen.viewer = None,
            Command::CameraLive { on } => {
                if on {
                    self.need_phone()?;
                } else {
                    self.state.camera.recording = None;
                }
                self.state.camera.live = on;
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
                    self.state.camera.recording = Some(0);
                } else if self.state.camera.recording.take().is_some() {
                    self.capture(CaptureKind::Video);
                }
            }
            Command::SendFiles { paths } => {
                self.need_phone()?;
                if paths.is_empty() {
                    self.send("Sample photo.jpg".into(), 24_000_000);
                }
                for path in paths {
                    let name = path.rsplit(['/', '\\']).next().unwrap_or_default();
                    self.send(name.to_string(), 48_000_000);
                }
            }
            Command::SendFolder => {
                self.need_phone()?;
                self.send("Sample folder".into(), 120_000_000);
            }
            Command::DragOver { over } => self.state.files.dragging = over,
            Command::PauseTransfer { id, paused } => {
                let transfer = self.state.files.transfers.iter_mut().find(|t| t.id == id);
                transfer.ok_or(EngineError::NotFound)?.paused = paused;
            }
            Command::StopTransfer { id } => self.state.files.transfers.retain(|t| t.id != id),
            // There is no file behind a sample entry.
            Command::Open { .. }
            | Command::Reveal { .. }
            | Command::CheckUpdates
            | Command::ClipboardHistory
            | Command::OpenLink { .. } => {}
            Command::InstallUpdate | Command::LaterUpdate | Command::SkipUpdate => {
                self.state.notices.update = None;
            }
            Command::FixProblem { problem } => {
                self.state.notices.problems.retain(|p| *p != problem);
            }
            Command::SetSecurity { level } => self.state.settings.security = level.clamp(1, 3),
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
            Command::RenameDevice { id, name } => {
                let name = name.trim().to_string();
                if name.is_empty() {
                    return Err(EngineError::EmptyName);
                }
                let device = self.state.devices.iter_mut().find(|d| d.id == id);
                device.ok_or(EngineError::NotFound)?.name = name;
            }
            Command::RemoveDevice { id } => self.state.devices.retain(|d| d.id != id),
            Command::NewPin => {
                let pin = 100_000 + u64::from(self.id()) * 7919 % 900_000;
                self.state.pairing.pin = format!("{} {:03}", pin / 1000, pin % 1000);
            }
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

fn scene(scenario: Scenario) -> Snapshot {
    // The file is built into the binary and a test reads it, so it cannot fail on a user's machine.
    let mut state: Snapshot = serde_json::from_str(SAMPLE).expect("ui/sample.json");
    state.settings.scenario = scenario;
    match scenario {
        Scenario::Connected => {}
        Scenario::Viewed => state.screen.viewer = state.phone.as_ref().map(|p| p.name.clone()),
        Scenario::Attention => {
            state.screen.viewer = state.phone.as_ref().map(|p| p.name.clone());
            state.camera.live = true;
            state.notices.update = Some("6.0.1".into());
            state.notices.problems = vec![
                Problem::Network,
                Problem::Firewall,
                Problem::Bluetooth,
                Problem::Admin,
            ];
            state.settings.firewall_open = false;
        }
        Scenario::Empty => {
            state.phone = None;
            state.camera.captures.clear();
            state.files.transfers.clear();
            state.files.history.clear();
            state.macros.clear();
            state.devices.clear();
        }
        Scenario::Disconnected => {
            state.phone = None;
            state.files.transfers.clear();
            if let Some(device) = state.devices.first_mut() {
                device.ago = 600;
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
