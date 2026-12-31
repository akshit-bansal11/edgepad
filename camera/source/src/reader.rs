//! Reads the host's frames from its pipe. Everything read here is untrusted: a fixed header, one of
//! two sizes, one bounded buffer, a deadline on every read, and nothing else is ever taken from it.

use std::mem::offset_of;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::thread::{self, JoinHandle};
use std::time::Duration;

use edgepad_camera_common::pipe::{Handle, read_exact, write_all};
use edgepad_camera_common::{
    HEADER_LEN, KEY_LEN, PIPE_LEVEL, STALE_MS, hello, now_ms, parse_header,
};
use windows::Win32::Foundation::*;
use windows::Win32::Security::Authorization::*;
use windows::Win32::Security::*;
use windows::Win32::Storage::FileSystem::*;
use windows::core::{HSTRING, PWSTR, Result};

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

/// The integrity level a pipe's label gives it, or `None` when it carries no label.
fn level(pipe: &Handle) -> Result<Option<u32>> {
    let mut list: *mut ACL = std::ptr::null_mut();
    let mut descriptor = PSECURITY_DESCRIPTOR::default();
    // SAFETY: the list points into the descriptor, which is freed after the last use; each entry is
    // read only after its kind is known, and the SID runs on past `SidStart`.
    unsafe {
        GetSecurityInfo(
            pipe.0,
            SE_KERNEL_OBJECT,
            LABEL_SECURITY_INFORMATION,
            None,
            None,
            None,
            Some(&mut list),
            Some(&mut descriptor),
        )
        .ok()?;
        let mut found = None;
        let count = list.as_ref().map_or(0, |list| u32::from(list.AceCount));
        for index in 0..count {
            let mut entry: *mut std::ffi::c_void = std::ptr::null_mut();
            if GetAce(list, index, &mut entry).is_err() {
                continue;
            }
            let Some(header) = entry.cast::<ACE_HEADER>().as_ref() else {
                continue;
            };
            // SYSTEM_MANDATORY_LABEL_ACE_TYPE, laid out as an allowing entry is.
            if header.AceType != 0x11 {
                continue;
            }
            let sid = PSID(entry.byte_add(offset_of!(ACCESS_ALLOWED_ACE, SidStart)));
            let mut text = PWSTR::null();
            if ConvertSidToStringSidW(sid, &mut text).is_ok() {
                // S-1-16-<level>
                found = text
                    .to_string()
                    .ok()
                    .and_then(|sid| sid.strip_prefix("S-1-16-")?.parse().ok());
                LocalFree(Some(HLOCAL(text.0.cast())));
            }
        }
        LocalFree(Some(HLOCAL(descriptor.0)));
        Ok(found)
    }
}

/// Opens the pipe without letting its server act as the reader (anonymous, the least there is), and
/// only trusts it if the user the camera belongs to made it, at medium integrity or above: a
/// sandboxed program of the same user has the same SID, but cannot label a pipe that high.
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
    // No label is refused too: the host always sets one.
    if level(&pipe)?.is_none_or(|level| level < PIPE_LEVEL) {
        return Err(error(E_ACCESSDENIED));
    }
    Ok(pipe)
}

#[cfg(test)]
mod tests {
    use edgepad_camera_common::{PIPE_LABEL, current_user, shared_pipe_name};
    use windows::Win32::System::Pipes::{CreateNamedPipeW, PIPE_TYPE_BYTE};

    use super::*;

    /// A pipe of this user's, under a name of its own, with `label` in its descriptor.
    fn served(name: &str, owner: &str, label: &str) -> Handle {
        let sddl = HSTRING::from(format!("O:{owner}D:P(A;;FA;;;{owner}){label}"));
        let mut descriptor = PSECURITY_DESCRIPTOR::default();
        // SAFETY: the descriptor and name outlive the calls; the descriptor is freed after.
        unsafe {
            ConvertStringSecurityDescriptorToSecurityDescriptorW(
                &sddl,
                SDDL_REVISION_1,
                &mut descriptor,
                None,
            )
            .unwrap();
            let security = SECURITY_ATTRIBUTES {
                nLength: size_of::<SECURITY_ATTRIBUTES>() as u32,
                lpSecurityDescriptor: descriptor.0,
                bInheritHandle: false.into(),
            };
            let pipe = CreateNamedPipeW(
                &HSTRING::from(name),
                PIPE_ACCESS_DUPLEX,
                PIPE_TYPE_BYTE,
                1,
                64,
                64,
                0,
                Some(&security),
            );
            LocalFree(Some(HLOCAL(descriptor.0)));
            assert!(
                !pipe.is_invalid(),
                "{}",
                windows::core::Error::from_thread()
            );
            Handle(pipe)
        }
    }

    #[test]
    fn only_a_pipe_labelled_medium_or_above_is_trusted() {
        let owner = current_user().unwrap();
        for (case, label, trusted) in [
            ("host", PIPE_LABEL, true),
            ("low", "S:(ML;;NW;;;LW)", false),
            ("unlabelled", "", false),
        ] {
            let name = format!("{}-test-{case}", shared_pipe_name(&owner));
            let _server = served(&name, &owner, label);
            let feed = Feed {
                name,
                owner: owner.clone(),
                key: [0; KEY_LEN],
            };
            assert_eq!(connect(&feed).is_ok(), trusted, "{case}");
        }
    }
}
