//! "Edgepad Camera" for as long as Edgepad runs it; see `serve.rs`.

fn main() -> std::process::ExitCode {
    edgepad_camera_host::serve()
}
