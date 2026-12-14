using System.Diagnostics.CodeAnalysis;

namespace Edgepad.Net;

/// <summary>
/// A blocking read that has no timeout of its own, bounded by one. When the wait runs out first, the timer logs and
/// calls <c>giveUp</c>, which must close the link so the blocked read ends. A flag is claimed by whichever of the timer
/// and the read gets there first, and the other then does nothing: disposing the timer does not wait for a callback
/// already under way, so a read that lands right at the deadline can come back after the link was closed, and is not
/// used.
/// </summary>
internal static class ReadDeadline
{
    /// <summary>
    /// Runs <paramref name="read"/>, giving up after <paramref name="wait"/>. True, with what it read, when the read
    /// finished first; false when the wait ran out, <paramref name="expired"/> having been logged and
    /// <paramref name="giveUp"/> called. The read's own exceptions propagate, except that with
    /// <paramref name="quietOnceGivenUp"/> the <see cref="IOException"/> or <see cref="ObjectDisposedException"/> that
    /// closing the link under it causes is a plain false.
    /// </summary>
    public static bool TryRead<T>(
        Func<T> read,
        TimeSpan wait,
        string expired,
        Action<string> log,
        Action giveUp,
        [MaybeNullWhen(false)] out T value,
        bool quietOnceGivenUp = false)
    {
        var claimed = 0;
        T got;
        using (new System.Threading.Timer(
            _ =>
            {
                if (Interlocked.Exchange(ref claimed, 1) != 0)
                {
                    return;
                }

                log(expired);
                giveUp();
            },
            null,
            wait,
            Timeout.InfiniteTimeSpan))
        {
            try
            {
                got = read();
            }
            catch (Exception e) when (quietOnceGivenUp && (e is IOException or ObjectDisposedException) && Volatile.Read(ref claimed) != 0)
            {
                value = default;
                return false;
            }
        }

        if (Interlocked.Exchange(ref claimed, 1) != 0)
        {
            value = default;
            return false;
        }

        value = got;
        return true;
    }
}
