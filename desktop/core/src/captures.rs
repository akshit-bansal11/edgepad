//! Photos and videos on disk. A file is written under a temporary name and gets its own only when it is
//! whole, and no file that is already there is ever written over.

use std::fs::{self, File, OpenOptions};
use std::io::{self, Write};
use std::path::{Path, PathBuf};

/// Names tried before giving up: more than one person takes in one second.
const TRIES: u32 = 1000;

/// Makes a new file named `stem.ext`, or `stem (2).ext` and so on.
fn create(folder: &Path, stem: &str, ext: &str) -> io::Result<(PathBuf, File)> {
    for n in 1..=TRIES {
        let name = match n {
            1 => format!("{stem}.{ext}"),
            _ => format!("{stem} ({n}).{ext}"),
        };
        let path = folder.join(name);
        match OpenOptions::new().write(true).create_new(true).open(&path) {
            Ok(file) => return Ok((path, file)),
            Err(error) if error.kind() == io::ErrorKind::AlreadyExists => {}
            Err(error) => return Err(error),
        }
    }
    Err(io::ErrorKind::AlreadyExists.into())
}

/// A capture being written.
pub struct Writing {
    folder: PathBuf,
    stem: String,
    ext: &'static str,
    temporary: PathBuf,
    /// None once another writer has the temporary file.
    file: Option<File>,
    written: u64,
}

impl Writing {
    pub fn start(folder: &Path, stem: &str, ext: &'static str) -> io::Result<Self> {
        fs::create_dir_all(folder)?;
        let (temporary, file) = create(folder, stem, &format!("{ext}.part"))?;
        Ok(Writing {
            folder: folder.into(),
            stem: stem.into(),
            ext,
            temporary,
            file: Some(file),
            written: 0,
        })
    }

    pub fn write(&mut self, data: &[u8]) -> io::Result<()> {
        let file = self.file.as_mut().ok_or(io::ErrorKind::Unsupported)?;
        file.write_all(data)?;
        self.written += data.len() as u64;
        Ok(())
    }

    /// Closes this side's handle and gives the temporary file to a writer that opens it by name.
    pub fn hand_over(&mut self) -> &Path {
        self.file = None;
        &self.temporary
    }

    /// Gives what was written its own name. With nothing written there is no file to keep.
    pub fn finish(self) -> io::Result<PathBuf> {
        // A file that was handed over is as long as it is on the disk.
        let written = match &self.file {
            Some(_) => self.written,
            None => fs::metadata(&self.temporary)?.len(),
        };
        if written == 0 {
            self.discard();
            return Err(io::ErrorKind::UnexpectedEof.into());
        }
        drop(self.file);
        // Taking the name first makes it ours; the rename then replaces only that empty file.
        let (path, placeholder) = create(&self.folder, &self.stem, self.ext)?;
        drop(placeholder);
        if let Err(error) = fs::rename(&self.temporary, &path) {
            // Best effort: the temporary file, which holds the capture, stays.
            let _ = fs::remove_file(&path);
            return Err(error);
        }
        Ok(path)
    }

    pub fn discard(self) {
        drop(self.file);
        // Best effort: a .part file that stays is harmless.
        let _ = fs::remove_file(&self.temporary);
    }
}
