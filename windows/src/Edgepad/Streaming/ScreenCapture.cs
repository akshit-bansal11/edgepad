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
/// One monitor through Windows.Graphics.Capture, pixels copied to system memory. Windows draws its yellow border round
/// the monitor while this lives, and delivers a frame only when the picture changes. Used from one thread.
/// </summary>
internal sealed class ScreenCapture : IDisposable
{
    private const DirectXPixelFormat Format = DirectXPixelFormat.B8G8R8A8UIntNormalized;
    private const int Buffers = 2;

    // d3dcommon.h D3D_DRIVER_TYPE_HARDWARE, d3d11.h D3D11_CREATE_DEVICE_BGRA_SUPPORT and D3D11_SDK_VERSION.
    private const int HardwareDriver = 1;
    private const uint BgraSupport = 0x20;
    private const uint SdkVersion = 7;
    private const uint NearestMonitor = 2;

    private static readonly Guid DxgiDevice = new("54ec77fa-1377-44e6-8c32-88fd5f44c84c");
    private static readonly Guid CaptureItem = new("79c3f95b-31f7-4ec2-a464-632ef5d30760");

    private readonly IDirect3DDevice device;
    private readonly Direct3D11CaptureFramePool pool;
    private readonly GraphicsCaptureSession session;
    private SizeInt32 size;
    private byte[] pixels = [];

    private ScreenCapture(IDirect3DDevice device, GraphicsCaptureItem item)
    {
        this.device = device;
        size = item.Size;
        pool = Direct3D11CaptureFramePool.CreateFreeThreaded(device, Format, Buffers, size);
        session = pool.CreateCaptureSession(item);
        session.StartCapture();
    }

    public static bool Supported => GraphicsCaptureSession.IsSupported();

    /// <summary>Starts capturing the monitor, or null when Windows will not.</summary>
    public static ScreenCapture? TryStart(Screen monitor)
    {
        try
        {
            var device = CreateDevice();
            var middle = new Point(monitor.Bounds.Left + (monitor.Bounds.Width / 2), monitor.Bounds.Top + (monitor.Bounds.Height / 2));
            var interop = GraphicsCaptureItem.As<IGraphicsCaptureItemInterop>();
            var abi = interop.CreateForMonitor(MonitorFromPoint(middle, NearestMonitor), CaptureItem);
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
            Log.Write($"Screen capture did not start: 0x{e.HResult:X8} {e.Message}");
            return null;
        }
    }

    /// <summary>
    /// The newest picture since the last call, as tightly packed BGRA; false when nothing changed. The array is reused by
    /// the next call.
    /// </summary>
    public bool TryLatest(out byte[] bgra, out int w, out int h)
    {
        (bgra, w, h) = (pixels, 0, 0);
        Direct3D11CaptureFrame? latest = null;
        while (pool.TryGetNextFrame() is { } next)
        {
            latest?.Dispose();
            latest = next;
        }

        if (latest is null)
        {
            return false;
        }

        using (latest)
        {
            var content = latest.ContentSize;
            if (content.Width != size.Width || content.Height != size.Height)
            {
                // A resolution change or a rotation: this frame is the old shape, the next one is right.
                size = content;
                pool.Recreate(device, Format, Buffers, size);
                return false;
            }

            using var bitmap = SoftwareBitmap.CreateCopyFromSurfaceAsync(latest.Surface).AsTask().GetAwaiter().GetResult();
            int stride;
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
            for (var row = 1; stride != w * 4 && row < h; row++)
            {
                Array.Copy(pixels, row * stride, pixels, row * w * 4, w * 4);
            }

            bgra = pixels;
            return true;
        }
    }

    public void Dispose()
    {
        session.Dispose();
        pool.Dispose();
        device.Dispose();
    }

    private static IDirect3DDevice CreateDevice()
    {
        D3D11CreateDevice(0, HardwareDriver, 0, BgraSupport, 0, 0, SdkVersion, out var direct3d, 0, 0);
        try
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
        finally
        {
            Marshal.Release(direct3d);
        }
    }

    [DllImport("d3d11.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern void D3D11CreateDevice(nint adapter, int driverType, nint software, uint flags, nint levels, uint levelCount, uint sdkVersion, out nint device, nint level, nint context);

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
