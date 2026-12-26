//! The manifest that asks for the current common controls (the tray menu's crate imports from them when
//! it is built with that feature, and without the manifest Windows will not start the exe at all), and
//! the exe's icon and version information, written as a resource file the linker takes, so that no crate
//! and no other program is needed.

use std::env;
use std::fs;
use std::io;
use std::path::PathBuf;

const ICON: &str = "../../windows/src/Edgepad/edgepad.ico";

fn main() -> io::Result<()> {
    println!("cargo:rerun-if-changed=build.rs");
    println!("cargo:rerun-if-changed={ICON}");
    println!("cargo:rerun-if-env-changed=EDGEPAD_VERSION");
    let target = |name: &str| env::var(name).unwrap_or_default();
    if target("CARGO_CFG_TARGET_OS") != "windows" || target("CARGO_CFG_TARGET_ENV") != "msvc" {
        return Ok(());
    }
    let controls = "type='win32' name='Microsoft.Windows.Common-Controls' version='6.0.0.0' \
                    processorArchitecture='*' publicKeyToken='6595b64144ccf1df' language='*'";
    println!("cargo:rustc-link-arg-bins=/MANIFEST:EMBED");
    println!("cargo:rustc-link-arg-bins=/MANIFESTDEPENDENCY:{controls}");
    let version = env::var("EDGEPAD_VERSION").unwrap_or_else(|_| target("CARGO_PKG_VERSION"));

    // The empty entry that says this is a 32-bit resource file.
    let mut res = Vec::new();
    resource(&mut res, 0, 0, &[]);
    icons(&mut res, &fs::read(ICON)?).ok_or(io::ErrorKind::InvalidData)?;
    resource(&mut res, 16, 1, &about(&version));

    let out = PathBuf::from(target("OUT_DIR")).join("edgepad.res");
    fs::write(&out, res)?;
    println!("cargo:rustc-link-arg-bins={}", out.display());
    Ok(())
}

fn pad(bytes: &mut Vec<u8>) {
    bytes.resize(bytes.len().next_multiple_of(4), 0);
}

/// One entry of the resource file: its type, its number and its data.
fn resource(res: &mut Vec<u8>, kind: u16, id: u16, data: &[u8]) {
    res.extend_from_slice(&(data.len() as u32).to_le_bytes());
    res.extend_from_slice(&32u32.to_le_bytes());
    for value in [0xFFFF, kind, 0xFFFF, id] {
        res.extend_from_slice(&u16::to_le_bytes(value));
    }
    // Data version, memory flags, language (US English), version and characteristics.
    let flags: u16 = if kind == 0 { 0 } else { 0x1030 };
    let language: u16 = if kind == 0 { 0 } else { 0x0409 };
    res.extend_from_slice(&0u32.to_le_bytes());
    res.extend_from_slice(&flags.to_le_bytes());
    res.extend_from_slice(&language.to_le_bytes());
    res.extend_from_slice(&[0; 8]);
    res.extend_from_slice(data);
    pad(res);
}

/// Each picture of the .ico as an icon (3), and the group (14) that names them.
fn icons(res: &mut Vec<u8>, ico: &[u8]) -> Option<()> {
    let count = u16::from_le_bytes(ico.get(4..6)?.try_into().ok()?);
    let mut group = ico.get(..6)?.to_vec();
    for id in 1..=count {
        let at = 6 + 16 * usize::from(id - 1);
        let entry = ico.get(at..at + 16)?;
        let length = u32::from_le_bytes(entry.get(8..12)?.try_into().ok()?) as usize;
        let from = u32::from_le_bytes(entry.get(12..16)?.try_into().ok()?) as usize;
        resource(res, 3, id, ico.get(from..from + length)?);
        // As in the file, with the picture's number where its place was.
        group.extend_from_slice(entry.get(..12)?);
        group.extend_from_slice(&id.to_le_bytes());
    }
    resource(res, 14, 1, &group);
    Some(())
}

fn wide(text: &str) -> Vec<u8> {
    text.encode_utf16()
        .chain([0])
        .flat_map(u16::to_le_bytes)
        .collect()
}

/// One block of version information. `length` is the value's, in the unit its kind counts in.
fn block(key: &str, text: bool, length: usize, value: &[u8], children: &[Vec<u8>]) -> Vec<u8> {
    let mut out = vec![0, 0];
    out.extend_from_slice(&(length as u16).to_le_bytes());
    out.extend_from_slice(&u16::from(text).to_le_bytes());
    out.extend_from_slice(&wide(key));
    pad(&mut out);
    out.extend_from_slice(value);
    for child in children {
        pad(&mut out);
        out.extend_from_slice(child);
    }
    let size = (out.len() as u16).to_le_bytes();
    out[..2].copy_from_slice(&size);
    out
}

fn about(version: &str) -> Vec<u8> {
    let mut parts = version
        .split(['.', '-', '+'])
        .map(|part| part.parse::<u16>().unwrap_or(0));
    let mut next = || u32::from(parts.next().unwrap_or(0));
    let high = (next() << 16) | next();
    let low = (next() << 16) | next();
    // The fixed part: signature, format, file and product version, flags, system (NT, Windows) and
    // type (an application).
    let fixed: Vec<u8> = [
        0xFEEF_04BD,
        0x0001_0000,
        high,
        low,
        high,
        low,
        0x3F,
        0,
        0x0004_0004,
        1,
        0,
        0,
        0,
    ]
    .into_iter()
    .flat_map(u32::to_le_bytes)
    .collect();
    let strings: Vec<Vec<u8>> = [
        ("FileDescription", "Edgepad"),
        ("FileVersion", version),
        ("ProductName", "Edgepad"),
        ("ProductVersion", version),
    ]
    .into_iter()
    .map(|(key, value)| {
        let value = wide(value);
        block(key, true, value.len() / 2, &value, &[])
    })
    .collect();
    let table = block("040904b0", true, 0, &[], &strings);
    let translation = [0x09, 0x04, 0xB0, 0x04];
    block(
        "VS_VERSION_INFO",
        false,
        fixed.len(),
        &fixed,
        &[
            block("StringFileInfo", true, 0, &[], &[table]),
            block(
                "VarFileInfo",
                true,
                0,
                &[],
                &[block("Translation", false, 4, &translation, &[])],
            ),
        ],
    )
}
