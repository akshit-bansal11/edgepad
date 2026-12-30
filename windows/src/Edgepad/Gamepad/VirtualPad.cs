using System.ComponentModel;
using System.Runtime.InteropServices;
using Edgepad.Protocol;
using Nefarius.ViGEm.Client;
using Nefarius.ViGEm.Client.Targets;
using Nefarius.ViGEm.Client.Targets.Xbox360;

namespace Edgepad.Gamepad;

/// <summary>
/// The laptop's virtual Xbox controller. ViGEmBus plugs a pad into Windows that every game already knows how
/// to read, and each PAD_STATE frame is copied onto its report field for field — the frame carries XInput's
/// own layout, so there is nothing to translate on the way in.
/// <para>
/// ViGEmBus is a separate install this laptop may simply not have, may have uninstalled, or may have at a
/// version this client cannot talk to. That is an ordinary state here and never an exception that escapes:
/// every entry point answers with a <see cref="PadStatus"/> token instead, which is the whole reason the
/// protocol has one. A tray app has no dialog to show it and no spare thread to lose — an escape from the
/// session thread would take the link, and everything the phone was holding down, with it.
/// </para>
/// <para>
/// Used from one session thread only, like <c>InputInjector</c>, and unplugged when that session ends.
/// </para>
/// </summary>
internal sealed class VirtualPad : IDisposable
{
    // Around the plugged pad: a prompt window rests it from another thread.
    private readonly Lock gate = new();
    private readonly Injection.PromptGate? prompts;

    public VirtualPad(Func<ViGEmClient>? openClient = null, Injection.PromptGate? prompts = null)
    {
        open = openClient ?? (() => new ViGEmClient());
        this.prompts = prompts;
        if (prompts is not null)
        {
            prompts.Opened += Rest;
        }
    }

    private const string VigemNamespace = "Nefarius.ViGEm.Client";

    /// <summary>The one of the sixteen XInput button bits that is unused, and so never defined here.</summary>
    private const ushort UnusedButtonBit = 0x0800;

    /// <summary>
    /// How the driver handle is opened. The real one by default; the parameter exists so a test can hand in
    /// one that throws what a missing ViGEmBus throws. That is the only way to pin the no-driver answer,
    /// since whether the machine running the suite has the driver is not ours to choose — and a test that
    /// opened the real client on a machine that does have it would plug a controller into whoever ran it.
    /// </summary>
    private readonly Func<ViGEmClient> open;

    private ViGEmClient? client;
    private IXbox360Controller? pad;
    private bool asked;
    private bool logged;

    /// <summary>When the plugged pad is told again what it holds: the driver may not have been listening the first time.</summary>
    private static readonly int[] NudgeAfterMs = [500, 1500, 3000];

    private readonly List<System.Threading.Timer> nudges = [];
    private PadState last = new(0, 0, 0, 0, 0, 0, 0);

    /// <summary>
    /// Whether a controller could be offered at all, as the token the phone branches on. This is what goes
    /// out after the handshake, so the phone can hide the pad rather than draw a button that does nothing.
    /// </summary>
    public string Probe() => Client() is null ? PadStatus.NoDriver : PadStatus.Ready;

    /// <summary>
    /// Raised when a phone asked for the pad and there is no driver to give it one, so the laptop's owner can be told:
    /// the phone hides the pad, and without this nobody at the laptop would know why.
    /// </summary>
    public static event Action? DriverMissing;

    /// <summary>Plugs the pad in, and says how that went as one <see cref="PadStatus"/> token.</summary>
    public string Attach()
    {
        // Looked for again on every attach: the phone sends one each time its gamepad screen opens, so a ViGEmBus
        // installed while connected is found the next time the screen opens, not after a reconnect (owner, 2026-11-18).
        if (Client(lookAgain: true) is not { } bus)
        {
            DriverMissing?.Invoke();
            return PadStatus.NoDriver;
        }

        if (pad is not null)
        {
            // Asking twice is not an error. The phone sends PAD_ATTACH whenever it opens the gamepad
            // screen, and unplugging and replugging under a running game would cost that game its
            // controller for the sake of a request that asked for nothing new.
            return PadStatus.Ready;
        }

        try
        {
            return Plug(bus.CreateXbox360Controller());
        }
        catch (Exception e) when (FromDriver(e))
        {
            // The driver is there and still said no: every free slot taken, an allocation that failed, a bus
            // handle that has gone stale. A different answer from no-driver because it is a different thing
            // for the phone to tell its user — this one may work on the next try.
            Log.Write($"Virtual controller: ViGEmBus would not plug one in: {e.Message}");
            return PadStatus.AttachFailed;
        }
    }

    /// <summary>Everything after the pad is made; apart so that a test can plug in a recording one.</summary>
    internal string Plug(IXbox360Controller plugged)
    {
        // One report per frame rather than one per field: PAD_STATE is a snapshot of the whole pad, and
        // auto-submit would push seven half-written reports for every frame — a game sampling between
        // two of them would read a stick that had moved and a button that had not.
        plugged.AutoSubmitReport = false;
        plugged.Connect();
        pad = plugged;

        // Until a report reaches it, a fresh pad reads off centre (measured: L=(-3356,-1869) R=(-3255,-848)).
        // ViGEmBus starts from an all-zero report and drops one equal to what it holds (XusbPdo.cpp,
        // SubmitReportImpl), so a rest report alone never reaches Windows: one step of LX, far inside
        // every dead zone, goes first. It also drops, without keeping it, a report that arrives while
        // Windows has no read waiting, as can happen just after the plug: hence the nudges later.
        var rest = new PadState(0, 0, 0, 0, 0, 0, 0);
        if (!Update(rest with { Lx = 1 }) || !Update(rest))
        {
            return PadStatus.AttachFailed;
        }

        lock (gate)
        {
            foreach (var after in NudgeAfterMs)
            {
                nudges.Add(new System.Threading.Timer(_ => Nudge(plugged), null, after, Timeout.Infinite));
            }
        }

        Log.Write("Virtual controller plugged in");
        return PadStatus.Ready;
    }

    /// <summary>
    /// Sends what the pad holds again, by way of one step of LX so that the driver does not drop it as unchanged.
    /// Nothing for a pad that is no longer the plugged one. Runs on a timer thread, so nothing may escape it.
    /// </summary>
    internal void Nudge(IXbox360Controller target)
    {
        try
        {
            lock (gate)
            {
                if (!ReferenceEquals(pad, target))
                {
                    return;
                }

                var held = last;
                var step = (short)(held.Lx == short.MaxValue ? held.Lx - 1 : held.Lx + 1);
                _ = Update(held with { Lx = step }) && Update(held);
            }
        }
        catch (Exception e)
        {
            Log.Write($"Virtual controller: repeating the pad's report failed: {e.Message}");
        }
    }

    /// <summary>Unplugs the pad, and says whether another one could be plugged in after it.</summary>
    public string Detach()
    {
        Unplug();
        return Probe();
    }

    /// <summary>
    /// <paramref name="buttons"/> with the bits the protocol does not define cleared (only 0x0800 is unused of the
    /// sixteen), as docs/PROTOCOL.md says an unknown button bit is dropped rather than passed on to the driver.
    /// </summary>
    internal static ushort DefinedButtons(ushort buttons) => (ushort)(buttons & ~UnusedButtonBit);

    /// <summary>
    /// Copies one frame onto the pad's report. False when nothing is plugged in, which the dispatcher counts
    /// as a dropped frame: a phone sending pad frames it never asked for a pad for is doing nothing here.
    /// </summary>
    /// <summary>Everything let go: no button down, sticks and triggers at rest.</summary>
    public void Rest() => _ = Update(new PadState(0, 0, 0, 0, 0, 0, 0));

    public bool Update(PadState state)
    {
        lock (gate)
        {
            if (pad is not { } plugged)
            {
                return false;
            }

            try
            {
                // Field for field, in the frame's own order. The buttons go across whole: the payload's mask is
                // XInput's own wButtons, so this is a copy and not a mapping.
                plugged.SetButtonsFull(DefinedButtons(state.Buttons));
                plugged.SetSliderValue(Xbox360Slider.LeftTrigger, state.Lt);
                plugged.SetSliderValue(Xbox360Slider.RightTrigger, state.Rt);
                plugged.SetAxisValue(Xbox360Axis.LeftThumbX, state.Lx);
                plugged.SetAxisValue(Xbox360Axis.LeftThumbY, state.Ly);
                plugged.SetAxisValue(Xbox360Axis.RightThumbX, state.Rx);
                plugged.SetAxisValue(Xbox360Axis.RightThumbY, state.Ry);
                plugged.SubmitReport();
                last = state;
                return true;
            }
            catch (Exception e) when (FromDriver(e))
            {
                // The driver went away under a live pad: uninstalled mid-session, or restarted by its own
                // installer. Logged once and then given up on, not logged per frame — this runs on the input
                // path, where file I/O costs latency, and a pad that has stopped taking reports will not take
                // the next one either. Dropping it here is what makes every following frame a cheap false.
                // Unplugged, not only forgotten: a pad dropped without Disconnect stays plugged into Windows, and the
                // next PAD_ATTACH would plug a second controller beside it.
                Log.Write($"Virtual controller: the pad stopped taking reports: {e.Message}");
                Unplug();
                return false;
            }
        }
    }

    public void Dispose()
    {
        if (prompts is not null)
        {
            prompts.Opened -= Rest;
        }

        // A phone that drops mid-game must not leave a controller plugged in with a stick pushed forward.
        // Unplugging is what clears it: the game sees the device go away, not a pad frozen mid-input.
        Unplug();
        try
        {
            client?.Dispose();
        }
        catch (Exception e) when (FromDriver(e))
        {
            Log.Write($"Virtual controller: closing the driver handle failed: {e.Message}");
        }

        client = null;
    }

    /// <summary>
    /// True for anything the ViGEm client throws. Its exception types each derive straight from
    /// <see cref="Exception"/> with no base of their own, so naming them one by one here would be a list of
    /// seventeen to keep in step with someone else's library — and the one it missed would be exactly the
    /// unhandled crash this class exists to prevent. The three named types are the ways the interop layer
    /// underneath them fails without an exception of its own: a raw last-error, a fault out of the native
    /// client, and a handle used after it was closed. The session's last act calls into here from a finally
    /// block on a thread whose death would take the process, so the net is drawn wide on purpose.
    /// </summary>
    private static bool FromDriver(Exception e) =>
        e is Win32Exception or SEHException or ObjectDisposedException
        || e.GetType().Namespace?.StartsWith(VigemNamespace, StringComparison.Ordinal) == true;

    /// <summary>
    /// The session's driver handle, kept once opened. A missing driver is looked for again only when
    /// <paramref name="lookAgain"/> says so (an attach, which is one per gamepad screen opened, not one per
    /// press), and logged once per session, so a laptop without ViGEmBus writes one line, not one per visit.
    /// </summary>
    private ViGEmClient? Client(bool lookAgain = false)
    {
        if (client is not null || (asked && !lookAgain))
        {
            return client;
        }

        asked = true;
        try
        {
            client = open();
        }
        catch (Exception e) when (FromDriver(e))
        {
            // Not installed, a version this client cannot talk to, or a handle it was refused. All three
            // are no-driver to the phone: it falls back to the keyboard either way, and the log is where
            // the difference between them is kept.
            if (!logged)
            {
                logged = true;
                Log.Write($"Virtual controller: ViGEmBus is not usable on this laptop: {e.GetType().Name}: {e.Message}");
            }
        }

        return client;
    }

    private void Unplug()
    {
        lock (gate)
        {
            if (pad is not { } plugged)
            {
                return;
            }

            // Cleared before the call, not after: a Disconnect that throws must still leave this pad gone, or
            // the frames after it would go on writing to a target the driver has already taken away.
            pad = null;
            nudges.ForEach(timer => timer.Dispose());
            nudges.Clear();
            try
            {
                plugged.Disconnect();
                Log.Write("Virtual controller unplugged");
            }
            catch (Exception e) when (FromDriver(e))
            {
                Log.Write($"Virtual controller: unplugging failed: {e.Message}");
            }
        }
    }
}
