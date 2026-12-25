//! Wires the webcam (core/src/webcam.rs) to the engine, the page and the tray.

use tauri::{AppHandle, State};

use crate::App;

/// The phone's camera goes to the webcam only from the real engine, and Windows has the only one.
#[cfg(windows)]
pub fn start(handle: &AppHandle) {
    use edgepad_core::{sha256_of, Command, RealSystem, Said, Tapped, WebcamHandle, CAMERA_STREAM};
    use serde_json::json;
    use tauri::Manager;

    let app = handle.state::<App>();
    let Some(pipe) = app.pipe.as_ref() else {
        return;
    };
    // Unpacked beside this exe by the engine, which checked it; what it must hash to is built in.
    let Some(setup) = std::env::current_exe()
        .ok()
        .and_then(|exe| Some(exe.parent()?.join("edgepad-camera-setup.exe")))
    else {
        return;
    };
    let system = RealSystem {
        setup,
        sha256: option_env!("EDGEPAD_CAMERA_SETUP_SHA256").and_then(sha256_of),
    };
    let (ask, tell) = (handle.clone(), handle.clone());
    let webcam = WebcamHandle::start(
        system,
        Said {
            keyframe: Box::new(move || {
                ask.state::<App>().run(Command::VideoKeyframe {
                    stream: CAMERA_STREAM,
                });
            }),
            changed: Box::new(move |state, running| {
                {
                    let app = tell.state::<App>();
                    let mut view = app.view();
                    view.webcam = Some(state);
                    view.webcam_running = running;
                    view.tell(json!({ "key": "webcam", "value": state }));
                }
                crate::shell::refresh(&tell);
            }),
        },
    );
    let tapped = webcam.clone();
    pipe.tap(Box::new(move |heard| match heard {
        Tapped::State(video) => tapped.video(video),
        Tapped::Unit(payload) => tapped.unit(payload),
    }));
    // Started once.
    let _ = app.webcam.set(webcam);
}

#[cfg(not(windows))]
pub fn start(_: &AppHandle) {}

/// Only ever from a click on the Camera page.
#[tauri::command]
pub fn webcam_setup(app: State<'_, App>, remove: bool) {
    if let Some(webcam) = app.webcam.get() {
        webcam.setup(remove);
    }
}
