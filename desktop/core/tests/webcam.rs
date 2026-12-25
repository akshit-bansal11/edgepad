//! The webcam's thread, against a stand-in for the camera.

use std::sync::mpsc::{channel, Receiver, Sender};
use std::thread;
use std::time::Duration;

use edgepad_core::*;

const WAIT: Duration = Duration::from_secs(5);

#[derive(Debug, PartialEq)]
enum Did {
    Started { full_hd: bool },
    Pushed { bytes: usize, key: bool },
    Lost,
    Stopped,
    Asked,
}

struct Fake {
    did: Sender<Did>,
    ends: Setup,
    /// A start that does not come back until this is told to.
    hang: Option<Receiver<()>>,
}

struct FakeCamera(Sender<Did>);

impl Camera for FakeCamera {
    fn push(&self, unit: &[u8], key: bool, _: u64) -> bool {
        let bytes = unit.len();
        let _ = self.0.send(Did::Pushed { bytes, key });
        false
    }

    fn lost(&self) -> bool {
        let _ = self.0.send(Did::Lost);
        true
    }

    fn stop(self) {
        let _ = self.0.send(Did::Stopped);
    }
}

impl System for Fake {
    type Camera = FakeCamera;

    fn installed(&self) -> Installed {
        Installed::Ready
    }

    fn start(&self, full_hd: bool, _: Box<dyn Fn(bool) + Send + Sync>) -> Option<FakeCamera> {
        let _ = self.did.send(Did::Started { full_hd });
        if let Some(hang) = &self.hang {
            let _ = hang.recv();
        }
        Some(FakeCamera(self.did.clone()))
    }

    fn setup(&self, _: bool) -> Box<dyn FnOnce() -> Setup + Send> {
        let ends = self.ends;
        Box::new(move || ends)
    }
}

fn rig(ends: Setup) -> (WebcamHandle, Receiver<Did>, Receiver<WebcamState>) {
    rig_hanging(ends, None)
}

fn rig_hanging(
    ends: Setup,
    hang: Option<Receiver<()>>,
) -> (WebcamHandle, Receiver<Did>, Receiver<WebcamState>) {
    let (did, done) = channel();
    let (states, told) = channel();
    let asked = did.clone();
    let webcam = WebcamHandle::start(
        Fake { did, ends, hang },
        Said {
            keyframe: Box::new(move || {
                let _ = asked.send(Did::Asked);
            }),
            changed: Box::new(move |state, _| {
                let _ = states.send(state);
            }),
        },
    );
    (webcam, done, told)
}

fn video(state: Stage) -> VideoState {
    VideoState {
        stream: 3,
        state,
        width: 1920,
        height: 1080,
        turn: 0,
    }
}

fn next(done: &Receiver<Did>) -> Did {
    done.recv_timeout(WAIT).expect("nothing was done")
}

const UNIT: [u8; 11] = [3, 1, 0, 0, 0, 0, 0, 0, 0, 0, 9];

/// The page has no part in this: what the engine says and sends is all the webcam hears.
#[test]
fn it_runs_from_live_to_off_and_starts_again() {
    let (webcam, done, _told) = rig(Setup::Done);
    for _ in 0..2 {
        webcam.video(video(Stage::Live));
        assert_eq!(next(&done), Did::Started { full_hd: true });
        assert_eq!(next(&done), Did::Asked);
        webcam.unit(&UNIT);
        assert_eq!(
            next(&done),
            Did::Pushed {
                bytes: 1,
                key: true
            }
        );
        webcam.video(video(Stage::Off));
        assert_eq!(next(&done), Did::Stopped);
    }
}

#[test]
fn a_camera_lost_for_a_moment_stays_and_asks_for_a_key_frame() {
    let (webcam, done, _told) = rig(Setup::Done);
    webcam.video(video(Stage::Live));
    assert_eq!(next(&done), Did::Started { full_hd: true });
    assert_eq!(next(&done), Did::Asked);
    webcam.video(video(Stage::Lost));
    assert_eq!(next(&done), Did::Lost);
    assert_eq!(next(&done), Did::Asked);
    webcam.video(video(Stage::Live));
    webcam.unit(&UNIT);
    assert_eq!(
        next(&done),
        Did::Pushed {
            bytes: 1,
            key: true
        }
    );
}

#[test]
fn stop_and_quit_end_it() {
    let (webcam, done, _told) = rig(Setup::Done);
    webcam.video(video(Stage::Live));
    webcam.stop();
    webcam.unit(&UNIT);
    webcam.quit();
    let all: Vec<Did> = done.try_iter().collect();
    assert_eq!(
        all,
        [Did::Started { full_hd: true }, Did::Asked, Did::Stopped]
    );
}

/// "Stop phone camera" while the webcam is still starting and pictures pile up: whoever says it goes on
/// at once, to tell the engine, and nothing but pictures is lost.
#[test]
fn stop_returns_at_once_while_a_start_hangs() {
    let (release, hang) = channel();
    let (webcam, done, _told) = rig_hanging(Setup::Done, Some(hang));
    webcam.video(video(Stage::Live));
    assert_eq!(next(&done), Did::Started { full_hd: true });
    let (said, heard) = channel();
    thread::spawn(move || {
        for _ in 0..100 {
            webcam.unit(&UNIT);
        }
        // What the app's dispatch does: the webcam first, then the engine.
        webcam.stop();
        let engine = SampleEngine::new(Scenario::Connected);
        let off = Command::CameraLive {
            on: false,
            facing: Facing::Back,
        };
        let _ = said.send(engine.dispatch(off));
    });
    assert_eq!(heard.recv_timeout(WAIT), Ok(Ok(())));
    release.send(()).unwrap();
    let mut pushed = 0;
    loop {
        match next(&done) {
            Did::Stopped => break,
            Did::Pushed { .. } => pushed += 1,
            _ => {}
        }
    }
    assert!(pushed <= 16, "{pushed} pictures waited");
}

#[test]
fn every_way_setup_ends_is_said() {
    for (ends, state) in [
        (Setup::Done, WebcamState::Ready),
        (Setup::Refused, WebcamState::Refused),
        (Setup::Failed, WebcamState::Failed),
        (Setup::Restart, WebcamState::Restart),
    ] {
        let (webcam, _done, told) = rig(ends);
        assert_eq!(told.recv_timeout(WAIT), Ok(WebcamState::Ready));
        webcam.setup(false);
        assert_eq!(told.recv_timeout(WAIT), Ok(WebcamState::SettingUp));
        assert_eq!(told.recv_timeout(WAIT), Ok(state));
    }
}

/// Without a webcam nothing wants the camera once its page is gone, so the engine is told to close it.
#[test]
fn only_a_webcam_keeps_the_camera_after_its_page() {
    let shown = [
        VideoState {
            stream: 2,
            ..video(Stage::Live)
        },
        video(Stage::Waiting),
    ];
    assert_eq!(closing(shown.iter(), false), [2, 3]);
    assert_eq!(closing(shown.iter(), true), [2]);
    assert!(closing([video(Stage::Off)].iter(), false).is_empty());
}

#[cfg(windows)]
#[test]
fn a_setup_file_that_changed_is_not_run() {
    let system = RealSystem {
        setup: std::env::current_exe().unwrap(),
        sha256: Some([0; 32]),
    };
    assert_eq!(system.setup(false)(), Setup::Failed);
    assert_eq!(sha256_of(&"0f".repeat(32)), Some([15; 32]));
    assert_eq!(sha256_of("0f"), None);
}
