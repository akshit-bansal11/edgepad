//! The virtual camera itself (Windows 11). Its function is looked up at run time, so that Edgepad
//! still starts on Windows 10, where it does not exist.

use std::ffi::c_void;

use edgepad_camera_common::CLSID_TEXT;
use windows::Win32::Foundation::{E_NOTIMPL, HMODULE};
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::{COINIT_MULTITHREADED, CoInitializeEx};
use windows::Win32::System::LibraryLoader::*;
use windows::core::{BOOL, Error, GUID, HRESULT, HSTRING, Interface, PCWSTR, Result, s, w};

use crate::Feed;

type Create = unsafe extern "system" fn(
    MFVirtualCameraType,
    MFVirtualCameraLifetime,
    MFVirtualCameraAccess,
    PCWSTR,
    PCWSTR,
    *const GUID,
    u32,
    *mut *mut c_void,
) -> HRESULT;
type Supported = unsafe extern "system" fn(MFVirtualCameraType, *mut BOOL) -> HRESULT;

fn sensor_group() -> Result<HMODULE> {
    // SAFETY: a system library, taken only from System32 and never unloaded.
    unsafe { LoadLibraryExW(w!("mfsensorgroup.dll"), None, LOAD_LIBRARY_SEARCH_SYSTEM32) }
}

/// False on Windows 10 and wherever Windows refuses software cameras.
pub fn is_supported() -> bool {
    let Ok(library) = sensor_group() else {
        return false;
    };
    // SAFETY: the signature is the one in mfvirtualcamera.h.
    unsafe {
        let Some(address) = GetProcAddress(library, s!("MFIsVirtualCameraTypeSupported")) else {
            return false;
        };
        let supported: Supported =
            std::mem::transmute::<unsafe extern "system" fn() -> isize, Supported>(address);
        let mut yes = BOOL::default();
        GetProcAddress(library, s!("MFCreateVirtualCamera")).is_some()
            && supported(MFVirtualCameraType_SoftwareCameraSource, &mut yes).is_ok()
            && yes.as_bool()
    }
}

/// A camera of the current user that exists only while this value does.
pub struct VirtualCamera {
    camera: IMFVirtualCamera,
    feed: Feed,
}

// SAFETY: Media Foundation objects are free-threaded, so frames may be pushed from any thread.
unsafe impl Send for VirtualCamera {}
unsafe impl Sync for VirtualCamera {}

impl VirtualCamera {
    /// Needs the source to be installed (`edgepad-camera-setup install`). Windows adds
    /// "Windows Virtual Camera" to `name`.
    pub fn create(name: &str) -> Result<Self> {
        Self::with(name, Feed::new)
    }

    /// As `create`, telling `in_use` when programs start and stop watching.
    pub fn create_watched(
        name: &str,
        in_use: impl Fn(bool) + Send + Sync + 'static,
    ) -> Result<Self> {
        Self::with(name, || Feed::watched(in_use))
    }

    fn with(name: &str, feed: impl FnOnce() -> Result<Feed>) -> Result<Self> {
        if !is_supported() {
            return Err(Error::from_hresult(E_NOTIMPL));
        }
        // SAFETY: repeat initialisation is counted by Windows; a different apartment already chosen
        // by the caller is fine too, so that result is not an error here.
        let _ = unsafe { CoInitializeEx(None, COINIT_MULTITHREADED) };
        // SAFETY: matched by the process ending; MF counts repeats.
        unsafe { MFStartup(MF_VERSION, MFSTARTUP_FULL)? };
        let feed = feed()?;
        let library = sensor_group()?;
        // SAFETY: the signature is the one in mfvirtualcamera.h, and on success the out pointer
        // holds one reference.
        let camera = unsafe {
            let address = GetProcAddress(library, s!("MFCreateVirtualCamera"))
                .ok_or_else(|| Error::from_hresult(E_NOTIMPL))?;
            let create: Create =
                std::mem::transmute::<unsafe extern "system" fn() -> isize, Create>(address);
            let mut raw = std::ptr::null_mut();
            create(
                MFVirtualCameraType_SoftwareCameraSource,
                MFVirtualCameraLifetime_Session,
                MFVirtualCameraAccess_CurrentUser,
                PCWSTR(HSTRING::from(name).as_ptr()),
                PCWSTR(HSTRING::from(CLSID_TEXT).as_ptr()),
                std::ptr::null(),
                0,
                &mut raw,
            )
            .ok()?;
            IMFVirtualCamera::from_raw(raw)
        };
        feed.configure(&camera)?;
        Ok(Self { camera, feed })
    }

    /// Makes the camera appear to other programs.
    pub fn start(&self) -> Result<()> {
        // SAFETY: a live camera, no callback.
        unsafe { self.camera.Start(None) }
    }

    pub fn push_frame(&self, nv12: &[u8], width: u32, height: u32) -> Result<()> {
        self.feed.push_frame(nv12, width, height)
    }

    pub(crate) fn push_owned(&self, nv12: Vec<u8>, width: u32, height: u32) -> Result<()> {
        self.feed.push_owned(nv12, width, height)
    }

    /// Removes the camera. Dropping does the same without saying whether it worked.
    pub fn stop(self) -> Result<()> {
        // SAFETY: a live camera.
        unsafe { self.camera.Remove() }
    }
}

impl Drop for VirtualCamera {
    fn drop(&mut self) {
        // SAFETY: removing twice only returns an error.
        let _ = unsafe { self.camera.Remove() };
    }
}
