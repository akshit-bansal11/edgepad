//! Real frames through the real DLL, read with Media Foundation as a camera app reads them.

use std::ffi::c_void;
use std::sync::atomic::{AtomicBool, Ordering};
use std::thread;
use std::time::{Duration, Instant};

use edgepad_camera_common::CLSID;
use edgepad_camera_host::{
    Feed, Need, Size, Status, Turn, VirtualCamera, Webcam, status, test_picture,
};
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::StructuredStorage::PROPVARIANT;
use windows::Win32::System::Com::{
    COINIT_MULTITHREADED, CoInitializeEx, CoTaskMemFree, IClassFactory,
};
use windows::Win32::System::LibraryLoader::{GetProcAddress, LoadLibraryW};
use windows::core::{GUID, HRESULT, HSTRING, IUnknown, Interface, PWSTR, s};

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

#[test]
#[ignore = "needs the built DLL; CI runs it after the release build"]
fn in_process_old_pictures_never_come_back() {
    startup();
    let feed = Feed::new().unwrap();
    let first = source(&feed);
    let mut watching = Camera::open(&first, NV12);
    let push = |picture: &[u8]| feed.push_frame(picture, 1280, 720).unwrap();
    while_pushing(push, || watching.wait_for("live", LIT));

    // The feed stays but pushes nothing, as a hung phone would look.
    thread::sleep(Duration::from_millis(1500));
    for _ in 0..3 {
        watching.brightness();
    }
    let end = Instant::now() + Duration::from_secs(5);
    while Instant::now() < end {
        let again = source(&feed);
        let mut opened = Camera::open(&again, NV12);
        for _ in 0..8 {
            assert!(
                DARK(opened.brightness()),
                "an old picture reached a new reader"
            );
            assert!(DARK(watching.brightness()), "an old picture came back");
        }
        drop(opened);
        // SAFETY: a live source.
        // Releasing the reader has usually shut it down already.
        let _ = unsafe { again.Shutdown() };
    }

    // Stopped altogether, straight after a push.
    feed.push_frame(&test_picture(1280, 720, 0), 1280, 720)
        .unwrap();
    drop(feed);
    thread::sleep(Duration::from_millis(1500));
    for _ in 0..3 {
        watching.brightness();
    }
    let end = Instant::now() + Duration::from_secs(3);
    while Instant::now() < end {
        assert!(DARK(watching.brightness()), "a picture outlived its feed");
    }
    // SAFETY: a live source.
    unsafe { first.Shutdown().unwrap() };
}

/// The source driven by its events, as the Frame Server drives it.
struct Driven {
    source: IMFMediaSource,
    stream: Option<IMFMediaStream>,
}

/// The next event, failing the test instead of hanging it.
fn event(from: &IMFMediaEventGenerator) -> (u32, IMFMediaEvent) {
    let end = Instant::now() + Duration::from_secs(5);
    loop {
        // SAFETY: a live event generator.
        match unsafe { from.GetEvent(MF_EVENT_FLAG_NO_WAIT) } {
            // SAFETY: a live event.
            Ok(found) => return (unsafe { found.GetType().unwrap() }, found),
            Err(e) => {
                assert_eq!(e.code(), MF_E_NO_EVENTS_AVAILABLE, "{e}");
                assert!(Instant::now() < end, "no event came");
                thread::sleep(Duration::from_millis(5));
            }
        }
    }
}

fn object<T: Interface>(event: &IMFMediaEvent) -> T {
    // SAFETY: a live event whose value is an object.
    let value = unsafe { event.GetValue().unwrap() };
    IUnknown::try_from(&value).unwrap().cast().unwrap()
}

impl Driven {
    /// Starts with the stream selected, deselected, or as the source offers it. Returns whether
    /// a stream was announced.
    fn start(&mut self, select: Option<bool>) -> bool {
        // SAFETY: live objects.
        unsafe {
            let wanted = self.source.CreatePresentationDescriptor().unwrap();
            match select {
                Some(true) => wanted.SelectStream(0).unwrap(),
                Some(false) => wanted.DeselectStream(0).unwrap(),
                None => {}
            }
            self.source
                .Start(&wanted, &GUID::zeroed(), &PROPVARIANT::default())
                .unwrap();
        }
        let mut announced = false;
        loop {
            let (kind, found) = event(&self.source);
            if kind == MENewStream.0 as u32 || kind == MEUpdatedStream.0 as u32 {
                self.stream = Some(object(&found));
                announced = true;
            } else if kind == MESourceStarted.0 as u32 {
                return announced;
            }
        }
    }

    fn request(&self) {
        // SAFETY: a live stream, no token.
        unsafe {
            self.stream
                .as_ref()
                .unwrap()
                .RequestSample(None::<&IUnknown>)
                .unwrap();
        }
    }

    /// Reads stream events up to the wanted one. An error event fails the test.
    fn until(&self, wanted: MF_EVENT_TYPE) -> IMFMediaEvent {
        loop {
            let (kind, found) = event(self.stream.as_ref().unwrap());
            assert_ne!(kind, MEError.0 as u32, "the stream reported an error");
            if kind == wanted.0 as u32 {
                return found;
            }
        }
    }

    fn frame(&self) -> IMFSample {
        self.request();
        object(&self.until(MEMediaSample))
    }

    fn stop(&self) {
        // SAFETY: a live source.
        unsafe { self.source.Stop().unwrap() };
        while event(&self.source).0 != MESourceStopped.0 as u32 {}
    }
}

#[test]
#[ignore = "needs the built DLL; CI runs it after the release build"]
fn in_process_stops_with_every_sample_held_and_starts_again() {
    startup();
    let feed = Feed::new().unwrap();
    let mut camera = Driven {
        source: source(&feed),
        stream: None,
    };
    assert!(camera.start(None));
    let held: Vec<IMFSample> = (0..10).map(|_| camera.frame()).collect();
    // One more than the pool holds: the camera is now waiting for a sample.
    camera.request();
    thread::sleep(Duration::from_millis(300));
    camera.stop();
    camera.until(MEStreamStopped);
    assert!(camera.start(None));
    camera.frame();
    drop(held);
    // SAFETY: a live source.
    unsafe { camera.source.Shutdown().unwrap() };
}

#[test]
#[ignore = "needs the built DLL; CI runs it after the release build"]
fn in_process_gives_frames_after_every_deselect_stop_and_start() {
    startup();
    let feed = Feed::new().unwrap();
    let mut camera = Driven {
        source: source(&feed),
        stream: None,
    };
    for round in 0..2 {
        assert!(camera.start(Some(true)), "select, round {round}");
        camera.frame();
        assert!(!camera.start(Some(false)), "deselect, round {round}");
        assert!(camera.start(Some(true)), "select again, round {round}");
        camera.frame();
        camera.stop();
        assert!(camera.start(None), "start after stop, round {round}");
        camera.frame();
        camera.stop();
    }
    assert!(!camera.start(Some(false)));
    camera.stop();
    assert!(camera.start(None), "start after a deselect and a stop");
    camera.frame();
    // SAFETY: a live source.
    unsafe { camera.source.Shutdown().unwrap() };
}

#[path = "support/encoder.rs"]
mod encoder;

#[test]
#[ignore = "needs the source installed (edgepad-camera-setup install) and Windows 11"]
fn virtual_camera_shows_decoded_h264_and_says_when_it_is_watched() {
    startup();
    assert_eq!(status(), Status::Ready);
    let watched = std::sync::Arc::new(std::sync::Mutex::new(Vec::new()));
    let told = watched.clone();
    let webcam = Webcam::start(Size::Hd, move |used| told.lock().unwrap().push(used)).unwrap();
    let units = encoder::encode(encoder::HIGH, 1280, 720, 30).unwrap();

    let device = devices().into_iter().next().expect("the camera is listed");
    // SAFETY: a live activation object.
    let source: IMFMediaSource = unsafe { device.ActivateObject().unwrap() };
    let mut reader = Camera::open(&source, NV12);
    let stop = AtomicBool::new(false);
    thread::scope(|scope| {
        scope.spawn(|| {
            // A phone that starts again from its key frame whenever it is asked.
            let mut next = 0;
            while !stop.load(Ordering::Relaxed) {
                let unit = &units[next % units.len()];
                let need = webcam.push(&unit.data, unit.key, unit.time_us, Turn::None);
                next = if need == Need::KeyFrame { 0 } else { next + 1 };
                thread::sleep(Duration::from_millis(33));
            }
        });
        // The picture is mostly grey with a bright quarter: brighter than the idle frame.
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            reader.wait_for("decoded", |mean| mean > 100);
        }));
        stop.store(true, Ordering::Relaxed);
        if let Err(panic) = result {
            std::panic::resume_unwind(panic);
        }
    });
    reader.wait_for("dark again", DARK);
    assert_eq!(watched.lock().unwrap().first(), Some(&true));

    drop(reader);
    // SAFETY: a live source.
    let _ = unsafe { source.Shutdown() };
    let end = Instant::now() + Duration::from_secs(20);
    while watched.lock().unwrap().last() != Some(&false) {
        assert!(Instant::now() < end, "never told that nobody watches");
        thread::sleep(Duration::from_millis(100));
    }
    webcam.stop().unwrap();
}

/// One frame of the program's pipe: kind, length little endian, payload.
fn framed(kind: u8, payload: &[u8]) -> Vec<u8> {
    let mut out = vec![kind];
    out.extend_from_slice(&u32::try_from(payload.len()).unwrap().to_le_bytes());
    out.extend_from_slice(payload);
    out
}

/// The next thing the program says, failing the test when it says nothing more.
fn told(from: &mut impl std::io::Read) -> Option<String> {
    let mut header = [0u8; 5];
    from.read_exact(&mut header).ok()?;
    let [_, a, b, c, d] = header;
    let mut payload = vec![0; u32::from_le_bytes([a, b, c, d]) as usize];
    from.read_exact(&mut payload).ok()?;
    String::from_utf8(payload).ok()
}

#[test]
#[ignore = "needs the source installed (edgepad-camera-setup install) and Windows 11"]
fn host_program_shows_piped_h264() {
    use std::io::Write;
    use std::process::{Command, Stdio};

    startup();
    let units = encoder::encode(encoder::BASELINE, 1280, 720, 30).unwrap();
    let mut program = Command::new(env!("CARGO_BIN_EXE_edgepad-camera-host"))
        .stdin(Stdio::piped())
        .stdout(Stdio::piped())
        .spawn()
        .unwrap();
    let mut input = program.stdin.take().unwrap();
    let mut output = program.stdout.take().unwrap();
    assert_eq!(told(&mut output).as_deref(), Some(r#"{"type":"ready"}"#));
    // Read on, so that the program never waits on a full pipe.
    let said = thread::spawn(move || std::iter::from_fn(|| told(&mut output)).collect::<Vec<_>>());

    let device = devices().into_iter().next().expect("the camera is listed");
    // SAFETY: a live activation object.
    let source: IMFMediaSource = unsafe { device.ActivateObject().unwrap() };
    let mut reader = Camera::open(&source, NV12);
    let stop = AtomicBool::new(false);
    thread::scope(|scope| {
        scope.spawn(|| {
            // The stream over and over, from its key frame each time.
            for unit in units.iter().cycle() {
                if stop.load(Ordering::Relaxed) {
                    break;
                }
                // Stream 3, flags, time in microseconds, one H.264 unit.
                let mut payload = vec![3, u8::from(unit.key)];
                payload.extend_from_slice(&unit.time_us.to_le_bytes());
                payload.extend_from_slice(&unit.data);
                if input.write_all(&framed(2, &payload)).is_err() {
                    break;
                }
                thread::sleep(Duration::from_millis(33));
            }
        });
        let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            reader.wait_for("piped", |mean| mean > 100);
        }));
        stop.store(true, Ordering::Relaxed);
        if let Err(panic) = result {
            std::panic::resume_unwind(panic);
        }
    });

    drop(reader);
    // SAFETY: a live source.
    let _ = unsafe { source.Shutdown() };
    // The end of its input is how it is told to leave.
    drop(input);
    assert!(program.wait().unwrap().success());
    let said = said.join().unwrap();
    assert!(
        said.iter()
            .any(|line| line == r#"{"type":"inUse","on":true}"#),
        "never told that the camera is watched: {said:?}"
    );
    assert!(devices().is_empty(), "the camera is still listed");
}
