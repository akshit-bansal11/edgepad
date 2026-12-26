//! Sizes and times in the reader's words, from Windows' own ICU, which is what the web view's Intl used.

use windows_sys::Win32::Globalization::{
    unumf_close, unumf_closeResult, unumf_formatDouble, unumf_openForSkeletonAndLocale,
    unumf_openResult, unumf_resultToString, ureldatefmt_close, ureldatefmt_format,
    ureldatefmt_open, UDAT_REL_UNIT_DAY, UDAT_REL_UNIT_HOUR, UDAT_REL_UNIT_MINUTE, UDAT_STYLE_LONG,
    UDISPCTX_CAPITALIZATION_NONE, U_ZERO_ERROR,
};

fn locale_z(locale: &str) -> Vec<u8> {
    locale.bytes().chain([0]).collect()
}

fn taken(buffer: &[u16], length: i32) -> Option<String> {
    let length = usize::try_from(length).ok()?;
    Some(String::from_utf16_lossy(buffer.get(..length)?))
}

/// "182 kB", "4.6 MB".
pub fn size(locale: &str, bytes: u64) -> String {
    let units = ["kilobyte", "megabyte", "gigabyte"];
    let mut value = bytes as f64 / 1000.0;
    let mut unit = 0;
    while value >= 1000.0 && unit < units.len() - 1 {
        value /= 1000.0;
        unit += 1;
    }
    let skeleton: Vec<u16> = format!("measure-unit/digital-{} .#", units[unit])
        .encode_utf16()
        .collect();
    let mut buffer = [0u16; 64];
    let mut status = U_ZERO_ERROR;
    // SAFETY: the skeleton has the length given, the locale ends in a null, the buffer has the size
    // given, and every call does nothing once `status` holds a failure.
    let length = unsafe {
        let formatter = unumf_openForSkeletonAndLocale(
            skeleton.as_ptr(),
            skeleton.len() as i32,
            locale_z(locale).as_ptr(),
            &mut status,
        );
        let result = unumf_openResult(&mut status);
        if status > U_ZERO_ERROR {
            return format!("{value:.1} {}", units[unit]);
        }
        unumf_formatDouble(formatter, value, result, &mut status);
        let length = unumf_resultToString(
            result,
            buffer.as_mut_ptr(),
            buffer.len() as i32,
            &mut status,
        );
        unumf_closeResult(result);
        unumf_close(formatter);
        length
    };
    taken(&buffer, length).unwrap_or_default()
}

/// "4 minutes ago", "yesterday".
pub fn ago(locale: &str, seconds: u64) -> String {
    let (size, unit) = match seconds {
        0..3600 => (60.0, UDAT_REL_UNIT_MINUTE),
        3600..86400 => (3600.0, UDAT_REL_UNIT_HOUR),
        _ => (86400.0, UDAT_REL_UNIT_DAY),
    };
    let value = -(seconds as f64 / size).round();
    let mut buffer = [0u16; 96];
    let mut status = U_ZERO_ERROR;
    // SAFETY: as above.
    let length = unsafe {
        let formatter = ureldatefmt_open(
            locale_z(locale).as_ptr(),
            std::ptr::null_mut(),
            UDAT_STYLE_LONG,
            UDISPCTX_CAPITALIZATION_NONE,
            &mut status,
        );
        if status > U_ZERO_ERROR {
            return String::new();
        }
        let length = ureldatefmt_format(
            formatter,
            value,
            unit,
            buffer.as_mut_ptr(),
            buffer.len() as i32,
            &mut status,
        );
        ureldatefmt_close(formatter);
        length
    };
    taken(&buffer, length).unwrap_or_default()
}

/// Minutes and seconds of a recording.
pub fn clock(seconds: u64) -> String {
    format!("{}:{:02}", seconds / 60, seconds % 60)
}
