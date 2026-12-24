using System.Diagnostics;
using static System.FormattableString;

namespace Edgepad.Transfer;

/// <summary>
/// The transfer speed lab: never merged. One file's time on the laptop, counted only on the transfer socket's read thread
/// (and, for the save, wherever it runs). No names, addresses or contents.
/// </summary>
internal sealed class SpeedLab(string variant, int receiveBuffer)
{
    internal const string Mark = "lab:";
    internal const string Done = "lab:done";
    internal const int SocketBytes = 1024 * 1024;

    /// <summary>The file arriving on this thread, or null on every other thread and between files.</summary>
    [ThreadStatic]
    internal static SpeedLab? Current;

    private readonly long started = Stopwatch.GetTimestamp();

    internal long SocketTicks { get; set; }

    internal long DecryptTicks { get; set; }

    internal long WriteTicks { get; set; }

    internal long HashTicks { get; set; }

    internal long ReadyTicks { get; set; }

    internal long Bytes { get; set; }

    internal long EndAt { get; set; }

    internal static long Ms(long ticks) => ticks * 1000 / Stopwatch.Frequency;

    internal string Line()
    {
        var total = Stopwatch.GetTimestamp() - started;
        return Invariant($"Speed lab v={variant} bytes={Bytes} total={Ms(total)} ready={Ms(ReadyTicks)} socketWait={Ms(SocketTicks)} decrypt={Ms(DecryptTicks)} write={Ms(WriteTicks)} hash={Ms(HashTicks)} rcvbuf={receiveBuffer}");
    }
}
