//! Photos and recordings of the phone's camera, on a thread of their own. A recording is the phone's own
//! H.264 put into an MP4 without encoding it again; a photo is a JPEG made by Windows' imaging.

use std::ffi::OsString;
use std::io;
use std::os::windows::ffi::{OsStrExt, OsStringExt};
use std::path::{Path, PathBuf};
use std::sync::mpsc::{channel, Receiver, Sender};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};
use std::thread;
use std::time::{Duration, Instant};

use edgepad_core::{Capture, CaptureKind, Writing};
use egui::ColorImage;
use windows::core::{Error, HSTRING};
use windows::Win32::Foundation::{E_FAIL, GENERIC_WRITE};
use windows::Win32::Graphics::Imaging::{
    CLSID_WICImagingFactory, GUID_ContainerFormatJpeg, GUID_WICPixelFormat24bppBGR,
    IWICImagingFactory, WICBitmapEncoderNoCache,
};
use windows::Win32::Media::MediaFoundation::*;
use windows::Win32::System::Com::{
    CoCreateInstance, CoInitializeEx, CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED,
};
use windows_sys::Win32::Foundation::SYSTEMTIME;
use windows_sys::Win32::System::Com::CoTaskMemFree;
use windows_sys::Win32::System::SystemInformation::GetLocalTime;
use windows_sys::Win32::UI::Shell::{
    FOLDERID_Pictures, SHGetKnownFolderPath, SHOpenFolderAndSelectItems, SHParseDisplayName,
};

/// The captures of this session that stay listed.
const LISTED: usize = 20;
/// How long the last picture of a recording stays, in 100 ns.
const FRAME: i64 = 333_333;

/// What one video has one of: the width, the height and the turn.
pub type Shape = (u32, u32, u16);

/// Whether a recording goes on: its page is in front and the picture is still the one it began with.
pub fn goes_on(in_front: bool, now: Option<Shape>, began: Shape) -> bool {
    in_front && now == Some(began)
}

/// "Edgepad photo 2026-01-02 03-04-05", from year, month, day, hour, minute and second.
pub fn stem(kind: &str, [year, month, day, hour, minute, second]: [u16; 6]) -> String {
    format!("Edgepad {kind} {year:04}-{month:02}-{day:02} {hour:02}-{minute:02}-{second:02}")
}

/// The sequence and picture parameters of an Annex B unit, each behind a start code. None without a
/// sequence parameter set.
pub fn parameters(unit: &[u8]) -> Option<Vec<u8>> {
    let starts: Vec<usize> = unit
        .windows(3)
        .enumerate()
        .filter(|(_, w)| *w == [0, 0, 1])
        .map(|(at, _)| at + 3)
        .collect();
    let mut found = Vec::new();
    let mut sequence = false;
    for (i, &from) in starts.iter().enumerate() {
        let to = starts.get(i + 1).map_or(unit.len(), |next| next - 3);
        let mut nal = unit.get(from..to).unwrap_or_default();
        // A zero at the end belongs to the next start code.
        while let [rest @ .., 0] = nal {
            nal = rest;
        }
        let kind = nal.first().map_or(0, |h| h & 0x1f);
        if kind == 7 || kind == 8 {
            sequence |= kind == 7;
            found.extend_from_slice(&[0, 0, 0, 1]);
            found.extend_from_slice(nal);
        }
    }
    sequence.then_some(found)
}

/// One picture of a recording, its time and length in 100 ns.
#[derive(Debug, PartialEq)]
pub struct Sample {
    pub data: Vec<u8>,
    pub key: bool,
    pub time: i64,
    pub duration: i64,
}

/// What the file is to do with a unit.
#[derive(Debug, PartialEq)]
pub enum Step {
    Nothing,
    /// The first key frame: make the file with these parameters.
    Open(Vec<u8>),
    Write(Sample),
    /// The parameters changed, and one video has one set.
    Changed,
}

/// Turns the units of a stream into a video that begins at a key frame. A picture is held until the
/// next one says how long it stayed.
#[derive(Default)]
pub struct Timeline {
    parameters: Option<Vec<u8>>,
    first: u64,
    held: Option<Sample>,
}

impl Timeline {
    pub fn push(&mut self, key: bool, time_us: u64, data: &[u8]) -> Step {
        let found = if key { parameters(data) } else { None };
        let mut sample = Sample {
            data: data.to_vec(),
            key,
            time: 0,
            duration: FRAME,
        };
        match (&self.parameters, found) {
            (None, Some(found)) => {
                self.parameters = Some(found.clone());
                self.first = time_us;
                self.held = Some(sample);
                Step::Open(found)
            }
            (None, None) => Step::Nothing,
            (Some(kept), Some(found)) if *kept != found => Step::Changed,
            _ => {
                let since = time_us.saturating_sub(self.first);
                sample.time = i64::try_from(since).unwrap_or(0).saturating_mul(10);
                let Some(mut before) = self.held.take() else {
                    return Step::Nothing;
                };
                sample.time = sample.time.max(before.time.saturating_add(1));
                before.duration = sample.time - before.time;
                self.held = Some(sample);
                Step::Write(before)
            }
        }
    }

    /// The picture still held when the recording ends.
    pub fn last(&mut self) -> Option<Sample> {
        self.held.take()
    }
}

/// The picture turned clockwise by `turn` degrees, as blue, green and red, and its new size.
pub fn turned(image: &ColorImage, turn: u16) -> (Vec<u8>, usize, usize) {
    let [width, height] = image.resolution();
    let (across, down) = if turn % 180 == 0 {
        (width, height)
    } else {
        (height, width)
    };
    let mut out = Vec::with_capacity(across * down * 3);
    for y in 0..down {
        for x in 0..across {
            let (from_x, from_y) = match turn {
                90 => (y, height - 1 - x),
                180 => (width - 1 - x, height - 1 - y),
                270 => (width - 1 - y, x),
                _ => (x, y),
            };
            let pixel = image.pixels()[from_y * width + from_x];
            out.extend_from_slice(&[pixel.b(), pixel.g(), pixel.r()]);
        }
    }
    (out, across, down)
}

enum Job {
    Start { size: [usize; 2], turn: u16 },
    Unit(Vec<u8>),
    Stop,
    Photo(Arc<ColorImage>, u16),
    Show(u32),
    Quit(Sender<()>),
}

#[derive(Default)]
struct Shared {
    /// When the recording that is wanted now was asked for.
    since: Mutex<Option<Instant>>,
    /// Newest first.
    shots: Mutex<Vec<(Capture, PathBuf)>>,
}

fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(PoisonError::into_inner)
}

/// The way to the thread that writes the files.
#[derive(Clone)]
pub struct Captures {
    jobs: Sender<Job>,
    shared: Arc<Shared>,
}

impl Captures {
    /// `tell` is called when the list or the recording changed, with the key of what went wrong.
    pub fn start(tell: impl Fn(Option<&'static str>) + Send + 'static) -> Self {
        let (jobs, queue) = channel();
        let shared = Arc::new(Shared::default());
        let theirs = Arc::clone(&shared);
        // Made on its own thread: the writer of a file never leaves it.
        thread::spawn(move || {
            let worker = Worker {
                shared: theirs,
                tell: Box::new(tell),
                recording: None,
                last_id: 0,
            };
            worker.run(&queue);
        });
        Captures { jobs, shared }
    }

    fn send(&self, job: Job) {
        // The thread lives as long as the app does.
        let _ = self.jobs.send(job);
    }

    /// Records from the next key frame on. `size` is the picture's as it was sent.
    pub fn record(&self, size: [usize; 2], turn: u16) {
        *lock(&self.shared.since) = Some(Instant::now());
        self.send(Job::Start { size, turn });
    }

    pub fn stop(&self) {
        if lock(&self.shared.since).take().is_some() {
            self.send(Job::Stop);
        }
    }

    pub fn since(&self) -> Option<Instant> {
        *lock(&self.shared.since)
    }

    /// One unit of the camera's stream as the engine sent it. Kept only while recording.
    pub fn unit(&self, payload: &[u8]) {
        if self.since().is_some() {
            self.send(Job::Unit(payload.to_vec()));
        }
    }

    pub fn photo(&self, image: Arc<ColorImage>, turn: u16) {
        self.send(Job::Photo(image, turn));
    }

    pub fn show(&self, id: u32) {
        self.send(Job::Show(id));
    }

    pub fn shots(&self) -> Vec<Capture> {
        lock(&self.shared.shots)
            .iter()
            .map(|(shot, _)| shot.clone())
            .collect()
    }

    /// Ends the recording and waits until it is on the disk.
    pub fn quit(&self) {
        *lock(&self.shared.since) = None;
        let (done, gone) = channel();
        self.send(Job::Quit(done));
        let _ = gone.recv_timeout(Duration::from_secs(3));
    }
}

struct Recording {
    writing: Writing,
    path: PathBuf,
    size: [usize; 2],
    turn: u16,
    timeline: Timeline,
    /// Made at the first key frame.
    file: Option<(IMFSinkWriter, u32)>,
}

struct Worker {
    shared: Arc<Shared>,
    tell: Box<dyn Fn(Option<&'static str>)>,
    recording: Option<Recording>,
    last_id: u32,
}

impl Worker {
    fn run(mut self, queue: &Receiver<Job>) {
        // SAFETY: plain initialisation of this thread; repeats are counted. If it fails, so does every
        // call after it, and each says so.
        unsafe {
            let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
            let _ = MFStartup(MF_VERSION, MFSTARTUP_FULL);
        }
        for job in queue {
            match job {
                Job::Start { size, turn } => {
                    self.end();
                    if let Err(error) = self.begin(size, turn) {
                        self.fail(why(&error));
                    }
                }
                Job::Unit(payload) => self.unit(&payload),
                Job::Stop => self.end(),
                Job::Photo(image, turn) => match photo(&image, turn) {
                    Ok(path) => self.keep(path, CaptureKind::Photo),
                    Err(error) => (self.tell)(Some(why(&error))),
                },
                Job::Show(id) => self.show(id),
                Job::Quit(done) => {
                    self.end();
                    let _ = done.send(());
                    return;
                }
            }
        }
    }

    /// Says why, and that nothing is being recorded.
    fn fail(&self, key: &'static str) {
        *lock(&self.shared.since) = None;
        (self.tell)(Some(key));
    }

    fn begin(&mut self, size: [usize; 2], turn: u16) -> io::Result<()> {
        let mut writing = start("video", "mp4")?;
        let path = writing.hand_over().to_path_buf();
        self.recording = Some(Recording {
            writing,
            path,
            size,
            turn,
            timeline: Timeline::default(),
            file: None,
        });
        Ok(())
    }

    fn unit(&mut self, payload: &[u8]) {
        let Some(recording) = &mut self.recording else {
            return;
        };
        // Stream, flags and time come before the H.264.
        let [_, flags, rest @ ..] = payload else {
            return;
        };
        let Some((time, data)) = rest.split_first_chunk::<8>() else {
            return;
        };
        if !edgepad_h264::looks_whole(data) {
            return;
        }
        let key = flags & 1 == 1;
        let written = match recording
            .timeline
            .push(key, u64::from_le_bytes(*time), data)
        {
            Step::Nothing => Ok(()),
            Step::Open(header) => open(&recording.path, recording.size, recording.turn, &header)
                .map(|file| recording.file = Some(file)),
            Step::Write(sample) => match &recording.file {
                Some(file) => write(file, &sample),
                None => Ok(()),
            },
            Step::Changed => {
                *lock(&self.shared.since) = None;
                self.end();
                (self.tell)(None);
                return;
            }
        };
        if let Err(error) = written {
            // What can still be closed properly is kept. The first reason is the one to tell.
            let key = why(&io_error(error));
            self.end();
            self.fail(key);
        }
    }

    /// Closes the file and keeps it, if there is a recording.
    fn end(&mut self) {
        let Some(mut recording) = self.recording.take() else {
            return;
        };
        let Some(file) = recording.file.take() else {
            // No key frame ever came.
            recording.writing.discard();
            (self.tell)(Some("error.capture"));
            return;
        };
        let last = recording.timeline.last();
        let closed = last
            .map_or(Ok(()), |sample| write(&file, &sample))
            // SAFETY: the writer is open and not used again.
            .and_then(|()| unsafe { file.0.Finalize() });
        // The file is held until the writer is gone.
        drop(file);
        match closed {
            Ok(()) => match recording.writing.finish() {
                Ok(path) => self.keep(path, CaptureKind::Video),
                Err(error) => (self.tell)(Some(why(&error))),
            },
            Err(error) => {
                // An MP4 that was not closed does not play.
                recording.writing.discard();
                (self.tell)(Some(why(&io_error(error))));
            }
        }
    }

    fn keep(&mut self, path: PathBuf, kind: CaptureKind) {
        self.last_id += 1;
        let shot = Capture {
            id: self.last_id,
            name: path
                .file_name()
                .map(|n| n.to_string_lossy().into_owned())
                .unwrap_or_default(),
            kind,
            ago: 0,
        };
        {
            let mut shots = lock(&self.shared.shots);
            shots.insert(0, (shot, path));
            shots.truncate(LISTED);
        }
        (self.tell)(None);
    }

    fn show(&self, id: u32) {
        let path = lock(&self.shared.shots)
            .iter()
            .find(|(shot, _)| shot.id == id)
            .map(|(_, path)| path.clone())
            .filter(|path| path.is_file());
        match path {
            None => (self.tell)(Some("error.notFound")),
            Some(path) => {
                if reveal(&path).is_err() {
                    (self.tell)(Some("error.failed"));
                }
            }
        }
    }
}

/// The key of the sentence that tells the user.
fn why(error: &io::Error) -> &'static str {
    match error.kind() {
        io::ErrorKind::StorageFull | io::ErrorKind::QuotaExceeded => "error.diskFull",
        _ => "error.capture",
    }
}

/// A Windows error as the file system's, where it is one, so that a full disk is known.
fn io_error(error: Error) -> io::Error {
    let code = error.code().0;
    // 0x8007nnnn is the Win32 error nnnn.
    if code >> 16 == 0x8007_u16 as i16 as i32 {
        io::Error::from_raw_os_error(code & 0xFFFF)
    } else {
        io::Error::other(error)
    }
}

fn pictures() -> io::Result<PathBuf> {
    let mut found: *mut u16 = std::ptr::null_mut();
    // SAFETY: `found` receives a string that ends in a null, which is read up to there and then freed.
    // The system's known Pictures folder, wherever the user keeps it.
    unsafe {
        let result = SHGetKnownFolderPath(&FOLDERID_Pictures, 0, std::ptr::null_mut(), &mut found);
        let path = (result >= 0 && !found.is_null()).then(|| {
            let mut length = 0;
            while *found.add(length) != 0 {
                length += 1;
            }
            PathBuf::from(OsString::from_wide(std::slice::from_raw_parts(
                found, length,
            )))
        });
        CoTaskMemFree(found.cast());
        path.ok_or_else(|| io::ErrorKind::NotFound.into())
    }
}

fn start(kind: &str, ext: &'static str) -> io::Result<Writing> {
    // SAFETY: SYSTEMTIME is numbers only, so zeroes are a value of it, and GetLocalTime fills it.
    let t = unsafe {
        let mut t: SYSTEMTIME = std::mem::zeroed();
        GetLocalTime(&mut t);
        t
    };
    let now = [t.wYear, t.wMonth, t.wDay, t.wHour, t.wMinute, t.wSecond];
    Writing::start(&pictures()?.join("Edgepad"), &stem(kind, now), ext)
}

fn photo(image: &ColorImage, turn: u16) -> io::Result<PathBuf> {
    let mut writing = start("photo", "jpg")?;
    let path = writing.hand_over().to_path_buf();
    if let Err(error) = jpeg(&path, image, turn) {
        // Half a photo is no photo.
        writing.discard();
        return Err(io_error(error));
    }
    writing.finish()
}

fn jpeg(path: &Path, image: &ColorImage, turn: u16) -> windows::core::Result<()> {
    let (data, width, height) = turned(image, turn);
    let failed = || Error::from_hresult(E_FAIL);
    let across = u32::try_from(width).map_err(|_| failed())?;
    let down = u32::try_from(height).map_err(|_| failed())?;
    let stride = across.checked_mul(3).ok_or_else(failed)?;
    // SAFETY: Windows' own JPEG encoder; every pointer is to a value of ours that outlives the call.
    unsafe {
        let factory: IWICImagingFactory =
            CoCreateInstance(&CLSID_WICImagingFactory, None, CLSCTX_INPROC_SERVER)?;
        let stream = factory.CreateStream()?;
        stream.InitializeFromFilename(&HSTRING::from(path.as_os_str()), GENERIC_WRITE.0)?;
        let encoder = factory.CreateEncoder(&GUID_ContainerFormatJpeg, std::ptr::null())?;
        encoder.Initialize(&stream, WICBitmapEncoderNoCache)?;
        let (mut frame, mut options) = (None, None);
        encoder.CreateNewFrame(&mut frame, &mut options)?;
        let frame = frame.ok_or_else(failed)?;
        frame.Initialize(options.as_ref())?;
        frame.SetSize(across, down)?;
        let mut format = GUID_WICPixelFormat24bppBGR;
        frame.SetPixelFormat(&mut format)?;
        if format != GUID_WICPixelFormat24bppBGR {
            return Err(failed());
        }
        frame.WritePixels(down, stride, &data)?;
        frame.Commit()?;
        encoder.Commit()
    }
}

/// An MP4 that takes the H.264 as it is.
fn open(
    path: &Path,
    [width, height]: [usize; 2],
    turn: u16,
    header: &[u8],
) -> windows::core::Result<(IMFSinkWriter, u32)> {
    let pair = |a: u64, b: u64| (a << 32) | b;
    // SAFETY: fresh objects of Media Foundation and plain values.
    unsafe {
        let kind = MFCreateMediaType()?;
        kind.SetGUID(&MF_MT_MAJOR_TYPE, &MFMediaType_Video)?;
        kind.SetGUID(&MF_MT_SUBTYPE, &MFVideoFormat_H264)?;
        kind.SetUINT64(&MF_MT_FRAME_SIZE, pair(width as u64, height as u64))?;
        kind.SetUINT64(&MF_MT_FRAME_RATE, pair(30, 1))?;
        kind.SetUINT64(&MF_MT_PIXEL_ASPECT_RATIO, pair(1, 1))?;
        kind.SetUINT32(&MF_MT_INTERLACE_MODE, MFVideoInterlace_Progressive.0 as u32)?;
        kind.SetUINT32(&MF_MT_AVG_BITRATE, 8_000_000)?;
        // Windows counts the turn the other way round.
        kind.SetUINT32(&MF_MT_VIDEO_ROTATION, u32::from((360 - turn % 360) % 360))?;
        kind.SetBlob(&MF_MT_MPEG_SEQUENCE_HEADER, header)?;

        let mut attributes = None;
        MFCreateAttributes(&mut attributes, 2)?;
        let attributes = attributes.ok_or_else(|| Error::from_hresult(E_FAIL))?;
        // The file's name ends in .part, so the container is said.
        attributes.SetGUID(&MF_TRANSCODE_CONTAINERTYPE, &MFTranscodeContainerType_MPEG4)?;
        attributes.SetUINT32(&MF_SINK_WRITER_DISABLE_THROTTLING, 1)?;
        let writer =
            MFCreateSinkWriterFromURL(&HSTRING::from(path.as_os_str()), None, &attributes)?;
        let stream = writer.AddStream(&kind)?;
        // The same type in as out: nothing is encoded again.
        writer.SetInputMediaType(stream, &kind, None)?;
        writer.BeginWriting()?;
        Ok((writer, stream))
    }
}

fn write((writer, stream): &(IMFSinkWriter, u32), sample: &Sample) -> windows::core::Result<()> {
    let length = u32::try_from(sample.data.len()).map_err(|_| Error::from_hresult(E_FAIL))?;
    // SAFETY: the buffer is as long as the data and written only while locked.
    unsafe {
        let buffer = MFCreateMemoryBuffer(length)?;
        let mut to = std::ptr::null_mut();
        buffer.Lock(&mut to, None, None)?;
        std::ptr::copy_nonoverlapping(sample.data.as_ptr(), to, sample.data.len());
        buffer.Unlock()?;
        buffer.SetCurrentLength(length)?;
        let out = MFCreateSample()?;
        out.AddBuffer(&buffer)?;
        out.SetSampleTime(sample.time)?;
        out.SetSampleDuration(sample.duration)?;
        if sample.key {
            out.SetUINT32(&MFSampleExtension_CleanPoint, 1)?;
        }
        writer.WriteSample(*stream, &out)
    }
}

/// Opens the file's folder with the file selected. No program is started by name.
fn reveal(path: &Path) -> io::Result<()> {
    let wide: Vec<u16> = path.as_os_str().encode_wide().chain([0]).collect();
    let mut item = std::ptr::null_mut();
    // SAFETY: the name ends in a null; `item` receives a list that is freed here.
    unsafe {
        let parsed = SHParseDisplayName(
            wide.as_ptr(),
            std::ptr::null_mut(),
            &mut item,
            0,
            std::ptr::null_mut(),
        );
        if parsed < 0 {
            return Err(io::ErrorKind::NotFound.into());
        }
        let shown = SHOpenFolderAndSelectItems(item, 0, std::ptr::null(), 0);
        CoTaskMemFree(item.cast());
        if shown < 0 {
            return Err(io::ErrorKind::Other.into());
        }
    }
    Ok(())
}
