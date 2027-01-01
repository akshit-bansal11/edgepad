//! The installed DirectShow camera, read as a capture program reads it: found through the system
//! device enumerator, put into a capture graph, its frames taken off a sample grabber. camera.yml
//! runs it in both bitnesses; Windows loads the DLL registered for the one it runs in.

use std::ffi::c_void;
use std::mem::size_of;
use std::thread;
use std::time::{Duration, Instant};

use edgepad_camera_common::FILTER_CLSID_TEXT;
use windows::Win32::Foundation::{CloseHandle, S_OK};
use windows::Win32::Media::DirectShow::*;
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::StructuredStorage::IPropertyBag;
use windows::Win32::System::Com::{
    CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED, CoCreateInstance, CoInitializeEx, CoTaskMemFree,
    IEnumMoniker, IMoniker,
};
use windows::Win32::System::Threading::{OpenProcess, PROCESS_TERMINATE, TerminateProcess};
use windows::Win32::System::Variant::{VARIANT, VariantClear, VariantToString};
use windows::core::{BOOL, GUID, HRESULT, IUnknown, Interface, interface, w};

const SAMPLE_GRABBER: GUID = GUID::from_u128(0xc1f400a0_3f08_11d3_9f0b_006008039e37);
const NULL_RENDERER: GUID = GUID::from_u128(0xc1f400a4_3f08_11d3_9f0b_006008039e37);

/// qedit.h, which the bindings do not have.
#[interface("6B652FFF-11FE-4fce-92AD-0266B5D7C78F")]
unsafe trait ISampleGrabber: IUnknown {
    // Only the vtable's order matters, not the names.
    fn set_one_shot(&self, one_shot: BOOL) -> HRESULT;
    fn set_media_type(&self, kind: *const AM_MEDIA_TYPE) -> HRESULT;
    fn get_connected_media_type(&self, kind: *mut AM_MEDIA_TYPE) -> HRESULT;
    fn set_buffer_samples(&self, buffer: BOOL) -> HRESULT;
    fn get_current_buffer(&self, size: *mut i32, buffer: *mut u8) -> HRESULT;
    fn get_current_sample(&self, sample: *mut *mut c_void) -> HRESULT;
    fn set_callback(&self, callback: *mut c_void, which: i32) -> HRESULT;
}

fn startup() {
    // SAFETY: plain initialisation.
    let _ = unsafe { CoInitializeEx(None, COINIT_MULTITHREADED) };
}

/// The video capture devices called "Edgepad Camera".
fn devices() -> Vec<IMoniker> {
    let mut found = Vec::new();
    // SAFETY: live objects; the variant is cleared after it is read.
    unsafe {
        let devices: ICreateDevEnum =
            CoCreateInstance(&CLSID_SystemDeviceEnum, None, CLSCTX_INPROC_SERVER).unwrap();
        let mut list: Option<IEnumMoniker> = None;
        devices
            .CreateClassEnumerator(&CLSID_VideoInputDeviceCategory, &mut list, 0)
            .unwrap();
        // None at all: an empty category gives no enumerator.
        let Some(list) = list else {
            return found;
        };
        loop {
            let mut one = [None];
            if list.Next(&mut one, None) != S_OK {
                return found;
            }
            let Some(moniker) = one[0].take() else {
                return found;
            };
            let bag: IPropertyBag = moniker.BindToStorage(None, None).unwrap();
            let mut value = VARIANT::default();
            bag.Read(w!("FriendlyName"), &mut value, None).unwrap();
            let mut text = [0; 128];
            VariantToString(&value, &mut text).unwrap();
            VariantClear(&mut value).unwrap();
            let end = text.iter().position(|&c| c == 0).unwrap_or(0);
            let name = String::from_utf16_lossy(&text[..end]);
            println!("camera: {name}");
            if name == "Edgepad Camera" {
                found.push(moniker);
            }
        }
    }
}

struct Graph {
    control: IMediaControl,
    grabber: ISampleGrabber,
    subtype: GUID,
    width: usize,
    height: usize,
}

impl Graph {
    fn open(subtype: GUID, width: i32, height: i32) -> Self {
        let device = devices().into_iter().next().expect("the camera is listed");
        // SAFETY: live objects throughout; every structure freed is one the camera allocated.
        unsafe {
            let source: IBaseFilter = device.BindToObject(None, None).unwrap();
            assert_eq!(
                format!("{{{:?}}}", source.GetClassID().unwrap()).to_uppercase(),
                FILTER_CLSID_TEXT
            );
            let graph: IGraphBuilder =
                CoCreateInstance(&CLSID_FilterGraph, None, CLSCTX_INPROC_SERVER).unwrap();
            let builder: ICaptureGraphBuilder2 =
                CoCreateInstance(&CLSID_CaptureGraphBuilder2, None, CLSCTX_INPROC_SERVER).unwrap();
            builder.SetFiltergraph(&graph).unwrap();
            graph.AddFilter(&source, w!("Edgepad Camera")).unwrap();
            let grabber_filter: IBaseFilter =
                CoCreateInstance(&SAMPLE_GRABBER, None, CLSCTX_INPROC_SERVER).unwrap();
            let grabber: ISampleGrabber = grabber_filter.cast().unwrap();
            graph.AddFilter(&grabber_filter, w!("Grabber")).unwrap();
            let sink: IBaseFilter =
                CoCreateInstance(&NULL_RENDERER, None, CLSCTX_INPROC_SERVER).unwrap();
            graph.AddFilter(&sink, w!("Sink")).unwrap();

            // By category, as capture programs ask for it.
            let pin = builder
                .FindPin(
                    &source,
                    PINDIR_OUTPUT,
                    Some(&PIN_CATEGORY_CAPTURE),
                    Some(&MEDIATYPE_Video),
                    false,
                    0,
                )
                .unwrap();
            let config: IAMStreamConfig = pin.cast().unwrap();
            let (mut count, mut size) = (0, 0);
            config
                .GetNumberOfCapabilities(&mut count, &mut size)
                .unwrap();
            assert_eq!(size as usize, size_of::<VIDEO_STREAM_CONFIG_CAPS>());
            let mut chosen = false;
            for index in 0..count {
                let mut kind = std::ptr::null_mut();
                let mut caps = VIDEO_STREAM_CONFIG_CAPS::default();
                config
                    .GetStreamCaps(index, &mut kind, (&raw mut caps).cast())
                    .unwrap();
                let made = kind.as_ref().expect("a media type");
                let header = made.pbFormat.cast::<VIDEOINFOHEADER>().read_unaligned();
                if made.subtype == subtype
                    && header.bmiHeader.biWidth == width
                    && header.bmiHeader.biHeight == height
                {
                    config.SetFormat(kind).unwrap();
                    chosen = true;
                }
                CoTaskMemFree(Some(made.pbFormat.cast()));
                CoTaskMemFree(Some(kind.cast()));
            }
            assert!(chosen, "the camera offers this format");
            grabber.set_buffer_samples(true.into()).ok().unwrap();
            builder
                .RenderStream(
                    Some(&PIN_CATEGORY_CAPTURE),
                    &MEDIATYPE_Video,
                    &source,
                    &grabber_filter,
                    &sink,
                )
                .unwrap();
            let control: IMediaControl = graph.cast().unwrap();
            control.Run().unwrap();
            Self {
                control,
                grabber,
                subtype,
                width: width as usize,
                height: height as usize,
            }
        }
    }

    /// The luma of the last frame's middle row, or `None` before the first frame.
    fn row(&self) -> Option<Vec<u8>> {
        let yuy2 = self.subtype == MEDIASUBTYPE_YUY2;
        let len = if yuy2 {
            self.width * self.height * 2
        } else {
            self.width * self.height * 3 / 2
        };
        let mut data = vec![0; len];
        let mut size = i32::try_from(len).unwrap();
        // SAFETY: `size` bytes of room.
        let got = unsafe {
            self.grabber
                .get_current_buffer(&mut size, data.as_mut_ptr())
        };
        // Before the first frame the grabber can answer success with size 0.
        if got.is_err() || size == 0 {
            return None;
        }
        assert_eq!(size as usize, len, "a whole frame");
        let step = if yuy2 { 2 } else { 1 };
        let start = self.height / 2 * self.width * step;
        Some(
            data[start..start + self.width * step]
                .iter()
                .step_by(step)
                .copied()
                .collect(),
        )
    }

    fn wait_for(&self, what: &str, wanted: impl Fn(&[u8]) -> bool) -> Vec<u8> {
        let end = Instant::now() + Duration::from_secs(15);
        loop {
            if let Some(row) = self.row()
                && wanted(&row)
            {
                return row;
            }
            assert!(Instant::now() < end, "no {what} frame");
            thread::sleep(Duration::from_millis(20));
        }
    }
}

fn mean(row: &[u8]) -> u64 {
    row.iter().map(|&y| u64::from(y)).sum::<u64>() / row.len() as u64
}

fn lit(row: &[u8]) -> bool {
    mean(row) > 120
}

fn dark(row: &[u8]) -> bool {
    mean(row) < 70
}

/// Needs `edgepad-camera-test` running, whose process id is in `EDGEPAD_CAMERA_HOST_PID`; it is
/// killed in the middle.
#[test]
#[ignore = "needs the filter installed and a host running; camera.yml does both"]
fn frames_move_in_both_formats_and_outlive_the_host() {
    startup();
    let host: u32 = std::env::var("EDGEPAD_CAMERA_HOST_PID")
        .expect("EDGEPAD_CAMERA_HOST_PID names the host")
        .parse()
        .unwrap();
    // Two at once, one of them scaled and converted.
    let small = Graph::open(MEDIASUBTYPE_NV12, 1280, 720);
    let large = Graph::open(MEDIASUBTYPE_YUY2, 1920, 1080);
    for graph in [&small, &large] {
        let first = graph.wait_for("live", lit);
        graph.wait_for("moving", |row| lit(row) && row != first.as_slice());
    }

    // SAFETY: the process the workflow started for this test.
    unsafe {
        let process = OpenProcess(PROCESS_TERMINATE, false, host).expect("the host is running");
        TerminateProcess(process, 1).unwrap();
        CloseHandle(process).unwrap();
    }
    for graph in [&small, &large] {
        graph.wait_for("still", dark);
    }
    for graph in [small, large] {
        let stopping = Instant::now();
        // SAFETY: a live graph.
        unsafe { graph.control.Stop().unwrap() };
        assert!(stopping.elapsed() < Duration::from_secs(5), "stopping hung");
    }

    // Again in the same process, with no host at all: the still picture.
    let alone = Graph::open(MEDIASUBTYPE_NV12, 1920, 1080);
    alone.wait_for("still", dark);
    // SAFETY: a live graph.
    unsafe { alone.control.Stop().unwrap() };
}

#[test]
#[ignore = "needs the filter removed; camera.yml does it"]
fn the_camera_is_gone() {
    startup();
    assert!(devices().is_empty(), "the camera is still listed");
}
