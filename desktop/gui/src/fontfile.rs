//! The system's font files, mapped instead of read: their pages are Windows' own shared cache and are
//! not this process's private memory. Chinese, Japanese and Korean fonts are tens of megabytes each.

use std::collections::HashMap;
use std::fs::File;
use std::os::windows::io::AsRawHandle;
use std::path::PathBuf;
use std::sync::{Mutex, OnceLock, PoisonError};

use windows_sys::Win32::Foundation::CloseHandle;
use windows_sys::Win32::System::Memory::{
    CreateFileMappingW, MapViewOfFile, FILE_MAP_READ, PAGE_READONLY,
};

type Mapped = HashMap<&'static str, Option<&'static [u8]>>;

/// The bytes of a file in Windows' font folder, for as long as the process lives.
pub fn mapped(name: &'static str) -> Option<&'static [u8]> {
    static MAPPED: OnceLock<Mutex<Mapped>> = OnceLock::new();
    let mut all = MAPPED
        .get_or_init(Mutex::default)
        .lock()
        .unwrap_or_else(PoisonError::into_inner);
    *all.entry(name).or_insert_with(|| {
        let folder = PathBuf::from(std::env::var_os("SystemRoot")?).join("Fonts");
        map(&File::open(folder.join(name)).ok()?)
    })
}

fn map(file: &File) -> Option<&'static [u8]> {
    let length = usize::try_from(file.metadata().ok()?.len()).ok()?;
    // SAFETY: the file is open and read-only; the view outlives both handles and is never unmapped, so
    // the slice stays valid. Windows' own fonts are not rewritten in place while in use.
    unsafe {
        let mapping = CreateFileMappingW(
            file.as_raw_handle(),
            std::ptr::null(),
            PAGE_READONLY,
            0,
            0,
            std::ptr::null(),
        );
        if mapping.is_null() {
            return None;
        }
        let view = MapViewOfFile(mapping, FILE_MAP_READ, 0, 0, 0);
        CloseHandle(mapping);
        if view.Value.is_null() {
            return None;
        }
        Some(std::slice::from_raw_parts(view.Value.cast::<u8>(), length))
    }
}

fn be16(data: &[u8], at: usize) -> Option<u16> {
    Some(u16::from_be_bytes(data.get(at..at + 2)?.try_into().ok()?))
}

fn be32(data: &[u8], at: usize) -> Option<usize> {
    let bytes = data.get(at..at + 4)?.try_into().ok()?;
    usize::try_from(u32::from_be_bytes(bytes)).ok()
}

/// The weight the face at `offset` says it has, from its OS/2 table.
fn weight(data: &[u8], offset: usize) -> Option<u16> {
    let tables = usize::from(be16(data, offset + 4)?);
    (0..tables)
        .map(|i| offset + 12 + i * 16)
        .find(|at| data.get(*at..at + 4) == Some(b"OS/2".as_slice()))
        .and_then(|at| be16(data, be32(data, at + 8)? + 4))
}

/// Which face of a collection is nearest to `wanted`; a plain font file has only face 0.
pub fn face(data: &[u8], wanted: u16) -> u32 {
    if data.get(..4) != Some(b"ttcf".as_slice()) {
        return 0;
    }
    let faces = be32(data, 8).unwrap_or(0).min(64);
    (0..faces)
        .filter_map(|i| Some((i, weight(data, be32(data, 12 + i * 4)?)?)))
        .min_by_key(|(_, has)| has.abs_diff(wanted))
        .map_or(0, |(i, _)| i as u32)
}
