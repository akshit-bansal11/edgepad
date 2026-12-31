//! "Edgepad Camera" for Windows before 11: a DirectShow capture source filter with one output pin,
//! loaded into whichever program watches. Written from Microsoft's DirectShow documentation.
//!
//! Being inside somebody else's program it may never crash or hang it: every entry point is behind
//! [`guard`], every size is checked, no lock is held while another filter is called, and the one
//! wait for its own thread ends.

use std::ffi::c_void;
use std::mem::{ManuallyDrop, size_of};
use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::thread::{self, JoinHandle};
use std::time::{Duration, Instant};

use edgepad_camera_common::{
    FILTER_CLSID, FPS, FRAME_100NS, KEY_LEN, SIZES, current_user, shared_pipe_name,
};
use windows::Win32::Foundation::*;
use windows::Win32::Graphics::Gdi::BITMAPINFOHEADER;
use windows::Win32::Media::DirectShow::*;
use windows::Win32::Media::IReferenceClock;
use windows::Win32::Media::KernelStreaming::{IKsPropertySet, IKsPropertySet_Impl};
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::{
    CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED, CoCreateInstance, CoInitializeEx, CoTaskMemAlloc,
    CoTaskMemFree, CoUninitialize, IPersist_Impl,
};
use windows::core::{
    Error, GUID, HRESULT, IUnknownImpl, Interface, OutRef, PCWSTR, PWSTR, Ref, Result, implement,
};

use crate::picture::{self, Format, Pixels};
use crate::reader::{Feed, Reader};
use crate::{error, guard, lock};

const PIN_NAME: &str = "Capture";
const INTERVAL: Duration = Duration::from_nanos(1_000_000_000 / FPS as u64);
/// The longest stopping waits for the frame thread. It only takes longer when the program's own
/// filter never returns a sample, and then the thread is left behind: the DLL never unloads.
const JOIN: Duration = Duration::from_secs(2);
const BUFFERS: i32 = 4;

/// NV12 first: what most programs take when they do not choose.
fn formats() -> impl Iterator<Item = Format> {
    [Pixels::Nv12, Pixels::Yuy2].into_iter().flat_map(|pixels| {
        SIZES.into_iter().map(move |(width, height)| Format {
            pixels,
            width,
            height,
        })
    })
}

fn subtype(format: Format) -> GUID {
    match format.pixels {
        Pixels::Yuy2 => MEDIASUBTYPE_YUY2,
        _ => MEDIASUBTYPE_NV12,
    }
}

fn bits_per_second(format: Format) -> u32 {
    (picture::len(format) as u32).saturating_mul(8 * FPS)
}

fn video_header(format: Format) -> VIDEOINFOHEADER {
    let rect = RECT {
        left: 0,
        top: 0,
        right: format.width as i32,
        bottom: format.height as i32,
    };
    VIDEOINFOHEADER {
        rcSource: rect,
        rcTarget: rect,
        dwBitRate: bits_per_second(format),
        dwBitErrorRate: 0,
        AvgTimePerFrame: FRAME_100NS,
        bmiHeader: BITMAPINFOHEADER {
            biSize: size_of::<BITMAPINFOHEADER>() as u32,
            biWidth: format.width as i32,
            biHeight: format.height as i32,
            biPlanes: 1,
            biBitCount: if format.pixels == Pixels::Yuy2 {
                16
            } else {
                12
            },
            // The FOURCC, which is also how the subtype starts.
            biCompression: subtype(format).data1,
            biSizeImage: picture::len(format) as u32,
            ..Default::default()
        },
    }
}

/// A media type whose format block the caller owns: free it with [`free_block`], or give it away.
fn media_type(format: Format) -> Result<AM_MEDIA_TYPE> {
    // SAFETY: allocates; checked below.
    let block = unsafe { CoTaskMemAlloc(size_of::<VIDEOINFOHEADER>()) }.cast::<u8>();
    if block.is_null() {
        return Err(error(E_OUTOFMEMORY));
    }
    // SAFETY: the block is large enough; written without assuming its alignment.
    unsafe {
        block
            .cast::<VIDEOINFOHEADER>()
            .write_unaligned(video_header(format));
    }
    Ok(AM_MEDIA_TYPE {
        majortype: MEDIATYPE_Video,
        subtype: subtype(format),
        bFixedSizeSamples: true.into(),
        bTemporalCompression: false.into(),
        lSampleSize: picture::len(format) as u32,
        formattype: FORMAT_VideoInfo,
        pUnk: ManuallyDrop::new(None),
        cbFormat: size_of::<VIDEOINFOHEADER>() as u32,
        pbFormat: block,
    })
}

fn free_block(kind: &AM_MEDIA_TYPE) {
    // SAFETY: allocated by `media_type`.
    unsafe { CoTaskMemFree(Some(kind.pbFormat.cast())) };
}

/// A media type in task memory, which is how one is handed to a caller who frees it.
fn boxed_type(format: Format) -> Result<*mut AM_MEDIA_TYPE> {
    let kind = media_type(format)?;
    // SAFETY: allocates; checked below.
    let out = unsafe { CoTaskMemAlloc(size_of::<AM_MEDIA_TYPE>()) }.cast::<AM_MEDIA_TYPE>();
    if out.is_null() {
        free_block(&kind);
        return Err(error(E_OUTOFMEMORY));
    }
    // SAFETY: fresh memory of the right size.
    unsafe { out.write(kind) };
    Ok(out)
}

/// The offered formats a caller's media type allows: a null pointer and empty fields allow all.
///
/// # Safety
/// `asked` is null or a media type whose format block is `cbFormat` bytes long.
unsafe fn allowed(asked: *const AM_MEDIA_TYPE) -> Vec<Format> {
    let empty = GUID::zeroed();
    // SAFETY: the caller's promise.
    let Some(asked) = (unsafe { asked.as_ref() }) else {
        return formats().collect();
    };
    if asked.majortype != empty && asked.majortype != MEDIATYPE_Video {
        return Vec::new();
    }
    let mut size = None;
    if asked.formattype == FORMAT_VideoInfo {
        if !asked.pbFormat.is_null() && asked.cbFormat as usize >= size_of::<VIDEOINFOHEADER>() {
            // SAFETY: long enough, checked; read without assuming alignment.
            let header = unsafe { asked.pbFormat.cast::<VIDEOINFOHEADER>().read_unaligned() };
            size = Some((header.bmiHeader.biWidth, header.bmiHeader.biHeight));
        }
    } else if asked.formattype != empty {
        return Vec::new();
    }
    formats()
        .filter(|&f| asked.subtype == empty || asked.subtype == subtype(f))
        .filter(|f| size.is_none_or(|s| s == (f.width as i32, f.height as i32)))
        .collect()
}

#[derive(Clone)]
struct Connection {
    peer: IPin,
    input: IMemInputPin,
    allocator: IMemAllocator,
}

/// Moves free-threaded COM objects into the frame thread.
struct Free<T>(T);
// SAFETY: DirectShow's streaming interfaces are called from a filter's own thread by design.
unsafe impl<T> Send for Free<T> {}

struct Worker {
    stop: Arc<AtomicBool>,
    paused: Arc<AtomicBool>,
    thread: JoinHandle<()>,
}

impl Worker {
    fn halt(self) {
        self.stop.store(true, Ordering::Relaxed);
        let end = Instant::now() + JOIN;
        while !self.thread.is_finished() && Instant::now() < end {
            thread::sleep(Duration::from_millis(5));
        }
        if self.thread.is_finished() {
            let _ = self.thread.join();
        }
    }
}

struct State {
    /// What `IAMStreamConfig` chose, if a program did.
    chosen: Option<Format>,
    connection: Option<(Connection, Format)>,
    run: FILTER_STATE,
    clock: Option<IReferenceClock>,
    /// The filter and its graph, only while it is in one. The graph is not counted, as DirectShow
    /// wants; the filter is, for the pin's sake, until the graph lets it go.
    filter: Option<IBaseFilter>,
    graph: *mut c_void,
    name: [u16; 128],
    worker: Option<Worker>,
}

struct Core {
    state: Mutex<State>,
}

// SAFETY: everything mutable is behind the Mutex, and the COM objects held are free-threaded.
unsafe impl Send for Core {}
unsafe impl Sync for Core {}

impl Core {
    fn stopped(&self) -> Result<()> {
        if lock(&self.state).run == State_Stopped {
            Ok(())
        } else {
            Err(error(VFW_E_NOT_STOPPED))
        }
    }
}

/// UTF-16 with its end, cut to fit.
fn name128(text: &[u16]) -> [u16; 128] {
    let mut out = [0; 128];
    for (to, from) in out[..127].iter_mut().zip(text) {
        *to = *from;
    }
    out
}

fn task_string(text: &str) -> Result<PWSTR> {
    let wide: Vec<u16> = text.encode_utf16().chain([0]).collect();
    // SAFETY: allocates; checked, then filled with exactly that many characters.
    unsafe {
        let out = CoTaskMemAlloc(wide.len() * 2).cast::<u16>();
        if out.is_null() {
            return Err(error(E_OUTOFMEMORY));
        }
        out.copy_from_nonoverlapping(wide.as_ptr(), wide.len());
        Ok(PWSTR(out))
    }
}

/// A new filter, in no graph.
pub fn new() -> IBaseFilter {
    build().0
}

fn build() -> (IBaseFilter, Arc<Core>) {
    let core = Arc::new(Core {
        state: Mutex::new(State {
            chosen: None,
            connection: None,
            run: State_Stopped,
            clock: None,
            filter: None,
            graph: std::ptr::null_mut(),
            name: [0; 128],
            worker: None,
        }),
    });
    let pin: IPin = Pin { core: core.clone() }.into();
    (
        Filter {
            core: core.clone(),
            pin,
        }
        .into(),
        core,
    )
}

#[implement(IBaseFilter, IAMFilterMiscFlags)]
struct Filter {
    core: Arc<Core>,
    pin: IPin,
}

// SAFETY: as `Core`; the pin is one of ours and free-threaded.
unsafe impl Send for Filter {}
unsafe impl Sync for Filter {}

impl IAMFilterMiscFlags_Impl for Filter_Impl {
    fn GetMiscFlags(&self) -> u32 {
        AM_FILTER_MISC_FLAGS_IS_SOURCE.0 as u32
    }
}

impl IPersist_Impl for Filter_Impl {
    fn GetClassID(&self) -> Result<GUID> {
        Ok(FILTER_CLSID)
    }
}

impl IMediaFilter_Impl for Filter_Impl {
    fn Stop(&self) -> Result<()> {
        guard(|| {
            let (allocator, worker) = {
                let mut state = lock(&self.core.state);
                state.run = State_Stopped;
                let allocator = state.connection.as_ref().map(|(c, _)| c.allocator.clone());
                (allocator, state.worker.take())
            };
            // First, so that a thread waiting for a buffer gets an answer.
            if let Some(allocator) = allocator {
                // SAFETY: a live allocator.
                let _ = unsafe { allocator.Decommit() };
            }
            if let Some(worker) = worker {
                worker.halt();
            }
            Ok(())
        })
    }

    fn Pause(&self) -> Result<()> {
        guard(|| {
            let allocator = {
                let mut state = lock(&self.core.state);
                let was = state.run;
                state.run = State_Paused;
                if let Some(worker) = &state.worker {
                    worker.paused.store(true, Ordering::Relaxed);
                }
                state
                    .connection
                    .as_ref()
                    .filter(|_| was == State_Stopped)
                    .map(|(c, _)| c.allocator.clone())
            };
            if let Some(allocator) = allocator {
                // SAFETY: a live allocator.
                unsafe { allocator.Commit()? };
            }
            Ok(())
        })
    }

    fn Run(&self, _start: i64) -> Result<()> {
        guard(|| {
            if lock(&self.core.state).run == State_Stopped {
                self.Pause()?;
            }
            let mut state = lock(&self.core.state);
            state.run = State_Running;
            if let Some(worker) = &state.worker {
                worker.paused.store(false, Ordering::Relaxed);
            } else if let Some((connection, format)) = state.connection.clone() {
                state.worker = Some(spawn(connection, format)?);
            }
            Ok(())
        })
    }

    fn GetState(&self, _milliseconds: u32) -> Result<FILTER_STATE> {
        // A live source would answer VFW_S_CANT_CUE while paused; this binding cannot return a
        // success code together with the state, and programs run the graph without waiting.
        guard(|| Ok(lock(&self.core.state).run))
    }

    fn SetSyncSource(&self, clock: Ref<IReferenceClock>) -> Result<()> {
        guard(|| {
            let old = std::mem::replace(&mut lock(&self.core.state).clock, clock.cloned());
            drop(old);
            Ok(())
        })
    }

    fn GetSyncSource(&self) -> Result<IReferenceClock> {
        // S_FALSE with a null pointer: there is none.
        guard(|| {
            lock(&self.core.state)
                .clock
                .clone()
                .ok_or_else(|| error(S_FALSE))
        })
    }
}

impl IBaseFilter_Impl for Filter_Impl {
    fn EnumPins(&self) -> Result<IEnumPins> {
        guard(|| {
            Ok(Pins {
                pin: self.pin.clone(),
                at: AtomicUsize::new(0),
            }
            .into())
        })
    }

    fn FindPin(&self, id: &PCWSTR) -> Result<IPin> {
        guard(|| {
            // SAFETY: COM's contract makes a non-null one a string with an end.
            if !id.is_null() && unsafe { id.to_string() }.is_ok_and(|id| id == PIN_NAME) {
                Ok(self.pin.clone())
            } else {
                Err(error(VFW_E_NOT_FOUND))
            }
        })
    }

    fn QueryFilterInfo(&self, out: *mut FILTER_INFO) -> Result<()> {
        guard(|| {
            if out.is_null() {
                return Err(error(E_POINTER));
            }
            let state = lock(&self.core.state);
            // SAFETY: a graph is alive for as long as its filters are joined to it.
            let graph = unsafe { IFilterGraph::from_raw_borrowed(&state.graph) }.cloned();
            // SAFETY: the caller's memory for one of these; the graph goes to the caller counted.
            unsafe {
                out.write(FILTER_INFO {
                    achName: state.name,
                    pGraph: ManuallyDrop::new(graph),
                });
            }
            Ok(())
        })
    }

    fn JoinFilterGraph(&self, graph: Ref<IFilterGraph>, name: &PCWSTR) -> Result<()> {
        guard(|| {
            let joined = graph.as_ref().map(|g| g.as_raw());
            // SAFETY: COM's contract makes a non-null name a string with an end.
            let name = if name.is_null() {
                [0; 128]
            } else {
                name128(unsafe { name.as_wide() })
            };
            let me = joined.map(|_| self.to_interface::<IBaseFilter>());
            let old = {
                let mut state = lock(&self.core.state);
                state.graph = joined.unwrap_or(std::ptr::null_mut());
                state.name = name;
                std::mem::replace(&mut state.filter, me)
            };
            drop(old);
            Ok(())
        })
    }

    fn QueryVendorInfo(&self) -> Result<PWSTR> {
        Err(error(E_NOTIMPL))
    }
}

#[implement(IPin, IAMStreamConfig, IKsPropertySet)]
struct Pin {
    core: Arc<Core>,
}

/// The buffers the two pins pass frames in: the other side's allocator, or the standard one.
fn decide_allocator(input: &IMemInputPin, size: i32) -> Result<IMemAllocator> {
    // SAFETY: live objects and plain structures.
    unsafe {
        let mut wanted = input.GetAllocatorRequirements().unwrap_or_default();
        wanted.cBuffers = wanted.cBuffers.max(BUFFERS);
        wanted.cbBuffer = wanted.cbBuffer.max(size);
        wanted.cbAlign = wanted.cbAlign.max(1);
        let take = |allocator: IMemAllocator| -> Result<IMemAllocator> {
            let got = allocator.SetProperties(&wanted)?;
            if got.cbBuffer < size || got.cBuffers < 1 {
                return Err(error(VFW_E_NO_TRANSPORT));
            }
            input.NotifyAllocator(&allocator, false)?;
            Ok(allocator)
        };
        input.GetAllocator().and_then(take).or_else(|_| {
            take(CoCreateInstance(
                &CLSID_MemoryAllocator,
                None,
                CLSCTX_INPROC_SERVER,
            )?)
        })
    }
}

impl Pin_Impl {
    /// Tries one format with the other side, leaving nothing behind when it will not do.
    fn offer(&self, peer: &IPin, format: Format) -> Result<Connection> {
        let kind = media_type(format)?;
        let me: IPin = self.to_interface();
        // SAFETY: live pins and our own media type.
        let taken = unsafe { peer.ReceiveConnection(&me, &kind) };
        free_block(&kind);
        taken?;
        let size = picture::len(format) as i32;
        let agreed = peer.cast::<IMemInputPin>().and_then(|input| {
            let allocator = decide_allocator(&input, size)?;
            Ok(Connection {
                peer: peer.clone(),
                input,
                allocator,
            })
        });
        if agreed.is_err() {
            // SAFETY: the pin that just took us.
            let _ = unsafe { peer.Disconnect() };
        }
        agreed
    }
}

impl IPin_Impl for Pin_Impl {
    fn Connect(&self, receive: Ref<IPin>, asked: *const AM_MEDIA_TYPE) -> Result<()> {
        guard(|| {
            let peer = receive.ok()?.clone();
            self.core.stopped()?;
            let chosen = {
                let state = lock(&self.core.state);
                if state.connection.is_some() {
                    return Err(error(VFW_E_ALREADY_CONNECTED));
                }
                state.chosen
            };
            // SAFETY: COM's contract for this argument is `allowed`'s.
            let offered = unsafe { allowed(asked) };
            let mut last = error(VFW_E_NO_ACCEPTABLE_TYPES);
            for format in offered
                .into_iter()
                .filter(|f| chosen.is_none_or(|c| c == *f))
            {
                match self.offer(&peer, format) {
                    Ok(connection) => {
                        lock(&self.core.state).connection = Some((connection, format));
                        return Ok(());
                    }
                    Err(e) => last = e,
                }
            }
            Err(last)
        })
    }

    fn ReceiveConnection(&self, _from: Ref<IPin>, _kind: *const AM_MEDIA_TYPE) -> Result<()> {
        // An output pin connects; it is not connected to.
        Err(error(E_UNEXPECTED))
    }

    fn Disconnect(&self) -> Result<()> {
        guard(|| {
            self.core.stopped()?;
            let old = lock(&self.core.state).connection.take();
            // S_FALSE: there was none.
            old.map(drop).ok_or_else(|| error(S_FALSE))
        })
    }

    fn ConnectedTo(&self) -> Result<IPin> {
        guard(|| {
            let state = lock(&self.core.state);
            let peer = state.connection.as_ref().map(|(c, _)| c.peer.clone());
            peer.ok_or_else(|| error(VFW_E_NOT_CONNECTED))
        })
    }

    fn ConnectionMediaType(&self, out: *mut AM_MEDIA_TYPE) -> Result<()> {
        guard(|| {
            if out.is_null() {
                return Err(error(E_POINTER));
            }
            let format = lock(&self.core.state).connection.as_ref().map(|(_, f)| *f);
            let Some(format) = format else {
                // SAFETY: the caller's memory for one of these.
                unsafe { out.write_bytes(0, 1) };
                return Err(error(VFW_E_NOT_CONNECTED));
            };
            let kind = media_type(format)?;
            // SAFETY: as above; the format block is now the caller's to free.
            unsafe { out.write(kind) };
            Ok(())
        })
    }

    fn QueryPinInfo(&self, out: *mut PIN_INFO) -> Result<()> {
        guard(|| {
            if out.is_null() {
                return Err(error(E_POINTER));
            }
            let filter = lock(&self.core.state).filter.clone();
            let name: Vec<u16> = PIN_NAME.encode_utf16().collect();
            // SAFETY: the caller's memory for one of these; the filter goes to the caller counted.
            unsafe {
                out.write(PIN_INFO {
                    pFilter: ManuallyDrop::new(filter),
                    dir: PINDIR_OUTPUT,
                    achName: name128(&name),
                });
            }
            Ok(())
        })
    }

    fn QueryDirection(&self) -> Result<PIN_DIRECTION> {
        Ok(PINDIR_OUTPUT)
    }

    fn QueryId(&self) -> Result<PWSTR> {
        guard(|| task_string(PIN_NAME))
    }

    fn QueryAccept(&self, asked: *const AM_MEDIA_TYPE) -> HRESULT {
        // SAFETY: COM's contract for this argument is `allowed`'s.
        let fits = guard(|| Ok(!asked.is_null() && !unsafe { allowed(asked) }.is_empty()));
        match fits {
            Ok(true) => S_OK,
            Ok(false) => S_FALSE,
            Err(e) => e.code(),
        }
    }

    fn EnumMediaTypes(&self) -> Result<IEnumMediaTypes> {
        guard(|| {
            let chosen = lock(&self.core.state).chosen;
            // A chosen format is offered first.
            let mut types: Vec<Format> = formats().collect();
            types.sort_by_key(|&f| Some(f) != chosen);
            Ok(Types {
                types,
                at: AtomicUsize::new(0),
            }
            .into())
        })
    }

    fn QueryInternalConnections(&self, _pins: OutRef<IPin>, _count: *mut u32) -> Result<()> {
        Err(error(E_NOTIMPL))
    }

    fn EndOfStream(&self) -> Result<()> {
        Err(error(E_UNEXPECTED))
    }

    fn BeginFlush(&self) -> Result<()> {
        Err(error(E_UNEXPECTED))
    }

    fn EndFlush(&self) -> Result<()> {
        Err(error(E_UNEXPECTED))
    }

    fn NewSegment(&self, _start: i64, _stop: i64, _rate: f64) -> Result<()> {
        Ok(())
    }
}

impl IAMStreamConfig_Impl for Pin_Impl {
    fn SetFormat(&self, asked: *const AM_MEDIA_TYPE) -> Result<()> {
        guard(|| {
            self.core.stopped()?;
            let chosen = if asked.is_null() {
                None
            } else {
                // SAFETY: COM's contract for this argument is `allowed`'s.
                let fitting = unsafe { allowed(asked) };
                Some(
                    *fitting
                        .first()
                        .ok_or_else(|| error(VFW_E_TYPE_NOT_ACCEPTED))?,
                )
            };
            let mut state = lock(&self.core.state);
            // A connected pin keeps its format: a program sets it before it connects.
            if let (Some(wanted), Some((_, connected))) = (chosen, &state.connection)
                && wanted != *connected
            {
                return Err(error(VFW_E_ALREADY_CONNECTED));
            }
            state.chosen = chosen;
            Ok(())
        })
    }

    fn GetFormat(&self) -> Result<*mut AM_MEDIA_TYPE> {
        guard(|| {
            let state = lock(&self.core.state);
            let format = state
                .connection
                .as_ref()
                .map(|(_, f)| *f)
                .or(state.chosen)
                .or_else(|| formats().next());
            boxed_type(format.ok_or_else(|| error(E_UNEXPECTED))?)
        })
    }

    fn GetNumberOfCapabilities(&self, count: *mut i32, size: *mut i32) -> Result<()> {
        guard(|| {
            if count.is_null() || size.is_null() {
                return Err(error(E_POINTER));
            }
            // SAFETY: checked; the caller's two numbers.
            unsafe {
                *count = formats().count() as i32;
                *size = size_of::<VIDEO_STREAM_CONFIG_CAPS>() as i32;
            }
            Ok(())
        })
    }

    fn GetStreamCaps(
        &self,
        index: i32,
        kind: *mut *mut AM_MEDIA_TYPE,
        caps: *mut u8,
    ) -> Result<()> {
        guard(|| {
            if kind.is_null() || caps.is_null() {
                return Err(error(E_POINTER));
            }
            let format = usize::try_from(index)
                .ok()
                .and_then(|i| formats().nth(i))
                .ok_or_else(|| error(S_FALSE))?;
            let size = SIZE {
                cx: format.width as i32,
                cy: format.height as i32,
            };
            let rate = bits_per_second(format) as i32;
            let filled = VIDEO_STREAM_CONFIG_CAPS {
                guid: FORMAT_VideoInfo,
                InputSize: size,
                MinCroppingSize: size,
                MaxCroppingSize: size,
                MinOutputSize: size,
                MaxOutputSize: size,
                MinFrameInterval: FRAME_100NS,
                MaxFrameInterval: FRAME_100NS,
                MinBitsPerSecond: rate,
                MaxBitsPerSecond: rate,
                ..Default::default()
            };
            // SAFETY: checked; the caller sized `caps` by `GetNumberOfCapabilities`.
            unsafe {
                *kind = boxed_type(format)?;
                caps.cast::<VIDEO_STREAM_CONFIG_CAPS>()
                    .write_unaligned(filled);
            }
            Ok(())
        })
    }
}

/// Programs find the capture pin by its category.
impl IKsPropertySet_Impl for Pin_Impl {
    fn Set(
        &self,
        _set: *const GUID,
        _id: u32,
        _instance: *const c_void,
        _instance_len: u32,
        _data: *const c_void,
        _data_len: u32,
    ) -> Result<()> {
        Err(error(E_NOTIMPL))
    }

    fn Get(
        &self,
        set: *const GUID,
        id: u32,
        _instance: *const c_void,
        _instance_len: u32,
        data: *mut c_void,
        data_len: u32,
        returned: *mut u32,
    ) -> Result<()> {
        guard(|| {
            self.QuerySupported(set, id)?;
            if data.is_null() && returned.is_null() {
                return Err(error(E_POINTER));
            }
            let len = size_of::<GUID>() as u32;
            // SAFETY: each is written only when it is there and, for the data, long enough.
            unsafe {
                if !returned.is_null() {
                    *returned = len;
                }
                if !data.is_null() {
                    if data_len < len {
                        return Err(error(E_UNEXPECTED));
                    }
                    data.cast::<GUID>().write_unaligned(PIN_CATEGORY_CAPTURE);
                }
            }
            Ok(())
        })
    }

    fn QuerySupported(&self, set: *const GUID, id: u32) -> Result<u32> {
        guard(|| {
            // SAFETY: COM's contract makes a non-null one valid.
            let set = unsafe { set.as_ref() }.ok_or_else(|| error(E_POINTER))?;
            if *set != AMPROPSETID_Pin {
                Err(error(E_PROP_SET_UNSUPPORTED))
            } else if id != AMPROPERTY_PIN_CATEGORY.0 as u32 {
                Err(error(E_PROP_ID_UNSUPPORTED))
            } else {
                // KSPROPERTY_SUPPORT_GET
                Ok(1)
            }
        })
    }
}

/// How many of `len` items a `Next` for `wanted` gives from `at`, moving `at` past them.
fn advance(at: &AtomicUsize, len: usize, wanted: usize) -> std::ops::Range<usize> {
    let from = at
        .try_update(Ordering::Relaxed, Ordering::Relaxed, |at| {
            Some(at.saturating_add(wanted).min(len))
        })
        .unwrap_or(len)
        .min(len);
    from..from.saturating_add(wanted).min(len)
}

fn skipped(at: &AtomicUsize, len: usize, wanted: u32) -> Result<()> {
    if advance(at, len, wanted as usize).len() == wanted as usize {
        Ok(())
    } else {
        Err(error(S_FALSE))
    }
}

#[implement(IEnumPins)]
struct Pins {
    pin: IPin,
    at: AtomicUsize,
}

// SAFETY: the pin is one of ours and free-threaded.
unsafe impl Send for Pins {}
unsafe impl Sync for Pins {}

impl IEnumPins_Impl for Pins_Impl {
    fn Next(&self, wanted: u32, out: *mut Option<IPin>, fetched: *mut u32) -> HRESULT {
        if out.is_null() || (fetched.is_null() && wanted != 1) {
            return E_POINTER;
        }
        let given = advance(&self.at, 1, wanted as usize).len();
        // SAFETY: the caller's array of `wanted` empty places, and its count.
        unsafe {
            if given == 1 {
                out.write(Some(self.pin.clone()));
            }
            if !fetched.is_null() {
                *fetched = given as u32;
            }
        }
        if given == wanted as usize {
            S_OK
        } else {
            S_FALSE
        }
    }

    fn Skip(&self, wanted: u32) -> Result<()> {
        skipped(&self.at, 1, wanted)
    }

    fn Reset(&self) -> Result<()> {
        self.at.store(0, Ordering::Relaxed);
        Ok(())
    }

    fn Clone(&self) -> Result<IEnumPins> {
        Ok(Pins {
            pin: self.pin.clone(),
            at: AtomicUsize::new(self.at.load(Ordering::Relaxed)),
        }
        .into())
    }
}

#[implement(IEnumMediaTypes)]
struct Types {
    types: Vec<Format>,
    at: AtomicUsize,
}

impl IEnumMediaTypes_Impl for Types_Impl {
    fn Next(&self, wanted: u32, out: *mut *mut AM_MEDIA_TYPE, fetched: *mut u32) -> HRESULT {
        if out.is_null() || (fetched.is_null() && wanted != 1) {
            return E_POINTER;
        }
        let range = advance(&self.at, self.types.len(), wanted as usize);
        let mut given = 0;
        for &format in &self.types[range] {
            let Ok(kind) = boxed_type(format) else {
                break;
            };
            // SAFETY: the caller's array holds `wanted` places and `given` stays below that.
            unsafe { out.add(given).write(kind) };
            given += 1;
        }
        if !fetched.is_null() {
            // SAFETY: the caller's count.
            unsafe { *fetched = given as u32 };
        }
        if given == wanted as usize {
            S_OK
        } else {
            S_FALSE
        }
    }

    fn Skip(&self, wanted: u32) -> Result<()> {
        skipped(&self.at, self.types.len(), wanted)
    }

    fn Reset(&self) -> Result<()> {
        self.at.store(0, Ordering::Relaxed);
        Ok(())
    }

    fn Clone(&self) -> Result<IEnumMediaTypes> {
        Ok(Types {
            types: self.types.clone(),
            at: AtomicUsize::new(self.at.load(Ordering::Relaxed)),
        }
        .into())
    }
}

/// Where this user's host puts its pictures. `None`, and only the still picture shows, if Windows
/// will not say who the user is.
fn host_feed() -> Option<Feed> {
    let owner = current_user().ok()?;
    Some(Feed {
        name: shared_pipe_name(&owner),
        owner,
        key: [0; KEY_LEN],
    })
}

/// Fills one of the allocator's samples and hands it on. A busy or stopping allocator costs this
/// frame and nothing else.
fn deliver(
    connection: &Connection,
    format: Format,
    frame: &picture::Picture,
    time: i64,
    first: bool,
) -> Result<()> {
    let len = picture::len(format);
    // SAFETY: live objects; the sample's memory is written only within the size it reports.
    unsafe {
        let mut sample = None;
        connection
            .allocator
            .GetBuffer(&mut sample, None, None, AM_GBF_NOWAIT)?;
        let sample: IMediaSample = sample.ok_or_else(|| error(E_UNEXPECTED))?;
        let data = sample.GetPointer()?;
        if data.is_null() || usize::try_from(sample.GetSize()).map_or(true, |size| size < len) {
            return Err(error(E_UNEXPECTED));
        }
        if !picture::render(frame, format, std::slice::from_raw_parts_mut(data, len)) {
            return Err(error(E_UNEXPECTED));
        }
        sample.SetActualDataLength(len as i32)?;
        let end = time.saturating_add(FRAME_100NS);
        sample.SetTime(Some(&time), Some(&end))?;
        sample.SetSyncPoint(true)?;
        sample.SetDiscontinuity(first)?;
        connection.input.Receive(&sample)
    }
}

fn spawn(connection: Connection, format: Format) -> Result<Worker> {
    let stop = Arc::new(AtomicBool::new(false));
    let paused = Arc::new(AtomicBool::new(false));
    let (stopped, held) = (stop.clone(), paused.clone());
    let moved = Free(connection);
    let thread = thread::Builder::new()
        .spawn(move || {
            let moved = moved;
            // SAFETY: this thread's own initialisation, undone below.
            let initialised = unsafe { CoInitializeEx(None, COINIT_MULTITHREADED) }.is_ok();
            let connection = moved.0;
            // A panic ends the pictures and nothing else: the program stays up.
            let _ = guard(|| {
                // The pipe is only open while the graph runs, which is how the host knows.
                let reader = host_feed().map(Reader::start);
                let idle = picture::idle(format.width, format.height);
                let started = Instant::now();
                let (mut due, mut first) = (started, true);
                while !stopped.load(Ordering::Relaxed) {
                    thread::sleep(due.saturating_duration_since(Instant::now()));
                    due = (due + INTERVAL).max(Instant::now());
                    if held.load(Ordering::Relaxed) {
                        continue;
                    }
                    let live = reader.as_ref().and_then(Reader::latest);
                    let time = i64::try_from(started.elapsed().as_nanos() / 100).unwrap_or(0);
                    let frame = live.as_deref().unwrap_or(&idle);
                    if deliver(&connection, format, frame, time, first).is_ok() {
                        first = false;
                    }
                }
                Ok(())
            });
            drop(connection);
            if initialised {
                // SAFETY: matches the initialisation above.
                unsafe { CoUninitialize() };
            }
        })
        .map_err(|_| Error::from_hresult(E_OUTOFMEMORY))?;
    Ok(Worker {
        stop,
        paused,
        thread,
    })
}

#[cfg(test)]
mod tests {
    use windows::Win32::System::Com::IPersist;

    use super::*;

    fn startup() {
        // SAFETY: plain initialisation.
        let _ = unsafe { CoInitializeEx(None, COINIT_MULTITHREADED) };
    }

    fn pin(filter: &IBaseFilter) -> IPin {
        // SAFETY: a live filter and one empty place.
        unsafe {
            let pins = filter.EnumPins().unwrap();
            let mut one = [None];
            let mut got = 0;
            assert_eq!(pins.Next(&mut one, Some(&mut got)), S_OK);
            assert_eq!(got, 1);
            assert_eq!(pins.Next(&mut one, Some(&mut got)), S_FALSE);
            assert_eq!(got, 0);
            pins.Reset().unwrap();
            let again = filter.FindPin(windows::core::w!("Capture")).unwrap();
            assert!(filter.FindPin(windows::core::w!("Other")).is_err());
            again
        }
    }

    #[test]
    fn offers_nv12_and_yuy2_at_both_sizes() {
        startup();
        let pin = pin(&new());
        let config: IAMStreamConfig = pin.cast().unwrap();
        let (mut count, mut size) = (0, 0);
        // SAFETY: live objects; the caps buffer is one structure, as reported.
        unsafe {
            config
                .GetNumberOfCapabilities(&mut count, &mut size)
                .unwrap();
            assert_eq!(count, 4);
            assert_eq!(size as usize, size_of::<VIDEO_STREAM_CONFIG_CAPS>());
            let mut seen = Vec::new();
            for index in 0..count {
                let mut kind = std::ptr::null_mut();
                let mut caps = VIDEO_STREAM_CONFIG_CAPS::default();
                config
                    .GetStreamCaps(index, &mut kind, (&raw mut caps).cast())
                    .unwrap();
                let made = kind.as_ref().expect("a media type");
                let header = made.pbFormat.cast::<VIDEOINFOHEADER>().read_unaligned();
                assert_eq!(header.AvgTimePerFrame, FRAME_100NS);
                assert_eq!(made.lSampleSize, header.bmiHeader.biSizeImage);
                seen.push((
                    made.subtype == MEDIASUBTYPE_YUY2,
                    header.bmiHeader.biWidth,
                    header.bmiHeader.biHeight,
                ));
                // Asked back exactly, the format is taken.
                config.SetFormat(kind).unwrap();
                assert_eq!(allowed(kind).len(), 1);
                assert_eq!(pin.QueryAccept(kind), S_OK);
                free_block(made);
                CoTaskMemFree(Some(kind.cast()));
            }
            assert_eq!(
                seen,
                [
                    (false, 1280, 720),
                    (false, 1920, 1080),
                    (true, 1280, 720),
                    (true, 1920, 1080)
                ]
            );
        }
    }

    #[test]
    fn hostile_media_types_are_refused() {
        // SAFETY: each type's block is as long as it says.
        unsafe {
            assert_eq!(allowed(std::ptr::null()).len(), 4);
            let mut kind = media_type(formats().next().unwrap()).unwrap();
            kind.cbFormat = 8;
            // Too short to hold a size: judged by the subtype alone, never read.
            assert_eq!(allowed(&kind).len(), 2);
            kind.cbFormat = size_of::<VIDEOINFOHEADER>() as u32;
            let mut header = video_header(formats().next().unwrap());
            header.bmiHeader.biWidth = i32::MAX;
            kind.pbFormat
                .cast::<VIDEOINFOHEADER>()
                .write_unaligned(header);
            assert!(allowed(&kind).is_empty());
            kind.formattype = FORMAT_VideoInfo2;
            assert!(allowed(&kind).is_empty());
            kind.majortype = MEDIASUBTYPE_NV12;
            assert!(allowed(&kind).is_empty());
            free_block(&kind);
        }
    }

    #[test]
    fn says_it_is_a_capture_pin() {
        startup();
        let set: IKsPropertySet = pin(&new()).cast().unwrap();
        let (mut category, mut len) = (GUID::zeroed(), 0);
        // SAFETY: a live object and a GUID's worth of room.
        unsafe {
            set.Get(
                &AMPROPSETID_Pin,
                AMPROPERTY_PIN_CATEGORY.0 as u32,
                std::ptr::null(),
                0,
                (&raw mut category).cast(),
                16,
                &mut len,
            )
            .unwrap();
            assert_eq!((category, len), (PIN_CATEGORY_CAPTURE, 16));
            assert!(set.QuerySupported(&AMPROPSETID_Pin, 9).is_err());
        }
    }

    #[test]
    fn a_graph_lets_everything_go() {
        startup();
        let (filter, core) = build();
        // SAFETY: a fresh graph and live objects.
        unsafe {
            assert_eq!(
                filter.cast::<IPersist>().unwrap().GetClassID().unwrap(),
                FILTER_CLSID
            );
            let graph: IGraphBuilder =
                CoCreateInstance(&CLSID_FilterGraph, None, CLSCTX_INPROC_SERVER).unwrap();
            graph
                .AddFilter(&filter, windows::core::w!("Edgepad Camera"))
                .unwrap();
            let pin = pin(&filter);
            let mut info = PIN_INFO::default();
            pin.QueryPinInfo(&mut info).unwrap();
            assert!(info.pFilter.is_some());
            drop(ManuallyDrop::into_inner(info.pFilter));
            let control: IMediaControl = graph.cast().unwrap();
            // Nothing is connected: running and stopping start no thread and never wait.
            control.Run().unwrap();
            control.Stop().unwrap();
            drop((pin, control, graph, filter));
        }
        assert_eq!(
            Arc::strong_count(&core),
            1,
            "the filter or its pin is leaked"
        );
    }
}
