using System.Reflection;
using System.Runtime.CompilerServices;
using System.Text.Json;
using System.Text.Json.Serialization;
using Edgepad.DesktopApp;
using Edgepad.Net;
using Edgepad.Streaming;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The engine's side of the desktop app: the rules on commands, the sections sent, what the app's death undoes and the views it names.</summary>
public sealed class DesktopEngineTests
{
    private readonly List<(uint Id, string? Error)> answers = [];
    private readonly Queue<Action> posted = new();
    private bool held;

    private DesktopDispatch Dispatch(Func<DesktopCommand, DesktopOutcome> run) =>
        new(run, () => held, (id, error) => answers.Add((id, error)), posted.Enqueue, () => { });

    private static DesktopCommand[] EveryCommand() =>
        [.. typeof(DesktopCommand).GetCustomAttributes<JsonDerivedTypeAttribute>()
            .Select(type => (DesktopCommand)RuntimeHelpers.GetUninitializedObject(type.DerivedType))];

    [Fact]
    public void EveryCommandIsAnsweredOnceEvenWhenItFails()
    {
        var dispatch = Dispatch(_ => throw new InvalidOperationException());
        var all = EveryCommand();
        foreach (var (command, index) in all.Select((command, index) => (command, index)))
        {
            dispatch.Handle((uint)index, command);
        }

        Assert.NotEmpty(all);
        Assert.Equal(all.Select((_, index) => (uint)index), answers.Select(answer => answer.Id));
    }

    [Fact]
    public void ADialogCommandIsAnsweredFirstAndASecondOneIsBusy()
    {
        var shown = 0;
        var dispatch = Dispatch(_ => new DesktopOutcome(Dialog: () => shown++));
        dispatch.Handle(1, new DesktopCommand.ChangeRemote());
        Assert.Equal([(1u, null)], answers);
        Assert.Equal(0, shown);

        dispatch.Handle(2, new DesktopCommand.ChangeHotkey());
        Assert.Equal((2u, DesktopError.Busy), answers[^1]);

        posted.Dequeue()();
        Assert.Equal(1, shown);
        Assert.Empty(posted);
        Assert.False(dispatch.DialogOpen);
    }

    [Theory]
    [InlineData("choosePin")]
    [InlineData("saveSecurity")]
    [InlineData("forgetDevice")]
    [InlineData("forgetAll")]
    [InlineData("resetSecurity")]
    public void SecurityCommandsNeedThePhonesHeldOff(string type)
    {
        var ran = 0;
        var dispatch = Dispatch(_ =>
        {
            ran++;
            return default;
        });
        var command = EveryCommand().Single(c => c.GetType().Name.Equals(type, StringComparison.OrdinalIgnoreCase));

        dispatch.Handle(1, command);
        Assert.Equal((1u, DesktopError.NotHeld), answers[^1]);
        Assert.Equal(0, ran);

        held = true;
        dispatch.Handle(2, command);
        Assert.Equal((2u, null), answers[^1]);
        Assert.Equal(1, ran);
    }

    // A PIN, a relay address or a pairing key could only travel as text: every text the state can carry is listed here.
    [Fact]
    public void TheStateHasNoPlaceForASecret()
    {
        var seen = new HashSet<Type>();
        var texts = new SortedSet<string>(StringComparer.Ordinal);
        Walk(typeof(DesktopSnapshot));
        Assert.Equal(
            [
                "DesktopAlerts.NetworkProblem", "DesktopCamera.LaptopUser", "DesktopCapture.Name", "DesktopDevice.Id", "DesktopDevice.Name", "DesktopDevice.Way",
                "DesktopFailedFile.Name", "DesktopFailedFile.Why", "DesktopFinished.Name", "DesktopHealth.Message", "DesktopPairing.Qr",
                "DesktopPhone.Name", "DesktopScreen.Viewer", "DesktopSettings.Hotkey", "DesktopSettings.Language", "DesktopSettings.Switches",
                "DesktopSettings.Version", "DesktopStatusLine.Text", "DesktopTransfer.Name", "DesktopUpdate.Label", "DesktopUpdate.Version",
                // The Macros and Integrations pages: what the owner typed or chose, and what to run by hand.
                "DesktopAgent.Commands", "DesktopAgent.Id", "DesktopAgent.Name", "DesktopAgent.Steps", "DesktopMacro.Arguments", "DesktopMacro.Folder",
                "DesktopMacro.Icon", "DesktopMacro.Name", "DesktopMacro.Target", "DesktopPicked.Value", "DesktopPreview.Icon", "DesktopPreview.Png",
                "DesktopPreview.Target",
            ],
            texts);

        void Walk(Type type)
        {
            if (!seen.Add(type))
            {
                return;
            }

            foreach (var property in type.GetProperties().Where(p => p.Name != "EqualityContract"))
            {
                var kind = property.PropertyType;
                if (kind == typeof(string) || (kind.IsGenericType && kind.GetGenericArguments().Contains(typeof(string))))
                {
                    texts.Add($"{type.Name}.{property.Name}");
                }

                foreach (var inner in kind.IsGenericType ? kind.GetGenericArguments() : [kind])
                {
                    if (inner.Namespace == typeof(DesktopSnapshot).Namespace && inner.IsClass)
                    {
                        Walk(inner);
                    }
                }
            }
        }
    }

    [Fact]
    public void OnlyASectionThatChangedIsSentAgain()
    {
        var sections = new DesktopSections();
        var first = DesktopSnapshot.Unreadable("6.0.0");
        sections.Reset(first);
        Assert.Empty(sections.Changes(first));

        var update = Assert.Single(sections.Changes(first with { Health = new DesktopHealth(DesktopHealthStatus.Ready, null) }));
        Assert.Equal("health", update.Key);
    }

    [Theory]
    [InlineData("quit")]
    [InlineData("installUpdate")]
    public void QuitAndInstallNeverWaitForADialog(string type)
    {
        var shown = 0;
        var dispatch = Dispatch(_ => new DesktopOutcome(Dialog: () => shown++));
        dispatch.Handle(1, new DesktopCommand.ChangeHotkey());

        dispatch.Handle(2, EveryCommand().Single(c => c.GetType().Name.Equals(type, StringComparison.OrdinalIgnoreCase)));

        Assert.Equal((2u, null), answers[^1]);
        Assert.Equal(2, posted.Count);
    }

    [Theory]
    [InlineData(true, false, null)]
    [InlineData(false, false, "notFound")]
    [InlineData(true, true, "busy")]
    public void LaterAndSkipAreRefusedDuringAnInstall(bool ready, bool installing, string? expected) =>
        Assert.Equal(expected, DesktopDispatch.UpdateRefusal(ready, installing));

    [Fact]
    public void ClosingSecurityWaitsOnlyForASecurityQuestion()
    {
        held = true;
        var dispatch = Dispatch(_ => new DesktopOutcome(Dialog: () => { }));

        dispatch.Handle(1, new DesktopCommand.OpenMacros());
        Assert.False(dispatch.SecurityDialogOpen);
        posted.Dequeue()();

        dispatch.Handle(2, new DesktopCommand.ForgetAll());
        Assert.True(dispatch.SecurityDialogOpen);
        posted.Dequeue()();
        Assert.False(dispatch.SecurityDialogOpen);
    }

    [Fact]
    public void AnAppThatDiesWhileSecurityIsHeldGivesThePhonesBackOnce()
    {
        var safety = new Safety();
        safety.It.Open();
        safety.It.Stage("739214");

        safety.It.AppDied();
        safety.It.AppDied();
        safety.It.DialogClosed();

        Assert.Equal(1, safety.Held);
        Assert.Equal(1, safety.Resumed);
        Assert.Null(safety.It.StagedPin);
        Assert.Equal(2, safety.Withdrawn);
        Assert.Equal(2, safety.Stopped);
    }

    [Fact]
    public void AnAppThatDiesUnderASecurityQuestionGivesThePhonesBackWhenItIsGone()
    {
        var safety = new Safety();
        safety.It.Open();
        safety.It.Stage("739214");
        safety.Asking = true;

        safety.It.AppDied();
        safety.It.Stage("739214");

        Assert.Equal(0, safety.Resumed);
        Assert.Null(safety.It.StagedPin);
        Assert.Equal(1, safety.Withdrawn);
        Assert.Equal(1, safety.Stopped);

        safety.Asking = false;
        safety.It.DialogClosed();
        safety.It.DialogClosed();

        Assert.Equal(1, safety.Resumed);
    }

    [Fact]
    public void TheHoldEndsByItselfAfterFiveMinutesWithNoSecurityCommand()
    {
        var safety = new Safety();
        safety.It.Open();
        safety.Now = DesktopSafety.IdleMs - 1;
        safety.It.Expire();
        safety.It.Touch();
        safety.Now += DesktopSafety.IdleMs - 1;
        safety.It.Expire();
        Assert.True(safety.It.Held);

        safety.Now++;
        safety.Asking = true;
        safety.It.Expire();
        Assert.True(safety.It.Held);

        safety.Asking = false;
        safety.Now += DesktopSafety.IdleMs;
        safety.It.Expire();
        Assert.False(safety.It.Held);
        Assert.Equal(1, safety.Resumed);

        held = safety.It.Held;
        Dispatch(_ => default).Handle(1, new DesktopCommand.ForgetAll());
        Assert.Equal((1u, DesktopError.NotHeld), answers[^1]);
    }

    [Fact]
    public void NoPinAddressOrKeyReachesTheStateOrTheLog()
    {
        const string digits = "739214";
        var key = new string('q', 40);
        var address = "https://relay.secret-test.example/" + key;
        var folder = Directory.CreateTempSubdirectory("edgepad-desktop-").FullName;
        var pin = new PinStore(folder, iterations: 1);
        Assert.True(pin.SetPin(digits));
        var safety = new Safety();
        safety.It.Open();
        safety.It.Stage(digits);

        var stored = DesktopStored.Read(pin, address, NetworkSettings.ForCurrentUser(folder));
        var empty = DesktopSnapshot.Unreadable("6.0.0");
        var state = empty with
        {
            Security = new DesktopSecurity(stored.PinLevel, stored.PinSet, safety.It.StagedPin is not null, safety.It.Held),
            Settings = empty.Settings with { RemoteAccess = stored.RemoteAccess },
        };
        Dispatch(_ => throw new InvalidOperationException($"{digits} {address}")).Handle(1, new DesktopCommand.Refresh());

        var sent = JsonSerializer.Serialize(state, DesktopJson.Default.DesktopSnapshot);
        var log = File.ReadAllText(Log.FilePath);
        Directory.Delete(folder, recursive: true);
        foreach (var secret in new[] { digits, "relay.secret-test.example", key })
        {
            Assert.DoesNotContain(secret, sent, StringComparison.Ordinal);
            Assert.DoesNotContain(secret, log, StringComparison.Ordinal);
        }
    }

    [Fact]
    public void WhatIsCachedIsReadAgainOnlyAfterAChange()
    {
        var reads = 0;
        var now = 0L;
        var forever = new Cached<int>(() => ++reads, () => now);
        Assert.Equal(1, forever.Value);
        now = long.MaxValue / 2;
        Assert.Equal(1, forever.Value);
        forever.Invalidate();
        Assert.Equal(2, forever.Value);

        var aging = new Cached<int>(() => ++reads, () => now, 10_000);
        Assert.Equal(3, aging.Value);
        now += 9_999;
        Assert.Equal(3, aging.Value);
        now++;
        Assert.Equal(4, aging.Value);
    }

    [Fact]
    public void ViewsThatBeginAndEndAtOnceLeaveNoViewerBehind()
    {
        var views = new LiveViews();

        Parallel.For(0, 500, i =>
        {
            var view = views.Begin($"phone {i}", () => { });
            view.Dispose();
            view.Dispose();
        });

        Assert.Empty(views.All);
    }

    [Fact]
    public void StoppingAllViewsStopsEach()
    {
        var views = new LiveViews();
        var stopped = 0;
        var changes = 0;
        views.Changed += () => changes++;
        using var first = views.Begin("first", () => stopped++);
        using var second = views.Begin("second", () => stopped++);

        views.StopAll();

        Assert.Equal(2, stopped);
        Assert.Equal(2, changes);
        Assert.Equal("first", views.All[0].Phone);
    }

    private sealed class Safety
    {
        public readonly DesktopSafety It;
        public bool Asking;
        public long Now;
        public int Held;
        public int Resumed;
        public int Withdrawn;
        public int Stopped;

        public Safety()
        {
            var views = new LiveViews();
            views.Begin("phone", () => Stopped++);
            It = new DesktopSafety(() => Held++, () => Resumed++, () => Asking, views, () => { }, () => Withdrawn++, () => Now);
        }
    }
}
