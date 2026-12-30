using System.Reflection;
using Edgepad.Gamepad;
using Edgepad.Protocol;
using Nefarius.ViGEm.Client.Exceptions;
using Nefarius.ViGEm.Client.Targets;
using Nefarius.ViGEm.Client.Targets.Xbox360;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// What a laptop without ViGEmBus does, which is the state most laptops are in: the driver is a separate
/// install. Nothing here opens the real client — every pad is handed one that throws what an absent driver
/// throws — so these prove the same thing on a build machine as on a desk that does have it, and neither
/// machine ends up with a controller plugged into it. The paths that need the driver (a pad that plugs in,
/// and the attach-failed answer) have no test: a fake client cannot produce a real Xbox360 target.
/// </summary>
public sealed class VirtualPadTests
{
    [Fact]
    public void AMissingDriverIsAnAnswerAndNeverAnException()
    {
        using var pad = NoDriver();

        // The four things a session asks of it, none of which may throw: an escape from any of them would
        // take the session thread, and with it the link and everything the phone was holding down.
        Assert.Equal(PadStatus.NoDriver, pad.Probe());
        Assert.Equal(PadStatus.NoDriver, pad.Attach());
        Assert.Equal(PadStatus.NoDriver, pad.Detach());
        Assert.False(pad.Update(new PadState((ushort)PadButton.A, 255, 0, -32768, 0, 0, 0)));
    }

    [Fact]
    public void AButtonBitOutsideTheDefinedSetIsDroppedAndTheRestKept()
    {
        const ushort Everything = 0xFFFF;
        Assert.Equal((ushort)0xF7FF, VirtualPad.DefinedButtons(Everything));
        Assert.Equal((ushort)0, VirtualPad.DefinedButtons(0x0800));
        Assert.Equal((ushort)((ushort)PadButton.A | (ushort)PadButton.Guide), VirtualPad.DefinedButtons((ushort)((ushort)PadButton.A | (ushort)PadButton.Guide | 0x0800)));
    }

    [Fact]
    public void TheDriverIsLookedForAgainOnEachAttachOnly()
    {
        // An attach is the gamepad screen opening, so a driver installed while connected is found then; the
        // probe and a detach do not look again.
        var looks = 0;
        using var pad = new VirtualPad(() =>
        {
            looks++;
            throw new VigemBusNotFoundException();
        });

        pad.Probe();
        pad.Attach();
        pad.Attach();
        pad.Detach();

        Assert.Equal(3, looks);
    }

    [Fact]
    public void DisposingWithNothingPluggedInIsHarmless()
    {
        // The session disposes the pad in the same finally that releases held keys, whether or not the
        // phone ever asked for a controller. That path runs on every disconnect, so it must not throw.
        var pad = NoDriver();
        pad.Attach();

        pad.Dispose();
        pad.Dispose();

        Assert.Equal(PadStatus.NoDriver, pad.Probe());
    }

    [Fact]
    public void ANudgeRepeatsWhatThePadHoldsAndLeavesANewerPadAlone()
    {
        using var pad = NoDriver();
        var first = DispatchProxy.Create<IXbox360Controller, PadRecorder>();
        var sent = ((PadRecorder)first).Sent;
        Assert.Equal(PadStatus.Ready, pad.Plug(first));
        pad.Update(new PadState(0, 0, 0, short.MaxValue, 0, 0, 0));
        sent.Clear();

        pad.Nudge(first);
        Assert.Equal(2, sent.Count);
        Assert.Equal((short)(short.MaxValue - 1), sent[0]);
        Assert.Equal(short.MaxValue, sent[1]);

        pad.Detach();
        var second = DispatchProxy.Create<IXbox360Controller, PadRecorder>();
        var newer = (PadRecorder)second;
        pad.Plug(second);
        sent.Clear();
        newer.Sent.Clear();

        pad.Nudge(first);
        Assert.Empty(sent);
        Assert.Empty(newer.Sent);

        // Whatever the pad throws on the timer's thread stays there.
        newer.Fail = true;
        pad.Nudge(second);
    }

    private static VirtualPad NoDriver() => new(() => throw new VigemBusNotFoundException());
}

/// <summary>A pad that only remembers the LX of each report submitted to it.</summary>
public class PadRecorder : DispatchProxy
{
    private short lx;

    public List<short> Sent { get; } = [];

    public bool Fail { get; set; }

    protected override object? Invoke(MethodInfo? targetMethod, object?[]? args)
    {
        if (targetMethod?.Name == "SetAxisValue" && Equals(args?[0], Xbox360Axis.LeftThumbX))
        {
            lx = (short)args![1]!;
        }
        else if (targetMethod?.Name == "SubmitReport")
        {
            if (Fail)
            {
                throw new InvalidOperationException("gone");
            }

            Sent.Add(lx);
        }

        return null;
    }
}
