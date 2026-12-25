using System.Reflection;
using System.Runtime.CompilerServices;
using System.Text.Json.Serialization;
using Edgepad.DesktopApp;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The engine's side of the desktop app: the rules on commands, the sections sent, and who speaks for a view.</summary>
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
                "DesktopAlerts.NetworkProblem", "DesktopCapture.Name", "DesktopDevice.Id", "DesktopDevice.Name", "DesktopDevice.Way",
                "DesktopFailedFile.Name", "DesktopFailedFile.Why", "DesktopFinished.Name", "DesktopHealth.Message", "DesktopPairing.Qr",
                "DesktopPhone.Name", "DesktopScreen.Viewer", "DesktopSettings.Hotkey", "DesktopSettings.Language", "DesktopSettings.Switches",
                "DesktopSettings.Version", "DesktopStatusLine.Text", "DesktopTransfer.Name", "DesktopUpdate.Label", "DesktopUpdate.Version",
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

    private sealed class Views
    {
        public readonly HiddenViews All = new();
        public readonly DesktopMark Mark;
        public readonly ViewNotice View;
        public bool Taskbar = true;
        public int Recalled;
        public int Stopped;

        public Views()
        {
            Mark = new DesktopMark(All);
            View = new ViewNotice("phone", () => Stopped++, () => Recalled++);
            All.Changed += () => Mark.Apply(Taskbar);
            All.Began(View);
            Mark.Published(Mark.Viewer);
        }

        public bool Close() => View.Hide(All);
    }

    [Fact]
    public void WithNoAppTheCardCannotBeClosed()
    {
        var views = new Views();
        Assert.False(views.Close());
    }

    [Fact]
    public void TheCardClosesOnlyOnceTheTrayMarkIsConfirmedForThatViewer()
    {
        var views = new Views();
        views.Mark.Marked("someone else");
        views.Mark.Apply(taskbar: true);
        Assert.False(views.Close());

        views.Mark.Marked("phone");
        views.Taskbar = false;
        views.Mark.Apply(views.Taskbar);
        Assert.False(views.Close());

        views.Taskbar = true;
        views.Mark.Apply(views.Taskbar);
        Assert.True(views.Close());
        Assert.Equal(0, views.Recalled);
    }

    [Fact]
    public void AMarkTakenBackBringsTheCardBack()
    {
        var views = new Views();
        views.Mark.Marked("phone");
        views.Mark.Apply(taskbar: true);
        Assert.True(views.Close());

        views.Mark.Marked(null);
        views.Mark.Apply(taskbar: true);
        Assert.Equal(1, views.Recalled);
        Assert.False(views.View.Told(cardShown: false));
    }

    [Fact]
    public void AnAppThatDiesStopsTheViewAtOnce()
    {
        var views = new Views();
        views.Mark.Marked("phone");
        views.Mark.Apply(taskbar: true);
        Assert.True(views.Close());

        views.Mark.Died();
        Assert.Equal(1, views.Stopped);
        Assert.Equal(1, views.Recalled);
        Assert.False(views.View.TrayShows);
    }

    [Fact]
    public void AnAppGivenUpOnLeavesTheCardUp()
    {
        var views = new Views();
        views.Mark.Marked("phone");
        views.Mark.Apply(taskbar: true);
        Assert.True(views.Close());

        views.Mark.Gone();
        Assert.Equal(1, views.Recalled);
        Assert.False(views.Close());
    }
}
