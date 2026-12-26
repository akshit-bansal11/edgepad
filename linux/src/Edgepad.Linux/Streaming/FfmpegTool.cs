using System.Drawing;
using System.Globalization;
using Edgepad.Platform;

namespace Edgepad.Streaming;

/// <summary>A hardware encoder of the owner's ffmpeg that has encoded a picture here; the device is VA-API's render node.</summary>
internal sealed record FfmpegEncoder(string Name, string? Device);

/// <summary>What this laptop can do: ffmpeg's path, how to tie its life to ours, its encoder, or why there is no view.</summary>
internal sealed record ScreenOffer(string? Unavailable, string Ffmpeg = "", string? Setpriv = null, FfmpegEncoder? Encoder = null)
{
    public static readonly ScreenOffer NoTool = new(Protocol.UnavailableReason.NoTool);
    public static readonly ScreenOffer Unsupported = new(Protocol.UnavailableReason.Unsupported);
}

/// <summary>
/// The owner's own ffmpeg, found on the PATH and never shipped: X11 capture (x11grab) into a hardware H.264 encoder
/// (h264_vaapi or h264_nvenc), never a software one. Options are those of ffmpeg's x11grab input device
/// (doc/indevs.texi) and of the two encoders' option tables (libavcodec/vaapi_encode_h264.c, nvenc_h264.c). Only
/// numbers this laptop checked or computed reach the arguments, and none goes through a shell.
/// </summary>
internal static class FfmpegTool
{
    public const int Fps = 30;
    private const string Vaapi = "h264_vaapi";
    private const string Nvenc = "h264_nvenc";
    private static readonly TimeSpan ProbeLimit = TimeSpan.FromSeconds(5);
    private static readonly Lock Gate = new();
    private static Task<ScreenOffer>? probe;

    /// <summary>The probe's answer, or null while it has none.</summary>
    public static ScreenOffer? Found => Volatile.Read(ref probe) is { IsCompletedSuccessfully: true } done ? done.Result : null;

    /// <summary>Looks once a run, off the caller's thread; <paramref name="found"/> is called when the answer is there.</summary>
    public static void Begin(Action found)
    {
        lock (Gate)
        {
            if (probe is null)
            {
                Volatile.Write(ref probe, Task.Run(Look));
                _ = probe.ContinueWith(_ => found(), TaskScheduler.Default);
            }
        }
    }

    private static ScreenOffer Look()
    {
        var offer = Probe(
            Environment.GetEnvironmentVariable,
            name => OnPath(Environment.GetEnvironmentVariable("PATH"), name, File.Exists),
            (file, arguments) => Proc.Run(file, arguments, ProbeLimit),
            Directory.Exists("/dev/dri") ? [.. Directory.EnumerateFiles("/dev/dri", "renderD*").Order()] : [],
            () =>
            {
                using var state = new ScreenLock();
                return state.Known();
            });
        Log.Write(offer.Unavailable is null ? $"The screen view uses ffmpeg's {offer.Encoder!.Name}" : $"No screen view: {offer.Unavailable}");
        return offer;
    }

    /// <summary>Wayland (also with XWayland's DISPLAY, which shows no native window) or no X display: unsupported.</summary>
    internal static bool OnX11(Func<string, string?> env) =>
        !string.IsNullOrEmpty(env("DISPLAY")) && string.IsNullOrEmpty(env("WAYLAND_DISPLAY")) && env("XDG_SESSION_TYPE") != "wayland";

    /// <summary>The first absolute PATH entry holding <paramref name="name"/>; never the app's own or the current folder.</summary>
    internal static string? OnPath(string? path, string name, Func<string, bool> exists) =>
        (path ?? "").Split(':')
            .Where(folder => folder.StartsWith('/'))
            .Select(folder => $"{folder.TrimEnd('/')}/{name}")
            .FirstOrDefault(exists);

    internal static ScreenOffer Probe(
        Func<string, string?> env,
        Func<string, string?> find,
        Func<string, IReadOnlyList<string>, ProcResult?> run,
        IReadOnlyList<string> renderNodes,
        Func<bool> lockKnown)
    {
        // Without logind's word on the lock every view would only ever say "locked".
        if (!OnX11(env) || !lockKnown())
        {
            return ScreenOffer.Unsupported;
        }

        if (find("ffmpeg") is not { } ffmpeg
            || run(ffmpeg, ["-hide_banner", "-devices"]) is not { ExitCode: 0 } devices
            || !devices.Output.Contains("x11grab", StringComparison.Ordinal))
        {
            return ScreenOffer.NoTool;
        }

        // Listed is not working: each is made to encode a few pictures.
        var candidates = renderNodes.Select(node => new FfmpegEncoder(Vaapi, node)).Append(new FfmpegEncoder(Nvenc, null));
        if (candidates.FirstOrDefault(candidate => run(ffmpeg, ProbeArguments(candidate)) is { ExitCode: 0 }) is not { } encoder)
        {
            return ScreenOffer.NoTool;
        }

        var setpriv = find("setpriv") is { } tool && run(tool, ["--pdeathsig", "KILL", "--", ffmpeg, "-version"]) is { ExitCode: 0 } ? tool : null;
        return new ScreenOffer(null, ffmpeg, setpriv, encoder);
    }

    internal static IReadOnlyList<string> ProbeArguments(FfmpegEncoder encoder) =>
    [
        .. Common(encoder),
        "-f", "lavfi", "-i", "color=size=320x240:rate=30",
        "-vf", "format=nv12" + Upload(encoder),
        "-frames:v", "3",
        .. Encode(encoder, 2_000_000, Fps),
        "-f", "null", "-",
    ];

    /// <summary>The primary screen of <paramref name="display"/>, scaled to <paramref name="size"/>, as Annex B on stdout.</summary>
    internal static IReadOnlyList<string> CaptureArguments(FfmpegEncoder encoder, string display, Rectangle screen, (int W, int H) size, int bitrate, int fps)
    {
        var matrix = size.H >= 720 ? "bt709" : "bt601";
        var colorspace = size.H >= 720 ? "bt709" : "smpte170m";
        return
        [
            .. Common(encoder),
            "-f", "x11grab",
            "-framerate", Number(fps),
            "-video_size", string.Create(CultureInfo.InvariantCulture, $"{screen.Width}x{screen.Height}"),
            "-i", string.Create(CultureInfo.InvariantCulture, $"{display}+{screen.X},{screen.Y}"),
            "-vf", string.Create(CultureInfo.InvariantCulture, $"scale=w={size.W}:h={size.H}:out_color_matrix={matrix}:out_range=tv,format=nv12") + Upload(encoder),
            .. Encode(encoder, bitrate, fps),
            "-colorspace", colorspace, "-color_range", "tv",
            "-flush_packets", "1",
            "-f", "h264", "pipe:1",
        ];
    }

    private static string[] Common(FfmpegEncoder encoder) =>
    [
        "-hide_banner", "-nostdin", "-loglevel", "error",
        .. encoder.Device is { } device ? new[] { "-vaapi_device", device } : [],
    ];

    private static string Upload(FfmpegEncoder encoder) => encoder.Name == Vaapi ? ",hwupload" : "";

    // Baseline, no B-frames, a key frame every 10 s.
    private static string[] Encode(FfmpegEncoder encoder, int bitrate, int fps) =>
    [
        "-c:v", encoder.Name,
        "-profile:v", encoder.Name == Vaapi ? "constrained_baseline" : "baseline",
        "-bf", "0",
        "-g", Number(fps * 10),
        "-b:v", Number(bitrate),
        "-maxrate", Number(bitrate),
        "-bufsize", Number(bitrate / 2),

        // A delimiter before every access unit. Added here, not by the encoder (-aud), as some drivers write none, and
        // FFmpeg 6 and later insert one even where there is one.
        "-bsf:v", "h264_metadata=aud=insert",

        // NVENC otherwise holds pictures back.
        .. encoder.Name == Nvenc ? new[] { "-rc", "cbr", "-delay", "0", "-zerolatency", "1" } : [],
    ];

    private static string Number(int value) => value.ToString(CultureInfo.InvariantCulture);
}
