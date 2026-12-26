using System.Diagnostics;
using System.Runtime.InteropServices;

namespace Edgepad.Streaming;

/// <summary>
/// Windows' H.264 decoder on the video card (DXVA through a D3D11 device manager), pictures copied to system memory as
/// BGRA, or handed over as the card's own texture. Used from one MTA thread only.
/// </summary>
internal sealed class H264Decoder : IDisposable
{
    // d3dcommon.h D3D_DRIVER_TYPE_HARDWARE; d3d11.h BGRA_SUPPORT with VIDEO_SUPPORT, and D3D11_SDK_VERSION.
    private const int HardwareDriver = 1;
    private const uint DeviceFlags = 0x20 | 0x800;
    private const uint SdkVersion = 7;

    // A 4096 side rounded up to the decoder's blocks.
    private const int MaxDecodedSide = 4112;
    private const int MaxOutputsPerInput = 8;

    private readonly bool hardware;
    private readonly GraphicsCard? card;
    private IMFActivate? activate;
    private IMFTransform? transform;
    private IMFDXGIDeviceManager? manager;
    private nint device;
    private int stride;
    private byte[] nv12 = [];

    // What the stream says of its colours; null where it says nothing.
    private uint? matrix;
    private uint? range;

    /// <summary>The last picture's layout and times, for the log.</summary>
    public int Stride => stride;

    public int Rows { get; private set; }

    public double DecodeMs { get; private set; }

    public double ConvertMs { get; private set; }

    private H264Decoder(bool hardware, GraphicsCard? card) => (this.hardware, this.card) = (hardware, card);

    /// <summary>
    /// A decoder for pictures of about this size, or null when this laptop cannot decode on its video card.
    /// <paramref name="software"/> decodes without one: for tests only.
    /// <paramref name="card"/> is the graphics card to decode on; without it, the default one.
    /// </summary>
    public static H264Decoder? TryCreate(int width, int height, bool software = false, GraphicsCard? card = null)
    {
        try
        {
            MediaFoundation.MFStartup(MediaFoundation.Version, MediaFoundation.StartupLite);
        }
        catch (Exception e) when (IsMediaError(e) || e is DllNotFoundException)
        {
            Log.Write($"Media Foundation did not start: {e.Message}");
            return null;
        }

        var decoder = new H264Decoder(!software, card);
        var started = false;
        try
        {
            decoder.Start(width, height);
            started = true;
            return decoder;
        }
        catch (Exception e) when (IsMediaError(e))
        {
            Log.Write($"The video decoder did not start: 0x{e.HResult:X8} {e.Message}");
            return null;
        }
        finally
        {
            // Whatever was thrown, nothing made on the way stays.
            if (!started)
            {
                decoder.Dispose();
            }
        }
    }

    /// <summary>
    /// Decodes one access unit; true when a picture of <paramref name="width"/> by <paramref name="height"/> was written
    /// to <paramref name="bgra"/>. A stream smaller than it claims throws.
    /// </summary>
    public bool Decode(byte[] unit, long time100ns, int width, int height, byte[] bgra) =>
        Run(unit, time100ns, buffer => Copy(buffer, width, height, bgra));

    /// <summary>
    /// The same, the picture left on the card: <paramref name="show"/> gets the decoder's texture, the slice in it and
    /// the stream's colours, and must be done with them when it returns. <see cref="ConvertMs"/> is its time.
    /// </summary>
    public bool Decode(byte[] unit, long time100ns, int width, int height, Action<nint, uint, ColourMatrix> show) =>
        Run(unit, time100ns, buffer => Hand(buffer, width, height, show));

    private bool Run(byte[] unit, long time100ns, Action<IMFMediaBuffer> take)
    {
        var clock = Stopwatch.StartNew();
        ConvertMs = 0;
        var sample = NewSample((uint)unit.Length, out var buffer);
        buffer.Lock(out var data, out _, out _);
        Marshal.Copy(unit, 0, data, unit.Length);
        buffer.Unlock();
        buffer.SetCurrentLength((uint)unit.Length);
        Marshal.ReleaseComObject(buffer);
        sample.SetSampleTime(time100ns);
        try
        {
            transform!.ProcessInput(0, sample, 0);
        }
        finally
        {
            Marshal.ReleaseComObject(sample);
        }

        var shown = false;
        for (var i = 0; i < MaxOutputsPerInput; i++)
        {
            var (more, picture) = Take(take);
            shown |= picture;
            if (!more)
            {
                break;
            }
        }

        DecodeMs = clock.Elapsed.TotalMilliseconds - ConvertMs;
        return shown;
    }

    public void Dispose()
    {
        if (transform is not null)
        {
            Marshal.ReleaseComObject(transform);
            transform = null;
        }

        if (activate is not null)
        {
            _ = activate.ShutdownObject();
            Marshal.ReleaseComObject(activate);
            activate = null;
        }

        if (manager is not null)
        {
            Marshal.ReleaseComObject(manager);
            manager = null;
        }

        if (device != 0)
        {
            Marshal.Release(device);
            device = 0;
        }

        _ = MediaFoundation.MFShutdown();
    }

    private static bool IsMediaError(Exception e) =>
        e is COMException or InvalidCastException or NotImplementedException or ArgumentException or UnauthorizedAccessException or InvalidOperationException or NotSupportedException;

    private static IMFSample NewSample(uint size, out IMFMediaBuffer buffer)
    {
        MediaFoundation.MFCreateMemoryBuffer(size, out buffer);
        MediaFoundation.MFCreateSample(out var sample);
        sample.AddBuffer(buffer);
        return sample;
    }

    private void Start(int width, int height)
    {
        var input = new RegisterTypeInfo { Major = MediaFoundation.MediaTypeVideo, Subtype = MediaFoundation.VideoFormatH264 };
        MediaFoundation.MFTEnumExByInput(MediaFoundation.CategoryVideoDecoder, MediaFoundation.EnumSync | MediaFoundation.EnumSortAndFilter, input, 0, out var list, out var count);
        for (var i = 0; i < count; i++)
        {
            var pointer = Marshal.ReadIntPtr(list, i * IntPtr.Size);
            if (activate is null)
            {
                activate = (IMFActivate)Marshal.GetObjectForIUnknown(pointer);
            }

            Marshal.Release(pointer);
        }

        Marshal.FreeCoTaskMem(list);
        if (activate is null)
        {
            throw new NotSupportedException("No H.264 decoder is listed");
        }

        activate.ActivateObject(typeof(IMFTransform).GUID, out var activated);
        transform = (IMFTransform)activated;

        if (transform.GetAttributes(out var attributes) >= 0 && attributes is not null)
        {
            attributes.SetUINT32(MediaFoundation.LowLatency, 1);
            var aware = attributes.GetUINT32(MediaFoundation.D3D11Aware, out var value) >= 0 && value != 0;
            Marshal.ReleaseComObject(attributes);
            if (hardware && !aware)
            {
                throw new NotSupportedException("The decoder cannot use the video card");
            }
        }

        if (hardware)
        {
            UseVideoCard();
        }

        MediaFoundation.MFCreateMediaType(out var type);
        type.SetGUID(MediaFoundation.MajorType, MediaFoundation.MediaTypeVideo);
        type.SetGUID(MediaFoundation.Subtype, MediaFoundation.VideoFormatH264);
        type.SetUINT64(MediaFoundation.FrameSize, ((ulong)(uint)width << 32) | (uint)height);
        transform.SetInputType(0, type, 0);
        Marshal.ReleaseComObject(type);
        SetOutput();
        transform.ProcessMessage(MediaFoundation.MessageBeginStreaming, 0);
        transform.ProcessMessage(MediaFoundation.MessageStartOfStream, 0);
    }

    private void UseVideoCard()
    {
        if (card is null)
        {
            ScreenCapture.D3D11CreateDevice(0, HardwareDriver, 0, DeviceFlags, 0, 0, SdkVersion, out device, 0, 0);
        }
        else
        {
            device = card.Device;
            _ = Marshal.AddRef(device);
        }

        var direct3d = Marshal.GetObjectForIUnknown(device);
        try
        {
            // The decoder calls the device from its own threads.
            _ = ((ID3D10Multithread)direct3d).SetMultithreadProtected(1);
            MediaFoundation.MFCreateDXGIDeviceManager(out var token, out var created);
            manager = created;
            manager.ResetDevice(direct3d, token);
        }
        finally
        {
            Marshal.ReleaseComObject(direct3d);
        }

        var pointer = Marshal.GetComInterfaceForObject<IMFDXGIDeviceManager, IMFDXGIDeviceManager>(manager);
        try
        {
            transform!.ProcessMessage(MediaFoundation.MessageSetD3DManager, (nuint)pointer);
        }
        finally
        {
            Marshal.Release(pointer);
        }
    }

    private static uint? Read(IMFMediaType type, Guid attribute) => type.GetUINT32(attribute, out var value) >= 0 ? value : null;

    private void SetOutput()
    {
        for (uint index = 0; transform!.GetOutputAvailableType(0, index, out var type) >= 0 && type is not null; index++)
        {
            try
            {
                if (type.GetGUID(MediaFoundation.Subtype, out var subtype) < 0 || subtype != MediaFoundation.VideoFormatNv12)
                {
                    continue;
                }

                transform.SetOutputType(0, type, 0);
                if (type.GetUINT64(MediaFoundation.FrameSize, out var size) < 0 || (size >> 32) is 0 or > MaxDecodedSide || (uint)size > MaxDecodedSide)
                {
                    throw new InvalidDataException("The video's size is out of range");
                }

                stride = (int)(size >> 32);
                (matrix, range) = (Read(type, MediaFoundation.YuvMatrix), Read(type, MediaFoundation.NominalRange));
                return;
            }
            finally
            {
                Marshal.ReleaseComObject(type);
            }
        }

        throw new NotSupportedException("The decoder offers no NV12 output");
    }

    // One ProcessOutput: whether to ask again, and whether a picture was written.
    private (bool More, bool Picture) Take(Action<IMFMediaBuffer> take)
    {
        transform!.GetOutputStreamInfo(0, out var info);
        var output = new OutputDataBuffer();
        IMFSample? ours = null;
        if ((info.Flags & (MediaFoundation.ProvidesSamples | MediaFoundation.CanProvideSamples)) == 0)
        {
            ours = NewSample(info.Size, out var room);
            Marshal.ReleaseComObject(room);
            output.Sample = Marshal.GetComInterfaceForObject<IMFSample, IMFSample>(ours);
        }

        try
        {
            var result = transform.ProcessOutput(0, 1, ref output, out _);
            if (result == MediaFoundation.NeedMoreInput)
            {
                return (false, false);
            }

            if (result == MediaFoundation.StreamChange)
            {
                SetOutput();
                return (true, false);
            }

            Marshal.ThrowExceptionForHR(result);
            var sample = (IMFSample)Marshal.GetObjectForIUnknown(output.Sample);
            sample.ConvertToContiguousBuffer(out var buffer);
            try
            {
                take(buffer);
            }
            finally
            {
                Marshal.ReleaseComObject(buffer);
                Marshal.ReleaseComObject(sample);
            }

            return (true, true);
        }
        finally
        {
            if (output.Sample != 0)
            {
                Marshal.Release(output.Sample);
            }

            if (output.Events != 0)
            {
                Marshal.Release(output.Events);
            }

            if (ours is not null)
            {
                Marshal.ReleaseComObject(ours);
            }
        }
    }

    private unsafe void Hand(IMFMediaBuffer buffer, int width, int height, Action<nint, uint, ColourMatrix> show)
    {
        var unknown = Marshal.GetIUnknownForObject(buffer);
        nint surface = 0;
        nint texture = 0;
        try
        {
            if (Marshal.QueryInterface(unknown, in MediaFoundation.DxgiBuffer, out surface) < 0)
            {
                throw new NotSupportedException("The video card does not decode this stream");
            }

            var wanted = MediaFoundation.Texture2D;
            uint slice = 0;
            // IMFDXGIBuffer::GetResource and GetSubresourceIndex
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, Guid*, nint*, int>)Com.Method(surface, 3))(surface, &wanted, &texture));
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, uint*, int>)Com.Method(surface, 4))(surface, &slice));

            // D3D11_TEXTURE2D_DESC starts with the width and the height. ID3D11Texture2D::GetDesc
            var description = stackalloc uint[11];
            ((delegate* unmanaged<nint, uint*, void>)Com.Method(texture, 10))(texture, description);
            if (width > description[0] || height > description[1])
            {
                throw new InvalidDataException("The video is smaller than it was announced");
            }

            var convert = Stopwatch.StartNew();
            show(texture, slice, ColourMatrix.Of(matrix, range, height));
            ConvertMs += convert.Elapsed.TotalMilliseconds;
        }
        finally
        {
            Com.Release(ref texture);
            Com.Release(ref surface);
            Marshal.Release(unknown);
        }
    }

    private void Copy(IMFMediaBuffer buffer, int width, int height, byte[] bgra)
    {
        if (hardware)
        {
            // A picture not on the video card means Windows fell back to decoding on the processor.
            var unknown = Marshal.GetIUnknownForObject(buffer);
            var onCard = Marshal.QueryInterface(unknown, in MediaFoundation.DxgiBuffer, out var surface) >= 0;
            Marshal.Release(unknown);
            if (!onCard)
            {
                throw new NotSupportedException("The video card does not decode this stream");
            }

            Marshal.Release(surface);
        }

        buffer.Lock(out var data, out _, out var length);
        try
        {
            if (nv12.Length < length)
            {
                nv12 = new byte[length];
            }

            Marshal.Copy(data, nv12, 0, (int)length);
        }
        finally
        {
            buffer.Unlock();
        }

        // Both planes are packed at the decoder's own height, which may be rounded up from the picture's.
        var rows = (int)(length / stride * 2 / 3);
        if (width > stride || height > rows)
        {
            throw new InvalidDataException("The video is smaller than it was announced");
        }

        Rows = rows;
        var convert = Stopwatch.StartNew();
        Nv12.ToBgra(nv12.AsSpan(0, (int)length), stride, rows, bgra, width, height, ColourMatrix.Of(matrix, range, height));
        ConvertMs += convert.Elapsed.TotalMilliseconds;
    }
}
