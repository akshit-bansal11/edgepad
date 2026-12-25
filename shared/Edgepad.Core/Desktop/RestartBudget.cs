namespace Edgepad.DesktopApp;

/// <summary>At most <paramref name="max"/> takes within any <paramref name="window"/>. Not thread-safe.</summary>
internal sealed class RestartBudget(int max, TimeSpan window)
{
    private readonly Queue<DateTimeOffset> taken = new();

    public bool TryTake(DateTimeOffset now)
    {
        while (taken.TryPeek(out var oldest) && now - oldest >= window)
        {
            taken.Dequeue();
        }

        if (taken.Count >= max)
        {
            return false;
        }

        taken.Enqueue(now);
        return true;
    }

    public void Reset() => taken.Clear();
}
