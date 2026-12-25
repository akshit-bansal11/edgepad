//! Builds the media source DLL into the setup program. `EDGEPAD_CAMERA_DLL` names it at build time;
//! without it (lint, unit tests) the program builds but refuses to install.

use std::{env, fs, path::PathBuf};

fn main() {
    println!("cargo:rerun-if-env-changed=EDGEPAD_CAMERA_DLL");
    let out = PathBuf::from(env::var_os("OUT_DIR").expect("cargo sets OUT_DIR")).join("camera.dll");
    let bytes = env::var_os("EDGEPAD_CAMERA_DLL").map_or_else(Vec::new, |path| {
        println!("cargo:rerun-if-changed={}", PathBuf::from(&path).display());
        fs::read(path).expect("EDGEPAD_CAMERA_DLL must be readable")
    });
    fs::write(out, bytes).expect("OUT_DIR is writable");
    println!("cargo:rustc-link-arg-bins=/MANIFEST:EMBED");
    println!(
        "cargo:rustc-link-arg-bins=/MANIFESTUAC:level='requireAdministrator' uiAccess='false'"
    );
}
