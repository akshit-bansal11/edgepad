//! Edgepad's virtual camera: the media source Windows' Frame Server loads.
//!
//! It runs inside a service, so nothing may panic across COM, and everything that arrives over the
//! pipe is untrusted. The structure follows smourier/VCamSample (MIT, see ../../THIRD-PARTY.md).

mod activate;
mod picture;
mod reader;
mod source;
mod stream;

use std::ffi::c_void;
use std::panic::{AssertUnwindSafe, catch_unwind};
use std::sync::{Mutex, MutexGuard, PoisonError};

use edgepad_camera_common::CLSID;
use windows::Win32::Foundation::*;
use windows::Win32::System::Com::{IClassFactory, IClassFactory_Impl};
use windows::core::{BOOL, Error, GUID, HRESULT, IUnknown, Interface, Ref, Result, implement};

/// Turns a panic into an error before it can reach the caller.
fn guard<T>(f: impl FnOnce() -> Result<T>) -> Result<T> {
    catch_unwind(AssertUnwindSafe(f)).unwrap_or_else(|_| Err(E_UNEXPECTED.into()))
}

fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(PoisonError::into_inner)
}

fn error(code: HRESULT) -> Error {
    Error::from_hresult(code)
}

#[implement(IClassFactory)]
struct Factory;

impl IClassFactory_Impl for Factory_Impl {
    fn CreateInstance(
        &self,
        outer: Ref<IUnknown>,
        iid: *const GUID,
        out: *mut *mut c_void,
    ) -> Result<()> {
        guard(|| {
            if out.is_null() || iid.is_null() {
                return Err(error(E_POINTER));
            }
            // SAFETY: checked above; COM's contract makes both valid for this call.
            unsafe { *out = std::ptr::null_mut() };
            if !outer.is_null() {
                return Err(error(CLASS_E_NOAGGREGATION));
            }
            let activator = activate::new()?;
            // SAFETY: as above.
            unsafe { activator.query(iid, out).ok() }
        })
    }

    fn LockServer(&self, _lock: BOOL) -> Result<()> {
        Ok(())
    }
}

/// # Safety
/// Called by COM, with pointers that are valid for the call.
#[unsafe(no_mangle)]
pub unsafe extern "system" fn DllGetClassObject(
    class: *const GUID,
    iid: *const GUID,
    out: *mut *mut c_void,
) -> HRESULT {
    let result = guard(|| {
        if class.is_null() || iid.is_null() || out.is_null() {
            return Err(error(E_POINTER));
        }
        // SAFETY: checked above; COM's contract makes them valid.
        unsafe {
            *out = std::ptr::null_mut();
            if *class != CLSID {
                return Err(error(CLASS_E_CLASSNOTAVAILABLE));
            }
            let factory: IClassFactory = Factory.into();
            factory.query(iid, out).ok()
        }
    });
    result.map_or_else(|e| e.code(), |()| S_OK)
}

/// Never unloads: worker threads make "is it safe yet" a question not worth getting wrong.
#[unsafe(no_mangle)]
pub extern "system" fn DllCanUnloadNow() -> HRESULT {
    S_FALSE
}
