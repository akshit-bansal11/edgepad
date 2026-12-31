//! Builds the camera DLLs into the setup program. `EDGEPAD_CAMERA_DLL` (64-bit) and
//! `EDGEPAD_CAMERA_DLL32` (32-bit, for Windows 10) name them at build time; without them (lint, unit
//! tests) the program builds but refuses to install.

use std::{env, fs, path::PathBuf};

fn embed(variable: &str, name: &str) {
    println!("cargo:rerun-if-env-changed={variable}");
    let out = PathBuf::from(env::var_os("OUT_DIR").expect("cargo sets OUT_DIR")).join(name);
    let bytes = env::var_os(variable).map_or_else(Vec::new, |path| {
        println!("cargo:rerun-if-changed={}", PathBuf::from(&path).display());
        fs::read(path).expect("a camera DLL named for setup must be readable")
    });
    fs::write(out, bytes).expect("OUT_DIR is writable");
}

fn main() {
    embed("EDGEPAD_CAMERA_DLL", "camera.dll");
    embed("EDGEPAD_CAMERA_DLL32", "camera32.dll");
    println!("cargo:rustc-link-arg-bins=/MANIFEST:EMBED");
    println!(
        "cargo:rustc-link-arg-bins=/MANIFESTUAC:level='requireAdministrator' uiAccess='false'"
    );
}
