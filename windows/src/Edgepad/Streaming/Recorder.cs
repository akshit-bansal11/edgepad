using System.Runtime.InteropServices;

namespace Edgepad.Streaming;

/// <summary>The file a <see cref="Recorder"/> writes.</summary>
internal interface IMovie
{
    void Write(byte[] unit, long time100ns, long duration100ns, bool key);

    /// <summary>Completes the file and lets go of it.</summary>
    void Finish();
}

/// <summary>Where a recording stands.</summary>
internal enum RecorderState
{
    /// <summary>For a keyframe to start at.</summary>
    Waiting,
    Recording,
    Ended,
}

/// <summary>
/// The phone's H.264, as it arrives, into an MP4 that starts at a keyframe. A changed size, a nearly full disk or a
/// failed write ends it, keeping what there is; a file with nothing in it is removed. Any thread.
/// </summary>
/// <param name="path">The file.</param>
/// <param name="create">Makes the file from the first keyframe: its width, height and unit.</param>
/// <param name="free">The bytes free on the file's disk.</param>
/// <param name="now">Time in 100 ns units.</param>
internal sealed class Recorder(string path, Func<string, int, int, byte[], IMovie> create, Func<long> free, Func<long> now) : IDisposable
{
    internal const long LeastFree = 200L * 1024 * 1024;

    private const long OneFrame = 333_333;
    private const long LookEvery = 10_000_000;

    private readonly Lock gate = new();
    private IMovie? movie;
    private (int Width, int Height) size;
    private (byte[] Unit, long Time, bool Key)? waiting;
    private long started;
    private long looked;

    public RecorderState State { get; private set; }

    public string Path => path;

    /// <summary>Something was written, so there is a file to show.</summary>
    public bool Kept { get; private set; }

    /// <summary>A recorder into a new MP4 at <paramref name="path"/>.</summary>
    public static Recorder To(string path) => new(
        path,
        (file, width, height, first) => new Mp4Movie(file, width, height, first),
        () => new DriveInfo(System.IO.Path.GetPathRoot(path)!).AvailableFreeSpace,
        () => TimeSpan.FromMilliseconds(Environment.TickCount64).Ticks);

    /// <summary>One access unit of a picture of this size; false once the recording has ended.</summary>
    public bool Add(byte[] unit, int width, int height)
    {
        lock (gate)
        {
            if (State == RecorderState.Ended)
            {
                return false;
            }

            var time = now();
            var key = H264Encoder.HasNal(unit, 5);
            try
            {
                if (State == RecorderState.Waiting)
                {
                    if (!key)
                    {
                        return true;
                    }

                    if (free() < LeastFree)
                    {
                        Close();
                        return false;
                    }

                    movie = create(path, width, height, unit);
                    (size, started, looked, State) = ((width, height), time, time, RecorderState.Recording);
                }
                else if (size != (width, height) || (time - looked >= LookEvery && (looked = time) > 0 && free() < LeastFree))
                {
                    Close();
                    return false;
                }

                // Each is written when the next says how long it lasted.
                Flush(time);
                waiting = (unit, time - started, key);
                return true;
            }
            catch (Exception e) when (IsFileError(e))
            {
                Log.Write($"The recording ended: 0x{e.HResult:X8} {e.Message}");
                Close();
                return false;
            }
        }
    }

    public void Dispose()
    {
        lock (gate)
        {
            Close();
        }
    }

    // Media Foundation reports a refusal as whatever exception matches the HRESULT.
    private static bool IsFileError(Exception e) =>
        e is COMException or IOException or UnauthorizedAccessException or InvalidOperationException or ArgumentException
            or NotSupportedException or NotImplementedException or InvalidCastException or DllNotFoundException;

    // Under gate.
    private void Flush(long time)
    {
        if (waiting is not { } last)
        {
            return;
        }

        waiting = null;
        var lasted = time - started - last.Time;
        movie!.Write(last.Unit, last.Time, lasted > 0 ? lasted : OneFrame, last.Key);
        Kept = true;
    }

    // Under gate.
    private void Close()
    {
        if (State == RecorderState.Ended)
        {
            return;
        }

        State = RecorderState.Ended;
        if (movie is null)
        {
            return;
        }

        try
        {
            if (waiting is { } last)
            {
                Flush(started + last.Time + OneFrame);
            }
        }
        catch (Exception e) when (IsFileError(e))
        {
            Log.Write($"The recording's last picture was not written: 0x{e.HResult:X8} {e.Message}");
        }

        try
        {
            movie.Finish();
        }
        catch (Exception e) when (IsFileError(e))
        {
            Log.Write($"The recording was not completed: 0x{e.HResult:X8} {e.Message}");

            // Without its index no player opens it: not a file to show as saved.
            Kept = false;
        }

        movie = null;
        if (!Kept)
        {
            try
            {
                File.Delete(path);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"An empty recording was not removed: {e.Message}");
            }
        }
    }
}
