//! What the desktop app uses: whether the camera is there, installing it, and being the webcam.

use std::ffi::c_void;
use std::fs::File;
use std::io::Read;
use std::os::windows::ffi::OsStrExt;
use std::os::windows::fs::OpenOptionsExt;
use std::os::windows::io::AsRawHandle;
use std::path::{Path, PathBuf};
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::thread::{self, JoinHandle};

use edgepad_camera_common::{CLSID_TEXT, VERSION, VERSION_VALUE};
use windows::Win32::Foundation::{CloseHandle, E_INVALIDARG, ERROR_CANCELLED, HANDLE};
use windows::Win32::Security::Cryptography::{BCRYPT_SHA256_ALG_HANDLE, BCryptHash};
use windows::Win32::Storage::FileSystem::{
    FILE_SHARE_READ, GETFINALPATHNAMEBYHANDLE_FLAGS, GetFinalPathNameByHandleW,
};
use windows::Win32::System::Com::{COINIT_APARTMENTTHREADED, CoInitializeEx};
use windows::Win32::System::Registry::{HKEY_LOCAL_MACHINE, RRF_RT_REG_SZ, RegGetValueW};
use windows::Win32::System::Threading::{GetExitCodeProcess, INFINITE, WaitForSingleObject};
use windows::Win32::UI::Shell::{
    SEE_MASK_NOASYNC, SEE_MASK_NOCLOSEPROCESS, SHELLEXECUTEINFOW, ShellExecuteExW,
};
use windows::Win32::UI::WindowsAndMessaging::SW_HIDE;
use windows::core::{Error, HSTRING, PCWSTR, Result, w};

use crate::fit::{Turn, mirror};
use crate::player::{Need, Player};
use crate::{VirtualCamera, is_supported};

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
    /// Not Windows 11.
    Unsupported,
    NotInstalled,
    /// Installed by another version: install again.
    OtherVersion,
    Ready,
}

fn installed_version() -> Option<String> {
    let mut text = [0u16; 64];
    let mut bytes = size_of_val(&text) as u32;
    let key = HSTRING::from(format!(r"SOFTWARE\Classes\CLSID\{CLSID_TEXT}"));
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

pub fn status() -> Status {
    if !is_supported() {
        return Status::Unsupported;
    }
    match installed_version() {
        None => Status::NotInstalled,
        Some(version) if version == VERSION => Status::Ready,
        Some(_) => Status::OtherVersion,
    }
}

/// The camera, fed with the phone's H.264.
pub struct Webcam {
    // Dropped first, so that nothing is pushed into a camera that has gone.
    player: Player,
    camera: Arc<VirtualCamera>,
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
        let camera = Arc::new(VirtualCamera::create_watched("Edgepad Camera", in_use)?);
        camera.start()?;
        let mirrored = Arc::new(AtomicBool::new(false));
        let shown = Arc::new(AtomicU64::new(0));
        let (into, flip, count) = (camera.clone(), mirrored.clone(), shown.clone());
        let show = move |mut frame: Vec<u8>, width, height| {
            if flip.load(Ordering::Relaxed) {
                mirror(&mut frame, width);
            }
            count.fetch_add(1, Ordering::Relaxed);
            // Only a wrong size can fail, and these are the camera's own.
            let _ = into.push_owned(frame, width, height);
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
        Arc::into_inner(camera).map_or(Ok(()), VirtualCamera::stop)
    }
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Order {
    Install,
    Remove,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum SetupResult {
    Done,
    /// The person said no to the administrator prompt.
    Refused,
    Failed,
    /// Done, but Windows must be restarted to finish.
    RestartNeeded,
}

/// Runs setup as administrator, on a thread of its own. `setup` is an absolute path and `sha256` is
/// what its contents must hash to; the file cannot be changed or replaced until setup has ended.
pub fn run_setup(setup: PathBuf, sha256: [u8; 32], order: Order) -> JoinHandle<SetupResult> {
    thread::spawn(move || elevated(&setup, &sha256, order).unwrap_or(SetupResult::Failed))
}

/// Holds the file against writers and deleters, checks it, and returns where it really is.
fn hold(setup: &Path, sha256: &[u8; 32]) -> Result<(File, Vec<u16>)> {
    let refused = || Error::from_hresult(E_INVALIDARG);
    if !setup.is_absolute() {
        return Err(refused());
    }
    let mut file = File::options()
        .read(true)
        .share_mode(FILE_SHARE_READ.0)
        .open(setup)
        .map_err(|_| refused())?;
    let mut bytes = Vec::new();
    file.read_to_end(&mut bytes).map_err(|_| refused())?;
    let mut hash = [0; 32];
    // SAFETY: a pseudo handle and two buffers with their own lengths.
    unsafe { BCryptHash(BCRYPT_SHA256_ALG_HANDLE, None, &bytes, &mut hash).ok()? };
    if &hash != sha256 {
        return Err(refused());
    }
    // The path of the file that was checked, with no link left in it to be pointed elsewhere.
    let mut path = vec![0u16; 1024];
    // SAFETY: the handle is open and the buffer has its length.
    let length = unsafe {
        GetFinalPathNameByHandleW(
            HANDLE(file.as_raw_handle()),
            &mut path,
            GETFINALPATHNAMEBYHANDLE_FLAGS(0),
        )
    } as usize;
    if length == 0 || length >= path.len() {
        return Err(refused());
    }
    path.truncate(length);
    let prefix: Vec<u16> = Path::new(r"\\?\").as_os_str().encode_wide().collect();
    if path.starts_with(&prefix) {
        path.drain(..prefix.len());
    }
    path.push(0);
    Ok((file, path))
}

fn elevated(setup: &Path, sha256: &[u8; 32], order: Order) -> Result<SetupResult> {
    let (held, path) = hold(setup, sha256)?;
    let mut info = SHELLEXECUTEINFOW {
        cbSize: size_of::<SHELLEXECUTEINFOW>() as u32,
        fMask: SEE_MASK_NOCLOSEPROCESS | SEE_MASK_NOASYNC,
        lpVerb: w!("runas"),
        lpFile: PCWSTR(path.as_ptr()),
        lpParameters: match order {
            Order::Install => w!("install"),
            Order::Remove => w!("remove"),
        },
        nShow: SW_HIDE.0,
        ..Default::default()
    };
    // SAFETY: the strings outlive the call, and the process handle is waited for and closed.
    let result = unsafe {
        let _ = CoInitializeEx(None, COINIT_APARTMENTTHREADED);
        if let Err(e) = ShellExecuteExW(&mut info) {
            return Ok(if e.code() == ERROR_CANCELLED.to_hresult() {
                SetupResult::Refused
            } else {
                SetupResult::Failed
            });
        }
        WaitForSingleObject(info.hProcess, INFINITE);
        let mut code = 1;
        let got = GetExitCodeProcess(info.hProcess, &mut code);
        let _ = CloseHandle(info.hProcess);
        got?;
        match code {
            0 => SetupResult::Done,
            3 => SetupResult::RestartNeeded,
            _ => SetupResult::Failed,
        }
    };
    drop(held);
    Ok(result)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn setup_is_not_run_unless_it_is_the_expected_file() {
        let own = std::env::current_exe().unwrap();
        assert!(hold(&own, &[0; 32]).is_err());
        assert!(hold(Path::new("relative.exe"), &[0; 32]).is_err());
        assert_eq!(
            run_setup(own, [0; 32], Order::Remove).join().unwrap(),
            SetupResult::Failed
        );
    }
}
