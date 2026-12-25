//! `edgepad-camera-setup install|remove`, as administrator. Takes no paths: the DLL is built in,
//! it goes to Program Files, and only its COM class is written to the registry.

use std::fs;
use std::io::{self, Write};
use std::os::windows::fs::MetadataExt;
use std::path::{Path, PathBuf};

use edgepad_camera_common::CLSID_TEXT;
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
const FILE: &str = "edgepad_camera.dll";

type Outcome = Result<(), Box<dyn std::error::Error>>;

/// The one key `remove` deletes; everything `install` writes is under it.
fn class_key() -> String {
    format!(r"SOFTWARE\Classes\CLSID\{CLSID_TEXT}")
}

/// Key, value name (`None` is the default value), text.
fn entries(dll: &str) -> [(String, Option<&'static str>, String); 3] {
    let server = format!(r"{}\InprocServer32", class_key());
    [
        (class_key(), None, "Edgepad Camera".into()),
        (server.clone(), None, dll.into()),
        (server, Some("ThreadingModel"), "Both".into()),
    ]
}

fn folder() -> Result<PathBuf, Box<dyn std::error::Error>> {
    // Asked of Windows, not of the environment, which an elevated program inherits from the user.
    // SAFETY: the returned string is freed after it is copied.
    unsafe {
        let raw = SHGetKnownFolderPath(&FOLDERID_ProgramFiles, KF_FLAG_DEFAULT, None)?;
        let text = raw.to_string();
        CoTaskMemFree(Some(raw.0.cast()));
        Ok(Path::new(&text?).join("Edgepad"))
    }
}

/// Setup writes and deletes as administrator, so it never does either through a link or junction.
fn refuse_link(folder: &Path) -> Outcome {
    const REPARSE_POINT: u32 = 0x400;
    match fs::symlink_metadata(folder) {
        Ok(found) if found.file_attributes() & REPARSE_POINT != 0 => {
            Err(format!("{} is a link; not following it", folder.display()).into())
        }
        Ok(_) => Ok(()),
        Err(e) if e.kind() == io::ErrorKind::NotFound => Ok(()),
        Err(e) => Err(e.into()),
    }
}

fn sha256(bytes: &[u8]) -> Result<[u8; 32], Box<dyn std::error::Error>> {
    let mut hash = [0; 32];
    // SAFETY: a pseudo handle and two buffers with their own lengths.
    unsafe { BCryptHash(BCRYPT_SHA256_ALG_HANDLE, None, bytes, &mut hash).ok()? };
    Ok(hash)
}

/// Deletes a file, or, while a program still has it loaded, moves it aside to be deleted at restart.
fn retire(file: &Path) -> Outcome {
    match fs::remove_file(file) {
        Ok(()) => return Ok(()),
        Err(e) if e.kind() == io::ErrorKind::NotFound => return Ok(()),
        Err(_) => {}
    }
    let aside = file.with_extension(format!("old-{}", std::process::id()));
    fs::rename(file, &aside)?;
    // SAFETY: a path we built; no new name means delete.
    unsafe {
        MoveFileExW(
            &HSTRING::from(aside.as_os_str()),
            PCWSTR::null(),
            MOVEFILE_DELAY_UNTIL_REBOOT,
        )?;
    }
    Ok(())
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

fn install() -> Outcome {
    if DLL.is_empty() {
        return Err("this build of setup has no camera DLL inside".into());
    }
    let folder = folder()?;
    // Program Files gives administrators write and everyone, Local Service too, read.
    refuse_link(&folder)?;
    fs::create_dir_all(&folder)?;
    refuse_link(&folder)?;
    let file = folder.join(FILE);
    retire(&file)?;
    fs::File::create_new(&file)?.write_all(DLL)?;
    if sha256(&fs::read(&file)?)? != sha256(DLL)? {
        return Err("the installed DLL differs from the one built in".into());
    }
    let path = file.to_str().ok_or("the Program Files path is not text")?;
    for (key, name, value) in entries(path) {
        write_value(&key, name, &value)?;
    }
    println!("Installed {path}");
    Ok(())
}

fn remove() -> Outcome {
    // SAFETY: deletes only our class key.
    let gone = unsafe { RegDeleteTreeW(HKEY_LOCAL_MACHINE, &HSTRING::from(class_key())) };
    if gone != ERROR_SUCCESS && gone != ERROR_FILE_NOT_FOUND {
        gone.ok()?;
    }
    let folder = folder()?;
    refuse_link(&folder)?;
    retire(&folder.join(FILE))?;
    // Only if empty: Edgepad may keep other things there.
    let _ = fs::remove_dir(folder);
    Ok(())
}

fn run(order: &str) -> Outcome {
    // SAFETY: takes nothing.
    if !unsafe { IsUserAnAdmin() }.as_bool() {
        return Err("run this as administrator".into());
    }
    match order {
        "install" => install().inspect_err(|_| {
            let _ = remove();
        }),
        _ => remove().map(|()| println!("Removed")),
    }
}

fn main() -> Outcome {
    // First of all: a DLL loaded by name from here on comes from System32.
    // SAFETY: takes a flag only.
    unsafe { SetDefaultDllDirectories(LOAD_LIBRARY_SEARCH_SYSTEM32)? };
    let args: Vec<String> = std::env::args().skip(1).collect();
    match args.as_slice() {
        [order] if order == "install" || order == "remove" => run(order),
        _ => Err("usage: edgepad-camera-setup install|remove".into()),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn writes_only_under_the_key_that_remove_deletes() {
        let all = entries(r"C:\x.dll");
        assert_eq!(all.len(), 3);
        for (key, _, _) in &all {
            assert!(key.starts_with(&class_key()));
        }
        assert!(class_key().ends_with('}'));
        assert_eq!(all[1].2, r"C:\x.dll");
        assert_eq!(
            (all[2].1, all[2].2.as_str()),
            (Some("ThreadingModel"), "Both")
        );
    }

    #[test]
    fn the_class_text_is_the_class() {
        let id = edgepad_camera_common::CLSID;
        assert_eq!(format!("{{{id:?}}}").to_uppercase(), CLSID_TEXT);
    }

    #[test]
    fn a_linked_folder_is_refused() {
        let base = std::env::temp_dir().join(format!("edgepad-link-{}", std::process::id()));
        let (real, link) = (base.join("real"), base.join("link"));
        fs::create_dir_all(&real).unwrap();
        std::os::windows::fs::symlink_dir(&real, &link).unwrap();
        assert!(refuse_link(&link).is_err());
        assert!(refuse_link(&real).is_ok());
        assert!(refuse_link(&base.join("absent")).is_ok());
        fs::remove_dir(&link).unwrap();
        fs::remove_dir_all(&base).unwrap();
    }

    #[test]
    fn sha256_matches_a_known_value() {
        let hash = sha256(b"abc").unwrap();
        assert_eq!(hash[..4], [0xba, 0x78, 0x16, 0xbf]);
    }
}
