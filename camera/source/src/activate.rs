//! The activation object. Windows copies the attributes the host set on the camera onto it.

use std::ffi::c_void;
use std::sync::Mutex;

use edgepad_camera_common::{ATTR_KEY, ATTR_OWNER, CLSID, KEY_LEN, pipe_name};
use windows::Win32::Foundation::*;
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::CoTaskMemFree;
use windows::Win32::System::Com::StructuredStorage::PROPVARIANT;
use windows::core::{BOOL, GUID, IUnknown, Interface, PCWSTR, PWSTR, Ref, Result, implement};

use crate::source::{self, Source};
use crate::{error, guard, lock, reader::Feed};

#[implement(IMFActivate)]
struct Activator {
    attributes: IMFAttributes,
    source: Mutex<Option<Source>>,
}

// SAFETY: Media Foundation objects are free-threaded, and everything mutable is behind a Mutex.
unsafe impl Send for Activator {}
unsafe impl Sync for Activator {}

pub fn new() -> Result<IMFActivate> {
    let mut attributes = None;
    // SAFETY: a fresh attribute store, filled with plain values.
    let attributes = unsafe {
        MFCreateAttributes(&mut attributes, 4)?;
        let attributes = attributes.ok_or_else(|| error(E_UNEXPECTED))?;
        attributes.SetUINT32(&MF_VIRTUALCAMERA_PROVIDE_ASSOCIATED_CAMERA_SOURCES, 1)?;
        attributes.SetGUID(&MFT_TRANSFORM_CLSID_Attribute, &CLSID)?;
        attributes
    };
    Ok(Activator {
        attributes,
        source: Mutex::new(None),
    }
    .into())
}

/// Where the host's pictures are. `None`, and the camera shows its own frame, when unset or malformed.
fn feed(attributes: &IMFAttributes) -> Option<Feed> {
    let mut key = [0; KEY_LEN];
    let mut len = 0;
    let mut text = PWSTR::null();
    let mut chars = 0;
    // SAFETY: the buffers are ours and their sizes are passed with them.
    unsafe {
        attributes
            .GetBlob(&ATTR_KEY, &mut key, Some(&mut len))
            .ok()?;
        attributes
            .GetAllocatedString(&ATTR_OWNER, &mut text, &mut chars)
            .ok()?;
        let owner = text.to_string().ok();
        CoTaskMemFree(Some(text.0.cast()));
        let owner = owner?;
        (len as usize == KEY_LEN).then_some(Feed {
            name: pipe_name(&key),
            owner,
            key,
        })
    }
}

impl IMFActivate_Impl for Activator_Impl {
    fn ActivateObject(&self, iid: *const GUID, out: *mut *mut c_void) -> Result<()> {
        guard(|| {
            if iid.is_null() || out.is_null() {
                return Err(error(E_POINTER));
            }
            let mut slot = lock(&self.source);
            let source = match &mut *slot {
                Some(source) => source,
                empty => empty.insert(source::new(&self.attributes, feed(&self.attributes))?),
            };
            // SAFETY: checked above; COM's contract makes both valid.
            unsafe { source.media_source().query(iid, out).ok() }
        })
    }

    fn ShutdownObject(&self) -> Result<()> {
        Ok(())
    }

    fn DetachObject(&self) -> Result<()> {
        guard(|| {
            lock(&self.source).take();
            Ok(())
        })
    }
}

// IMFActivate is an IMFAttributes, so every method is handed on to a real store.
macro_rules! forward {
    ($($name:ident($($arg:ident: $ty:ty),*) -> $ret:ty = |$a:ident| $call:expr;)*) => {
        impl IMFAttributes_Impl for Activator_Impl {
            $(fn $name(&self, $($arg: $ty),*) -> Result<$ret> {
                guard(|| {
                    let $a = &self.attributes;
                    // SAFETY: the arguments go unchanged to a store with the same contract.
                    unsafe { $call }
                })
            })*
        }
    };
}

macro_rules! raw {
    ($a:ident, $name:ident($($arg:expr),*)) => {
        (Interface::vtable($a).$name)(Interface::as_raw($a), $($arg),*).ok()
    };
}

forward! {
    GetItem(key: *const GUID, value: *mut PROPVARIANT) -> () = |a| raw!(a, GetItem(key, value.cast()));
    GetItemType(key: *const GUID) -> MF_ATTRIBUTE_TYPE = |a| a.GetItemType(key);
    CompareItem(key: *const GUID, value: *const PROPVARIANT) -> BOOL = |a| a.CompareItem(key, value);
    Compare(theirs: Ref<IMFAttributes>, kind: MF_ATTRIBUTES_MATCH_TYPE) -> BOOL = |a| a.Compare(theirs.as_ref(), kind);
    GetUINT32(key: *const GUID) -> u32 = |a| a.GetUINT32(key);
    GetUINT64(key: *const GUID) -> u64 = |a| a.GetUINT64(key);
    GetDouble(key: *const GUID) -> f64 = |a| a.GetDouble(key);
    GetGUID(key: *const GUID) -> GUID = |a| a.GetGUID(key);
    GetStringLength(key: *const GUID) -> u32 = |a| a.GetStringLength(key);
    GetString(key: *const GUID, value: PWSTR, size: u32, len: *mut u32) -> () = |a| raw!(a, GetString(key, value, size, len));
    GetAllocatedString(key: *const GUID, value: *mut PWSTR, len: *mut u32) -> () = |a| a.GetAllocatedString(key, value, len);
    GetBlobSize(key: *const GUID) -> u32 = |a| a.GetBlobSize(key);
    GetBlob(key: *const GUID, buf: *mut u8, size: u32, len: *mut u32) -> () = |a| raw!(a, GetBlob(key, buf, size, len));
    GetAllocatedBlob(key: *const GUID, buf: *mut *mut u8, size: *mut u32) -> () = |a| raw!(a, GetAllocatedBlob(key, buf, size));
    GetUnknown(key: *const GUID, iid: *const GUID, out: *mut *mut c_void) -> () = |a| raw!(a, GetUnknown(key, iid, out));
    SetItem(key: *const GUID, value: *const PROPVARIANT) -> () = |a| a.SetItem(key, value);
    DeleteItem(key: *const GUID) -> () = |a| a.DeleteItem(key);
    DeleteAllItems() -> () = |a| a.DeleteAllItems();
    SetUINT32(key: *const GUID, value: u32) -> () = |a| a.SetUINT32(key, value);
    SetUINT64(key: *const GUID, value: u64) -> () = |a| a.SetUINT64(key, value);
    SetDouble(key: *const GUID, value: f64) -> () = |a| a.SetDouble(key, value);
    SetGUID(key: *const GUID, value: *const GUID) -> () = |a| a.SetGUID(key, value);
    SetString(key: *const GUID, value: &PCWSTR) -> () = |a| a.SetString(key, *value);
    SetBlob(key: *const GUID, buf: *const u8, size: u32) -> () = |a| raw!(a, SetBlob(key, buf, size));
    SetUnknown(key: *const GUID, value: Ref<IUnknown>) -> () = |a| a.SetUnknown(key, value.as_ref());
    LockStore() -> () = |a| a.LockStore();
    UnlockStore() -> () = |a| a.UnlockStore();
    GetCount() -> u32 = |a| a.GetCount();
    GetItemByIndex(index: u32, key: *mut GUID, value: *mut PROPVARIANT) -> () = |a| raw!(a, GetItemByIndex(index, key, value.cast()));
    CopyAllItems(dest: Ref<IMFAttributes>) -> () = |a| a.CopyAllItems(dest.as_ref());
}
