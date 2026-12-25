//! `edgepad-camera-test [seconds]`: shows a moving picture as a camera. Registers nothing.

use std::time::{Duration, Instant};

use edgepad_camera_host::{VirtualCamera, is_supported, test_picture};

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let seconds = std::env::args()
        .nth(1)
        .map_or(Ok(60), |s| s.parse::<u64>())?;
    if !is_supported() {
        return Err("this Windows has no virtual cameras (Windows 11 is needed)".into());
    }
    let camera = VirtualCamera::create("Edgepad Camera")?;
    camera.start()?;
    println!("Camera started for {seconds} s. Open the Camera app and pick Edgepad Camera.");
    let end = Instant::now() + Duration::from_secs(seconds);
    let mut frame = 0;
    while Instant::now() < end {
        camera.push_frame(&test_picture(1280, 720, frame), 1280, 720)?;
        frame = frame.wrapping_add(1);
        std::thread::sleep(Duration::from_millis(33));
    }
    camera.stop()?;
    Ok(())
}
