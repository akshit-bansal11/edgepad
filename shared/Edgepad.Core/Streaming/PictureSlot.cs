namespace Edgepad.Streaming;

/// <summary>
/// The one picture the laptop's window shows. A stream that starts takes it from the one before, which is told to go,
/// and only one of them holds a decoder at a time.
/// </summary>
internal sealed class PictureSlot : IDisposable
{
    private readonly Lock gate = new();
    private readonly SemaphoreSlim decoding = new(1, 1);
    private Turn? holder;

    public void Dispose() => decoding.Dispose();

    /// <summary>Gives the picture to a new stream. <paramref name="replaced"/> runs once, off this thread, if another takes it.</summary>
    public Turn Take(Action replaced)
    {
        var next = new Turn(this, replaced);
        Turn? before;
        lock (gate)
        {
            (before, holder) = (holder, next);
        }

        before?.Retire();
        return next;
    }

    internal sealed class Turn(PictureSlot slot, Action replaced) : IDisposable
    {
        private volatile bool retired;
        private bool entered;

        /// <summary>Another stream has the picture now: show nothing more, not even a note.</summary>
        public bool Replaced => retired;

        /// <summary>Asked before making a decoder: true once no other stream holds one.</summary>
        public bool Enter(TimeSpan patience) => entered || (entered = !retired && slot.decoding.Wait(patience));

        /// <summary>Called after the decoder is gone.</summary>
        public void Dispose()
        {
            lock (slot.gate)
            {
                if (slot.holder == this)
                {
                    slot.holder = null;
                }
            }

            if (entered)
            {
                entered = false;
                slot.decoding.Release();
            }
        }

        public void Retire()
        {
            retired = true;
            _ = Task.Run(replaced);
        }
    }
}
