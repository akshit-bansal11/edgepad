using Edgepad.Platform;

namespace Edgepad.Streaming;

/// <summary>
/// logind's LockedHint, asked afresh each time: false only when it says so. A locker that never sets it is caught by the
/// viewing bar's probe, which sees its full-screen window over the bar.
/// </summary>
internal sealed class ScreenLock : IDisposable
{
    private readonly Bus bus = Bus.OnSystem();

    public bool Locked() => SessionWatch.LockedOf(SessionWatch.Read(bus)) != false;

    public void Dispose() => bus.Dispose();
}
