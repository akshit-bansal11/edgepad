// No console window behind the app on Windows.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod shell;
mod taskbar;

use std::collections::BTreeMap;
use std::path::PathBuf;
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::thread;
use std::time::Duration;

use edgepad_core::{
    set_strings, Command, Engine, Event, PipeEngine, SampleEngine, Scenario, Snapshot,
};
use serde::Serialize;
use serde_json::{json, Value};
use tauri::ipc::Channel;
use tauri::{AppHandle, Manager, RunEvent, State};

/// What outlives the window: the engine, the state as last heard, and where the user was.
pub struct App {
    engine: Arc<dyn Engine>,
    /// The real engine is on stdin and stdout, and it decides when the app ends.
    pub piped: bool,
    pub data: Option<PathBuf>,
    view: Mutex<View>,
    commands: Sender<Command>,
}

pub struct View {
    pub state: Snapshot,
    pub page: String,
    /// The engine's words, which the pages use before their own English ones.
    strings: BTreeMap<String, String>,
    rtl: bool,
    page_link: Option<Channel<Value>>,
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
    pub fn view(&self) -> MutexGuard<'_, View> {
        self.view.lock().unwrap_or_else(PoisonError::into_inner)
    }

    /// For the tray, the window and the drop target. It returns at once, so that the main thread never
    /// waits for the engine, and commands keep their order.
    pub fn run(&self, command: Command) {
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
}

/// The page asks once: the state now, and `updates` carries every change after it.
#[tauri::command]
fn connect(app: State<'_, App>, updates: Channel<Value>) -> Hello {
    let mut view = app.view();
    view.page_link = Some(updates);
    Hello {
        state: view.state.clone(),
        page: view.page.clone(),
        rtl: view.rtl,
        strings: view.strings.clone(),
    }
}

#[tauri::command]
async fn dispatch(app: State<'_, App>, command: Command) -> Result<(), String> {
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
            Event::Strings { rtl, table } => {
                set_strings(table.clone());
                let mut view = app.view();
                view.tell(json!({ "key": "strings", "value": { "rtl": rtl, "strings": table } }));
                view.rtl = rtl;
                view.strings = table;
                drop(view);
                shell::redraw(handle);
            }
            Event::Show(page) => shell::open(handle, page),
            Event::Closed => {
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

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let piped = args.iter().any(|a| a == "--engine");
    let data = args
        .iter()
        .position(|a| a == "--data")
        .and_then(|at| args.get(at + 1))
        .map(PathBuf::from);
    let (engine, events): (Arc<dyn Engine>, _) = if piped {
        let (pipe, events) = PipeEngine::start(
            std::io::stdin(),
            std::io::stdout(),
            // The exe's own version, set by CI: the engine refuses another.
            option_env!("EDGEPAD_VERSION").unwrap_or(env!("CARGO_PKG_VERSION")),
        );
        (pipe, events)
    } else {
        sample()
    };
    let (commands, queued) = channel::<Command>();
    let app = App {
        piped,
        data,
        view: Mutex::new(View {
            state: engine.subscribe().0,
            page: "home".into(),
            strings: BTreeMap::new(),
            rtl: false,
            page_link: None,
        }),
        commands,
        engine: Arc::clone(&engine),
    };
    // The engine starts the app hidden and says when to show; alone, the app shows itself.
    let show = !piped && !args.iter().any(|a| a == "--tray");

    let built = tauri::Builder::default()
        .manage(app)
        .invoke_handler(tauri::generate_handler![connect, dispatch, remember_page])
        .on_window_event(shell::window_event)
        .setup(move |tauri_app| {
            let handle = tauri_app.handle().clone();
            shell::create_tray(&handle)?;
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
            thread::spawn(move || listen(&handle, events));
            Ok(())
        })
        .build(tauri::generate_context!());

    match built {
        // Closing the window drops the web view; only Quit ends the process.
        Ok(built) => built.run(|_, event| {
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
