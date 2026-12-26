//! Makes small H.264 streams with Media Foundation's own encoder, so none is checked in.

#![allow(dead_code, reason = "each test binary uses its own part")]

use std::mem::ManuallyDrop;

use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::{
    CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED, CoCreateInstance, CoInitializeEx,
};
use windows::core::Result;

/// `H.264` profile numbers.
pub const BASELINE: u32 = 66;
pub const MAIN: u32 = 77;
pub const HIGH: u32 = 100;

pub struct Unit {
    pub data: Vec<u8>,
    pub key: bool,
    pub time_us: u64,
}

fn startup() {
    // SAFETY: plain initialisation; repeats are counted.
    unsafe {
        let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
        MFStartup(MF_VERSION, MFSTARTUP_FULL).unwrap();
    }
}

/// A grey picture with a bright top-left quarter that wobbles a little, so frames differ.
pub fn marked(width: u32, height: u32, frame: u32) -> Vec<u8> {
    let (w, h) = (width as usize, height as usize);
    let mut data = vec![128; w * h * 3 / 2];
    let across = w / 2 - (frame as usize % 8) * 2;
    for (y, row) in data[..w * h].chunks_exact_mut(w).enumerate() {
        row.fill(90);
        if y < h / 2 {
            row[..across].fill(230);
        }
    }
    data
}

fn video(subtype: &windows::core::GUID, width: u32, height: u32) -> Result<IMFMediaType> {
    let pair = |a: u32, b: u32| (u64::from(a) << 32) | u64::from(b);
    // SAFETY: a fresh media type, plain values.
    unsafe {
        let kind = MFCreateMediaType()?;
        kind.SetGUID(&MF_MT_MAJOR_TYPE, &MFMediaType_Video)?;
        kind.SetGUID(&MF_MT_SUBTYPE, subtype)?;
        kind.SetUINT64(&MF_MT_FRAME_SIZE, pair(width, height))?;
        kind.SetUINT64(&MF_MT_FRAME_RATE, pair(30, 1))?;
        kind.SetUINT32(&MF_MT_INTERLACE_MODE, MFVideoInterlace_Progressive.0 as u32)?;
        Ok(kind)
    }
}

/// `frames` pictures of `marked` as Annex B units; the first is a key frame with its parameters.
pub fn encode(profile: u32, width: u32, height: u32, frames: u32) -> Result<Vec<Unit>> {
    startup();
    let mut units = Vec::new();
    // SAFETY: the system's own encoder, buffers read and written only while locked.
    unsafe {
        let encoder: IMFTransform =
            CoCreateInstance(&CMSH264EncoderMFT, None, CLSCTX_INPROC_SERVER)?;
        // One unit out per picture in, and no frames that need a later one.
        encoder.GetAttributes()?.SetUINT32(&MF_LOW_LATENCY, 1)?;
        let out = video(&MFVideoFormat_H264, width, height)?;
        out.SetUINT32(&MF_MT_AVG_BITRATE, 4_000_000)?;
        out.SetUINT32(&MF_MT_MPEG2_PROFILE, profile)?;
        encoder.SetOutputType(0, &out, 0)?;
        encoder.SetInputType(0, &video(&MFVideoFormat_NV12, width, height)?, 0)?;
        encoder.ProcessMessage(MFT_MESSAGE_NOTIFY_BEGIN_STREAMING, 0)?;

        for frame in 0..frames {
            let picture = marked(width, height, frame);
            let buffer = MFCreateMemoryBuffer(picture.len() as u32)?;
            let mut data = std::ptr::null_mut();
            buffer.Lock(&mut data, None, None)?;
            std::ptr::copy_nonoverlapping(picture.as_ptr(), data, picture.len());
            buffer.Unlock()?;
            buffer.SetCurrentLength(picture.len() as u32)?;
            let sample = MFCreateSample()?;
            sample.AddBuffer(&buffer)?;
            sample.SetSampleTime(i64::from(frame) * 333_333)?;
            sample.SetSampleDuration(333_333)?;
            encoder.ProcessInput(0, &sample, 0)?;

            loop {
                let size = encoder.GetOutputStreamInfo(0)?.cbSize;
                let sample = MFCreateSample()?;
                sample.AddBuffer(&MFCreateMemoryBuffer(size.max(1 << 20))?)?;
                let mut outputs = [MFT_OUTPUT_DATA_BUFFER {
                    dwStreamID: 0,
                    pSample: ManuallyDrop::new(Some(sample)),
                    dwStatus: 0,
                    pEvents: ManuallyDrop::new(None),
                }];
                let mut status = 0;
                let result = encoder.ProcessOutput(0, &mut outputs, &mut status);
                let [output] = outputs;
                let sample = ManuallyDrop::into_inner(output.pSample);
                drop(ManuallyDrop::into_inner(output.pEvents));
                match result {
                    Ok(()) => {}
                    Err(e) if e.code() == MF_E_TRANSFORM_NEED_MORE_INPUT => break,
                    Err(e) => return Err(e),
                }
                let sample = sample.expect("our own sample");
                let key = sample.GetUINT32(&MFSampleExtension_CleanPoint).unwrap_or(0) != 0;
                let buffer = sample.ConvertToContiguousBuffer()?;
                let (mut data, mut len) = (std::ptr::null_mut(), 0);
                buffer.Lock(&mut data, None, Some(&mut len))?;
                let mut bytes = std::slice::from_raw_parts(data, len as usize).to_vec();
                buffer.Unlock()?;
                // A key frame carries its parameters, as the phone's does.
                if key && !has_parameters(&bytes) {
                    let kind = encoder.GetOutputCurrentType(0)?;
                    let mut header = [0; 256];
                    let mut length = 0;
                    kind.GetBlob(&MF_MT_MPEG_SEQUENCE_HEADER, &mut header, Some(&mut length))?;
                    bytes.splice(0..0, header[..length as usize].iter().copied());
                }
                units.push(Unit {
                    data: bytes,
                    key,
                    time_us: u64::from(frame) * 33_333,
                });
            }
        }
    }
    Ok(units)
}

fn has_parameters(unit: &[u8]) -> bool {
    unit.windows(4)
        .any(|w| w[..3] == [0, 0, 1] && w[3] & 0x1f == 7)
}
