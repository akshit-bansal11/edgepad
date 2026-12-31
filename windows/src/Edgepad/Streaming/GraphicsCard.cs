using System.Runtime.InteropServices;

namespace Edgepad.Streaming;

// The little of DXGI and Direct3D 11 the screen stream calls, by vtable position: a call to a wrong slot is a crash, not
// an exception. The slots are those of dxgi.h and d3d11.h, IUnknown's three first.

/// <summary>Raw COM: the method at a slot of an interface pointer's table.</summary>
internal static unsafe class Com
{
    public static void* Method(nint self, int slot) => (*(void***)self)[slot];

    public static nint Query(nint self, Guid iid)
    {
        Marshal.ThrowExceptionForHR(Marshal.QueryInterface(self, in iid, out var found));
        return found;
    }

    public static void Release(ref nint pointer)
    {
        if (pointer != 0)
        {
            Marshal.Release(pointer);
            pointer = 0;
        }
    }
}

/// <summary>The graphics card that drives one monitor, with a device on it.</summary>
internal sealed unsafe partial class GraphicsCard : IDisposable
{
    private const int UnknownDriver = 0; // A device for a given adapter must name no driver type.
    private const uint BgraAndVideo = 0x20 | 0x800;
    private const uint SdkVersion = 7;

    private static readonly Guid Factory1 = new("770aae78-f26f-4dba-a829-253c83d1b387");
    private static readonly Guid Multithread = new("9B7E4E00-342C-4106-A19F-4F2704F689F0");

    private nint device;
    private nint context;

    private GraphicsCard(long luid, nint adapter)
    {
        Luid = luid;
        ScreenCapture.D3D11CreateDevice(adapter, UnknownDriver, 0, BgraAndVideo, 0, 0, SdkVersion, out device, 0, 0);

        // The encoder calls the device from its own threads.
        var guarded = Com.Query(device, Multithread);
        _ = ((delegate* unmanaged<nint, int, int>)Com.Method(guarded, 5))(guarded, 1);
        Com.Release(ref guarded);

        nint immediate = 0;
        ((delegate* unmanaged<nint, nint*, void>)Com.Method(device, 40))(device, &immediate); // GetImmediateContext
        context = immediate;
    }

    public long Luid { get; }

    public nint Device => device;

    public nint Context => context;

    /// <summary>Which of the adapters drives the monitor, or -1: each adapter as the monitors of its outputs.</summary>
    internal static int Driving(IReadOnlyList<IReadOnlyList<nint>> adapters, nint monitor)
    {
        for (var i = 0; i < adapters.Count; i++)
        {
            if (adapters[i].Contains(monitor))
            {
                return i;
            }
        }

        return -1;
    }

    /// <summary>The card of this monitor; throws when none says it drives it.</summary>
    public static GraphicsCard For(nint monitor)
    {
        var adapters = new List<(nint Pointer, long Luid)>();
        var monitors = new List<IReadOnlyList<nint>>();
        nint factory = 0;
        try
        {
            CreateDXGIFactory1(Factory1, out factory);
            for (uint i = 0; ; i++)
            {
                nint adapter = 0;
                // IDXGIFactory1::EnumAdapters1
                if (((delegate* unmanaged<nint, uint, nint*, int>)Com.Method(factory, 12))(factory, i, &adapter) < 0)
                {
                    break;
                }

                AdapterDescription description;
                // IDXGIAdapter1::GetDesc1
                Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, AdapterDescription*, int>)Com.Method(adapter, 10))(adapter, &description));
                adapters.Add((adapter, description.Luid));
                monitors.Add(Outputs(adapter));
            }

            var found = Driving(monitors, monitor);
            if (found < 0)
            {
                throw new InvalidOperationException("No graphics card says that it drives the monitor");
            }

            return new GraphicsCard(adapters[found].Luid, adapters[found].Pointer);
        }
        finally
        {
            foreach (var (pointer, _) in adapters)
            {
                Marshal.Release(pointer);
            }

            Com.Release(ref factory);
        }
    }

    public void Dispose()
    {
        Com.Release(ref context);
        Com.Release(ref device);
    }

    private static List<nint> Outputs(nint adapter)
    {
        var monitors = new List<nint>();
        for (uint i = 0; ; i++)
        {
            nint output = 0;
            // IDXGIAdapter::EnumOutputs
            if (((delegate* unmanaged<nint, uint, nint*, int>)Com.Method(adapter, 7))(adapter, i, &output) < 0)
            {
                return monitors;
            }

            OutputDescription description;
            // IDXGIOutput::GetDesc
            var result = ((delegate* unmanaged<nint, OutputDescription*, int>)Com.Method(output, 7))(output, &description);
            Com.Release(ref output);
            if (result >= 0)
            {
                monitors.Add(description.Monitor);
            }
        }
    }

    [LibraryImport("dxgi.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial int CreateDXGIFactory1(in Guid iid, out nint factory);

    // DXGI_ADAPTER_DESC1, of which the LUID is read.
    [StructLayout(LayoutKind.Sequential)]
    private struct AdapterDescription
    {
        public fixed ushort Name[128];
        public uint Vendor;
        public uint Device;
        public uint SubSystem;
        public uint Revision;
        public nuint VideoMemory;
        public nuint SystemMemory;
        public nuint SharedMemory;
        public long Luid;
        public uint Flags;
    }

    // DXGI_OUTPUT_DESC.
    [StructLayout(LayoutKind.Sequential)]
    private struct OutputDescription
    {
        public fixed ushort Name[32];
        public int Left;
        public int Top;
        public int Right;
        public int Bottom;
        public int Attached;
        public int Rotation;
        public nint Monitor;
    }
}

/// <summary>
/// A captured texture scaled and turned into NV12 by the card's video processor, into one of a few textures used in turn:
/// the picture never leaves the card. It keeps a copy of the newest picture, so it can be made again. One thread.
/// </summary>
internal sealed unsafe class VideoConverter : IDisposable
{
    private const int Targets = 4;
    private const uint Bgra = 87; // DXGI_FORMAT_B8G8R8A8_UNORM
    private const uint Nv12Format = 103; // DXGI_FORMAT_NV12
    private const uint RenderTarget = 0x20;
    private const uint Texture2D = 1; // D3D11_VPIV_DIMENSION_TEXTURE2D and D3D11_VPOV_DIMENSION_TEXTURE2D

    private static readonly Guid VideoDeviceId = new("10ec4d5b-975a-4689-b9e4-d0aac30fe333");
    private static readonly Guid VideoContextId = new("61f21c45-3c0e-4a74-9cea-67100d9ad5e4");

    private readonly GraphicsCard card;
    private readonly nint[] textures = new nint[Targets];
    private readonly nint[] views = new nint[Targets];
    private nint videoDevice;
    private nint videoContext;
    private nint enumerator;
    private nint processor;
    private nint source;
    private nint sourceView;
    private int next;

    public VideoConverter(GraphicsCard card, int inWidth, int inHeight, int outWidth, int outHeight, int fps)
    {
        this.card = card;
        try
        {
            Build(inWidth, inHeight, outWidth, outHeight, fps);
        }
        catch
        {
            Dispose();
            throw;
        }
    }

    /// <summary>The texture the captured picture is copied into, of the capture's own size.</summary>
    public nint Source => source;

    /// <summary>The newest picture as NV12, in a texture no picture still with the encoder is in.</summary>
    public nint Convert()
    {
        var at = next;
        next = (next + 1) % Targets;
        var stream = new ProcessorStream { Enable = 1, Input = sourceView };
        // ID3D11VideoContext::VideoProcessorBlt
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, nint, uint, uint, ProcessorStream*, int>)Com.Method(videoContext, 53))(videoContext, processor, views[at], 0, 1, &stream));
        return textures[at];
    }

    public void Dispose()
    {
        for (var i = 0; i < Targets; i++)
        {
            Com.Release(ref views[i]);
            Com.Release(ref textures[i]);
        }

        Com.Release(ref sourceView);
        Com.Release(ref source);
        Com.Release(ref processor);
        Com.Release(ref enumerator);
        Com.Release(ref videoContext);
        Com.Release(ref videoDevice);
    }

    private void Build(int inWidth, int inHeight, int outWidth, int outHeight, int fps)
    {
        videoDevice = Com.Query(card.Device, VideoDeviceId);
        videoContext = Com.Query(card.Context, VideoContextId);

        var content = new ContentDescription
        {
            InputRate = (uint)fps,
            InputRateOver = 1,
            InputWidth = (uint)inWidth,
            InputHeight = (uint)inHeight,
            OutputRate = (uint)fps,
            OutputRateOver = 1,
            OutputWidth = (uint)outWidth,
            OutputHeight = (uint)outHeight,
        };
        nint made = 0;
        // ID3D11VideoDevice::CreateVideoProcessorEnumerator, then CreateVideoProcessor
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, ContentDescription*, nint*, int>)Com.Method(videoDevice, 10))(videoDevice, &content, &made));
        enumerator = made;
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, uint, nint*, int>)Com.Method(videoDevice, 4))(videoDevice, enumerator, 0, &made));
        processor = made;

        source = Texture(inWidth, inHeight, Bgra);
        var input = new InputViewDescription { Dimension = Texture2D };
        // CreateVideoProcessorInputView
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, nint, InputViewDescription*, nint*, int>)Com.Method(videoDevice, 8))(videoDevice, source, enumerator, &input, &made));
        sourceView = made;

        var output = new OutputViewDescription { Dimension = Texture2D };
        for (var i = 0; i < Targets; i++)
        {
            textures[i] = Texture(outWidth, outHeight, Nv12Format);
            // CreateVideoProcessorOutputView
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, nint, OutputViewDescription*, nint*, int>)Com.Method(videoDevice, 9))(videoDevice, textures[i], enumerator, &output, &made));
            views[i] = made;
        }

        // Full-range RGB in; limited NV12 out, in the matrix the encoder is told (bit 2 is BT.709, bits 4-5 the range).
        var rgb = 0u;
        var yuv = (outHeight >= 720 ? 1u << 2 : 0u) | (1u << 4);
        // SetOutputColorSpace, SetStreamFrameFormat (progressive), SetStreamColorSpace, SetStreamAutoProcessingMode (off)
        ((delegate* unmanaged<nint, nint, uint*, void>)Com.Method(videoContext, 15))(videoContext, processor, &yuv);
        ((delegate* unmanaged<nint, nint, uint, uint, void>)Com.Method(videoContext, 27))(videoContext, processor, 0, 0);
        ((delegate* unmanaged<nint, nint, uint, uint*, void>)Com.Method(videoContext, 28))(videoContext, processor, 0, &rgb);
        ((delegate* unmanaged<nint, nint, uint, int, void>)Com.Method(videoContext, 37))(videoContext, processor, 0, 0);
    }

    private nint Texture(int width, int height, uint format)
    {
        var description = new TextureDescription
        {
            Width = (uint)width,
            Height = (uint)height,
            MipLevels = 1,
            ArraySize = 1,
            Format = format,
            SampleCount = 1,
            BindFlags = RenderTarget,
        };
        nint texture = 0;
        // ID3D11Device::CreateTexture2D
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, TextureDescription*, nint, nint*, int>)Com.Method(card.Device, 5))(card.Device, &description, 0, &texture));
        return texture;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct TextureDescription
    {
        public uint Width;
        public uint Height;
        public uint MipLevels;
        public uint ArraySize;
        public uint Format;
        public uint SampleCount;
        public uint SampleQuality;
        public uint Usage;
        public uint BindFlags;
        public uint CpuAccess;
        public uint Misc;
    }

    // D3D11_VIDEO_PROCESSOR_CONTENT_DESC; frame format 0 is progressive, usage 0 is playback normal.
    [StructLayout(LayoutKind.Sequential)]
    private struct ContentDescription
    {
        public uint FrameFormat;
        public uint InputRate;
        public uint InputRateOver;
        public uint InputWidth;
        public uint InputHeight;
        public uint OutputRate;
        public uint OutputRateOver;
        public uint OutputWidth;
        public uint OutputHeight;
        public uint Usage;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct InputViewDescription
    {
        public uint FourCc;
        public uint Dimension;
        public uint MipSlice;
        public uint ArraySlice;
    }

    // The union's largest member is three words.
    [StructLayout(LayoutKind.Sequential)]
    private struct OutputViewDescription
    {
        public uint Dimension;
        public uint MipSlice;
        public uint FirstArraySlice;
        public uint ArraySize;
    }

    // D3D11_VIDEO_PROCESSOR_STREAM: no past or future pictures.
    [StructLayout(LayoutKind.Sequential)]
    private struct ProcessorStream
    {
        public int Enable;
        public uint OutputIndex;
        public uint InputFrameOrField;
        public uint PastFrames;
        public uint FutureFrames;
        public nint PastSurfaces;
        public nint Input;
        public nint FutureSurfaces;
        public nint PastSurfacesRight;
        public nint InputRight;
        public nint FutureSurfacesRight;
    }
}
