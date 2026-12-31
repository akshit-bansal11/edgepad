//! Folders and files only an administrator can change. The owner and list are the ones Edgepad's
//! own `AppFiles.cs` writes and checks, so the two accept each other's `Program Files\Edgepad`.

use std::ffi::c_void;
use std::fs::{self, File};
use std::io;
use std::mem::offset_of;
use std::os::windows::fs::MetadataExt;
use std::os::windows::io::FromRawHandle;
use std::path::Path;

use windows::Win32::Foundation::{ERROR_ALREADY_EXISTS, GENERIC_WRITE, HLOCAL, LocalFree};
use windows::Win32::Security::Authorization::*;
use windows::Win32::Security::*;
use windows::Win32::Storage::FileSystem::*;
use windows::core::{HSTRING, PWSTR};

use crate::Outcome;

/// Owned by Administrators, nothing inherited: SYSTEM and Administrators all, Users read and run.
/// The Frame Server's accounts are SYSTEM and Local Service, and the latter is one of Users.
const FOLDER: &str = "O:BAD:P(A;OICI;FA;;;SY)(A;OICI;FA;;;BA)(A;OICI;0x1200a9;;;BU)";
const FILE: &str = "O:BAD:P(A;;FA;;;SY)(A;;FA;;;BA)(A;;0x1200a9;;;BU)";

/// SYSTEM, Administrators, and TrustedInstaller, which owns Program Files.
const TRUSTED: [&str; 3] = [
    "S-1-5-18",
    "S-1-5-32-544",
    "S-1-5-80-956008885-3418522649-1831038044-1853292631-2271478464",
];
/// Every right that changes something, and GENERIC_WRITE and GENERIC_ALL unmapped.
const WRITES: u32 = 0x2 | 0x4 | 0x10 | 0x40 | 0x100 | 0x1_0000 | 0x4_0000 | 0x8_0000 | 0x5000_0000;
const INHERIT_ONLY: u8 = 0x8;
const ALLOW: u8 = 0;
const DENY: u8 = 1;

/// Runs `f` with security attributes holding `sddl`.
fn secured<T>(
    sddl: &str,
    f: impl FnOnce(&SECURITY_ATTRIBUTES) -> windows::core::Result<T>,
) -> windows::core::Result<T> {
    let mut descriptor = PSECURITY_DESCRIPTOR::default();
    // SAFETY: the descriptor lives until it is freed here, after its one use.
    unsafe {
        ConvertStringSecurityDescriptorToSecurityDescriptorW(
            &HSTRING::from(sddl),
            SDDL_REVISION_1,
            &mut descriptor,
            None,
        )?;
        let result = f(&SECURITY_ATTRIBUTES {
            nLength: size_of::<SECURITY_ATTRIBUTES>() as u32,
            lpSecurityDescriptor: descriptor.0,
            bInheritHandle: false.into(),
        });
        LocalFree(Some(HLOCAL(descriptor.0)));
        result
    }
}

/// Setup writes and deletes as administrator, so it never does either through a link or junction.
pub fn refuse_link(path: &Path) -> Outcome {
    const REPARSE_POINT: u32 = 0x400;
    match fs::symlink_metadata(path) {
        Ok(found) if found.file_attributes() & REPARSE_POINT != 0 => {
            Err(format!("{} is a link; not following it", path.display()).into())
        }
        Ok(_) => Ok(()),
        Err(e) if e.kind() == io::ErrorKind::NotFound => Ok(()),
        Err(e) => Err(e.into()),
    }
}

/// Fails unless only SYSTEM, administrators and TrustedInstaller can change what is at `path`.
/// Nothing is repaired: a folder somebody else could write to may already hold their files.
pub fn refuse_writable(path: &Path) -> Outcome {
    let mut owner = PSID::default();
    let mut acl: *mut ACL = std::ptr::null_mut();
    let mut descriptor = PSECURITY_DESCRIPTOR::default();
    // SAFETY: owner and list point into the descriptor, which is freed after the last use.
    unsafe {
        GetNamedSecurityInfoW(
            &HSTRING::from(path.as_os_str()),
            SE_FILE_OBJECT,
            OWNER_SECURITY_INFORMATION | DACL_SECURITY_INFORMATION,
            Some(&mut owner),
            None,
            Some(&mut acl),
            None,
            &mut descriptor,
        )
        .ok()?;
        let safe = only_admins(owner, acl);
        LocalFree(Some(HLOCAL(descriptor.0)));
        if safe? {
            Ok(())
        } else {
            Err(format!(
                "{} can be changed without administrator rights; delete it and run setup again",
                path.display()
            )
            .into())
        }
    }
}

/// # Safety
/// `owner` and `acl` come from one live security descriptor.
unsafe fn only_admins(owner: PSID, acl: *const ACL) -> windows::core::Result<bool> {
    // SAFETY: the caller's promise; each entry is read only as far as its own kind goes.
    unsafe {
        // No list at all lets everyone do everything.
        let Some(list) = acl.as_ref() else {
            return Ok(false);
        };
        if !trusted(owner)? {
            return Ok(false);
        }
        for index in 0..u32::from(list.AceCount) {
            let mut entry: *mut c_void = std::ptr::null_mut();
            GetAce(acl, index, &mut entry)?;
            // Fail closed: an entry that is not there cannot be judged.
            let Some(header) = entry.cast::<ACE_HEADER>().as_ref() else {
                return Ok(false);
            };
            if header.AceFlags & INHERIT_ONLY != 0 || header.AceType == DENY {
                continue;
            }
            // A kind of entry this does not know is not taken for harmless.
            if header.AceType != ALLOW {
                return Ok(false);
            }
            let Some(allowed) = entry.cast::<ACCESS_ALLOWED_ACE>().as_ref() else {
                return Ok(false);
            };
            // The SID runs on past `SidStart`, so it is reached from the entry, not the field.
            let sid = PSID(entry.byte_add(offset_of!(ACCESS_ALLOWED_ACE, SidStart)));
            if allowed.Mask & WRITES != 0 && !trusted(sid)? {
                return Ok(false);
            }
        }
        Ok(true)
    }
}

/// # Safety
/// `sid` is a valid SID.
unsafe fn trusted(sid: PSID) -> windows::core::Result<bool> {
    let mut text = PWSTR::null();
    // SAFETY: the caller's promise; the string is freed once copied.
    unsafe {
        ConvertSidToStringSidW(sid, &mut text)?;
        let name = text.to_string();
        LocalFree(Some(HLOCAL(text.0.cast())));
        Ok(name.is_ok_and(|name| TRUSTED.contains(&name.as_str())))
    }
}

/// Makes the folder locked in the one call that creates it, or accepts one that already is.
pub fn folder(path: &Path) -> Outcome {
    let name = HSTRING::from(path.as_os_str());
    // SAFETY: the name and attributes outlive the call.
    let made = secured(FOLDER, |security| unsafe {
        CreateDirectoryW(&name, Some(security))
    });
    match made {
        Err(e) if e.code() != ERROR_ALREADY_EXISTS.to_hresult() => return Err(e.into()),
        _ => {}
    }
    refuse_link(path)?;
    refuse_writable(path)
}

/// A new file, locked from the start. Fails if anything has the name.
pub fn create(path: &Path) -> windows::core::Result<File> {
    let name = HSTRING::from(path.as_os_str());
    secured(FILE, |security| {
        // SAFETY: the name and attributes outlive the call; `File` takes the only handle.
        unsafe {
            let handle = CreateFileW(
                &name,
                GENERIC_WRITE.0,
                FILE_SHARE_NONE,
                Some(security),
                CREATE_NEW,
                FILE_ATTRIBUTE_NORMAL,
                None,
            )?;
            Ok(File::from_raw_handle(handle.0))
        }
    })
}

#[cfg(test)]
mod tests {
    use std::io::Write;

    use super::*;

    fn scratch(name: &str) -> std::path::PathBuf {
        let base = std::env::temp_dir().join(format!("edgepad-{name}-{}", std::process::id()));
        fs::create_dir_all(&base).unwrap();
        base
    }

    #[test]
    fn a_linked_folder_is_refused() {
        let base = scratch("link");
        let (real, link) = (base.join("real"), base.join("link"));
        fs::create_dir(&real).unwrap();
        std::os::windows::fs::symlink_dir(&real, &link).unwrap();
        assert!(refuse_link(&link).is_err());
        assert!(refuse_link(&real).is_ok());
        assert!(refuse_link(&base.join("absent")).is_ok());
        fs::remove_dir(&link).unwrap();
        fs::remove_dir_all(&base).unwrap();
    }

    #[test]
    fn only_locked_folders_and_files_are_accepted() {
        let base = scratch("rights");
        // Inherits the user's own temp folder, which the user can write.
        let open = base.join("open");
        fs::create_dir(&open).unwrap();
        assert!(refuse_writable(&open).is_err());
        assert!(folder(&open).is_err(), "an existing folder is not repaired");
        assert!(refuse_writable(&open).is_err());

        let locked = base.join("locked");
        folder(&locked).unwrap();
        folder(&locked).unwrap();
        let file = locked.join("a.dll");
        create(&file).unwrap().write_all(b"x").unwrap();
        refuse_writable(&file).unwrap();
        assert!(create(&file).is_err(), "never over an existing file");
        fs::remove_dir_all(&base).unwrap();
    }
}
