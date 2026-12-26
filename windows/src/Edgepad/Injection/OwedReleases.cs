namespace Edgepad.Injection;

/// <summary>
/// Releases Windows refused (a locked screen, an elevated window). A key or button pressed before that would stay down,
/// so each is sent again every half second until Windows takes it. One list for the process: it outlives the session
/// that pressed. Safe from any thread.
/// </summary>
internal sealed class OwedReleases(Func<NativeInput[], bool> send, bool timed = true)
{
    private const int RetryMs = 500;

    private readonly Lock gate = new();
    private readonly Dictionary<int, NativeInput> owed = [];
    private bool retrying;

    public static OwedReleases Shared { get; } = new(InputInjector.SendToWindows);

    public void Owe(int id, NativeInput up)
    {
        lock (gate)
        {
            owed[id] = up;
            if (timed && !retrying)
            {
                retrying = true;
                _ = Task.Run(RetryUntilTaken);
            }
        }
    }

    public void Forget(int id)
    {
        lock (gate)
        {
            _ = owed.Remove(id);
        }
    }

    public void Retry()
    {
        lock (gate)
        {
            foreach (var (id, up) in owed.ToArray())
            {
                if (send([up]))
                {
                    _ = owed.Remove(id);
                }
            }
        }
    }

    private async Task RetryUntilTaken()
    {
        while (true)
        {
            await Task.Delay(RetryMs).ConfigureAwait(false);
            Retry();
            lock (gate)
            {
                if (owed.Count == 0)
                {
                    retrying = false;
                    return;
                }
            }
        }
    }
}
