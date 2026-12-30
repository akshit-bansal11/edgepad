using System.Collections.Concurrent;
using Edgepad.Net;

namespace Edgepad.Streaming;

/// <summary>
/// A view's records written by a thread of their own, so a slow socket never holds the capture back. The window bounds
/// the pictures in it. A record that may no longer leave when its turn comes is not written.
/// </summary>
internal sealed class ScreenOutbox : IDisposable
{
    private readonly BlockingCollection<(byte[] Record, Func<bool>? MayLeave)> records = [];
    private readonly Thread thread;
    private readonly AudioBacklog audio = new();
    private readonly Lock gate = new();

    // Under gate: whether an empty record is queued to wake the thread for audio, and whether nothing more is taken.
    private bool woken;
    private bool done;

    public ScreenOutbox(FrameStream frames, SendWatch sends, Action close)
    {
        thread = new Thread(() =>
        {
            try
            {
                foreach (var (record, mayLeave) in records.GetConsumingEnumerable())
                {
                    // Pending audio goes before the next picture.
                    lock (gate)
                    {
                        woken = false;
                    }

                    foreach (var (sound, may) in audio.Take())
                    {
                        if (may())
                        {
                            sends.Send(frames, sound);
                        }
                    }

                    if (record.Length > 0 && mayLeave?.Invoke() != false)
                    {
                        sends.Send(frames, record);
                    }
                }
            }
            catch (Exception e)
            {
                // A thread of its own: anything that escaped would end the app. The close ends the view.
                Log.Write($"The screen stream's socket stopped taking records: {e.Message}");
                close();
            }
        })
        { IsBackground = true, Name = "edgepad-screen-send" };
        thread.Start();
    }

    public void Add(byte[] record, Func<bool>? mayLeave)
    {
        lock (gate)
        {
            if (!done)
            {
                records.Add((record, mayLeave));
            }
        }
    }

    /// <summary>An AUDIO record: bounded on its own, and never waits for the socket.</summary>
    public void AddAudio(byte[] record, Func<bool> mayLeave)
    {
        lock (gate)
        {
            if (done)
            {
                return;
            }

            audio.Add(record, mayLeave);
            if (!woken)
            {
                woken = true;
                records.Add(([], null));
            }
        }
    }

    public void ClearAudio() => audio.Clear();

    /// <summary>What is queued is written first, for as long as a second.</summary>
    public void Dispose()
    {
        lock (gate)
        {
            done = true;
            records.CompleteAdding();
        }

        if (thread.Join(TimeSpan.FromSeconds(1)))
        {
            records.Dispose();
        }
    }
}
