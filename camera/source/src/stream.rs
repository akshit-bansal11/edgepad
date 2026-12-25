//! The video stream. Requests are answered by one worker thread at the frame rate, never faster:
//! a real camera does not hand out frames as quickly as they are asked for, and encoders rely on that.

use std::ffi::c_void;
use std::sync::Arc;
use std::sync::Mutex;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc::{self, Sender};
use std::thread::{self, JoinHandle};
use std::time::{Duration, Instant};

use edgepad_camera_common::{FPS, FRAME_100NS, SIZES};
use windows::Win32::Foundation::*;
use windows::Win32::Media::KernelStreaming::{
    IKsControl, IKsControl_Impl, KSIDENTIFIER, PINNAME_VIDEO_CAPTURE,
};
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::StructuredStorage::PROPVARIANT;
use windows::core::{GUID, IUnknown, Interface, Ref, Result, implement};

use crate::picture::{self, Format, Pixels};
use crate::reader::{Feed, Reader};
use crate::source::no_property;
use crate::{error, guard, lock};

const INTERVAL: Duration = Duration::from_nanos(1_000_000_000 / FPS as u64);
const POOL: u32 = 10;

/// When the next frame is due. A late caller gets one at once and no burst to catch up.
fn next_due(last: Option<Instant>, now: Instant) -> Instant {
    last.map_or(now, |last| (last + INTERVAL).max(now))
}

/// Sample times must only ever rise.
fn next_time(last: i64, now: i64) -> i64 {
    now.max(last.saturating_add(1))
}

/// What a request carries to the worker, and what the worker needs to answer it.
struct Job(Option<IUnknown>);

struct Worker {
    jobs: Sender<Free<Job>>,
    stop: Arc<AtomicBool>,
    thread: JoinHandle<()>,
}

/// Moves free-threaded COM objects into the worker.
struct Free<T>(T);
// SAFETY: only used for Media Foundation objects, which may be called from any thread.
unsafe impl<T> Send for Free<T> {}

struct State {
    queue: IMFMediaEventQueue,
    source: Option<IMFMediaSource>,
    allocator: Option<IMFVideoSampleAllocator>,
    format: Format,
    state: MF_STREAM_STATE,
    worker: Option<Worker>,
    feed: Option<Feed>,
    shut: bool,
}

// SAFETY: Media Foundation objects are free-threaded; the state is only reached through a Mutex.
unsafe impl Send for State {}
unsafe impl Send for Stream {}
unsafe impl Sync for Stream {}

#[implement(IMFMediaStream2, IKsControl)]
pub struct Stream {
    descriptor: IMFStreamDescriptor,
    attributes: IMFAttributes,
    state: Mutex<State>,
}

fn formats() -> impl Iterator<Item = Format> {
    [Pixels::Nv12, Pixels::Bgra].into_iter().flat_map(|pixels| {
        SIZES.into_iter().map(move |(width, height)| Format {
            pixels,
            width,
            height,
        })
    })
}

fn media_type(format: Format) -> Result<IMFMediaType> {
    let Format {
        pixels,
        width,
        height,
    } = format;
    let (subtype, stride, size) = match pixels {
        Pixels::Nv12 => (MFVideoFormat_NV12, width, width * height * 3 / 2),
        Pixels::Bgra => (MFVideoFormat_RGB32, width * 4, width * height * 4),
    };
    let pair = |a: u32, b: u32| (u64::from(a) << 32) | u64::from(b);
    // SAFETY: a fresh media type, filled with plain values.
    unsafe {
        let kind = MFCreateMediaType()?;
        kind.SetGUID(&MF_MT_MAJOR_TYPE, &MFMediaType_Video)?;
        kind.SetGUID(&MF_MT_SUBTYPE, &subtype)?;
        kind.SetUINT64(&MF_MT_FRAME_SIZE, pair(width, height))?;
        kind.SetUINT64(&MF_MT_FRAME_RATE, pair(FPS, 1))?;
        kind.SetUINT64(&MF_MT_PIXEL_ASPECT_RATIO, pair(1, 1))?;
        kind.SetUINT32(&MF_MT_INTERLACE_MODE, MFVideoInterlace_Progressive.0 as u32)?;
        kind.SetUINT32(&MF_MT_ALL_SAMPLES_INDEPENDENT, 1)?;
        kind.SetUINT32(&MF_MT_FIXED_SIZE_SAMPLES, 1)?;
        kind.SetUINT32(&MF_MT_SAMPLE_SIZE, size)?;
        kind.SetUINT32(&MF_MT_DEFAULT_STRIDE, stride)?;
        kind.SetUINT32(&MF_MT_AVG_BITRATE, size.saturating_mul(8 * FPS))?;
        if pixels == Pixels::Nv12 {
            kind.SetUINT32(&MF_MT_YUV_MATRIX, MFVideoTransferMatrix_BT709.0 as u32)?;
            kind.SetUINT32(&MF_MT_VIDEO_NOMINAL_RANGE, MFNominalRange_16_235.0 as u32)?;
        }
        Ok(kind)
    }
}

/// The format a media type asks for, only if it is one this camera offered.
fn format_of(kind: &IMFMediaType) -> Result<Format> {
    // SAFETY: a live media type.
    let (subtype, size) = unsafe {
        (
            kind.GetGUID(&MF_MT_SUBTYPE)?,
            kind.GetUINT64(&MF_MT_FRAME_SIZE)?,
        )
    };
    let pixels = if subtype == MFVideoFormat_NV12 {
        Pixels::Nv12
    } else if subtype == MFVideoFormat_RGB32 {
        Pixels::Bgra
    } else {
        return Err(error(MF_E_INVALIDMEDIATYPE));
    };
    formats()
        .find(|f| f.pixels == pixels && (u64::from(f.width) << 32 | u64::from(f.height)) == size)
        .ok_or_else(|| error(MF_E_INVALIDMEDIATYPE))
}

impl Stream {
    pub fn new(id: u32, feed: Option<Feed>) -> Result<Self> {
        let types = formats()
            .map(|f| media_type(f).map(Some))
            .collect::<Result<Vec<_>>>()?;
        // SAFETY: plain Media Foundation construction with our own values.
        unsafe {
            let descriptor = MFCreateStreamDescriptor(id, &types)?;
            let first = types[0].as_ref().ok_or_else(|| error(E_UNEXPECTED))?;
            descriptor
                .GetMediaTypeHandler()?
                .SetCurrentMediaType(first)?;

            let mut attributes = None;
            MFCreateAttributes(&mut attributes, 4)?;
            let attributes = attributes.ok_or_else(|| error(E_UNEXPECTED))?;
            attributes.SetGUID(&MF_DEVICESTREAM_STREAM_CATEGORY, &PINNAME_VIDEO_CAPTURE)?;
            attributes.SetUINT32(&MF_DEVICESTREAM_STREAM_ID, id)?;
            attributes.SetUINT32(&MF_DEVICESTREAM_FRAMESERVER_SHARED, 1)?;
            attributes.SetUINT32(
                &MF_DEVICESTREAM_ATTRIBUTE_FRAMESOURCE_TYPES,
                MFFrameSourceTypes_Color.0 as u32,
            )?;

            Ok(Self {
                descriptor,
                attributes,
                state: Mutex::new(State {
                    queue: MFCreateEventQueue()?,
                    source: None,
                    allocator: None,
                    format: formats().next().ok_or_else(|| error(E_UNEXPECTED))?,
                    state: MF_STREAM_STATE_STOPPED,
                    worker: None,
                    feed,
                    shut: false,
                }),
            })
        }
    }

    pub fn descriptor(&self) -> Result<IMFStreamDescriptor> {
        Ok(self.descriptor.clone())
    }

    pub fn attributes(&self) -> IMFAttributes {
        self.attributes.clone()
    }

    pub fn set_source(&self, source: IMFMediaSource) {
        lock(&self.state).source = Some(source);
    }

    pub fn set_allocator(&self, allocator: IMFVideoSampleAllocator) {
        lock(&self.state).allocator = Some(allocator);
    }

    pub fn running(&self) -> bool {
        lock(&self.state).state != MF_STREAM_STATE_STOPPED
    }

    pub fn start(&self, kind: Option<&IMFMediaType>) -> Result<()> {
        eprintln!("TRACE start");
        let mut state = lock(&self.state);
        if state.shut {
            return Err(error(MF_E_SHUTDOWN));
        }
        halt(&mut state);
        if let Some(kind) = kind {
            state.format = format_of(kind)?;
        }
        let kind = media_type(state.format)?;
        let allocator = match &state.allocator {
            Some(allocator) => allocator.clone(),
            None => own_allocator()?,
        };
        // SAFETY: live objects.
        unsafe {
            let _ = allocator.UninitializeSampleAllocator();
            allocator.InitializeSampleAllocator(POOL, &kind)?;
        }
        eprintln!("TRACE allocator ready");
        state.worker = Some(spawn(
            state.queue.clone(),
            allocator,
            state.format,
            state.feed.clone(),
        )?);
        state.state = MF_STREAM_STATE_RUNNING;
        // SAFETY: a live queue.
        unsafe {
            state.queue.QueueEventParamVar(
                MEStreamStarted.0 as u32,
                &GUID::zeroed(),
                S_OK,
                &PROPVARIANT::default(),
            )
        }
    }

    pub fn stop(&self) -> Result<()> {
        eprintln!("TRACE stop");
        let mut state = lock(&self.state);
        if state.shut {
            return Err(error(MF_E_SHUTDOWN));
        }
        halt(&mut state);
        state.state = MF_STREAM_STATE_STOPPED;
        // SAFETY: a live queue.
        unsafe {
            state.queue.QueueEventParamVar(
                MEStreamStopped.0 as u32,
                &GUID::zeroed(),
                S_OK,
                &PROPVARIANT::default(),
            )
        }
    }

    pub fn shutdown(&self) {
        let mut state = lock(&self.state);
        halt(&mut state);
        state.shut = true;
        state.source = None;
        state.allocator = None;
        // SAFETY: a live queue.
        let _ = unsafe { state.queue.Shutdown() };
    }
}

fn halt(state: &mut State) {
    if let Some(Worker { jobs, stop, thread }) = state.worker.take() {
        stop.store(true, Ordering::Relaxed);
        drop(jobs);
        let _ = thread.join();
    }
}

/// For a caller that loads the source without the Frame Server, which hands one over itself.
fn own_allocator() -> Result<IMFVideoSampleAllocator> {
    let mut raw: *mut c_void = std::ptr::null_mut();
    // SAFETY: on success `raw` holds one reference to the interface asked for.
    unsafe {
        MFCreateVideoSampleAllocatorEx(&IMFVideoSampleAllocator::IID, &mut raw)?;
        Ok(IMFVideoSampleAllocator::from_raw(raw))
    }
}

fn spawn(
    queue: IMFMediaEventQueue,
    allocator: IMFVideoSampleAllocator,
    format: Format,
    feed: Option<Feed>,
) -> Result<Worker> {
    let (jobs, requests) = mpsc::channel::<Free<Job>>();
    let stop = Arc::new(AtomicBool::new(false));
    let stopped = stop.clone();
    let moved = Free((queue, allocator));
    let thread = thread::Builder::new()
        .spawn(move || {
            let moved = moved;
            let (queue, allocator) = moved.0;
            // A panic ends this worker and nothing else: the service stays up.
            let _ = guard(|| {
                // The pipe is only open while somebody is watching.
                let reader = feed.map(Reader::start);
                let idle = picture::idle(format.width, format.height);
                let (mut due, mut time) = (None, 0);
                for Free(Job(token)) in requests {
                    if stopped.load(Ordering::Relaxed) {
                        break;
                    }
                    let at = next_due(due, Instant::now());
                    thread::sleep(at.saturating_duration_since(Instant::now()));
                    due = Some(at);
                    let live = reader.as_ref().and_then(Reader::latest);
                    let picture = live.as_deref().unwrap_or(&idle);
                    // SAFETY: live objects. A consumer holding every sample of the pool is waited for.
                    let sample = loop {
                        match unsafe { allocator.AllocateSample() } {
                            Ok(sample) => break sample,
                            Err(e)
                                if e.code() == MF_E_SAMPLEALLOCATOR_EMPTY
                                    && !stopped.load(Ordering::Relaxed) =>
                            {
                                thread::sleep(Duration::from_millis(5));
                            }
                            Err(e) => return Err(e),
                        }
                    };
                    eprintln!("TRACE allocated");
                    picture::write(&sample, format, picture)?;
                    eprintln!("TRACE written");
                    // SAFETY: live objects, our own sample.
                    unsafe {
                        time = next_time(time, MFGetSystemTime());
                        sample.SetSampleTime(time)?;
                        sample.SetSampleDuration(FRAME_100NS)?;
                        if let Some(token) = &token {
                            sample.SetUnknown(&MFSampleExtension_Token, token)?;
                        }
                        queue.QueueEventParamUnk(
                            MEMediaSample.0 as u32,
                            &GUID::zeroed(),
                            S_OK,
                            &sample,
                        )?;
                    }
                }
                Ok(())
            })
            .map_err(|e| {
                eprintln!("TRACE worker failed: {e:?}");
                // The reader of the camera is told, instead of waiting for frames that never come.
                // SAFETY: a live or shut down queue; either is fine to call.
                unsafe {
                    queue.QueueEventParamVar(
                        MEError.0 as u32,
                        &GUID::zeroed(),
                        e.code(),
                        &PROPVARIANT::default(),
                    )
                }
            });
        })
        .map_err(|_| error(E_OUTOFMEMORY))?;
    Ok(Worker { jobs, stop, thread })
}

impl IMFMediaEventGenerator_Impl for Stream_Impl {
    fn GetEvent(&self, flags: MEDIA_EVENT_GENERATOR_GET_EVENT_FLAGS) -> Result<IMFMediaEvent> {
        // Not under the lock: this call may block until an event is queued.
        let queue = lock(&self.state).queue.clone();
        // SAFETY: a live or shut down queue.
        guard(|| unsafe { queue.GetEvent(flags.0 as _) })
    }

    fn BeginGetEvent(&self, callback: Ref<IMFAsyncCallback>, punk: Ref<IUnknown>) -> Result<()> {
        // SAFETY: as above; a shut down queue answers MF_E_SHUTDOWN itself.
        guard(|| unsafe {
            lock(&self.state)
                .queue
                .BeginGetEvent(callback.as_ref(), punk.as_ref())
        })
    }

    fn EndGetEvent(&self, result: Ref<IMFAsyncResult>) -> Result<IMFMediaEvent> {
        // SAFETY: as above.
        guard(|| unsafe { lock(&self.state).queue.EndGetEvent(result.as_ref()) })
    }

    fn QueueEvent(
        &self,
        kind: u32,
        extended: *const GUID,
        status: windows::core::HRESULT,
        value: *const PROPVARIANT,
    ) -> Result<()> {
        // SAFETY: as above.
        guard(|| unsafe {
            lock(&self.state)
                .queue
                .QueueEventParamVar(kind, extended, status, value)
        })
    }
}

impl IMFMediaStream_Impl for Stream_Impl {
    fn GetMediaSource(&self) -> Result<IMFMediaSource> {
        guard(|| {
            lock(&self.state)
                .source
                .clone()
                .ok_or_else(|| error(MF_E_SHUTDOWN))
        })
    }

    fn GetStreamDescriptor(&self) -> Result<IMFStreamDescriptor> {
        guard(|| self.descriptor())
    }

    fn RequestSample(&self, token: Ref<IUnknown>) -> Result<()> {
        guard(|| {
            let state = lock(&self.state);
            if state.shut {
                return Err(error(MF_E_SHUTDOWN));
            }
            let worker = state
                .worker
                .as_ref()
                .ok_or_else(|| error(MF_E_INVALIDREQUEST))?;
            worker
                .jobs
                .send(Free(Job(token.cloned())))
                .map_err(|_| error(MF_E_INVALIDREQUEST))
        })
    }
}

impl IMFMediaStream2_Impl for Stream_Impl {
    fn SetStreamState(&self, wanted: MF_STREAM_STATE) -> Result<()> {
        guard(|| {
            let now = lock(&self.state).state;
            if wanted == now {
                return Ok(());
            }
            if wanted == MF_STREAM_STATE_RUNNING {
                self.start(None)
            } else if wanted == MF_STREAM_STATE_STOPPED {
                self.stop()
            } else if wanted == MF_STREAM_STATE_PAUSED && now == MF_STREAM_STATE_RUNNING {
                lock(&self.state).state = wanted;
                Ok(())
            } else {
                Err(error(MF_E_INVALID_STATE_TRANSITION))
            }
        })
    }

    fn GetStreamState(&self) -> Result<MF_STREAM_STATE> {
        guard(|| Ok(lock(&self.state).state))
    }
}

impl IKsControl_Impl for Stream_Impl {
    fn KsProperty(
        &self,
        _: *const KSIDENTIFIER,
        _: u32,
        _: *mut c_void,
        _: u32,
        _: *mut u32,
    ) -> Result<()> {
        no_property()
    }

    fn KsMethod(
        &self,
        _: *const KSIDENTIFIER,
        _: u32,
        _: *mut c_void,
        _: u32,
        _: *mut u32,
    ) -> Result<()> {
        no_property()
    }

    fn KsEvent(
        &self,
        _: *const KSIDENTIFIER,
        _: u32,
        _: *mut c_void,
        _: u32,
        _: *mut u32,
    ) -> Result<()> {
        no_property()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sample_times_only_rise() {
        assert_eq!(next_time(0, 100), 100);
        assert_eq!(next_time(100, 100), 101);
        assert_eq!(next_time(500, 100), 501);
    }

    #[test]
    fn frames_are_paced_and_a_late_caller_gets_no_burst() {
        let start = Instant::now();
        assert_eq!(next_due(None, start), start);
        assert_eq!(next_due(Some(start), start), start + INTERVAL);
        let late = start + INTERVAL * 10;
        assert_eq!(next_due(Some(start), late), late);
    }

    #[test]
    fn offers_nv12_first_at_both_sizes_and_rgb32() {
        let all: Vec<_> = formats().collect();
        assert_eq!(all.len(), 4);
        assert!(
            all[0]
                == Format {
                    pixels: Pixels::Nv12,
                    width: 1280,
                    height: 720
                }
        );
        for format in all {
            assert!(format_of(&media_type(format).unwrap()).unwrap() == format);
        }
    }
}
