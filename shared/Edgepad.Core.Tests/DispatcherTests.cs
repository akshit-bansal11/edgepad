using System.Reflection;
using System.Security.Cryptography;
using System.Text;
using Edgepad.Blob;
using Edgepad.Dispatch;
using Edgepad.Macros;
using Edgepad.Media;
using Edgepad.Net;
using Edgepad.Notify;
using Edgepad.Power;
using Edgepad.Protocol;
using Xunit;
using static System.FormattableString;

namespace Edgepad.Tests;

/// <summary>
/// The routing every laptop shares, against a platform that only writes down what it was asked to do. Nothing
/// here reaches a desktop, so it runs the same on Windows, Linux and a build machine; what a call does to the
/// desktop is each platform's own table, tested where that platform lives.
/// </summary>
public sealed class DispatcherTests : IDisposable
{
    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly RecordingPlatform platform = new();
    private readonly RecordingMacros macros = new();
    private readonly Dispatcher dispatcher;

    public DispatcherTests() => dispatcher = new Dispatcher(platform, macros);

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public void AClickIsNotedOnlyForAPhoneThatNamesTextBoxesAndNeverForAGuest()
    {
        var clicks = 0;
        dispatcher.Clicked = () => clicks++;
        dispatcher.Handle(new PointerButton(0, false));
        Assert.Equal(0, clicks);

        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, Feature.TextBox));
        dispatcher.Handle(new PointerButton(0, true));
        dispatcher.Handle(new PointerButton(1, false));
        Assert.Equal(0, clicks);
        dispatcher.Handle(new PointerButton(0, false));
        Assert.Equal(1, clicks);

        Assert.False(GuestGate.Handle(new PointerButton(0, false), dispatcher, _ => { }));
        platform.InputHeld = true;
        dispatcher.Handle(new PointerButton(0, false));
        Assert.Equal(1, clicks);
    }

    // TEXT 49 goes by itself at connect, and must not read as someone holding the phone: auto-lock's countdown stops on use.
    [Fact]
    public void WhileTheScreenIsHeldNothingIsPressedButReleasesStillArrive()
    {
        platform.InputHeld = true;
        dispatcher.Handle(new PointAt(1, 2));
        dispatcher.Handle(new Move(1, 1));
        dispatcher.Handle(new PointerButton(1, true));
        dispatcher.Handle(new Key(1, true));
        dispatcher.Handle(new Text((byte)TextKind.Type, "a"));
        Assert.Empty(platform.Calls);

        dispatcher.Handle(new Key(1, false));
        Assert.Single(platform.Calls);
    }

    [Fact]
    public void WhileTheScreenIsHeldNothingIsStartedAndThePadRestsOnce()
    {
        var pad = new PadState(1, 0, 0, 100, 0, 0, 0);
        dispatcher.Handle(pad);
        platform.Calls.Clear();

        platform.InputHeld = true;
        dispatcher.Handle(new RunAction((byte)ActionId.MacroBase));
        dispatcher.Handle(new RunAction((byte)ActionId.TaskView));
        dispatcher.Handle(new Text((byte)TextKind.SceneRun, "1"));
        dispatcher.Handle(pad);
        Assert.Equal(["Pad"], platform.Calls);
        Assert.Empty(macros.Slots);

        dispatcher.Handle(new RunAction((byte)ActionId.AppSwitchEnd));
        Assert.Equal(["Pad", $"Run {ActionId.AppSwitchEnd}"], platform.Calls);

        platform.InputHeld = false;
        dispatcher.Handle(new RunAction((byte)ActionId.MacroBase));
        Assert.Single(macros.Slots);
    }

    [Fact]
    public void TextIsInputButNotAPhoneInUse()
    {
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "folders"));
        Assert.NotEqual(0, dispatcher.LastInputMs);
        Assert.Equal(0, dispatcher.LastUsedMs);

        dispatcher.Handle(new Move(1, 1));
        Assert.NotEqual(0, dispatcher.LastUsedMs);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(19)]
    [InlineData(120)]
    [InlineData(255)]
    public void AnUnknownActionIsDropped(byte id)
    {
        // Rejected before any platform sees it, so no table has to know what this build's enum does not name.
        dispatcher.Handle(new RunAction(id));
        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(0xFF)]
    [InlineData(0x100)]
    [InlineData(ushort.MaxValue)]
    public void AKeyOutsideTheVirtualKeyRangeIsDroppedAndCounted(int code)
    {
        // No virtual key has this code, so the platform never sees it and nothing is held.
        dispatcher.Handle(new Key((ushort)code, Down: true));
        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void AKeyAtEitherEndOfTheVirtualKeyRangeReachesThePlatform()
    {
        dispatcher.Handle(new Key(1, Down: true));
        dispatcher.Handle(new Key(0xFE, Down: false));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(["Key 1 True", "Key 254 False"], platform.Calls);
    }

    [Fact]
    public void ASeekReachesThePlatformAsSignedSeconds()
    {
        dispatcher.Handle(new Text((byte)TextKind.MediaSeek, "+10"));
        dispatcher.Handle(new Text((byte)TextKind.MediaSeek, "-15"));
        dispatcher.Handle(new Text((byte)TextKind.MediaSeek, "+600"));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(["Seek 10", "Seek -15", "Seek 600"], platform.Calls);
    }

    [Theory]
    [InlineData("")]
    [InlineData("10")]
    [InlineData("+")]
    [InlineData("+0")]
    [InlineData("-0")]
    [InlineData("+601")]
    [InlineData("-9999")]
    [InlineData(" +10")]
    [InlineData("+1e2")]
    [InlineData("+1.5")]
    [InlineData("+١٠")]
    public void ASeekThatIsNotASignedNumberOfSecondsIsDroppedAndCounted(string value)
    {
        dispatcher.Handle(new Text((byte)TextKind.MediaSeek, value));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void ASeekThePlatformCannotDoIsDroppedAndCounted()
    {
        platform.Answer = false;

        dispatcher.Handle(new Text((byte)TextKind.MediaSeek, "+10"));

        Assert.Equal(1, dispatcher.Dropped);
    }

    [Fact]
    public void APointOnALaptopThatShowsNoScreenIsDroppedAndCounted()
    {
        dispatcher.Handle(new PointAt(1, 2));

        Assert.Equal(1, dispatcher.Dropped);
    }

    [Theory]
    [InlineData(50, 100, 10, 60)]
    [InlineData(5, 100, -15, 0)]
    [InlineData(95, 100, 10, 100)]
    public void ASeekLandsInsideTheTrack(long position, long length, long delta, long expected) =>
        Assert.Equal(expected, MediaSeek.Target(position, length, delta));

    [Fact]
    public void ATrackWithNoLengthCannotBeSeeked() => Assert.Null(MediaSeek.Target(5, 0, 10));

    [Theory]
    [InlineData(38, "github/1/0")]
    [InlineData(35, "x")]
    public void AReservedTextKindFromAnOlderPhoneIsDroppedAndCounted(byte kind, string value)
    {
        // 35 was WEATHER and 38 GIT_OPEN until 5.2.5; an older phone may still send them.
        dispatcher.Handle(new Text(kind, value));
        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void BlobFramesAndSetClipboardWithNoClipboardSetAreDroppedAndCounted()
    {
        dispatcher.Handle(new SetValue((byte)ControlId.Clipboard, 1));
        dispatcher.Handle(new BlobBegin((byte)BlobKind.ClipText, 1, ""));
        dispatcher.Handle(new BlobChunk(0, new byte[1]));
        dispatcher.Handle(new BlobEnd(new byte[SHA256.HashSizeInBytes]));

        Assert.Equal(4, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void ABlobReachesTheClipboardOnceThePhoneTurnedItOn()
    {
        var surface = new FakeClipboard();
        var token = TestContext.Current.CancellationToken;
        dispatcher.Clipboard = new ClipboardSync(
            surface,
            new BlobSender(_ => { }, LinkKind.Bluetooth, () => 0, token),
            () => true,
            token,
            later: (_, work) => work());
        var data = "hi"u8.ToArray();

        dispatcher.Handle(new SetValue((byte)ControlId.Clipboard, 1));
        dispatcher.Handle(new BlobBegin((byte)BlobKind.ClipText, (uint)data.Length, ""));
        dispatcher.Handle(new BlobChunk(0, data));
        dispatcher.Handle(new BlobEnd(SHA256.HashData(data)));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(data, Assert.Single(surface.Writes).Data);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void ABlobLeavesTheClipboardAloneWhileAPromptIsOpen()
    {
        var surface = new FakeClipboard();
        var token = TestContext.Current.CancellationToken;
        dispatcher.Clipboard = new ClipboardSync(
            surface,
            new BlobSender(_ => { }, LinkKind.Bluetooth, () => 0, token),
            () => true,
            token,
            later: (_, work) => work());
        var data = "hi"u8.ToArray();
        dispatcher.Handle(new SetValue((byte)ControlId.Clipboard, 1));

        platform.PromptOpen = true;
        dispatcher.Handle(new BlobBegin((byte)BlobKind.ClipText, (uint)data.Length, ""));
        dispatcher.Handle(new BlobChunk(0, data));
        dispatcher.Handle(new BlobEnd(SHA256.HashData(data)));
        Assert.Empty(surface.Writes);

        // One that began before the prompt does not land under it either.
        platform.PromptOpen = false;
        dispatcher.Handle(new BlobBegin((byte)BlobKind.ClipText, (uint)data.Length, ""));
        dispatcher.Handle(new BlobChunk(0, data));
        platform.PromptOpen = true;
        dispatcher.Handle(new BlobEnd(SHA256.HashData(data)));
        Assert.Empty(surface.Writes);
    }

    [Fact]
    public void ABlobOnItsWayToTheClipboardIsDroppedWhenAPromptOpens()
    {
        var surface = new FakeClipboard();
        var token = TestContext.Current.CancellationToken;
        Action write = () => { };
        dispatcher.Clipboard = new ClipboardSync(
            surface,
            new BlobSender(_ => { }, LinkKind.Bluetooth, () => 0, token),
            () => true,
            token,
            later: (_, work) => write = work)
        {
            Held = () => platform.PromptOpen,
        };
        var data = "hi"u8.ToArray();
        dispatcher.Handle(new SetValue((byte)ControlId.Clipboard, 1));
        dispatcher.Handle(new BlobBegin((byte)BlobKind.ClipText, (uint)data.Length, ""));
        dispatcher.Handle(new BlobChunk(0, data));
        dispatcher.Handle(new BlobEnd(SHA256.HashData(data)));

        platform.PromptOpen = true;
        write();

        Assert.Empty(surface.Writes);
    }

    [Fact]
    public void AScreenPictureIsTakenOnlyWhileAnnotateIsOpen()
    {
        var peeks = 0;
        var annotating = false;
        dispatcher.ScreenPeek = () => ++peeks > 0;

        dispatcher.Handle(new RunAction((byte)ActionId.ScreenPeek));
        dispatcher.Annotating = () => annotating;
        dispatcher.Handle(new RunAction((byte)ActionId.ScreenPeek));
        annotating = true;
        dispatcher.Handle(new RunAction((byte)ActionId.ScreenPeek));

        Assert.Equal(1, peeks);
        Assert.Equal(2, dispatcher.Dropped);
    }

    [Fact]
    public void AppFramesWithNoPickerSetAreDroppedAndCounted()
    {
        var answers = new List<string>();
        dispatcher.AppAddReply = answers.Add;

        dispatcher.Handle(new RunAction((byte)ActionId.AppsList));
        dispatcher.Handle(new RunAction((byte)ActionId.AppsCancel));
        dispatcher.Handle(new Text((byte)TextKind.AppAdd, "1.0"));

        Assert.Equal(3, dispatcher.Dropped);
        Assert.Empty(answers);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void TheOpenAppsAskIsDroppedWithoutAnAnswererAndAnsweredWithOne()
    {
        dispatcher.Handle(new RunAction((byte)ActionId.OpenAppsList));
        Assert.Equal(1, dispatcher.Dropped);

        var asked = 0;
        dispatcher.OpenApps = () =>
        {
            asked++;
            return true;
        };
        dispatcher.Handle(new RunAction((byte)ActionId.OpenAppsList));

        Assert.Equal(1, asked);
        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void APickFromTheListAddsWhatThisLaptopOfferedAndAnswers()
    {
        var store = TempStore();
        var wire = new List<Frame>();
        var answers = new List<string>();
        dispatcher.Apps = PickerOver(store, wire);
        dispatcher.AppAddReply = answers.Add;

        dispatcher.Handle(new RunAction((byte)ActionId.AppsList));
        dispatcher.Handle(new RunAction((byte)ActionId.AppsCancel));
        dispatcher.Handle(new Text((byte)TextKind.AppAdd, "1.0"));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Contains(wire, frame => frame is BlobBegin { Kind: (byte)BlobKind.AppList });
        Assert.Equal(AppAddStatus.Added, Assert.Single(answers));
        Assert.Equal("tool.lnk", Assert.Single(store.Macros).Target);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void APhoneWithOnlyTheOldGridAddsNoMacroItCouldNotShow()
    {
        var store = TempStore();
        for (var i = 0; i < IMacroRunner.LegacySlots; i++)
        {
            Assert.Equal(AppAddStatus.Added, store.TryAdd(new Macro($"M{i}", $"m{i}.exe", null)));
        }

        var answers = new List<string>();
        dispatcher.Apps = PickerOver(store, []);
        dispatcher.AppAddReply = answers.Add;
        dispatcher.OffersMacroList = true;
        dispatcher.Handle(new RunAction((byte)ActionId.AppsList));

        dispatcher.Handle(new Text((byte)TextKind.AppAdd, "1.0"));
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, Feature.MacroList));
        dispatcher.Handle(new Text((byte)TextKind.AppAdd, "1.0"));

        Assert.Equal([AppAddStatus.Full, AppAddStatus.Added], answers);
        Assert.Equal(IMacroRunner.LegacySlots + 1, store.Macros.Count);
    }

    [Fact]
    public void NoTextFromThePhoneBecomesATarget()
    {
        const string Hostile = "C:\\Windows\\System32\\cmd.exe";
        var store = TempStore();
        var answers = new List<string>();
        dispatcher.Apps = PickerOver(store, []);
        dispatcher.AppAddReply = answers.Add;
        dispatcher.Handle(new RunAction((byte)ActionId.AppsList));

        for (var kind = 0; kind <= byte.MaxValue; kind++)
        {
            dispatcher.Handle(new Text((byte)kind, Hostile));
        }

        Assert.Empty(store.Macros);
        Assert.Empty(Directory.GetFiles(dir));
        Assert.Equal(AppAddStatus.Stale, Assert.Single(answers));
    }

    [Fact]
    public void AppPickerAddIsTheOnlyPathFromPhoneTextToTheStore()
    {
        // The shape that makes the test above hold for every string, not only the ones it tried: the dispatcher holds
        // no store, its runner takes slots, and the picker's one door that accepts text is Add.
        var fields = typeof(Dispatcher).GetFields(BindingFlags.Instance | BindingFlags.Public | BindingFlags.NonPublic);
        Assert.DoesNotContain(fields, field => field.FieldType == typeof(MacroStore));
        Assert.All(
            typeof(IMacroRunner).GetMethods(),
            method => Assert.Equal(typeof(int), Assert.Single(method.GetParameters()).ParameterType));
        var takingText = typeof(AppPicker)
            .GetMethods(BindingFlags.Instance | BindingFlags.Public | BindingFlags.DeclaredOnly)
            .Where(method => method.GetParameters().Any(parameter => parameter.ParameterType == typeof(string)));
        Assert.Equal(nameof(AppPicker.Add), Assert.Single(takingText).Name);
    }

    [Theory]
    [InlineData(64, 0)]
    [InlineData(70, 6)]
    [InlineData(78, 14)]
    public void AMacroIdReachesTheStoreAsASlotIndexOnly(byte id, int slot)
    {
        macros.Answer = true;

        dispatcher.Handle(new RunAction(id));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(slot, Assert.Single(macros.Slots));
        Assert.Empty(platform.Calls);
    }

    [Theory]
    [InlineData(64)]
    [InlineData(70)]
    [InlineData(78)]
    public void AMacroSlotWithNothingInItIsDropped(byte id)
    {
        // The block is 64..95 whether or not the laptop has filled it. An empty slot must be refused the
        // same way an unknown id is, rather than counting as handled and silently doing nothing.
        dispatcher.Handle(new RunAction(id));
        Assert.Equal(1, dispatcher.Dropped);
    }

    [Theory]
    [InlineData("1", 1)]
    [InlineData("12", 12)]
    public void ASceneRunReachesTheStoreAsAFolderNumberOnly(string payload, int folder)
    {
        macros.Answer = true;

        dispatcher.Handle(new Text((byte)TextKind.SceneRun, payload));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(folder, Assert.Single(macros.Scenes));
        Assert.Empty(platform.Calls);
    }

    [Theory]
    [InlineData("0")]
    [InlineData("13")]
    [InlineData("01")]
    [InlineData("x")]
    [InlineData("")]
    public void ASceneRunOutOfRangeIsDroppedAndCounted(string payload)
    {
        macros.Answer = true;

        dispatcher.Handle(new Text((byte)TextKind.SceneRun, payload));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(macros.Scenes);
    }

    [Fact]
    public void ASceneTheStoreRefusesIsDroppedAndCounted()
    {
        dispatcher.Handle(new Text((byte)TextKind.SceneRun, "2"));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Equal(2, Assert.Single(macros.Scenes));
    }

    /// <summary>Both sides named macrolist: this laptop offers it and the phone said so in TEXT 49.</summary>
    private void PagedList()
    {
        dispatcher.OffersMacroList = true;
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "bigfiles/macrolist"));
    }

    [Fact]
    public void ThePagedListIsOnOnlyWhenBothSidesNameIt()
    {
        Assert.False(dispatcher.MacroListOn);
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "macrolist"));
        Assert.False(dispatcher.MacroListOn);
        dispatcher.OffersMacroList = true;
        Assert.True(dispatcher.MacroListOn);
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "folders"));
        Assert.False(dispatcher.MacroListOn);
        Assert.Equal(0, dispatcher.Dropped);
    }

    [Fact]
    public void BigFilesIsOnOnlyWhenThePhoneNamesIt()
    {
        Assert.False(dispatcher.BigFilesOn);
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "folders/macrolist"));
        Assert.False(dispatcher.BigFilesOn);
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "folders/bigfiles"));
        Assert.True(dispatcher.BigFilesOn);
    }

    [Theory]
    [InlineData("0", 0, false)]
    [InlineData("999", 999, false)]
    [InlineData("x7", 7, true)]
    public void AMacroRunReachesTheStoreAsAnIndexOnly(string payload, int index, bool close)
    {
        PagedList();
        macros.Answer = true;

        dispatcher.Handle(new Text((byte)TextKind.MacroRun, payload));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(index, Assert.Single(close ? macros.Closed : macros.Slots));
        Assert.Empty(close ? macros.Slots : macros.Closed);
    }

    [Theory]
    [InlineData("1000")]
    [InlineData("-1")]
    [InlineData("07")]
    [InlineData("x")]
    public void AMacroRunOutOfRangeIsDroppedAndCounted(string payload)
    {
        PagedList();
        macros.Answer = true;

        dispatcher.Handle(new Text((byte)TextKind.MacroRun, payload));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(macros.Slots);
        Assert.Empty(macros.Closed);
    }

    [Fact]
    public void AMacroTheStoreRefusesIsDroppedAndCounted()
    {
        PagedList();

        dispatcher.Handle(new Text((byte)TextKind.MacroRun, "40"));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Equal(40, Assert.Single(macros.Slots));
    }

    [Fact]
    public void WithoutThePagedListItsFramesAreDroppedAndCounted()
    {
        // FEATURE macrolist off, which is every phone until it ships: the three asks reach nothing.
        macros.Answer = true;
        List<string> asks = [];
        dispatcher.MacroListAsk = (_, _, query) => asks.Add(query);
        dispatcher.MacroIconsAsk = (_, _) => asks.Add("icons");
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "macrolist"));

        dispatcher.Handle(new Text((byte)TextKind.MacroRun, "1"));
        dispatcher.Handle(new Text((byte)TextKind.MacroListAsk, "0//"));
        dispatcher.Handle(new Text((byte)TextKind.MacroIconsAsk, "128/1"));

        Assert.Equal(3, dispatcher.Dropped);
        Assert.Empty(macros.Slots);
        Assert.Empty(asks);
    }

    [Fact]
    public void AListAskReachesTheSessionAsAStartAFolderAndAQuery()
    {
        PagedList();
        List<(int Start, int Folder, string Query)> asks = [];
        dispatcher.MacroListAsk = (start, folder, query) => asks.Add((start, folder, query));

        dispatcher.Handle(new Text((byte)TextKind.MacroListAsk, "20/3/a/b"));
        dispatcher.Handle(new Text((byte)TextKind.MacroListAsk, "1000//x"));

        Assert.Equal((20, 3, "a/b"), Assert.Single(asks));
        Assert.Equal(1, dispatcher.Dropped);
    }

    [Fact]
    public void AnIconsAskReachesTheSessionAsASideAndIndexes()
    {
        PagedList();
        List<(int Side, IReadOnlyList<int> Indexes)> asks = [];
        dispatcher.MacroIconsAsk = (side, indexes) => asks.Add((side, indexes));

        dispatcher.Handle(new Text((byte)TextKind.MacroIconsAsk, "128/3,999"));
        dispatcher.Handle(new Text((byte)TextKind.MacroIconsAsk, "128/3,1000"));

        var ask = Assert.Single(asks);
        Assert.Equal(128, ask.Side);
        Assert.Equal([3, 999], ask.Indexes.ToList());
        Assert.Equal(1, dispatcher.Dropped);
    }

    [Fact]
    public void WithNoSessionTheAsksAreDroppedAndCounted()
    {
        PagedList();

        dispatcher.Handle(new Text((byte)TextKind.MacroListAsk, "0//"));
        dispatcher.Handle(new Text((byte)TextKind.MacroIconsAsk, "128/1"));

        Assert.Equal(2, dispatcher.Dropped);
    }

    [Theory]
    [InlineData(63)]
    [InlineData(79)]
    public void AnIdEitherSideOfTheMacroBlockIsNotAMacro(byte id)
    {
        // 63 is below the block and 79 is the first slot past the grid's fifteen. Neither is in the action
        // table either, so both drop — the point is that the arithmetic stops at the grid, not at the block.
        macros.Answer = true;

        dispatcher.Handle(new RunAction(id));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(macros.Slots);
        Assert.Empty(platform.Calls);
    }

    [Theory]
    [InlineData(96, 0)]
    [InlineData(102, 6)]
    [InlineData(110, 14)]
    public void ACloseIdReachesTheStoreAsASlotIndexOnly(byte id, int slot)
    {
        macros.Answer = true;

        dispatcher.Handle(new RunAction(id));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(slot, Assert.Single(macros.Closed));
        Assert.Empty(macros.Slots);
        Assert.Empty(platform.Calls);
    }

    [Theory]
    [InlineData(111)]
    [InlineData(127)]
    public void ACloseIdPastTheGridIsDropped(byte id)
    {
        macros.Answer = true;

        dispatcher.Handle(new RunAction(id));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(macros.Closed);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void ACloseTheStoreRefusesIsDropped()
    {
        dispatcher.Handle(new RunAction((byte)ActionId.MacroCloseBase));

        Assert.Equal(1, dispatcher.Dropped);
    }

    [Fact]
    public void TheMacroGridOpeningAndClosingReachTheSession()
    {
        List<bool> seen = [];
        dispatcher.MacroWatch = seen.Add;

        dispatcher.Handle(new RunAction((byte)ActionId.MacrosWatch));
        dispatcher.Handle(new RunAction((byte)ActionId.MacrosUnwatch));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal([true, false], seen);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void WithNoWatcherTheMacroGridIdsAreDropped()
    {
        // A laptop that cannot see windows answers the way an older one would.
        dispatcher.Handle(new RunAction((byte)ActionId.MacrosWatch));
        dispatcher.Handle(new RunAction((byte)ActionId.MacrosUnwatch));

        Assert.Equal(2, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void ThePowerIdsReachPowerAndNeverThePlatform()
    {
        var fake = new PowerControlTests.FakePower();
        List<string> states = [];
        dispatcher.Power = new PowerControl(fake, states.Add);

        dispatcher.Handle(new RunAction((byte)ActionId.Sleep));
        dispatcher.Handle(new RunAction((byte)ActionId.Hibernate));
        dispatcher.Handle(new RunAction((byte)ActionId.Restart));
        dispatcher.Handle(new RunAction((byte)ActionId.PowerCancel));
        dispatcher.Handle(new RunAction((byte)ActionId.ShutDown));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(1, fake.Slept);
        Assert.Equal(["restart/60", "", "shutdown/60"], states);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void WithNoPowerTheFivePowerIdsAreDropped()
    {
        foreach (var id in new[] { ActionId.Sleep, ActionId.Hibernate, ActionId.Restart, ActionId.ShutDown, ActionId.PowerCancel })
        {
            dispatcher.Handle(new RunAction((byte)id));
        }

        Assert.Equal(5, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void RecordingIsReportedWithNoCaptureAndCancelOnlyWithinEightSeconds()
    {
        List<string> states = [];
        long now = 1_000;
        dispatcher.CaptureStateReply = states.Add;
        dispatcher.Clock = () => now;

        dispatcher.Handle(new RunAction((byte)ActionId.CaptureRecord));
        now += 9_000;
        dispatcher.Handle(new RunAction((byte)ActionId.CaptureCancel));
        Assert.Equal(["recording"], states);

        dispatcher.Handle(new RunAction((byte)ActionId.CaptureRecord));
        dispatcher.Handle(new RunAction((byte)ActionId.CaptureRecord));
        now += 2_000;
        dispatcher.Handle(new RunAction((byte)ActionId.CaptureCancel));
        Assert.Equal(["recording", "idle", "recording", "idle"], states);
        Assert.Equal(0, dispatcher.Dropped);
    }

    [Theory]
    [InlineData((byte)ActionId.CaptureRegion, "Run CaptureRegion")]
    [InlineData((byte)ActionId.CaptureScreen, "Run CaptureScreen")]
    [InlineData((byte)ActionId.CaptureRecord, "Run CaptureRecord")]
    [InlineData((byte)ActionId.CaptureCancel, "Run CaptureCancel")]
    public void ACaptureActionReachesThePlatformAsItself(byte id, string expected)
    {
        dispatcher.Handle(new RunAction(id));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(expected, Assert.Single(platform.Calls));
    }

    [Fact]
    public void AnActionThePlatformCannotDoIsDropped()
    {
        // The app switcher stepped without being opened, a stroke edit with no session: the platform says no.
        platform.Answer = false;

        dispatcher.Handle(new RunAction((byte)ActionId.AppSwitchNext));
        dispatcher.Handle(new RunAction((byte)ActionId.AnnotateUndo));

        Assert.Equal(2, dispatcher.Dropped);
        Assert.Equal(["Run AppSwitchNext", "Run AnnotateUndo"], platform.Calls);
    }

    [Fact]
    public void APinFrameAfterTheHandshakeIsDropped()
    {
        // The PIN is only ever asked between trust and HELLO_ACK; once a phone is in, a PIN frame means nothing.
        dispatcher.Handle(new PinAnswer(new Pin("123456")));
        dispatcher.Handle(new PinRequest(5, 0));
        Assert.Equal(2, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void APenPointGoesToThePlatformAndARefusedOneIsDropped()
    {
        // Whether a point is taken depends on the annotate session, which is the platform's.
        dispatcher.Handle(new Pen(1, 2, 1));
        platform.Answer = false;
        dispatcher.Handle(new Pen(3, 4, 7));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Equal(["Pen 1 2 1", "Pen 3 4 7"], platform.Calls);
    }

    [Fact]
    public void APenColourReachesThePlatformAsAControl()
    {
        // 8 passes the 0..100 guard every SET goes through; the palette behind the platform is what refuses it.
        dispatcher.Handle(new SetValue((byte)ControlId.PenColor, 6));
        platform.Answer = false;
        dispatcher.Handle(new SetValue((byte)ControlId.PenColor, 8));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Equal(["Set PenColor 6", "Set PenColor 8"], platform.Calls);
    }

    [Theory]
    [InlineData((byte)ControlId.PenWidth, 20)]
    [InlineData((byte)ControlId.PenWidth, 100)]
    [InlineData((byte)ControlId.PenOpacity, 10)]
    [InlineData((byte)ControlId.PenOpacity, 100)]
    public void APenWidthOrOpacityReachesThePlatformAsAControl(byte id, int value)
    {
        // A byte, not the internal ControlId: a public test method cannot take an internal type.
        var control = (ControlId)id;
        dispatcher.Handle(new SetValue((byte)control, (byte)value));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal([Invariant($"Set {control} {value}")], platform.Calls);
    }

    [Theory]
    [InlineData((byte)ControlId.PenWidth)]
    [InlineData((byte)ControlId.PenOpacity)]
    public void APenWidthOrOpacityAbove100IsDroppedBeforeThePlatform(byte control)
    {
        dispatcher.Handle(new SetValue(control, 101));
        dispatcher.Handle(new SetValue(control, 255));

        Assert.Equal(2, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void APenRgbReachesThePlatformAsANumberAndOnlyWhenItIsSixHexDigits()
    {
        dispatcher.Handle(new Text((byte)TextKind.PenRgb, "FF3B30"));
        dispatcher.Handle(new Text((byte)TextKind.PenRgb, "0068d6"));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(["PenRgb 16726832", "PenRgb 26838"], platform.Calls);
    }

    [Theory]
    [InlineData("")]
    [InlineData("12345")]
    [InlineData("GGGGGG")]
    [InlineData("#123456")]
    [InlineData("1234567")]
    public void AMalformedPenRgbIsDroppedBeforeThePlatform(string text)
    {
        dispatcher.Handle(new Text((byte)TextKind.PenRgb, text));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void APenRgbThePlatformRefusesIsDropped()
    {
        platform.Answer = false;
        dispatcher.Handle(new Text((byte)TextKind.PenRgb, "123456"));

        Assert.Equal(1, dispatcher.Dropped);
    }

    [Fact]
    public void AnUnknownControlIsDropped()
    {
        dispatcher.Handle(new SetValue(99, 50));
        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void AValueAboveOneHundredIsDropped()
    {
        dispatcher.Handle(new SetValue((byte)ControlId.Volume, 101));
        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void AnUnknownMouseButtonIsDropped()
    {
        dispatcher.Handle(new PointerButton(3, Down: true));
        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void InputFramesReachThePlatformAsTheyCame()
    {
        dispatcher.Handle(new Move(-3, 4));
        dispatcher.Handle(new PointerButton(2, Down: true));
        dispatcher.Handle(new Scroll(5, -6));
        dispatcher.Handle(new Zoom(-120));
        dispatcher.Handle(new Text((byte)TextKind.Type, "hi"));
        dispatcher.Handle(new Key(0x41, Down: false));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(["Move -3 4", "Button 2 True", "Scroll 5 -6", "Zoom -120", "Type hi", "Key 65 False"], platform.Calls);
    }

    [Fact]
    public void FramesOnlyTheLaptopSendsAreDropped()
    {
        dispatcher.Handle(new Pong(1));
        dispatcher.Handle(new StateReport(0, 0, 0));
        dispatcher.Handle(new HelloAck(1));
        dispatcher.Handle(new Text(0, "x"));
        Assert.Equal(4, dispatcher.Dropped);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void AControllerFrameWithNoControllerPluggedInIsDropped()
    {
        // The A button and a stick pushed right: a frame that would be acted on if a pad were attached.
        platform.Answer = false;
        dispatcher.Handle(new PadState((ushort)PadButton.A, 0, 0, 32767, 0, 0, 0));
        Assert.Equal(1, dispatcher.Dropped);
        Assert.Equal("Pad", Assert.Single(platform.Calls));
    }

    [Theory]
    [InlineData((byte)ActionId.PadAttach, "AttachPad")]
    [InlineData((byte)ActionId.PadDetach, "DetachPad")]
    public void AskingForTheControllerIsAnsweredEvenWhenThereIsNoDriver(byte id, string call)
    {
        List<string> answers = [];
        dispatcher.PadStatusReply = answers.Add;

        dispatcher.Handle(new RunAction(id));

        // Answered rather than dropped: the laptop understood the ask and said what it could do about it.
        // A phone that heard nothing back could not tell this laptop from one too old to know the id.
        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal(PadStatus.NoDriver, Assert.Single(answers));
        Assert.Equal(call, Assert.Single(platform.Calls));
    }

    [Fact]
    public void AHandlerThatThrowsIsDroppedRatherThanEndingTheApp()
    {
        // Anything that is not a dead socket is counted and the session carries on, where it used to escape the
        // session thread.
        dispatcher.PadStatusReply = _ => throw new InvalidOperationException("a bug in a handler");

        dispatcher.Handle(new RunAction((byte)ActionId.PadAttach));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Equal(1, dispatcher.Failed);
    }

    [Fact]
    public void ADeadSocketStillEndsTheSession()
    {
        // The reply writes to the socket. A failed write is the session's to see, not a frame to count.
        dispatcher.PadStatusReply = _ => throw new IOException("the phone went away");

        Assert.Throws<IOException>(() => dispatcher.Handle(new RunAction((byte)ActionId.PadAttach)));
        Assert.Equal(0, dispatcher.Failed);
    }

    /// <summary>A platform that does nothing but write each call down, and answers whatever the test set.</summary>
    private sealed class RecordingPlatform : IPlatform
    {
        public bool InputHeld { get; set; }

        public bool PromptOpen { get; set; }

        public List<string> Calls { get; } = [];

        public bool Answer { get; set; } = true;

        public void Move(int dx, int dy) => Calls.Add(Invariant($"Move {dx} {dy}"));

        public void Button(byte id, bool down) => Calls.Add(Invariant($"Button {id} {down}"));

        public void Scroll(int dx, int dy) => Calls.Add(Invariant($"Scroll {dx} {dy}"));

        public void Zoom(int delta) => Calls.Add(Invariant($"Zoom {delta}"));

        public void Type(string text) => Calls.Add($"Type {text}");

        public void Key(ushort code, bool down) => Calls.Add(Invariant($"Key {code} {down}"));

        public bool Run(ActionId id) => Record($"Run {id}");

        public bool Set(ControlId control, byte percent) => Record(Invariant($"Set {control} {percent}"));

        public bool Seek(int seconds) => Record(Invariant($"Seek {seconds}"));

        public bool Pad(PadState state) => Record("Pad");

        public bool Pen(Pen pen) => Record(Invariant($"Pen {pen.X} {pen.Y} {pen.State}"));

        public bool PenRgb(int rgb) => Record(Invariant($"PenRgb {rgb}"));

        public string AttachPad()
        {
            Calls.Add("AttachPad");
            return PadStatus.NoDriver;
        }

        public string DetachPad()
        {
            Calls.Add("DetachPad");
            return PadStatus.NoDriver;
        }

        private bool Record(string call)
        {
            Calls.Add(call);
            return Answer;
        }
    }

    private static AppPicker PickerOver(MacroStore store, List<Frame> wire)
    {
        var token = TestContext.Current.CancellationToken;
        var epochs = 0;

        // Its own epoch count: the shared one moves whenever another test lists apps, so "1.0" would be stale.
        return new AppPicker(
            new FakeCatalog { Apps = [new("Tool", "tool.lnk", null)] },
            store,
            new BlobSender(wire.Add, LinkKind.Bluetooth, () => 0, token),
            token,
            work => work(),
            _ => true,
            () => ++epochs);
    }

    private MacroStore TempStore()
    {
        Directory.CreateDirectory(dir);
        return new MacroStore(Path.Combine(dir, "macros.txt"), new NoLauncher(), work => work());
    }

    private sealed class NoLauncher : IMacroLauncher
    {
        public void Launch(string target, string? arguments) => throw new InvalidOperationException("nothing launches here");

        public void Run(string commandLine) => throw new InvalidOperationException("nothing runs here");
    }

    /// <summary>A macro list that runs nothing: it notes the slot it was handed and answers what the test set.</summary>
    private sealed class RecordingMacros : IMacroRunner
    {
        public List<int> Slots { get; } = [];

        public List<int> Closed { get; } = [];

        public bool Answer { get; set; }

        public bool Run(int index)
        {
            Slots.Add(index);
            return Answer;
        }

        public bool Close(int index)
        {
            Closed.Add(index);
            return Answer;
        }

        public List<int> Scenes { get; } = [];

        public bool LaunchScene(int folder)
        {
            Scenes.Add(folder);
            return Answer;
        }
    }

    [Theory]
    [InlineData(0)]
    [InlineData(1)]
    public void TheForegroundWatchReachesTheSession(int value)
    {
        List<bool> seen = [];
        dispatcher.ForegroundWatch = seen.Add;

        dispatcher.Handle(new SetValue((byte)ControlId.ForegroundWatch, (byte)value));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal([value == 1], seen);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void AForegroundWatchAboveOneOrWithNoSourceIsDropped()
    {
        List<bool> seen = [];
        dispatcher.Handle(new SetValue((byte)ControlId.ForegroundWatch, 1));
        dispatcher.ForegroundWatch = seen.Add;
        dispatcher.Handle(new SetValue((byte)ControlId.ForegroundWatch, 2));

        Assert.Equal(2, dispatcher.Dropped);
        Assert.Empty(seen);
        Assert.Empty(platform.Calls);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(1)]
    [InlineData(63)]
    public void TheDashWatchMaskReachesTheHost(int value)
    {
        List<int> seen = [];
        dispatcher.DashWatch = seen.Add;

        dispatcher.Handle(new SetValue((byte)ControlId.DashWatch, (byte)value));

        Assert.Equal(0, dispatcher.Dropped);
        Assert.Equal([value], seen);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void ADashWatchAbove63OrWithNoHostIsDropped()
    {
        List<int> seen = [];
        dispatcher.Handle(new SetValue((byte)ControlId.DashWatch, 1));
        dispatcher.DashWatch = seen.Add;
        dispatcher.Handle(new SetValue((byte)ControlId.DashWatch, 64));

        Assert.Equal(2, dispatcher.Dropped);
        Assert.Empty(seen);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void TheSpeedTestControlReachesTheHostAndAnythingElseIsDropped()
    {
        List<bool> seen = [];
        dispatcher.Handle(new SetValue((byte)ControlId.SpeedTest, 1));
        dispatcher.SpeedTest = seen.Add;
        dispatcher.Handle(new SetValue((byte)ControlId.SpeedTest, 1));
        dispatcher.Handle(new SetValue((byte)ControlId.SpeedTest, 0));
        dispatcher.Handle(new SetValue((byte)ControlId.SpeedTest, 2));

        Assert.Equal(2, dispatcher.Dropped);
        Assert.Equal([true, false], seen);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void TheDeveloperValueReachesTheHostAndAnythingElseIsDropped()
    {
        List<bool> seen = [];
        dispatcher.Handle(new SetValue((byte)ControlId.Developer, 1));
        dispatcher.Developer = seen.Add;
        dispatcher.Handle(new SetValue((byte)ControlId.Developer, 1));
        dispatcher.Handle(new SetValue((byte)ControlId.Developer, 0));
        dispatcher.Handle(new SetValue((byte)ControlId.Developer, 2));

        Assert.Equal(2, dispatcher.Dropped);
        Assert.Equal([true, false], seen);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void ALinkIdReachesTheHostAsAnAddressAndAMalformedOneIsDropped()
    {
        List<string> seen = [];
        const string id = "00112233445566778899aabbccddeeff";
        dispatcher.Handle(new Text((byte)TextKind.LinkId, id));
        dispatcher.PhoneNamed = seen.Add;
        dispatcher.Handle(new Text((byte)TextKind.LinkId, id));
        dispatcher.Handle(new Text((byte)TextKind.LinkId, id.ToUpperInvariant()));
        dispatcher.Handle(new Text((byte)TextKind.LinkId, id[1..]));

        Assert.Equal(3, dispatcher.Dropped);
        Assert.Equal(["link:" + id], seen);
    }

    [Fact]
    public void TheAutoLockValueReachesTheHostAndAnythingElseIsDropped()
    {
        List<bool> seen = [];
        dispatcher.Handle(new SetValue((byte)ControlId.AutoLock, 1));
        dispatcher.AutoLock = seen.Add;
        dispatcher.Handle(new SetValue((byte)ControlId.AutoLock, 1));
        dispatcher.Handle(new SetValue((byte)ControlId.AutoLock, 0));
        dispatcher.Handle(new SetValue((byte)ControlId.AutoLock, 2));

        Assert.Equal(2, dispatcher.Dropped);
        Assert.Equal([true, false], seen);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void GoodbyeReachesTheHostAndNeverThePlatform()
    {
        var goodbyes = 0;
        dispatcher.Handle(new RunAction((byte)ActionId.Goodbye));
        dispatcher.Goodbye = () => goodbyes++;
        dispatcher.Handle(new RunAction((byte)ActionId.Goodbye));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Equal(1, goodbyes);
        Assert.Empty(platform.Calls);
    }

    [Fact]
    public void APermAnswerTheBrokerTakesIsHandledAndOneItRefusesIsDropped()
    {
        List<string> seen = [];
        dispatcher.Handle(new Text((byte)TextKind.PermAnswer, "0123456789ab/a"));
        dispatcher.PermAnswer = wire =>
        {
            seen.Add(wire);
            return wire == "0123456789ab/a";
        };
        dispatcher.Handle(new Text((byte)TextKind.PermAnswer, "0123456789ab/a"));
        dispatcher.Handle(new Text((byte)TextKind.PermAnswer, "garbage"));

        Assert.Equal(2, dispatcher.Dropped);
        Assert.Equal(["0123456789ab/a", "garbage"], seen);
        Assert.Empty(platform.Calls);
    }

    private void SendNotification(string label, byte[] data, uint? claimed = null)
    {
        dispatcher.Handle(new BlobBegin((byte)BlobKind.PhoneNotification, claimed ?? (uint)data.Length, label));
        dispatcher.Handle(new BlobChunk(0, data));
        dispatcher.Handle(new BlobEnd(SHA256.HashData(data)));
    }

    [Fact]
    public void APhoneNotificationIsShownOnlyWhenBothSidesNamedPhonenotify()
    {
        List<PhoneNotification> shown = [];
        var data = NotifyMessage.Encode("Chat", "Asha", "Hi")!;

        dispatcher.ShowPhoneNotification = shown.Add;
        SendNotification("7/r", data);
        Assert.Equal(1, dispatcher.Dropped);

        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "phonenotify"));
        SendNotification("7/r", data);
        Assert.Equal(1, dispatcher.Dropped);
        Assert.Equal([new PhoneNotification("7", true, "Chat", "Asha", "Hi")], shown);

        dispatcher.ShowPhoneNotification = null;
        SendNotification("7/r", data);
        Assert.Equal(2, dispatcher.Dropped);
        Assert.Single(shown);
        Assert.Empty(platform.Calls);
    }

    [Theory]
    [InlineData("bad label/r")]
    [InlineData("7")]
    public void APhoneNotificationWithAMalformedLabelIsDroppedAndCounted(string label)
    {
        List<PhoneNotification> shown = [];
        dispatcher.ShowPhoneNotification = shown.Add;
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "phonenotify"));

        SendNotification(label, NotifyMessage.Encode("Chat", "Asha", "Hi")!);

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(shown);
    }

    [Fact]
    public void APhoneNotificationOverTheByteCapIsDrainedAndCounted()
    {
        List<PhoneNotification> shown = [];
        dispatcher.ShowPhoneNotification = shown.Add;
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "phonenotify"));

        SendNotification("7/", Encoding.UTF8.GetBytes("A\nT\nbody"), claimed: NotifyMessage.MaxBytes + 1);
        SendNotification("8/", Encoding.UTF8.GetBytes("A\nT\nbody"));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Equal("8", Assert.Single(shown).Id);
    }

    [Fact]
    public void APhoneNotificationWithNoLineFeedIsDroppedAndCounted()
    {
        List<PhoneNotification> shown = [];
        dispatcher.ShowPhoneNotification = shown.Add;
        dispatcher.Handle(new Text((byte)TextKind.PhoneFeatures, "phonenotify"));

        SendNotification("7/", Encoding.UTF8.GetBytes("no line feed"));

        Assert.Equal(1, dispatcher.Dropped);
        Assert.Empty(shown);
    }
}
