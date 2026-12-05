using System.ComponentModel;
using System.Diagnostics;
using System.Drawing;
using System.Runtime.InteropServices;
using Edgepad.Blob;
using Edgepad.Macros;
using Edgepad.Protocol;

namespace Edgepad.Controls;

/// <summary>
/// The pictures the phone shows beside the media title: the track's artwork (the system media controls' thumbnail, for every
/// player that publishes one, and VLC's own cover cache), and the playing app's own icon. Work happens only when a phone
/// watches and the track or app changed, once per change; nothing is fetched from the web, the artwork is only what
/// Windows already holds in the system media controls.
/// </summary>
internal static class MediaIcon
{
    /// <summary>Which pictures a player gets: its track's artwork, and the app's icon (never a browser's: the phone draws the service's logo).</summary>
    internal readonly record struct Plan(bool Art, bool AppIcon);

    internal const string ArtworkLabel = "artwork";
    internal const int Size = 64;
    internal const int MaxBytes = 24 * 1024;
    private const int CacheSize = 8;

    private static readonly int[] Sides = [Size, 48, 32];
    private static readonly Lock Gate = new();
    private static readonly Dictionary<string, byte[]> Cache = [];
    private static readonly Queue<string> Order = new();

    /// <summary>
    /// Artwork whenever the player has a thumbnail; the app's icon for anything but a browser that has a running exe. Both can
    /// apply: the phone puts the artwork first and falls back to the icon.
    /// </summary>
    internal static Plan Choose(bool isBrowser, bool hasThumbnail, bool hasExe) =>
        new(hasThumbnail, !isBrowser && hasExe);

    /// <summary>Changes when the app's icon should: the app. Empty with nothing playing. The app text is in it too: the phone drops its icons when that changes, so a new one must follow.</summary>
    internal static string AppKey(MediaState state) =>
        state.Aumid.Length == 0 ? "" : state.Aumid + "|" + state.App;

    /// <summary>
    /// Changes when the artwork should: the track, for every player. Empty when this player has no artwork to send (no
    /// thumbnail, and not VLC, whose cover is looked for in its cache).
    /// </summary>
    internal static string ArtKey(MediaState state)
    {
        if (state.Aumid.Length == 0 || state.NowPlaying.Length == 0
            || (state.Thumbnail is null && !VlcArt.IsVlc(MediaSessions.Executable(state.Aumid))))
        {
            return "";
        }

        return state.Aumid + "|" + state.App + "|" + state.NowPlayingFull;
    }

    /// <summary>
    /// Finds the pictures asked for and sends them as BLOB 4: the app's icon (filed under the app's text) first, then the
    /// artwork (filed as "artwork"), so the artwork is what arrived last. Nothing is sent for a picture that is not found or
    /// when <paramref name="abandoned"/> says so.
    /// </summary>
    internal static async Task SendAsync(MediaState state, bool app, bool art, BlobSender blobs, Func<bool> abandoned, CancellationToken ended)
    {
        if (app && await FindCachedAsync("a|" + AppKey(state), () => FindAppIcon(state)) is { } icon && !abandoned())
        {
            blobs.Send(BlobKind.MediaIcon, state.App, icon, abandoned);
        }

        if (art && await FindCachedAsync("t|" + ArtKey(state), () => FindArtAsync(state, ended)) is { } picture && !abandoned())
        {
            blobs.Send(BlobKind.MediaIcon, ArtworkLabel, picture, abandoned);
        }
    }

    private static async Task<byte[]?> FindCachedAsync(string key, Func<Task<byte[]?>> find)
    {
        lock (Gate)
        {
            if (Cache.TryGetValue(key, out var cached))
            {
                return cached;
            }
        }

        var png = await find();
        if (png is not null)
        {
            Remember(key, png);
        }

        return png;
    }

    private static Task<byte[]?> FindCachedAsync(string key, Func<byte[]?> find) =>
        FindCachedAsync(key, () => Task.FromResult(find()));

    private static byte[]? FindAppIcon(MediaState state)
    {
        var name = MediaSessions.Executable(state.Aumid);
        if (BrowserTitle.IsBrowser(name) || ExePath(name) is not { } exe)
        {
            return null;
        }

        try
        {
            return MacroIcons.PngForPath(exe, Size);
        }
        catch (Exception e) when (e is IOException or ArgumentException or OutOfMemoryException or ExternalException
            or UnauthorizedAccessException or InvalidOperationException)
        {
            Log.Write($"No media icon: {e.Message}");
            return null;
        }
    }

    private static async Task<byte[]?> FindArtAsync(MediaState state, CancellationToken ended)
    {
        try
        {
            if (state.Thumbnail is { } thumbnail)
            {
                using var stream = await thumbnail.OpenReadAsync();
                using var net = stream.AsStreamForRead();
                return Artwork(net, ended);
            }

            if (await VlcArt.FindAsync(DateTime.Now - VlcArt.Slack, ended) is not { } file)
            {
                return null;
            }

            using var memory = new MemoryStream(file);
            return Artwork(memory, ended);
        }
        catch (Exception e) when (e is IOException or ArgumentException or OutOfMemoryException or ExternalException
            or UnauthorizedAccessException or InvalidOperationException)
        {
            Log.Write($"No media artwork: {e.Message}");
            return null;
        }
    }

    private static byte[]? Artwork(Stream net, CancellationToken ended)
    {
        using var source = new Bitmap(net);
        ended.ThrowIfCancellationRequested();
        var side = Math.Min(source.Width, source.Height);
        if (side <= 0)
        {
            return null;
        }

        using var square = source.Clone(new Rectangle((source.Width - side) / 2, (source.Height - side) / 2, side, side), source.PixelFormat);
        foreach (var edge in Sides)
        {
            var png = MacroIcons.Encode(square, edge);
            if (png.Length <= MaxBytes)
            {
                return png;
            }
        }

        return null;
    }

    private static string? ExePath(string processName)
    {
        if (processName.Length == 0)
        {
            return null;
        }

        var processes = Process.GetProcessesByName(processName);
        try
        {
            foreach (var process in processes)
            {
                try
                {
                    if (process.MainModule?.FileName is { Length: > 0 } path)
                    {
                        return path;
                    }
                }
                catch (Exception e) when (e is Win32Exception or InvalidOperationException)
                {
                    // Another user's or an elevated process: its icon cannot be read from here.
                }
            }

            return null;
        }
        finally
        {
            foreach (var process in processes)
            {
                process.Dispose();
            }
        }
    }

    private static void Remember(string key, byte[] value)
    {
        lock (Gate)
        {
            if (Cache.TryAdd(key, value))
            {
                Order.Enqueue(key);
                while (Order.Count > CacheSize)
                {
                    Cache.Remove(Order.Dequeue());
                }
            }
        }
    }
}
