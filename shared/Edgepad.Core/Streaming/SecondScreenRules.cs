namespace Edgepad.Streaming;

/// <summary>The four ways the phone can be a monitor, numbered as the protocol will carry them.</summary>
internal enum SecondScreenMode
{
    LaptopOnly = 0,
    PhoneOnly = 1,
    Duplicate = 2,
    Extend = 3,
}

internal enum SecondScreenPhase
{
    Off,
    On,

    /// <summary>Phone only, not kept yet.</summary>
    Trial,

    /// <summary>The monitor is taken away while Windows shows a secure desktop.</summary>
    Covered,
}

internal enum SecondScreenStep
{
    None,

    /// <summary>Add the monitor, then apply the mode.</summary>
    Add,
    Apply,

    /// <summary>Take the monitor away, to be added again.</summary>
    Remove,

    /// <summary>Take the monitor away and put the layout from before back.</summary>
    End,
}

internal readonly record struct SecondScreenAct(SecondScreenStep Step, SecondScreenMode Mode = default);

/// <summary>
/// When the monitor is there and in which mode. Pure: each call changes the state and answers what to do to Windows.
/// One thread owns it; only <see cref="Alive"/> may be called from any. The safeguard against a black laptop screen is
/// always taking the monitor away, since Windows refuses a new layout while it shows a secure desktop.
/// </summary>
internal sealed class SecondScreenRules(TimeProvider clock)
{
    public static readonly TimeSpan Trial = TimeSpan.FromSeconds(10);
    public static readonly TimeSpan Silence = TimeSpan.FromSeconds(5);

    private long alive;
    private long trialFrom;
    private bool offered;
    private bool refused;
    private SecondScreenMode comeback;

    public SecondScreenPhase Phase { get; private set; }

    public SecondScreenMode Mode { get; private set; }

    /// <summary>Why the second screen could not be set up, or null; kept until the next start.</summary>
    public string? Failure { get; private set; }

    // From Start until Windows has answered, or the user chooses.
    private bool starting;

    /// <summary>Phone only is on and Keep is asked for: not before Windows has switched.</summary>
    public bool AwaitingKeep => Phase == SecondScreenPhase.Trial && offered;

    public SecondScreenAct Start(SecondScreenMode mode)
    {
        if (Phase != SecondScreenPhase.Off)
        {
            return default;
        }

        Alive();
        refused = false;
        Failure = null;
        starting = mode == SecondScreenMode.Extend;
        Enter(mode);
        return new(SecondScreenStep.Add, mode);
    }

    public SecondScreenAct Choose(SecondScreenMode mode)
    {
        if (Phase == SecondScreenPhase.Off)
        {
            return default;
        }

        if (Phase == SecondScreenPhase.Covered)
        {
            // Phone only is never chosen over a secure desktop: nothing on the phone could be trusted to be seen.
            if (mode != SecondScreenMode.PhoneOnly)
            {
                comeback = mode;
            }

            return default;
        }

        starting = false;
        if (mode == SecondScreenMode.PhoneOnly && Mode == SecondScreenMode.PhoneOnly)
        {
            return Keep();
        }

        Enter(mode);
        return new(SecondScreenStep.Apply, mode);
    }

    public SecondScreenAct Keep()
    {
        // A Keep before the switch would wave through a picture nobody has seen.
        if (AwaitingKeep)
        {
            Phase = SecondScreenPhase.On;
        }

        return default;
    }

    /// <summary>What Windows shows now, after Win+P say. Its Phone only is a trial like ours.</summary>
    public SecondScreenAct Observed(SecondScreenMode mode)
    {
        if (Phase is SecondScreenPhase.On or SecondScreenPhase.Trial && mode != Mode)
        {
            Enter(mode);
            Switched(mode);
        }

        return default;
    }

    /// <summary>What was read back after a mode was applied.</summary>
    public SecondScreenAct Applied(SecondScreenMode asked, SecondScreenMode actual)
    {
        // A start never settles for showing the laptop's own screen instead.
        var first = starting && asked == SecondScreenMode.Extend;
        starting = false;
        if (first && actual is SecondScreenMode.Duplicate or SecondScreenMode.LaptopOnly)
        {
            return Fail("Windows refused Extend");
        }

        // The laptop screen stayed off although it was to come back: only removing the monitor is sure to bring it.
        if (asked != SecondScreenMode.PhoneOnly && actual == SecondScreenMode.PhoneOnly && Phase is SecondScreenPhase.On or SecondScreenPhase.Trial)
        {
            // Refused twice: taking the monitor away and adding it again would only go on for ever.
            if (refused)
            {
                return End();
            }

            refused = true;
            return Cover(asked);
        }

        if (actual == asked && asked != SecondScreenMode.PhoneOnly)
        {
            refused = false;
        }

        _ = Observed(actual);
        Switched(actual);
        return default;
    }

    /// <param name="open">The desktop is the user's own: not locked and no permission prompt.</param>
    public SecondScreenAct Desktop(bool open)
    {
        if (!open)
        {
            return Phase is SecondScreenPhase.On or SecondScreenPhase.Trial && Mode == SecondScreenMode.PhoneOnly ? Cover(SecondScreenMode.Extend) : default;
        }

        if (Phase != SecondScreenPhase.Covered)
        {
            return default;
        }

        Enter(comeback);
        return new(SecondScreenStep.Add, comeback);
    }

    public void Alive() => Interlocked.Exchange(ref alive, clock.GetTimestamp());

    public SecondScreenAct Tick()
    {
        if (Phase != SecondScreenPhase.Off && clock.GetElapsedTime(Interlocked.Read(ref alive)) >= Silence)
        {
            return End();
        }

        return AwaitingKeep && clock.GetElapsedTime(trialFrom) >= Trial ? Choose(SecondScreenMode.Extend) : default;
    }

    /// <summary>The second screen could not be set up: it ends, and says why.</summary>
    public SecondScreenAct Fail(string why)
    {
        Failure = why;
        return End();
    }

    /// <summary>Stop, quit, suspend, session end, a lost phone or a lost monitor.</summary>
    public SecondScreenAct End()
    {
        if (Phase == SecondScreenPhase.Off)
        {
            return default;
        }

        Phase = SecondScreenPhase.Off;
        return new(SecondScreenStep.End);
    }

    private void Enter(SecondScreenMode mode)
    {
        Mode = mode;
        Phase = mode == SecondScreenMode.PhoneOnly ? SecondScreenPhase.Trial : SecondScreenPhase.On;
        offered = false;
    }

    // Windows is in Phone only now: the ten seconds start, once.
    private void Switched(SecondScreenMode mode)
    {
        if (mode == SecondScreenMode.PhoneOnly && Phase == SecondScreenPhase.Trial && !offered)
        {
            offered = true;
            trialFrom = clock.GetTimestamp();
        }
    }

    private SecondScreenAct Cover(SecondScreenMode then)
    {
        comeback = then;
        Phase = SecondScreenPhase.Covered;
        return new(SecondScreenStep.Remove);
    }
}
