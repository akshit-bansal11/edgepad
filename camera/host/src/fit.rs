//! Fits a decoded picture into the camera's size: turned upright, in proportion, on black.
//! Mirrored only when Edgepad asks for it.

use edgepad_camera_common::nv12_len;

/// How far a picture is turned clockwise to stand upright.
///
/// The phone turns its picture upright itself before encoding (`CameraGl`), so Edgepad's app passes
/// `None`; an upright phone simply sends a tall picture.
#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub enum Turn {
    #[default]
    None,
    Quarter,
    Half,
    ThreeQuarters,
}

/// An NV12 picture, rows packed. Both sides are even.
pub struct Picture {
    pub width: u32,
    pub height: u32,
    pub data: Vec<u8>,
}

struct Plane<'a> {
    data: &'a [u8],
    width: usize,
    height: usize,
}

/// Where the picture lands inside the output, in pixels of one plane.
struct Area {
    left: usize,
    top: usize,
    width: usize,
    height: usize,
}

/// Copies one plane of `N`-byte pixels, turned and scaled (nearest neighbour), into `area`.
fn plane<const N: usize>(from: &Plane, turn: Turn, to: &mut [u8], to_width: usize, area: &Area) {
    let (w, h) = (from.width, from.height);
    let (turned_w, turned_h) = match turn {
        Turn::None | Turn::Half => (w, h),
        Turn::Quarter | Turn::ThreeQuarters => (h, w),
    };
    for y in 0..area.height {
        let ty = y * turned_h / area.height;
        let row = &mut to[((area.top + y) * to_width + area.left) * N..][..area.width * N];
        if turn == Turn::None && area.width == w {
            row.copy_from_slice(&from.data[ty * w * N..][..w * N]);
            continue;
        }
        for (x, out) in row.as_chunks_mut::<N>().0.iter_mut().enumerate() {
            let tx = x * turned_w / area.width;
            let (sx, sy) = match turn {
                Turn::None => (tx, ty),
                Turn::Quarter => (ty, h - 1 - tx),
                Turn::Half => (w - 1 - tx, h - 1 - ty),
                Turn::ThreeQuarters => (w - 1 - ty, tx),
            };
            out.copy_from_slice(&from.data[(sy * w + sx) * N..][..N]);
        }
    }
}

/// `picture` as a `width` by `height` NV12 frame, black where it does not reach.
pub fn fit(picture: &Picture, turn: Turn, width: u32, height: u32) -> Vec<u8> {
    let (sw, sh) = (picture.width as usize, picture.height as usize);
    let (dw, dh) = (width as usize, height as usize);
    let (tw, th) = match turn {
        Turn::None | Turn::Half => (sw, sh),
        Turn::Quarter | Turn::ThreeQuarters => (sh, sw),
    };
    // Limited by whichever side runs out first; even, because chroma is shared by 2x2 pixels.
    let (aw, ah) = if tw * dh >= th * dw {
        (dw, (th * dw / tw) & !1)
    } else {
        ((tw * dh / th) & !1, dh)
    };
    let (left, top) = (((dw - aw) / 2) & !1, ((dh - ah) / 2) & !1);

    let mut out = vec![128; nv12_len(width, height)];
    let (luma, chroma) = out.split_at_mut(dw * dh);
    luma.fill(16);
    let (from_luma, from_chroma) = picture.data.split_at(sw * sh);
    let from = Plane {
        data: from_luma,
        width: sw,
        height: sh,
    };
    let area = Area {
        left,
        top,
        width: aw,
        height: ah,
    };
    plane::<1>(&from, turn, luma, dw, &area);
    let from = Plane {
        data: from_chroma,
        width: sw / 2,
        height: sh / 2,
    };
    let area = Area {
        left: left / 2,
        top: top / 2,
        width: aw / 2,
        height: ah / 2,
    };
    plane::<2>(&from, turn, chroma, dw / 2, &area);
    out
}

/// Flips a `width` wide NV12 frame left to right, in place.
pub fn mirror(frame: &mut [u8], width: u32) {
    let width = width as usize;
    let (luma, chroma) = frame.split_at_mut(frame.len() / 3 * 2);
    for row in luma.chunks_exact_mut(width) {
        row.reverse();
    }
    // Chroma is in pairs, which keep their own order.
    for row in chroma.chunks_exact_mut(width) {
        row.as_chunks_mut::<2>().0.reverse();
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Grey with a bright top-left quarter, so that every turn and mirror looks different.
    fn marked(width: u32, height: u32) -> Picture {
        let (w, h) = (width as usize, height as usize);
        let mut data = vec![128; nv12_len(width, height)];
        for y in 0..h {
            for x in 0..w {
                data[y * w + x] = if x < w / 2 && y < h / 2 { 230 } else { 90 };
            }
        }
        Picture {
            width,
            height,
            data,
        }
    }

    /// Which quarter of the placed picture is bright: (right half, bottom half).
    fn bright_corner(out: &[u8], left: usize, top: usize, w: usize, h: usize) -> (bool, bool) {
        let mut found = Vec::new();
        for (right, bottom) in [(false, false), (true, false), (false, true), (true, true)] {
            let x = left + w / 4 + usize::from(right) * w / 2;
            let y = top + h / 4 + usize::from(bottom) * h / 2;
            if out[y * 1280 + x] > 200 {
                found.push((right, bottom));
            }
        }
        assert_eq!(found.len(), 1);
        found[0]
    }

    #[test]
    fn turns_are_clockwise_and_never_mirrored() {
        let picture = marked(1280, 720);
        for (turn, corner) in [(Turn::None, (false, false)), (Turn::Half, (true, true))] {
            let out = fit(&picture, turn, 1280, 720);
            assert_eq!(bright_corner(&out, 0, 0, 1280, 720), corner, "{turn:?}");
        }
        // Turned on its side it is 405 wide, rounded down to 404, in the middle.
        for (turn, corner) in [
            (Turn::Quarter, (true, false)),
            (Turn::ThreeQuarters, (false, true)),
        ] {
            let out = fit(&picture, turn, 1280, 720);
            assert_eq!(bright_corner(&out, 438, 0, 404, 720), corner, "{turn:?}");
            assert_eq!((out[437], out[438 + 404]), (16, 16), "bars {turn:?}");
        }
    }

    #[test]
    fn mirroring_swaps_left_and_right_and_keeps_each_colour_pair() {
        let mut frame = vec![1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 12, 13];
        mirror(&mut frame, 4);
        assert_eq!(frame, [4, 3, 2, 1, 8, 7, 6, 5, 12, 13, 10, 11]);
    }

    #[test]
    fn tall_and_narrow_pictures_get_black_bars() {
        let out = fit(&marked(720, 1280), Turn::None, 1280, 720);
        assert_eq!(out.len(), nv12_len(1280, 720));
        assert_eq!((out[437], out[842]), (16, 16));
        assert_eq!((out[438], out[841]), (230, 90));
        // 4:3 stands 960 wide between two bars of 160.
        let out = fit(&marked(640, 480), Turn::None, 1280, 720);
        assert_eq!(
            (out[159], out[160], out[1119], out[1120]),
            (16, 230, 90, 16)
        );
        assert!(out[1280 * 720..].iter().all(|&c| c == 128));
    }
}
