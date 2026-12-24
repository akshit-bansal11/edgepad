using System.Diagnostics;
using System.Text;
using static System.FormattableString;

namespace Edgepad.Transfer;

/// <summary>
/// The speed lab's other direction: one file the laptop sends, timed on the sending thread. Each send takes the next of
/// R1 to R6, in step with the phone's receiving variants (both count from their app's start). Only R5 and R6 change this
/// end: a large send buffer and no slowing for the phone's input.
/// </summary>
internal sealed class SpeedLabSend
{
    private const int SendBytes = 4 * 1024 * 1024;
    private static int sends;

    /// <summary>The file being sent on this thread, or null.</summary>
    [ThreadStatic]
    internal static SpeedLabSend? Current;

    private readonly long started = Stopwatch.GetTimestamp();
    private readonly int number = Interlocked.Increment(ref sends);

    private int Variant => ((number - 1) % 6) + 1;

    internal bool NoPacing => Variant >= 5;

    /// <summary>Sets the transfer socket's send buffer, when above 0, and answers what it is.</summary>
    internal Func<int, int>? SendBuffer { get; init; }

    private int sendBuffer = -1;

    internal long ReadyTicks { get; set; }

    internal long ReadTicks { get; set; }

    internal long EncodeTicks { get; set; }

    internal long SendTicks { get; set; }

    internal long SocketTicks { get; set; }

    internal long CardTicks { get; set; }

    internal long BusyTicks { get; set; }

    internal long DigestTicks { get; set; }

    internal long AnswerTicks { get; set; }

    internal int BusyBatches { get; set; }

    internal int ControlChunks { get; set; }

    internal void Ready() => sendBuffer = SendBuffer?.Invoke(NoPacing ? SendBytes : 0) ?? -1;

    internal string Line(ulong bytes, string code)
    {
        var total = Stopwatch.GetTimestamp() - started;
        var kBps = total <= 0 ? 0 : (long)(bytes / 1000d * Stopwatch.Frequency / total);
        return Invariant($"Speed lab send v=R{Variant} n={number} code={code} bytes={bytes} kBps={kBps} total={SpeedLab.Ms(total)} ") +
            Invariant($"ready={SpeedLab.Ms(ReadyTicks)} read={SpeedLab.Ms(ReadTicks)} encode={SpeedLab.Ms(EncodeTicks)} ") +
            Invariant($"encrypt={SpeedLab.Ms(SendTicks - SocketTicks)} socketWait={SpeedLab.Ms(SocketTicks)} card={SpeedLab.Ms(CardTicks)} ") +
            Invariant($"busyWait={SpeedLab.Ms(BusyTicks)} busy={BusyBatches} digestWait={SpeedLab.Ms(DigestTicks)} ") +
            Invariant($"phoneAnswer={SpeedLab.Ms(AnswerTicks)} controlChunks={ControlChunks} sndbuf={sendBuffer}");
    }
}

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
