fn main() {
    // Naming the commands turns each into a permission, so the capability file is the whole list.
    let manifest =
        tauri_build::AppManifest::new().commands(&["connect", "dispatch", "remember_page"]);
    let attributes = tauri_build::Attributes::new().app_manifest(manifest);
    if let Err(error) = tauri_build::try_build(attributes) {
        panic!("tauri build: {error}");
    }
}
