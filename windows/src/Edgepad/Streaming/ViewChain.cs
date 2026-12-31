using Edgepad.Protocol;

namespace Edgepad.Streaming;

/// <summary>One way from an access unit to the window: its own decoder and drawing. One thread.</summary>
internal interface IViewPath : IDisposable
{
    bool OnCard { get; }

    /// <summary>The monitor this way was made for.</summary>
    nint Monitor { get; }

    double DecodeMs { get; }

    double ConvertMs { get; }

    double PresentMs { get; }

    /// <summary>Decodes one unit and shows what comes out; false when nothing did.</summary>
    bool Show(byte[] unit, long time100ns);
}

/// <summary>
/// The graphics card's way while it works, else the processor's. A way that does not start or fails in the middle is
/// freed, and a way made in the middle of a stream waits for a key frame, which it asks for. A card that was removed or
/// reset (sleep, a driver update) is taken again a few times; any other failure leaves the processor until the window
/// moves to another monitor. The reason is logged once each time the card is given up. A <see cref="GraphicsTrial"/>
/// watches for the failure that ends the app instead.
/// </summary>
internal sealed class ViewChain(Func<IViewPath?> card, Func<IViewPath?> processor, Action askKey, GraphicsTrial? trial = null) : IDisposable
{
    internal const int MaxLost = 3;

    private bool cardOff;
    private bool needKey;
    private int lost;

    /// <summary>The way in use; null before the next picture makes one.</summary>
    public IViewPath? Path { get; private set; }

    /// <summary>Whether a unit can start a decoder: it holds an IDR slice.</summary>
    public static bool IsKey(ReadOnlySpan<byte> unit)
    {
        for (var i = 0; i + 3 < unit.Length; i++)
        {
            if (unit[i] == 0 && unit[i + 1] == 0 && unit[i + 2] == 1 && (unit[i + 3] & 0x1F) == 5)
            {
                return true;
            }
        }

        return false;
    }

    /// <summary>True when a picture was shown. Throws <see cref="NotSupportedException"/> when no way can.</summary>
    public bool Show(byte[] unit, long time100ns)
    {
        if (needKey && !IsKey(unit))
        {
            return false;
        }

        needKey = false;
        Path ??= Make();
        try
        {
            var shown = Path.Show(unit, time100ns);
            if (shown && Path.OnCard)
            {
                trial?.Made();
            }

            Check();
            return shown;
        }
        catch (Exception e) when (Path.OnCard)
        {
            // Drivers report a refusal as whatever exception matches the HRESULT.
            // DXGI_ERROR_DEVICE_REMOVED, DEVICE_HUNG and DEVICE_RESET.
            if ((uint)e.HResult is not (0x887A0005 or 0x887A0006 or 0x887A0007) || ++lost > MaxLost)
            {
                cardOff = true;
            }

            Log.Write($"The phone's picture {(cardOff ? "is drawn by the processor" : "takes the graphics card again")}: 0x{e.HResult:X8} {e.Message}");
            Restart();
            return false;
        }
    }

    /// <summary>Frees the way in use; the next picture makes one. For a new size, whose first unit is a key frame.</summary>
    public void Reset()
    {
        try
        {
            Path?.Dispose();
        }
        finally
        {
            trial?.End();
        }

        Path = null;
        needKey = false;
    }

    /// <summary>Takes the trial's mark away once the card's way has run long enough; a still screen shows nothing new.</summary>
    public void Check() => trial?.Check();

    /// <summary>The same in the middle of a stream: a key frame is asked for and waited for.</summary>
    public void Restart()
    {
        Reset();
        needKey = true;
        askKey();
    }

    /// <summary>The window is on another monitor: its card is tried, whatever the last one did.</summary>
    public void Moved()
    {
        (cardOff, lost) = (false, 0);
        Restart();
    }

    public void Dispose() => Reset();

    private IViewPath Make()
    {
        var why = "";
        if (!cardOff && trial is not null && !trial.Begin(out why))
        {
            cardOff = true;
            Log.Write($"The phone's picture is drawn by the processor: {why}");
        }

        if (!cardOff)
        {
            try
            {
                if (card() is { } direct)
                {
                    return direct;
                }

                cardOff = true;
                Log.Write("The phone's picture is drawn by the processor: the graphics card's way did not start");
            }
            catch (Exception e)
            {
                cardOff = true;
                Log.Write($"The phone's picture is drawn by the processor: 0x{e.HResult:X8} {e.Message}");
            }

            trial?.End();
        }

        return processor() ?? throw new NotSupportedException("This laptop cannot show the phone's picture");
    }
}

/// <summary>RATE, the most pictures a second this screen shows, sent when it differs from what was last said. Any thread.</summary>
internal sealed class RateTeller(Action<byte[]> send)
{
    private readonly Lock gate = new();
    private int told;

    /// <summary><paramref name="hertz"/> gives the monitor's rate, 0 when Windows does not say; asked under the lock.</summary>
    public void Tell(Func<int> hertz)
    {
        lock (gate)
        {
            var said = hertz();
            var rate = said <= 0 ? 60 : Math.Clamp(said, RateControl.MinFps, RateControl.MaxFps);
            if (rate == told)
            {
                return;
            }

            told = rate;
            // Flexible: the phone moves below it as the connection allows.
            send(MediaWire.Encode(MediaType.Rate, [(byte)rate, 0]));
        }
    }
}
