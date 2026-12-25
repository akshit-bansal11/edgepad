//! Frames of kind 2 through the engine's pipe to the real virtual camera, read back as an app reads a
//! webcam. CI runs it on Windows with the camera installed.
#![cfg(windows)]

// The camera's own, formatted the way its workspace wants it.
#[rustfmt::skip]
#[path = "../../../camera/host/tests/support/encoder.rs"]
mod encoder;

use std::io::{self, Read};
use std::sync::mpsc::{channel, Receiver};
use std::thread;
use std::time::{Duration, Instant};

use edgepad_core::*;
use windows::core::PWSTR;
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::CoTaskMemFree;

struct PipeIn(Receiver<Vec<u8>>, Vec<u8>);

impl Read for PipeIn {
    fn read(&mut self, out: &mut [u8]) -> io::Result<usize> {
        while self.1.is_empty() {
            match self.0.recv() {
                Ok(more) => self.1 = more,
                Err(_) => return Ok(0),
            }
        }
        let n = out.len().min(self.1.len());
        out[..n].copy_from_slice(&self.1[..n]);
        self.1.drain(..n);
        Ok(n)
    }
}

fn frame(kind: u8, payload: &[u8]) -> Vec<u8> {
    let mut out = vec![kind];
    out.extend_from_slice(&(payload.len() as u32).to_le_bytes());
    out.extend_from_slice(payload);
    out
}

/// The listed camera of our name, if it is there.
fn device() -> Option<IMFActivate> {
    // SAFETY: the array and the names are copied out of and then freed.
    unsafe {
        let mut attributes = None;
        MFCreateAttributes(&mut attributes, 1).unwrap();
        let attributes = attributes.unwrap();
        attributes
            .SetGUID(
                &MF_DEVSOURCE_ATTRIBUTE_SOURCE_TYPE,
                &MF_DEVSOURCE_ATTRIBUTE_SOURCE_TYPE_VIDCAP_GUID,
            )
            .unwrap();
        let (mut list, mut count) = (std::ptr::null_mut(), 0);
        MFEnumDeviceSources(&attributes, &mut list, &mut count).unwrap();
        let mut found = None;
        for index in 0..count as usize {
            let Some(device) = list.add(index).read() else {
                continue;
            };
            let (mut name, mut length) = (PWSTR::null(), 0);
            device
                .GetAllocatedString(
                    &MF_DEVSOURCE_ATTRIBUTE_FRIENDLY_NAME,
                    &mut name,
                    &mut length,
                )
                .unwrap();
            if name.to_string().unwrap().starts_with("Edgepad Camera") {
                found = Some(device);
            }
            CoTaskMemFree(Some(name.0.cast()));
        }
        CoTaskMemFree(Some(list.cast()));
        found
    }
}

/// The mean luma of the camera's next picture.
fn brightness(reader: &IMFSourceReader) -> u64 {
    // SAFETY: the buffer is read only while locked, within its current length.
    unsafe {
        loop {
            // A synchronous read fails without somewhere to put the flags.
            let (mut flags, mut sample) = (0, None);
            reader
                .ReadSample(
                    MF_SOURCE_READER_FIRST_VIDEO_STREAM.0 as u32,
                    0,
                    None,
                    Some(&mut flags),
                    None,
                    Some(&mut sample),
                )
                .unwrap();
            let Some(sample) = sample else { continue };
            let buffer = sample.ConvertToContiguousBuffer().unwrap();
            let (mut data, mut len) = (std::ptr::null_mut(), 0);
            buffer.Lock(&mut data, None, Some(&mut len)).unwrap();
            let bytes = std::slice::from_raw_parts(data, len as usize);
            // NV12 starts with the luma: two thirds of the bytes.
            let luma = &bytes[..bytes.len() * 2 / 3];
            let mean = luma.iter().map(|&y| u64::from(y)).sum::<u64>() / luma.len() as u64;
            buffer.Unlock().unwrap();
            return mean;
        }
    }
}

#[test]
#[ignore = "needs the camera installed (edgepad-camera-setup install) and Windows 11"]
fn frames_from_the_pipe_reach_the_virtual_camera() {
    let units = encoder::encode(encoder::BASELINE, 1280, 720, 30).unwrap();

    let (to_app, app_in) = channel();
    let (engine, _events, _pictures) =
        PipeEngine::start(PipeIn(app_in, Vec::new()), io::sink(), "1");
    let (running, ran) = channel();
    let webcam = WebcamHandle::start(
        RealSystem {
            setup: "unused".into(),
            sha256: None,
        },
        Said {
            keyframe: Box::new(|| {}),
            changed: Box::new(move |_, is| {
                let _ = running.send(is);
            }),
        },
    );
    assert!(webcam.installed(), "the camera is not installed");
    let tapped = webcam.clone();
    engine.tap(Box::new(move |heard| match heard {
        Tapped::State(video) => tapped.video(video),
        Tapped::Unit(payload) => tapped.unit(payload),
    }));

    let hello = br#"{"m":"hello","protocol":1,"version":"1"}"#;
    to_app.send(frame(1, hello)).unwrap();
    let live = br#"{"m":"video","stream":3,"state":"live","width":1280,"height":720,"turn":0}"#;
    to_app.send(frame(1, live)).unwrap();
    while !ran
        .recv_timeout(Duration::from_secs(20))
        .expect("it never ran")
    {}

    // The phone's stream, over and over, starting at its key frame each time.
    thread::spawn(move || loop {
        for unit in &units {
            let mut payload = vec![3, u8::from(unit.key)];
            payload.extend_from_slice(&unit.time_us.to_le_bytes());
            payload.extend_from_slice(&unit.data);
            if to_app.send(frame(2, &payload)).is_err() {
                return;
            }
            thread::sleep(Duration::from_millis(33));
        }
    });

    let device = device().expect("the camera is listed");
    // SAFETY: a live activation object and the source made from it.
    let (source, reader) = unsafe {
        let source: IMFMediaSource = device.ActivateObject().unwrap();
        let reader = MFCreateSourceReaderFromMediaSource(&source, None).unwrap();
        (source, reader)
    };
    let end = Instant::now() + Duration::from_secs(20);
    // The encoder's picture is grey with a bright quarter; with nothing to show the camera is dark.
    loop {
        let mean = brightness(&reader);
        if mean > 105 {
            break;
        }
        assert!(Instant::now() < end, "no picture arrived, last mean {mean}");
    }
    drop(reader);
    // SAFETY: a live source.
    let _ = unsafe { source.Shutdown() };
    webcam.quit();
    assert!(self::device().is_none(), "the camera is still listed");
}
