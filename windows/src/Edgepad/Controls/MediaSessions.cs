using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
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
            var state = await SnapshotAsync();

            // Leaving VLC (paused or closed) raises no system event, so the tick that sees it must tell the phone.
            if (onlyIfPlaying && !state.Playing && !wasVlc)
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
        if (current is null)
        {
            return Shown(Vlc(requireActivity: false));
        }

        var properties = await current.TryGetMediaPropertiesAsync();
        var playback = current.GetPlaybackInfo();
        var timeline = current.GetTimelineProperties();
        if (properties is null || playback is null || timeline is null)
        {
            return Shown(Vlc(requireActivity: false));
        }

        var playing = playback.PlaybackStatus == GlobalSystemMediaTransportControlsSessionPlaybackStatus.Playing;

        // A paused or idle system session (Spotify left open) must not hide VLC 3, which never reports to Windows: the
        // media keys go to the player that is playing, so the card follows it too.
        if (!playing && Vlc(requireActivity: true) is { Playing: true } vlc)
        {
            return Shown(vlc);
        }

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

    /// <summary>Notes whether the card now shows VLC, whose window title is all there is: it has no timeline to seek.</summary>
    private MediaState Shown(MediaState state)
    {
        vlcShown = state.Playing;
        return state;
    }

    /// <summary>
    /// VLC 3 never reports to Windows, so with no system session its window title stands in: one process lookup,
    /// reached only while a phone watches. The title cannot tell paused from playing, so it reads as playing; there
    /// is no timeline, so seek and end-of-media stay unavailable. Titles are never logged.
    /// </summary>
    /// <remarks>
    /// With <paramref name="requireActivity"/> (a system session exists but is not playing) VLC counts only while it spends
    /// processor time, so a paused VLC does not take the card from a paused player; an audio-only track that costs under
    /// <see cref="VlcBusyShare"/> of a core reads as paused, and the system session stays on the card.
    /// </remarks>
    private MediaState Vlc(bool requireActivity)
    {
        var processes = Process.GetProcessesByName("vlc");
        try
        {
            foreach (var process in processes)
            {
                if (VlcTitle.Parse(process.MainWindowTitle) is { } media)
                {
                    // Against a paused system session the title is not enough, for it reads the same paused: VLC must also be
                    // working, or a paused VLC would take the card from a paused Spotify.
                    if (requireActivity && !Busy(process))
                    {
                        return Nothing;
                    }

                    var (cleaned, full) = Compose(media, "");
                    return new MediaState(cleaned, "VLC media player", true, 0, 0, 0, full, "vlc.exe");
                }
            }

            return Nothing;
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            return Nothing;
        }
        finally
        {
            foreach (var process in processes)
            {
                process.Dispose();
            }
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
            return false;
        }

        var elapsed = now - vlcAt;
        if (elapsed < VlcLookMs)
        {
            return vlcBusy;
        }

        vlcBusy = (cpu - vlcCpu).TotalMilliseconds > elapsed * VlcBusyShare;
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
