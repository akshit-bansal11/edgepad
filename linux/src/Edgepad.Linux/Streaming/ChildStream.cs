using System.ComponentModel;
using System.Diagnostics;

namespace Edgepad.Streaming;

/// <summary>
/// A child process whose standard output is read as it comes, without a shell. One thread reads and disposes;
/// <see cref="Kill"/> may come from any. What it writes to standard error is thrown away: it names devices.
/// </summary>
internal sealed class ChildStream : IDisposable
{
    private readonly Lock gate = new();
    private readonly Process process;
    private readonly byte[] buffer = new byte[64 * 1024];
    private Task<int>? pending;
    private bool disposed;

    private ChildStream(Process process)
    {
        this.process = process;
        Id = process.Id;
        process.StandardInput.Close();
        _ = process.StandardError.BaseStream.CopyToAsync(Stream.Null);
    }

    public int Id { get; }

    /// <summary>True once the output has ended.</summary>
    public bool Ended { get; private set; }

    /// <summary>The running child, or null when it could not be started.</summary>
    public static ChildStream? Start(string file, IReadOnlyList<string> arguments)
    {
        var info = new ProcessStartInfo(file)
        {
            UseShellExecute = false,
            RedirectStandardInput = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
        };
        foreach (var argument in arguments)
        {
            info.ArgumentList.Add(argument);
        }

        try
        {
            return Process.Start(info) is { } process ? new ChildStream(process) : null;
        }
        catch (Exception e) when (e is Win32Exception or InvalidOperationException or IOException)
        {
            Log.Write($"The screen encoder could not be started: {e.GetType().Name}");
            return null;
        }
    }

    /// <summary>What arrived within <paramref name="wait"/>, valid until the next call; empty when nothing did.</summary>
    public ReadOnlySpan<byte> Read(TimeSpan wait)
    {
        if (Ended)
        {
            return default;
        }

        pending ??= process.StandardOutput.BaseStream.ReadAsync(buffer, 0, buffer.Length);
        try
        {
            if (!pending.Wait(wait))
            {
                return default;
            }

            var read = pending.Result;
            pending = null;
            Ended = read == 0;
            return buffer.AsSpan(0, read);
        }
        catch (AggregateException e) when (e.InnerException is IOException or ObjectDisposedException)
        {
            Ended = true;
            return default;
        }
    }

    /// <summary>Kills the child and waits up to a second for it to be gone.</summary>
    public void Kill()
    {
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            try
            {
                process.Kill(entireProcessTree: true);
                _ = process.WaitForExit(1000);
            }
            catch (Exception e) when (e is InvalidOperationException or Win32Exception)
            {
                // Already gone.
            }
        }
    }

    public void Dispose()
    {
        Kill();
        lock (gate)
        {
            if (!disposed)
            {
                disposed = true;
                process.Dispose();
            }
        }
    }
}
