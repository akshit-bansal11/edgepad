//! What the camera program uses: whether the camera is there, and being the webcam.

use std::ffi::c_void;
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};

use edgepad_camera_common::{
    CLSID_TEXT, FILTER_CLSID_TEXT, VERSION, VERSION_VALUE, has_virtual_camera,
};
use windows::Win32::System::Registry::{HKEY_LOCAL_MACHINE, RRF_RT_REG_SZ, RegGetValueW};
use windows::core::{HSTRING, Result};

use crate::fit::{Turn, mirror};
use crate::player::{Need, Player};
use crate::{Feed, VirtualCamera, is_supported};

/// The size the camera's pictures are made in.
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Size {
    Hd,
    FullHd,
}

impl Size {
    fn pixels(self) -> (u32, u32) {
        match self {
            Self::Hd => (1280, 720),
            Self::FullHd => (1920, 1080),
        }
    }
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Status {
    /// Windows 11 that refuses software cameras.
    Unsupported,
    NotInstalled,
    /// Installed by another version: install again.
    OtherVersion,
    Ready,
}

fn installed_version(class: &str) -> Option<String> {
    let mut text = [0u16; 64];
    let mut bytes = size_of_val(&text) as u32;
    let key = HSTRING::from(format!(r"SOFTWARE\Classes\CLSID\{class}"));
    // SAFETY: the buffer and its size in bytes.
    unsafe {
        RegGetValueW(
            HKEY_LOCAL_MACHINE,
            &key,
            &HSTRING::from(VERSION_VALUE),
            RRF_RT_REG_SZ,
            None,
            Some(text.as_mut_ptr().cast::<c_void>()),
            Some(&mut bytes),
        )
        .ok()
        .ok()?;
    }
    let end = text.iter().position(|&c| c == 0)?;
    String::from_utf16(&text[..end]).ok()
}

/// Whether the camera is the DirectShow filter: always on Windows 10, and on a Windows 11 it was
/// upgraded to until the Windows 11 camera has been installed, so that there is never none.
fn filtered() -> bool {
    !has_virtual_camera()
        || (installed_version(CLSID_TEXT).is_none()
            && installed_version(FILTER_CLSID_TEXT).is_some())
}

pub fn status() -> Status {
    let filtered = filtered();
    if !filtered && !is_supported() {
        return Status::Unsupported;
    }
    let class = if filtered {
        FILTER_CLSID_TEXT
    } else {
        CLSID_TEXT
    };
    match installed_version(class) {
        None => Status::NotInstalled,
        Some(version) if version == VERSION => Status::Ready,
        Some(_) => Status::OtherVersion,
    }
}

/// Where the pictures go: into Windows 11's camera, or to whoever runs the filter.
enum Out {
    Virtual(VirtualCamera),
    Filter(Feed),
}

impl Out {
    fn open(in_use: impl Fn(bool) + Send + Sync + 'static) -> Result<Self> {
        if filtered() {
            return Feed::shared(in_use).map(Self::Filter);
        }
        let camera = VirtualCamera::create_watched("Edgepad Camera", in_use)?;
        camera.start()?;
        Ok(Self::Virtual(camera))
    }

    fn push(&self, frame: Vec<u8>, width: u32, height: u32) -> Result<()> {
        match self {
            Self::Virtual(camera) => camera.push_owned(frame, width, height),
            Self::Filter(feed) => feed.push_owned(frame, width, height),
        }
    }
}

/// The camera, fed with the phone's H.264.
pub struct Webcam {
    // Dropped first, so that nothing is pushed into a camera that has gone.
    player: Player,
    camera: Arc<Out>,
    mirrored: Arc<AtomicBool>,
    /// Pictures shown since `take_shown`.
    shown: Arc<AtomicU64>,
}

impl Webcam {
    /// Makes "Edgepad Camera" appear. `in_use` is told when the first program starts to watch and
    /// when the last one stops, from a thread of the camera's: do not call back into it from there.
    pub fn start(size: Size, in_use: impl Fn(bool) + Send + Sync + 'static) -> Result<Self> {
        Self::open(Some(size), in_use)
    }

    /// As `start`, in the size that suits each picture: for a camera that is there before any is.
    pub fn by_picture(in_use: impl Fn(bool) + Send + Sync + 'static) -> Result<Self> {
        Self::open(None, in_use)
    }

    fn open(size: Option<Size>, in_use: impl Fn(bool) + Send + Sync + 'static) -> Result<Self> {
        let camera = Arc::new(Out::open(in_use)?);
        let mirrored = Arc::new(AtomicBool::new(false));
        let shown = Arc::new(AtomicU64::new(0));
        let (into, flip, count) = (camera.clone(), mirrored.clone(), shown.clone());
        let show = move |mut frame: Vec<u8>, width, height| {
            if flip.load(Ordering::Relaxed) {
                mirror(&mut frame, width);
            }
            count.fetch_add(1, Ordering::Relaxed);
            // Only a wrong size can fail, and these are the camera's own.
            let _ = into.push(frame, width, height);
        };
        let player = match size.map(Size::pixels) {
            Some((width, height)) => Player::new(width, height, show)?,
            None => Player::by_picture(show)?,
        };
        Ok(Self {
            player,
            camera,
            mirrored,
            shown,
        })
    }

    /// Whether the picture is shown left to right swapped.
    pub fn mirror(&self, on: bool) {
        self.mirrored.store(on, Ordering::Relaxed);
    }

    /// How many pictures were shown since this was last asked.
    pub fn take_shown(&self) -> u64 {
        self.shown.swap(0, Ordering::Relaxed)
    }

    /// One Annex B unit. `turn` is clockwise to upright; Edgepad's phone sends it upright already.
    pub fn push(&self, unit: &[u8], key: bool, time_us: u64, turn: Turn) -> Need {
        self.player.push(unit, key, time_us, turn)
    }

    /// A unit was dropped before it reached `push`.
    pub fn lost(&self) -> Need {
        self.player.lost()
    }

    /// Removes the camera.
    pub fn stop(self) -> Result<()> {
        let Self { player, camera, .. } = self;
        drop(player);
        match Arc::into_inner(camera) {
            Some(Out::Virtual(camera)) => camera.stop(),
            _ => Ok(()),
        }
    }
}
