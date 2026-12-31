using System.Globalization;
using Edgepad.Dashboard;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

public sealed class CodexWatcherTests : IDisposable
{
    private static readonly string Fixture = RolloutText.Fixture();

    private readonly DirectoryInfo temp = Directory.CreateTempSubdirectory("edgepad-codex");
    private readonly List<string> opened = [];
    private readonly List<Action> timers = [];
    private DateTimeOffset now = new(new DateTime(2026, 11, 19, 12, 0, 0, DateTimeKind.Local));
    private bool on = true;
    private bool linked = true;
    private int timersStopped;

    public CodexWatcherTests()
    {
        Directory.CreateDirectory(Root);
        Store = new UsageStore(Path.Combine(temp.FullName, UsageStore.FileName), now);
        Sessions = new SessionBoard(() => now);
        Limits = new LimitsBoard(Store);
        Spend = new SpendBoard(Store);
        Watcher = NewWatcher();
    }

    private string Root => Path.Combine(temp.FullName, "codex");

    private string CachePath => Path.Combine(temp.FullName, CodexWatcher.CacheName);

    private UsageStore Store { get; }

    private SessionBoard Sessions { get; }

    private LimitsBoard Limits { get; }

    private SpendBoard Spend { get; }

    private CodexWatcher Watcher { get; }

    public void Dispose()
    {
        Watcher.Dispose();
        temp.Delete(recursive: true);
    }

    private CodexWatcher NewWatcher() =>
        new(
            () => on,
            () => linked,
            Sessions,
            Limits,
            Spend,
            () => now,
            Root,
            CachePath,
            path =>
            {
                lock (opened)
                {
                    opened.Add(path);
                }

                return new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete);
            },
            (action, _) =>
            {
                timers.Add(action);
                return new Stopper(() => timersStopped++);
            });

    private string Rollout(DateTimeOffset day, string name, string content, TimeSpan? age = null)
    {
        var local = day.ToLocalTime();
        var dir = Path.Combine(
            Root,
            "sessions",
            local.Year.ToString("D4", CultureInfo.InvariantCulture),
            local.Month.ToString("D2", CultureInfo.InvariantCulture),
            local.Day.ToString("D2", CultureInfo.InvariantCulture));
        Directory.CreateDirectory(dir);
        var path = Path.Combine(dir, name);
        File.WriteAllText(path, content);
        File.SetLastWriteTimeUtc(path, now.UtcDateTime - (age ?? TimeSpan.FromMinutes(1)));
        return path;
    }

    private string Today(string name, string content, TimeSpan? age = null) => Rollout(now, name, content, age);

    [Fact]
    public void NoTimerExistsUntilTheIntegrationIsOnAndAPhoneIsLinked()
    {
        on = false;
        linked = false;
        Watcher.Evaluate();
        on = true;
        Watcher.Evaluate();
        Assert.False(Watcher.Running);
        Assert.Empty(timers);

        linked = true;
        Watcher.Evaluate();
        Assert.True(Watcher.Running);
        Assert.Single(timers);

        Watcher.Evaluate();
        Assert.Single(timers);

        linked = false;
        Watcher.Evaluate();
        Assert.False(Watcher.Running);
        Assert.Equal(1, timersStopped);
    }

    [Fact]
    public void PollingDoesNothingWhenOffOrUnlinked()
    {
        Today("rollout-a.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started));
        Watcher.SetWatch(CodexWatcher.AiBit);

        on = false;
        Watcher.Poll();
        on = true;
        linked = false;
        Watcher.Poll();

        Assert.Empty(opened);
        Assert.Empty(Sessions.Snapshot());
        Assert.Empty(Limits.Snapshot());
    }

    [Fact]
    public void AWorkingRolloutShowsAsABusySessionThenIdle()
    {
        var path = Today("rollout-2026-11-19T11-00-00-aaa.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started));

        Watcher.Poll();

        var session = Assert.Single(Sessions.Snapshot());
        Assert.Equal((AgentToken.Codex, SessionStateToken.Busy, "demo"), (session.Agent, session.State, session.Title));

        File.AppendAllText(path, RolloutText.Complete + "\n");
        File.SetLastWriteTimeUtc(path, now.UtcDateTime);
        Watcher.Poll();

        Assert.Equal(SessionStateToken.Idle, Assert.Single(Sessions.Snapshot()).State);
    }

    [Fact]
    public void ATailWithNoTaskMarkerIsNeverIdleByDefault()
    {
        var noMarker = RolloutText.Join(RolloutText.Meta, RolloutText.Count("null", 1, 0, 1));
        Today("rollout-old.jsonl", noMarker, TimeSpan.FromMinutes(5));
        Watcher.Poll();
        Assert.Empty(Sessions.Snapshot());

        Today("rollout-new.jsonl", noMarker, TimeSpan.FromSeconds(10));
        Watcher.Poll();
        Assert.Equal(SessionStateToken.Busy, Assert.Single(Sessions.Snapshot()).State);
    }

    [Fact]
    public void ATrackedStateIsKeptWhenTheMarkersLeaveTheTail()
    {
        var path = Today("rollout-a.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started));
        Watcher.Poll();

        File.WriteAllText(path, RolloutText.Join(RolloutText.Meta, RolloutText.Count("null", 1, 0, 1), RolloutText.Count("null", 2, 0, 2)));
        File.SetLastWriteTimeUtc(path, now.UtcDateTime - TimeSpan.FromMinutes(2));
        Watcher.Poll();

        Assert.Equal(SessionStateToken.Busy, Assert.Single(Sessions.Snapshot()).State);
    }

    [Fact]
    public void LimitsAreMeasuredWhenTheRolloutWasWritten()
    {
        Today("rollout-a.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Count(RolloutText.Limits("codex", "40", 300, 1))), TimeSpan.FromMinutes(7));
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();

        Assert.Equal((now - TimeSpan.FromMinutes(7)).ToUnixTimeSeconds() / 60, Assert.Single(Limits.Snapshot()).MeasuredAtMin);
    }

    [Fact]
    public void AnUnchangedFileIsNotReadAgain()
    {
        Today("rollout-a.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started));
        Watcher.Poll();
        var reads = opened.Count;

        Watcher.Poll();
        Watcher.Poll();

        Assert.Equal(reads, opened.Count);
    }

    [Fact]
    public void ABusyFileUntouchedForTenMinutesIsIdle()
    {
        Today("rollout-a.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started));
        Watcher.Poll();
        Assert.Equal(SessionStateToken.Busy, Assert.Single(Sessions.Snapshot()).State);

        now += CodexWatcher.Fresh + TimeSpan.FromMinutes(1);
        Watcher.Poll();

        Assert.Equal(SessionStateToken.Idle, Assert.Single(Sessions.Snapshot()).State);
    }

    [Fact]
    public void AFileFiveMinutesOldIsBusyAndFiveHoursOldIsIdle()
    {
        Today("rollout-a.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started), TimeSpan.FromMinutes(5));
        Today("rollout-b.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started), TimeSpan.FromHours(5));

        Watcher.Poll();

        var states = Sessions.Snapshot().Select(s => s.State).Order().ToList();
        Assert.Equal([SessionStateToken.Busy, SessionStateToken.Idle], states);
    }

    [Fact]
    public void AFileOlderThanSixHoursNeverStartsASession()
    {
        Today("rollout-a.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started), TimeSpan.FromHours(7));

        Watcher.Poll();

        Assert.Empty(Sessions.Snapshot());
        Assert.Empty(opened);
    }

    [Fact]
    public void AtMostEightFilesAreLookedAt()
    {
        for (var i = 0; i < 11; i++)
        {
            Today($"rollout-{i}.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started), TimeSpan.FromMinutes(1 + i));
        }

        Watcher.Poll();

        Assert.Equal(8, Sessions.Snapshot().Count);
        Assert.Equal(8, opened.Count);
    }

    [Fact]
    public void YesterdaysFolderIsLookedAtToo()
    {
        Rollout(now - TimeSpan.FromDays(1), "rollout-y.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Started));

        Watcher.Poll();

        Assert.Single(Sessions.Snapshot());
    }

    [Fact]
    public void ImportFilesAreIgnoredForStateLimitsAndSpend()
    {
        Today("rollout-2026-08-10T00-00-00-external-import-turn-3.jsonl", Fixture + RolloutText.Started + "\n");
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();

        Assert.Empty(Sessions.Snapshot());
        Assert.Empty(Limits.Snapshot());
        Assert.Empty(Spend.Snapshot());
        Assert.Empty(opened);
    }

    [Fact]
    public void LimitsAreReadOnlyWhileThePhoneDrawsThem()
    {
        Today("rollout-a.jsonl", Fixture);

        Watcher.Poll();
        Assert.Empty(Limits.Snapshot());
        Assert.Empty(Spend.Snapshot());

        Watcher.SetWatch(CodexWatcher.AiBit);
        Watcher.Poll();

        var limit = Assert.Single(Limits.Snapshot());
        Assert.Equal((AgentToken.Codex, "43200", 12d, 1787897318L / 60), (limit.Agent, limit.Window, limit.Pct, limit.ResetAtMin));
    }

    [Fact]
    public void TheFirstRecentFileWithALimitProvidesIt()
    {
        Today("rollout-2026-11-19T11-30-00-new.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Count("null")));
        Today("rollout-2026-11-19T10-00-00-old.jsonl", RolloutText.Join(RolloutText.Meta, RolloutText.Count(RolloutText.Limits("codex", "33", 10080, 1787897318))), TimeSpan.FromHours(2));
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();

        var limit = Assert.Single(Limits.Snapshot());
        Assert.Equal(("10080", 33d), (limit.Window, limit.Pct));
    }

    [Fact]
    public void UsageIsRefreshedAgainOnlyEveryTwelfthPollOrWhenTheBitIsGained()
    {
        Today("rollout-a.jsonl", Fixture);
        Watcher.SetWatch(CodexWatcher.AiBit);
        Watcher.Poll();
        var first = Assert.Single(Spend.Snapshot()).MeasuredAtMin;

        now += TimeSpan.FromMinutes(5);
        Watcher.Poll();
        Assert.Equal(first, Assert.Single(Spend.Snapshot()).MeasuredAtMin);

        for (var i = 0; i < 12; i++)
        {
            Watcher.Poll();
        }

        Assert.NotEqual(first, Assert.Single(Spend.Snapshot()).MeasuredAtMin);
    }

    [Fact]
    public void APhoneThatStopsWatchingDoesNotStopTheNumbersForAnother()
    {
        Today("rollout-a.jsonl", Fixture);
        var first = new object();
        var second = new object();
        Watcher.SetWatch(CodexWatcher.AiBit, first);
        Watcher.SetWatch(0, second);

        Watcher.Poll();

        Assert.Single(Spend.Snapshot());
    }

    [Fact]
    public void TodayCountsWhatAnEarlierSessionUsedSinceMidnight()
    {
        string At(DateTimeOffset at, long input) => RolloutText.Count("null", input).Replace(
            "\"timestamp\":\"x\"", $"\"timestamp\":\"{at.UtcDateTime.ToString("o", CultureInfo.InvariantCulture)}\"", StringComparison.Ordinal);
        var yesterday = now - TimeSpan.FromDays(1);
        Rollout(yesterday, "rollout-long.jsonl", RolloutText.Join(RolloutText.Meta, At(yesterday, 100), At(now, 250)));
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();

        var spend = Assert.Single(Spend.Snapshot());
        Assert.Equal((150L, 250L), (spend.TokToday, spend.TokWeek));
    }

    [Fact]
    public void TheWeekCountsAllThatASessionBegunBeforeItUsedInIt()
    {
        string At(TimeSpan ago, long input) => RolloutText.Count("null", input).Replace(
            "\"timestamp\":\"x\"", $"\"timestamp\":\"{(now - ago).UtcDateTime.ToString("o", CultureInfo.InvariantCulture)}\"", StringComparison.Ordinal);
        var begun = TimeSpan.FromDays(9);
        var used = TimeSpan.FromDays(3);
        Rollout(now - begun, "rollout-going.jsonl", RolloutText.Join(RolloutText.Meta, At(begun, 100), At(used, 160), At(TimeSpan.Zero, 250)));
        Rollout(now - begun, "rollout-rested.jsonl", RolloutText.Join(RolloutText.Meta, At(begun, 100), At(used, 160)), used);
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();

        // Going: 150 in the week, 90 of them today. Rested: 60 in the week, none today.
        var spend = Assert.Single(Spend.Snapshot());
        Assert.Equal((90L, 210L, 410L), (spend.TokToday, spend.TokWeek, spend.TokMonth));
    }

    [Fact]
    public void ASessionBegunBeforeTheMonthCountsWhatItUsedInIt()
    {
        var early = RolloutText.Count("null", 1000).Replace("\"timestamp\":\"x\"", "\"timestamp\":\"2000-01-01T00:00:00.000Z\"", StringComparison.Ordinal);
        var late = RolloutText.Count("null", 1500).Replace("\"timestamp\":\"x\"", "\"timestamp\":\"9999-01-01T00:00:00.000Z\"", StringComparison.Ordinal);
        Rollout(now - TimeSpan.FromDays(31), "rollout-old.jsonl", RolloutText.Join(RolloutText.Context("gpt-5.2-codex"), early, late), TimeSpan.FromSeconds(1));
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();

        var spend = Assert.Single(Spend.Snapshot());
        Assert.Equal((500L, 500L, 500L), (spend.TokToday, spend.TokWeek, spend.TokMonth));
    }

    [Fact]
    public void SpendBucketsFilesByTheirFolderDate()
    {
        Today("rollout-today.jsonl", Fixture, TimeSpan.FromHours(3));
        Rollout(now - TimeSpan.FromDays(1), "rollout-yesterday.jsonl", Fixture, TimeSpan.FromHours(3));
        Rollout(new DateTimeOffset(new DateTime(2026, 11, 1, 12, 0, 0, DateTimeKind.Local)), "rollout-first.jsonl", Fixture, TimeSpan.FromHours(3));
        Rollout(new DateTimeOffset(new DateTime(2026, 10, 21, 12, 0, 0, DateTimeKind.Local)), "rollout-thirtieth.jsonl", Fixture, TimeSpan.FromHours(3));
        Rollout(new DateTimeOffset(new DateTime(2026, 10, 20, 12, 0, 0, DateTimeKind.Local)), "rollout-older.jsonl", Fixture, TimeSpan.FromHours(3));
        Rollout(new DateTimeOffset(new DateTime(2026, 3, 2, 12, 0, 0, DateTimeKind.Local)), "rollout-march.jsonl", Fixture, TimeSpan.FromHours(3));
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();

        // Today, the last 7 days (13 November on) and the last 30 (21 October on).
        var spend = Assert.Single(Spend.Snapshot());
        Assert.Equal(AgentToken.Codex, spend.Agent);
        Assert.Equal((47898L, 3L), (spend.TokToday, spend.CentsToday));
        Assert.Equal((2 * 47898L, 6L), (spend.TokWeek, spend.CentsWeek));
        Assert.Equal((4 * 47898L, 12L), (spend.TokMonth, spend.CentsMonth));
        Assert.False(Watcher.HasUnpriced);
    }

    [Fact]
    public void AModelWithNoPriceCountsTokensNotCentsAndIsReported()
    {
        Today("rollout-a.jsonl", RolloutText.Join(RolloutText.Context("gpt-5.2-codex"), RolloutText.Count("null", 1000, 200, 100)), TimeSpan.FromHours(3));
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();

        var spend = Assert.Single(Spend.Snapshot());
        Assert.Equal((900L, 0L), (spend.TokToday, spend.CentsToday));
        Assert.True(Watcher.HasUnpriced);
        Assert.True(spend.Unpriced);
    }

    [Fact]
    public void SpendIsCachedPerFileBySizeAndModificationTime()
    {
        var path = Today("rollout-a.jsonl", Fixture, TimeSpan.FromHours(3));
        Watcher.SetWatch(CodexWatcher.AiBit);
        Watcher.Poll();
        Assert.NotEmpty(opened);

        opened.Clear();
        Watcher.SetWatch(0);
        Watcher.SetWatch(CodexWatcher.AiBit);
        Watcher.Poll();
        Assert.Empty(opened);

        File.AppendAllText(path, RolloutText.Count("null", 600000, 461056, 8000) + "\n");
        File.SetLastWriteTimeUtc(path, now.UtcDateTime - TimeSpan.FromHours(2));
        Watcher.SetWatch(0);
        Watcher.SetWatch(CodexWatcher.AiBit);
        Watcher.Poll();

        Assert.NotEmpty(opened);
        Assert.All(opened, p => Assert.Equal(path, p));
        Assert.Equal(600000 - 461056 + 8000, Assert.Single(Spend.Snapshot()).TokToday);
    }

    [Fact]
    public void TheCacheSurvivesARestart()
    {
        var path = Today("rollout-a.jsonl", Fixture, TimeSpan.FromHours(3));
        Watcher.SetWatch(CodexWatcher.AiBit);
        Watcher.Poll();
        Assert.True(File.Exists(CachePath));

        // Same size and time, different content: only the cache can still say 47898.
        var stamp = File.GetLastWriteTimeUtc(path);
        File.WriteAllBytes(path, new byte[new FileInfo(path).Length]);
        File.SetLastWriteTimeUtc(path, stamp);
        var again = NewWatcher();
        again.SetWatch(CodexWatcher.AiBit);
        again.Poll();

        Assert.Equal(47898, Assert.Single(Spend.Snapshot()).TokToday);
    }

    [Fact]
    public void ADamagedCacheIsRebuilt()
    {
        File.WriteAllText(CachePath, "{{{ not json");
        Today("rollout-a.jsonl", Fixture, TimeSpan.FromHours(3));

        var again = NewWatcher();
        again.SetWatch(CodexWatcher.AiBit);
        again.Poll();

        Assert.Equal(47898, Assert.Single(Spend.Snapshot()).TokToday);
    }

    [Fact]
    public void OnlyRolloutFilesUnderSessionsAreEverOpened()
    {
        File.WriteAllText(Path.Combine(Root, "auth.json"), "{\"token\":\"secret\"}");
        File.WriteAllText(Path.Combine(Root, "config.toml"), "x = 1");
        File.WriteAllText(Path.Combine(Root, "state_5.sqlite"), "x");
        Directory.CreateDirectory(Path.Combine(Root, "sessions"));
        File.WriteAllText(Path.Combine(Root, "sessions", "auth.json"), "x");
        Today("rollout-a.jsonl", Fixture);
        Today("notes.jsonl", Fixture);
        Today("rollout-b.txt", Fixture);
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();
        Watcher.SetWatch(0);
        Watcher.SetWatch(CodexWatcher.AiBit);
        Watcher.Poll();

        Assert.NotEmpty(opened);
        var sessions = Path.Combine(Root, "sessions") + Path.DirectorySeparatorChar;
        Assert.All(opened, path =>
        {
            Assert.StartsWith(sessions, path, StringComparison.Ordinal);
            Assert.StartsWith("rollout-", Path.GetFileName(path), StringComparison.Ordinal);
            Assert.EndsWith(".jsonl", path, StringComparison.Ordinal);
        });
        Assert.DoesNotContain(opened, p => p.Contains("auth.json", StringComparison.Ordinal));
    }

    [Fact]
    public void AMissingCodexFolderIsQuietlyNothing()
    {
        Directory.Delete(Root, recursive: true);
        Watcher.SetWatch(CodexWatcher.AiBit);

        Watcher.Poll();

        Assert.Empty(Sessions.Snapshot());
        Assert.Empty(Limits.Snapshot());
        Assert.Empty(Spend.Snapshot());
    }

    [Fact]
    public void TheDefaultRootIsCodexHomeOrDotCodex()
    {
        var root = CodexWatcher.DefaultRoot();

        Assert.False(string.IsNullOrEmpty(root));
        Assert.True(Environment.GetEnvironmentVariable("CODEX_HOME") is { Length: > 0 } home ? root == home : root.EndsWith(".codex", StringComparison.Ordinal));
    }

    private sealed class Stopper(Action stopped) : IDisposable
    {
        public void Dispose() => stopped();
    }
}
