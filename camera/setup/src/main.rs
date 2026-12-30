//! `edgepad-camera-setup install|remove`, as administrator. Takes no paths: the DLLs are built in,
//! they go to Program Files, and only the camera's COM class is written to the registry: the media
//! source on Windows 11, the DirectShow filter (64-bit and 32-bit) below it.
//!
//! Exit codes: 0 done, 1 failed, 3 done, but an older camera DLL is still loaded by a running
//! program, or could not be cleared away: restart Windows. No service is stopped here.

mod folder;

use std::fs;
use std::io::{self, Write};
use std::path::{Path, PathBuf};
use std::process::ExitCode;

use edgepad_camera_common::{
    CLSID_TEXT, FILTER_CLSID_TEXT, VERSION, VERSION_VALUE, has_virtual_camera, now_ms,
};
use windows::Win32::Foundation::{ERROR_FILE_NOT_FOUND, ERROR_SUCCESS};
use windows::Win32::Security::Cryptography::{BCRYPT_SHA256_ALG_HANDLE, BCryptHash};
use windows::Win32::Storage::FileSystem::{MOVEFILE_DELAY_UNTIL_REBOOT, MoveFileExW};
use windows::Win32::System::Com::CoTaskMemFree;
use windows::Win32::System::LibraryLoader::{
    LOAD_LIBRARY_SEARCH_SYSTEM32, SetDefaultDllDirectories,
};
use windows::Win32::System::Registry::*;
use windows::Win32::UI::Shell::{
    FOLDERID_ProgramFiles, IsUserAnAdmin, KF_FLAG_DEFAULT, SHGetKnownFolderPath,
};
use windows::core::{HSTRING, PCWSTR};

const DLL: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/camera.dll"));
const DLL32: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/camera32.dll"));
const PREFIX: &str = "edgepad_camera";
const IN_USE: u8 = 3;
/// DirectShow's category of video capture devices.
const VIDEO_INPUT: &str = "{860BB310-5D01-11D0-BD3B-00A0C911CE86}";
/// Where 64-bit programs find classes, and where 32-bit ones do.
const CLASSES: [&str; 2] = [
    r"SOFTWARE\Classes\CLSID",
    r"SOFTWARE\Classes\WOW6432Node\CLSID",
];

type Outcome = Result<(), Box<dyn std::error::Error>>;
/// Key, value name (`None` is the default value), text.
type Entry = (String, Option<&'static str>, String);

/// Every key `remove` deletes; everything `install` writes is under one of them. Never more than
/// our own class and our own place in the category.
fn keys() -> Vec<String> {
    let mut keys = vec![format!(r"{}\{CLSID_TEXT}", CLASSES[0])];
    for classes in CLASSES {
        keys.push(format!(r"{classes}\{FILTER_CLSID_TEXT}"));
        keys.push(format!(
            r"{classes}\{VIDEO_INPUT}\Instance\{FILTER_CLSID_TEXT}"
        ));
    }
    keys
}

fn class_entries(class: &str, dll: &str) -> [Entry; 4] {
    let server = format!(r"{class}\InprocServer32");
    [
        (class.into(), None, "Edgepad Camera".into()),
        (class.into(), Some(VERSION_VALUE), VERSION.into()),
        (server.clone(), None, dll.into()),
        (server, Some("ThreadingModel"), "Both".into()),
    ]
}

/// The Windows 11 camera: the media source's class.
fn source_entries(dll: &str) -> Vec<Entry> {
    class_entries(&format!(r"{}\{CLSID_TEXT}", CLASSES[0]), dll).into()
}

/// The Windows 10 camera: the filter's class and its place in the video input category, once for
/// each kind of program. `dlls` are the 64-bit and the 32-bit one.
// ponytail: no FilterData value; programs list the category without it. IFilterMapper2 writes it if
// one ever does not.
fn filter_entries(dlls: [&str; 2]) -> Vec<Entry> {
    let mut entries = Vec::new();
    for (classes, dll) in CLASSES.into_iter().zip(dlls) {
        entries.extend(class_entries(
            &format!(r"{classes}\{FILTER_CLSID_TEXT}"),
            dll,
        ));
        let device = format!(r"{classes}\{VIDEO_INPUT}\Instance\{FILTER_CLSID_TEXT}");
        entries.push((device.clone(), Some("CLSID"), FILTER_CLSID_TEXT.into()));
        entries.push((device, Some("FriendlyName"), "Edgepad Camera".into()));
    }
    entries
}

fn program_files() -> Result<PathBuf, Box<dyn std::error::Error>> {
    // Asked of Windows, not of the environment, which an elevated program inherits from the user.
    // SAFETY: the returned string is freed after it is copied.
    unsafe {
        let raw = SHGetKnownFolderPath(&FOLDERID_ProgramFiles, KF_FLAG_DEFAULT, None)?;
        let text = raw.to_string();
        CoTaskMemFree(Some(raw.0.cast()));
        Ok(PathBuf::from(text?))
    }
}

fn sha256(bytes: &[u8]) -> Result<[u8; 32], Box<dyn std::error::Error>> {
    let mut hash = [0; 32];
    // SAFETY: a pseudo handle and two buffers with their own lengths.
    unsafe { BCryptHash(BCRYPT_SHA256_ALG_HANDLE, None, bytes, &mut hash).ok()? };
    Ok(hash)
}

/// The DLL's name carries its content, so a new one goes beside one a program still has loaded and
/// is used by the next program that opens the camera, with no restart.
fn dll_name(prefix: &str, dll: &[u8]) -> Result<String, Box<dyn std::error::Error>> {
    let id: String = sha256(dll)?[..8]
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect();
    Ok(format!("{prefix}-{id}.dll"))
}

/// Deletes every camera DLL but `keep`. One a program still has loaded is moved aside, to be
/// deleted at restart, and makes the answer true.
fn sweep(folder: &Path, keep: &[String]) -> Result<bool, Box<dyn std::error::Error>> {
    let mut loaded = false;
    for entry in fs::read_dir(folder)? {
        let file = entry?.path();
        let Some(name) = file.file_name().and_then(|n| n.to_str()) else {
            continue;
        };
        if !name.starts_with(PREFIX) || keep.iter().any(|kept| kept == name) {
            continue;
        }
        match fs::remove_file(&file) {
            Ok(()) => continue,
            Err(e) if e.kind() == io::ErrorKind::NotFound => continue,
            Err(_) => loaded = true,
        }
        // Renamed, so that installing the same build again cannot be undone by the pending delete.
        if file.extension().is_some_and(|e| e == "dll") {
            let aside = file.with_extension(format!("old-{}-{}", std::process::id(), now_ms()));
            fs::rename(&file, &aside)?;
            // SAFETY: a path we built; no new name means delete.
            unsafe {
                MoveFileExW(
                    &HSTRING::from(aside.as_os_str()),
                    PCWSTR::null(),
                    MOVEFILE_DELAY_UNTIL_REBOOT,
                )?;
            }
        }
    }
    Ok(loaded)
}

fn write_value(key: &str, name: Option<&str>, value: &str) -> Outcome {
    let data: Vec<u8> = value
        .encode_utf16()
        .chain([0])
        .flat_map(u16::to_le_bytes)
        .collect();
    let name = name.map(HSTRING::from);
    let name = name.as_ref().map_or(PCWSTR::null(), |n| PCWSTR(n.as_ptr()));
    let mut handle = HKEY::default();
    // SAFETY: the key is closed below; the strings outlive the calls.
    unsafe {
        RegCreateKeyExW(
            HKEY_LOCAL_MACHINE,
            &HSTRING::from(key),
            None,
            PCWSTR::null(),
            REG_OPTION_NON_VOLATILE,
            KEY_WRITE | KEY_WOW64_64KEY,
            None,
            &mut handle,
            None,
        )
        .ok()?;
        let written = RegSetValueExW(handle, name, None, REG_SZ, Some(&data)).ok();
        let _ = RegCloseKey(handle);
        written?;
    }
    Ok(())
}

/// `Program Files\Edgepad` and the camera's folder in it.
fn folders() -> Result<[PathBuf; 2], Box<dyn std::error::Error>> {
    let edgepad = program_files()?.join("Edgepad");
    let camera = edgepad.join("camera");
    Ok([edgepad, camera])
}

/// Puts one DLL into `folder`, locked and checked, and returns its full path.
fn place(folder: &Path, name: &str, dll: &[u8]) -> Result<String, Box<dyn std::error::Error>> {
    let file = folder.join(name);
    folder::refuse_link(&file)?;
    let present = file.try_exists()?;
    if present {
        folder::refuse_writable(&file)?;
    }
    // Already there and whole: it may be loaded, and there is nothing to change.
    if !present || sha256(&fs::read(&file)?)? != sha256(dll)? {
        if present {
            fs::remove_file(&file)?;
        }
        folder::create(&file)?.write_all(dll)?;
        if sha256(&fs::read(&file)?)? != sha256(dll)? {
            return Err("the installed DLL differs from the one built in".into());
        }
    }
    println!("Installed {}", file.display());
    Ok(file
        .to_str()
        .ok_or("the Program Files path is not text")?
        .into())
}

/// Takes every class and device entry of either camera out of the registry.
fn unregister() -> Outcome {
    for key in keys() {
        // SAFETY: deletes only a key of ours.
        let gone = unsafe { RegDeleteTreeW(HKEY_LOCAL_MACHINE, &HSTRING::from(key)) };
        if gone != ERROR_SUCCESS && gone != ERROR_FILE_NOT_FOUND {
            gone.ok()?;
        }
    }
    Ok(())
}

/// Returns whether an older DLL is still loaded.
fn install() -> Result<bool, Box<dyn std::error::Error>> {
    let filter = !has_virtual_camera();
    if DLL.is_empty() || (filter && DLL32.is_empty()) {
        return Err("this build of setup has no camera DLL inside".into());
    }
    let [edgepad, camera] = folders()?;
    folder::folder(&edgepad)?;
    folder::folder(&camera)?;
    let mut names = vec![dll_name(PREFIX, DLL)?];
    let path = place(&camera, &names[0], DLL)?;
    let entries = if filter {
        names.push(dll_name(&format!("{PREFIX}32"), DLL32)?);
        let path32 = place(&camera, &names[1], DLL32)?;
        filter_entries([&path, &path32])
    } else {
        source_entries(&path)
    };
    // The other camera goes first, so that there are never two.
    unregister()?;
    for (key, value_name, value) in entries {
        write_value(&key, value_name, &value)?;
    }
    // The new camera is in place: a clean-up that fails must not undo it, so it counts as "restart".
    Ok(sweep(&camera, &names).unwrap_or(true))
}

/// Returns whether a DLL is still loaded.
fn remove() -> Result<bool, Box<dyn std::error::Error>> {
    unregister()?;
    let [edgepad, camera] = folders()?;
    let mut loaded = false;
    if camera.try_exists()? {
        for folder in [&edgepad, &camera] {
            folder::refuse_link(folder)?;
            folder::refuse_writable(folder)?;
        }
        loaded = sweep(&camera, &[]).unwrap_or(true);
        // Each only if empty: Edgepad keeps other things here.
        let _ = fs::remove_dir(&camera);
        let _ = fs::remove_dir(&edgepad);
    }
    println!("Removed");
    Ok(loaded)
}

fn run(order: &str) -> Result<bool, Box<dyn std::error::Error>> {
    // SAFETY: takes nothing.
    if !unsafe { IsUserAnAdmin() }.as_bool() {
        return Err("run this as administrator".into());
    }
    match order {
        "install" => install().inspect_err(|_| {
            let _ = remove();
        }),
        _ => remove(),
    }
}

fn start() -> Result<bool, Box<dyn std::error::Error>> {
    // First of all: a DLL loaded by name from here on comes from System32.
    // SAFETY: takes a flag only.
    unsafe { SetDefaultDllDirectories(LOAD_LIBRARY_SEARCH_SYSTEM32)? };
    let args: Vec<String> = std::env::args().skip(1).collect();
    match args.as_slice() {
        [order] if order == "install" || order == "remove" => run(order),
        _ => Err("usage: edgepad-camera-setup install|remove".into()),
    }
}

fn main() -> ExitCode {
    match start() {
        Ok(false) => ExitCode::SUCCESS,
        Ok(true) => {
            eprintln!("An older camera is still in use. Restart Windows.");
            ExitCode::from(IN_USE)
        }
        Err(e) => {
            eprintln!("{e}");
            ExitCode::FAILURE
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn writes_only_under_the_keys_that_remove_deletes() {
        let (source, filter) = (
            source_entries(r"C:\x.dll"),
            filter_entries([r"C:\x.dll", r"C:\y.dll"]),
        );
        assert_eq!((source.len(), filter.len()), (4, 12));
        let keys = keys();
        for (key, _, _) in source.iter().chain(&filter) {
            assert!(
                keys.iter()
                    .any(|under| key == under || key.starts_with(&format!(r"{under}\"))),
                "{key}"
            );
        }
        // Never a category or all classes, only what carries one of our ids.
        for key in &keys {
            assert!(key.ends_with(CLSID_TEXT) || key.ends_with(FILTER_CLSID_TEXT));
        }
        assert_eq!(source[2].2, r"C:\x.dll");
        assert_eq!(filter[2].2, r"C:\x.dll");
        assert_eq!(filter[8].2, r"C:\y.dll");
        assert!(filter[8].0.contains("WOW6432Node"));
        assert_eq!(
            (source[3].1, source[3].2.as_str()),
            (Some("ThreadingModel"), "Both")
        );
    }

    #[test]
    fn the_class_text_is_the_class() {
        let id = edgepad_camera_common::CLSID;
        assert_eq!(format!("{{{id:?}}}").to_uppercase(), CLSID_TEXT);
    }

    #[test]
    fn sha256_matches_a_known_value() {
        let hash = sha256(b"abc").unwrap();
        assert_eq!(hash[..4], [0xba, 0x78, 0x16, 0xbf]);
    }
}
