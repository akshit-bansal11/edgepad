//! Reads the host's frames from its pipe. Everything read here is untrusted: a fixed header, one of
//! two sizes, one bounded buffer, a deadline on every read, and nothing else is ever taken from it.

use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::thread::{self, JoinHandle};
use std::time::Duration;

use edgepad_camera_common::pipe::{Handle, read_exact, write_all};
use edgepad_camera_common::{
    HEADER_LEN, KEY_LEN, STALE_MS, hello, now_ms, parse_header,
};
use windows::Win32::Foundation::*;
use windows::Win32::Security::Authorization::*;
use windows::Win32::Security::*;
use windows::Win32::Storage::FileSystem::*;
use windows::core::{HSTRING, Result};

use crate::picture::Picture;
use crate::{error, guard, lock};

const TIMEOUT: Duration = Duration::from_secs(2);
const RETRY: Duration = Duration::from_millis(250);

#[derive(Clone)]
pub struct Feed {
    pub name: String,
    pub owner: String,
    pub key: [u8; KEY_LEN],
}

/// The picture and when the host pushed it.
type Latest = Arc<Mutex<Option<(Arc<Picture>, u64)>>>;

pub struct Reader {
    latest: Latest,
    stop: Arc<AtomicBool>,
    thread: Option<JoinHandle<()>>,
}

impl Reader {
    pub fn start(feed: Feed) -> Self {
        let latest: Latest = Latest::default();
        let stop = Arc::new(AtomicBool::new(false));
        let (out, stopped) = (latest.clone(), stop.clone());
        let thread = thread::Builder::new().spawn(move || {
            let _ = guard(|| {
                while !stopped.load(Ordering::Relaxed) {
                    // Every failure means the same: no picture for now, try again.
                    let _ = receive(&feed, &out, &stopped);
                    // The pipe is gone: so is its last picture.
                    lock(&out).take();
                    thread::sleep(RETRY);
                }
                Ok(())
            });
        });
        Self {
            latest,
            stop,
            thread: thread.ok(),
        }
    }

    pub fn latest(&self) -> Option<Arc<Picture>> {
        lock(&self.latest)
            .as_ref()
            .filter(|(_, pushed)| now_ms().saturating_sub(*pushed) < STALE_MS)
            .map(|(picture, _)| picture.clone())
    }
}

impl Drop for Reader {
    fn drop(&mut self) {
        self.stop.store(true, Ordering::Relaxed);
        if let Some(thread) = self.thread.take() {
            let _ = thread.join();
        }
    }
}

fn receive(feed: &Feed, latest: &Latest, stop: &AtomicBool) -> Result<()> {
    let pipe = connect(feed)?;
    write_all(&pipe, &hello(&feed.key), TIMEOUT, stop)?;
    while !stop.load(Ordering::Relaxed) {
        let mut head = [0; HEADER_LEN];
        read_exact(&pipe, &mut head, Duration::MAX, stop)?;
        let (width, height, len, pushed) =
            parse_header(&head).ok_or_else(|| error(E_INVALIDARG))?;
        let mut data = vec![0; len];
        read_exact(&pipe, &mut data, TIMEOUT, stop)?;
        let picture = Picture::new(width, height, data).ok_or_else(|| error(E_INVALIDARG))?;
        *lock(latest) = Some((Arc::new(picture), pushed.min(now_ms())));
    }
    Ok(())
}

/// Opens the pipe without letting its server act as this service, and only trusts it if the user
/// the camera belongs to made it.
fn connect(feed: &Feed) -> Result<Handle> {
    let name = HSTRING::from(&feed.name);
    // SAFETY: a name we built; the handle is owned at once.
    let pipe = Handle(unsafe {
        CreateFileW(
            &name,
            // Not GENERIC_WRITE: that asks for the right to create pipe instances too.
            (FILE_GENERIC_READ | FILE_WRITE_DATA).0,
            FILE_SHARE_NONE,
            None,
            OPEN_EXISTING,
            FILE_FLAG_OVERLAPPED | SECURITY_SQOS_PRESENT | SECURITY_ANONYMOUS,
            None,
        )?
    });
    // SAFETY: both SIDs are valid while their owners are, and both are freed after the comparison.
    unsafe {
        let mut want = PSID::default();
        ConvertStringSidToSidW(&HSTRING::from(&feed.owner), &mut want)?;
        let mut owner = PSID::default();
        let mut descriptor = PSECURITY_DESCRIPTOR::default();
        let got = GetSecurityInfo(
            pipe.0,
            SE_KERNEL_OBJECT,
            OWNER_SECURITY_INFORMATION,
            Some(&mut owner),
            None,
            None,
            None,
            Some(&mut descriptor),
        )
        .ok();
        let same = got.and_then(|()| EqualSid(want, owner));
        LocalFree(Some(HLOCAL(want.0)));
        LocalFree(Some(HLOCAL(descriptor.0)));
        same?;
    }
    Ok(pipe)
}
