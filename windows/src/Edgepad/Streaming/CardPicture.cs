using System.Diagnostics;
using System.Drawing.Imaging;
using System.Runtime.InteropServices;
using Edgepad.Ui;

namespace Edgepad.Streaming;

/// <summary>
/// A decoded picture shown from the graphics card: copied off the decoder's texture, then turned into BGRA, scaled and
/// letterboxed by the card's video processor straight into a flip-model swap chain of one window. The newest picture
/// wins and nothing queues. Raw COM by vtable position, as in GraphicsCard. Any thread but the window's, one at a time.
/// </summary>
internal sealed unsafe partial class CardPicture : IDisposable
{
    private const uint Bgra = 87; // DXGI_FORMAT_B8G8R8A8_UNORM
    private const uint Nv12Format = 103; // DXGI_FORMAT_NV12
    private const uint RenderTarget = 0x20; // D3D11_BIND_RENDER_TARGET, DXGI_USAGE_RENDER_TARGET_OUTPUT
    private const uint Texture2D = 1; // D3D11_VPIV_DIMENSION_TEXTURE2D and D3D11_VPOV_DIMENSION_TEXTURE2D
    private const uint FlipDiscard = 4; // DXGI_SWAP_EFFECT_FLIP_DISCARD
    private const uint Waitable = 64; // DXGI_SWAP_CHAIN_FLAG_FRAME_LATENCY_WAITABLE_OBJECT
    private const uint Patience = 100; // ms: one refresh is far less; a hidden window may never signal.
    private const uint Staging = 3; // D3D11_USAGE_STAGING
    private const uint CpuRead = 0x20000; // D3D11_CPU_ACCESS_READ
    private const uint MapRead = 1; // D3D11_MAP_READ

    private static readonly Guid DxgiDeviceId = new("54ec77fa-1377-44e6-8c32-88fd5f44c84c");
    private static readonly Guid Factory2Id = new("50c83a1c-e072-4c48-87b0-3630fa36a6d0");
    private static readonly Guid SwapChain2Id = new("a8be2ac4-199f-4946-b331-79599fb98de7");
    private static readonly Guid Texture2DId = new("6f15aaf2-d208-4e89-9ab4-489535d34f9c");
    private static readonly Guid VideoDeviceId = new("10ec4d5b-975a-4689-b9e4-d0aac30fe333");
    private static readonly Guid VideoContextId = new("61f21c45-3c0e-4a74-9cea-67100d9ad5e4");

    private readonly Lock gate = new();
    private readonly nint window;
    private bool disposed;
    private nint swapChain;
    private nint waitable;
    private nint videoDevice;
    private nint videoContext;
    private nint enumerator;
    private nint processor;
    private nint kept;
    private nint keptView;
    private Size picture;
    private Size target;
    private ColourMatrix colour;

    /// <summary>Takes the card of <paramref name="monitor"/> for the window <paramref name="window"/>; throws when it cannot.</summary>
    public CardPicture(nint window, nint monitor)
    {
        this.window = window;
        Card = GraphicsCard.For(monitor);
        try
        {
            videoDevice = Com.Query(Card.Device, VideoDeviceId);
            videoContext = Com.Query(Card.Context, VideoContextId);
        }
        catch
        {
            Dispose();
            throw;
        }
    }

    public GraphicsCard Card { get; }

    /// <summary>The time the last <see cref="Show"/> spent waiting for the screen and presenting.</summary>
    public double PresentMs { get; private set; }

    /// <summary>Copies the decoder's picture and presents it; the texture is free again when this returns.</summary>
    public void Show(nint texture, uint slice, int width, int height, ColourMatrix colours)
    {
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            if (kept == 0 || picture != new Size(width, height))
            {
                DropProcessor();
                Com.Release(ref kept);
                picture = new Size(width, height);
                kept = Texture(width, height);
            }

            colour = colours;
            var box = new Box { Right = (uint)width, Bottom = (uint)height, Back = 1 };
            // ID3D11DeviceContext::CopySubresourceRegion
            ((delegate* unmanaged<nint, nint, uint, uint, uint, uint, nint, uint, Box*, void>)Com.Method(Card.Context, 46))(Card.Context, kept, 0, 0, 0, 0, texture, slice, &box);
            Draw();
        }
    }

    /// <summary>The newest picture at its own size, read back from the card; null when there is none.</summary>
    public Bitmap? Snapshot()
    {
        lock (gate)
        {
            if (disposed || kept == 0)
            {
                return null;
            }

            var staging = Texture(picture.Width, picture.Height, Staging, bind: 0, CpuRead);
            try
            {
                // ID3D11DeviceContext::CopyResource
                ((delegate* unmanaged<nint, nint, nint, void>)Com.Method(Card.Context, 47))(Card.Context, staging, kept);
                var mapped = default(Mapped);
                // ID3D11DeviceContext::Map for reading, and Unmap
                Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, uint, uint, uint, Mapped*, int>)Com.Method(Card.Context, 14))(Card.Context, staging, 0, MapRead, 0, &mapped));
                try
                {
                    var pitch = (int)mapped.RowPitch;
                    var bgra = new byte[picture.Width * picture.Height * 4];
                    var nv12 = new ReadOnlySpan<byte>((void*)mapped.Data, pitch * picture.Height * 3 / 2);
                    Nv12.ToBgra(nv12, pitch, picture.Height, bgra, picture.Width, picture.Height, colour);
                    var shot = new Bitmap(picture.Width, picture.Height, PixelFormat.Format32bppRgb);
                    var bits = shot.LockBits(new Rectangle(Point.Empty, picture), ImageLockMode.WriteOnly, shot.PixelFormat);
                    Marshal.Copy(bgra, 0, bits.Scan0, bgra.Length);
                    shot.UnlockBits(bits);
                    return shot;
                }
                finally
                {
                    ((delegate* unmanaged<nint, nint, uint, void>)Com.Method(Card.Context, 15))(Card.Context, staging, 0);
                }
            }
            finally
            {
                Com.Release(ref staging);
            }
        }
    }

    /// <summary>Presents the newest picture again, for a window whose size changed with nothing new to show.</summary>
    public void Redraw()
    {
        lock (gate)
        {
            if (disposed || kept == 0)
            {
                return;
            }

            try
            {
                Draw();
            }
            catch (Exception e)
            {
                // Drivers report a refusal as whatever exception matches the HRESULT; the next picture finds it again.
                Log.Write($"The picture was not drawn again: 0x{e.HResult:X8} {e.Message}");
            }
        }
    }

    public void Dispose()
    {
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            disposed = true;
            DropProcessor();
            Com.Release(ref kept);
            Com.Release(ref videoContext);
            Com.Release(ref videoDevice);
            if (waitable != 0)
            {
                _ = CloseHandle(waitable);
                waitable = 0;
            }

            Com.Release(ref swapChain);
            if (Card.Context != 0)
            {
                // ID3D11DeviceContext::ClearState and Flush: the swap chain goes now, not some time later.
                ((delegate* unmanaged<nint, void>)Com.Method(Card.Context, 110))(Card.Context);
                ((delegate* unmanaged<nint, void>)Com.Method(Card.Context, 111))(Card.Context);
            }

            Card.Dispose();
        }
    }

    private void DropProcessor()
    {
        Com.Release(ref keptView);
        Com.Release(ref processor);
        Com.Release(ref enumerator);
    }

    private void Draw()
    {
        PresentMs = 0;
        // A minimised window has no room: nothing is drawn.
        if (!GetClientRect(window, out var client) || client.Right <= 0 || client.Bottom <= 0)
        {
            return;
        }

        var size = new Size(client.Right, client.Bottom);
        if (swapChain == 0)
        {
            MakeSwapChain(size);
            target = size;
        }
        else if (size != target)
        {
            DropProcessor();
            // IDXGISwapChain::ResizeBuffers
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, uint, uint, uint, uint, uint, int>)Com.Method(swapChain, 13))(swapChain, 0, (uint)size.Width, (uint)size.Height, 0, Waitable));
            target = size;
        }

        if (processor == 0)
        {
            MakeProcessor();
        }

        var clock = Stopwatch.StartNew();
        _ = WaitForSingleObject(waitable, Patience);
        var waited = clock.Elapsed.TotalMilliseconds;
        Blit();
        clock.Restart();
        // Sync interval 0 without the tearing flag: the compositor shows the newest at its next refresh, whole.
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, uint, uint, int>)Com.Method(swapChain, 8))(swapChain, 0, 0));
        PresentMs = waited + clock.Elapsed.TotalMilliseconds;
    }

    private void MakeSwapChain(Size size)
    {
        nint dxgi = 0;
        nint adapter = 0;
        nint factory = 0;
        nint made = 0;
        try
        {
            dxgi = Com.Query(Card.Device, DxgiDeviceId);
            // IDXGIDevice::GetAdapter, then IDXGIObject::GetParent
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint*, int>)Com.Method(dxgi, 7))(dxgi, &adapter));
            var wanted = Factory2Id;
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, Guid*, nint*, int>)Com.Method(adapter, 6))(adapter, &wanted, &factory));
            var description = new SwapChainDescription
            {
                Width = (uint)size.Width,
                Height = (uint)size.Height,
                Format = Bgra,
                SampleCount = 1,
                BufferUsage = RenderTarget,
                BufferCount = 2,
                SwapEffect = FlipDiscard,
                Flags = Waitable,
            };
            // IDXGIFactory2::CreateSwapChainForHwnd
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, nint, SwapChainDescription*, nint, nint, nint*, int>)Com.Method(factory, 15))(factory, Card.Device, window, &description, 0, 0, &made));
            swapChain = Com.Query(made, SwapChain2Id);
            // IDXGISwapChain2::SetMaximumFrameLatency and GetFrameLatencyWaitableObject
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, uint, int>)Com.Method(swapChain, 31))(swapChain, 1));
            waitable = ((delegate* unmanaged<nint, nint>)Com.Method(swapChain, 33))(swapChain);
        }
        finally
        {
            Com.Release(ref made);
            Com.Release(ref factory);
            Com.Release(ref adapter);
            Com.Release(ref dxgi);
        }
    }

    private void MakeProcessor()
    {
        var content = new ContentDescription
        {
            InputRate = 60,
            InputRateOver = 1,
            InputWidth = (uint)picture.Width,
            InputHeight = (uint)picture.Height,
            OutputRate = 60,
            OutputRateOver = 1,
            OutputWidth = (uint)target.Width,
            OutputHeight = (uint)target.Height,
        };
        nint made = 0;
        // ID3D11VideoDevice::CreateVideoProcessorEnumerator, CreateVideoProcessor and CreateVideoProcessorInputView
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, ContentDescription*, nint*, int>)Com.Method(videoDevice, 10))(videoDevice, &content, &made));
        enumerator = made;
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, uint, nint*, int>)Com.Method(videoDevice, 4))(videoDevice, enumerator, 0, &made));
        processor = made;
        var input = new InputViewDescription { Dimension = Texture2D };
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, nint, InputViewDescription*, nint*, int>)Com.Method(videoDevice, 8))(videoDevice, kept, enumerator, &input, &made));
        keptView = made;
    }

    private void Blit()
    {
        nint back = 0;
        nint view = 0;
        try
        {
            var wanted = Texture2DId;
            // IDXGISwapChain::GetBuffer, ID3D11VideoDevice::CreateVideoProcessorOutputView
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, uint, Guid*, nint*, int>)Com.Method(swapChain, 9))(swapChain, 0, &wanted, &back));
            var output = new OutputViewDescription { Dimension = Texture2D };
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, nint, OutputViewDescription*, nint*, int>)Com.Method(videoDevice, 9))(videoDevice, back, enumerator, &output, &view));

            // Where the mouse is mapped to is where the picture is drawn: the window's own fitting.
            var fitted = DesktopWindow.Fitted(target, picture);
            var area = new Area { Left = fitted.Left, Top = fitted.Top, Right = fitted.Right, Bottom = fitted.Bottom };
            var black = new Colour { Alpha = 1 };
            // Full-range RGB out; the stream's matrix (bit 2 is BT.709) and range (bits 4-5: 1 limited, 2 full) in.
            var rgb = 0u;
            var yuv = (colour.Bt709 ? 1u << 2 : 0u) | ((colour.FullRange ? 2u : 1u) << 4);
            // SetOutputBackgroundColor, SetOutputColorSpace, SetStreamFrameFormat (progressive), SetStreamColorSpace,
            // SetStreamDestRect, SetStreamAutoProcessingMode (off)
            ((delegate* unmanaged<nint, nint, int, Colour*, void>)Com.Method(videoContext, 14))(videoContext, processor, 0, &black);
            ((delegate* unmanaged<nint, nint, uint*, void>)Com.Method(videoContext, 15))(videoContext, processor, &rgb);
            ((delegate* unmanaged<nint, nint, uint, uint, void>)Com.Method(videoContext, 27))(videoContext, processor, 0, 0);
            ((delegate* unmanaged<nint, nint, uint, uint*, void>)Com.Method(videoContext, 28))(videoContext, processor, 0, &yuv);
            ((delegate* unmanaged<nint, nint, uint, int, Area*, void>)Com.Method(videoContext, 31))(videoContext, processor, 0, 1, &area);
            ((delegate* unmanaged<nint, nint, uint, int, void>)Com.Method(videoContext, 37))(videoContext, processor, 0, 0);

            var stream = new ProcessorStream { Enable = 1, Input = keptView };
            // ID3D11VideoContext::VideoProcessorBlt
            Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, nint, nint, uint, uint, ProcessorStream*, int>)Com.Method(videoContext, 53))(videoContext, processor, view, 0, 1, &stream));
        }
        finally
        {
            // Nothing may hold a back buffer when the swap chain is resized.
            Com.Release(ref view);
            Com.Release(ref back);
        }
    }

    private nint Texture(int width, int height, uint usage = 0, uint bind = RenderTarget, uint access = 0)
    {
        var description = new TextureDescription
        {
            Width = (uint)width,
            Height = (uint)height,
            MipLevels = 1,
            ArraySize = 1,
            Format = Nv12Format,
            SampleCount = 1,
            Usage = usage,
            BindFlags = bind,
            CpuAccess = access,
        };
        nint texture = 0;
        // ID3D11Device::CreateTexture2D
        Marshal.ThrowExceptionForHR(((delegate* unmanaged<nint, TextureDescription*, nint, nint*, int>)Com.Method(Card.Device, 5))(Card.Device, &description, 0, &texture));
        return texture;
    }

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool GetClientRect(nint window, out Area area);

    [LibraryImport("kernel32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial uint WaitForSingleObject(nint handle, uint milliseconds);

    [LibraryImport("kernel32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool CloseHandle(nint handle);

    [StructLayout(LayoutKind.Sequential)]
    private struct Area
    {
        public int Left;
        public int Top;
        public int Right;
        public int Bottom;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct Box
    {
        public uint Left;
        public uint Top;
        public uint Front;
        public uint Right;
        public uint Bottom;
        public uint Back;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct Colour
    {
        public float Red;
        public float Green;
        public float Blue;
        public float Alpha;
    }

    // D3D11_MAPPED_SUBRESOURCE.
    [StructLayout(LayoutKind.Sequential)]
    private struct Mapped
    {
        public nint Data;
        public uint RowPitch;
        public uint DepthPitch;
    }

    // DXGI_SWAP_CHAIN_DESC1.
    [StructLayout(LayoutKind.Sequential)]
    private struct SwapChainDescription
    {
        public uint Width;
        public uint Height;
        public uint Format;
        public int Stereo;
        public uint SampleCount;
        public uint SampleQuality;
        public uint BufferUsage;
        public uint BufferCount;
        public uint Scaling;
        public uint SwapEffect;
        public uint AlphaMode;
        public uint Flags;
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
