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

    public ScreenOutbox(FrameStream frames, SendWatch sends, Action close)
    {
        thread = new Thread(() =>
        {
            try
            {
                foreach (var (record, mayLeave) in records.GetConsumingEnumerable())
                {
                    if (mayLeave?.Invoke() != false)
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

    public void Add(byte[] record, Func<bool>? mayLeave = null)
    {
        if (!records.IsAddingCompleted)
        {
            records.Add((record, mayLeave));
        }
    }

    /// <summary>What is queued is written first, for as long as a second.</summary>
    public void Dispose()
    {
        records.CompleteAdding();
        if (thread.Join(TimeSpan.FromSeconds(1)))
        {
            records.Dispose();
        }
    }
}
