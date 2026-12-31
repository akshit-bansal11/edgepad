//! The pipe the camera reads from. For the media source only this user and Local Service can open it,
//! and the source must also know a password that travels with the camera's attributes. For the
//! DirectShow filter, which runs inside the watching program, only this user can, and no program
//! below this user's integrity level (a sandboxed one) in either direction.

use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Condvar, Mutex, MutexGuard, PoisonError};
use std::thread::{self, JoinHandle};
use std::time::Duration;

use edgepad_camera_common::pipe::{Handle, overlapped, read_exact, write_all};
use edgepad_camera_common::{
    ATTR_KEY, ATTR_OWNER, HEADER_LEN, HELLO_LEN, KEY_LEN, PIPE_LABEL, SIZES, current_user, header,
    hello_matches, now_ms, nv12_len, pipe_name, shared_pipe_name,
};
use windows::Win32::Foundation::*;
use windows::Win32::Media::MediaFoundation::IMFAttributes;
use windows::Win32::Security::Authorization::*;
use windows::Win32::Security::Cryptography::*;
use windows::Win32::Security::*;
use windows::Win32::Storage::FileSystem::*;
use windows::Win32::System::Pipes::*;
use windows::core::{Error, HSTRING, Result};

/// How many readers can be connected at once.
const READERS: u32 = 8;
const TIMEOUT: Duration = Duration::from_secs(2);

#[derive(Default)]
struct Slot {
    number: u64,
    frame: Option<Arc<([u8; HEADER_LEN], Vec<u8>)>>,
}

type InUse = Box<dyn Fn(bool) + Send + Sync>;

#[derive(Default)]
struct Shared {
    slot: Mutex<Slot>,
    arrived: Condvar,
    stop: AtomicBool,
    /// How many readers are connected, and who wants to know when that starts or stops.
    watchers: Mutex<usize>,
    in_use: Option<InUse>,
}

impl Shared {
    /// Counts a reader in or out; the lock also keeps the news in order.
    fn watch(&self, joined: bool) {
        let mut watchers = self.watchers.lock().unwrap_or_else(PoisonError::into_inner);
        let before = *watchers;
        *watchers = if joined { before + 1 } else { before - 1 };
        if (before == 0 || *watchers == 0)
            && let Some(tell) = &self.in_use
        {
            tell(joined);
        }
    }

    fn slot(&self) -> MutexGuard<'_, Slot> {
        self.slot.lock().unwrap_or_else(PoisonError::into_inner)
    }
}

/// Serves pushed frames until dropped.
pub struct Feed {
    owner: String,
    key: [u8; KEY_LEN],
    shared: Arc<Shared>,
    threads: Vec<JoinHandle<()>>,
}

impl Feed {
    pub fn new() -> Result<Self> {
        Self::open(None, false)
    }

    /// The feed the DirectShow filter finds by itself. `in_use` as in `watched`.
    pub fn shared(in_use: impl Fn(bool) + Send + Sync + 'static) -> Result<Self> {
        Self::open(Some(Box::new(in_use)), true)
    }

    /// As `new`, and `in_use` is told when the first reader connects and when the last one leaves.
    pub fn watched(in_use: impl Fn(bool) + Send + Sync + 'static) -> Result<Self> {
        Self::open(Some(Box::new(in_use)), false)
    }

    fn open(in_use: Option<InUse>, shared: bool) -> Result<Self> {
        let owner = current_user()?;
        let mut key = [0; KEY_LEN];
        let (name, sddl) = if shared {
            // The filter has nobody to tell it a password, so the key stays zero.
            let sddl = format!("O:{owner}D:P(A;;FA;;;{owner}){PIPE_LABEL}");
            (shared_pipe_name(&owner), sddl)
        } else {
            // SAFETY: fills the buffer it is given.
            unsafe { BCryptGenRandom(None, &mut key, BCRYPT_USE_SYSTEM_PREFERRED_RNG).ok()? };
            // Owner and full access: this user. Local Service: read and write, not create an
            // instance. Nobody else, and nothing inherited.
            let sddl = format!("O:{owner}D:P(A;;FA;;;{owner})(A;;0x12018b;;;LS){PIPE_LABEL}");
            (pipe_name(&key), sddl)
        };
        let sddl = HSTRING::from(sddl);
        let mut descriptor = PSECURITY_DESCRIPTOR::default();
        // SAFETY: the descriptor is freed once the pipes exist, which copy it.
        unsafe {
            ConvertStringSecurityDescriptorToSecurityDescriptorW(
                &sddl,
                SDDL_REVISION_1,
                &mut descriptor,
                None,
            )?;
        }
        let pipes = create_pipes(&HSTRING::from(name), descriptor);
        // SAFETY: allocated by the conversion above.
        unsafe { LocalFree(Some(HLOCAL(descriptor.0))) };

        let shared = Arc::new(Shared {
            in_use,
            ..Default::default()
        });
        let mut feed = Self {
            owner,
            key,
            shared,
            threads: Vec::new(),
        };
        for pipe in pipes? {
            let shared = feed.shared.clone();
            let thread = thread::Builder::new()
                .spawn(move || serve(&pipe, &key, &shared))
                .map_err(|_| Error::from_hresult(E_OUTOFMEMORY))?;
            feed.threads.push(thread);
        }
        Ok(feed)
    }

    /// Hands an NV12 picture, 1280x720 or 1920x1080, to everyone watching. Never blocks on them.
    pub fn push_frame(&self, nv12: &[u8], width: u32, height: u32) -> Result<()> {
        self.push_owned(nv12.to_vec(), width, height)
    }

    /// As `push_frame`, keeping the picture it is given: no copy.
    pub(crate) fn push_owned(&self, nv12: Vec<u8>, width: u32, height: u32) -> Result<()> {
        if !SIZES.contains(&(width, height)) || nv12.len() != nv12_len(width, height) {
            return Err(Error::from_hresult(E_INVALIDARG));
        }
        let frame = Arc::new((header(width, height, now_ms()), nv12));
        let mut slot = self.shared.slot();
        slot.number += 1;
        slot.frame = Some(frame);
        self.shared.arrived.notify_all();
        Ok(())
    }

    /// Tells the camera's source, through the camera's attributes, where this feed is.
    pub fn configure(&self, camera: &IMFAttributes) -> Result<()> {
        // SAFETY: plain values.
        unsafe {
            camera.SetString(&ATTR_OWNER, &HSTRING::from(&self.owner))?;
            camera.SetBlob(&ATTR_KEY, &self.key)
        }
    }
}

impl Drop for Feed {
    fn drop(&mut self) {
        self.shared.stop.store(true, Ordering::Relaxed);
        self.shared.arrived.notify_all();
        for thread in self.threads.drain(..) {
            let _ = thread.join();
        }
        // The last picture does not stay in memory.
        if let Some(frame) = self.shared.slot().frame.take()
            && let Some((_, mut pixels)) = Arc::into_inner(frame)
        {
            pixels.fill(0);
            std::hint::black_box(&pixels);
        }
    }
}

const TAKEN: &str = "another program already has the camera's pipe name";

/// All instances up front, the first refusing a name somebody else already holds.
fn create_pipes(name: &HSTRING, descriptor: PSECURITY_DESCRIPTOR) -> Result<Vec<Handle>> {
    let security = SECURITY_ATTRIBUTES {
        nLength: size_of::<SECURITY_ATTRIBUTES>() as u32,
        lpSecurityDescriptor: descriptor.0,
        bInheritHandle: false.into(),
    };
    (0..READERS)
        .map(|index| {
            let mut mode = PIPE_ACCESS_DUPLEX | FILE_FLAG_OVERLAPPED;
            if index == 0 {
                mode |= FILE_FLAG_FIRST_PIPE_INSTANCE;
            }
            // SAFETY: the name and attributes outlive the call.
            let handle = unsafe {
                CreateNamedPipeW(
                    name,
                    mode,
                    PIPE_TYPE_BYTE | PIPE_WAIT | PIPE_REJECT_REMOTE_CLIENTS,
                    READERS,
                    1 << 20,
                    HELLO_LEN as u32,
                    0,
                    Some(&security),
                )
            };
            if !handle.is_invalid() {
                return Ok(Handle(handle));
            }
            let error = Error::from_thread();
            // For the first instance of a name somebody already has, Windows answers busy when all
            // the instances they allowed exist, as another host's do, and access denied otherwise.
            let taken = [ERROR_PIPE_BUSY, ERROR_ACCESS_DENIED];
            if index == 0 && taken.iter().any(|code| error.code() == code.to_hresult()) {
                // Edgepad logs what this program writes here.
                eprintln!("{TAKEN}");
                return Err(Error::new(E_ACCESSDENIED, TAKEN));
            }
            Err(error)
        })
        .collect()
}

fn serve(pipe: &Handle, key: &[u8; KEY_LEN], shared: &Shared) {
    while !shared.stop.load(Ordering::Relaxed) {
        // SAFETY: see `overlapped`.
        let connected = overlapped(pipe, Duration::MAX, &shared.stop, |o| unsafe {
            ConnectNamedPipe(pipe.0, Some(o))
        });
        // A reader that leaves, stalls or lies ends up here; the instance is then free again.
        if connected.is_ok() {
            let _ = send(pipe, key, shared);
        } else {
            thread::sleep(Duration::from_millis(100));
        }
        // SAFETY: our own pipe instance.
        let _ = unsafe { DisconnectNamedPipe(pipe.0) };
    }
}

fn send(pipe: &Handle, key: &[u8; KEY_LEN], shared: &Shared) -> Result<()> {
    let mut greeting = [0; HELLO_LEN];
    read_exact(pipe, &mut greeting, TIMEOUT, &shared.stop)?;
    if !hello_matches(&greeting, key) {
        return Err(Error::from_hresult(E_ACCESSDENIED));
    }
    shared.watch(true);
    let result = stream(pipe, shared);
    shared.watch(false);
    result
}

fn stream(pipe: &Handle, shared: &Shared) -> Result<()> {
    // Only what is pushed from now on: a new reader is never given an old picture.
    let mut sent = shared.slot().number;
    loop {
        let frame = {
            let mut slot = shared.slot();
            while slot.number == sent && !shared.stop.load(Ordering::Relaxed) {
                // With nothing to write, a reader that left is only noticed by asking.
                // SAFETY: our own pipe instance; nothing is read.
                unsafe { PeekNamedPipe(pipe.0, None, 0, None, None, None)? };
                slot = shared
                    .arrived
                    .wait_timeout(slot, Duration::from_millis(100))
                    .unwrap_or_else(PoisonError::into_inner)
                    .0;
            }
            sent = slot.number;
            slot.frame.clone()
        };
        if shared.stop.load(Ordering::Relaxed) {
            return Ok(());
        }
        if let Some(frame) = frame {
            write_all(pipe, &frame.0, TIMEOUT, &shared.stop)?;
            write_all(pipe, &frame.1, TIMEOUT, &shared.stop)?;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_taken_pipe_name_is_said() {
        let first = Feed::shared(|_| {}).unwrap();
        let second = Feed::shared(|_| {}).err().expect("the name is taken");
        assert_eq!(second.message(), TAKEN);
        drop(first);
        Feed::shared(|_| {}).unwrap();

        // Another program's pipe with instances to spare, which Windows refuses differently.
        let name = HSTRING::from(shared_pipe_name(&current_user().unwrap()));
        // SAFETY: a name of our own making; the handle is owned at once.
        let other = Handle(unsafe {
            CreateNamedPipeW(
                &name,
                PIPE_ACCESS_DUPLEX,
                PIPE_TYPE_BYTE,
                PIPE_UNLIMITED_INSTANCES,
                64,
                64,
                0,
                None,
            )
        });
        assert!(!other.0.is_invalid());
        let refused = Feed::shared(|_| {}).err().expect("the name is taken");
        assert_eq!(refused.message(), TAKEN);
    }
}
