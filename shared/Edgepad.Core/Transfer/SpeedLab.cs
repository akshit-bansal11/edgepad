using System.Diagnostics;
using System.Text;
using static System.FormattableString;

namespace Edgepad.Transfer;

/// <summary>
/// The transfer speed lab: never merged. One file's time on the laptop, counted only on the transfer socket's read thread
/// (and, for the save, wherever it runs). No names, addresses or contents.
/// </summary>
internal sealed class SpeedLab(string variant, int receiveBuffer, long accepted)
{
    internal const string Mark = "lab:";
    internal const string Done = "lab:done";
    internal const int SocketBytes = 1024 * 1024;

    /// <summary>The file arriving on this thread, or null on every other thread and between files.</summary>
    [ThreadStatic]
    internal static SpeedLab? Current;

    private readonly long started = Stopwatch.GetTimestamp();

    private readonly StringBuilder steps = new();

    private readonly long origin = accepted;

    private long last = accepted;

    internal long LastByteAt { get; set; }

    internal long SocketTicks { get; set; }

    internal long DecryptTicks { get; set; }

    internal long WriteTicks { get; set; }

    internal long HashTicks { get; set; }

    internal long ReadyTicks { get; set; }

    internal long Bytes { get; set; }

    internal long EndAt { get; set; }

    internal static long Ms(long ticks) => ticks * 1000 / Stopwatch.Frequency;

    /// <summary>One step: the time since the one before, so the steps add up to the time since the socket was accepted.</summary>
    internal void Lap(string name, long at = 0)
    {
        var now = at == 0 ? Stopwatch.GetTimestamp() : at;
        steps.Append(Invariant($" {name}={Ms(now - origin) - Ms(last - origin)}"));
        last = now;
    }

    /// <summary>The steps in order and their sum.</summary>
    internal string Steps() => Invariant($"steps total={Ms(last - origin)}{steps}");

    internal string Line()
    {
        var total = Stopwatch.GetTimestamp() - started;
        return Invariant($"Speed lab v={variant} bytes={Bytes} total={Ms(total)} ready={Ms(ReadyTicks)} socketWait={Ms(SocketTicks)} decrypt={Ms(DecryptTicks)} write={Ms(WriteTicks)} hash={Ms(HashTicks)} rcvbuf={receiveBuffer}");
    }
}
