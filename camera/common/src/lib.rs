//! What the camera DLL (the media source in a Windows service, or the DirectShow filter in any
//! program) and the host (in Edgepad) agree on.

pub mod pipe;

use windows::Win32::Foundation::{E_UNEXPECTED, HANDLE, HLOCAL, LocalFree};
use windows::Win32::Security::Authorization::ConvertSidToStringSidW;
use windows::Win32::Security::{GetTokenInformation, TOKEN_QUERY, TOKEN_USER, TokenUser};
use windows::Win32::System::Registry::{HKEY_LOCAL_MACHINE, RRF_RT_REG_SZ, RegGetValueW};
use windows::Win32::System::Threading::{GetCurrentProcess, OpenProcessToken};
use windows::core::{Error, GUID, PWSTR, Result, w};

/// The COM class of the media source.
pub const CLSID: GUID = GUID::from_u128(0x7a1f3c52_9d0e_4b8a_a6c4_2f5b8e91d7c3);
/// The same class as the registry and `MFCreateVirtualCamera` write it.
pub const CLSID_TEXT: &str = "{7A1F3C52-9D0E-4B8A-A6C4-2F5B8E91D7C3}";
/// The COM class of the DirectShow filter, the camera of Windows 10.
pub const FILTER_CLSID: GUID = GUID::from_u128(0x5c9e1b70_2a4d_4e36_9b8f_0d6a7c14e2a9);
/// The same class as the registry writes it.
pub const FILTER_CLSID_TEXT: &str = "{5C9E1B70-2A4D-4E36-9B8F-0D6A7C14E2A9}";
/// Camera attribute: the SID, as text, of the user whose pipe the source may read.
pub const ATTR_OWNER: GUID = GUID::from_u128(0x3b6d0a11_57e2_4f0c_9a41_c2d8e6f01b24);
/// Camera attribute: [`KEY_LEN`] random bytes, half the pipe's name and half the password.
pub const ATTR_KEY: GUID = GUID::from_u128(0x9e52c7d4_0b1a_4c66_8f3e_71a9b4d25c08);

pub const KEY_LEN: usize = 32;
pub const HELLO_LEN: usize = 24;
pub const HEADER_LEN: usize = 24;
/// A picture is not shown once it is this old, counted from when the host pushed it.
pub const STALE_MS: u64 = 1000;
pub const FPS: u32 = 30;
/// One frame in Media Foundation's 100 ns units.
pub const FRAME_100NS: i64 = 10_000_000 / FPS as i64;
/// The only picture sizes that cross the pipe or leave the camera.
pub const SIZES: [(u32, u32); 2] = [(1280, 720), (1920, 1080)];
/// The most one frame can take, so the most the source ever allocates for one.
pub const MAX_PAYLOAD: usize = nv12_len(1920, 1080);

pub const PROTOCOL: u32 = 2;
/// What setup writes beside the class, for the app to compare with its own.
pub const VERSION: &str = concat!(env!("CARGO_PKG_VERSION"), ".2");
/// The registry value of the class key that holds [`VERSION`].
pub const VERSION_VALUE: &str = "Version";

pub const fn nv12_len(width: u32, height: u32) -> usize {
    width as usize * height as usize * 3 / 2
}

/// The first thing the source says: who it is and that it knows the password.
pub fn hello(key: &[u8; KEY_LEN]) -> [u8; HELLO_LEN] {
    let mut out = [0; HELLO_LEN];
    out[..4].copy_from_slice(b"EPCH");
    out[4..8].copy_from_slice(&PROTOCOL.to_le_bytes());
    out[8..].copy_from_slice(&key[16..]);
    out
}

/// Compares in constant time.
pub fn hello_matches(got: &[u8; HELLO_LEN], key: &[u8; KEY_LEN]) -> bool {
    let want = hello(key);
    got.iter().zip(want).fold(0, |diff, (a, b)| diff | (a ^ b)) == 0
}

/// Milliseconds since Windows started: the one clock both ends of the pipe share.
pub fn now_ms() -> u64 {
    // SAFETY: takes nothing.
    unsafe { windows::Win32::System::SystemInformation::GetTickCount64() }
}

pub fn header(width: u32, height: u32, pushed_ms: u64) -> [u8; HEADER_LEN] {
    let mut out = [0; HEADER_LEN];
    out[..4].copy_from_slice(b"EPCF");
    out[4..6].copy_from_slice(&(width as u16).to_le_bytes());
    out[6..8].copy_from_slice(&(height as u16).to_le_bytes());
    out[8..12].copy_from_slice(&(nv12_len(width, height) as u32).to_le_bytes());
    out[16..].copy_from_slice(&pushed_ms.to_le_bytes());
    out
}

/// Width, height, payload length and push time, only when every byte but the time is what
/// [`header`] writes for a size in [`SIZES`].
pub fn parse_header(bytes: &[u8; HEADER_LEN]) -> Option<(u32, u32, usize, u64)> {
    let mut time = [0; 8];
    time.copy_from_slice(&bytes[16..]);
    let pushed = u64::from_le_bytes(time);
    SIZES
        .into_iter()
        .find(|&(w, h)| header(w, h, pushed) == *bytes)
        .map(|(w, h)| (w, h, nv12_len(w, h), pushed))
}

pub fn pipe_name(key: &[u8; KEY_LEN]) -> String {
    let id: String = key[..16].iter().map(|b| format!("{b:02x}")).collect();
    format!(r"\\.\pipe\edgepad-camera-{id}")
}

/// The pipe the DirectShow filter reads. Nothing secret is in the name: the list on the pipe lets in
/// only this user, and the filter only trusts a pipe this user owns.
pub fn shared_pipe_name(owner: &str) -> String {
    format!(r"\\.\pipe\edgepad-camera-user-{owner}")
}

/// The label the host puts on its pipes: medium integrity, nothing up to read or write. A program in
/// a sandbox runs below that and cannot put it on a pipe of its own, so the camera DLL trusts no pipe
/// without it, whoever owns the pipe.
pub const PIPE_LABEL: &str = "S:(ML;;NWNR;;;ME)";
/// The level of [`PIPE_LABEL`], `SECURITY_MANDATORY_MEDIUM_RID`.
pub const PIPE_LEVEL: u32 = 0x2000;

/// Whether this Windows has Media Foundation's virtual cameras (build 22000, Windows 11). Below it
/// the camera is the DirectShow filter. An unreadable build counts as a new Windows.
pub fn has_virtual_camera() -> bool {
    let mut text = [0u16; 16];
    let mut bytes = size_of_val(&text) as u32;
    // SAFETY: the buffer and its size in bytes.
    let read = unsafe {
        RegGetValueW(
            HKEY_LOCAL_MACHINE,
            w!(r"SOFTWARE\Microsoft\Windows NT\CurrentVersion"),
            w!("CurrentBuildNumber"),
            RRF_RT_REG_SZ,
            None,
            Some(text.as_mut_ptr().cast()),
            Some(&mut bytes),
        )
    };
    let end = text.iter().position(|&c| c == 0).unwrap_or(0);
    let build = String::from_utf16_lossy(&text[..end]).parse::<u32>();
    read.is_err() || build.map_or(true, |build| build >= 22000)
}

/// The SID, as text, of the user this process runs as.
pub fn current_user() -> Result<String> {
    // SAFETY: the token and the string are released below; `buffer` is aligned for TOKEN_USER.
    unsafe {
        let mut token = HANDLE::default();
        OpenProcessToken(GetCurrentProcess(), TOKEN_QUERY, &mut token)?;
        let token = pipe::Handle(token);
        let mut buffer = [0u64; 32];
        let mut length = 0;
        GetTokenInformation(
            token.0,
            TokenUser,
            Some(buffer.as_mut_ptr().cast()),
            size_of_val(&buffer) as u32,
            &mut length,
        )?;
        let user = &*buffer.as_ptr().cast::<TOKEN_USER>();
        let mut text = PWSTR::null();
        ConvertSidToStringSidW(user.User.Sid, &mut text)?;
        let owner = text.to_string();
        LocalFree(Some(HLOCAL(text.0.cast())));
        owner.map_err(|_| Error::from_hresult(E_UNEXPECTED))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn header_round_trips_every_size() {
        for (w, h) in SIZES {
            assert_eq!(
                parse_header(&header(w, h, 7)),
                Some((w, h, nv12_len(w, h), 7))
            );
        }
    }

    #[test]
    fn hostile_headers_are_refused() {
        assert_eq!(parse_header(&[0; HEADER_LEN]), None);
        assert_eq!(parse_header(&[0xff; HEADER_LEN]), None);
        assert_eq!(parse_header(&header(640, 480, 0)), None);
        // Built by hand: `header` of such a size overflows a 32-bit program.
        let mut huge = header(1280, 720, 0);
        huge[4..8].fill(0xff);
        assert_eq!(parse_header(&huge), None);
        // Every byte before the time.
        for byte in 0..16 {
            let mut bad = header(1280, 720, 0);
            bad[byte] ^= 1;
            assert_eq!(parse_header(&bad), None, "byte {byte}");
        }
    }

    #[test]
    fn hello_needs_the_password_half() {
        let key = [7; KEY_LEN];
        assert!(hello_matches(&hello(&key), &key));
        let mut other = key;
        other[31] = 8;
        assert!(!hello_matches(&hello(&other), &key));
        assert!(!hello_matches(&[0; HELLO_LEN], &key));
    }

    #[test]
    fn the_shared_pipe_is_one_per_user() {
        let owner = current_user().unwrap();
        assert!(owner.starts_with("S-1-"), "{owner}");
        assert!(shared_pipe_name(&owner).ends_with(&owner));
        assert_eq!(
            format!("{{{FILTER_CLSID:?}}}").to_uppercase(),
            FILTER_CLSID_TEXT
        );
    }

    #[test]
    fn format_maths() {
        assert_eq!(nv12_len(1280, 720), 1_382_400);
        assert_eq!(MAX_PAYLOAD, 3_110_400);
        assert_eq!(FRAME_100NS, 333_333);
    }

    #[test]
    fn pipe_name_shows_only_the_first_half() {
        let mut key = [0; KEY_LEN];
        key[0] = 0xab;
        key[16..].fill(0xee);
        assert_eq!(
            pipe_name(&key),
            r"\\.\pipe\edgepad-camera-ab000000000000000000000000000000"
        );
    }
}
