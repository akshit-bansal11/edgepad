using System.Globalization;
using System.Text;
using Edgepad.Macros;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The sanitising is what is worth pinning here: a name that kept a '/' or a tab would split into two on the
/// phone, and every button after it would run the wrong macro. Run only ever reaches a recording launcher here,
/// never the shell — a test that launched something would be a test that launched something on whoever ran it.
/// </summary>
public sealed class MacroStoreTests : IDisposable
{
    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));

    private static readonly ushort[] CtrlS = [0x11, 0x53];

    private string MacrosFile => Path.Combine(dir, "macros.txt");

    private readonly RecordingLauncher launcher = new();

    private MacroStore NewStore() => new(MacrosFile, launcher, work => work());

    private MacroStore StoreWith(MacroOpenWatcherTests.FakeWindows windows)
    {
        var store = new MacroStore(MacrosFile, launcher, work => work(), windows, _ => Task.CompletedTask);
        store.Save([new Macro("One", "one.exe", null), new Macro("Two", "two.exe", "-x")]);
        return store;
    }

    [Fact]
    public void AFileThatCouldNotBeReadKeepsItsMacros()
    {
        NewStore().Save([new Macro("Old", "old.exe", null)]);
        MacroStore store;
        using (new FileStream(MacrosFile, FileMode.Open, FileAccess.Read, FileShare.None))
        {
            store = NewStore();
        }

        Assert.Null(store.Save([new Macro("New", "new.exe", null)]));

        Assert.Equal("Old/New", NewStore().Names());
    }

    [Fact]
    public void AFailedWriteDoesNotForgetThatTheFileWasNeverRead()
    {
        NewStore().Save([new Macro("Old", "old.exe", null)]);
        MacroStore store;
        using (new FileStream(MacrosFile, FileMode.Open, FileAccess.Read, FileShare.None))
        {
            store = NewStore();
        }

        // A folder where the temporary file goes makes the write fail.
        Directory.CreateDirectory(MacrosFile + ".tmp");
        Assert.NotNull(store.Save([new Macro("New", "new.exe", null)]));
        Directory.Delete(MacrosFile + ".tmp");

        Assert.Null(store.Save([new Macro("New", "new.exe", null)]));

        Assert.Equal("Old/New", NewStore().Names());
    }

    [Fact]
    public void AChangeToAFileThatStillCannotBeReadIsRefused()
    {
        NewStore().Save([new Macro("Old", "old.exe", null)]);
        using (new FileStream(MacrosFile, FileMode.Open, FileAccess.Read, FileShare.None))
        {
            var store = NewStore();

            Assert.NotNull(store.Save([new Macro("New", "new.exe", null)]));
            Assert.Equal(AppAddStatus.Failed, store.TryAdd(new Macro("Picked", "picked.exe", null)));
            Assert.Empty(store.Macros);
        }

        Assert.Equal("Old", NewStore().Names());
    }

    [Fact]
    public void NamesAreTheButtonLabelsJoinedForOneTextFrame()
    {
        var store = NewStore();
        store.Save([new Macro("Mail", "https://mail.google.com", null), new Macro("Code", "code.exe", "F:\\projects")]);

        Assert.Equal("Mail/Code", store.Names());
    }

    [Fact]
    public void ANameCannotKeepWhatSeparatesOneNameFromTheNext()
    {
        var store = NewStore();
        store.Save([new Macro("In/box\tnow", "mail.exe", null)]);

        Assert.Equal("In-box now", store.Macros[0].Name);
        Assert.Equal("In-box now", store.Names());
    }

    [Fact]
    public void ALongNameIsCutToWhatAPhoneButtonCanShow()
    {
        var store = NewStore();
        store.Save([new Macro("Visual Studio Code Insiders", "code.exe", null)]);

        Assert.Equal("Visual Studio Co", store.Macros[0].Name);
    }

    [Fact]
    public void AMacroWithNothingToLaunchIsDroppedRatherThanTakingAnIndex()
    {
        var store = NewStore();
        store.Save([new Macro("First", "one.exe", null), new Macro("Blank", "  ", null), new Macro("Last", "two.exe", null)]);

        Assert.Equal(2, store.Macros.Count);
        Assert.Equal("First/Last", store.Names());
    }

    [Fact]
    public void TheEditorIsToldWhichMacroHasNothingToOpen()
    {
        // The same test Save applies when it drops a row, so what the editor flags and what the store would
        // have dropped cannot drift apart: blank, spaces, and a tab that Plain turns into a space.
        Assert.Equal(-1, MacroStore.WithoutTarget([new Macro("One", "one.exe", null), new Macro("Two", "two.exe", null)]));
        Assert.Equal(1, MacroStore.WithoutTarget([new Macro("One", "one.exe", null), new Macro("Blank", "  ", null)]));
        Assert.Equal(0, MacroStore.WithoutTarget([new Macro("Tab", "\t", null), new Macro("", "", null)]));
        Assert.Equal(-1, MacroStore.WithoutTarget([]));
    }

    [Fact]
    public void AMacroWithNoArgumentsHasNoneRatherThanAnEmptyCommandLine()
    {
        var store = NewStore();
        store.Save([new Macro("Files", "explorer.exe", "   ")]);

        Assert.Null(store.Macros[0].Arguments);
        Assert.Null(NewStore().Macros[0].Arguments);
    }

    [Fact]
    public void MacrosSurviveARestart()
    {
        var saved = new Macro("Code", "code.exe", "F:\\projects");
        NewStore().Save([saved]);

        Assert.Equal(saved, Assert.Single(NewStore().Macros));
    }

    [Fact]
    public void NoMoreThanTheCapIsKept()
    {
        var store = NewStore();
        store.Save([.. Enumerable.Range(0, MacroStore.MaxMacros + 8).Select(i => new Macro($"M{i}", "one.exe", null))]);

        Assert.Equal(MacroStore.MaxMacros, store.Macros.Count);
        Assert.Equal("M0", store.Macros[0].Name);
    }

    [Fact]
    public void SavingTellsAWatcherTheNewNames()
    {
        // The bug this covers: the names went out once at the handshake, so a macro added while the phone
        // was connected did not reach it until the app was closed and opened again.
        // Reports after the opening one are handed to the thread pool, so a watcher cannot block the UI
        // thread that saved. The test therefore waits for them instead of assuming they have arrived, and
        // collects into a concurrent queue rather than a List that two threads would race.
        var store = NewStore();
        var seen = new System.Collections.Concurrent.ConcurrentQueue<string>();
        // A list overtaken by a newer one before it is delivered is dropped, so "Chrome" may not arrive.
        using var arrived = new ManualResetEventSlim();
        using var watch = store.Watch(names =>
        {
            seen.Enqueue(names);
            if (names == "Chrome/Notes")
            {
                arrived.Set();
            }
        });

        store.Save([new Macro("Chrome", "chrome.exe", null)]);
        store.Save([new Macro("Chrome", "chrome.exe", null), new Macro("Notes", "notes.exe", null)]);

        Assert.True(
            arrived.Wait(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken),
            "the watcher was never told");
        var got = string.Join("|", seen);
        Assert.True(got is "|Chrome|Chrome/Notes" or "|Chrome/Notes", got);
    }

    [Fact]
    public void TwoRapidSavesReachASlowWatcherInOrder()
    {
        // Each save hands the watcher its own pool item; a slow watcher must still end on the newest list.
        var store = NewStore();
        var seen = new System.Collections.Concurrent.ConcurrentQueue<string>();
        using var arrived = new ManualResetEventSlim();
        using var watch = store.Watch(names =>
        {
            if (names == "Chrome")
            {
                Thread.Sleep(100);
            }

            seen.Enqueue(names);
            if (names == "Chrome/Notes")
            {
                arrived.Set();
            }
        });

        store.Save([new Macro("Chrome", "chrome.exe", null)]);
        store.Save([new Macro("Chrome", "chrome.exe", null), new Macro("Notes", "notes.exe", null)]);

        Assert.True(arrived.Wait(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken));
        Thread.Sleep(300);
        Assert.Equal("Chrome/Notes", seen.Last());
        Assert.Single(seen, names => names == "Chrome/Notes");
    }

    [Fact]
    public void ADisposedWatchHearsNothingMore()
    {
        // A second watcher, still subscribed, is what makes this deterministic: once it has been told about
        // the save, that save's round of dispatch is done, so a disposed watcher that has heard nothing by
        // then never will. Sleeping instead would only prove the pool had not got round to it yet.
        var store = NewStore();
        var gone = new System.Collections.Concurrent.ConcurrentQueue<string>();
        var kept = new System.Collections.Concurrent.ConcurrentQueue<string>();
        using var told = new CountdownEvent(2);
        using var live = store.Watch(names =>
        {
            kept.Enqueue(names);
            told.Signal();
        });
        store.Watch(gone.Enqueue).Dispose();

        store.Save([new Macro("Chrome", "chrome.exe", null)]);

        Assert.True(
            told.Wait(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken),
            "the live watcher was never told");

        // The live one heard both: its opening report and the save. The disposed one heard only its own
        // opening report, which Watch makes on the caller's thread before handing back the handle.
        Assert.Equal(["", "Chrome"], kept);
        Assert.Single(gone);
    }

    [Fact]
    public void AFullGridOfLongestNamesStillFitsOneFrame()
    {
        // The whole reason the old grid is fifteen. If this fails, either the grid grew or the name budget did,
        // and some macro is about to reach the phone as a blank button.
        var store = NewStore();
        var full = new string('n', MacroStore.MaxNameBytes);
        store.Save([.. Enumerable.Range(0, IMacroRunner.LegacySlots).Select(_ => new Macro(full, "one.exe", null))]);

        var names = store.Names();

        Assert.Equal(IMacroRunner.LegacySlots, names.Split('/').Length);
        Assert.All(names.Split('/'), name => Assert.Equal(full, name));
        Assert.True(
            Encoding.UTF8.GetByteCount(names) <= MacroStore.MaxNamesBytes,
            $"{Encoding.UTF8.GetByteCount(names)} bytes is past what a TEXT payload's length byte can say");
    }

    [Fact]
    public void AnOldPhoneIsNamedExactlyTheFirstFifteen()
    {
        // TEXT 5 is all an older phone hears, so a long list reaches it as the grid it always drew.
        var store = NewStore();
        store.Save([.. Enumerable.Range(0, 40).Select(index => new Macro($"M{index}", "one.exe", null))]);

        Assert.Equal(string.Join('/', Enumerable.Range(0, IMacroRunner.LegacySlots).Select(index => $"M{index}")), store.Names());
    }

    [Fact]
    public void AFullListPagesIntoFramesThatEachFitAndTogetherNameEveryMacro()
    {
        var store = NewStore();
        var folders = Enumerable.Range(1, IMacroRunner.MaxFolders).Select(number => new MacroFolder($"F{number}", false, false)).ToList();
        var longest = new string('\u00e9', MacroStore.MaxNameBytes / 2);
        store.Save(
            [.. Enumerable.Range(0, IMacroRunner.MaxMacros).Select(index => new Macro(longest, "one.exe", null, Kind: MacroKind.Open, Folder: "F12"))],
            folders);

        var seen = new List<int>();
        while (seen.Count < IMacroRunner.MaxMacros)
        {
            var page = MacroWire.Page(store.Macros, store.Folders, seen.Count, 0, string.Empty);
            Assert.True(Encoding.UTF8.GetByteCount(page) <= FrameCodec.MaxTextBytes, $"{Encoding.UTF8.GetByteCount(page)} bytes");
            var parts = page.Split('/', 3);
            Assert.Equal(seen.Count.ToString(CultureInfo.InvariantCulture), parts[0]);
            Assert.Equal("1000", parts[1]);
            var entries = parts[2].Split('\n');
            Assert.NotEmpty(entries);
            foreach (var entry in entries)
            {
                Assert.StartsWith("a12/", entry, StringComparison.Ordinal);
                Assert.EndsWith("\t" + longest, entry, StringComparison.Ordinal);
                seen.Add(int.Parse(entry[4..entry.IndexOf('\t', StringComparison.Ordinal)], CultureInfo.InvariantCulture));
            }
        }

        Assert.Equal(Enumerable.Range(0, IMacroRunner.MaxMacros), seen);
    }

    [Fact]
    public void ANameWithATabOrALineFeedPagesAsOneEntry()
    {
        // The store turns both into spaces before a name ever reaches a page, so the entry's own tab and the line feed
        // between entries stay the only ones in the payload. A comma passes through untouched.
        var store = NewStore();
        store.Save([new Macro("Tea\tmilk", "one.exe", null), new Macro("Lunch\nbox", "two.exe", null), new Macro("Salt, pepper", "three.exe", null)]);

        Assert.Equal("0/3/a0/0\tTea milk\na0/1\tLunch box\na0/2\tSalt, pepper", MacroWire.Page(store.Macros, store.Folders, 0, 0, string.Empty));
        Assert.Equal("0/1/a0/2\tSalt, pepper", MacroWire.Page(store.Macros, store.Folders, 0, 0, ", "));
    }

    [Fact]
    public void ANameIsCutByItsBytesAndNeverThroughACharacter()
    {
        // Sixteen emoji are sixteen characters and sixty-four bytes. A cap in characters would have let this
        // through and lost a label on the wire; a careless cut in bytes would have split a surrogate pair.
        var store = NewStore();
        store.Save([new Macro(string.Concat(Enumerable.Repeat("😀", 16)), "one.exe", null)]);

        var name = store.Macros[0].Name;

        // Four emoji at four bytes each is the budget exactly, and eight chars is four whole surrogate
        // pairs: a cut through one would leave an odd length and a replacement character on the round trip.
        Assert.Equal(MacroStore.MaxNameBytes, Encoding.UTF8.GetByteCount(name));
        Assert.Equal(8, name.Length);
        Assert.DoesNotContain('�', Encoding.UTF8.GetString(Encoding.UTF8.GetBytes(name)));
    }

    [Fact]
    public void AHandEditedFileIsHeldToTheSameRulesAsTheEditor()
    {
        Directory.CreateDirectory(dir);
        File.WriteAllLines(MacrosFile, ["", "no tabs at all", "Way too long a name\tone.exe", "  Spaced  \ttwo.exe\t-x  "]);

        var store = NewStore();

        Assert.Equal(2, store.Macros.Count);
        Assert.Equal(new Macro("Way too long a n", "one.exe", null), store.Macros[0]);
        Assert.Equal(new Macro("Spaced", "two.exe", "-x"), store.Macros[1]);
    }

    [Fact]
    public void ReloadPicksUpAFileChangedUnderneathIt()
    {
        var store = NewStore();
        store.Save([new Macro("First", "one.exe", null)]);

        File.WriteAllLines(MacrosFile, ["Second\ttwo.exe\t"]);
        store.Reload();

        Assert.Equal("Second", store.Names());
    }

    [Fact]
    public void AnIndexOutsideTheListRunsNothing()
    {
        var store = NewStore();
        store.Save([new Macro("Only", "one.exe", null)]);

        Assert.False(store.Run(-1));
        Assert.False(store.Run(1));
        Assert.False(new MacroStore(Path.Combine(dir, "none.txt"), launcher, work => work()).Run(0));
    }

    [Fact]
    public void RunLaunchesTheTargetOfThatSlotAndNothingElse()
    {
        var store = NewStore();
        store.Save([new Macro("One", "one.exe", null), new Macro("Two", "two.exe", "-x")]);

        Assert.True(store.Run(1));
        Assert.True(store.Run(0));

        Assert.Equal(2, launcher.Launched.Count);
        Assert.Equal(("two.exe", "-x"), launcher.Launched[0]);
        Assert.Equal(("one.exe", (string?)null), launcher.Launched[1]);
    }

    [Fact]
    public void AnEmptyOrOutOfRangeSlotLaunchesNothing()
    {
        var store = NewStore();
        store.Save([new Macro("Only", "one.exe", null)]);

        Assert.False(store.Run(-1));
        Assert.False(store.Run(1));
        Assert.False(store.Run(IMacroRunner.MaxMacros));
        Assert.Empty(launcher.Launched);
    }

    [Fact]
    public void ALaunchThatThrowsDoesNotEscape()
    {
        launcher.Fail = true;
        var store = NewStore();
        store.Save([new Macro("Gone", "moved.exe", null)]);

        Assert.True(store.Run(0));
        Assert.Empty(launcher.Launched);
    }

    [Fact]
    public void ASlowLaunchDoesNotBlockTheCaller()
    {
        using var release = new ManualResetEventSlim();
        using var started = new ManualResetEventSlim();
        var blocking = new BlockingLauncher(started, release);
        var store = new MacroStore(MacrosFile, blocking);
        store.Save([new Macro("Slow", "slow.exe", null)]);

        try
        {
            Assert.True(store.Run(0));
            Assert.True(started.Wait(TimeSpan.FromSeconds(10), TestContext.Current.CancellationToken));
        }
        finally
        {
            release.Set();
        }

        Assert.True(blocking.Done.Wait(TimeSpan.FromSeconds(10), TestContext.Current.CancellationToken));
    }

    [Fact]
    public void AFailedSaveReportsWhyAndLeavesTheListAlone()
    {
        var store = NewStore();
        store.Save([new Macro("Kept", "one.exe", null)]);
        var seen = new System.Collections.Concurrent.ConcurrentQueue<string>();
        using var arrived = new CountdownEvent(2);
        using var watch = store.Watch(names =>
        {
            seen.Enqueue(names);
            arrived.Signal();
        });

        // A folder where the file should be fails the write the same way on Windows and on Linux.
        File.Delete(MacrosFile);
        Directory.CreateDirectory(MacrosFile);

        var failure = store.Save([new Macro("Lost", "two.exe", null)]);

        Assert.False(string.IsNullOrEmpty(failure));
        Assert.Equal("Kept", Assert.Single(store.Macros).Name);
        Assert.Equal("Kept", store.Names());
        Assert.False(File.Exists(MacrosFile + ".tmp"), "the failed write left its temporary file behind");

        // A save that works afterwards is the fence: the watcher hears its opening report and this, and a phone
        // told about the failed one would have heard a list that was never on disk.
        Directory.Delete(MacrosFile);
        Assert.Null(store.Save([new Macro("Again", "two.exe", null)]));
        Assert.True(
            arrived.Wait(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken),
            "the watcher was never told");
        Assert.Equal(["Kept", "Again"], seen);
    }

    [Fact]
    public void ASuccessfulSaveReturnsNoFailure()
    {
        Assert.Null(NewStore().Save([new Macro("Fine", "one.exe", null)]));
    }

    [Fact]
    public void AnIconSurvivesARestart()
    {
        var saved = new Macro("Code", "code.exe", "F:\\projects", "F:\\art\\code.png");
        NewStore().Save([saved]);

        Assert.Equal(saved, Assert.Single(NewStore().Macros));
    }

    [Fact]
    public void AMacroWithNoIconWritesTheSameLineItAlwaysDid()
    {
        // The icon is a fourth field, and a list with none on it must still produce the bytes a build from
        // before icons wrote. Otherwise the first run after an update rewrites a file it has nothing to add
        // to, which is the sort of churn that makes an owner wonder what else changed.
        NewStore().Save([new Macro("Files", "explorer.exe", null)]);

        var line = Assert.Single(File.ReadAllLines(MacrosFile));

        Assert.Equal("Files\texplorer.exe\t", line);
        Assert.Equal(3, line.Split('\t').Length);
    }

    [Fact]
    public void AFileWrittenBeforeIconsExistedStillReads()
    {
        Directory.CreateDirectory(dir);
        File.WriteAllLines(MacrosFile, ["Chrome\tchrome.exe\t", "Notes\tnotes.exe"]);

        var store = NewStore();

        Assert.Equal(new Macro("Chrome", "chrome.exe", null), store.Macros[0]);
        Assert.Equal(new Macro("Notes", "notes.exe", null), store.Macros[1]);
        Assert.All(store.Macros, macro => Assert.Null(macro.Icon));
    }

    [Fact]
    public void AnIconPathIsScrubbedLikeEveryOtherField()
    {
        // A tab inside the icon path would split the line into five fields, and the fifth would be silently
        // dropped on the next read — a macro that quietly lost its picture rather than one that failed.
        var store = NewStore();
        store.Save([new Macro("Art", "one.exe", null, "  F:\\a\tb.png  ")]);

        Assert.Equal("F:\\a b.png", store.Macros[0].Icon);
        Assert.Equal(4, Assert.Single(File.ReadAllLines(MacrosFile)).Split('\t').Length);
    }

    [Fact]
    public void AnIconThatIsOnlySpacesIsNoIcon()
    {
        var store = NewStore();
        store.Save([new Macro("Files", "explorer.exe", null, "   ")]);

        Assert.Null(store.Macros[0].Icon);
        Assert.Null(NewStore().Macros[0].Icon);
    }

    [Fact]
    public void AnAppInFrontIsMinimizedAndNeverLaunched()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => OpenState.Front };

        Assert.True(StoreWith(windows).Run(1));

        Assert.Equal(["Minimize Two"], windows.Calls);
        Assert.Empty(launcher.Launched);
    }

    [Fact]
    public void AnAppBehindOthersIsRaisedAndNeverLaunched()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => OpenState.Open };

        Assert.True(StoreWith(windows).Run(0));

        Assert.Equal(["Raise One"], windows.Calls);
        Assert.Empty(launcher.Launched);
    }

    [Fact]
    public void AClosedAppLaunches()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => OpenState.Closed };

        Assert.True(StoreWith(windows).Run(1));

        Assert.Equal(("two.exe", "-x"), Assert.Single(launcher.Launched));
        Assert.Empty(windows.Calls);
    }

    [Fact]
    public void AnUntrackedTargetLaunchesAndIsNotFollowed()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => OpenState.Untracked };

        Assert.True(StoreWith(windows).Run(0));

        Assert.Single(launcher.Launched);
        Assert.Equal(1, windows.Surveys);
    }

    [Fact]
    public void ASurveyThatThrowsLaunches()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => throw new InvalidOperationException("no desktop") };

        Assert.True(StoreWith(windows).Run(0));

        Assert.Single(launcher.Launched);
    }

    [Fact]
    public void ALaptopThatCannotSeeWindowsNeverSurveysAndLaunches()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { Available = false, State = _ => OpenState.Front };

        Assert.True(StoreWith(windows).Run(0));

        Assert.Equal(0, windows.Surveys);
        Assert.Single(launcher.Launched);
    }

    [Fact]
    public void AMinimizeThatDidNotActFallsThroughToALaunch()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => OpenState.Front, Acts = false };

        Assert.True(StoreWith(windows).Run(0));

        Assert.Equal(["Minimize One"], windows.Calls);
        Assert.Single(launcher.Launched);
    }

    [Fact]
    public void ALaunchFromClosedRaisesAWindowThatAppearsBehind()
    {
        var surveys = 0;
        var windows = new MacroOpenWatcherTests.FakeWindows
        {
            State = _ => ++surveys == 1 ? OpenState.Closed : OpenState.Open,
        };

        Assert.True(StoreWith(windows).Run(0));

        Assert.Single(launcher.Launched);
        Assert.Equal(["Raise One"], windows.Calls);
    }

    [Fact]
    public void ALaunchThatThrowsIsNotFollowed()
    {
        launcher.Fail = true;
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => OpenState.Closed };

        Assert.True(StoreWith(windows).Run(0));

        Assert.Equal(1, windows.Surveys);
    }

    [Fact]
    public void CloseActsOnTheMacroInThatSlot()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows();

        Assert.True(StoreWith(windows).Close(1));

        Assert.Equal(["Close Two"], windows.Calls);
        Assert.Empty(launcher.Launched);
    }

    [Fact]
    public void CloseRefusesABadSlotAndALaptopWithoutWindows()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows();
        var store = StoreWith(windows);

        Assert.False(store.Close(-1));
        Assert.False(store.Close(2));
        Assert.False(StoreWith(new MacroOpenWatcherTests.FakeWindows { Available = false }).Close(0));
        Assert.False(NewStore().Close(0));
        Assert.Empty(windows.Calls);
    }

    [Fact]
    public void AWatcherExistsOnlyWhereWindowsCanBeSeen()
    {
        var available = StoreWith(new MacroOpenWatcherTests.FakeWindows());
        var unavailable = StoreWith(new MacroOpenWatcherTests.FakeWindows { Available = false });

        using var watcher = available.CreateWatcher(_ => { });

        Assert.NotNull(watcher);
        Assert.Null(unavailable.CreateWatcher(_ => { }));
        Assert.Null(NewStore().CreateWatcher(_ => { }));
    }

    [Fact]
    public void WindowActionsNeverTouchTheFile()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => OpenState.Front };
        var store = StoreWith(windows);
        var before = File.ReadAllBytes(MacrosFile);

        store.Run(0);
        windows.State = _ => OpenState.Open;
        store.Run(1);
        windows.State = _ => OpenState.Closed;
        store.Run(0);
        store.Close(1);

        Assert.Equal(before, File.ReadAllBytes(MacrosFile));
    }

    [Fact]
    public void AVersionOneFileLoadsAndSavesByteForByteTheSame()
    {
        Directory.CreateDirectory(dir);
        File.WriteAllLines(MacrosFile, ["Mail\thttps://mail.google.com\t", "Code\tcode.exe\tF:\\projects\tcode.png", "Notes\tnotes.txt\t"]);
        var before = File.ReadAllBytes(MacrosFile);

        var store = NewStore();
        Assert.Null(store.Save(store.Macros));

        Assert.Equal(before, File.ReadAllBytes(MacrosFile));
        Assert.Empty(store.Folders);
        Assert.All(store.Macros, macro => Assert.Equal(MacroKind.Open, macro.Kind));
    }

    [Fact]
    public void KindsAndFoldersSurviveARestart()
    {
        var store = NewStore();
        MacroFolder[] folders = [new("Work", false, false), new("Chill", true, true)];
        Macro[] macros =
        [
            new("Save all", "ctrl+shift+s", null, Kind: MacroKind.Shortcut, Folder: "work"),
            new("Sign", "  Kind regards", null, Kind: MacroKind.Text),
            new("Music", "spotify.exe", "--min", "spotify.png", Folder: "Chill"),
            new("Plain", "plain.exe", null),
        ];
        Assert.Null(store.Save(macros, folders));
        var written = File.ReadAllBytes(MacrosFile);

        var again = NewStore();

        Assert.Equal(folders, again.Folders);
        Assert.Equal(
            [
                new Macro("Save all", "Ctrl+Shift+S", null, null, MacroKind.Shortcut, "Work"),
                new Macro("Sign", "  Kind regards", null, null, MacroKind.Text, null),
                new Macro("Music", "spotify.exe", "--min", "spotify.png", MacroKind.Open, "Chill"),
                new Macro("Plain", "plain.exe", null),
            ],
            again.Macros);
        Assert.Null(again.Save(again.Macros, again.Folders));
        Assert.Equal(written, File.ReadAllBytes(MacrosFile));
    }

    [Fact]
    public void TheOneArgumentSaveKeepsTheFolders()
    {
        var store = NewStore();
        store.Save([new Macro("A", "a.exe", null, Folder: "Work")], [new MacroFolder("Work", false, false)]);

        store.Save([.. store.Macros, new Macro("B", "b.exe", null)]);

        Assert.Equal("Work", Assert.Single(store.Folders).Name);
        Assert.Equal("Work", store.Macros[0].Folder);
    }

    [Fact]
    public void TheCapIsFullHoweverManyFoldersThereAre()
    {
        var store = NewStore();
        var folders = Enumerable.Range(0, 12).Select(index => new MacroFolder($"F{index}", false, false)).ToList();
        var macros = Enumerable.Range(0, IMacroRunner.MaxMacros + 5).Select(index => new Macro($"M{index}", $"m{index}.exe", null, Folder: $"F{index % 12}")).ToList();

        store.Save(macros, folders);

        Assert.Equal(IMacroRunner.MaxMacros, store.Macros.Count);
        Assert.Equal(AppAddStatus.Full, store.TryAdd(new Macro("More", "more.exe", null)));
    }

    [Fact]
    public void AddIsFullAtTheCapEvenWithEmptyFolders()
    {
        var store = NewStore();
        var macros = Enumerable.Range(0, IMacroRunner.MaxMacros).Select(index => new Macro($"M{index}", $"m{index}.exe", null)).ToList();
        store.Save(macros, [new MacroFolder("Empty", false, false)]);

        Assert.Equal(AppAddStatus.Full, store.TryAdd(new Macro("More", "more.exe", null)));
    }

    [Fact]
    public void TheThirteenthFolderAndARepeatedNameAreDropped()
    {
        var store = NewStore();
        var folders = Enumerable.Range(1, 13).Select(index => new MacroFolder($"F{index}", false, false)).Prepend(new MacroFolder("f1", true, false)).ToList();

        store.Save([new Macro("A", "a.exe", null, Folder: "F13")], folders);

        Assert.Equal(IMacroRunner.MaxFolders, store.Folders.Count);
        Assert.Equal("f1", store.Folders[0].Name);
        Assert.DoesNotContain(store.Folders, folder => folder.Name == "F13");
        Assert.Null(store.Macros[0].Folder);
    }

    [Fact]
    public void AFolderNameIsHeldToTheNameRulesAndCloseOthersOnlyOnAScene()
    {
        var store = NewStore();

        store.Save([], [new MacroFolder("A/b\tc", false, true), new MacroFolder("   ", true, true), new MacroFolder("Scene", true, true)]);

        Assert.Equal([new MacroFolder("A-b c", false, false), new MacroFolder("Scene", true, true)], store.Folders);
    }

    [Fact]
    public void AShortcutThatDoesNotReadIsDroppedAndOneThatDoesIsStoredCanonical()
    {
        var store = NewStore();

        store.Save([new Macro("Bad", "Ctrl+Foo", null, Kind: MacroKind.Shortcut), new Macro("Good", " cmd + q ", "ignored", Kind: MacroKind.Shortcut)]);

        var kept = Assert.Single(store.Macros);
        Assert.Equal("Win+Q", kept.Target);
        Assert.Null(kept.Arguments);
        Assert.Equal(0, MacroStore.WithoutTarget([new Macro("Bad", "Ctrl+Foo", null, Kind: MacroKind.Shortcut)]));
    }

    [Fact]
    public void TextKeepsItsSpacesLosesControlCharactersAndIsCut()
    {
        var store = NewStore();
        var longText = new string('x', 999) + "\U0001F600";

        store.Save(
        [
            new Macro("Spaces", "  two\tlines\n ", null, Kind: MacroKind.Text),
            new Macro("Empty", string.Empty, null, Kind: MacroKind.Text),
            new Macro("Long", longText, null, Kind: MacroKind.Text),
        ]);

        Assert.Equal(2, store.Macros.Count);
        Assert.Equal("  two lines  ", store.Macros[0].Target);
        Assert.Equal(new string('x', 999), store.Macros[1].Target);
        Assert.Equal("  two lines  ", NewStore().Macros[0].Target);
    }

    [Fact]
    public void ALineOfAnUnknownKindIsDroppedRatherThanOpened()
    {
        Directory.CreateDirectory(dir);
        File.WriteAllLines(MacrosFile, ["Odd\trm -rf\t\t\tscript\t", "Ok\tok.exe\t"]);

        Assert.Equal("Ok", Assert.Single(NewStore().Macros).Name);
    }

    [Fact]
    public void AHandEditedMacroInAMissingFolderHasNone()
    {
        Directory.CreateDirectory(dir);
        File.WriteAllLines(MacrosFile, ["Work\t\t\t\tfolder", "A\ta.exe\t\t\topen\tWork", "B\tb.exe\t\t\topen\tGone"]);

        var store = NewStore();

        Assert.Equal("Work", store.Macros[0].Folder);
        Assert.Null(store.Macros[1].Folder);
    }

    [Fact]
    public void AShortcutMacroPressesItsChordAndATextMacroTypesItsText()
    {
        var store = NewStore();
        var input = new FakeInput();
        store.Input = input;
        var secret = "s3cret-" + Guid.NewGuid().ToString("N");
        store.Save([new Macro("Save", "Ctrl+S", null, Kind: MacroKind.Shortcut), new Macro("Pass", secret, null, Kind: MacroKind.Text)]);

        Assert.True(store.Run(0));
        Assert.True(store.Run(1));

        Assert.Equal(CtrlS, Assert.Single(input.Chords));
        Assert.Equal(secret, Assert.Single(input.Typed));
        Assert.Empty(launcher.Launched);
        Assert.DoesNotContain(secret, File.Exists(Log.FilePath) ? File.ReadAllText(Log.FilePath) : string.Empty, StringComparison.Ordinal);
    }

    [Fact]
    public void AKeyMacroWithNoKeyboardRunsNothingAndSaysSo()
    {
        var store = NewStore();
        store.Save([new Macro("Save", "Ctrl+S", null, Kind: MacroKind.Shortcut)]);

        Assert.False(store.Run(0));
        Assert.False(store.Close(0));
    }

    [Fact]
    public void ACommandMacroRunsItsLineWithNoKeyboardAndNeverLogsIt()
    {
        var store = NewStore();
        var secret = "--token=" + Guid.NewGuid().ToString("N");
        Assert.Null(store.Save(
            [new Macro("Shell", "  pwsh " + secret + "\t", "ignored", "icon.png", MacroKind.Command, null), new Macro("Blank", " \t", null, Kind: MacroKind.Command)]));

        Assert.Equal(new Macro("Shell", "pwsh " + secret, null, "icon.png", MacroKind.Command, null), Assert.Single(store.Macros));
        Assert.True(store.Run(0));

        Assert.Equal("pwsh " + secret, Assert.Single(launcher.Ran));
        Assert.Empty(launcher.Launched);
        Assert.DoesNotContain(secret, File.Exists(Log.FilePath) ? File.ReadAllText(Log.FilePath) : string.Empty, StringComparison.Ordinal);
        Assert.Equal(store.Macros, NewStore().Macros);
    }

    [Fact]
    public void ACommandThatCannotRunDoesNotEscape()
    {
        launcher.Fail = true;
        var store = NewStore();
        store.Save([new Macro("Shell", "nope", null, Kind: MacroKind.Command)]);

        Assert.True(store.Run(0));
    }

    [Fact]
    public void AKeyboardThatThrowsDoesNotEscape()
    {
        var store = NewStore();
        store.Input = new FakeInput { Fail = true };
        store.Save([new Macro("Pass", "hello", null, Kind: MacroKind.Text)]);

        Assert.True(store.Run(0));
    }

    [Fact]
    public void ASceneLaunchesItsMacrosInOrderWithAGapBetweenEach()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows
        {
            State = macro => macro.Name switch
            {
                "Open" => OpenState.Open,
                "Front" => OpenState.Front,
                _ => OpenState.Untracked,
            },
        };
        List<TimeSpan> waits = [];
        var store = new MacroStore(MacrosFile, launcher, work => work(), windows, wait =>
        {
            waits.Add(wait);
            return Task.CompletedTask;
        });
        store.Save(
            [
                new Macro("First", "first.exe", null, Folder: "Chill"),
                new Macro("Other", "other.exe", null),
                new Macro("Open", "open.exe", null, Folder: "Chill"),
                new Macro("Front", "front.exe", null, Folder: "Chill"),
                new Macro("Last", "last.exe", null, Folder: "Chill"),
            ],
            [new MacroFolder("Work", false, false), new MacroFolder("Chill", true, false)]);

        Assert.True(store.LaunchScene(2));

        Assert.Equal(["first.exe", "last.exe"], launcher.Launched.Select(launched => launched.Target));
        Assert.Equal(["Raise Open"], windows.Calls);
        Assert.Equal(3, waits.Count(wait => wait == TimeSpan.FromMilliseconds(MacroStore.SceneGapMs)));
    }

    [Fact]
    public void ASceneWithCloseOthersClosesOnlyTheOtherScenesOpenApps()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows
        {
            State = macro => macro.Name == "Shut" ? OpenState.Closed : OpenState.Open,
        };
        var store = new MacroStore(MacrosFile, launcher, work => work(), windows, _ => Task.CompletedTask);
        store.Save(
            [
                new Macro("Game", "game.exe", null, Folder: "Play"),
                new Macro("Shut", "shut.exe", null, Folder: "Play"),
                new Macro("Docs", "docs.exe", null, Folder: "Plain"),
                new Macro("Loose", "loose.exe", null),
                new Macro("Mail", "mail.exe", null, Folder: "Work"),
            ],
            [new MacroFolder("Play", true, false), new MacroFolder("Plain", false, false), new MacroFolder("Work", true, true)]);

        Assert.True(store.LaunchScene(3));

        Assert.Equal(["Close Game", "Raise Mail"], windows.Calls);
    }

    [Fact]
    public void ASceneWithCloseOthersKeepsAnAppItOpensToo()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => OpenState.Open };
        var store = new MacroStore(MacrosFile, launcher, work => work(), windows, _ => Task.CompletedTask);
        store.Save(
            [
                new Macro("Browser", "browser.exe", null, Folder: "Play"),
                new Macro("Game", "game.exe", null, Folder: "Play"),
                new Macro("Browser", "BROWSER.exe", null, Folder: "Work"),
            ],
            [new MacroFolder("Play", true, false), new MacroFolder("Work", true, true)]);

        Assert.True(store.LaunchScene(2));

        Assert.Equal(["Close Game", "Raise Browser"], windows.Calls);
    }

    [Fact]
    public void ASceneWithoutCloseOthersClosesNothing()
    {
        var windows = new MacroOpenWatcherTests.FakeWindows { State = _ => OpenState.Open };
        var store = new MacroStore(MacrosFile, launcher, work => work(), windows, _ => Task.CompletedTask);
        store.Save(
            [new Macro("Game", "game.exe", null, Folder: "Play"), new Macro("Mail", "mail.exe", null, Folder: "Work")],
            [new MacroFolder("Play", true, false), new MacroFolder("Work", true, false)]);

        Assert.True(store.LaunchScene(2));

        Assert.Equal(["Raise Mail"], windows.Calls);
    }

    [Fact]
    public void AFolderThatIsNotASceneOrNotThereLaunchesNothing()
    {
        var store = NewStore();
        store.Save([new Macro("A", "a.exe", null, Folder: "Work")], [new MacroFolder("Work", false, false)]);

        Assert.False(store.LaunchScene(1));
        Assert.False(store.LaunchScene(0));
        Assert.False(store.LaunchScene(2));
        Assert.Empty(launcher.Launched);
    }

    [Fact]
    public void ASecondSceneIsRefusedWhileOneLaunches()
    {
        var gap = new TaskCompletionSource();
        var store = new MacroStore(MacrosFile, launcher, work => work(), null, _ => gap.Task);
        store.Save(
            [new Macro("A", "a.exe", null, Folder: "S"), new Macro("B", "b.exe", null, Folder: "S")],
            [new MacroFolder("S", true, false)]);

        Assert.True(store.LaunchScene(1));
        Assert.False(store.LaunchScene(1));

        gap.SetResult();
        Assert.True(SpinWait.SpinUntil(() => store.LaunchScene(1), TimeSpan.FromSeconds(5)));
        Assert.Equal(["a.exe", "b.exe", "a.exe", "b.exe"], launcher.Launched.Select(launched => launched.Target));
    }

    private sealed class FakeInput : IMacroInput
    {
        public List<ushort[]> Chords { get; } = [];

        public List<string> Typed { get; } = [];

        public bool Fail { get; init; }

        public void Chord(IReadOnlyList<ushort> chord)
        {
            Chords.Add([.. chord]);
        }

        public void Type(string text)
        {
            if (Fail)
            {
                throw new InvalidOperationException("no keyboard");
            }

            Typed.Add(text);
        }
    }

    private sealed class RecordingLauncher : IMacroLauncher
    {
        public List<(string Target, string? Arguments)> Launched { get; } = [];

        public bool Fail { get; set; }

        public void Launch(string target, string? arguments)
        {
            if (Fail)
            {
                throw new InvalidOperationException("no such target");
            }

            Launched.Add((target, arguments));
        }

        public List<string> Ran { get; } = [];

        public void Run(string commandLine)
        {
            if (Fail)
            {
                throw new InvalidOperationException("no such command");
            }

            Ran.Add(commandLine);
        }
    }

    private sealed class BlockingLauncher(ManualResetEventSlim started, ManualResetEventSlim release) : IMacroLauncher
    {
        public ManualResetEventSlim Done { get; } = new();

        public void Launch(string target, string? arguments)
        {
            started.Set();
            release.Wait();
            Done.Set();
        }

        public void Run(string commandLine) => Launch(commandLine, null);
    }

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }
}
