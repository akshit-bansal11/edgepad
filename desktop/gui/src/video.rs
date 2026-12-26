//! The phone's pictures: decoded on a thread of their own with Windows' decoder, newest wins.

use std::sync::mpsc::Receiver;
use std::sync::{Arc, Mutex, PoisonError};
use std::thread;

use edgepad_core::VideoUnit;
use edgepad_h264::{looks_whole, Decoder, Picture};
use egui::ColorImage;
use windows::Win32::Media::MediaFoundation::{MFStartup, MFSTARTUP_FULL, MF_VERSION};
use windows::Win32::System::Com::{CoInitializeEx, COINIT_MULTITHREADED};

/// The newest picture of each stream that the window has not taken yet: the screen's, the camera's.
pub type Newest = Arc<Mutex<[Option<ColorImage>; 2]>>;

pub fn slot(stream: u8) -> usize {
    usize::from(stream == 3)
}

/// BT.709, limited range, which is what the phone encodes.
fn rgba(picture: &Picture) -> ColorImage {
    let (width, height) = (picture.width as usize, picture.height as usize);
    let (luma, chroma) = picture.data.split_at(width * height);
    let mut pixels = Vec::with_capacity(width * height * 4);
    for y in 0..height {
        let row = &chroma[y / 2 * width..][..width];
        for x in 0..width {
            let c = (i32::from(luma[y * width + x]) - 16) * 298;
            let u = i32::from(row[x & !1]) - 128;
            let v = i32::from(row[x | 1]) - 128;
            let part = |value: i32| ((c + value + 128) >> 8).clamp(0, 255) as u8;
            pixels.extend_from_slice(&[part(459 * v), part(-55 * u - 136 * v), part(541 * u), 255]);
        }
    }
    ColorImage::from_rgba_premultiplied([width, height], &pixels)
}

/// Decoder errors in a row before a stream is given up on.
const GIVE_UP: u8 = 3;

/// What the window has to do about a picture that cannot be shown.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Trouble {
    /// Windows has no decoder here: the engine is told that the window cannot show pictures.
    Unsupported,
    /// The stream can only go on from a new key frame.
    Keyframe(u8),
    /// The decoder failed again and again: the stream is left alone until it is tried again.
    Broken(u8),
}

/// Decodes until the sender is gone. `taken` says a unit is done with, `arrived` that a picture is new. A
/// unit with nothing in it is the window's own: that stream is to be tried again.
pub fn decode(
    units: Receiver<VideoUnit>,
    newest: Newest,
    taken: impl Fn(u8) + Send + 'static,
    arrived: impl Fn() + Send + 'static,
    trouble: impl Fn(Trouble) + Send + 'static,
) {
    thread::spawn(move || {
        // SAFETY: plain initialisation of this thread; repeats are counted.
        let started = unsafe {
            let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
            MFStartup(MF_VERSION, MFSTARTUP_FULL)
        };
        let mut decoders: [Option<Decoder>; 2] = [None, None];
        // A key frame is on its way.
        let mut asked = [false; 2];
        let mut errors = [0u8; 2];
        let mut unsupported = false;
        for unit in units {
            let at = slot(unit.stream);
            if unit.payload.is_empty() {
                errors[at] = 0;
                asked[at] = false;
                continue;
            }
            if started.is_err() {
                if !unsupported {
                    unsupported = true;
                    trouble(Trouble::Unsupported);
                }
                taken(unit.stream);
                continue;
            }
            // Stream, flags and time come before the H.264.
            let data = unit.payload.get(10..).filter(|d| looks_whole(d));
            if let Some(data) = data.filter(|_| errors[at] < GIVE_UP) {
                let key = unit.payload[1] & 1 == 1;
                if key {
                    asked[at] = false;
                }
                if decoders[at].is_none() && key {
                    decoders[at] = Decoder::new(true).or_else(|_| Decoder::new(false)).ok();
                    if decoders[at].is_none() && !unsupported {
                        unsupported = true;
                        trouble(Trouble::Unsupported);
                    }
                } else if decoders[at].is_none() && !asked[at] {
                    asked[at] = true;
                    trouble(Trouble::Keyframe(unit.stream));
                }
                if let Some(decoder) = &mut decoders[at] {
                    match decoder.decode(data, 0) {
                        Ok(Some(picture)) => {
                            errors[at] = 0;
                            let image = rgba(&picture);
                            newest.lock().unwrap_or_else(PoisonError::into_inner)[at] = Some(image);
                            arrived();
                        }
                        Ok(None) => {}
                        Err(_) => {
                            decoders[at] = None;
                            errors[at] += 1;
                            if errors[at] < GIVE_UP {
                                asked[at] = true;
                                trouble(Trouble::Keyframe(unit.stream));
                            } else {
                                trouble(Trouble::Broken(unit.stream));
                            }
                        }
                    }
                }
            }
            taken(unit.stream);
        }
    });
}
