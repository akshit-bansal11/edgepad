//! What the exe carries besides its code: the icon, the version information and the manifest that asks
//! for the current common controls. The tray menu's crate imports from them when it is built with that
//! feature, and without the manifest Windows will not start the exe at all. The icon and the version go in
//! a resource file written here, which the linker takes as it is.

use std::error::Error;
use std::path::PathBuf;
use std::{env, fs};

const ICON: &str = "../../windows/src/Edgepad/edgepad.ico";

const RT_ICON: u16 = 3;
const RT_GROUP_ICON: u16 = 14;
const RT_VERSION: u16 = 16;
/// The id Windows gives an application's own icon.
const APP_ICON: u16 = 32512;

fn main() -> Result<(), Box<dyn Error>> {
    println!("cargo:rerun-if-changed=build.rs");
    println!("cargo:rerun-if-changed={ICON}");
    println!("cargo:rerun-if-env-changed=EDGEPAD_VERSION");
    if env::var("CARGO_CFG_TARGET_ENV").as_deref() != Ok("msvc") {
        return Ok(());
    }
    let controls = "type='win32' name='Microsoft.Windows.Common-Controls' version='6.0.0.0' \
                    processorArchitecture='*' publicKeyToken='6595b64144ccf1df' language='*'";
    println!("cargo:rustc-link-arg-bins=/MANIFEST:EMBED");
    println!("cargo:rustc-link-arg-bins=/MANIFESTDEPENDENCY:{controls}");

    let version = match env::var("EDGEPAD_VERSION") {
        Ok(version) if !version.is_empty() => version,
        _ => env::var("CARGO_PKG_VERSION")?,
    };
    // An empty entry says the file holds 32-bit resources.
    let mut res = Vec::new();
    entry(&mut res, 0, 0, 0, &[]);
    icons(&mut res, &fs::read(ICON)?).ok_or("edgepad.ico is cut short")?;
    entry(&mut res, RT_VERSION, 1, 0x0030, &version_info(&version));
    let path = PathBuf::from(env::var("OUT_DIR")?).join("edgepad.res");
    fs::write(&path, res)?;
    println!("cargo:rustc-link-arg-bins={}", path.display());
    Ok(())
}

fn pad(out: &mut Vec<u8>) {
    out.resize(out.len().next_multiple_of(4), 0);
}

/// One resource of a .res file, its type and name given as numbers.
fn entry(out: &mut Vec<u8>, kind: u16, name: u16, flags: u16, data: &[u8]) {
    let language: u16 = if kind == 0 { 0 } else { 0x0409 };
    out.extend((data.len() as u32).to_le_bytes());
    out.extend(32u32.to_le_bytes());
    for word in [0xFFFF, kind, 0xFFFF, name, 0, 0, flags, language, 0, 0, 0, 0] {
        out.extend(u16::to_le_bytes(word));
    }
    out.extend(data);
    pad(out);
}

/// Each picture of the .ico file as a resource, and the group that lists them.
fn icons(out: &mut Vec<u8>, ico: &[u8]) -> Option<()> {
    let count = u16::from_le_bytes(ico.get(4..6)?.try_into().ok()?);
    let mut group = ico.get(..6)?.to_vec();
    for id in 1..=count {
        let at = 6 + 16 * usize::from(id - 1);
        let line = ico.get(at..at + 16)?;
        let size = u32::from_le_bytes(line.get(8..12)?.try_into().ok()?) as usize;
        let from = u32::from_le_bytes(line.get(12..16)?.try_into().ok()?) as usize;
        entry(out, RT_ICON, id, 0x1010, ico.get(from..from + size)?);
        group.extend(line.get(..12)?);
        group.extend(id.to_le_bytes());
    }
    entry(out, RT_GROUP_ICON, APP_ICON, 0x1030, &group);
    Some(())
}

fn utf16(text: &str) -> Vec<u8> {
    text.encode_utf16()
        .chain([0])
        .flat_map(u16::to_le_bytes)
        .collect()
}

/// One block of a version resource: its length, its value's length, whether that is text, its name, the
/// value and the blocks inside it.
fn block(key: &str, text: bool, value: &[u8], children: &[Vec<u8>]) -> Vec<u8> {
    let value_length = if text { value.len() / 2 } else { value.len() };
    let mut out = vec![0, 0];
    out.extend((value_length as u16).to_le_bytes());
    out.extend(u16::from(text).to_le_bytes());
    out.extend(utf16(key));
    pad(&mut out);
    out.extend(value);
    for child in children {
        pad(&mut out);
        out.extend(child);
    }
    let length = (out.len() as u16).to_le_bytes();
    out[..2].copy_from_slice(&length);
    out
}

fn version_info(version: &str) -> Vec<u8> {
    let mut parts = version
        .split(['.', '-', '+'])
        .map(|part| part.parse::<u16>().unwrap_or(0));
    let mut next = || u32::from(parts.next().unwrap_or(0));
    let high = (next() << 16) | next();
    let low = next() << 16;
    // VS_FIXEDFILEINFO: signature, layout, file and product version, flags, system, kind, date.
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
    .map(|(key, value)| block(key, true, &utf16(value), &[]))
    .collect();
    // English (United States), Unicode.
    let table = block("040904b0", true, &[], &strings);
    let language = block("Translation", false, &[0x09, 0x04, 0xB0, 0x04], &[]);
    block(
        "VS_VERSION_INFO",
        false,
        &fixed,
        &[
            block("StringFileInfo", true, &[], &[table]),
            block("VarFileInfo", true, &[], &[language]),
        ],
    )
}
