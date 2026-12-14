import Foundation

/// Whether `error` says the file at `path` is genuinely not there, as opposed to there and unreadable. The thrown
/// error decides first; stat settles what Foundation reports vaguely, such as a folder that is really a file. One
/// test for both stores, because "absent" decides whether a read fails open (no PIN, nobody trusted) or closed.
func isAbsent(_ error: Error, at path: String) -> Bool {
    let nsError = error as NSError
    let missing = [NSFileReadNoSuchFileError, NSFileNoSuchFileError]
    if nsError.domain == NSCocoaErrorDomain && missing.contains(nsError.code) {
        return true
    }
    if let underlying = nsError.userInfo[NSUnderlyingErrorKey] as? NSError,
        underlying.domain == NSPOSIXErrorDomain,
        underlying.code == Int(ENOENT) || underlying.code == Int(ENOTDIR)
    {
        return true
    }
    var info = stat()
    return stat(path, &info) != 0 && (errno == ENOENT || errno == ENOTDIR)
}

/// Deletes `path` or, when that is refused, empties it in place: emptying needs different rights from deleting, and
/// an atomic write would need the folder permission the delete just lacked. A file already absent counts as done.
/// False, logged under `what` ("trusted phones"), when neither worked.
func deleteOrEmpty(_ path: String, what: String) -> Bool {
    do {
        try FileManager.default.removeItem(atPath: path)
    } catch let deleteError {
        if !isAbsent(deleteError, at: path) {
            do {
                guard let handle = FileHandle(forWritingAtPath: path) else {
                    throw CocoaError(.fileWriteUnknown)
                }
                try handle.truncate(atOffset: 0)
                try handle.close()
                Log.write(
                    "The \(what)' file could not be deleted at \(path) and was emptied instead: "
                        + deleteError.localizedDescription)
            } catch {
                Log.write(
                    "The \(what) could not be forgotten at \(path), as it could not be emptied either: "
                        + deleteError.localizedDescription)
                return false
            }
        }
    }
    return true
}
