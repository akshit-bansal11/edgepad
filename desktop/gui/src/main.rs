//! The desktop app drawn with egui. A proof beside desktop/app until all its pages are here. One process
//! and one event loop that live as long as the tray icon; the window, its Direct3D surface and egui are
//! made when it is opened and dropped when it is closed.

#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

#[cfg(windows)]
mod app;
#[cfg(windows)]
mod shot;
#[cfg(windows)]
#[rustfmt::skip]
#[path = "../../app/src/taskbar.rs"]
mod taskbar;
#[cfg(windows)]
mod webcam;

#[cfg(windows)]
fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    let done = if args.iter().any(|a| a == "--shot") {
        shot::run(&args)
    } else {
        app::run(&args)
    };
    if let Err(error) = done {
        // Only CI reads this: there is no console in a release build.
        eprintln!("{error}");
        std::process::exit(1);
    }
}

#[cfg(not(windows))]
fn main() {}
