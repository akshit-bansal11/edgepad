//! The window and the tray icon.

use std::sync::{Mutex, PoisonError};
use std::thread;

use edgepad_core::{action, mark_icon, menu, Action, Command, Item, Snapshot, Switch, Theme};
use tauri::image::Image;
use tauri::menu::{CheckMenuItem, IsMenuItem, Menu, MenuItem, PredefinedMenuItem, Submenu};
use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
use tauri::{
    AppHandle, DragDropEvent, Manager, WebviewUrl, WebviewWindowBuilder, Window, WindowEvent, Wry,
};

use crate::App;

const TRAY: &str = "edgepad";
const DARK: &[u8] = include_bytes!("../../../windows/src/Edgepad/Assets/tray-dark.ico");
const LIGHT: &[u8] = include_bytes!("../../../windows/src/Edgepad/Assets/tray-light.ico");

/// What the tray and the window frame show now, so that a transfer's progress redraws neither.
#[derive(Default)]
struct Shown {
    tray: Mutex<Option<(Vec<Item>, bool)>>,
    frame: Mutex<Option<(Theme, bool)>>,
}

/// Shows the window, making it again if it was closed, on `page` or where the user last was.
pub fn open(handle: &AppHandle, page: Option<&'static str>) {
    let handle = handle.clone();
    // Building a window inside an event handler deadlocks on Windows.
    thread::spawn(move || {
        if let Some(window) = handle.get_webview_window("main") {
            // Showing is best effort: a failure leaves the window as it was.
            let _ = window.unminimize();
            let _ = window.show();
            let _ = window.set_focus();
            if let Some(page) = page {
                let _ = window.eval(format!("location.hash = '{page}'"));
            }
            return;
        }
        if let Some(page) = page {
            handle.state::<App>().view().page = page.into();
        }
        let url = WebviewUrl::App("index.html".into());
        let built = WebviewWindowBuilder::new(&handle, "main", url)
            .title("Edgepad")
            .inner_size(1080.0, 720.0)
            .min_inner_size(760.0, 520.0)
            .build();
        match built {
            Ok(_) => dress(&handle),
            Err(error) => eprintln!("Edgepad could not open its window: {error}"),
        }
    });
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
    match event {
        WindowEvent::DragDrop(drag) => {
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
        WindowEvent::ThemeChanged(_) => {
            // The taskbar may have changed theme with it.
            forget(&window.state::<Shown>().tray);
            refresh(window.app_handle());
        }
        _ => {}
    }
}

pub fn create_tray(handle: &AppHandle) -> tauri::Result<()> {
    handle.manage(Shown::default());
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
    Ok(())
}

fn chosen(handle: &AppHandle, id: &str) {
    let app = handle.state::<App>();
    let state = app.view().state.clone();
    match action(id, &state) {
        Some(Action::Open(page)) => open(handle, page),
        Some(Action::Run(command)) => app.run(command),
        Some(Action::OpenAndRun(page, command)) => {
            open(handle, Some(page));
            app.run(command);
        }
        Some(Action::Quit) => handle.exit(0),
        None => {}
    }
}

/// Brings the tray, and the window's frame, up to date with the state.
pub fn refresh(handle: &AppHandle) {
    let state: Snapshot = handle.state::<App>().view().state.clone();
    let shown = handle.state::<Shown>();
    let frame = (
        state.settings.theme,
        state.settings.is_on(Switch::KeepOnTop),
    );
    if changed(&shown.frame, &frame) {
        dress(handle);
    }
    let next = (menu(&state), state.screen.viewer.is_some());
    if !changed(&shown.tray, &next) {
        return;
    }
    let Some(tray) = handle.tray_by_id(TRAY) else {
        return;
    };
    let applied = build_menu(handle, &next.0)
        .and_then(|m| tray.set_menu(Some(m)))
        .and_then(|()| tray.set_icon(Some(icon(next.1)?)));
    if let Err(error) = applied {
        forget(&shown.tray);
        eprintln!("Edgepad could not update its tray icon: {error}");
    }
}

/// Remembers `next`, and says whether it differs. The lock is not held while the screen is redrawn,
/// because that waits for the main thread.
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
    let mut entries = Vec::new();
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
        entries.push(entry);
    }
    Ok(entries)
}

/// The tile that matches the taskbar, with a dot while a phone views this laptop.
fn icon(viewed: bool) -> tauri::Result<Image<'static>> {
    let tile = Image::from_bytes(if taskbar_is_dark() { DARK } else { LIGHT })?;
    let (width, height) = (tile.width(), tile.height());
    let mut rgba = tile.rgba().to_vec();
    if viewed {
        mark_icon(&mut rgba, width);
    }
    Ok(Image::new_owned(rgba, width, height))
}

#[cfg(windows)]
fn taskbar_is_dark() -> bool {
    use std::os::windows::process::CommandExt;
    const NO_WINDOW: u32 = 0x0800_0000;
    // reg.exe instead of a registry crate: it runs only when the tray changes.
    std::process::Command::new("reg")
        .args([
            "query",
            r"HKCU\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize",
            "/v",
            "SystemUsesLightTheme",
        ])
        .creation_flags(NO_WINDOW)
        .output()
        .is_ok_and(|out| String::from_utf8_lossy(&out.stdout).contains("0x0"))
}

/// The menu bar and most Linux panels are dark or neutral.
#[cfg(not(windows))]
fn taskbar_is_dark() -> bool {
    true
}
