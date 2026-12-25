//! Whether the taskbar is dark, read from the registry inside this process.

/// As today's app decides it: dark only when the value is there and 0. A missing value, a fresh install,
/// is Windows' own default, a light taskbar, and so is a failed read.
#[cfg(windows)]
pub fn is_dark() -> bool {
    use windows_sys::Win32::Foundation::ERROR_SUCCESS;
    use windows_sys::Win32::System::Registry::{RegGetValueW, HKEY_CURRENT_USER, RRF_RT_REG_DWORD};

    let (key, value) = (wide(KEY), wide("SystemUsesLightTheme"));
    let mut light = 1u32;
    let mut size = 4u32;
    // SAFETY: both names end in a null, and `size` is the size of `light`.
    let result = unsafe {
        RegGetValueW(
            HKEY_CURRENT_USER,
            key.as_ptr(),
            value.as_ptr(),
            RRF_RT_REG_DWORD,
            std::ptr::null_mut(),
            std::ptr::from_mut(&mut light).cast(),
            &mut size,
        )
    };
    result == ERROR_SUCCESS && light == 0
}

/// Blocks, and calls `changed` each time the theme settings are written. Returns only if Windows refuses
/// to watch them.
#[cfg(windows)]
pub fn watch(changed: impl Fn()) {
    use windows_sys::Win32::Foundation::ERROR_SUCCESS;
    use windows_sys::Win32::System::Registry::{
        RegCloseKey, RegNotifyChangeKeyValue, RegOpenKeyExW, HKEY, HKEY_CURRENT_USER, KEY_NOTIFY,
        REG_NOTIFY_CHANGE_LAST_SET,
    };

    let name = wide(KEY);
    let mut key: HKEY = std::ptr::null_mut();
    // SAFETY: the name ends in a null and `key` receives the handle.
    let opened =
        unsafe { RegOpenKeyExW(HKEY_CURRENT_USER, name.as_ptr(), 0, KEY_NOTIFY, &mut key) };
    if opened != ERROR_SUCCESS {
        return;
    }
    // SAFETY: `key` is open; with no event and not asynchronous, the call waits for the next write.
    while unsafe {
        RegNotifyChangeKeyValue(key, 0, REG_NOTIFY_CHANGE_LAST_SET, std::ptr::null_mut(), 0)
    } == ERROR_SUCCESS
    {
        changed();
    }
    // SAFETY: `key` is open and not used again.
    unsafe { RegCloseKey(key) };
}

#[cfg(windows)]
const KEY: &str = r"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize";

#[cfg(windows)]
fn wide(text: &str) -> Vec<u16> {
    text.encode_utf16().chain([0]).collect()
}

/// The menu bar and most Linux panels are dark or neutral.
#[cfg(not(windows))]
pub fn is_dark() -> bool {
    true
}

#[cfg(not(windows))]
pub fn watch(_changed: impl Fn()) {}
