namespace Edgepad.Streaming;

/// <summary>The four ways the phone can be a monitor, numbered as the protocol will carry them.</summary>
internal enum MirrorMode
{
    LaptopOnly = 0,
    PhoneOnly = 1,
    Duplicate = 2,
    Extend = 3,
}

internal enum MirrorPhase
{
    Off,
    On,

    /// <summary>Phone only, not kept yet.</summary>
    Trial,

    /// <summary>The monitor is taken away while Windows shows a secure desktop.</summary>
    Covered,
}

internal enum MirrorStep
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

internal readonly record struct MirrorAct(MirrorStep Step, MirrorMode Mode = default);

/// <summary>
/// When the monitor is there and in which mode. Pure: each call changes the state and answers what to do to Windows.
/// One thread owns it; only <see cref="Alive"/> may be called from any. The safeguard against a black laptop screen is
/// always taking the monitor away,
/// since Windows refuses a new layout while it shows a secure desktop.
/// </summary>
internal sealed class MirrorRules(TimeProvider clock)
{
    public static readonly TimeSpan Trial = TimeSpan.FromSeconds(10);
    public static readonly TimeSpan Silence = TimeSpan.FromSeconds(5);

    private long alive;
    private long trialFrom;
    private MirrorMode comeback;

    public MirrorPhase Phase { get; private set; }

    public MirrorMode Mode { get; private set; }

    public MirrorAct Start(MirrorMode mode)
    {
        if (Phase != MirrorPhase.Off)
        {
            return default;
        }

        Alive();
        Enter(mode);
        return new(MirrorStep.Add, mode);
    }

    public MirrorAct Choose(MirrorMode mode)
    {
        if (Phase == MirrorPhase.Off)
        {
            return default;
        }

        if (Phase == MirrorPhase.Covered)
        {
            // Phone only is never chosen over a secure desktop: nothing on the phone could be trusted to be seen.
            if (mode != MirrorMode.PhoneOnly)
            {
                comeback = mode;
            }

            return default;
        }

        if (mode == MirrorMode.PhoneOnly && Mode == MirrorMode.PhoneOnly)
        {
            return Keep();
        }

        Enter(mode);
        return new(MirrorStep.Apply, mode);
    }

    public MirrorAct Keep()
    {
        if (Phase == MirrorPhase.Trial)
        {
            Phase = MirrorPhase.On;
        }

        return default;
    }

    /// <summary>What Windows shows now, after Win+P say. Its Phone only is a trial like ours.</summary>
    public MirrorAct Observed(MirrorMode mode)
    {
        if (Phase is MirrorPhase.On or MirrorPhase.Trial && mode != Mode)
        {
            Enter(mode);
        }

        return default;
    }

    /// <summary>What was read back after a mode was applied.</summary>
    public MirrorAct Applied(MirrorMode asked, MirrorMode actual)
    {
        // The laptop screen stayed off although it was to come back: only removing the monitor is sure to bring it.
        if (asked != MirrorMode.PhoneOnly && actual == MirrorMode.PhoneOnly && Phase is MirrorPhase.On or MirrorPhase.Trial)
        {
            return Cover(asked);
        }

        return Observed(actual);
    }

    /// <param name="open">The desktop is the user's own: not locked and no permission prompt.</param>
    public MirrorAct Desktop(bool open)
    {
        if (!open)
        {
            return Phase is MirrorPhase.On or MirrorPhase.Trial && Mode == MirrorMode.PhoneOnly ? Cover(MirrorMode.Extend) : default;
        }

        if (Phase != MirrorPhase.Covered)
        {
            return default;
        }

        Enter(comeback);
        return new(MirrorStep.Add, comeback);
    }

    public void Alive() => Interlocked.Exchange(ref alive, clock.GetTimestamp());

    public MirrorAct Tick()
    {
        if (Phase != MirrorPhase.Off && clock.GetElapsedTime(Interlocked.Read(ref alive)) >= Silence)
        {
            return End();
        }

        return Phase == MirrorPhase.Trial && clock.GetElapsedTime(trialFrom) >= Trial ? Choose(MirrorMode.Extend) : default;
    }

    /// <summary>Stop, quit, suspend, session end, a lost phone or a lost monitor.</summary>
    public MirrorAct End()
    {
        if (Phase == MirrorPhase.Off)
        {
            return default;
        }

        Phase = MirrorPhase.Off;
        return new(MirrorStep.End);
    }

    private void Enter(MirrorMode mode)
    {
        Mode = mode;
        Phase = mode == MirrorMode.PhoneOnly ? MirrorPhase.Trial : MirrorPhase.On;
        trialFrom = clock.GetTimestamp();
    }

    private MirrorAct Cover(MirrorMode then)
    {
        comeback = then;
        Phase = MirrorPhase.Covered;
        return new(MirrorStep.Remove);
    }
}
