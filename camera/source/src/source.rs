//! The media source: one colour video stream, live.

use std::ffi::c_void;
use std::sync::Mutex;

use windows::Win32::Foundation::*;
use windows::Win32::Media::KernelStreaming::{
    IKsControl, IKsControl_Impl, KSCAMERAPROFILE_Legacy, KSIDENTIFIER,
};
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::StructuredStorage::PROPVARIANT;
use windows::core::{BOOL, ComObject, GUID, IUnknown, Interface, Ref, Result, implement, w};

use crate::stream::Stream;
use crate::{error, guard, lock, reader::Feed};

const STREAM_ID: u32 = 0;

struct State {
    queue: IMFMediaEventQueue,
    descriptor: IMFPresentationDescriptor,
    attributes: IMFAttributes,
    stream: ComObject<Stream>,
}

// SAFETY: Media Foundation objects are free-threaded; the state is only reached through a Mutex.
unsafe impl Send for State {}

#[implement(IMFMediaSourceEx, IMFGetService, IKsControl, IMFSampleAllocatorControl)]
pub struct MediaSource {
    /// `None` once shut down, which also breaks the source-stream reference cycle.
    state: Mutex<Option<State>>,
}

/// Owns the source for as long as the activation object does.
pub struct Source(ComObject<MediaSource>);

// SAFETY: Media Foundation objects are free-threaded, and everything mutable is behind a Mutex.
unsafe impl Send for Source {}

impl Source {
    pub fn media_source(&self) -> IMFMediaSource {
        self.0.to_interface::<IMFMediaSourceEx>().into()
    }
}

pub fn new(activate: &IMFAttributes, feed: Option<Feed>) -> Result<Source> {
    let stream = ComObject::new(Stream::new(STREAM_ID, feed)?);
    // SAFETY: plain Media Foundation construction with our own values.
    let state = unsafe {
        let mut attributes = None;
        MFCreateAttributes(&mut attributes, 8)?;
        let attributes = attributes.ok_or_else(|| error(E_UNEXPECTED))?;
        activate.CopyAllItems(&attributes)?;

        let profiles = MFCreateSensorProfileCollection()?;
        let legacy = MFCreateSensorProfile(&KSCAMERAPROFILE_Legacy, 0, None)?;
        legacy.AddProfileFilter(STREAM_ID, w!("((RES==;FRT<=30,1;SUT==))"))?;
        profiles.AddProfile(&legacy)?;
        attributes.SetUnknown(&MF_DEVICEMFT_SENSORPROFILE_COLLECTION, &profiles)?;

        let descriptor = MFCreatePresentationDescriptor(Some(&[Some(stream.descriptor()?)]))?;
        // Readers start with the streams that are selected here.
        descriptor.SelectStream(0)?;

        State {
            queue: MFCreateEventQueue()?,
            descriptor,
            attributes,
            stream,
        }
    };
    let source = ComObject::new(MediaSource {
        state: Mutex::new(None),
    });
    state
        .stream
        .set_source(source.to_interface::<IMFMediaSourceEx>().into());
    *lock(&source.state) = Some(state);
    Ok(Source(source))
}

impl MediaSource_Impl {
    fn with<T>(&self, f: impl FnOnce(&State) -> Result<T>) -> Result<T> {
        guard(|| match &*lock(&self.state) {
            Some(state) => f(state),
            None => Err(error(MF_E_SHUTDOWN)),
        })
    }
}

impl IMFMediaEventGenerator_Impl for MediaSource_Impl {
    fn GetEvent(&self, flags: MEDIA_EVENT_GENERATOR_GET_EVENT_FLAGS) -> Result<IMFMediaEvent> {
        // Not under the lock: this call may block until an event is queued.
        let queue = self.with(|s| Ok(s.queue.clone()))?;
        // SAFETY: a live queue.
        guard(|| unsafe { queue.GetEvent(flags.0 as _) })
    }

    fn BeginGetEvent(&self, callback: Ref<IMFAsyncCallback>, state: Ref<IUnknown>) -> Result<()> {
        // SAFETY: a live queue, the caller's own arguments.
        self.with(|s| unsafe { s.queue.BeginGetEvent(callback.as_ref(), state.as_ref()) })
    }

    fn EndGetEvent(&self, result: Ref<IMFAsyncResult>) -> Result<IMFMediaEvent> {
        // SAFETY: as above.
        self.with(|s| unsafe { s.queue.EndGetEvent(result.as_ref()) })
    }

    fn QueueEvent(
        &self,
        kind: u32,
        extended: *const GUID,
        status: windows::core::HRESULT,
        value: *const PROPVARIANT,
    ) -> Result<()> {
        // SAFETY: as above.
        self.with(|s| unsafe { s.queue.QueueEventParamVar(kind, extended, status, value) })
    }
}

impl IMFMediaSource_Impl for MediaSource_Impl {
    fn GetCharacteristics(&self) -> Result<u32> {
        self.with(|_| Ok(MFMEDIASOURCE_IS_LIVE.0 as u32))
    }

    fn CreatePresentationDescriptor(&self) -> Result<IMFPresentationDescriptor> {
        // SAFETY: a live descriptor.
        self.with(|s| unsafe { s.descriptor.Clone() })
    }

    fn Start(
        &self,
        wanted: Ref<IMFPresentationDescriptor>,
        format: *const GUID,
        position: *const PROPVARIANT,
    ) -> Result<()> {
        self.with(|s| {
            let wanted = wanted.ok()?;
            if position.is_null() {
                return Err(error(E_POINTER));
            }
            // SAFETY: COM's contract makes the pointers valid; the descriptors are live.
            unsafe {
                if !format.is_null() && *format != GUID::zeroed() {
                    return Err(error(MF_E_UNSUPPORTED_TIME_FORMAT));
                }
                if wanted.GetStreamDescriptorCount()? != 1 {
                    return Err(error(E_INVALIDARG));
                }
                let mut selected = BOOL::default();
                let mut descriptor = None;
                wanted.GetStreamDescriptorByIndex(0, &mut selected, &mut descriptor)?;
                let descriptor = descriptor.ok_or_else(|| error(E_UNEXPECTED))?;

                if selected.as_bool() {
                    s.descriptor.SelectStream(0)?;
                    let event = if s.stream.running() {
                        MEUpdatedStream
                    } else {
                        MENewStream
                    };
                    // Started before the reader is told of the stream: it may ask for a frame at once.
                    let kind = descriptor.GetMediaTypeHandler()?.GetCurrentMediaType()?;
                    s.stream.start(Some(&kind))?;
                    let stream: IUnknown = s.stream.to_interface();
                    s.queue
                        .QueueEventParamUnk(event.0 as u32, &GUID::zeroed(), S_OK, &stream)?;
                } else {
                    s.descriptor.DeselectStream(0)?;
                    s.stream.stop()?;
                }
                let time = PROPVARIANT::from(MFGetSystemTime());
                s.queue
                    .QueueEventParamVar(MESourceStarted.0 as u32, &GUID::zeroed(), S_OK, &time)
            }
        })
    }

    fn Stop(&self) -> Result<()> {
        self.with(|s| {
            s.stream.stop()?;
            // SAFETY: live objects.
            unsafe {
                s.descriptor.DeselectStream(0)?;
                let time = PROPVARIANT::from(MFGetSystemTime());
                s.queue
                    .QueueEventParamVar(MESourceStopped.0 as u32, &GUID::zeroed(), S_OK, &time)
            }
        })
    }

    fn Pause(&self) -> Result<()> {
        Err(error(MF_E_INVALID_STATE_TRANSITION))
    }

    fn Shutdown(&self) -> Result<()> {
        guard(|| {
            let state = lock(&self.state)
                .take()
                .ok_or_else(|| error(MF_E_SHUTDOWN))?;
            state.stream.shutdown();
            // SAFETY: a live queue.
            unsafe { state.queue.Shutdown() }
        })
    }
}

impl IMFMediaSourceEx_Impl for MediaSource_Impl {
    fn GetSourceAttributes(&self) -> Result<IMFAttributes> {
        self.with(|s| Ok(s.attributes.clone()))
    }

    fn GetStreamAttributes(&self, id: u32) -> Result<IMFAttributes> {
        self.with(|s| {
            if id == STREAM_ID {
                Ok(s.stream.attributes())
            } else {
                Err(error(MF_E_INVALIDSTREAMNUMBER))
            }
        })
    }

    // ponytail: the Frame Server's GPU manager is not used, so frames are plain memory and Windows
    // copies them up. Hand it to the allocator if profiling ever shows that copy.
    fn SetD3DManager(&self, _manager: Ref<IUnknown>) -> Result<()> {
        Ok(())
    }
}

impl IMFGetService_Impl for MediaSource_Impl {
    fn GetService(
        &self,
        _service: *const GUID,
        _iid: *const GUID,
        out: *mut *mut c_void,
    ) -> Result<()> {
        if !out.is_null() {
            // SAFETY: the caller's out pointer.
            unsafe { *out = std::ptr::null_mut() };
        }
        Err(error(MF_E_UNSUPPORTED_SERVICE))
    }
}

impl IMFSampleAllocatorControl_Impl for MediaSource_Impl {
    fn SetDefaultAllocator(&self, id: u32, allocator: Ref<IUnknown>) -> Result<()> {
        self.with(|s| {
            if id != STREAM_ID {
                return Err(error(MF_E_INVALIDSTREAMNUMBER));
            }
            s.stream.set_allocator(allocator.ok()?.cast()?);
            Ok(())
        })
    }

    fn GetAllocatorUsage(
        &self,
        id: u32,
        input: *mut u32,
        usage: *mut MFSampleAllocatorUsage,
    ) -> Result<()> {
        self.with(|_| {
            if id != STREAM_ID {
                return Err(error(MF_E_INVALIDSTREAMNUMBER));
            }
            if input.is_null() || usage.is_null() {
                return Err(error(E_POINTER));
            }
            // SAFETY: checked above.
            unsafe {
                *input = id;
                *usage = MFSampleAllocatorUsage_UsesProvidedAllocator;
            }
            Ok(())
        })
    }
}

/// The camera has no controls, which is what "set not found" tells Windows.
pub fn no_property() -> Result<()> {
    Err(error(ERROR_SET_NOT_FOUND.to_hresult()))
}

impl IKsControl_Impl for MediaSource_Impl {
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
