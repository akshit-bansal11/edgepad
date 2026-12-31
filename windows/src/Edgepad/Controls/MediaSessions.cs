using System.ComponentModel;
using System.Diagnostics;
using System.Globalization;
using System.Runtime.InteropServices;
using Edgepad.Dispatch;
using Edgepad.Macros;
using Edgepad.Media;
using NAudio.CoreAudioApi;
using NAudio.CoreAudioApi.Interfaces;
using Windows.Media.Control;
using Windows.Storage.Streams;

namespace Edgepad.Controls;

/// <summary>A snapshot of what the laptop is playing, as the phone's media corner shows it.</summary>
internal sealed record MediaState(
    string NowPlaying,
    string App,
    bool Playing,
    int PositionPercent,
    int PositionSeconds,
    int DurationSeconds,
    string NowPlayingFull = "",
    string Aumid = "",
    IRandomAccessStreamReference? Thumbnail = null);

/// <summary>Play/pause, next and previous, as the phone's media buttons send them.</summary>
internal enum MediaCommand
{
    PlayPause,
    Next,
    Previous,
}

/// <summary>
/// What Windows knows about media: every session of the system media transport controls (each player with a
/// taskbar-thumbnail play button reports one), plus VLC 3, which reports none and is read from its window. Which player
/// the card shows, and so where every control goes, is <see cref="MediaPick"/>'s rule. Nothing here touches WinRT until
/// <see cref="StartAsync"/>.
/// </summary>
internal sealed partial class MediaSessions : IDisposable
{
    private const int TickMs = 1000;

    /// <summary>The shortest gap between two looks at VLC or at the windows in front, however many publishes come.</summary>
    private const int LookMs = 900;

    /// <summary>How often VLC is looked for while it was not seen at the last look.</summary>
    private const int IdleLookMs = 5000;

    /// <summary>How many looks in a row must agree before VLC's playing state changes.</summary>
    private const int VlcAgree = 2;

    /// <summary>
    /// How long after a play/pause sent to VLC from the phone the first changed look is taken at once. Waiting for a
    /// second look put the phone's icon 1 to 2 s behind (one tick to see it, one more to agree).
    /// </summary>
    private const long VlcToggleTrustMs = 2500;

    private const long NotToggled = long.MinValue / 2;

    /// <summary>VLC's id for <see cref="MediaPick"/>; it holds a space, so no app user model id can equal it.</summary>
    private const string VlcId = "vlc window";

    private const ushort VkSpace = 0x20;
    private const ushort VkN = 0x4E;
    private const ushort VkP = 0x50;

    private readonly Lock gate = new();
    private readonly List<Action<MediaState>> watchers = [];

    /// <summary>
    /// One publish at a time, each taking its snapshot only once it holds this. Fire-and-forget publishes used
    /// to overlap, and a slow snapshot finishing after a newer one sent the phone a state that had already
    /// passed; in turn, the reports now go out in the order their snapshots were taken.
    /// </summary>
    private readonly SemaphoreSlim publishing = new(1, 1);

    // Held across one whole swap of the watched sessions, so two SessionsChanged events racing cannot leave one
    // subscribed twice or a current one unsubscribed.
    private readonly Lock swap = new();

    // Read and written only inside SnapshotAsync and PublishAsync, which run one at a time under publishing.
    private readonly MediaPick pick = new();
    private readonly Dictionary<GlobalSystemMediaTransportControlsSession, string> sessionIds = new(ReferenceEqualityComparer.Instance);
    private int sessionCounter;
    private readonly BrowserTitle.Cache browserService = new();
    private MediaState? lastSent;
    private (MediaState State, bool Open, nint Window) vlcLook = (Nothing, false, 0);
    private HashSet<string> frontLook = [];
    private long vlcLookedAt = -IdleLookMs;
    private long frontLookedAt = -LookMs;
    private int vlcPid;
    private bool vlcAudible;
    private bool vlcReading;
    private int vlcSame;
    private MMDeviceEnumerator? devices;

    // Written on the session thread by Send, read under publishing; Interlocked on both sides.
    private long vlcToggledAt = NotToggled;

    // What the card shows, for the controls, which run on the session thread: the chosen session, or VLC's window.
    private volatile GlobalSystemMediaTransportControlsSession? shownSession;
    private volatile bool vlcShown;
    private nint vlcWindow;

    private GlobalSystemMediaTransportControlsSessionManager? manager;
    private volatile GlobalSystemMediaTransportControlsSession[] sessions = [];
    private System.Threading.Timer? ticker;

    public static MediaState Nothing { get; } = new("", "", false, 0, 0, 0);

    // The shown player's place among the open ones, as of the last snapshot; for the phone's dots.
    private volatile int playerIndex;
    private volatile int playerCount;

    /// <summary>0-based place of the shown player among the open ones (first seen first) and how many are open.</summary>
    public (int Index, int Count) Players => (playerIndex, playerCount);

    /// <summary>
    /// Pins the next (+1) or previous (-1) open player, wrapping, then reports the new card to every watcher at once.
    /// Nothing happens with fewer than two players open.
    /// </summary>
    public async Task SwitchAsync(int delta)
    {
        await publishing.WaitAsync();
        bool moved;
        try
        {
            moved = pick.Switch(delta, Environment.TickCount64);
        }
        finally
        {
            publishing.Release();
        }

        if (moved)
        {
            await PublishAsync(onlyIfPlaying: false);
        }
    }

    /// <summary>True while the card shows a player, whether or not a command to it succeeds.</summary>
    public bool HasPlayer => vlcShown || shownSession is not null;

    public async Task StartAsync()
    {
        var found = await GlobalSystemMediaTransportControlsSessionManager.RequestAsync();
        manager = found;
        found.SessionsChanged += OnSessionsChanged;
        Attach(found.GetSessions());
        // Players report their position only now and then; while playing, the phone's scrub dial is
        // kept moving by extrapolating from the last report once a second.
        ticker = new System.Threading.Timer(_ => _ = PublishAsync(onlyIfPlaying: true), null, TickMs, TickMs);
    }

    /// <summary>Reports every change until the handle is disposed, starting with the current state.</summary>
    public IDisposable Watch(Action<MediaState> onChange)
    {
        lock (gate)
        {
            watchers.Add(onChange);
        }

        // Through the same path as every other report, so it cannot overtake a newer one, and a failure is
        // logged rather than left on a task nobody reads.
        _ = PublishAsync(onlyIfPlaying: false, to: onChange);
        return new Subscription(() =>
        {
            lock (gate)
            {
                watchers.Remove(onChange);
            }
        });
    }

    /// <summary>Whether the player the card shows is VLC, which <see cref="Send"/> answers with a key of its own.</summary>
    public bool ShowsVlc => vlcShown;

    /// <summary>
    /// Sends <paramref name="command"/> to the player the card shows, never to whichever session Windows calls current.
    /// False when the card shows nothing or the player could not be asked. The caller presses the media key only when the card shows no player.
    /// </summary>
    public bool Send(MediaCommand command)
    {
        if (vlcShown)
        {
            // VLC's own keys, posted to its main window: Space, N and P are its default play/pause, next and
            // previous. Never WM_APPCOMMAND: VLC 3.0.24 dies on it, an access violation at libqt_plugin.dll+0x138DF6,
            // reproduced on 2026-12-04 with a bare post whatever wParam held. A post, so a hung VLC cannot stall the
            // session thread.
            var key = command switch
            {
                MediaCommand.PlayPause => VkSpace,
                MediaCommand.Next => VkN,
                _ => VkP,
            };
            var window = vlcWindow;
            var sent = window != 0 && Injection.QtTyping.Press(window, key);
            if (sent && command == MediaCommand.PlayPause)
            {
                Interlocked.Exchange(ref vlcToggledAt, Environment.TickCount64);
            }

            return sent;
        }

        var current = shownSession;
        if (current is null)
        {
            return false;
        }

        try
        {
            _ = command switch
            {
                MediaCommand.PlayPause => current.TryTogglePlayPauseAsync(),
                MediaCommand.Next => current.TrySkipNextAsync(),
                _ => current.TrySkipPreviousAsync(),
            };
            return true;
        }
        catch (COMException e)
        {
            Log.Write($"Media {command} failed: {e.Message}");
            return false;
        }
    }

    /// <summary>Jumps to a point in the shown track. False when no system player with a timeline is shown; true once the seek is asked of it, whether or not it obeys.</summary>
    /// <remarks>
    /// Guarded like <see cref="SnapshotAsync"/>: a player can answer null for either property, or vanish between
    /// the check and the call, and this runs on the session thread, where a player closing is not a reason to
    /// drop the phone.
    /// </remarks>
    public bool Seek(int percent)
    {
        var current = shownSession;
        if (current is null)
        {
            return false;
        }

        try
        {
            var controls = current.GetPlaybackInfo()?.Controls;
            var timeline = current.GetTimelineProperties();
            if (controls is null || !controls.IsPlaybackPositionEnabled || timeline is null)
            {
                return false;
            }

            var span = timeline.EndTime - timeline.StartTime;
            if (span <= TimeSpan.Zero)
            {
                return false;
            }

            var target = timeline.StartTime + span * (percent / 100.0);
            _ = current.TryChangePlaybackPositionAsync(target.Ticks);
            return true;
        }
        catch (COMException e)
        {
            Log.Write($"Seek failed: {e.Message}");
            return false;
        }
    }

    /// <summary>
    /// Moves the shown track by <paramref name="seconds"/> from where it is now (the last report plus the time since, as the
    /// card shows it), kept inside the track. False when no system player with a timeline is shown (VLC reports no position);
    /// true once the seek is asked of it, whether or not it obeys.
    /// </summary>
    public bool SeekBy(int seconds)
    {
        var current = shownSession;
        if (current is null)
        {
            return false;
        }

        try
        {
            var info = current.GetPlaybackInfo();
            var controls = info?.Controls;
            var timeline = current.GetTimelineProperties();
            if (controls is null || !controls.IsPlaybackPositionEnabled || timeline is null)
            {
                return false;
            }

            var position = timeline.Position;
            if (info?.PlaybackStatus == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing)
            {
                position += DateTimeOffset.Now - timeline.LastUpdatedTime;
            }

            // The shared clamp works from the start of the track, as the card's seconds do.
            var span = timeline.EndTime - timeline.StartTime;
            var at = MediaSeek.Target((position - timeline.StartTime).Ticks, span.Ticks, TimeSpan.FromSeconds(seconds).Ticks);
            if (at is not { } target)
            {
                return false;
            }

            _ = current.TryChangePlaybackPositionAsync(timeline.StartTime.Ticks + target);
            return true;
        }
        catch (COMException e)
        {
            Log.Write($"Seek by seconds failed: {e.Message}");
            return false;
        }
    }

    /// <summary>Follows every player that reports to Windows, each with its own play state, not only the one Windows calls current.</summary>
    private void Attach(IReadOnlyList<GlobalSystemMediaTransportControlsSession> next)
    {
        lock (swap)
        {
            foreach (var old in sessions)
            {
                try
                {
                    old.MediaPropertiesChanged -= OnChanged;
                    old.PlaybackInfoChanged -= OnChanged;
                    old.TimelinePropertiesChanged -= OnChanged;
                }
                catch (COMException)
                {
                    // A player that has closed takes its events with it.
                }
            }

            sessions = [.. next];
            foreach (var session in sessions)
            {
                try
                {
                    session.MediaPropertiesChanged += OnChanged;
                    session.PlaybackInfoChanged += OnChanged;
                    session.TimelinePropertiesChanged += OnChanged;
                }
                catch (COMException)
                {
                    // A player that closed since the list was read has no events to give.
                }
            }
        }

        _ = PublishAsync(onlyIfPlaying: false);
    }

    private void OnSessionsChanged(GlobalSystemMediaTransportControlsSessionManager sender, SessionsChangedEventArgs args)
    {
        try
        {
            Attach(sender.GetSessions());
        }
        catch (COMException e)
        {
            // Raised on a system thread, where an escaping exception would end the app.
            Log.Write($"Media sessions could not be listed: {e.Message}");
        }
    }

    private void OnChanged(GlobalSystemMediaTransportControlsSession sender, object args) => _ = PublishAsync(onlyIfPlaying: false);

    /// <summary>Reports the current state to every watcher, or only to <paramref name="to"/> when one is given.</summary>
    private async Task PublishAsync(bool onlyIfPlaying, Action<MediaState>? to = null)
    {
        lock (gate)
        {
            // No phone connected, nobody to tell: without this the ticker listed processes and enumerated
            // windows every second of every day the tray app ran.
            if (to is null && watchers.Count == 0)
            {
                return;
            }
        }

        // A tick that finds the last publish still running is skipped rather than queued behind it: the next
        // tick is a second away, and a backlog of them would only replay moments that have passed.
        if (onlyIfPlaying && publishing.CurrentCount == 0)
        {
            return;
        }

        await publishing.WaitAsync();
        try
        {
            var state = await SnapshotAsync();

            // A tick tells the phone only while a timeline moves, or when the card changed: VLC pausing, a player closing or
            // a window brought to the front raise no system event. The thumbnail is a new object on every read.
            var bare = state with { Thumbnail = null };
            var moving = state.Playing && state.DurationSeconds > 0;
            if (onlyIfPlaying && !moving && bare == lastSent)
            {
                return;
            }

            // Only a broadcast moves what the ticker compares against: a state sent to one new watcher alone is still news
            // for the others.
            if (to is null)
            {
                lastSent = bare;
            }
            Action<MediaState>[] targets;
            lock (gate)
            {
                targets = to is not null ? [to] : [.. watchers];
            }

            foreach (var target in targets)
            {
                target(state);
            }
        }
        catch (Exception e)
        {
            // Top-level boundary of a fire-and-forget: a player vanishing mid-query must not kill the app.
            Log.Write($"Media state failed: {e.Message}");
        }
        finally
        {
            publishing.Release();
        }
    }

    private async Task<MediaState> SnapshotAsync()
    {
        var all = sessions;
        var now = Environment.TickCount64;
        var vlc = LookAtVlc(now);
        var front = LookAtFront(now, all.Length + (vlc.Open ? 1 : 0) >= 2);

        var players = new List<MediaPlayer>(all.Length + 1);
        var ids = new string?[all.Length];
        var executables = new string[all.Length];
        var playingNow = new bool[all.Length];

        // A session keeps the id it was first given while it stays in the list, so another one closing never renames it.
        foreach (var gone in sessionIds.Keys.Where(k => !all.Contains(k)).ToList())
        {
            sessionIds.Remove(gone);
        }

        for (var i = 0; i < all.Length; i++)
        {
            string aumid;
            try
            {
                aumid = all[i].SourceAppUserModelId ?? "";
                playingNow[i] = all[i].GetPlaybackInfo()?.PlaybackStatus == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing;
            }
            catch (COMException)
            {
                // A player closing this moment; SessionsChanged takes it off the list.
                continue;
            }

            // Two sessions of one app (two Edge windows) stay apart; a number is never used twice.
            if (!sessionIds.TryGetValue(all[i], out var id))
            {
                id = aumid;
                if (sessionIds.ContainsValue(id))
                {
                    id = aumid + "#" + (++sessionCounter).ToString(CultureInfo.InvariantCulture);
                }

                sessionIds[all[i]] = id;
            }

            ids[i] = id;
            executables[i] = Executable(aumid);
        }

        // At most one session of an app is in front: the one already chosen, else the one Windows calls current, else the first.
        string? currentId = null;
        try
        {
            var windowsCurrent = manager?.GetCurrentSession();
            if (windowsCurrent is not null && sessionIds.TryGetValue(windowsCurrent, out var found))
            {
                currentId = found;
            }
        }
        catch (COMException)
        {
            // No current session this moment; the first one in front stands in.
        }

        var inFront = new HashSet<string>(StringComparer.Ordinal);
        // A session that closed while being read left no name, and the front set cannot look a null up.
        foreach (var executable in executables.Where(name => name is not null && front.Contains(name)).Distinct())
        {
            var mine = Enumerable.Range(0, all.Length).Where(i => ids[i] is not null && executables[i] == executable).ToList();
            var pickIndex = mine.FirstOrDefault(i => ids[i] == pick.Chosen, -1);
            pickIndex = pickIndex >= 0 ? pickIndex : mine.FirstOrDefault(i => ids[i] == currentId, -1);
            pickIndex = pickIndex >= 0 ? pickIndex : mine.FirstOrDefault(-1);
            if (pickIndex >= 0 && ids[pickIndex] is { } picked)
            {
                inFront.Add(picked);
            }
        }

        for (var i = 0; i < all.Length; i++)
        {
            if (ids[i] is { } id)
            {
                players.Add(new MediaPlayer(id, playingNow[i], inFront.Contains(id)));
            }
        }

        if (vlc.Open)
        {
            players.Add(new MediaPlayer(VlcId, vlc.State.Playing, front.Contains("vlc")));
        }

        var chosen = pick.Choose(players, now);
        playerIndex = pick.Index;
        playerCount = pick.Count;
        if (chosen == VlcId)
        {
            shownSession = null;
            vlcWindow = vlc.Window;
            vlcShown = true;
            return vlc.State;
        }

        vlcShown = false;
        var index = chosen is null ? -1 : Array.IndexOf(ids, chosen);
        var current = index >= 0 ? all[index] : null;
        shownSession = current;
        return current is null ? Nothing : await ReadAsync(current);
    }

    /// <summary>The card for one system session; <see cref="Nothing"/> when the player gives no reading this moment.</summary>
    private async Task<MediaState> ReadAsync(GlobalSystemMediaTransportControlsSession current)
    {
        var playback = current.GetPlaybackInfo();
        var properties = await current.TryGetMediaPropertiesAsync();
        var timeline = current.GetTimelineProperties();
        if (properties is null || playback is null || timeline is null)
        {
            return Nothing;
        }

        var playing = playback.PlaybackStatus == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing;
        var position = timeline.Position;
        if (playing)
        {
            position += DateTimeOffset.Now - timeline.LastUpdatedTime;
        }

        var span = timeline.EndTime - timeline.StartTime;
        var percent = span > TimeSpan.Zero ? (int)Math.Clamp((position - timeline.StartTime) / span * 100, 0, 100) : 0;

        var title = properties.Title ?? "";
        var artist = properties.Artist ?? "";
        var (cleaned, nowPlaying) = Compose(title, artist);
        var seconds = span > TimeSpan.Zero ? (int)Math.Clamp((position - timeline.StartTime).TotalSeconds, 0, span.TotalSeconds) : 0;
        var aumid = current.SourceAppUserModelId ?? "";
        var executable = Executable(aumid);
        // A browser is named after the service in the title of the window that plays, when one can be seen there; a
        // desktop app (the Prime Video app) after the service its app id names.
        var app = BrowserTitle.IsBrowser(executable)
            ? browserService.Service(executable, aumid, nowPlaying, title) ?? AppName(aumid)
            : MediaServices.FromApp(aumid) ?? AppName(aumid);
        return new MediaState(cleaned, app, playing, percent, seconds, (int)span.TotalSeconds, nowPlaying, aumid, properties.Thumbnail);
    }

    /// <summary>
    /// VLC, looked at no more than once every <see cref="LookMs"/> while it was last seen and every <see cref="IdleLookMs"/>
    /// otherwise: a process lookup every second for as long as a phone stayed connected was the app's steady cost. A VLC that
    /// starts is noticed within that many seconds.
    /// </summary>
    private (MediaState State, bool Open, nint Window) LookAtVlc(long now)
    {
        if (now - vlcLookedAt >= (vlcLook.Open ? LookMs : IdleLookMs))
        {
            vlcLookedAt = now;
            vlcLook = Vlc();
        }

        return vlcLook;
    }

    /// <summary>
    /// The programs whose window is topmost on some display, read only while two or more players compete for the card (a lone player is shown without it), and no
    /// more than once every <see cref="LookMs"/>.
    /// </summary>
    private HashSet<string> LookAtFront(long now, bool players)
    {
        if (!players)
        {
            frontLook = [];
        }
        else if (now - frontLookedAt >= LookMs)
        {
            frontLookedAt = now;
            frontLook = WindowsMacroWindows.FrontPrograms();
        }

        return frontLook;
    }

    /// <summary>
    /// VLC 3 never reports to Windows, so its window title stands in: one process lookup, reached only while a phone
    /// watches. The title cannot tell paused from playing, so playing is whether VLC's audio session is active (see
    /// <see cref="Audible"/>). There is no timeline, so seek and end-of-media stay unavailable. Titles are never logged.
    /// </summary>
    private (MediaState State, bool Open, nint Window) Vlc()
    {
        var processes = Process.GetProcessesByName("vlc");
        try
        {
            foreach (var process in processes)
            {
                if (VlcTitle.Parse(process.MainWindowTitle) is { } media)
                {
                    var playing = Audible(process.Id);
                    var (cleaned, full) = Compose(media, "");
                    var state = new MediaState(cleaned, "VLC media player", playing, 0, 0, 0, full, "vlc.exe");
                    return (state, true, process.MainWindowHandle);
                }
            }

            vlcPid = 0;
            return (Nothing, false, 0);
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            return (Nothing, false, 0);
        }
        finally
        {
            foreach (var process in processes)
            {
                process.Dispose();
            }
        }
    }

    /// <summary>
    /// Whether VLC is making sound, from its Windows audio session, which is active while it plays and inactive while it is
    /// paused or stopped. The processor time this replaced read a paused VLC as playing every other second. The answer
    /// changes only once <see cref="VlcAgree"/> looks in a row agree, so a gap between two tracks cannot flip the card,
    /// except right after the phone's own play/pause (see <see cref="Settle"/>).
    /// </summary>
    private bool Audible(int pid)
    {
        var reading = AudioActive(pid);
        if (pid != vlcPid)
        {
            vlcPid = pid;
            vlcAudible = reading;
            vlcReading = reading;
            vlcSame = 1;
            return reading;
        }

        vlcSame = reading == vlcReading ? vlcSame + 1 : 1;
        vlcReading = reading;
        var toggled = Environment.TickCount64 - Interlocked.Read(ref vlcToggledAt) < VlcToggleTrustMs;
        var settled = Settle(vlcAudible, vlcSame, reading, toggled);
        if (settled != vlcAudible)
        {
            vlcAudible = settled;
            // One toggle buys one quick change; a bounce straight after it waits for agreeing looks again.
            Interlocked.Exchange(ref vlcToggledAt, NotToggled);
        }

        return vlcAudible;
    }

    /// <summary>
    /// VLC's playing state after one more look: a change needs <see cref="VlcAgree"/> looks in a row, or only one when the
    /// phone just sent play/pause, since the user is waiting to see it.
    /// </summary>
    internal static bool Settle(bool audible, int same, bool reading, bool toggled) =>
        toggled || same >= VlcAgree ? reading : audible;

    // ponytail: the default speakers only; a VLC sent to another output device reads as paused. Walk every active render
    // device if that turns up.
    private bool AudioActive(int pid)
    {
        try
        {
            devices ??= new MMDeviceEnumerator();
            using var device = devices.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
            var all = device.AudioSessionManager.Sessions;
            for (var i = 0; i < all.Count; i++)
            {
                using var session = all[i];
                if (session.GetProcessID == (uint)pid && session.State == AudioSessionState.AudioSessionStateActive)
                {
                    return true;
                }
            }

            return false;
        }
        catch (COMException)
        {
            return false;
        }
    }

    /// <summary>The title line as the phone shows it (cleaned) and as the player wrote it (full, which the service lookup and TalkBack use).</summary>
    internal static (string Cleaned, string Full) Compose(string title, string artist) =>
        (TitleCleaner.NowPlaying(title, artist).Trim(),
            (string.IsNullOrWhiteSpace(artist) ? title : title + " - " + artist).Trim());

    /// <summary>"Spotify.exe" or "Microsoft.ZuneMusic_8wekyb3d8bbwe!Microsoft.ZuneMusic" to something a label can show.</summary>
    internal static string AppName(string appUserModelId)
    {
        var name = Executable(appUserModelId);
        return name switch
        {
            "chrome" => "Chrome",
            "msedge" => "Edge",
            "firefox" => "Firefox",
            "vlc" => "VLC",
            "Microsoft.ZuneMusic" => "Media Player",
            "Microsoft.ZuneVideo" => "Films & TV",
            _ => name.Length == 0 ? "" : char.ToUpperInvariant(name[0]) + name[1..],
        };
    }

    /// <summary>The part of an app user model id that names the program: "chrome" from "chrome.exe", the id after the "!" for a packaged app.</summary>
    internal static string Executable(string appUserModelId)
    {
        var name = appUserModelId;
        var bang = name.LastIndexOf('!');
        if (bang >= 0)
        {
            name = name[(bang + 1)..];
        }

        return name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase) ? name[..^4] : name;
    }

    public void Dispose()
    {
        ticker?.Dispose();
        if (manager is not null)
        {
            manager.SessionsChanged -= OnSessionsChanged;
        }

        Attach([]);
        devices?.Dispose();
        publishing.Dispose();
    }
}
