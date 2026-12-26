//! Sizes, dates and times in the reader's words, from Windows' own ICU, which is what the web view's
//! Intl used.

use windows_sys::Win32::Globalization::{
    udat_close, udat_format, udat_open, udatpg_close, udatpg_getBestPattern, udatpg_open,
    unumf_close, unumf_closeResult, unumf_formatDouble, unumf_openForSkeletonAndLocale,
    unumf_openResult, unumf_resultToString, ureldatefmt_close, ureldatefmt_format,
    ureldatefmt_open, UDAT_PATTERN, UDAT_REL_UNIT_DAY, UDAT_REL_UNIT_HOUR, UDAT_REL_UNIT_MINUTE,
    UDAT_STYLE_LONG, UDISPCTX_CAPITALIZATION_NONE, U_ZERO_ERROR,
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

/// `at`, in milliseconds since 1970, with the parts `skeleton` names, in the order and words of the
/// locale. `zone` is the computer's own when there is none.
fn moment(locale: &str, zone: Option<&str>, skeleton: &str, at: f64) -> String {
    let locale = locale_z(locale);
    let skeleton: Vec<u16> = skeleton.encode_utf16().collect();
    let id: Option<Vec<u16>> = zone.map(|z| z.encode_utf16().collect());
    let (id, id_length) = id
        .as_ref()
        .map_or((std::ptr::null(), 0), |z| (z.as_ptr(), z.len() as i32));
    let mut pattern = [0u16; 64];
    let mut buffer = [0u16; 64];
    let mut status = U_ZERO_ERROR;
    // SAFETY: the skeleton, the zone and both buffers have the lengths given, the locale ends in a
    // null, and every call does nothing once `status` holds a failure.
    let length = unsafe {
        let generator = udatpg_open(locale.as_ptr(), &mut status);
        if status > U_ZERO_ERROR {
            return String::new();
        }
        let pattern_length = udatpg_getBestPattern(
            generator,
            skeleton.as_ptr(),
            skeleton.len() as i32,
            pattern.as_mut_ptr(),
            pattern.len() as i32,
            &mut status,
        );
        udatpg_close(generator);
        if status > U_ZERO_ERROR {
            return String::new();
        }
        let formatter = udat_open(
            UDAT_PATTERN,
            UDAT_PATTERN,
            locale.as_ptr(),
            id,
            id_length,
            pattern.as_ptr(),
            pattern_length,
            &mut status,
        );
        if status > U_ZERO_ERROR {
            return String::new();
        }
        let length = udat_format(
            formatter.cast_const().cast(),
            at,
            buffer.as_mut_ptr(),
            buffer.len() as i32,
            std::ptr::null_mut(),
            &mut status,
        );
        udat_close(formatter);
        length
    };
    taken(&buffer, length).unwrap_or_default()
}

/// When an AI tool was last heard from: `never`, the time when that was today, else the day and month.
/// `at` and `now` are seconds since 1970.
pub fn heard(locale: &str, zone: Option<&str>, never: &str, at: Option<u64>, now: u64) -> String {
    let Some(at) = at else {
        return never.to_string();
    };
    let (at, now) = (at as f64 * 1000.0, now as f64 * 1000.0);
    let day = |t| moment(locale, zone, "yMMMd", t);
    let skeleton = if day(at) == day(now) { "jmm" } else { "MMMd" };
    moment(locale, zone, skeleton, at)
}
