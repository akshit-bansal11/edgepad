using System.Runtime.InteropServices;
using System.Runtime.InteropServices.WindowsRuntime;
using Windows.Graphics;
using Windows.Graphics.Capture;
using Windows.Graphics.DirectX;
using Windows.Graphics.DirectX.Direct3D11;
using Windows.Graphics.Imaging;
using WinRT;

namespace Edgepad.Streaming;

/// <summary>
/// One monitor through Windows.Graphics.Capture, taken as a texture or copied to system memory. Windows draws its yellow border round
/// the monitor while this lives, and delivers a frame only when the picture changes. Used from one thread.
/// </summary>
internal sealed class ScreenCapture : IDisposable
{
    private const DirectXPixelFormat Format = DirectXPixelFormat.B8G8R8A8UIntNormalized;
    private const int Buffers = 3; // One held until it is wanted, two to arrive into.

    // d3dcommon.h D3D_DRIVER_TYPE_HARDWARE, d3d11.h D3D11_CREATE_DEVICE_BGRA_SUPPORT and D3D11_SDK_VERSION.
    private const int HardwareDriver = 1;
    private const uint BgraSupport = 0x20;
    private const uint SdkVersion = 7;
    private const uint NearestMonitor = 2;

    private static readonly Guid DxgiDevice = new("54ec77fa-1377-44e6-8c32-88fd5f44c84c");
    private static readonly Guid CaptureItem = new("79c3f95b-31f7-4ec2-a464-632ef5d30760");
    private static readonly Guid DxgiAccess = new("a9b3d012-3df2-4ee3-b8d1-8695f457d3c1");

    // IGraphicsCaptureSession5, Windows 11 24H2: MinUpdateInterval.
    private static readonly Guid PacedSession = new("67c0ea62-1f85-5061-925a-239be0ac09cb");

    private readonly IDirect3DDevice device;
    private readonly Direct3D11CaptureFramePool pool;
    private readonly GraphicsCaptureSession session;
    private SizeInt32 size;
    private byte[] pixels = [];
    private Direct3D11CaptureFrame? waiting;

    private ScreenCapture(IDirect3DDevice device, GraphicsCaptureItem item)
    {
        this.device = device;
        size = item.Size;
        pool = Direct3D11CaptureFramePool.CreateFreeThreaded(device, Format, Buffers, size);
        session = pool.CreateCaptureSession(item);
        AskEveryPicture(session);
        session.StartCapture();
    }

    public static bool Supported => GraphicsCaptureSession.IsSupported();

    public static nint MonitorOf(Screen monitor) =>
        MonitorFromPoint(new Point(monitor.Bounds.Left + (monitor.Bounds.Width / 2), monitor.Bounds.Top + (monitor.Bounds.Height / 2)), NearestMonitor);

    /// <summary>
    /// Starts capturing the monitor, or null when Windows will not. <paramref name="direct3d"/> is the ID3D11Device the
    /// pictures arrive on; zero makes one on the default card.
    /// </summary>
    public static ScreenCapture? TryStart(Screen monitor, nint direct3d = 0)
    {
        IDirect3DDevice? device = null;
        try
        {
            device = direct3d == 0 ? CreateDevice() : Projected(direct3d);
            var interop = GraphicsCaptureItem.As<IGraphicsCaptureItemInterop>();
            var abi = interop.CreateForMonitor(MonitorOf(monitor), CaptureItem);
            try
            {
                return new ScreenCapture(device, MarshalInspectable<GraphicsCaptureItem>.FromAbi(abi));
            }
            finally
            {
                Marshal.Release(abi);
            }
        }
        catch (Exception e)
        {
            // WinRT and COM report a refusal as whatever exception matches the HRESULT.
            device?.Dispose();
            Log.Write($"Screen capture did not start: 0x{e.HResult:X8} {e.Message}");
            return null;
        }
    }

    /// <summary>
    /// Keeps the newest picture that arrived, uncopied, so one nobody can take yet costs nothing; true when there is a
    /// new one.
    /// </summary>
    public bool Poll()
    {
        var arrived = false;
        while (pool.TryGetNextFrame() is { } next)
        {
            waiting?.Dispose();
            waiting = next;
            arrived = true;
        }

        if (!arrived)
        {
            return false;
        }

        var content = waiting!.ContentSize;
        if (content.Width != size.Width || content.Height != size.Height)
        {
            // A resolution change or a rotation: this frame is the old shape, the next one is right.
            size = content;
            waiting.Dispose();
            waiting = null;
            pool.Recreate(device, Format, Buffers, size);
            return false;
        }

        return true;
    }

    /// <summary>The waiting picture as BGRA in an array reused by the next call; false when none waits.</summary>
    public bool TryCopy(out byte[] bgra, out int stride, out int w, out int h)
    {
        (bgra, stride, w, h) = (pixels, 0, 0, 0);
        if (waiting is null)
        {
            return false;
        }

        using var frame = waiting;
        waiting = null;
        // The surface is its own reference to the texture and the device: left to the collector it keeps both past the view.
        using var surface = frame.Surface;
        using var bitmap = SoftwareBitmap.CreateCopyFromSurfaceAsync(surface).AsTask().GetAwaiter().GetResult();
        using (var locked = bitmap.LockBuffer(BitmapBufferAccessMode.Read))
        {
            stride = locked.GetPlaneDescription(0).Stride;
        }

        (w, h) = (bitmap.PixelWidth, bitmap.PixelHeight);
        if (pixels.Length < stride * h)
        {
            pixels = new byte[stride * h];
        }

        bitmap.CopyToBuffer(pixels.AsBuffer(0, stride * h));
        bgra = pixels;
        return true;
    }

    /// <summary>Lends the waiting picture's texture and size to <paramref name="take"/>; false when none waits.</summary>
    public unsafe bool TryTexture(Guid textureId, Action<nint, int, int> take)
    {
        if (waiting is null)
        {
            return false;
        }

        using var frame = waiting;
        waiting = null;
        using var surface = frame.Surface;
        var access = Com.Query(((IWinRTObject)surface).NativeObject.ThisPtr, DxgiAccess);
        try
        {
            nint texture = 0;
            // IDirect3DDxgiInterfaceAccess::GetInterface
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, Guid*, nint*, int>)Com.Method(access, 3))(access, &textureId, &texture));
            try
            {
                take(texture, size.Width, size.Height);
            }
            finally
            {
                Marshal.Release(texture);
            }
        }
        finally
        {
            Marshal.Release(access);
        }

        return true;
    }

    public void Dispose()
    {
        // Capture stops first, so nothing arrives into a pool on its way out.
        session.Dispose();
        waiting?.Dispose();
        pool.Dispose();
        device.Dispose();
    }

    // Every change of the screen is delivered, up to the monitor's own rate, and the caller paces; where Windows has no
    // such setting it delivers at a rate of its own.
    private static unsafe void AskEveryPicture(GraphicsCaptureSession session)
    {
        var id = PacedSession;
        if (Marshal.QueryInterface(((IWinRTObject)session).NativeObject.ThisPtr, in id, out var paced) < 0)
        {
            return;
        }

        // put_MinUpdateInterval, a TimeSpan of 100 ns ticks.
        _ = ((delegate* unmanaged<nint, long, int>)Com.Method(paced, 7))(paced, TimeSpan.TicksPerMillisecond);
        Marshal.Release(paced);
    }

    private static IDirect3DDevice CreateDevice()
    {
        D3D11CreateDevice(0, HardwareDriver, 0, BgraSupport, 0, 0, SdkVersion, out var direct3d, 0, 0);
        try
        {
            return Projected(direct3d);
        }
        finally
        {
            Marshal.Release(direct3d);
        }
    }

    private static IDirect3DDevice Projected(nint direct3d)
    {
        Marshal.ThrowExceptionForHR(Marshal.QueryInterface(direct3d, in DxgiDevice, out var dxgi));
        try
        {
            CreateDirect3D11DeviceFromDXGIDevice(dxgi, out var inspectable);
            try
            {
                return MarshalInterface<IDirect3DDevice>.FromAbi(inspectable);
            }
            finally
            {
                Marshal.Release(inspectable);
            }
        }
        finally
        {
            Marshal.Release(dxgi);
        }
    }

    [DllImport("d3d11.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    internal static extern void D3D11CreateDevice(nint adapter, int driverType, nint software, uint flags, nint levels, uint levelCount, uint sdkVersion, out nint device, nint level, nint context);

    [DllImport("d3d11.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern void CreateDirect3D11DeviceFromDXGIDevice(nint dxgiDevice, out nint graphicsDevice);

    [DllImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern nint MonitorFromPoint(Point point, uint flags);

    // Windows.Graphics.Capture.Interop.h, in vtable order.
    [ComImport, Guid("3628E81B-3CAC-4C60-B7F4-23CE0E0C3356"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IGraphicsCaptureItemInterop
    {
        nint CreateForWindow(nint window, in Guid iid);

        nint CreateForMonitor(nint monitor, in Guid iid);
    }
}
