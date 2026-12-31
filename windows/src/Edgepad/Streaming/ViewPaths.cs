using System.Diagnostics;

namespace Edgepad.Streaming;

/// <summary>Decoded and drawn on the graphics card of one monitor; the picture never leaves it.</summary>
internal sealed class CardView(nint monitor, H264Decoder decoder, CardPicture card, int width, int height, Action presented) : IViewPath
{
    public bool OnCard => true;

    public nint Monitor => monitor;

    public double DecodeMs => decoder.DecodeMs;

    public double ConvertMs => decoder.ConvertMs - card.PresentMs;

    public double PresentMs => card.PresentMs;

    public bool Show(byte[] unit, long time100ns)
    {
        if (!decoder.Decode(unit, time100ns, width, height, (texture, slice, colour) => card.Show(texture, slice, width, height, colour)))
        {
            return false;
        }

        presented();
        return true;
    }

    public void Dispose()
    {
        // The decoder first: it holds the card's device.
        decoder.Dispose();
        card.Dispose();
    }
}

/// <summary>Decoded, copied to memory, turned into BGRA and painted by the processor.</summary>
internal sealed class ProcessorView(nint monitor, H264Decoder decoder, int width, int height, Action<byte[]> painted) : IViewPath
{
    private readonly int width = width;
    private readonly int height = height;
    private readonly byte[] bgra = new byte[width * height * 4];
    private readonly Stopwatch clock = new();

    public bool OnCard => false;

    public nint Monitor => monitor;

    public double DecodeMs => decoder.DecodeMs;

    public double ConvertMs => decoder.ConvertMs;

    /// <summary>The time the last picture took to hand to the window; the paint itself is the window's to say.</summary>
    public double PresentMs => clock.Elapsed.TotalMilliseconds;

    public bool Show(byte[] unit, long time100ns)
    {
        if (!decoder.Decode(unit, time100ns, width, height, bgra))
        {
            return false;
        }

        clock.Restart();
        painted(bgra);
        clock.Stop();
        return true;
    }

    public void Dispose()
    {
        decoder.Dispose();
        Array.Clear(bgra);
    }
}
