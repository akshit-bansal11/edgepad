//! H.264 Annex B to NV12 with Windows' own decoder: on the graphics card where that works, in
//! software otherwise, one picture out for each unit in.

use std::mem::ManuallyDrop;

use windows::Win32::Foundation::{E_FAIL, E_INVALIDARG, HMODULE};
use windows::Win32::Graphics::Direct3D::D3D_DRIVER_TYPE_HARDWARE;
use windows::Win32::Graphics::Direct3D11::*;
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::{CLSCTX_INPROC_SERVER, CoCreateInstance};
use windows::core::{Error, Interface, Result};

/// An NV12 picture, rows packed. Both sides are even.
pub struct Picture {
    pub width: u32,
    pub height: u32,
    pub data: Vec<u8>,
}

/// The largest unit a media socket carries.
pub const MAX_UNIT: usize = 2 * 1024 * 1024;
/// 1920x1080 either way up, as the decoder rounds it.
const MAX_PIXELS: usize = 1920 * 1088;
/// An access unit delimiter. After a unit it tells the decoder the picture is complete, so that it
/// does not wait for the next one to find out.
const DELIMITER: [u8; 6] = [0, 0, 0, 1, 9, 0xf0];

/// Cheap checks that a unit is Annex B at all: it starts with a start code and no header in it has
/// the bit that must be zero. What passes may still be damaged inside; the decoder judges that.
pub fn looks_whole(unit: &[u8]) -> bool {
    if unit.len() > MAX_UNIT || !(unit.starts_with(&[0, 0, 1]) || unit.starts_with(&[0, 0, 0, 1])) {
        return false;
    }
    let mut headers = unit
        .windows(3)
        .enumerate()
        .filter(|(_, w)| *w == [0, 0, 1])
        .map(|(at, _)| unit.get(at + 3));
    headers.all(|header| header.is_some_and(|h| h & 0x80 == 0))
}

/// The sequence parameters in a unit, if it carries any: size and profile. A decoder is made anew
/// when they change, as Windows' one does not always show the first picture of a new size.
pub fn parameters(unit: &[u8]) -> Option<&[u8]> {
    let start = |from: usize| {
        unit[from..]
            .windows(3)
            .position(|w| w == [0, 0, 1])
            .map(|at| from + at)
    };
    let mut at = start(0)?;
    loop {
        let next = start(at + 3);
        if unit.get(at + 3).is_some_and(|h| h & 0x1f == 7) {
            return Some(&unit[at + 3..next.unwrap_or(unit.len())]);
        }
        at = next?;
    }
}

fn graphics_manager() -> Result<IMFDXGIDeviceManager> {
    // SAFETY: plain construction; every out pointer is ours.
    unsafe {
        let mut device = None;
        D3D11CreateDevice(
            None,
            D3D_DRIVER_TYPE_HARDWARE,
            HMODULE::default(),
            D3D11_CREATE_DEVICE_VIDEO_SUPPORT | D3D11_CREATE_DEVICE_BGRA_SUPPORT,
            None,
            D3D11_SDK_VERSION,
            Some(&mut device),
            None,
            None,
        )?;
        let device = device.ok_or_else(|| Error::from_hresult(E_FAIL))?;
        let _ = device
            .cast::<ID3D11Multithread>()?
            .SetMultithreadProtected(true);
        let (mut token, mut manager) = (0, None);
        MFCreateDXGIDeviceManager(&mut token, &mut manager)?;
        let manager = manager.ok_or_else(|| Error::from_hresult(E_FAIL))?;
        manager.ResetDevice(&device, token)?;
        Ok(manager)
    }
}

/// What the decoder writes, and which part of it is picture.
#[derive(Clone, Copy, Default)]
struct Layout {
    /// The visible size.
    width: usize,
    height: usize,
    /// Rows in memory before the chroma plane, and the pitch when the buffer does not say.
    rows: usize,
    stride: usize,
}

pub struct Decoder {
    transform: IMFTransform,
    layout: Layout,
    hardware: bool,
    /// Keeps the graphics device alive as long as the decoder uses it.
    _manager: Option<IMFDXGIDeviceManager>,
}

impl Decoder {
    /// COM and Media Foundation must be started on this thread.
    pub fn new(try_hardware: bool) -> Result<Self> {
        // SAFETY: the system's own decoder, set up with plain values.
        unsafe {
            let transform: IMFTransform =
                CoCreateInstance(&CMSH264DecoderMFT, None, CLSCTX_INPROC_SERVER)?;
            let attributes = transform.GetAttributes()?;
            attributes.SetUINT32(&MF_LOW_LATENCY, 1)?;
            let manager = try_hardware.then(graphics_manager).and_then(Result::ok);
            let hardware = manager.as_ref().is_some_and(|manager| {
                transform
                    .ProcessMessage(MFT_MESSAGE_SET_D3D_MANAGER, manager.as_raw() as usize)
                    .is_ok()
            });
            let input = MFCreateMediaType()?;
            input.SetGUID(&MF_MT_MAJOR_TYPE, &MFMediaType_Video)?;
            input.SetGUID(&MF_MT_SUBTYPE, &MFVideoFormat_H264)?;
            transform.SetInputType(0, &input, 0)?;
            let mut decoder = Self {
                transform,
                layout: Layout::default(),
                hardware,
                _manager: manager,
            };
            decoder.choose_output()?;
            decoder
                .transform
                .ProcessMessage(MFT_MESSAGE_NOTIFY_BEGIN_STREAMING, 0)?;
            Ok(decoder)
        }
    }

    pub fn hardware(&self) -> bool {
        self.hardware
    }

    /// Takes NV12 and reads the size it came with. Also after the stream changes size.
    fn choose_output(&mut self) -> Result<()> {
        // SAFETY: live transform and types.
        unsafe {
            for index in 0.. {
                let kind = self.transform.GetOutputAvailableType(0, index)?;
                if kind.GetGUID(&MF_MT_SUBTYPE)? != MFVideoFormat_NV12 {
                    continue;
                }
                self.transform.SetOutputType(0, &kind, 0)?;
                let size = kind.GetUINT64(&MF_MT_FRAME_SIZE)?;
                let (width, rows) = ((size >> 32) as usize, (size & 0xffff_ffff) as usize);
                if width.saturating_mul(rows) > MAX_PIXELS {
                    return Err(Error::from_hresult(E_INVALIDARG));
                }
                let stride = kind
                    .GetUINT32(&MF_MT_DEFAULT_STRIDE)
                    .map_or(width, |s| s as usize);
                // The rows are rounded up to 16; the aperture says how many are picture.
                let mut area = [0u8; 16];
                let shown = kind
                    .GetBlob(&MF_MT_MINIMUM_DISPLAY_APERTURE, &mut area, None)
                    .ok()
                    .map(|()| {
                        let at = |i: usize| {
                            u32::from_le_bytes([area[i], area[i + 1], area[i + 2], area[i + 3]])
                                as usize
                        };
                        (at(8), at(12))
                    });
                let (w, h) = shown.unwrap_or((width, rows));
                self.layout = Layout {
                    width: w.min(width) & !1,
                    height: h.min(rows) & !1,
                    rows,
                    stride,
                };
                return Ok(());
            }
            Ok(())
        }
    }

    /// Decodes one unit. `None` while the decoder has nothing to show yet.
    pub fn decode(&mut self, unit: &[u8], time_us: u64) -> Result<Option<Picture>> {
        let len = u32::try_from(unit.len() + DELIMITER.len())
            .map_err(|_| Error::from_hresult(E_INVALIDARG))?;
        // SAFETY: the buffer is at least `len` long while locked.
        unsafe {
            let buffer = MFCreateMemoryBuffer(len)?;
            let mut data = std::ptr::null_mut();
            buffer.Lock(&mut data, None, None)?;
            std::ptr::copy_nonoverlapping(unit.as_ptr(), data, unit.len());
            std::ptr::copy_nonoverlapping(
                DELIMITER.as_ptr(),
                data.add(unit.len()),
                DELIMITER.len(),
            );
            buffer.Unlock()?;
            buffer.SetCurrentLength(len)?;
            let sample = MFCreateSample()?;
            sample.AddBuffer(&buffer)?;
            sample.SetSampleTime(i64::try_from(time_us).unwrap_or(0).saturating_mul(10))?;
            self.transform.ProcessInput(0, &sample, 0)?;
        }
        // Everything it has is taken, so that nothing waits inside; only the newest is wanted.
        let mut newest = None;
        while let Some(picture) = self.output()? {
            newest = Some(picture);
        }
        Ok(newest)
    }

    fn output(&mut self) -> Result<Option<Picture>> {
        loop {
            // SAFETY: the data buffer's two references are taken back and released below.
            unsafe {
                let info = self.transform.GetOutputStreamInfo(0)?;
                let ours = if info.dwFlags & MFT_OUTPUT_STREAM_PROVIDES_SAMPLES.0 as u32 == 0 {
                    let sample = MFCreateSample()?;
                    sample.AddBuffer(&MFCreateMemoryBuffer(info.cbSize)?)?;
                    Some(sample)
                } else {
                    None
                };
                let mut out = [MFT_OUTPUT_DATA_BUFFER {
                    dwStreamID: 0,
                    pSample: ManuallyDrop::new(ours),
                    dwStatus: 0,
                    pEvents: ManuallyDrop::new(None),
                }];
                let mut status = 0;
                let result = self.transform.ProcessOutput(0, &mut out, &mut status);
                let [data] = out;
                let sample = ManuallyDrop::into_inner(data.pSample);
                drop(ManuallyDrop::into_inner(data.pEvents));
                match result {
                    Ok(()) => {
                        let sample = sample.ok_or_else(|| Error::from_hresult(E_FAIL))?;
                        return self.read(&sample).map(Some);
                    }
                    Err(e) if e.code() == MF_E_TRANSFORM_NEED_MORE_INPUT => return Ok(None),
                    Err(e) if e.code() == MF_E_TRANSFORM_STREAM_CHANGE => self.choose_output()?,
                    Err(e) => return Err(e),
                }
            }
        }
    }

    fn read(&self, sample: &IMFSample) -> Result<Picture> {
        let Layout {
            width,
            height,
            rows,
            stride,
        } = self.layout;
        // SAFETY: the buffer is read only while locked, and its length is checked first.
        unsafe {
            let buffer = sample.GetBufferByIndex(0)?;
            let copy = |top: *const u8, pitch: usize| {
                let mut data = Vec::with_capacity(width * height * 3 / 2);
                for y in 0..height {
                    data.extend_from_slice(std::slice::from_raw_parts(top.add(y * pitch), width));
                }
                for y in 0..height / 2 {
                    let at = (rows + y) * pitch;
                    data.extend_from_slice(std::slice::from_raw_parts(top.add(at), width));
                }
                data
            };
            let data = if let Ok(flat) = buffer.cast::<IMF2DBuffer>() {
                let (mut top, mut pitch) = (std::ptr::null_mut(), 0);
                flat.Lock2D(&mut top, &mut pitch)?;
                let pitch = usize::try_from(pitch).ok().filter(|&p| p >= width);
                let data = pitch.map(|pitch| copy(top, pitch));
                flat.Unlock2D()?;
                data
            } else {
                let (mut top, mut len) = (std::ptr::null_mut(), 0);
                buffer.Lock(&mut top, None, Some(&mut len))?;
                let fits = stride >= width && stride * (rows + height / 2) <= len as usize;
                let data = fits.then(|| copy(top, stride));
                buffer.Unlock()?;
                data
            };
            Ok(Picture {
                width: width as u32,
                height: height as u32,
                data: data.ok_or_else(|| Error::from_hresult(E_FAIL))?,
            })
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn finds_the_sequence_parameters() {
        let unit = [0, 0, 0, 1, 9, 0x10, 0, 0, 1, 0x67, 1, 2, 0, 0, 1, 0x68];
        assert_eq!(parameters(&unit), Some(&[0x67, 1, 2][..]));
        assert_eq!(parameters(&[0, 0, 1, 0x41, 7]), None);
        assert_eq!(parameters(&[]), None);
    }

    #[test]
    fn only_annex_b_units_are_whole() {
        assert!(looks_whole(&[0, 0, 0, 1, 0x67, 1, 0, 0, 1, 0x65, 2]));
        assert!(looks_whole(&[0, 0, 1, 0x41]));
        assert!(!looks_whole(&[]));
        assert!(!looks_whole(&[0x41, 0, 0, 1]));
        assert!(!looks_whole(&[0, 0, 1]), "no header");
        assert!(
            !looks_whole(&[0, 0, 1, 0x41, 0, 0, 1, 0xff]),
            "forbidden bit"
        );
        assert!(!looks_whole(&vec![0; MAX_UNIT + 1]));
    }
}
