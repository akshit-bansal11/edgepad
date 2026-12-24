using System.Buffers;
using System.Security.Cryptography;

namespace Edgepad.Relay;

/// <summary>One open wait request.</summary>
internal sealed class Waiter(byte[] tokenHash)
{
    public byte[] TokenHash { get; } = tokenHash;

    /// <summary>101 when a join claimed it, otherwise the status the wait is answered with.</summary>
    public TaskCompletionSource<int> Outcome { get; } = new(TaskCreationOptions.RunContinuationsAsynchronously);

    /// <summary>The waiting side's stream once it has its 101, or null when it left first.</summary>
    public TaskCompletionSource<(HttpContext Context, Stream Stream)?> Upgraded { get; } =
        new(TaskCreationOptions.RunContinuationsAsynchronously);

    public TaskCompletionSource Finished { get; } = new(TaskCreationOptions.RunContinuationsAsynchronously);
}

/// <summary>Who is waiting, one per id and kind, and how many pairs are joined.</summary>
public sealed class Pairing(RelayOptions options)
{
    private readonly Lock gate = new();
    private readonly Dictionary<(string Id, string Kind), Waiter> waiting = [];
    private int splices;

    public int Waiting
    {
        get
        {
            lock (gate)
            {
                return waiting.Count;
            }
        }
    }

    internal (Waiter? Waiter, int Refused) Add((string Id, string Kind) key, byte[] tokenHash)
    {
        lock (gate)
        {
            if (waiting.TryGetValue(key, out var old))
            {
                if (!CryptographicOperations.FixedTimeEquals(old.TokenHash, tokenHash))
                {
                    return (null, StatusCodes.Status409Conflict);
                }

                old.Outcome.SetResult(StatusCodes.Status410Gone);
            }
            else if (waiting.Count >= options.MaxWaiters)
            {
                return (null, StatusCodes.Status503ServiceUnavailable);
            }

            var waiter = new Waiter(tokenHash);
            waiting[key] = waiter;
            return (waiter, 0);
        }
    }

    /// <summary>Takes the waiter for a join. No waiter and a wrong token are answered alike.</summary>
    internal (Waiter? Waiter, int Refused) Claim((string Id, string Kind) key, byte[] tokenHash)
    {
        lock (gate)
        {
            if (!waiting.TryGetValue(key, out var waiter) || !CryptographicOperations.FixedTimeEquals(waiter.TokenHash, tokenHash))
            {
                return (null, StatusCodes.Status404NotFound);
            }

            if (splices >= options.MaxSplices)
            {
                return (null, StatusCodes.Status503ServiceUnavailable);
            }

            waiting.Remove(key);
            splices++;
            waiter.Outcome.SetResult(StatusCodes.Status101SwitchingProtocols);
            return (waiter, 0);
        }
    }

    /// <summary>False when the waiter is no longer the one registered: its outcome is already set.</summary>
    internal bool Remove((string Id, string Kind) key, Waiter waiter)
    {
        lock (gate)
        {
            return waiting.TryGetValue(key, out var current) && current == waiter && waiting.Remove(key);
        }
    }

    internal void Release()
    {
        lock (gate)
        {
            splices--;
        }
    }
}

/// <summary>Copies both ways until either side ends, or nothing moves for the idle time.</summary>
internal static class Splice
{
    private const int BufferBytes = 16 * 1024;
    private static readonly byte[] Joined = [0x01];

    public static async Task Run(
        (HttpContext Context, Stream Stream) waiting,
        (HttpContext Context, Stream Stream) joining,
        TimeSpan idle,
        CancellationToken stopping)
    {
        using var end = CancellationTokenSource.CreateLinkedTokenSource(stopping);
        end.CancelAfter(idle);

        var there = Pump(waiting.Stream, joining.Stream, idle, end);
        var back = Pump(joining.Stream, waiting.Stream, idle, end);
        await Task.WhenAny(there, back);

        // Ended by silence or shutdown: cut both, since a side that stopped reading would hold a clean close open.
        var cut = end.IsCancellationRequested;
        await end.CancelAsync();
        await Task.WhenAll(there, back);
        if (cut)
        {
            waiting.Context.Abort();
            joining.Context.Abort();
        }
    }

    /// <summary>Tells <paramref name="to"/> it is joined, then passes on what <paramref name="from"/> sends.</summary>
    private static async Task Pump(Stream from, Stream to, TimeSpan idle, CancellationTokenSource end)
    {
        var buffer = ArrayPool<byte>.Shared.Rent(BufferBytes);
        try
        {
            await to.WriteAsync(Joined, end.Token);
            await to.FlushAsync(end.Token);
            int read;
            while ((read = await from.ReadAsync(buffer, end.Token)) > 0)
            {
                end.CancelAfter(idle);
                await to.WriteAsync(buffer.AsMemory(0, read), end.Token);
                await to.FlushAsync(end.Token);
                end.CancelAfter(idle);
            }
        }
        catch (Exception e) when (e is IOException or OperationCanceledException or ObjectDisposedException)
        {
            // Either side going away is how a splice ends.
        }
        finally
        {
            ArrayPool<byte>.Shared.Return(buffer);
        }
    }
}
