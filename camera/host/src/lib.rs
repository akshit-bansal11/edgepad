//! What Edgepad uses to be a camera: create, start, push frames, stop.

mod app;
mod decode;
mod feed;
mod fit;
mod player;
mod serve;
mod vcam;

pub use app::{Order, SetupResult, Size, Status, Webcam, run_setup, status};
pub use feed::Feed;
pub use fit::Turn;
pub use player::Need;
pub use serve::serve;
pub use vcam::{VirtualCamera, is_supported};

use edgepad_camera_common::nv12_len;

/// A moving test picture: a light field with a dark bar that crosses it every two seconds.
pub fn test_picture(width: u32, height: u32, frame: u32) -> Vec<u8> {
    let (w, h) = (width as usize, height as usize);
    let mut data = vec![128; nv12_len(width, height)];
    let bar = w / 10;
    let left = (frame as usize % 60) * (w - bar) / 60;
    for row in data[..w * h].chunks_exact_mut(w) {
        row.fill(180);
        row[left..left + bar].fill(32);
    }
    data
}

#[cfg(test)]
#[path = "../tests/support/encoder.rs"]
mod encoder;
#[cfg(test)]
mod pipeline_tests;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_test_picture_moves() {
        let (a, b) = (test_picture(1280, 720, 0), test_picture(1280, 720, 1));
        assert_eq!(a.len(), nv12_len(1280, 720));
        assert_ne!(a, b);
        assert_eq!(a, test_picture(1280, 720, 60));
    }
}
