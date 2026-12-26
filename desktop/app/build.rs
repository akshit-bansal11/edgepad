fn main() {
    // Naming the commands turns each into a permission, so the capability file is the whole list.
    let manifest = tauri_build::AppManifest::new().commands(&[
        "connect",
        "dispatch",
        "remember_page",
        "set_unsaved",
        "video_taken",
        "full_screen",
        "save_photo",
        "record_start",
        "record_write",
        "record_end",
        "show_capture",
        "webcam_setup",
    ]);
    let attributes = tauri_build::Attributes::new().app_manifest(manifest);
    if let Err(error) = tauri_build::try_build(attributes) {
        panic!("tauri build: {error}");
    }
}
