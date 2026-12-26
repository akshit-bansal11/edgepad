using System.Diagnostics;
using System.Runtime.InteropServices;

namespace Edgepad.Streaming;

/// <summary>One way from the monitor to H.264: its own capture, conversion and encoder. Used from one MTA thread.</summary>
internal interface IPicturePath : IDisposable
{
    /// <summary>The most pictures a second this way can hold.</summary>
    int MaxFps { get; }

    /// <summary>Whether there is an encoder to <see cref="Encode"/> with.</summary>
    bool Ready { get; }

    /// <summary>The size of the picture taken in; zero before the first.</summary>
    (int W, int H) Source { get; }

    /// <summary>The time the last <see cref="Encode"/> spent converting.</summary>
    double ConvertMs { get; }

    /// <summary>Looks for a new picture without copying it; true when one waits.</summary>
    bool Poll();

    /// <summary>Takes the waiting picture in; false when none waits.</summary>
    bool Take();

    /// <summary>Makes the encoder for this size and rate, the old one freed; false when this way has none.</summary>
    bool Open(int width, int height, int fps, int bitrate);

    byte[]? Encode(long time100ns, bool keyframe);

    byte[]? Collect();

    void SetBitrate(int bitsPerSecond);
}

/// <summary>
/// The graphics card's way while it works, else the processor's: a graphics path that does not start, has no encoder or
/// fails in the middle is freed, the reason logged, and the other takes over for the rest of this capture. A
/// <see cref="GraphicsTrial"/> watches for the failure that ends the app instead.
/// </summary>
internal sealed class FallbackPath : IPicturePath
{
    private readonly Func<IPicturePath?> processor;
    private IPicturePath path;
    private readonly GraphicsTrial? trial;
    private bool onCard;

    private FallbackPath(IPicturePath path, bool onCard, Func<IPicturePath?> processor, GraphicsTrial? trial) =>
        (this.path, this.onCard, this.processor, this.trial) = (path, onCard, processor, trial);

    public bool OnCard => onCard;

    public int MaxFps => path.MaxFps;

    public bool Ready => path.Ready;

    public (int W, int H) Source => path.Source;

    public double ConvertMs => path.ConvertMs;

    /// <summary>Null when neither way can capture. A factory returns null or throws when its way cannot start.</summary>
    public static FallbackPath? Start(Func<IPicturePath?> graphics, Func<IPicturePath?> processor, GraphicsTrial? trial = null)
    {
        var why = "";
        if (trial is null || trial.Begin(out why))
        {
            try
            {
                if (graphics() is { } card)
                {
                    return new FallbackPath(card, onCard: true, processor, trial);
                }
            }
            catch (Exception e)
            {
                // Drivers report a refusal as whatever exception matches the HRESULT.
                Log.Write($"The screen view uses the processor: the graphics path did not start: 0x{e.HResult:X8} {e.Message}");
            }

            trial?.End();
        }
        else
        {
            Log.Write($"The screen view uses the processor: {why}");
        }

        return processor() is { } plain ? new FallbackPath(plain, onCard: false, processor, trial: null) : null;
    }

    public bool Poll()
    {
        trial?.Check();
        return Run(p => p.Poll(), false);
    }

    public bool Take() => Run(p => p.Take(), false);

    public bool Open(int width, int height, int fps, int bitrate)
    {
        if (!onCard)
        {
            return path.Open(width, height, fps, bitrate);
        }

        if (!Run(p => p.Open(width, height, fps, bitrate), true) && onCard)
        {
            Fall("it has no encoder for this picture");
        }

        // Fallen back: not ready yet, and the next picture opens the other way.
        return true;
    }

    public byte[]? Encode(long time100ns, bool keyframe)
    {
        var unit = Run(p => p.Encode(time100ns, keyframe), null);
        if (onCard)
        {
            trial?.Made();
        }

        return unit;
    }

    public byte[]? Collect() => Run(p => p.Collect(), null);

    public void SetBitrate(int bitsPerSecond) => Run(
        p =>
        {
            p.SetBitrate(bitsPerSecond);
            return true;
        },
        true);

    public void Dispose()
    {
        try
        {
            path.Dispose();
        }
        finally
        {
            trial?.End();
        }
    }

    private T Run<T>(Func<IPicturePath, T> call, T otherwise)
    {
        try
        {
            return call(path);
        }
        catch (Exception e) when (onCard)
        {
            Fall($"0x{e.HResult:X8} {e.Message}");
            return otherwise;
        }
    }

    private void Fall(string why)
    {
        Log.Write($"The screen view goes on by the processor: the graphics path failed: {why}");
        onCard = false;
        try
        {
            path.Dispose();
        }
        catch (Exception e)
        {
            Log.Write($"The graphics path did not free cleanly: 0x{e.HResult:X8} {e.Message}");
        }

        trial?.End();

        path = processor() ?? throw new InvalidOperationException("No way to capture the screen is left");
    }
}

/// <summary>The picture stays on the card: captured, converted and encoded there.</summary>
internal sealed unsafe class GraphicsPath : IPicturePath
{
    private const int OnCardFps = RateControl.MaxFps;
    private const int GopSeconds = 600;

    private static readonly Guid Texture2D = new("6f15aaf2-d208-4e89-9ab4-489535d34f9c");

    private readonly GraphicsCard card;
    private readonly ScreenCapture capture;
    private VideoConverter? converter;
    private H264Encoder? encoder;
    private IMFDXGIDeviceManager? manager;
    private (int W, int H) source;
    private (int W, int H) converted;
    private nint copy;

    private GraphicsPath(GraphicsCard card, ScreenCapture capture) => (this.card, this.capture) = (card, capture);

    public int MaxFps => OnCardFps;

    public bool Ready => encoder is not null && converter is not null;

    public (int W, int H) Source => source;

    public double ConvertMs { get; private set; }

    /// <summary>Null when the capture will not start on the card; throws when the card cannot be had.</summary>
    public static GraphicsPath? TryStart(Screen monitor)
    {
        var card = GraphicsCard.For(ScreenCapture.MonitorOf(monitor));
        if (ScreenCapture.TryStart(monitor, card.Device) is { } capture)
        {
            return new GraphicsPath(card, capture);
        }

        card.Dispose();
        return null;
    }

    public bool Poll() => capture.Poll();

    public bool Take() => capture.TryTexture(Texture2D, (texture, width, height) =>
    {
        source = (width, height);
        if (converter is null || converted != source)
        {
            // The first picture, or another size: kept until Open says what it is converted to.
            Com.Release(ref copy);
            converter?.Dispose();
            converter = null;
            copy = Duplicate(texture);
        }

        var into = converter?.Source ?? copy;
        // ID3D11DeviceContext::CopyResource
        ((delegate* unmanaged<nint, nint, nint, void>)Com.Method(card.Context, 47))(card.Context, into, texture);
    });

    public bool Open(int width, int height, int fps, int bitrate)
    {
        encoder?.Dispose();
        encoder = null;
        var made = new VideoConverter(card, source.W, source.H, width, height, fps);
        if (converter is null)
        {
            // The picture held aside goes in.
            ((delegate* unmanaged<nint, nint, nint, void>)Com.Method(card.Context, 47))(card.Context, made.Source, copy);
        }
        else
        {
            ((delegate* unmanaged<nint, nint, nint, void>)Com.Method(card.Context, 47))(card.Context, made.Source, converter.Source);
            converter.Dispose();
        }

        (converter, converted) = (made, source);
        Com.Release(ref copy);
        manager ??= Manager();
        encoder = H264Encoder.TryCreate(width, height, fps, bitrate, card: (card.Luid, manager), gopSeconds: GopSeconds);
        return encoder is not null;
    }

    public byte[]? Encode(long time100ns, bool keyframe)
    {
        var clock = Stopwatch.StartNew();
        var texture = converter!.Convert();
        ConvertMs = clock.Elapsed.TotalMilliseconds;
        return encoder!.Encode(texture, time100ns, keyframe);
    }

    public byte[]? Collect() => encoder?.Collect();

    public void SetBitrate(int bitsPerSecond) => encoder?.SetBitrate(bitsPerSecond);

    public void Dispose()
    {
        capture.Dispose();
        encoder?.Dispose();
        converter?.Dispose();
        Com.Release(ref copy);
        if (manager is not null)
        {
            Marshal.ReleaseComObject(manager);
        }

        card.Dispose();
    }

    private IMFDXGIDeviceManager Manager()
    {
        var direct3d = Marshal.GetObjectForIUnknown(card.Device);
        try
        {
            MediaFoundation.MFCreateDXGIDeviceManager(out var token, out var made);
            made.ResetDevice(direct3d, token);
            return made;
        }
        finally
        {
            Marshal.ReleaseComObject(direct3d);
        }
    }

    // A texture like the captured one, to hold the picture until the converter exists.
    private nint Duplicate(nint texture)
    {
        // ID3D11Texture2D::GetDesc is slot 10; D3D11_TEXTURE2D_DESC is eleven words.
        var description = stackalloc uint[11];
        ((delegate* unmanaged<nint, uint*, void>)Com.Method(texture, 10))(texture, description);
        description[10] = 0; // MiscFlags: nothing shared.
        nint made = 0;
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, uint*, nint, nint*, int>)Com.Method(card.Device, 5))(card.Device, description, 0, &made));
        return made;
    }
}

/// <summary>Pixels copied to system memory and converted on the processor: the way that needs no particular card.</summary>
internal sealed class ProcessorPath : IPicturePath
{
    private const int HeldFps = 30;
    private const int GopSeconds = 600;

    private readonly ScreenCapture capture;
    private H264Encoder? encoder;
    private byte[] pixels = [];
    private byte[] nv12 = [];
    private int stride;
    private (int W, int H) source;
    private (int W, int H) size;

    private ProcessorPath(ScreenCapture capture) => this.capture = capture;

    public int MaxFps => HeldFps;

    public bool Ready => encoder is not null;

    public (int W, int H) Source => source;

    public double ConvertMs { get; private set; }

    public static ProcessorPath? TryStart(Screen monitor) => ScreenCapture.TryStart(monitor) is { } capture ? new ProcessorPath(capture) : null;

    public bool Poll() => capture.Poll();

    public bool Take()
    {
        if (!capture.TryCopy(out var copied, out var copiedStride, out var width, out var height))
        {
            return false;
        }

        (pixels, stride, source) = (copied, copiedStride, (width, height));
        return true;
    }

    public bool Open(int width, int height, int fps, int bitrate)
    {
        encoder?.Dispose();
        size = (width, height);
        nv12 = new byte[width * height * 3 / 2];
        encoder = H264Encoder.TryCreate(width, height, fps, bitrate, gopSeconds: GopSeconds);
        return encoder is not null;
    }

    public byte[]? Encode(long time100ns, bool keyframe)
    {
        var clock = Stopwatch.StartNew();
        Nv12.FromBgra(pixels, stride, source.W, source.H, nv12, size.W, size.H);
        ConvertMs = clock.Elapsed.TotalMilliseconds;
        return encoder!.Encode(nv12, time100ns, keyframe);
    }

    public byte[]? Collect() => encoder?.Collect();

    public void SetBitrate(int bitsPerSecond) => encoder?.SetBitrate(bitsPerSecond);

    public void Dispose()
    {
        capture.Dispose();
        encoder?.Dispose();
    }
}
