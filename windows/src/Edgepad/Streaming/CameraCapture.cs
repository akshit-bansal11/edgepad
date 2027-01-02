using System.Runtime.InteropServices;
using Edgepad.Protocol;

namespace Edgepad.Streaming;

/// <summary>A picture format a camera offers.</summary>
internal readonly record struct CameraFormat(int Width, int Height, double Fps, bool Nv12);

/// <summary>Which camera and which of its formats, apart from Media Foundation so that they can be tested.</summary>
internal static class CameraChoice
{
    /// <summary>Edgepad's own virtual camera shows a phone: opening it would show the phone itself.</summary>
    public const string Own = "Edgepad Camera";

    /// <summary>The first camera Windows lists, its default, that is not Edgepad's own; -1 for none.</summary>
    public static int Camera(IReadOnlyList<string> names)
    {
        for (var i = 0; i < names.Count; i++)
        {
            if (!names[i].Contains(Own, StringComparison.OrdinalIgnoreCase))
            {
                return i;
            }
        }

        return -1;
    }

    /// <summary>
    /// The largest format inside 1920x1080 at 15 pictures a second or more, NV12 before others, then the rate nearest
    /// 30; with none inside, the smallest, which is scaled down. -1 for no formats.
    /// </summary>
    public static int Format(IReadOnlyList<CameraFormat> formats) =>
        formats.Count == 0 ? -1 : Enumerable.Range(0, formats.Count)
            .OrderByDescending(i => formats[i].Fps >= 15)
            .ThenByDescending(i => Inside(formats[i]))
            .ThenByDescending(i => Inside(formats[i]) ? Area(formats[i]) : -Area(formats[i]))
            .ThenByDescending(i => formats[i].Nv12)
            .ThenBy(i => Math.Abs(formats[i].Fps - 30))
            .First();

    /// <summary>The reason a Media Foundation failure stands for.</summary>
    public static MediaCode Reason(int hresult) => unchecked((uint)hresult) switch
    {
        0x80070005 => MediaCode.Denied, // E_ACCESSDENIED: Windows' camera privacy settings.
        0xC00D3EA2 => MediaCode.NoCamera, // MF_E_VIDEO_RECORDING_DEVICE_INVALIDATED: removed.
        0xC00D3EA3 or 0xC00D3704 or 0x80070020 or 0x800700AA => MediaCode.Busy, // Taken by another program.
        _ => MediaCode.Failed,
    };

    private static bool Inside(CameraFormat f) => f.Width <= 1920 && f.Height <= 1080;

    private static int Area(CameraFormat f) => f.Width * f.Height;
}

/// <summary>
/// The default camera through a Media Foundation source reader, as NV12 at the fitted size. A thread of its own reads;
/// only the newest picture is kept. Disposing shuts the camera down at once.
/// </summary>
internal sealed class CameraCapture : ICamera
{
    private const uint FirstVideoStream = 0xFFFFFFFC;
    private const uint EndOrError = 0x1 | 0x2;

    private static readonly Guid SourceType = new("c60ac5fe-252a-478f-a0ef-bc8fa5f7cad3");
    private static readonly Guid VideoCapture = new("8ac3587a-4ae7-42d8-99e0-0a6013eef90f");
    private static readonly Guid DeviceName = new("60d0e559-52f8-4fa2-bbce-acdb34a8ec01");
    private static readonly Guid AdvancedProcessing = new("0f81da2c-b537-4672-a8b2-a681b17307a3");
    private static readonly Guid MediaSource = new("279a808d-aec7-40c8-9c6b-a6b492c78a66");

    private readonly IMFActivate device;
    private readonly IMFSourceReader reader;
    private readonly Thread thread;
    private byte[]? latest;
    private volatile CameraUnavailableException? fault;
    private volatile bool closed;

    private CameraCapture(IMFActivate device, IMFSourceReader reader, int width, int height)
    {
        (this.device, this.reader, Width, Height) = (device, reader, width, height);
        thread = new Thread(Read) { IsBackground = true, Name = "edgepad-camera-read" };
        thread.SetApartmentState(ApartmentState.MTA);
        thread.Start();
    }

    public int Width { get; }

    public int Height { get; }

    /// <summary>Whether this laptop has a camera a phone could be shown. Opens nothing.</summary>
    public static bool Present()
    {
        try
        {
            MediaFoundation.MFStartup(MediaFoundation.Version, MediaFoundation.StartupLite);
            try
            {
                var found = Find();
                if (found is not null)
                {
                    Marshal.ReleaseComObject(found);
                }

                return found is not null;
            }
            finally
            {
                _ = MediaFoundation.MFShutdown();
            }
        }
        catch (Exception e)
        {
            Log.Write($"The cameras could not be listed: {e.Message}");
            return false;
        }
    }

    public static ICamera Open(int maxWidth, int maxHeight)
    {
        IMFActivate? device = null;
        var started = false;
        try
        {
            MediaFoundation.MFStartup(MediaFoundation.Version, MediaFoundation.StartupLite);
            started = true;
            device = Find() ?? throw new CameraUnavailableException(MediaCode.NoCamera, "there is no camera");
            device.ActivateObject(MediaSource, out var source);

            MFCreateAttributes(out var options, 1);
            options.SetUINT32(AdvancedProcessing, 1);
            MFCreateSourceReaderFromMediaSource(source, options, out var reader);
            Marshal.ReleaseComObject(options);

            var (width, height) = Choose(reader, maxWidth, maxHeight);
            return new CameraCapture(device, reader, width, height);
        }
        catch (Exception e)
        {
            if (device is not null)
            {
                _ = device.ShutdownObject();
                Marshal.ReleaseComObject(device);
            }

            if (started)
            {
                _ = MediaFoundation.MFShutdown();
            }

            throw e as CameraUnavailableException ?? new CameraUnavailableException(CameraChoice.Reason(e.HResult), e.Message);
        }
    }

    public byte[]? Take() => fault is { } why ? throw why : Interlocked.Exchange(ref latest, null);

    public void Dispose()
    {
        if (closed)
        {
            return;
        }

        closed = true;

        // Turns the camera off and fails a read in flight.
        _ = device.ShutdownObject();
        if (thread.Join(TimeSpan.FromSeconds(1)))
        {
            Marshal.ReleaseComObject(reader);
            Marshal.ReleaseComObject(device);
            _ = MediaFoundation.MFShutdown();
        }
    }

    private static IMFActivate? Find()
    {
        MFCreateAttributes(out var wanted, 1);
        wanted.SetGUID(SourceType, VideoCapture);
        MFEnumDeviceSources(wanted, out var list, out var count);
        Marshal.ReleaseComObject(wanted);

        var devices = new List<IMFActivate>();
        var names = new List<string>();
        for (var i = 0; i < count; i++)
        {
            var pointer = Marshal.ReadIntPtr(list, i * IntPtr.Size);
            var found = (IMFActivate)Marshal.GetObjectForIUnknown(pointer);
            Marshal.Release(pointer);
            devices.Add(found);

            var name = "";
            if (found.GetAllocatedString(DeviceName, out var text, out _) >= 0)
            {
                name = Marshal.PtrToStringUni(text) ?? "";
                Marshal.FreeCoTaskMem(text);
            }

            names.Add(name);
        }

        Marshal.FreeCoTaskMem(list);
        var chosen = CameraChoice.Camera(names);
        for (var i = 0; i < devices.Count; i++)
        {
            if (i != chosen)
            {
                Marshal.ReleaseComObject(devices[i]);
            }
        }

        return chosen < 0 ? null : devices[chosen];
    }

    // The camera's own format first, then NV12 at the size to send: the reader converts and scales what differs.
    private static (int Width, int Height) Choose(IMFSourceReader reader, int maxWidth, int maxHeight)
    {
        var types = new List<IMFMediaType>();
        var formats = new List<CameraFormat>();
        for (uint i = 0; reader.GetNativeMediaType(FirstVideoStream, i, out var type) >= 0 && type is not null; i++)
        {
            type.GetUINT64(MediaFoundation.FrameSize, out var size);
            type.GetUINT64(MediaFoundation.FrameRate, out var rate);
            type.GetGUID(MediaFoundation.Subtype, out var subtype);
            var fps = (uint)rate == 0 ? 0 : (double)(rate >> 32) / (uint)rate;
            types.Add(type);
            formats.Add(new CameraFormat((int)(size >> 32), (int)(uint)size, fps, subtype == MediaFoundation.VideoFormatNv12));
        }

        var best = CameraChoice.Format(formats);
        if (best < 0)
        {
            throw new CameraUnavailableException(MediaCode.Failed, "the camera offers no picture format");
        }

        reader.SetCurrentMediaType(FirstVideoStream, 0, types[best]);
        types.ForEach(type => Marshal.ReleaseComObject(type));

        var (width, height) = FrameFit.Fit(formats[best].Width, formats[best].Height, maxWidth, maxHeight);
        MediaFoundation.MFCreateMediaType(out var output);
        output.SetGUID(MediaFoundation.MajorType, MediaFoundation.MediaTypeVideo);
        output.SetGUID(MediaFoundation.Subtype, MediaFoundation.VideoFormatNv12);
        output.SetUINT64(MediaFoundation.FrameSize, ((ulong)width << 32) | (uint)height);
        reader.SetCurrentMediaType(FirstVideoStream, 0, output);
        Marshal.ReleaseComObject(output);
        return (width, height);
    }

    private void Read()
    {
        try
        {
            while (!closed)
            {
                reader.ReadSample(FirstVideoStream, 0, out _, out var flags, out _, out var sample);
                if ((flags & EndOrError) != 0)
                {
                    throw new CameraUnavailableException(MediaCode.NoCamera, "the camera's stream ended");
                }

                if (sample is null)
                {
                    continue;
                }

                try
                {
                    Interlocked.Exchange(ref latest, Copy(sample));
                }
                finally
                {
                    Marshal.ReleaseComObject(sample);
                }
            }
        }
        catch (Exception e)
        {
            // A thread of its own; after Dispose the failure is the closing itself.
            if (!closed)
            {
                fault = e as CameraUnavailableException ?? new CameraUnavailableException(CameraChoice.Reason(e.HResult), e.Message);
            }
        }
    }

    // Rows may be padded below the picture, so the chroma plane starts where the buffer says, not at the height.
    private byte[] Copy(IMFSample sample)
    {
        sample.ConvertToContiguousBuffer(out var buffer);
        try
        {
            buffer.Lock(out var data, out _, out var length);
            try
            {
                var rows = (int)(length * 2 / 3 / Width);
                if (rows < Height)
                {
                    throw new CameraUnavailableException(MediaCode.Failed, $"a picture of {length} bytes is too small");
                }

                var picture = new byte[Width * Height * 3 / 2];
                Marshal.Copy(data, picture, 0, Width * Height);
                Marshal.Copy(data + (Width * rows), picture, Width * Height, Width * Height / 2);
                return picture;
            }
            finally
            {
                buffer.Unlock();
            }
        }
        finally
        {
            Marshal.ReleaseComObject(buffer);
        }
    }

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern void MFCreateAttributes(out IMFAttributes attributes, uint size);

    [DllImport("mf.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern void MFEnumDeviceSources(IMFAttributes attributes, out nint activates, out uint count);

    [DllImport("mfreadwrite.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern void MFCreateSourceReaderFromMediaSource(
        [MarshalAs(UnmanagedType.IUnknown)] object source, IMFAttributes attributes, out IMFSourceReader reader);
}

// In the vtable order of mfreadwrite.h, as the interfaces in MediaFoundation.cs are.
[ComImport, Guid("70ae66f2-c809-4e4f-8915-bdcb406b7993"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFSourceReader
{
    void GetStreamSelection();
    void SetStreamSelection();
    [PreserveSig] int GetNativeMediaType(uint stream, uint index, out IMFMediaType? type);
    void GetCurrentMediaType();
    void SetCurrentMediaType(uint stream, nint reserved, IMFMediaType type);
    void SetCurrentPosition();
    void ReadSample(uint stream, uint control, out uint actualStream, out uint flags, out long timestamp, out IMFSample? sample);
    void Flush();
    void GetServiceForStream();
    void GetPresentationAttribute();
}
