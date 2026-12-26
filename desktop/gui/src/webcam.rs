//! Wires the webcam (core/src/webcam.rs) to the engine and the window.

use std::sync::mpsc::Sender;

use edgepad_core::{
    sha256_of, Command, PipeEngine, RealSystem, Said, Tapped, WebcamHandle, WebcamState,
    CAMERA_STREAM,
};

/// The phone's camera goes to the webcam only from the real engine. `changed` gets the Camera page's
/// state and whether the camera is running.
pub fn start(
    pipe: &PipeEngine,
    commands: Sender<Command>,
    changed: impl Fn(WebcamState, bool) + Send + 'static,
) -> Option<WebcamHandle> {
    // Unpacked beside this exe by the engine, which checked it; what it must hash to is built in.
    let setup = std::env::current_exe()
        .ok()?
        .parent()?
        .join("edgepad-camera-setup.exe");
    let system = RealSystem {
        setup,
        sha256: option_env!("EDGEPAD_CAMERA_SETUP_SHA256").and_then(sha256_of),
    };
    let webcam = WebcamHandle::start(
        system,
        Said {
            keyframe: Box::new(move || {
                // Refused only while the app is going away.
                let _ = commands.send(Command::VideoKeyframe {
                    stream: CAMERA_STREAM,
                });
            }),
            changed: Box::new(changed),
        },
    );
    let tapped = webcam.clone();
    pipe.tap(Box::new(move |heard| match heard {
        Tapped::State(video) => tapped.video(video),
        Tapped::Unit(payload) => tapped.unit(payload),
    }));
    Some(webcam)
}
