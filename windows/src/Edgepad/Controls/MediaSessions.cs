using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
using Edgepad.Dispatch;
using Edgepad.Media;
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

/// <summary>
/// What Windows itself knows about media: the system media transport controls that every player with a
/// taskbar-thumbnail play button reports to. Gives the title, the app, play state and position, and can
/// seek in players that allow it. Nothing here touches WinRT until <see cref="StartAsync"/>.
/// </summary>
internal sealed class MediaSessions : IDisposable
{
    private const int TickMs = 1000;

    /// <summary>VLC is playing when it used more than this share of a core since the last look, which is at least a second ago.</summary>
    private const double VlcBusyShare = 0.005;

    private const int VlcLookMs = 900;

    /// <summary>How often VLC and the front window are looked for while VLC was not seen at the last look.</summary>
    private const int IdleLookMs = 5000;

    /// <summary>How many looks in a row must agree before VLC's playing state changes.</summary>
    private const int VlcAgree = 2;

    private readonly Lock gate = new();
    private readonly List<Action<MediaState>> watchers = [];

    /// <summary>
    /// One publish at a time, each taking its snapshot only once it holds this. Fire-and-forget publishes used
    /// to overlap, and a slow snapshot finishing after a newer one sent the phone a state that had already
    /// passed; in turn, the reports now go out in the order their snapshots were taken.
    /// </summary>
    private readonly SemaphoreSlim publishing = new(1, 1);

    // Held across one whole swap of the watched session. Two CurrentSessionChanged events racing used to leave a
    // session subscribed that was no longer the current one, or the current one unsubscribed.
    private readonly Lock swap = new();

    /// <summary>The last card was VLC read from its window title, not a system session.</summary>
    private volatile bool vlcShown;

    // VLC's processor time at the last look, to tell a playing VLC from a paused one; read only inside SnapshotAsync, which runs one at
    // a time under publishing.
    private int vlcPid;
    private TimeSpan vlcCpu;
    private long vlcAt;
    private bool vlcBusy;
    private bool vlcReading;
    private int vlcSame;

    // The last look at VLC and the front window; read and written only inside SnapshotAsync, under publishing.
    private (MediaState State, bool Open, bool Playing) vlcLook = (Nothing, false, false);
    private string frontLook = "";
    private long lookedAt;

    // The source the card read from at the last snapshot, which settles a tie between two players that both play.
    private MediaSource shown = MediaSource.None;

    // Read only inside SnapshotAsync, which runs one at a time under publishing.
    private readonly BrowserTitle.Cache browserService = new();
    private GlobalSystemMediaTransportControlsSessionManager? manager;
    private GlobalSystemMediaTransportControlsSession? session;
    private System.Threading.Timer? ticker;

    public static MediaState Nothing { get; } = new("", "", false, 0, 0, 0);

    public async Task StartAsync()
    {
        manager = await GlobalSystemMediaTransportControlsSessionManager.RequestAsync();
        manager.CurrentSessionChanged += (_, _) => Attach(manager.GetCurrentSession());
        Attach(manager.GetCurrentSession());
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

    /// <summary>Jumps to a point in the current track. False when nothing is playing or the player refuses seeking.</summary>
    /// <remarks>
    /// Guarded like <see cref="SnapshotAsync"/>: a player can answer null for either property, or vanish between
    /// the check and the call, and this runs on the session thread, where a player closing is not a reason to
    /// drop the phone.
    /// </remarks>
    public bool Seek(int percent)
    {
        var current = session;
        if (current is null || vlcShown)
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
    /// Moves the current track by <paramref name="seconds"/> from where it is now (the last report plus the time since, as the
    /// card shows it), kept inside the track. False when nothing plays, VLC is the card (it reports no position), or the player
    /// refuses seeking.
    /// </summary>
    public bool SeekBy(int seconds)
    {
        var current = session;
        if (current is null || vlcShown)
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

    private void Attach(GlobalSystemMediaTransportControlsSession? next)
    {
        lock (swap)
        {
            var previous = session;
            session = next;
            if (previous is not null)
            {
                previous.MediaPropertiesChanged -= OnChanged;
                previous.PlaybackInfoChanged -= OnChanged;
                previous.TimelinePropertiesChanged -= OnChanged;
            }

            if (next is not null)
            {
                next.MediaPropertiesChanged += OnChanged;
                next.PlaybackInfoChanged += OnChanged;
                next.TimelinePropertiesChanged += OnChanged;
            }
        }

        _ = PublishAsync(onlyIfPlaying: false);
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
            var wasVlc = vlcShown;
            var wasShown = shown;
            var state = await SnapshotAsync();

            // Leaving VLC (paused or closed) and a change of the window in front raise no system event, so the tick that sees
            // either must tell the phone.
            if (onlyIfPlaying && !state.Playing && !wasVlc && shown == wasShown)
            {
                return;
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
        var current = session;
        var sessions = current is null ? 0 : 1;
        var playback = current?.GetPlaybackInfo();
        var systemPlaying = playback?.PlaybackStatus == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing;
        var (vlcState, vlcOpen, vlcPlaying) = LookAround();
        // A lone VLC has no other player to be told apart from, so it reads as playing at once, as it always did; the
        // processor reading only matters when something else could take the card.
        if (vlcOpen && current is null)
        {
            vlcState = vlcState with { Playing = true };
        }
        var front = frontLook;
        var systemInFront = current is not null &&
            string.Equals(Executable(current.SourceAppUserModelId ?? ""), front, StringComparison.OrdinalIgnoreCase);
        var vlcInFront = string.Equals(front, "vlc", StringComparison.OrdinalIgnoreCase);

        // One rule, in MediaChoice, so two idle players cannot take the card from each other once a second.
        var choice = MediaChoice.Choose(sessions, systemPlaying, vlcOpen, vlcPlaying, systemInFront, vlcInFront, shown);
        shown = choice;
        if (choice == MediaSource.Vlc)
        {
            vlcShown = true;
            return vlcState;
        }

        if (choice == MediaSource.None || current is null)
        {
            vlcShown = false;
            return Nothing;
        }

        var properties = await current.TryGetMediaPropertiesAsync();
        var timeline = current.GetTimelineProperties();
        if (properties is null || playback is null || timeline is null)
        {
            // A reading that did not come this second is no reason to blank the card while VLC has something to show.
            vlcShown = vlcOpen;
            return vlcOpen ? vlcState : Nothing;
        }

        var playing = systemPlaying;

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
        vlcShown = false;
        return new MediaState(cleaned, app, playing, percent, seconds, (int)span.TotalSeconds, nowPlaying, aumid, properties.Thumbnail);
    }

    /// <summary>
    /// VLC and the window in front, from a look taken every second while VLC was last seen and otherwise every
    /// <see cref="IdleLookMs"/>: two process lookups a second for as long as a phone stayed connected with nothing playing were
    /// the app's steady cost. A VLC that starts is noticed within that many seconds.
    /// </summary>
    private (MediaState State, bool Open, bool Playing) LookAround()
    {
        var now = Environment.TickCount64;
        if (!vlcLook.Open && now - lookedAt < IdleLookMs)
        {
            return vlcLook;
        }

        lookedAt = now;
        vlcLook = Vlc();
        frontLook = FrontProcess();
        return vlcLook;
    }

    /// <summary>
    /// VLC 3 never reports to Windows, so its window title stands in: one process lookup, reached only while a phone
    /// watches. The title cannot tell paused from playing, so playing is read from whether VLC spends processor time, and
    /// only a steady reading counts (see <see cref="Busy"/>). There is no timeline, so seek and end-of-media stay
    /// unavailable. Titles are never logged.
    /// </summary>
    private (MediaState State, bool Open, bool Playing) Vlc()
    {
        var processes = Process.GetProcessesByName("vlc");
        try
        {
            foreach (var process in processes)
            {
                if (VlcTitle.Parse(process.MainWindowTitle) is { } media)
                {
                    var playing = Busy(process);
                    var (cleaned, full) = Compose(media, "");
                    return (new MediaState(cleaned, "VLC media player", playing, 0, 0, 0, full, "vlc.exe"), true, playing);
                }
            }

            return (Nothing, false, false);
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            return (Nothing, false, false);
        }
        finally
        {
            foreach (var process in processes)
            {
                process.Dispose();
            }
        }
    }

    /// <summary>The name of the program whose window is in front, or empty when it cannot be read (an elevated process).</summary>
    private static string FrontProcess()
    {
        try
        {
            var window = Injection.NativeMethods.GetForegroundWindow();
            if (window == 0 || Injection.NativeMethods.GetWindowThreadProcessId(window, out var pid) == 0)
            {
                return "";
            }

            using var process = Process.GetProcessById((int)pid);
            return process.ProcessName;
        }
        catch (Exception e) when (e is ArgumentException or InvalidOperationException or Win32Exception)
        {
            return "";
        }
    }

    // ponytail: a processor-time share stands in for VLC's audio session; a quiet audio-only track falls under it.
    private bool Busy(Process process)
    {
        var now = Environment.TickCount64;
        var cpu = process.TotalProcessorTime;
        if (vlcPid != process.Id)
        {
            vlcPid = process.Id;
            vlcCpu = cpu;
            vlcAt = now;
            vlcBusy = false;
            vlcReading = false;
            vlcSame = 0;
            return false;
        }

        var elapsed = now - vlcAt;
        if (elapsed < VlcLookMs)
        {
            return vlcBusy;
        }

        var reading = (cpu - vlcCpu).TotalMilliseconds > elapsed * VlcBusyShare;
        // The answer changes only after two looks agree, so one noisy second cannot flip the card.
        vlcSame = reading == vlcReading ? vlcSame + 1 : 1;
        vlcReading = reading;
        if (vlcSame >= VlcAgree)
        {
            vlcBusy = reading;
        }

        vlcCpu = cpu;
        vlcAt = now;
        return vlcBusy;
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
        Attach(null);
        publishing.Dispose();
    }
}
