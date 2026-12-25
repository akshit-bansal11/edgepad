//! The window and the tray icon.

use std::sync::{Mutex, PoisonError};
use std::thread;
use std::time::Duration;

use edgepad_core::{
    action, closing, mark_icon, menu, tooltip, Action, Command, Dots, Fault, Item, Snapshot,
    Switch, Theme, CAMERA_STREAM,
};
use tauri::image::Image;
use tauri::menu::{CheckMenuItem, IsMenuItem, Menu, MenuItem, PredefinedMenuItem, Submenu};
use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
#[cfg(windows)]
use tauri::UserAttentionType;
use tauri::{
    AppHandle, DragDropEvent, Manager, Webview, WebviewUrl, WebviewWindow, WebviewWindowBuilder,
    Window, WindowEvent, Wry,
};

use crate::{captures, taskbar, App};

const TRAY: &str = "edgepad";
const DARK: &[u8] = include_bytes!("../../../windows/src/Edgepad/Assets/tray-dark.ico");
const LIGHT: &[u8] = include_bytes!("../../../windows/src/Edgepad/Assets/tray-light.ico");

/// Everything the tray icon is drawn from.
type Tray = (Vec<Item>, Dots, String);

/// What the tray and the window frame show now, so that a transfer's progress redraws neither.
#[derive(Default)]
struct Shown {
    tray: Mutex<Option<Tray>>,
    viewer: Mutex<Option<Option<String>>>,
    frame: Mutex<Option<(Theme, bool)>>,
}

/// Shows the window, making it again if it was closed, on `page` or where the user last was.
/// Only for something the person did: a click in the tray, or starting the app.
pub fn open(handle: &AppHandle, page: Option<&'static str>) {
    let handle = handle.clone();
    // Building a window inside an event handler deadlocks on Windows.
    thread::spawn(move || {
        if let Some(window) = handle.get_webview_window("main") {
            // Showing is best effort: a failure leaves the window as it was.
            let _ = window.unminimize();
            let _ = window.show();
            front(&window);
            if let Some(page) = page {
                let _ = window.eval(format!("location.hash = '{page}'"));
            }
            return;
        }
        if let Some(page) = page {
            handle.state::<App>().view().page = page.into();
        }
        let url = WebviewUrl::App("index.html".into());
        let mut window = WebviewWindowBuilder::new(&handle, "main", url)
            .title("Edgepad")
            .inner_size(1080.0, 720.0)
            .min_inner_size(760.0, 520.0)
            // A focused window is forced to the front with a made-up Alt press; see `front`.
            .focused(false);
        if let Some(data) = handle.state::<App>().data.clone() {
            window = window.data_directory(data);
        }
        match window.build() {
            Ok(window) => {
                dress(&handle);
                front(&window);
            }
            Err(_) => handle.state::<App>().run(Command::Failed {
                what: Fault::Webview,
            }),
        }
    });
}

/// Brings the window to the front, with the keyboard in the page. Never with `set_focus` of the
/// window: when Windows refuses, that sends a left Alt press and release to the whole system, which
/// breaks Alt+Tab switchers. Refused here, the window stays behind and its taskbar button flashes.
fn front(window: &WebviewWindow) {
    #[cfg(windows)]
    {
        use windows_sys::Win32::UI::WindowsAndMessaging::SetForegroundWindow;
        let Ok(handle) = window.hwnd() else {
            return;
        };
        // SAFETY: takes the handle of a window that exists and touches no memory.
        if unsafe { SetForegroundWindow(handle.0) } == 0 {
            let _ = window.request_user_attention(Some(UserAttentionType::Informational));
            return;
        }
    }
    // The web view's own focus, which sends nothing.
    let webview: &Webview = window.as_ref();
    let _ = webview.set_focus();
}

/// Gives the system's title bar the chosen theme, and keeps the window on top if asked.
fn dress(handle: &AppHandle) {
    let Some(window) = handle.get_webview_window("main") else {
        return;
    };
    let (theme, on_top) = {
        let app = handle.state::<App>();
        let view = app.view();
        let settings = &view.state.settings;
        (settings.theme, settings.is_on(Switch::KeepOnTop))
    };
    let theme = match theme {
        Theme::System => None,
        Theme::Light => Some(tauri::Theme::Light),
        Theme::Dark => Some(tauri::Theme::Dark),
    };
    // Neither is worth an error message.
    let _ = window.set_theme(theme);
    let _ = window.set_always_on_top(on_top);
}

pub fn window_event(window: &Window, event: &WindowEvent) {
    let app = window.state::<App>();
    if let WindowEvent::CloseRequested { api, .. } = event {
        if captures::recording(&app) {
            api.prevent_close();
            end_recording(window.clone());
        } else if app.hold("close") {
            api.prevent_close();
        }
        return;
    }
    if matches!(event, WindowEvent::Destroyed) {
        let shown: Vec<u8> = {
            let mut view = app.view();
            view.video_link = None;
            view.unsaved = false;
            // The webcam's stream goes on without the window.
            let kept = app.webcam_installed();
            let shown = closing(view.videos.values(), kept);
            // The next page starts with nothing up, until the engine says otherwise.
            view.videos
                .retain(|stream, _| kept && *stream == CAMERA_STREAM);
            shown
        };
        app.video_reset();
        for stream in shown {
            app.run(Command::CloseVideo { stream });
        }
        // There is no page to tell if it fails.
        let _ = captures::finish(&app);
        // A page that is gone cannot let go of what it held.
        app.run(Command::CloseSecurity);
        app.run(Command::ClosePairing);
        return;
    }
    let WindowEvent::DragDrop(drag) = event else {
        return;
    };
    if !matches!(app.view().page.as_str(), "home" | "files") {
        return;
    }
    match drag {
        DragDropEvent::Enter { .. } => app.run(Command::DragOver { over: true }),
        DragDropEvent::Leave => app.run(Command::DragOver { over: false }),
        DragDropEvent::Drop { paths, .. } => {
            app.run(Command::DragOver { over: false });
            let paths = paths.iter().map(|p| p.display().to_string()).collect();
            app.run(Command::SendFiles { paths });
        }
        _ => {}
    }
}

/// Lets the page write the end of its recording, then closes the window. A page that does not answer
/// within three seconds is not waited for.
fn end_recording(window: Window) {
    window
        .state::<App>()
        .view()
        .tell(serde_json::json!({ "key": "finish", "value": null }));
    thread::spawn(move || {
        let app = window.state::<App>();
        for _ in 0..30 {
            if !captures::recording(&app) {
                break;
            }
            thread::sleep(Duration::from_millis(100));
        }
        let _ = captures::finish(&app);
        // Unlike close, this asks nobody.
        let _ = window.destroy();
    });
}

pub fn create_tray(handle: &AppHandle) -> tauri::Result<()> {
    // Nobody is viewing yet, so there is nothing to tell the engine.
    handle.manage(Shown {
        viewer: Mutex::new(Some(None)),
        ..Shown::default()
    });
    TrayIconBuilder::with_id(TRAY)
        .tooltip("Edgepad")
        .show_menu_on_left_click(false)
        .on_menu_event(|handle, event| chosen(handle, event.id().as_ref()))
        .on_tray_icon_event(|tray, event| {
            if let TrayIconEvent::Click {
                button: MouseButton::Left,
                button_state: MouseButtonState::Up,
                ..
            } = event
            {
                open(tray.app_handle(), None);
            }
        })
        .build(handle)?;
    refresh(handle);
    let handle = handle.clone();
    thread::spawn(move || {
        taskbar::watch(|| {
            redraw(&handle);
        });
    });
    Ok(())
}

fn chosen(handle: &AppHandle, id: &str) {
    let app = handle.state::<App>();
    let state = {
        let view = app.view();
        let mut state = view.state.clone();
        state.camera.live |= view.webcam_running;
        state
    };
    match action(id, &state) {
        Some(Action::Open(page)) => open(handle, page),
        Some(Action::Run(command)) => app.run(command),
        Some(Action::OpenAndRun(page, command)) => {
            open(handle, Some(page));
            app.run(command);
        }
        // Only the user's own Quit waits for this; the engine's shutdown, an update and sign-out do not.
        Some(Action::Quit) if app.piped && app.hold("quit") => open(handle, None),
        // The engine asks its own questions first, and then ends the app.
        Some(Action::Quit) if app.piped => app.run(Command::Quit),
        Some(Action::Quit) => handle.exit(0),
        None => {}
    }
}

/// Draws the tray again even if nothing in the state changed: the taskbar or the words did.
pub fn redraw(handle: &AppHandle) {
    forget(&handle.state::<Shown>().tray);
    refresh(handle);
}

/// Brings the tray, and the window's frame, up to date with the state. The work is left for the main
/// thread and not waited for: a thread the main thread may be waiting for can ask for it.
pub fn refresh(handle: &AppHandle) {
    let main = handle.clone();
    // Refused only while the app is going away. On the main thread itself it runs at once.
    let _ = handle.run_on_main_thread(move || apply(&main));
}

fn apply(handle: &AppHandle) {
    let app = handle.state::<App>();
    let (mut state, running): (Snapshot, bool) = {
        let view = app.view();
        (view.state.clone(), view.webcam_running)
    };
    // The webcam is shown, and can be stopped, even where the engine does not count it.
    state.camera.live |= running;
    let shown = handle.state::<Shown>();
    let frame = (
        state.settings.theme,
        state.settings.is_on(Switch::KeepOnTop),
    );
    if changed(&shown.frame, &frame) {
        dress(handle);
    }
    let dots = Dots {
        connected: state.status.connected,
        viewed: state.screen.viewer.is_some() || running,
        update: state.alerts.update.is_some(),
    };
    let next = (menu(&state), dots, tooltip(&state));
    if !changed(&shown.tray, &next) {
        return;
    }
    let Some(tray) = handle.tray_by_id(TRAY) else {
        return;
    };
    let applied = build_menu(handle, &next.0)
        .and_then(|m| tray.set_menu(Some(m)))
        .and_then(|()| tray.set_icon(Some(icon(dots)?)));
    // The engine counts a view as announced only while the row that stops it is really there.
    let viewer = match applied {
        Ok(()) => state.screen.viewer,
        Err(_) => {
            forget(&shown.tray);
            None
        }
    };
    // A tooltip that cannot be set is not worth a message.
    let _ = tray.set_tooltip(Some(&next.2));
    if changed(&shown.viewer, &viewer) {
        app.run(Command::Marked { viewer });
    }
}

/// Remembers `next`, and says whether it differs.
fn changed<T: Clone + PartialEq>(last: &Mutex<Option<T>>, next: &T) -> bool {
    let mut last = last.lock().unwrap_or_else(PoisonError::into_inner);
    let differs = last.as_ref() != Some(next);
    *last = Some(next.clone());
    differs
}

fn forget<T>(last: &Mutex<Option<T>>) {
    *last.lock().unwrap_or_else(PoisonError::into_inner) = None;
}

fn build_menu(handle: &AppHandle, items: &[Item]) -> tauri::Result<Menu<Wry>> {
    let menu = Menu::new(handle)?;
    for entry in entries(handle, items)? {
        menu.append(entry.as_ref())?;
    }
    Ok(menu)
}

fn entries(handle: &AppHandle, items: &[Item]) -> tauri::Result<Vec<Box<dyn IsMenuItem<Wry>>>> {
    let mut built = Vec::new();
    for item in items {
        let entry: Box<dyn IsMenuItem<Wry>> = match item {
            Item::Status(label) => Box::new(MenuItem::new(handle, label, false, None::<&str>)?),
            Item::Button { id, label, enabled } => Box::new(MenuItem::with_id(
                handle,
                *id,
                label,
                *enabled,
                None::<&str>,
            )?),
            Item::Check {
                id,
                label,
                enabled,
                on,
            } => Box::new(CheckMenuItem::with_id(
                handle,
                *id,
                label,
                *enabled,
                *on,
                None::<&str>,
            )?),
            Item::Submenu { label, items } => Box::new(Submenu::with_items(
                handle,
                label,
                true,
                &entries(handle, items)?
                    .iter()
                    .map(Box::as_ref)
                    .collect::<Vec<_>>(),
            )?),
            Item::Separator => Box::new(PredefinedMenuItem::separator(handle)?),
        };
        built.push(entry);
    }
    Ok(built)
}

/// The tile that matches the taskbar, with its marks.
fn icon(dots: Dots) -> tauri::Result<Image<'static>> {
    let dark = taskbar::is_dark();
    let tile = Image::from_bytes(if dark { DARK } else { LIGHT })?;
    let (width, height) = (tile.width(), tile.height());
    let mut rgba = tile.rgba().to_vec();
    mark_icon(&mut rgba, width, dots, dark);
    Ok(Image::new_owned(rgba, width, height))
}
