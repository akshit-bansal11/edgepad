// No console window behind the app on Windows.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod captures;
mod shell;
mod taskbar;
mod webcam;

use std::collections::BTreeMap;
use std::path::PathBuf;
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::{Arc, Mutex, MutexGuard, OnceLock, PoisonError};
use std::thread;
use std::time::Duration;

use edgepad_core::{
    set_strings, Command, Engine, Event, PipeEngine, SampleEngine, Scenario, Snapshot, VideoState,
    VideoUnit, WebcamHandle, WebcamState,
};
use serde::Serialize;
use serde_json::{json, Value};
use tauri::ipc::{Channel, InvokeResponseBody};
use tauri::{AppHandle, Manager, RunEvent, State};

/// What outlives the window: the engine, the state as last heard, and where the user was.
pub struct App {
    engine: Arc<dyn Engine>,
    /// The real engine is on stdin and stdout, and it decides when the app ends.
    pub piped: bool,
    pub data: Option<PathBuf>,
    view: Mutex<View>,
    commands: Sender<Command>,
    /// The real engine's pictures are queued here; the sample has none.
    pipe: Option<Arc<PipeEngine>>,
    pub captures: captures::Store,
    /// Only with the real engine, on Windows.
    pub webcam: OnceLock<WebcamHandle>,
}

pub struct View {
    pub state: Snapshot,
    pub page: String,
    /// The engine's words, which the pages use before their own English ones.
    strings: BTreeMap<String, String>,
    rtl: bool,
    page_link: Option<Channel<Value>>,
    /// Where the pictures go, as bytes.
    pub video_link: Option<Channel<InvokeResponseBody>>,
    /// What the engine last said of each stream.
    pub videos: BTreeMap<u8, VideoState>,
    /// The page holds something typed and not saved.
    pub unsaved: bool,
    /// The page was asked about it and has not answered anything since.
    asked: bool,
    /// What the Camera page says of the webcam; none hides it.
    webcam: Option<WebcamState>,
    /// The phone is a webcam now.
    pub webcam_running: bool,
}

impl View {
    /// One `{ key, value }` to the page, if there is one.
    fn tell(&self, message: Value) {
        if let Some(link) = &self.page_link {
            // A closed window has no page to tell.
            let _ = link.send(message);
        }
    }
}

impl App {
    /// Stop ends the webcam at once, whoever said it: the page or the tray.
    fn before(&self, command: &Command) {
        if matches!(command, Command::CameraLive { on: false, .. }) {
            if let Some(webcam) = self.webcam.get() {
                webcam.stop();
            }
        }
    }

    /// Whether the camera's stream goes on without a page.
    pub fn webcam_installed(&self) -> bool {
        self.webcam.get().is_some_and(WebcamHandle::installed)
    }

    pub fn quit_webcam(&self) {
        if let Some(webcam) = self.webcam.get() {
            webcam.quit();
        }
    }

    pub fn video_taken(&self, stream: u8) {
        if let Some(pipe) = &self.pipe {
            pipe.video_taken(stream);
        }
    }

    /// Nothing is on its way to a page any more.
    pub fn video_reset(&self) {
        if let Some(pipe) = &self.pipe {
            pipe.video_reset();
        }
    }

    pub fn view(&self) -> MutexGuard<'_, View> {
        self.view.lock().unwrap_or_else(PoisonError::into_inner)
    }

    /// True: the page holds unsaved work and has now been asked, so `then` ("quit" or "close") does not
    /// happen yet. A page that never reacted is not waited for a second time.
    pub fn hold(&self, then: &str) -> bool {
        let mut view = self.view();
        if !view.unsaved || view.asked {
            return false;
        }
        view.asked = true;
        view.tell(json!({ "key": "unsaved", "value": then }));
        true
    }

    /// For the tray, the window and the drop target. It returns at once, so that the main thread never
    /// waits for the engine, and commands keep their order.
    pub fn run(&self, command: Command) {
        self.before(&command);
        // The thread that takes them lives as long as the app.
        let _ = self.commands.send(command);
    }
}

#[derive(Serialize)]
struct Hello {
    state: Snapshot,
    page: String,
    rtl: bool,
    strings: BTreeMap<String, String>,
    videos: Vec<VideoState>,
    captures: Vec<captures::Shot>,
    webcam: Option<WebcamState>,
}

/// The page asks once: the state now; `updates` carries every change after it, and `pictures` the video.
#[tauri::command]
fn connect(
    app: State<'_, App>,
    updates: Channel<Value>,
    pictures: Channel<InvokeResponseBody>,
) -> Hello {
    app.video_reset();
    let captures = captures::shots(&app);
    let mut view = app.view();
    view.page_link = Some(updates);
    view.unsaved = false;
    view.video_link = Some(pictures);
    Hello {
        state: view.state.clone(),
        page: view.page.clone(),
        rtl: view.rtl,
        strings: view.strings.clone(),
        videos: view.videos.values().copied().collect(),
        captures,
        webcam: view.webcam,
    }
}

#[tauri::command]
async fn dispatch(app: State<'_, App>, command: Command) -> Result<(), String> {
    app.before(&command);
    let engine = Arc::clone(&app.engine);
    let asked = tauri::async_runtime::spawn_blocking(move || {
        allow_foreground();
        engine.dispatch(command)
    });
    match asked.await {
        Ok(answer) => answer.map_err(|e| e.key().to_string()),
        Err(_) => Err("error.failed".into()),
    }
}

#[tauri::command]
fn set_unsaved(app: State<'_, App>, unsaved: bool) {
    let mut view = app.view();
    view.unsaved = unsaved;
    view.asked = false;
}

#[tauri::command]
fn remember_page(app: State<'_, App>, page: String) {
    app.view().page = page;
}

/// Lets the engine's dialogs come to the front: only the process the user just clicked in may say so.
#[cfg(windows)]
fn allow_foreground() {
    #[link(name = "user32")]
    extern "system" {
        fn AllowSetForegroundWindow(process: u32) -> i32;
    }
    // SAFETY: takes a number and touches no memory; u32::MAX is "any process".
    unsafe { AllowSetForegroundWindow(u32::MAX) };
}

#[cfg(not(windows))]
fn allow_foreground() {}

/// The sample engine speaks like the real one.
fn sample() -> (Arc<dyn Engine>, Receiver<Event>) {
    let sample = SampleEngine::new(Scenario::Connected);
    sample.start_clock();
    let (_, updates) = sample.subscribe();
    let (sender, events) = channel();
    thread::spawn(move || {
        for update in updates {
            if sender.send(Event::Update(update)).is_err() {
                return;
            }
        }
    });
    (Arc::new(sample), events)
}

/// Passes what the engine says on to the state, the page and the tray.
fn listen(handle: &AppHandle, events: Receiver<Event>) {
    let app = handle.state::<App>();
    for event in events {
        match event {
            Event::Update(update) => {
                let mut view = app.view();
                view.state.apply(update.clone());
                view.tell(json!(update));
            }
            Event::Video(video) => {
                let mut view = app.view();
                view.videos.insert(video.stream, video);
                view.tell(json!({ "key": "video", "value": video }));
            }
            Event::Keyframe(stream) => app.run(Command::VideoKeyframe { stream }),
            Event::Strings { rtl, table } => {
                set_strings(words(handle, table.clone()));
                let mut view = app.view();
                view.tell(json!({ "key": "strings", "value": { "rtl": rtl, "strings": table } }));
                view.rtl = rtl;
                view.strings = table;
                drop(view);
                shell::redraw(handle);
            }
            Event::Show(page) => shell::open(handle, page),
            Event::Closed => {
                // There is no page to tell if it fails.
                let _ = captures::finish(&app);
                app.quit_webcam();
                // Gone within two seconds, even if the main thread is stuck.
                thread::spawn(|| {
                    thread::sleep(Duration::from_secs(1));
                    std::process::exit(0);
                });
                handle.exit(0);
                return;
            }
        }
        shell::refresh(handle);
    }
}

/// The tray's words: the app's file for the engine's language, with the engine's own on top.
fn words(handle: &AppHandle, sent: BTreeMap<String, String>) -> BTreeMap<String, String> {
    // A language without a file is said in English.
    let mut table: BTreeMap<String, String> = sent
        .get("common.language")
        .and_then(|code| {
            handle
                .asset_resolver()
                .get(format!("strings/{code}.json"))
        })
        .and_then(|file| serde_json::from_slice(&file.bytes).ok())
        .unwrap_or_default();
    table.extend(sent);
    table
}

/// Passes the pictures on to the page. They have their own thread, so that no other message waits for one.
fn pass_pictures(handle: &AppHandle, pictures: Receiver<VideoUnit>) {
    let app = handle.state::<App>();
    for unit in pictures {
        let link = app.view().video_link.clone();
        let sent = link.is_some_and(|l| l.send(InvokeResponseBody::Raw(unit.payload)).is_ok());
        if !sent {
            app.video_taken(unit.stream);
        }
    }
}

#[tauri::command]
fn video_taken(app: State<'_, App>, stream: u8) {
    app.video_taken(stream);
}

/// The page's full screen fills only the web view unless the window goes with it.
#[tauri::command]
fn full_screen(window: tauri::Window, on: bool) {
    // The picture still shows if the window cannot.
    let _ = window.set_fullscreen(on);
}

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let piped = args.iter().any(|a| a == "--engine");
    let data = args
        .iter()
        .position(|a| a == "--data")
        .and_then(|at| args.get(at + 1))
        .map(PathBuf::from);
    let mut pipe = None;
    let mut pictures = None;
    let (engine, events): (Arc<dyn Engine>, _) = if piped {
        let (started, events, video) = PipeEngine::start(
            std::io::stdin(),
            std::io::stdout(),
            // The exe's own version, set by CI: the engine refuses another.
            option_env!("EDGEPAD_VERSION").unwrap_or(env!("CARGO_PKG_VERSION")),
        );
        pipe = Some(Arc::clone(&started));
        pictures = Some(video);
        (started, events)
    } else {
        sample()
    };
    let (commands, queued) = channel::<Command>();
    let app = App {
        piped,
        data,
        view: Mutex::new(View {
            unsaved: false,
            asked: false,
            state: engine.subscribe().0,
            page: "home".into(),
            strings: BTreeMap::new(),
            rtl: false,
            page_link: None,
            video_link: None,
            videos: BTreeMap::new(),
            webcam: None,
            webcam_running: false,
        }),
        commands,
        pipe,
        captures: captures::Store::default(),
        webcam: OnceLock::new(),
        engine: Arc::clone(&engine),
    };
    // The engine starts the app hidden and says when to show; alone, the app shows itself.
    let show = !piped && !args.iter().any(|a| a == "--tray");

    let built = tauri::Builder::default()
        .manage(app)
        .invoke_handler(tauri::generate_handler![
            connect,
            dispatch,
            remember_page,
            set_unsaved,
            video_taken,
            full_screen,
            captures::save_photo,
            captures::record_start,
            captures::record_write,
            captures::record_end,
            captures::show_capture,
            webcam::webcam_setup
        ])
        .on_window_event(shell::window_event)
        .setup(move |tauri_app| {
            let handle = tauri_app.handle().clone();
            shell::create_tray(&handle)?;
            webcam::start(&handle);
            if show {
                shell::open(&handle, None);
            }
            let refused = handle.clone();
            thread::spawn(move || {
                for command in queued {
                    allow_foreground();
                    if let Err(error) = engine.dispatch(command) {
                        let app = refused.state::<App>();
                        app.view()
                            .tell(json!({ "key": "refused", "value": error.key() }));
                    }
                }
            });
            if let Some(pictures) = pictures.take() {
                let shown = handle.clone();
                thread::spawn(move || pass_pictures(&shown, pictures));
            }
            thread::spawn(move || listen(&handle, events));
            Ok(())
        })
        .build(tauri::generate_context!());

    match built {
        // Closing the window drops the web view; only Quit ends the process.
        Ok(built) => built.run(|handle, event| {
            if matches!(event, RunEvent::Exit) {
                let _ = captures::finish(&handle.state::<App>());
                handle.state::<App>().quit_webcam();
            }
            if let RunEvent::ExitRequested {
                code: None, api, ..
            } = event
            {
                api.prevent_exit();
            }
        }),
        // There is no console and no log here; the engine sees the app end.
        Err(_) => std::process::exit(1),
    }
}
