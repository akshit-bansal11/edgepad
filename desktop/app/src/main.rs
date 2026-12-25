// No console window behind the app on Windows.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod shell;
mod taskbar;

use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::thread;

use edgepad_core::{Command, Engine, SampleEngine, Scenario, Snapshot, Update};
use serde::Serialize;
use tauri::ipc::Channel;
use tauri::{Manager, RunEvent, State};

/// What outlives the window: the engine, the state as last heard, and where the user was.
pub struct App {
    engine: Arc<dyn Engine>,
    view: Mutex<View>,
}

pub struct View {
    pub state: Snapshot,
    pub page: String,
    page_link: Option<Channel<Update>>,
}

impl App {
    pub fn view(&self) -> MutexGuard<'_, View> {
        self.view.lock().unwrap_or_else(PoisonError::into_inner)
    }

    /// For the tray and the drop target, where there is no page to tell: a refusal opens nothing.
    pub fn run(&self, command: Command) {
        let _ = self.engine.dispatch(command);
    }
}

#[derive(Serialize)]
struct Hello {
    state: Snapshot,
    page: String,
}

/// The page asks once: the state now, and `updates` carries every change after it.
#[tauri::command]
fn connect(app: State<'_, App>, updates: Channel<Update>) -> Hello {
    let mut view = app.view();
    view.page_link = Some(updates);
    Hello {
        state: view.state.clone(),
        page: view.page.clone(),
    }
}

#[tauri::command]
fn dispatch(app: State<'_, App>, command: Command) -> Result<(), String> {
    app.engine
        .dispatch(command)
        .map_err(|e| e.key().to_string())
}

#[tauri::command]
fn remember_page(app: State<'_, App>, page: String) {
    app.view().page = page;
}

fn main() {
    let sample = SampleEngine::new(Scenario::Connected);
    sample.start_clock();
    let engine: Arc<dyn Engine> = Arc::new(sample);
    let (state, updates) = engine.subscribe();
    let app = App {
        engine,
        view: Mutex::new(View {
            state,
            page: "home".into(),
            page_link: None,
        }),
    };

    let built = tauri::Builder::default()
        // First, so that a second start does nothing but show the first one's window.
        .plugin(tauri_plugin_single_instance::init(|handle, _, _| {
            shell::open(handle, None);
        }))
        .manage(app)
        .invoke_handler(tauri::generate_handler![connect, dispatch, remember_page])
        .on_window_event(shell::window_event)
        .setup(move |tauri_app| {
            let handle = tauri_app.handle().clone();
            shell::create_tray(&handle)?;
            if !std::env::args().any(|a| a == "--tray") {
                shell::open(&handle, None);
            }
            thread::spawn(move || {
                for update in updates {
                    let app = handle.state::<App>();
                    let mut view = app.view();
                    view.state.apply(update.clone());
                    if let Some(link) = &view.page_link {
                        // A closed window has no page to tell.
                        let _ = link.send(update);
                    }
                    drop(view);
                    shell::refresh(&handle);
                }
            });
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
        Err(error) => {
            eprintln!("Edgepad could not start: {error}");
            std::process::exit(1);
        }
    }
}
