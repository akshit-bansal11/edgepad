//! The page's photos and videos, put into Pictures\Edgepad. The page hands over bytes and nothing else:
//! the folder and the names are made here.

use std::io;
use std::path::PathBuf;
use std::sync::{Mutex, MutexGuard, PoisonError};

use edgepad_core::Writing;
use serde::Serialize;
use serde_json::json;
use tauri::ipc::{InvokeBody, Request};
use tauri::{AppHandle, Manager, State};

use crate::App;

/// The most one call may carry: a whole photo, or a piece of a video.
const PIECE: usize = 16 * 1024 * 1024;
/// The captures of this session that stay listed.
const LISTED: usize = 20;

#[derive(Clone, Serialize)]
pub struct Shot {
    id: u32,
    name: String,
    /// "photo" or "video".
    kind: &'static str,
    #[serde(skip)]
    path: PathBuf,
}

#[derive(Default)]
pub struct Captures {
    recording: Option<Writing>,
    /// Newest first.
    shots: Vec<Shot>,
    last_id: u32,
}

fn captures(app: &App) -> MutexGuard<'_, Captures> {
    app.captures.lock().unwrap_or_else(PoisonError::into_inner)
}

pub fn shots(app: &App) -> Vec<Shot> {
    captures(app).shots.clone()
}

pub fn recording(app: &App) -> bool {
    captures(app).recording.is_some()
}

/// The key of the sentence that tells the user.
fn why(error: &io::Error) -> String {
    match error.kind() {
        io::ErrorKind::StorageFull | io::ErrorKind::QuotaExceeded => "error.diskFull",
        _ => "error.capture",
    }
    .into()
}

fn start(handle: &AppHandle, kind: &str, ext: &'static str) -> Result<Writing, String> {
    // The system's known Pictures folder, wherever the user keeps it.
    let pictures = handle
        .path()
        .picture_dir()
        .map_err(|_| "error.capture".to_string())?;
    let stem = format!("Edgepad {kind} {}", now());
    Writing::start(&pictures.join("Edgepad"), &stem, ext).map_err(|e| why(&e))
}

fn keep(app: &App, writing: Writing, kind: &'static str) -> Result<(), String> {
    let path = writing.finish().map_err(|e| why(&e))?;
    let shots = {
        let mut captures = captures(app);
        captures.last_id += 1;
        let shot = Shot {
            id: captures.last_id,
            name: path
                .file_name()
                .map(|n| n.to_string_lossy().into_owned())
                .unwrap_or_default(),
            kind,
            path,
        };
        captures.shots.insert(0, shot);
        captures.shots.truncate(LISTED);
        captures.shots.clone()
    };
    app.view()
        .tell(json!({ "key": "captures", "value": shots }));
    Ok(())
}

/// Ends the recording, if there is one, and keeps what it has.
pub fn finish(app: &App) -> Result<(), String> {
    let writing = captures(app).recording.take();
    match writing {
        Some(writing) => keep(app, writing, "video"),
        None => Ok(()),
    }
}

fn piece<'a>(request: &'a Request<'_>) -> Result<&'a [u8], String> {
    match request.body() {
        InvokeBody::Raw(bytes) if !bytes.is_empty() && bytes.len() <= PIECE => Ok(bytes),
        _ => Err("error.invalid".into()),
    }
}

#[tauri::command]
pub async fn save_photo(
    handle: AppHandle,
    app: State<'_, App>,
    request: Request<'_>,
) -> Result<(), String> {
    let data = piece(&request)?;
    let mut writing = start(&handle, "photo", "jpg")?;
    if let Err(error) = writing.write(data) {
        // Half a photo is no photo.
        writing.discard();
        return Err(why(&error));
    }
    keep(&app, writing, "photo")
}

#[tauri::command]
pub async fn record_start(handle: AppHandle, app: State<'_, App>) -> Result<(), String> {
    // One that was left open is ended first.
    finish(&app)?;
    let writing = start(&handle, "video", "mp4")?;
    captures(&app).recording = Some(writing);
    Ok(())
}

#[tauri::command]
pub async fn record_write(app: State<'_, App>, request: Request<'_>) -> Result<(), String> {
    let data = piece(&request)?;
    let failed = match captures(&app).recording.as_mut() {
        Some(writing) => writing.write(data).err(),
        None => return Err("error.capture".into()),
    };
    let Some(error) = failed else { return Ok(()) };
    // What is on disk already plays, so it is kept. The first reason is the one to tell.
    let _ = finish(&app);
    Err(why(&error))
}

#[tauri::command]
pub async fn record_end(app: State<'_, App>) -> Result<(), String> {
    finish(&app)
}

#[tauri::command]
pub async fn show_capture(app: State<'_, App>, id: u32) -> Result<(), String> {
    let path = captures(&app)
        .shots
        .iter()
        .find(|s| s.id == id)
        .map(|s| s.path.clone())
        .filter(|p| p.is_file())
        .ok_or_else(|| "error.notFound".to_string())?;
    reveal(&path).map_err(|_| "error.failed".to_string())
}

#[cfg(windows)]
fn reveal(path: &std::path::Path) -> io::Result<()> {
    use std::os::windows::process::CommandExt;
    use windows_sys::Win32::System::SystemInformation::GetSystemWindowsDirectoryW;
    let mut folder = [0u16; 260];
    // SAFETY: the length given is the buffer's own.
    let length = unsafe { GetSystemWindowsDirectoryW(folder.as_mut_ptr(), 260) } as usize;
    if length == 0 || length >= folder.len() {
        return Err(io::ErrorKind::NotFound.into());
    }
    let explorer = PathBuf::from(String::from_utf16_lossy(&folder[..length])).join("explorer.exe");
    // Explorer reads its own command line, where the quotes go around the path only. A file name cannot
    // hold a quote.
    // By its full path, which is what the rule against starting programs by name asks.
    #[allow(clippy::disallowed_methods)]
    let mut explorer = std::process::Command::new(explorer);
    explorer
        .raw_arg(format!("/select,\"{}\"", path.display()))
        .spawn()
        .map(drop)
}

/// The app ships for Windows only; elsewhere there is nothing to open.
#[cfg(not(windows))]
fn reveal(_: &std::path::Path) -> io::Result<()> {
    Err(io::ErrorKind::Unsupported.into())
}

/// The local date and time, fit for a file name.
#[cfg(windows)]
fn now() -> String {
    use windows_sys::Win32::Foundation::SYSTEMTIME;
    use windows_sys::Win32::System::SystemInformation::GetLocalTime;
    // SAFETY: SYSTEMTIME is numbers only, so zeroes are a value of it, and GetLocalTime fills it.
    let t = unsafe {
        let mut t: SYSTEMTIME = std::mem::zeroed();
        GetLocalTime(&mut t);
        t
    };
    format!(
        "{:04}-{:02}-{:02} {:02}-{:02}-{:02}",
        t.wYear, t.wMonth, t.wDay, t.wHour, t.wMinute, t.wSecond
    )
}

#[cfg(not(windows))]
fn now() -> String {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map_or(0, |d| d.as_secs())
        .to_string()
}

pub type Store = Mutex<Captures>;
