//! What the media source (in a Windows service) and the host (in Edgepad) agree on.

pub mod pipe;

use windows::core::GUID;

/// The COM class of the media source.
pub const CLSID: GUID = GUID::from_u128(0x7a1f3c52_9d0e_4b8a_a6c4_2f5b8e91d7c3);
/// The same class as the registry and `MFCreateVirtualCamera` write it.
pub const CLSID_TEXT: &str = "{7A1F3C52-9D0E-4B8A-A6C4-2F5B8E91D7C3}";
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
        assert_eq!(
            parse_header(&header(u32::from(u16::MAX), u32::from(u16::MAX), 0)),
            None
        );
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
