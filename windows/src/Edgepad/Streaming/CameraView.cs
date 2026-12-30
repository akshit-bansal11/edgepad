using Edgepad.Protocol;

namespace Edgepad.Streaming;

/// <summary>
/// The phone's camera in the laptop's window: the same units the webcam gets, decoded by a <see cref="PhoneViewer"/>.
/// <see cref="State"/> never blocks; <see cref="Unit"/> runs on the media socket's thread. The window opens with the
/// first picture of each size, and a view joined in the middle of a stream starts at the next keyframe.
/// </summary>
/// <param name="ui">The window's thread.</param>
/// <param name="closed">The window was closed or taken: the view is over.</param>
internal sealed class CameraView(SynchronizationContext ui, Action closed) : IDisposable
{
    // As PhoneVideoState's units are framed for the webcam: stream, key, time, then the unit.
    private const int Header = 10;
    private const int AskAgainMs = 1000;

    // Two locks: the size and state arrive while a picture may be decoding.
    private readonly Lock decoding = new();
    private readonly Lock sizes = new();
    private readonly CancellationTokenSource ended = new();

    private PhoneViewer? viewer;
    private (int Width, int Height) size;
    private bool fresh;
    private bool needKey = true;
    private long askedAt = -AskAgainMs;
    private int wantKey;
    private volatile bool over;
    private int disposed;

    /// <summary>Done once the view's window and recording are let go; set by <see cref="Dispose"/>.</summary>
    public Task Ended { get; private set; } = Task.CompletedTask;

    public void State(PhoneVideoState state, int width, int height)
    {
        if (state == PhoneVideoState.Live)
        {
            lock (sizes)
            {
                (size, fresh) = ((width, height), true);
            }

            return;
        }

        var code = state switch
        {
            PhoneVideoState.Locked => MediaCode.Blocked,
            PhoneVideoState.Waiting => MediaCode.Stopped,
            _ => MediaCode.Failed,
        };
        _ = Task.Run(() =>
        {
            lock (decoding)
            {
                viewer?.State(code);
            }
        });
    }

    /// <summary>True when the phone is to send a keyframe.</summary>
    public bool Unit(bool key, byte[] frame)
    {
        lock (decoding)
        {
            if (over)
            {
                return false;
            }

            try
            {
                Show(key, frame);
            }
            catch (Exception e) when (e is IOException or InvalidDataException or OperationCanceledException)
            {
                Log.Write($"The phone's camera is not shown: {e.Message}");
                over = true;
                _ = Task.Run(closed);
                return false;
            }

            if (Interlocked.Exchange(ref wantKey, 0) == 0 && !(needKey && viewer is not null))
            {
                return false;
            }

            var now = Environment.TickCount64;
            if (now - askedAt < AskAgainMs)
            {
                return false;
            }

            askedAt = now;
            return true;
        }
    }

    // Under decoding.
    private void Show(bool key, byte[] frame)
    {
        (int Width, int Height) next;
        bool configure;
        lock (sizes)
        {
            (next, configure, fresh) = (size, fresh, false);
        }

        if (configure)
        {
            viewer ??= PhoneViewer.ForCamera(Heard, ui, closed, ended.Token);
            viewer.Configure(next.Width, next.Height);
            needKey = true;
        }

        if (viewer is null || (needKey && !key))
        {
            return;
        }

        needKey = false;
        viewer.Show(frame[Header..]);
    }

    // What a socket would have been sent: only the wish for a keyframe means anything here.
    private void Heard(byte[] record)
    {
        if (record.Length > 0 && record[0] == (byte)MediaType.Keyframe)
        {
            Interlocked.Exchange(ref wantKey, 1);
        }
    }

    public void Dispose()
    {
        if (Interlocked.Exchange(ref disposed, 1) != 0)
        {
            return;
        }

        over = true;
        ended.Cancel();

        // Off the caller's thread, which may be the window's: a picture still decoding may be waiting for it.
        Ended = Task.Run(() =>
        {
            lock (decoding)
            {
                viewer?.End();
                viewer?.Dispose();
                viewer = null;
            }

            ended.Dispose();
        });
    }
}
