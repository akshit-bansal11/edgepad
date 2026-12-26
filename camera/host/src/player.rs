//! The decoding thread. At most two units ever wait for it; when that is not enough, or one is
//! broken or missing, everything up to the next key frame is dropped and that is said.

use std::collections::VecDeque;
use std::sync::{Arc, Condvar, Mutex, MutexGuard, PoisonError};
use std::thread::{self, JoinHandle};
use std::time::{Duration, Instant};

use windows::Win32::Foundation::E_OUTOFMEMORY;
use windows::Win32::Media::MediaFoundation::{MF_VERSION, MFSTARTUP_FULL, MFStartup};
use windows::Win32::System::Com::{COINIT_MULTITHREADED, CoInitializeEx};
use windows::core::{Error, Result};

use crate::decode::{Decoder, looks_whole, parameters};
use crate::fit::{Picture, Turn, fit};

const WAITING: usize = 2;

/// What `push` and `lost` ask of the sender.
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Need {
    Nothing,
    /// Units are being dropped until a key frame arrives: ask the phone for one.
    KeyFrame,
}

struct Unit {
    data: Vec<u8>,
    time_us: u64,
    key: bool,
    turn: Turn,
}

/// Which units are worth decoding.
struct Queue {
    units: VecDeque<Unit>,
    /// Set until a key frame: at the start, and after anything was lost.
    broken: bool,
    /// The decoder is to forget what it was doing before the next unit.
    reset: bool,
    stop: bool,
}

impl Default for Queue {
    fn default() -> Self {
        Self {
            units: VecDeque::new(),
            broken: true,
            reset: false,
            stop: false,
        }
    }
}

impl Queue {
    fn lose(&mut self) -> Need {
        self.units.clear();
        self.broken = true;
        Need::KeyFrame
    }

    fn push(&mut self, unit: Unit, key: bool) -> Need {
        if !looks_whole(&unit.data) {
            return self.lose();
        }
        if self.units.len() >= WAITING {
            // The decoder is behind: skip ahead, which only a key frame can do.
            let need = self.lose();
            if !key {
                return need;
            }
        }
        if key {
            self.reset |= self.broken;
            self.broken = false;
        } else if self.broken {
            return Need::KeyFrame;
        }
        self.units.push_back(unit);
        Need::Nothing
    }
}

#[derive(Default)]
struct Shared {
    queue: Mutex<Queue>,
    arrived: Condvar,
}

impl Shared {
    fn queue(&self) -> MutexGuard<'_, Queue> {
        self.queue.lock().unwrap_or_else(PoisonError::into_inner)
    }
}

/// What the thread has done, for the tests and the log.
#[derive(Clone, Copy, Default, Debug)]
pub struct Figures {
    pub pictures: u64,
    pub decode_time: Duration,
    pub hardware: bool,
}

/// Full HD for a picture with a side that long, HD otherwise.
fn size_for(picture: &Picture) -> (u32, u32) {
    if picture.width.max(picture.height) >= 1920 {
        (1920, 1080)
    } else {
        (1280, 720)
    }
}

/// Decodes what is pushed and hands each fitted NV12 frame to `show`.
pub struct Player {
    shared: Arc<Shared>,
    #[cfg_attr(not(test), allow(dead_code, reason = "read by the tests"))]
    figures: Arc<Mutex<Figures>>,
    thread: Option<JoinHandle<()>>,
}

impl Player {
    /// Frames of `width` by `height`.
    pub fn new(
        width: u32,
        height: u32,
        show: impl Fn(Vec<u8>, u32, u32) + Send + 'static,
    ) -> Result<Self> {
        Self::open(Some((width, height)), show)
    }

    /// Frames of the size that suits each picture.
    pub fn by_picture(show: impl Fn(Vec<u8>, u32, u32) + Send + 'static) -> Result<Self> {
        Self::open(None, show)
    }

    fn open(
        size: Option<(u32, u32)>,
        show: impl Fn(Vec<u8>, u32, u32) + Send + 'static,
    ) -> Result<Self> {
        let shared = Arc::new(Shared::default());
        let figures = Arc::new(Mutex::new(Figures::default()));
        let (queue, counted) = (shared.clone(), figures.clone());
        let thread = thread::Builder::new()
            .spawn(move || run(&queue, &counted, size, &show))
            .map_err(|_| Error::from_hresult(E_OUTOFMEMORY))?;
        Ok(Self {
            shared,
            figures,
            thread: Some(thread),
        })
    }

    /// Never blocks on the decoder.
    pub fn push(&self, unit: &[u8], key: bool, time_us: u64, turn: Turn) -> Need {
        let unit = Unit {
            data: unit.to_vec(),
            time_us,
            key,
            turn,
        };
        let need = self.shared.queue().push(unit, key);
        self.shared.arrived.notify_one();
        need
    }

    /// The sender dropped a unit on the way here.
    pub fn lost(&self) -> Need {
        self.shared.queue().lose()
    }

    #[cfg(test)]
    pub fn figures(&self) -> Figures {
        *self.figures.lock().unwrap_or_else(PoisonError::into_inner)
    }
}

impl Drop for Player {
    fn drop(&mut self) {
        self.shared.queue().stop = true;
        self.shared.arrived.notify_one();
        if let Some(thread) = self.thread.take() {
            let _ = thread.join();
        }
    }
}

fn run(
    shared: &Shared,
    figures: &Mutex<Figures>,
    size: Option<(u32, u32)>,
    show: &dyn Fn(Vec<u8>, u32, u32),
) {
    // SAFETY: plain initialisation of this thread; repeats are counted.
    unsafe {
        let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
        if MFStartup(MF_VERSION, MFSTARTUP_FULL).is_err() {
            return;
        }
    }
    let mut decoder: Option<Decoder> = None;
    // Given up for good once a picture fails with it.
    let mut hardware = true;
    let mut sequence = Vec::new();
    loop {
        let (unit, reset) = {
            let mut queue = shared.queue();
            while queue.units.is_empty() && !queue.stop {
                queue = shared
                    .arrived
                    .wait(queue)
                    .unwrap_or_else(PoisonError::into_inner);
            }
            if queue.stop {
                return;
            }
            let reset = std::mem::take(&mut queue.reset);
            (queue.units.pop_front(), reset)
        };
        let Some(unit) = unit else { continue };
        if reset {
            decoder = None;
        }
        if let Some(new) = parameters(&unit.data)
            && new != sequence
        {
            sequence = new.to_vec();
            decoder = None;
        }
        let started = Instant::now();
        let mut decoded = match &mut decoder {
            Some(decoder) => decoder.decode(&unit.data, unit.time_us),
            empty => Decoder::new(hardware)
                .and_then(|new| empty.insert(new).decode(&unit.data, unit.time_us)),
        };
        // A new decoder now and then keeps its first picture back until it is given more. A key
        // frame stands alone, so giving it again is harmless and brings the picture out.
        if unit.key
            && matches!(decoded, Ok(None))
            && let Some(decoder) = &mut decoder
        {
            decoded = decoder.decode(&unit.data, unit.time_us);
        }
        match decoded {
            Ok(Some(picture)) => {
                {
                    let mut figures = figures.lock().unwrap_or_else(PoisonError::into_inner);
                    figures.pictures += 1;
                    figures.decode_time += started.elapsed();
                    figures.hardware = decoder.as_ref().is_some_and(Decoder::hardware);
                }
                let (width, height) = size.unwrap_or_else(|| size_for(&picture));
                show(fit(&picture, unit.turn, width, height), width, height);
            }
            Ok(None) => {}
            Err(_) => {
                hardware &= !decoder.as_ref().is_some_and(Decoder::hardware);
                decoder = None;
                shared.queue().lose();
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn unit() -> Unit {
        Unit {
            data: vec![0, 0, 1, 0x41],
            time_us: 0,
            key: false,
            turn: Turn::None,
        }
    }

    #[test]
    fn nothing_is_decoded_before_a_key_frame() {
        let mut queue = Queue::default();
        assert_eq!(queue.push(unit(), false), Need::KeyFrame);
        assert_eq!(queue.push(unit(), true), Need::Nothing);
        assert_eq!(queue.push(unit(), false), Need::Nothing);
    }

    #[test]
    fn never_more_than_two_wait() {
        let mut queue = Queue::default();
        queue.push(unit(), true);
        queue.push(unit(), false);
        assert_eq!(queue.push(unit(), false), Need::KeyFrame);
        assert!(queue.units.is_empty());
        assert_eq!(queue.push(unit(), false), Need::KeyFrame);
        for _ in 0..100 {
            queue.push(unit(), true);
            assert!(queue.units.len() <= WAITING);
        }
    }

    #[test]
    fn a_broken_or_missing_unit_drops_up_to_the_next_key_frame() {
        let mut queue = Queue::default();
        queue.push(unit(), true);
        let broken = Unit {
            data: vec![1, 2, 3],
            ..unit()
        };
        assert_eq!(queue.push(broken, false), Need::KeyFrame);
        assert_eq!(queue.push(unit(), false), Need::KeyFrame);
        assert_eq!(queue.push(unit(), true), Need::Nothing);
        assert_eq!(queue.lose(), Need::KeyFrame);
        assert_eq!(queue.push(unit(), false), Need::KeyFrame);
    }
}
