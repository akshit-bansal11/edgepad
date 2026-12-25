//! The real camera (camera/host).

use std::path::PathBuf;

use edgepad_camera_host::{
    run_setup, status, Need, Order, SetupResult, Size, Status, Turn, Webcam,
};

use crate::{Camera, Installed, Setup, System};

/// The setup program the exe unpacks beside the app, and what its contents must hash to. Both are fixed
/// by the build: nothing from the page or the engine reaches them.
pub struct RealSystem {
    pub setup: PathBuf,
    /// A build without it can set nothing up.
    pub sha256: Option<[u8; 32]>,
}

impl Camera for Webcam {
    fn push(&self, unit: &[u8], key: bool, time_us: u64) -> bool {
        // The phone sends the picture upright and unmirrored already.
        Webcam::push(self, unit, key, time_us, Turn::None) == Need::KeyFrame
    }

    fn lost(&self) -> bool {
        Webcam::lost(self) == Need::KeyFrame
    }

    fn stop(self) {
        // It goes with the process if it will not go now.
        let _ = Webcam::stop(self);
    }
}

impl System for RealSystem {
    type Camera = Webcam;

    fn installed(&self) -> Installed {
        match status() {
            Status::Unsupported => Installed::Unsupported,
            Status::NotInstalled => Installed::Not,
            Status::OtherVersion => Installed::Other,
            Status::Ready => Installed::Ready,
        }
    }

    fn start(&self, full_hd: bool, watched: Box<dyn Fn(bool) + Send + Sync>) -> Option<Webcam> {
        let size = if full_hd { Size::FullHd } else { Size::Hd };
        Webcam::start(size, watched).ok()
    }

    fn setup(&self, remove: bool) -> Box<dyn FnOnce() -> Setup + Send> {
        let (setup, sha256) = (self.setup.clone(), self.sha256);
        let order = if remove {
            Order::Remove
        } else {
            Order::Install
        };
        Box::new(move || {
            let Some(sha256) = sha256 else {
                return Setup::Failed;
            };
            match run_setup(setup, sha256, order).join() {
                Ok(SetupResult::Done) => Setup::Done,
                Ok(SetupResult::Refused) => Setup::Refused,
                Ok(SetupResult::RestartNeeded) => Setup::Restart,
                Ok(SetupResult::Failed) | Err(_) => Setup::Failed,
            }
        })
    }
}

/// Sixty-four hex digits as bytes.
pub fn sha256_of(hex: &str) -> Option<[u8; 32]> {
    let mut out = [0; 32];
    if hex.len() != 64 || !hex.is_ascii() {
        return None;
    }
    for (at, byte) in out.iter_mut().enumerate() {
        *byte = u8::from_str_radix(&hex[at * 2..at * 2 + 2], 16).ok()?;
    }
    Some(out)
}
