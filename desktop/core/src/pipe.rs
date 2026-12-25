//! The engine on the other end of stdin and stdout.

use std::collections::{BTreeMap, HashMap};
use std::io::{Read, Write};
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::{Arc, Mutex, MutexGuard, OnceLock, PoisonError};
use std::thread;
use std::time::Duration;

use crate::protocol::{page, read_frame, write_json, Frame, Message, PROTOCOL, TO_APP_CAP};
use crate::video::{Gate, Verdict, VideoState, VideoUnit};
use crate::{Command, Engine, EngineError, Snapshot, Update, CAMERA_STREAM};

const HANDSHAKE: Duration = Duration::from_secs(10);
const ANSWER: Duration = Duration::from_secs(5);

/// What the engine has to say to the app.
#[derive(Debug, PartialEq)]
pub enum Event {
    Update(Update),
    /// Show the window, on this page or where the user was.
    Show(Option<&'static str>),
    Strings {
        rtl: bool,
        table: BTreeMap<String, String>,
    },
    Video(VideoState),
    /// Units were dropped: the engine must be asked for a key frame.
    Keyframe(u8),
    /// Quit, end of input or something that may not be sent: the app exits.
    Closed,
}

pub struct PipeEngine {
    output: Mutex<Box<dyn Write + Send>>,
    shared: Mutex<Shared>,
    events: Sender<Event>,
    /// One for the screen, one for the camera.
    gates: Mutex<[Gate; 2]>,
    videos: Sender<VideoUnit>,
    /// The webcam, which takes the camera's stream whatever the page does.
    tap: OnceLock<Tap>,
}

/// What the webcam hears, on the reader's thread and in the order it came: it must not block.
pub enum Tapped<'a> {
    State(VideoState),
    /// One unit, as the page takes it.
    Unit(&'a [u8]),
}

pub type Tap = Box<dyn Fn(Tapped<'_>) + Send + Sync>;

/// What the app hears: events, and apart from them the pictures, so that neither waits for the other.
pub type Started = (Arc<PipeEngine>, Receiver<Event>, Receiver<VideoUnit>);

#[derive(Default)]
struct Shared {
    state: Snapshot,
    /// Set by the engine's first `state`; before it nothing may be asked.
    ready: bool,
    next_id: u32,
    waiting: HashMap<u32, Sender<Result<(), EngineError>>>,
    listeners: Vec<Sender<Update>>,
}

impl Shared {
    fn publish(&mut self, update: &Update, events: &Sender<Event>) {
        self.listeners.retain(|l| l.send(update.clone()).is_ok());
        // The app is gone when nobody receives, and then there is nothing to do.
        let _ = events.send(Event::Update(update.clone()));
    }
}

impl PipeEngine {
    pub fn start(
        input: impl Read + Send + 'static,
        output: impl Write + Send + 'static,
        version: &str,
    ) -> Started {
        Self::start_with(input, output, version, HANDSHAKE)
    }

    pub fn start_with(
        input: impl Read + Send + 'static,
        output: impl Write + Send + 'static,
        version: &str,
        handshake: Duration,
    ) -> Started {
        let (events, received) = channel();
        let (videos, pictures) = channel();
        let engine = Arc::new(PipeEngine {
            output: Mutex::new(Box::new(output)),
            shared: Mutex::default(),
            events,
            gates: Mutex::default(),
            videos,
            tap: OnceLock::new(),
        });
        let (greeted, hello) = channel();
        let reader = Arc::clone(&engine);
        let version = version.to_string();
        thread::spawn(move || {
            reader.read(input, &version, &greeted);
            reader.close();
        });
        let watchdog = Arc::clone(&engine);
        thread::spawn(move || {
            if hello.recv_timeout(handshake).is_err() {
                watchdog.close();
            }
        });
        (engine, received, pictures)
    }

    fn shared(&self) -> MutexGuard<'_, Shared> {
        self.shared.lock().unwrap_or_else(PoisonError::into_inner)
    }

    fn send(&self, message: &Message) -> bool {
        let Ok(payload) = serde_json::to_vec(message) else {
            return false;
        };
        let mut output = self.output.lock().unwrap_or_else(PoisonError::into_inner);
        write_json(&mut *output, &payload).is_ok()
    }

    /// Set once, right after the start; what came before it is not repeated.
    pub fn tap(&self, tap: Tap) {
        let _ = self.tap.set(tap);
    }

    fn gate<T>(&self, stream: u8, f: impl FnOnce(&mut Gate) -> T) -> Option<T> {
        let mut gates = self.gates.lock().unwrap_or_else(PoisonError::into_inner);
        match stream {
            2 => Some(f(&mut gates[0])),
            3 => Some(f(&mut gates[1])),
            _ => None,
        }
    }

    /// The page has taken a unit of this stream, so there is room for another.
    pub fn video_taken(&self, stream: u8) {
        self.gate(stream, Gate::taken);
    }

    /// A new page holds nothing and can only start at a key frame.
    pub fn video_reset(&self) {
        let mut gates = self.gates.lock().unwrap_or_else(PoisonError::into_inner);
        *gates = Default::default();
    }

    fn picture(&self, stream: u8, key: bool, payload: Vec<u8>) {
        if let Some(tap) = self.tap.get().filter(|_| stream == CAMERA_STREAM) {
            tap(Tapped::Unit(&payload));
        }
        match self.gate(stream, |gate| gate.offer(key)) {
            // The app is gone when nobody receives, and then there is nothing to do.
            Some(Verdict::Pass) => {
                let _ = self.videos.send(VideoUnit { stream, payload });
            }
            Some(Verdict::Ask) => {
                let _ = self.events.send(Event::Keyframe(stream));
            }
            Some(Verdict::Drop) | None => {}
        }
    }

    fn close(&self) {
        // Dropping the senders fails whatever still waits for an answer.
        self.shared().waiting.clear();
        let _ = self.events.send(Event::Closed);
    }

    /// Routes what arrives until the input ends or breaks the contract. It never calls into the window
    /// system: a tray call waits for the main thread, which may be waiting for an answer from here.
    fn read(&self, mut input: impl Read, version: &str, greeted: &Sender<()>) {
        let mut next = || -> Option<Message> {
            loop {
                match read_frame(&mut input, TO_APP_CAP) {
                    Ok(Frame::Json(payload)) => return serde_json::from_slice(&payload).ok(),
                    Ok(Frame::Video {
                        stream,
                        key,
                        payload,
                    }) => self.picture(stream, key, payload),
                    Err(_) => return None,
                }
            }
        };

        let Some(Message::Hello {
            protocol: PROTOCOL,
            version: theirs,
            rtl,
            strings,
        }) = next()
        else {
            return;
        };
        if theirs != version {
            return;
        }
        let _ = greeted.send(());
        if let Some(table) = strings {
            let rtl = rtl.unwrap_or(false);
            let _ = self.events.send(Event::Strings { rtl, table });
        }
        let ours = Message::Hello {
            protocol: PROTOCOL,
            version: version.to_string(),
            rtl: None,
            strings: None,
        };
        if !self.send(&ours) {
            return;
        }

        while let Some(message) = next() {
            match message {
                Message::State { state } => {
                    let mut shared = self.shared();
                    let updates = state.changes_since(&shared.state);
                    shared.state = *state;
                    shared.ready = true;
                    for update in &updates {
                        shared.publish(update, &self.events);
                    }
                }
                Message::Update(update) => {
                    let mut shared = self.shared();
                    shared.state.apply(update.clone());
                    shared.publish(&update, &self.events);
                }
                Message::Video(video) => {
                    if !video.valid() {
                        return;
                    }
                    if let Some(tap) = self.tap.get().filter(|_| video.stream == CAMERA_STREAM) {
                        tap(Tapped::State(video));
                    }
                    let _ = self.events.send(Event::Video(video));
                }
                Message::Strings { rtl, strings } => {
                    let _ = self.events.send(Event::Strings {
                        rtl,
                        table: strings,
                    });
                }
                Message::Show { page: name } => {
                    let _ = self
                        .events
                        .send(Event::Show(name.as_deref().and_then(page)));
                }
                Message::Answer { id, ok, error } => {
                    // An answer that comes too late has nobody waiting.
                    if let Some(waiting) = self.shared().waiting.remove(&id) {
                        let result = match ok {
                            true => Ok(()),
                            false => {
                                Err(EngineError::from_code(error.as_deref().unwrap_or_default()))
                            }
                        };
                        let _ = waiting.send(result);
                    }
                }
                Message::Quit => return,
                // A second hello, or a command, which only the app sends.
                Message::Hello { .. } | Message::Command { .. } => return,
            }
        }
    }

    pub fn dispatch_within(&self, command: Command, limit: Duration) -> Result<(), EngineError> {
        let (sender, answer) = channel();
        let id = {
            let mut shared = self.shared();
            if let Command::DragOver { over } = command {
                let mut files = shared.state.files.clone();
                files.dragging = over;
                let update = Update::Files(files);
                shared.state.apply(update.clone());
                shared.publish(&update, &self.events);
                return Ok(());
            }
            if !shared.ready {
                return Err(EngineError::Failed);
            }
            shared.next_id = shared.next_id.wrapping_add(1);
            let id = shared.next_id;
            shared.waiting.insert(id, sender);
            id
        };
        if !self.send(&Message::Command { id, command }) {
            self.shared().waiting.remove(&id);
            return Err(EngineError::Invalid);
        }
        answer.recv_timeout(limit).unwrap_or_else(|_| {
            self.shared().waiting.remove(&id);
            Err(EngineError::Failed)
        })
    }
}

impl Engine for PipeEngine {
    fn dispatch(&self, command: Command) -> Result<(), EngineError> {
        self.dispatch_within(command, ANSWER)
    }

    fn subscribe(&self) -> (Snapshot, Receiver<Update>) {
        let (sender, receiver) = channel();
        let mut shared = self.shared();
        shared.listeners.push(sender);
        (shared.state.clone(), receiver)
    }
}
