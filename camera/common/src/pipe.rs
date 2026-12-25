//! Overlapped pipe reads and writes that always end: on completion, at the deadline, or when told to stop.

use std::sync::atomic::{AtomicBool, Ordering};
use std::time::{Duration, Instant};

use windows::Win32::Foundation::*;
use windows::Win32::Storage::FileSystem::{ReadFile, WriteFile};
use windows::Win32::System::IO::{CancelIoEx, GetOverlappedResult, OVERLAPPED};
use windows::Win32::System::Threading::{CreateEventW, WaitForSingleObject};
use windows::core::{PCWSTR, Result};

/// A handle that closes itself.
pub struct Handle(pub HANDLE);

// SAFETY: a kernel handle may be used from any thread.
unsafe impl Send for Handle {}

impl Drop for Handle {
    fn drop(&mut self) {
        // SAFETY: this value is the handle's only owner.
        let _ = unsafe { CloseHandle(self.0) };
    }
}

/// Starts one overlapped operation and waits for it. Returns the bytes moved.
pub fn overlapped(
    handle: &Handle,
    timeout: Duration,
    stop: &AtomicBool,
    start: impl FnOnce(*mut OVERLAPPED) -> Result<()>,
) -> Result<u32> {
    // SAFETY: an unnamed manual-reset event.
    let event = Handle(unsafe { CreateEventW(None, true, false, PCWSTR::null())? });
    let mut state = OVERLAPPED {
        hEvent: event.0,
        ..Default::default()
    };
    if let Err(error) = start(&mut state) {
        if error.code() == ERROR_PIPE_CONNECTED.to_hresult() {
            return Ok(0);
        }
        if error.code() != ERROR_IO_PENDING.to_hresult() {
            return Err(error);
        }
    }
    let deadline = Instant::now().checked_add(timeout);
    // SAFETY: `state` and the caller's buffer outlive the operation: every way out of this
    // function first waits for it to finish, cancelled or not.
    unsafe {
        while WaitForSingleObject(event.0, 50) != WAIT_OBJECT_0 {
            if stop.load(Ordering::Relaxed) || deadline.is_some_and(|d| Instant::now() >= d) {
                let _ = CancelIoEx(handle.0, Some(&state));
                break;
            }
        }
        let mut moved = 0;
        GetOverlappedResult(handle.0, &state, &mut moved, true)?;
        Ok(moved)
    }
}

pub fn read_exact(
    handle: &Handle,
    buf: &mut [u8],
    timeout: Duration,
    stop: &AtomicBool,
) -> Result<()> {
    let mut done = 0;
    while done < buf.len() {
        let rest = &mut buf[done..];
        // SAFETY: see `overlapped`.
        let n = overlapped(handle, timeout, stop, |o| unsafe {
            ReadFile(handle.0, Some(rest), None, Some(o))
        })?;
        if n == 0 {
            return Err(ERROR_BROKEN_PIPE.to_hresult().into());
        }
        done += n as usize;
    }
    Ok(())
}

pub fn write_all(
    handle: &Handle,
    mut buf: &[u8],
    timeout: Duration,
    stop: &AtomicBool,
) -> Result<()> {
    while !buf.is_empty() {
        // SAFETY: see `overlapped`.
        let n = overlapped(handle, timeout, stop, |o| unsafe {
            WriteFile(handle.0, Some(buf), None, Some(o))
        })?;
        if n == 0 {
            return Err(ERROR_BROKEN_PIPE.to_hresult().into());
        }
        buf = &buf[n as usize..];
    }
    Ok(())
}
