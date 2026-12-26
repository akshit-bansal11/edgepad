//! The pictures inside the shipped .ico files.

/// The smallest picture of the file that is at least `wanted` wide, or else the largest, as RGBA rows
/// from the top, with its width. Only the 32-bit bitmaps the shipped icons are made of.
pub fn rgba(file: &[u8], wanted: u32) -> Option<(Vec<u8>, u32)> {
    let number = |at: usize| {
        let bytes = file.get(at..at + 4)?;
        Some(u32::from_le_bytes(bytes.try_into().ok()?))
    };
    let count = usize::from(u16::from_le_bytes(file.get(4..6)?.try_into().ok()?));
    // A width of 0 stands for 256.
    let entries = (0..count).filter_map(|i| {
        let width = match file.get(6 + 16 * i)? {
            0 => 256,
            &w => u32::from(w),
        };
        Some((width, number(6 + 16 * i + 12)? as usize))
    });
    let (width, at) = entries.min_by_key(|&(width, _)| {
        let small = width < wanted;
        (small, if small { u32::MAX - width } else { width })
    })?;
    // A 40-byte header of 32 bits a pixel, then blue, green, red and alpha from the bottom row up.
    if number(at)? != 40 || file.get(at + 14..at + 16)? != [32, 0] {
        return None;
    }
    let side = width as usize;
    let pixels = file.get(at + 40..at + 40 + side * side * 4)?;
    let rgba = pixels
        .chunks_exact(side * 4)
        .rev()
        .flat_map(|row| row.as_chunks::<4>().0)
        .flat_map(|&[b, g, r, a]| [r, g, b, a])
        .collect();
    Some((rgba, width))
}
