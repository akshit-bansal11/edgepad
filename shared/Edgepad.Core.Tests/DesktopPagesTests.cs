using System.Text;
using Edgepad.Dashboard;
using Edgepad.DesktopApp;
using Edgepad.Macros;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The engine's side of the pages Macros, Integrations and For developers.</summary>
public sealed class DesktopPagesTests : IDisposable
{
    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly Launcher launcher = new();
    private readonly List<string> copied = [];
    private readonly List<bool> fetches = [];
    private readonly MacroStore store;
    private readonly IntegrationSettings settings;
    private readonly DesktopPages pages;
    private AgentStatus status = new(AgentState.NotConnected);
    private readonly TaskCompletionSource<AgentStatus> connecting = new();
    private string? chosen = @"C:\Notes.exe";

    public DesktopPagesTests()
    {
        Directory.CreateDirectory(dir);
        store = new MacroStore(Path.Combine(dir, "macros.txt"), launcher, work => work());
        settings = new IntegrationSettings(Path.Combine(dir, IntegrationSettings.FileName));
        pages = new DesktopPages(store, settings, new DesktopPageHost(
            _ => chosen,
            _ => chosen,
            (_, fetch) =>
            {
                fetches.Add(fetch);
                return Task.FromResult<byte[]?>([1, 2, 3]);
            },
            _ => status,
            _ => connecting.Task,
            _ => connecting.Task,
            () => Task.FromResult(false),
            _ => -1,
            id => id,
            copied.Add,
            _ => { },
            () => { },
            work => work()));
    }

    public void Dispose() => Directory.Delete(dir, recursive: true);

    private static DesktopMacro Item(string name, string target, MacroKind kind = MacroKind.Open) => new(name, kind, target);

    private DesktopPageAnswer Save(params DesktopMacro[] items) => Save(pages.Macros.Revision, items, []);

    private DesktopPageAnswer Save(uint revision, DesktopMacro[] items, MacroFolder[] folders) =>
        pages.Run(new DesktopCommand.SaveMacros(revision, items, folders))!.Value;

    [Fact]
    public void AStaleRevisionIsAConflictAndAPhonesMacroSurvives()
    {
        Assert.Null(Save(Item("Mine", "mine.exe")).Error);
        var opened = pages.Macros;

        Assert.Equal(AppAddStatus.Added, store.TryAdd(new Macro("Phone", "phone.exe", null)));
        var refused = Save(opened.Revision, [.. opened.Items], []);

        Assert.Equal(DesktopError.Conflict, refused.Error);
        Assert.Equal(["Mine", "Phone"], store.Macros.Select(macro => macro.Name));
        Assert.True(pages.Macros.Revision > opened.Revision);
    }

    [Fact]
    public void TheOldEditorKeepsAPhonesMacro()
    {
        IReadOnlyList<Macro> opened = [.. store.Macros];
        _ = store.TryAdd(new Macro("Phone", "phone.exe", null));

        var refused = MacroSave.Save(store, opened, [new Macro("Mine", "mine.exe", null)], []);

        Assert.Null(refused);
        Assert.Equal(["Mine", "Phone"], store.Macros.Select(macro => macro.Name));
    }

    [Fact]
    public void TheOldEditorIsToldWhichMacroHasNothingToRun()
    {
        var refused = MacroSave.Save(store, [], [new Macro("a", "a", null), new Macro("b", " ", null)], []);

        Assert.Equal(new MacroSaveRefusal(MacroSaveFault.NoTarget, 1), refused);
        Assert.Empty(store.Macros);
    }

    [Fact]
    public void EveryLimitIsChecked()
    {
        string Text(int length) => new('x', length);

        Assert.Equal(DesktopError.Invalid, Save(Item("a", "")).Error);
        Assert.Null(Save(Item(new string('é', 8), "a")).Error);
        Assert.Equal(DesktopError.Invalid, Save(Item(new string('é', 9), "a")).Error);
        Assert.Null(Save(Item("a", Text(4096))).Error);
        Assert.Equal(DesktopError.Invalid, Save(Item("a", Text(4097))).Error);
        Assert.Null(Save(Item("a", Text(1000), MacroKind.Text)).Error);
        Assert.Equal(DesktopError.Invalid, Save(Item("a", Text(1001), MacroKind.Text)).Error);
        Assert.Equal(DesktopError.Invalid, Save(Item("a", "a") with { Arguments = Text(4097) }).Error);
        Assert.Equal(DesktopError.Invalid, Save(Item("a", "a") with { Icon = Text(4097) }).Error);
        Assert.Equal(DesktopError.Invalid, Save(Item("a", "a") with { Folder = "Nowhere" }).Error);
        Assert.Null(Save([.. Enumerable.Repeat(Item("a", "a"), 1000)]).Error);
        Assert.Equal(DesktopError.Invalid, Save([.. Enumerable.Repeat(Item("a", "a"), 1001)]).Error);
    }

    [Theory]
    [InlineData(12, null)]
    [InlineData(13, DesktopError.Invalid)]
    public void FoldersAreTwelveAtMost(int count, string? error)
    {
        MacroFolder[] folders = [.. Enumerable.Range(0, count).Select(i => new MacroFolder($"f{i}", false, false))];

        Assert.Equal(error, Save(pages.Macros.Revision, [], folders).Error);
    }

    [Fact]
    public void SavingRunsNothingAndKeepsHostileTextAsTyped()
    {
        const string Hostile = "<img src=x onerror=alert(1)>";

        Assert.Null(Save(Item("<b>", Hostile, MacroKind.Text), Item("c", "calc.exe", MacroKind.Command)).Error);

        Assert.Equal(Hostile, pages.Macros.Items[0].Target);
        Assert.Equal(0, launcher.Calls);
    }

    [Fact]
    public void AChoiceArrivesOnlyWhenOneWasMade()
    {
        var answer = pages.Run(new DesktopCommand.PickMacroTarget())!.Value;
        Assert.Null(pages.Macros.Picked);

        answer.Dialog!();
        Assert.Equal(new DesktopPicked(1, DesktopPick.Target, @"C:\Notes.exe"), pages.Macros.Picked);

        chosen = null;
        pages.Run(new DesktopCommand.PickMacroIcon())!.Value.Dialog!();
        Assert.Equal(1u, pages.Macros.Picked!.Seq);
    }

    [Fact]
    public void AnAddressNobodySavedIsNotFetched()
    {
        _ = pages.Run(new DesktopCommand.PreviewMacro("http://192.168.1.1/"));
        Assert.Equal([false], fetches);
        Assert.Equal("AQID", pages.Macros.Preview!.Png);

        Assert.Null(Save(Item("Router", "http://192.168.1.1/")).Error);
        _ = pages.Run(new DesktopCommand.PreviewMacro("http://192.168.1.1/"));

        Assert.Equal([false, true], fetches);
    }

    [Fact]
    public void AMacroOnANetworkPathSurvivesASaveUnchanged()
    {
        var old = new Macro("Share", @"\\server\share\a.exe", null, @"\\server\share\a.ico");
        Assert.Null(store.Save([old]));
        var opened = pages.Macros;

        Assert.Null(Save(opened.Revision, [.. opened.Items, Item("b", "b.exe")], []).Error);

        Assert.Equal(old, store.Macros[0]);
        Assert.Empty(fetches);
    }

    [Fact]
    public void AnAgentIsConnectedOnlyWithDeveloperModeAndOnce()
    {
        var connect = new DesktopCommand.ConnectAgent("claude");
        Assert.Equal(DesktopError.Unsupported, pages.Run(connect)!.Value.Error);
        _ = settings.SetFlag(IntegrationSettings.Developer, true);
        Assert.Equal(DesktopError.NotFound, pages.Run(new DesktopCommand.ConnectAgent("../x"))!.Value.Error);

        Assert.Null(pages.Run(connect)!.Value.Error);
        Assert.Equal(DesktopError.Busy, pages.Run(connect)!.Value.Error);
        Assert.True(pages.Integrations.Agents[0].Busy);

        status = new(AgentState.Connected);
        connecting.SetResult(status);
        SpinWait.SpinUntil(() => !pages.Integrations.Agents[0].Busy, TimeSpan.FromSeconds(5));
        Assert.Equal(AgentState.Connected, pages.Integrations.Agents[0].State);
    }

    [Fact]
    public void OnlyTheEnginesOwnCommandsAreCopied()
    {
        var copy = new DesktopCommand.CopyAgentCommands("claude");
        Assert.Equal(DesktopError.NotFound, pages.Run(copy)!.Value.Error);

        status = new(AgentState.ManualSteps, "one\r\ntwo");
        pages.Refresh();

        Assert.Equal(["one", "two"], pages.Integrations.Agents[0].Commands);
        Assert.Null(pages.Run(copy)!.Value.Error);
        Assert.Equal(["one\r\ntwo"], copied);
    }

    [Fact]
    public void AnotherPagesCommandIsNotTaken() => Assert.Null(pages.Run(new DesktopCommand.Refresh()));

    [Theory]
    [InlineData("""{"type":"saveMacros","revision":1,"items":[null],"folders":[]}""")]
    [InlineData("""{"type":"saveMacros","revision":1,"items":[{"name":"a","kind":9,"target":"a"}],"folders":[]}""")]
    [InlineData("""{"type":"connectAgent","id":""}""")]
    public void ABrokenPageCommandIsRefusedBeforeItReachesThePages(string command)
    {
        var frame = Encoding.UTF8.GetBytes($$"""{"m":"command","id":1,"command":{{command}}}""");

        Assert.False(DesktopCommand.TryParse(frame, out var id, out _));
        Assert.Equal(1u, id);
    }

    private sealed class Launcher : IMacroLauncher
    {
        public int Calls { get; private set; }

        public void Launch(string target, string? arguments) => Calls++;

        public void Run(string commandLine) => Calls++;
    }
}
