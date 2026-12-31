//! `edgepad-camera-test [seconds]`: shows a moving picture as a camera. Registers nothing. On Windows
//! 10 it feeds the installed DirectShow filter.

use std::time::{Duration, Instant};

use edgepad_camera_common::has_virtual_camera;
use edgepad_camera_host::{Feed, VirtualCamera, test_picture};

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let seconds = std::env::args()
        .nth(1)
        .map_or(Ok(60), |s| s.parse::<u64>())?;
    let (camera, feed) = if has_virtual_camera() {
        let camera = VirtualCamera::create("Edgepad Camera")?;
        camera.start()?;
        (Some(camera), None)
    } else {
        (None, Some(Feed::shared(|_| {})?))
    };
    println!("Camera started for {seconds} s. Open a camera app and pick Edgepad Camera.");
    let end = Instant::now() + Duration::from_secs(seconds);
    let mut frame = 0;
    while Instant::now() < end {
        let picture = test_picture(1280, 720, frame);
        if let Some(camera) = &camera {
            camera.push_frame(&picture, 1280, 720)?;
        }
        if let Some(feed) = &feed {
            feed.push_frame(&picture, 1280, 720)?;
        }
        frame = frame.wrapping_add(1);
        std::thread::sleep(Duration::from_millis(33));
    }
    if let Some(camera) = camera {
        camera.stop()?;
    }
    Ok(())
}
