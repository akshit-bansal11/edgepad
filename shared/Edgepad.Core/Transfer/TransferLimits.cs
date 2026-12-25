namespace Edgepad.Transfer;

/// <summary>
/// The wire status of an XFER_STATUS frame, in the order protocol 6 numbers them. The last two (0xF0 and 0xF1) are this
/// process's own answers from <see cref="TransferSender.Send"/>, never put on the wire; they sit far above the wire range so a
/// new wire status can never collide with them, and a frame that carries one is dropped as unknown.
/// </summary>
internal enum XferCode : byte
{
    /// <summary>Receiver to sender: go ahead, starting at the frame's offset.</summary>
    Ready = 0,

    /// <summary>Receiver to sender: the contiguous bytes held so far.</summary>
    Progress = 1,
    Saved = 2,
    BadHash = 3,
    Rejected = 4,
    WriteFailed = 5,
    Cancelled = 6,
    Busy = 7,

    /// <summary>Either side: this end holds the transfer; the offset is the bytes it has sent or holds.</summary>
    Paused = 8,

    /// <summary>Either side: this end lets go of its hold. The receiver follows it with READY at the bytes it holds.</summary>
    Resume = 9,

    /// <summary>Local only: no answer came in time.</summary>
    TimedOut = 0xF0,

    /// <summary>Local only: the session ended under the transfer.</summary>
    SessionEnded = 0xF1,

    /// <summary>Local only: the peer said a person stopped the transfer (TEXT XFER_STOP) and then cancelled it.</summary>
    Stopped = 0xF2,
}

/// <summary>The numbers both ends of a transfer hold to. D-XFER in the 5.0.0 plan.</summary>
internal static class TransferLimits
{
    /// <summary>The transfer id a TEXT XFER_STOP names: 1..255 in ASCII digits and nothing else.</summary>
    public static bool TryParseStop(string value, out byte id) =>
        byte.TryParse(value, System.Globalization.NumberStyles.None, System.Globalization.CultureInfo.InvariantCulture, out id) && id > 0;

    /// <summary>The most one file may be: 2 GiB.</summary>
    public const ulong MaxBytes = 2UL * 1024 * 1024 * 1024;

    /// <summary>Free space that must remain after the file, so a transfer cannot fill the disk.</summary>
    public const long FreeSpaceMargin = 64L * 1024 * 1024;

    /// <summary>The smallest file a FAT or FAT32 volume cannot hold: 4 GiB.</summary>
    public const ulong FatLimit = 4UL * 1024 * 1024 * 1024;

    /// <summary>
    /// The most one file may be. <see cref="MaxBytes"/>, unless <c>bigfiles</c> is in force on a network link: then no cap but
    /// the receiver's free space, which it checks on BEGIN. Bluetooth keeps <see cref="MaxBytes"/>.
    /// </summary>
    public static ulong CapFor(bool bigFiles, bool bluetooth) =>
        bigFiles && !bluetooth ? (ulong)(long.MaxValue - FreeSpaceMargin) : MaxBytes;

    /// <summary>The receiver answers PROGRESS each time this many more bytes are held.</summary>
    public const ulong ProgressEveryBytes = 256 * 1024;

    /// <summary>A partial file older than this is deleted when the receiver is created.</summary>
    public static readonly TimeSpan PartialKept = TimeSpan.FromDays(7);

    /// <summary>How long a sender waits for READY, and for the last answer after END.</summary>
    public static readonly TimeSpan AnswerTimeout = TimeSpan.FromSeconds(30);

    /// <summary>
    /// How much longer than <see cref="AnswerTimeout"/> the answer to END may take for a file of <paramref name="size"/> bytes:
    /// the receiver says nothing while it saves it. Slow storage, 10 MB/s, and never more than 30 minutes.
    /// </summary>
    public static TimeSpan SaveAllowance(ulong size) => TimeSpan.FromSeconds(Math.Min(size / 10_000_000d, MaxSaveAllowance.TotalSeconds));

    /// <summary>The most <see cref="SaveAllowance"/> gives.</summary>
    public static readonly TimeSpan MaxSaveAllowance = TimeSpan.FromMinutes(30);

    /// <summary>
    /// How long a transfer socket may stay quiet while its file is held or being saved: past the longest answer to END, so the
    /// socket never ends a wait the sender still allows. A pause ends the transfer itself at its own, shorter cap.
    /// </summary>
    public static readonly TimeSpan HeldSocketCap = MaxSaveAllowance + AnswerTimeout + AnswerTimeout;

    /// <summary>A receiver lets go of a transfer that has had no chunk for this long; the part stays for a resume.</summary>
    public static readonly TimeSpan IdleDrop = TimeSpan.FromSeconds(30);

    /// <summary>How often a sender still hashing after its last chunk shows the receiver it is there, well inside <see cref="IdleDrop"/>.</summary>
    public static readonly TimeSpan KeepAlive = TimeSpan.FromSeconds(10);

    /// <summary>
    /// A transfer held this long (by either side) ends as CANCELLED, the part kept. While held, the answer timeout and
    /// <see cref="IdleDrop"/> do not run.
    /// </summary>
    public static readonly TimeSpan PauseCap = TimeSpan.FromMinutes(10);

    /// <summary>The most of a file name kept, in UTF-8 bytes.</summary>
    public const int MaxNameBytes = 120;

    /// <summary>The longest extension kept when a name is cut, in UTF-8 bytes.</summary>
    public const int MaxExtensionBytes = 20;

    public const string PartialExtension = ".part";
}
