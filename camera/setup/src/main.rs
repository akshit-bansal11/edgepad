//! `edgepad-camera-setup install|remove`, as administrator. Takes no paths: the DLL is built in,
//! it goes to Program Files, and only its COM class is written to the registry.
//!
//! Exit codes: 0 done, 1 failed, 3 done, but an older camera DLL is still loaded by a running
//! program, or could not be cleared away: restart Windows. No service is stopped here.

mod folder;

use std::fs;
use std::io::{self, Write};
use std::path::{Path, PathBuf};
use std::process::ExitCode;

use edgepad_camera_common::{CLSID_TEXT, VERSION, VERSION_VALUE, now_ms};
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
const PREFIX: &str = "edgepad_camera";
const IN_USE: u8 = 3;

type Outcome = Result<(), Box<dyn std::error::Error>>;
/// The one key `remove` deletes; everything `install` writes is under it.
fn class_key() -> String {
    format!(r"SOFTWARE\Classes\CLSID\{CLSID_TEXT}")
}

/// Key, value name (`None` is the default value), text.
fn entries(dll: &str) -> [(String, Option<&'static str>, String); 4] {
    let server = format!(r"{}\InprocServer32", class_key());
    [
        (class_key(), None, "Edgepad Camera".into()),
        (class_key(), Some(VERSION_VALUE), VERSION.into()),
        (server.clone(), None, dll.into()),
        (server, Some("ThreadingModel"), "Both".into()),
    ]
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
fn dll_name() -> Result<String, Box<dyn std::error::Error>> {
    let id: String = sha256(DLL)?[..8]
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect();
    Ok(format!("{PREFIX}-{id}.dll"))
}

/// Deletes every camera DLL but `keep`. One a program still has loaded is moved aside, to be
/// deleted at restart, and makes the answer true.
fn sweep(folder: &Path, keep: Option<&str>) -> Result<bool, Box<dyn std::error::Error>> {
    let mut loaded = false;
    for entry in fs::read_dir(folder)? {
        let file = entry?.path();
        let Some(name) = file.file_name().and_then(|n| n.to_str()) else {
            continue;
        };
        if !name.starts_with(PREFIX) || keep == Some(name) {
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

/// Returns whether an older DLL is still loaded.
fn install() -> Result<bool, Box<dyn std::error::Error>> {
    if DLL.is_empty() {
        return Err("this build of setup has no camera DLL inside".into());
    }
    let [edgepad, camera] = folders()?;
    folder::folder(&edgepad)?;
    folder::folder(&camera)?;
    let name = dll_name()?;
    let file = camera.join(&name);
    folder::refuse_link(&file)?;
    let present = file.try_exists()?;
    if present {
        folder::refuse_writable(&file)?;
    }
    // Already there and whole: it may be loaded, and there is nothing to change.
    if !present || sha256(&fs::read(&file)?)? != sha256(DLL)? {
        if present {
            fs::remove_file(&file)?;
        }
        folder::create(&file)?.write_all(DLL)?;
        if sha256(&fs::read(&file)?)? != sha256(DLL)? {
            return Err("the installed DLL differs from the one built in".into());
        }
    }
    let path = file.to_str().ok_or("the Program Files path is not text")?;
    for (key, value_name, value) in entries(path) {
        write_value(&key, value_name, &value)?;
    }
    println!("Installed {path}");
    // The new camera is in place: a clean-up that fails must not undo it, so it counts as "restart".
    Ok(sweep(&camera, Some(&name)).unwrap_or(true))
}

/// Returns whether a DLL is still loaded.
fn remove() -> Result<bool, Box<dyn std::error::Error>> {
    // SAFETY: deletes only our class key.
    let gone = unsafe { RegDeleteTreeW(HKEY_LOCAL_MACHINE, &HSTRING::from(class_key())) };
    if gone != ERROR_SUCCESS && gone != ERROR_FILE_NOT_FOUND {
        gone.ok()?;
    }
    let [edgepad, camera] = folders()?;
    let mut loaded = false;
    if camera.try_exists()? {
        for folder in [&edgepad, &camera] {
            folder::refuse_link(folder)?;
            folder::refuse_writable(folder)?;
        }
        loaded = sweep(&camera, None).unwrap_or(true);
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
            eprintln!(
                "An older camera is still in use. Restart Windows."
            );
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
    fn writes_only_under_the_key_that_remove_deletes() {
        let all = entries(r"C:\x.dll");
        assert_eq!(all.len(), 4);
        for (key, _, _) in &all {
            assert!(key.starts_with(&class_key()));
        }
        assert!(class_key().ends_with('}'));
        assert_eq!(all[2].2, r"C:\x.dll");
        assert_eq!(
            (all[3].1, all[3].2.as_str()),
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
