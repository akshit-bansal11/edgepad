//! Real frames through the real DLL, read with Media Foundation as a camera app reads them.

use std::ffi::c_void;
use std::sync::atomic::{AtomicBool, Ordering};
use std::thread;
use std::time::{Duration, Instant};

use edgepad_camera_common::CLSID;
use edgepad_camera_host::{Feed, VirtualCamera, test_picture};
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::{
    COINIT_MULTITHREADED, CoInitializeEx, CoTaskMemFree, IClassFactory,
};
use windows::Win32::System::LibraryLoader::{GetProcAddress, LoadLibraryW};
use windows::core::{GUID, HRESULT, HSTRING, Interface, PWSTR, s};

type GetClass = unsafe extern "system" fn(*const GUID, *const GUID, *mut *mut c_void) -> HRESULT;

fn startup() {
    // SAFETY: plain initialisation.
    unsafe {
        let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
        MFStartup(MF_VERSION, MFSTARTUP_FULL).unwrap();
    }
}

/// The source out of the built DLL, unregistered, configured as Windows would configure it.
fn source(feed: &Feed) -> IMFMediaSource {
    let path = std::env::var("EDGEPAD_CAMERA_DLL").expect("EDGEPAD_CAMERA_DLL names the built DLL");
    // SAFETY: our own DLL, by full path, and its documented COM entry point.
    unsafe {
        let library = LoadLibraryW(&HSTRING::from(path)).unwrap();
        let address = GetProcAddress(library, s!("DllGetClassObject")).unwrap();
        let get: GetClass =
            std::mem::transmute::<unsafe extern "system" fn() -> isize, GetClass>(address);
        let mut raw = std::ptr::null_mut();
        get(&CLSID, &IClassFactory::IID, &mut raw).ok().unwrap();
        let factory = IClassFactory::from_raw(raw);
        let activate: IMFActivate = factory.CreateInstance(None).unwrap();
        feed.configure(&activate).unwrap();
        activate.ActivateObject().unwrap()
    }
}

#[derive(Clone, Copy)]
struct Want {
    subtype: GUID,
    width: u32,
    height: u32,
}

const NV12: Want = Want {
    subtype: MFVideoFormat_NV12,
    width: 1280,
    height: 720,
};
const RGB: Want = Want {
    subtype: MFVideoFormat_RGB32,
    width: 1920,
    height: 1080,
};

struct Camera {
    reader: IMFSourceReader,
    want: Want,
    last: i64,
}

impl Camera {
    fn open(source: &IMFMediaSource, want: Want) -> Self {
        // SAFETY: live objects.
        unsafe {
            let reader = MFCreateSourceReaderFromMediaSource(source, None).unwrap();
            let stream = MF_SOURCE_READER_FIRST_VIDEO_STREAM.0 as u32;
            let size = (u64::from(want.width) << 32) | u64::from(want.height);
            let found = (0..)
                .map_while(|i| reader.GetNativeMediaType(stream, i).ok())
                .find(|kind| {
                    kind.GetGUID(&MF_MT_SUBTYPE).unwrap() == want.subtype
                        && kind.GetUINT64(&MF_MT_FRAME_SIZE).unwrap() == size
                });
            reader
                .SetCurrentMediaType(stream, None, &found.expect("the camera offers this format"))
                .unwrap();
            Self {
                reader,
                want,
                last: 0,
            }
        }
    }

    /// The next frame's mean brightness (luma, or green).
    fn brightness(&mut self) -> u64 {
        // SAFETY: the buffer is read only while locked, within its current length.
        unsafe {
            loop {
                let (mut flags, mut time, mut sample) = (0, 0, None);
                self.reader
                    .ReadSample(
                        MF_SOURCE_READER_FIRST_VIDEO_STREAM.0 as u32,
                        0,
                        None,
                        Some(&mut flags),
                        Some(&mut time),
                        Some(&mut sample),
                    )
                    .unwrap();
                assert_eq!(
                    flags & MF_SOURCE_READERF_ERROR.0 as u32,
                    0,
                    "the camera reported an error"
                );
                let Some(sample) = sample else { continue };
                assert!(time >= self.last, "timestamps went backwards");
                self.last = time;
                let buffer = sample.ConvertToContiguousBuffer().unwrap();
                let (mut data, mut len) = (std::ptr::null_mut(), 0);
                buffer.Lock(&mut data, None, Some(&mut len)).unwrap();
                let bytes = std::slice::from_raw_parts(data, len as usize);
                let pixels = self.want.width as usize * self.want.height as usize;
                let sum: u64 = if self.want.subtype == MFVideoFormat_NV12 {
                    bytes[..pixels].iter().map(|&y| u64::from(y)).sum()
                } else {
                    bytes[..pixels * 4]
                        .as_chunks::<4>()
                        .0
                        .iter()
                        .map(|p| u64::from(p[1]))
                        .sum()
                };
                buffer.Unlock().unwrap();
                return sum / pixels as u64;
            }
        }
    }

    fn wait_for(&mut self, what: &str, wanted: impl Fn(u64) -> bool) {
        let end = Instant::now() + Duration::from_secs(10);
        loop {
            let mean = self.brightness();
            if wanted(mean) {
                return;
            }
            assert!(Instant::now() < end, "no {what} frame, last mean {mean}");
        }
    }
}

const LIT: fn(u64) -> bool = |mean| mean > 120;
const DARK: fn(u64) -> bool = |mean| mean < 70;

/// Runs `watch` while a thread pushes the moving picture.
fn while_pushing(push: impl Fn(&[u8]) + Sync, watch: impl FnOnce()) {
    let stop = AtomicBool::new(false);
    thread::scope(|scope| {
        scope.spawn(|| {
            let mut frame = 0;
            while !stop.load(Ordering::Relaxed) {
                push(&test_picture(1280, 720, frame));
                frame += 1;
                thread::sleep(Duration::from_millis(33));
            }
        });
        // Stops the pusher even when an assertion inside `watch` fails.
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(watch));
        stop.store(true, Ordering::Relaxed);
        if let Err(panic) = result {
            std::panic::resume_unwind(panic);
        }
    });
}

#[test]
#[ignore = "needs the built DLL; CI runs it after the release build"]
fn in_process_frames_arrive_and_never_freeze() {
    startup();
    let feed = Feed::new().unwrap();
    let (one, two) = (source(&feed), source(&feed));
    let (mut small, mut large) = (Camera::open(&one, NV12), Camera::open(&two, RGB));

    small.wait_for("dark first", DARK);
    large.wait_for("dark first", DARK);

    let push = |picture: &[u8]| feed.push_frame(picture, 1280, 720).unwrap();
    while_pushing(push, || {
        // Two readers at once, one of them scaled and converted.
        small.wait_for("NV12 720p live", LIT);
        large.wait_for("RGB32 1080p live", LIT);
        let started = Instant::now();
        for _ in 0..45 {
            small.brightness();
        }
        let took = started.elapsed();
        println!("45 frames in {took:?}");
        assert!(
            took > Duration::from_secs(1),
            "faster than a camera: {took:?}"
        );
    });

    // The last picture must not stay.
    small.wait_for("dark again", DARK);
    large.wait_for("dark again", DARK);

    // SAFETY: live sources.
    unsafe {
        one.Shutdown().unwrap();
        two.Shutdown().unwrap();
    }
}

/// Video capture devices named like ours.
fn devices() -> Vec<IMFActivate> {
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
        let mut found = Vec::new();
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
            let text = name.to_string().unwrap();
            CoTaskMemFree(Some(name.0.cast()));
            println!("camera: {text}");
            if text.starts_with("Edgepad Camera") {
                found.push(device);
            }
        }
        CoTaskMemFree(Some(list.cast()));
        found
    }
}

#[test]
#[ignore = "needs the source installed (edgepad-camera-setup install) and Windows 11"]
fn virtual_camera_is_read_like_a_webcam() {
    startup();
    let camera = VirtualCamera::create("Edgepad Camera").expect("create the virtual camera");
    camera.start().expect("start the virtual camera");

    let found = devices();
    let device = found.first().expect("the camera is listed");
    // SAFETY: a live activation object.
    let source: IMFMediaSource = unsafe { device.ActivateObject().unwrap() };
    let mut reader = Camera::open(&source, NV12);
    let push = |picture: &[u8]| camera.push_frame(picture, 1280, 720).unwrap();
    while_pushing(push, || reader.wait_for("live", LIT));
    reader.wait_for("dark again", DARK);

    drop(reader);
    // SAFETY: a live source.
    let _ = unsafe { source.Shutdown() };
    camera.stop().expect("remove the virtual camera");
    assert!(devices().is_empty(), "the camera is still listed");
}
