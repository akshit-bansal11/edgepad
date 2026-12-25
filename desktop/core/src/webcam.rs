//! The phone as a webcam. The phone's camera pictures go to "Edgepad Camera" on a thread of their own,
//! whether or not there is a window: neither the page nor the webcam ever waits for the other.

use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering};
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::Arc;
use std::thread;
use std::time::Duration;

use serde::Serialize;

use crate::{Stage, VideoState};

/// Pictures that may wait for the webcam's thread. Nothing else in its queue is ever held up or dropped.
const WAITING: usize = 16;
/// The stream the phone's camera is on.
pub const CAMERA_STREAM: u8 = 3;
/// A picture with a side this long is shown in Full HD.
const FULL_HD: u32 = 1920;

/// Whether the camera is on this laptop.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Installed {
    /// Not Windows 11.
    Unsupported,
    Not,
    /// Put there by another version.
    Other,
    Ready,
}

/// How setup ended.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Setup {
    Done,
    /// The person said no to Windows' question.
    Refused,
    Failed,
    /// Done, but Windows has to restart to finish.
    Restart,
}

/// What the Camera page says. The names are the ends of the `webcam.` keys in en.json.
#[derive(Clone, Copy, Debug, PartialEq, Serialize)]
#[serde(rename_all = "camelCase")]
pub enum WebcamState {
    Unsupported,
    NotInstalled,
    OtherVersion,
    SettingUp,
    Refused,
    Failed,
    Restart,
    Ready,
    InUse,
}

/// The camera while it is there.
pub trait Camera: Send {
    /// One Annex B unit, upright as the phone sent it. True asks for a key frame. Never blocks.
    fn push(&self, unit: &[u8], key: bool, time_us: u64) -> bool;
    /// A unit was lost on the way. True asks for a key frame.
    fn lost(&self) -> bool;
    fn stop(self);
}

/// What the webcam is made of: the real thing on Windows, a stand-in in the tests.
pub trait System: Send + 'static {
    type Camera: Camera;
    fn installed(&self) -> Installed;
    /// `watched` is told when the first program starts to watch and when the last one stops.
    fn start(
        &self,
        full_hd: bool,
        watched: Box<dyn Fn(bool) + Send + Sync>,
    ) -> Option<Self::Camera>;
    /// The work of one setup, to be run on a thread of its own: it waits for a person.
    fn setup(&self, remove: bool) -> Box<dyn FnOnce() -> Setup + Send>;
}

enum Message {
    Video(VideoState),
    Unit(Vec<u8>),
    Stop,
    Setup { remove: bool },
    SetupDone(Setup),
    Watched(bool),
    Quit(Sender<()>),
}

/// What the webcam says back.
pub struct Said {
    /// Ask the phone for a key frame.
    pub keyframe: Box<dyn Fn() + Send>,
    /// The page's state, and whether the camera is running.
    pub changed: Box<dyn Fn(WebcamState, bool) + Send>,
}

/// The way to the webcam's thread.
#[derive(Clone)]
pub struct WebcamHandle {
    queue: Sender<Message>,
    /// The pictures in the queue.
    pictures: Arc<AtomicUsize>,
    /// A unit did not fit in the queue.
    dropped: Arc<AtomicBool>,
    installed: Arc<AtomicBool>,
}

impl WebcamHandle {
    pub fn start<S: System>(system: S, said: Said) -> Self {
        let (queue, messages) = channel();
        let pictures = Arc::new(AtomicUsize::new(0));
        let dropped = Arc::new(AtomicBool::new(false));
        let installed = Arc::new(AtomicBool::new(system.installed() == Installed::Ready));
        let worker = Worker {
            system,
            said,
            queue: queue.clone(),
            pictures: Arc::clone(&pictures),
            dropped: Arc::clone(&dropped),
            installed: Arc::clone(&installed),
            camera: None,
            video: None,
            asked: false,
            setting_up: false,
            last: None,
            failed: false,
            watched: false,
            told: None,
        };
        thread::spawn(move || worker.run(&messages));
        WebcamHandle {
            queue,
            pictures,
            dropped,
            installed,
        }
    }

    /// Whether pictures can go to the webcam, so the camera outlives its page.
    pub fn installed(&self) -> bool {
        self.installed.load(Ordering::Relaxed)
    }

    fn send(&self, message: Message) {
        // The thread lives as long as the app does.
        let _ = self.queue.send(message);
    }

    pub fn video(&self, video: VideoState) {
        if video.stream == CAMERA_STREAM {
            self.send(Message::Video(video));
        }
    }

    /// One unit of the camera's stream as it came: stream, flags, time, then H.264. Never blocks.
    pub fn unit(&self, payload: &[u8]) {
        if self.pictures.fetch_add(1, Ordering::Relaxed) >= WAITING {
            self.pictures.fetch_sub(1, Ordering::Relaxed);
            self.dropped.store(true, Ordering::Relaxed);
            return;
        }
        self.send(Message::Unit(payload.to_vec()));
    }

    pub fn stop(&self) {
        self.send(Message::Stop);
    }

    pub fn setup(&self, remove: bool) {
        self.send(Message::Setup { remove });
    }

    /// Stops the camera and waits, a second at most, until it is gone.
    pub fn quit(&self) {
        let (done, gone) = channel();
        self.send(Message::Quit(done));
        let _ = gone.recv_timeout(Duration::from_secs(1));
    }
}

struct Worker<S: System> {
    system: S,
    said: Said,
    queue: Sender<Message>,
    pictures: Arc<AtomicUsize>,
    dropped: Arc<AtomicBool>,
    installed: Arc<AtomicBool>,
    camera: Option<S::Camera>,
    /// What the engine last said of the camera's stream.
    video: Option<VideoState>,
    /// A key frame is on its way.
    asked: bool,
    setting_up: bool,
    last: Option<Setup>,
    failed: bool,
    watched: bool,
    told: Option<(WebcamState, bool)>,
}

impl<S: System> Worker<S> {
    fn run(mut self, messages: &Receiver<Message>) {
        self.tell();
        for message in messages {
            if self.dropped.swap(false, Ordering::Relaxed) {
                let need = self.camera.as_ref().is_some_and(Camera::lost);
                self.ask(need);
            }
            let unit = matches!(message, Message::Unit(_));
            match message {
                Message::Video(video) => self.video(video),
                Message::Unit(payload) => {
                    self.pictures.fetch_sub(1, Ordering::Relaxed);
                    self.unit(&payload);
                }
                Message::Stop => {
                    // The stream is over even before the engine says so.
                    self.video = None;
                    self.stop();
                }
                Message::Setup { remove } => self.setup(remove),
                Message::SetupDone(result) => {
                    self.setting_up = false;
                    self.last = Some(result);
                    self.begin();
                }
                Message::Watched(watched) => self.watched = watched,
                Message::Quit(done) => {
                    self.stop();
                    let _ = done.send(());
                    return;
                }
            }
            if !unit {
                self.tell();
            }
        }
    }

    fn video(&mut self, video: VideoState) {
        self.video = Some(video);
        match video.state {
            Stage::Live => self.begin(),
            Stage::Off => {
                self.failed = false;
                self.stop();
            }
            // Gone for a moment: the camera stays, so that the program watching it keeps it.
            Stage::Waiting | Stage::Locked | Stage::Asking | Stage::Lost => {
                let need = self.camera.as_ref().is_some_and(Camera::lost);
                self.asked = false;
                self.ask(need);
            }
        }
    }

    /// Makes the camera appear if the stream is live and the camera is installed.
    fn begin(&mut self) {
        let Some(video) = self.video.filter(|v| v.state == Stage::Live) else {
            return;
        };
        if self.camera.is_some() || self.setting_up || self.system.installed() != Installed::Ready {
            return;
        }
        let full_hd = video.width.max(video.height) >= FULL_HD;
        let queue = self.queue.clone();
        let watched = Box::new(move |watched| {
            let _ = queue.send(Message::Watched(watched));
        });
        self.camera = self.system.start(full_hd, watched);
        self.failed = self.camera.is_none();
        self.asked = false;
        let need = self.camera.is_some();
        self.ask(need);
    }

    fn unit(&mut self, payload: &[u8]) {
        let (Some(camera), [_, flags, time @ ..]) = (&self.camera, payload) else {
            return;
        };
        let Some((time, data)) = time.split_first_chunk::<8>() else {
            return;
        };
        let key = flags & 1 == 1;
        if key {
            self.asked = false;
        }
        let need = camera.push(data, key, u64::from_le_bytes(*time));
        self.ask(need);
    }

    /// Once until a key frame arrives.
    fn ask(&mut self, need: bool) {
        if need && !self.asked {
            self.asked = true;
            (self.said.keyframe)();
        }
    }

    fn stop(&mut self) {
        if let Some(camera) = self.camera.take() {
            camera.stop();
        }
        self.watched = false;
        self.asked = false;
    }

    fn setup(&mut self, remove: bool) {
        if self.setting_up {
            return;
        }
        // A camera in use cannot be replaced or taken away.
        self.stop();
        self.setting_up = true;
        self.last = None;
        self.failed = false;
        let work = self.system.setup(remove);
        let queue = self.queue.clone();
        thread::spawn(move || {
            let _ = queue.send(Message::SetupDone(work()));
        });
    }

    fn state(&self, installed: Installed) -> WebcamState {
        if self.setting_up {
            return WebcamState::SettingUp;
        }
        match (self.last, installed) {
            (_, Installed::Unsupported) => WebcamState::Unsupported,
            (Some(Setup::Restart), _) => WebcamState::Restart,
            (Some(Setup::Refused), _) => WebcamState::Refused,
            (Some(Setup::Failed), _) => WebcamState::Failed,
            (_, Installed::Not) => WebcamState::NotInstalled,
            (_, Installed::Other) => WebcamState::OtherVersion,
            (_, Installed::Ready) if self.failed => WebcamState::Failed,
            (_, Installed::Ready) if self.watched => WebcamState::InUse,
            (_, Installed::Ready) => WebcamState::Ready,
        }
    }

    fn tell(&mut self) {
        let installed = self.system.installed();
        self.installed
            .store(installed == Installed::Ready, Ordering::Relaxed);
        // Units come thirty times a second; only a change is said.
        let now = (self.state(installed), self.camera.is_some());
        if self.told != Some(now) {
            self.told = Some(now);
            (self.said.changed)(now.0, now.1);
        }
    }
}
