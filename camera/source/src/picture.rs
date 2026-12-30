//! Pictures: the NV12 one that arrives, the frame shown when none does, and writing either into a sample.

use edgepad_camera_common::nv12_len;
use windows::Win32::Foundation::E_UNEXPECTED;
use windows::Win32::Media::MediaFoundation::*;
use windows::core::{Interface, Result};

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Pixels {
    Nv12,
    /// Only the DirectShow filter offers it.
    Yuy2,
    Bgra,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub struct Format {
    pub pixels: Pixels,
    pub width: u32,
    pub height: u32,
}

/// An NV12 picture whose data length always matches its size.
pub struct Picture {
    width: usize,
    height: usize,
    data: Vec<u8>,
}

impl Picture {
    pub fn new(width: u32, height: u32, data: Vec<u8>) -> Option<Self> {
        (width >= 2 && height >= 2 && data.len() == nv12_len(width, height)).then_some(Self {
            width: width as usize,
            height: height as usize,
            data,
        })
    }

    /// Row `y` of the luma plane, and row `y / 2` of the interleaved chroma plane.
    fn rows(&self, y: usize) -> (&[u8], &[u8]) {
        let luma = &self.data[y * self.width..][..self.width];
        let chroma = &self.data[(self.height + y / 2) * self.width..][..self.width];
        (luma, chroma)
    }
}

/// BT.709, limited range.
fn yuv([r, g, b]: [u8; 3]) -> [u8; 3] {
    let (r, g, b) = (i32::from(r), i32::from(g), i32::from(b));
    [
        ((47 * r + 157 * g + 16 * b + 128) >> 8) + 16,
        ((-26 * r - 87 * g + 112 * b + 128) >> 8) + 128,
        ((112 * r - 102 * g - 10 * b + 128) >> 8) + 128,
    ]
    .map(|v| v.clamp(0, 255) as u8)
}

fn bgra(y: u8, u: u8, v: u8) -> [u8; 4] {
    let (c, d, e) = (i32::from(y) - 16, i32::from(u) - 128, i32::from(v) - 128);
    let clamp = |x: i32| ((x + 128) >> 8).clamp(0, 255) as u8;
    [
        clamp(298 * c + 541 * d),
        clamp(298 * c - 55 * d - 136 * e),
        clamp(298 * c + 459 * e),
        255,
    ]
}

const BACKGROUND: [u8; 3] = [0x1B, 0x1C, 0x20];
const BLUE: [u8; 3] = [0x4D, 0xA3, 0xFF];
const WHITE: [u8; 3] = [0xF2, 0xF3, 0xF5];

/// The mark's strokes, in the 1024 box of assets/edgepad-dark.svg.
const LINES: [([f32; 2], [f32; 2], [u8; 3]); 5] = [
    ([457.8, 881.8], [225.8, 881.8], WHITE),
    ([490.1, 719.5], [275.7, 630.8], WHITE),
    ([582.0, 582.0], [372.7, 372.7], BLUE),
    ([719.5, 490.1], [630.8, 275.7], WHITE),
    ([881.8, 457.8], [881.8, 225.8], WHITE),
];
const HALF_STROKE: f32 = 44.0;

fn mark_at(x: f32, y: f32) -> Option<[u8; 3]> {
    // The quarter circle of radius 288 around the pivot, with its round ends.
    let (dx, dy) = (x - 881.8, y - 881.8);
    let arc = if dx <= 0.0 && dy <= 0.0 {
        (dx.hypot(dy) - 288.0).abs()
    } else {
        (x - 593.8)
            .hypot(y - 881.8)
            .min((x - 881.8).hypot(y - 593.8))
    };
    if arc <= HALF_STROKE {
        return Some(BLUE);
    }
    LINES.iter().find_map(|&([ax, ay], [bx, by], colour)| {
        let (vx, vy) = (bx - ax, by - ay);
        let t = (((x - ax) * vx + (y - ay) * vy) / (vx * vx + vy * vy)).clamp(0.0, 1.0);
        ((x - ax - t * vx).hypot(y - ay - t * vy) <= HALF_STROKE).then_some(colour)
    })
}

/// The calm dark frame with the Edgepad mark, shown whenever there is no fresh picture.
pub fn idle(width: u32, height: u32) -> Picture {
    let (w, h) = (width as usize, height as usize);
    let side = h as f32 * 0.4;
    let (left, top) = ((w as f32 - side) / 2.0, (h as f32 - side) / 2.0);
    let scale = 1024.0 / side;
    // The strokes span 182..926 of the box, so their middle is at 554.
    let shift = 554.0 - 512.0;
    let at = |x: usize, y: usize| {
        let (mx, my) = (
            (x as f32 - left) * scale + shift,
            (y as f32 - top) * scale + shift,
        );
        yuv(mark_at(mx, my).unwrap_or(BACKGROUND))
    };
    let mut data = vec![0; nv12_len(width, height)];
    let (luma, chroma) = data.split_at_mut(w * h);
    for (y, row) in luma.chunks_exact_mut(w).enumerate() {
        for (x, out) in row.iter_mut().enumerate() {
            *out = at(x, y)[0];
        }
    }
    for (y, row) in chroma.chunks_exact_mut(w).enumerate() {
        for (x, out) in row.as_chunks_mut::<2>().0.iter_mut().enumerate() {
            let [_, u, v] = at(x * 2, y * 2);
            out.copy_from_slice(&[u, v]);
        }
    }
    Picture {
        width: w,
        height: h,
        data,
    }
}

/// Writes `picture`, scaled to the format, into memory of `pitch` bytes a row. `pitch` is negative
/// for a bottom-up image, and then `top` is the last row in memory.
///
/// # Safety
/// `top + y * pitch` must be writable for a whole row, for every row of the format.
unsafe fn paint(picture: &Picture, format: Format, top: *mut u8, pitch: isize) {
    let (w, h) = (format.width as usize, format.height as usize);
    // SAFETY: the caller's promise; `y` stays below the format's row count.
    let row = |y: usize, len: usize| unsafe {
        std::slice::from_raw_parts_mut(top.offset(y as isize * pitch), len)
    };
    // ponytail: nearest neighbour; both sizes are 16:9, so a filter is only about sharpness.
    let source_x = |x: usize| x * picture.width / w;
    for y in 0..h {
        let (luma, chroma) = picture.rows(y * picture.height / h);
        match format.pixels {
            Pixels::Nv12 => {
                let out = row(y, w);
                if w == picture.width {
                    out.copy_from_slice(luma);
                } else {
                    for (x, out) in out.iter_mut().enumerate() {
                        *out = luma[source_x(x)];
                    }
                }
                if y % 2 == 0 {
                    let out = row(h + y / 2, w);
                    if w == picture.width {
                        out.copy_from_slice(chroma);
                    } else {
                        for (x, out) in out.as_chunks_mut::<2>().0.iter_mut().enumerate() {
                            let from = source_x(x * 2) & !1;
                            out.copy_from_slice(&chroma[from..from + 2]);
                        }
                    }
                }
            }
            Pixels::Yuy2 => {
                let out = row(y, w * 2);
                for (x, out) in out.as_chunks_mut::<4>().0.iter_mut().enumerate() {
                    let (left, right) = (source_x(x * 2), source_x(x * 2 + 1));
                    let pair = left & !1;
                    out.copy_from_slice(&[luma[left], chroma[pair], luma[right], chroma[pair + 1]]);
                }
            }
            Pixels::Bgra => {
                for (x, out) in row(y, w * 4).as_chunks_mut::<4>().0.iter_mut().enumerate() {
                    let from = source_x(x);
                    let pair = from & !1;
                    out.copy_from_slice(&bgra(luma[from], chroma[pair], chroma[pair + 1]));
                }
            }
        }
    }
}

/// Bytes a row and rows, as laid out in memory.
fn layout(format: Format) -> (usize, usize) {
    let (w, h) = (format.width as usize, format.height as usize);
    match format.pixels {
        Pixels::Nv12 => (w, h * 3 / 2),
        Pixels::Yuy2 => (w * 2, h),
        Pixels::Bgra => (w * 4, h),
    }
}

/// How many bytes one picture of the format takes, top row first and without padding.
pub fn len(format: Format) -> usize {
    let (row, rows) = layout(format);
    row * rows
}

/// Paints `picture` into `out`, which must be exactly [`len`] bytes.
pub fn render(picture: &Picture, format: Format, out: &mut [u8]) -> bool {
    let (row, _) = layout(format);
    if out.len() != len(format) {
        return false;
    }
    // SAFETY: `out` holds every row, one after the other.
    unsafe { paint(picture, format, out.as_mut_ptr(), row as isize) };
    true
}

pub fn write(sample: &IMFSample, format: Format, picture: &Picture) -> Result<()> {
    let (row, rows) = layout(format);
    // SAFETY: the buffer stays locked while painted, and each path checks the room before painting.
    unsafe {
        let buffer = sample.GetBufferByIndex(0)?;
        if let Ok(flat) = buffer.cast::<IMF2DBuffer2>() {
            let (mut top, mut pitch, mut start, mut len) =
                (std::ptr::null_mut(), 0, std::ptr::null_mut(), 0);
            flat.Lock2DSize(
                MF2DBuffer_LockFlags_Write,
                &mut top,
                &mut pitch,
                &mut start,
                &mut len,
            )?;
            let fits = pitch.unsigned_abs() as usize >= row
                && pitch.unsigned_abs() as usize * rows <= len as usize;
            if fits {
                paint(picture, format, top, pitch as isize);
            }
            flat.Unlock2D()?;
            if !fits {
                return Err(E_UNEXPECTED.into());
            }
        } else {
            let (mut data, mut capacity) = (std::ptr::null_mut(), 0);
            buffer.Lock(&mut data, Some(&mut capacity), None)?;
            let fits = row * rows <= capacity as usize;
            if fits {
                paint(picture, format, data, row as isize);
            }
            buffer.Unlock()?;
            if !fits {
                return Err(E_UNEXPECTED.into());
            }
        }
        buffer.SetCurrentLength((row * rows) as u32)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn painted(picture: &Picture, format: Format) -> Vec<u8> {
        let (row, rows) = layout(format);
        let mut out = vec![0; row * rows];
        // SAFETY: `out` is exactly `rows` rows of `row` bytes.
        unsafe { paint(picture, format, out.as_mut_ptr(), row as isize) };
        out
    }

    #[test]
    fn a_picture_must_match_its_size() {
        assert!(Picture::new(1280, 720, vec![0; nv12_len(1280, 720)]).is_some());
        assert!(Picture::new(1280, 720, vec![0; 10]).is_none());
        assert!(Picture::new(0, 0, Vec::new()).is_none());
    }

    #[test]
    fn colour_maths_round_trips() {
        for colour in [BACKGROUND, BLUE, WHITE, [0, 0, 0], [255, 255, 255]] {
            let [y, u, v] = yuv(colour);
            let [b, g, r, a] = bgra(y, u, v);
            assert_eq!(a, 255);
            for (got, want) in [r, g, b].into_iter().zip(colour) {
                assert!(got.abs_diff(want) <= 3, "{colour:?} gave {:?}", [r, g, b]);
            }
        }
    }

    #[test]
    fn the_idle_frame_is_dark_with_a_mark_in_the_middle() {
        let picture = idle(1280, 720);
        let background = yuv(BACKGROUND)[0];
        assert_eq!(picture.data[0], background);
        let lit = picture.data[..1280 * 720]
            .iter()
            .filter(|&&y| y > background + 40)
            .count();
        assert!(lit > 1000 && lit < 1280 * 720 / 20, "{lit} lit pixels");
    }

    #[test]
    fn yuy2_holds_the_same_luma_and_chroma() {
        let (w, h) = (1280usize, 720usize);
        let mut data = vec![90; nv12_len(1280, 720)];
        data[w * h..].fill(200);
        data[0] = 17;
        let picture = Picture::new(1280, 720, data).unwrap();
        let format = Format {
            pixels: Pixels::Yuy2,
            width: 1920,
            height: 1080,
        };
        let mut out = vec![0; len(format)];
        assert!(render(&picture, format, &mut out));
        assert_eq!(out.len(), 1920 * 1080 * 2);
        assert_eq!(out[..4], [17, 200, 17, 200]);
        assert_eq!(out[out.len() - 4..], [90, 200, 90, 200]);
        assert!(!render(&picture, format, &mut out[1..]));
    }

    #[test]
    fn scaling_and_bottom_up_keep_every_pixel_in_place() {
        let (w, h) = (1280usize, 720usize);
        let mut data = vec![16; nv12_len(1280, 720)];
        data[..w * h / 2].fill(235);
        data[w * h..].fill(128);
        let picture = Picture::new(1280, 720, data).unwrap();

        let big = painted(
            &picture,
            Format {
                pixels: Pixels::Nv12,
                width: 1920,
                height: 1080,
            },
        );
        assert_eq!(big[0], 235);
        assert_eq!(big[1920 * 1079], 16);
        assert_eq!(big[1920 * 1080], 128);

        let format = Format {
            pixels: Pixels::Bgra,
            width: 1280,
            height: 720,
        };
        let mut flipped = vec![0; w * h * 4];
        // SAFETY: the top row is the last in memory and the pitch walks backwards through it.
        unsafe {
            paint(
                &picture,
                format,
                flipped.as_mut_ptr().add(w * 4 * (h - 1)),
                -(w as isize * 4),
            )
        };
        assert_eq!(flipped[..4], [0, 0, 0, 255]);
        assert_eq!(flipped[w * 4 * (h - 1)..][..4], [255, 255, 255, 255]);
    }
}
