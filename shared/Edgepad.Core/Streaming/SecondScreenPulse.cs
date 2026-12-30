namespace Edgepad.Streaming;

/// <summary>
/// Whether the second screen's worker still gets on. The driver is pinged only while it does: a call into Windows that
/// never returns stops the 5 s silence check and the 10 s trial, and then the driver's own watchdog must take the
/// monitor away. Any thread.
/// </summary>
internal sealed class SecondScreenPulse(TimeProvider clock)
{
    /// <summary>Over the 5 s a refused layout is tried for, with room for the calls themselves.</summary>
    public static readonly TimeSpan Limit = TimeSpan.FromSeconds(10);

    private long last = clock.GetTimestamp();

    public bool Fresh => clock.GetElapsedTime(Interlocked.Read(ref last)) < Limit;

    public void Beat() => Interlocked.Exchange(ref last, clock.GetTimestamp());
}
