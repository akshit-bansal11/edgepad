using System.Globalization;
using System.Runtime.InteropServices;
using Edgepad.Controls;
using Edgepad.Dashboard;
using Edgepad.Foreground;
using Edgepad.Macros;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;

namespace Edgepad.Bluetooth;

internal sealed partial class Session
{
    /// <summary>
    /// Sends the icons from a pool thread, never the read loop: the phone asks as soon as it connects and
    /// whenever the list changes, so a macro tapped then would otherwise wait behind every icon's extraction.
    /// A newer WANT_ICONS or TEXT 56 supersedes this run, and Dispose ends it. <paramref name="asked"/> is the TEXT 56
    /// indexes, or null for WANT_ICONS (the old grid).
    /// </summary>
    private void StartIcons(int size, IReadOnlyList<int>? asked)
    {
        var run = Interlocked.Increment(ref iconRun);
        _ = Task.Run(async () =>
        {
            // Nothing may escape a pool thread. A dead socket is the read loop's to notice, as for any report.
            try
            {
                SendIcons(run, size, asked);
                await SendSiteIcons(run, size, asked).ConfigureAwait(false);
            }
            catch (Exception e)
            {
                Log.Write($"Macro icons for {address} failed: {e}");
            }
        });
    }

    /// <summary>
    /// Every macro icon this laptop can read, at <paramref name="size"/> and in pieces, for as long as
    /// <paramref name="run"/> is the current run. An icon that cannot be read is simply not sent, and its button keeps the label it already had.
    /// A link macro's site icon is sent here when it was fetched before.
    /// </summary>
    private void SendIcons(int run, int size, IReadOnlyList<int>? asked)
    {
        var current = macros.Macros;
        foreach (var slot in MacroIconChunks.Slots(current.Count, asked))
        {
            // Before each extraction too, so a superseded run stops reading icons nobody will be sent.
            if (Volatile.Read(ref iconRun) != run)
            {
                return;
            }

            var macro = current[slot];
            var png = MacroIcons.Png(macro, size)
                ?? (macros.Favicons.CachedPath(macro) is { } site ? MacroIcons.PngForPath(site, size) : null);
            if (png is null)
            {
                continue;
            }

            if (!SendIcon(run, current, slot, png))
            {
                return;
            }
        }
    }

    /// <summary>
    /// The second pass, after every icon already on this laptop went: the site icons of link macros not fetched yet, one
    /// request at a time, each sent as it arrives. Off the read loop like the first pass, and ended by the same run.
    /// </summary>
    private async Task SendSiteIcons(int run, int size, IReadOnlyList<int>? asked)
    {
        var current = macros.Macros;
        foreach (var slot in MacroIconChunks.Slots(current.Count, asked))
        {
            var macro = current[slot];
            if (Volatile.Read(ref iconRun) != run)
            {
                return;
            }

            if (Favicons.SiteOf(macro) is null || macros.Favicons.CachedPath(macro) is not null
                || await macros.Favicons.EnsureAsync(macro, ended.Token).ConfigureAwait(false) is not { } file
                || MacroIcons.PngForPath(file, size) is not { } png)
            {
                continue;
            }

            if (!SendIcon(run, current, slot, png))
            {
                return;
            }
        }
    }

    /// <summary>One icon in pieces. False once the list or the run moved on, when the caller should stop.</summary>
    private bool SendIcon(int run, IReadOnlyList<Macro> current, int slot, byte[] png)
    {
        foreach (var chunk in MacroIconChunks.Chunks(slot, png))
        {
            // A save in the tray editor swaps the list and then sends it from another thread. Checked
            // under the send lock, no chunk of the old list can follow the new one to the phone, where
            // it would land on whatever macro moved into its slot. The phone asks again for the new list.
            // Checking the run there too keeps a superseded run from interleaving with the one after it,
            // and a disposed session from writing at all: Dispose moves the run on before closing anything.
            lock (frames.SendGate)
            {
                if (!ReferenceEquals(macros.Macros, current) || Volatile.Read(ref iconRun) != run)
                {
                    return false;
                }

                Send(new Text((byte)TextKind.MacroIcon, chunk));
            }
        }

        return true;
    }

    private void SendBrightness(int level) =>
        Send(new StateReport((byte)ControlId.Brightness, (byte)Math.Clamp(level, 0, 100), 0));

    /// <summary>Whether the foreground token ("spotify.exe") names the program of the playing session's AUMID, ignoring case.</summary>
    internal static bool SameWindows(string token, string aumid)
    {
        var name = token.EndsWith(".exe", StringComparison.OrdinalIgnoreCase) ? token[..^4] : token;
        return name.Equals(ForegroundApp.AsToken(MediaSessions.Executable(aumid)), StringComparison.OrdinalIgnoreCase);
    }

    private void SendMedia(MediaState state)
    {
        // Text only when it changes; the position every time, since it is what moves.
        if (state.NowPlaying != lastMedia.NowPlaying)
        {
            Send(new Text((byte)TextKind.NowPlaying, state.NowPlaying));
        }

        var full = state.NowPlayingFull != state.NowPlaying ? state.NowPlayingFull : "";
        if (full != lastFull)
        {
            Send(new Text((byte)TextKind.NowPlayingFull, full));
            lastFull = full;
        }

        if (state.App != lastMedia.App)
        {
            Send(new Text((byte)TextKind.App, state.App));
        }

        // Seconds in and the length, so the phone can show 1:24 of 3:47; empty when the player has no timeline.
        var timeline = state.DurationSeconds > 0
            ? string.Create(CultureInfo.InvariantCulture, $"{state.PositionSeconds}/{state.DurationSeconds}")
            : "";
        if (timeline != lastTimeline)
        {
            Send(new Text((byte)TextKind.Timeline, timeline));
            lastTimeline = timeline;
        }

        // Which player of the open ones this is, for the phone's dots; only when it changes.
        var (playerIndex, playerCount) = media.Players;
        var players = string.Create(CultureInfo.InvariantCulture, $"{playerIndex}/{playerCount}");
        if (players != lastPlayers)
        {
            Send(new Text((byte)TextKind.MediaPlayers, players));
            lastPlayers = players;
        }

        lastMedia = state;

        // HW: verify on device (the AUMID Chrome reports is assumed to name chrome.exe)
        appKind?.SetPlaying(state.Playing && state.NowPlaying.Length > 0 ? state.Aumid : null);
        SendMediaIcon(state);
        Send(new StateReport((byte)ControlId.MediaPosition, (byte)state.PositionPercent, state.Playing ? PlayingFlag : (byte)0));
    }

    /// <summary>Starts the app icon once per app and the artwork once per track, off the caller's thread; a newer change supersedes an older one.</summary>
    private void SendMediaIcon(MediaState state)
    {
        var appKey = MediaIcon.AppKey(state);
        var artKey = MediaIcon.ArtKey(state);
        var app = appKey.Length > 0 && appKey != lastIconKey;
        var art = artKey.Length > 0 && artKey != lastArtKey;
        if ((!app && !art) || blobSender is not { } blobs)
        {
            return;
        }

        if (app)
        {
            lastIconKey = appKey;
        }

        if (art)
        {
            lastArtKey = artKey;
        }

        var run = Interlocked.Increment(ref mediaIconRun);
        _ = Task.Run(async () =>
        {
            try
            {
                await MediaIcon.SendAsync(state, app, art, blobs, () => Volatile.Read(ref mediaIconRun) != run || ended.IsCancellationRequested, ended.Token);
            }
            catch (Exception e)
            {
                // Top-level boundary of a fire-and-forget: a failed icon must not touch the session.
                Log.Write($"Media icon failed: {e.Message}");
            }
        }, ended.Token);
    }

    private void Watch(AudioEndpoint endpoint, ControlId control)
    {
        Keep(endpoint.Watch((percent, muted) => Guarded(() => SendState(control, (percent, muted)))));
    }

    private static void Guarded(Action send)
    {
        try
        {
            send();
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
        {
            // The read loop notices the dead socket and ends the session; a lost report costs nothing.
        }
    }

    private void SendState(ControlId control, (int Percent, bool Muted)? state)
    {
        if (state is { } s)
        {
            Send(new StateReport((byte)control, (byte)s.Percent, s.Muted ? MutedFlag : (byte)0));
        }
    }

    private void Send(Frame frame) => frames.Send(frame);
}
