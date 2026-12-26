using System.Diagnostics;
using System.Runtime.InteropServices;

namespace Edgepad.Streaming;

/// <summary>What a stream needs of an encoder; a test gives its own.</summary>
internal interface IPictureEncoder : IDisposable
{
    byte[]? Encode(ReadOnlySpan<byte> nv12, long time100ns, bool keyframe);

    byte[]? Collect();

    void SetBitrate(int bitsPerSecond);
}

/// <summary>
/// One H.264 encoder fed NV12 from system memory: baseline, no B-frames, low latency, constant bit rate, Annex B out
/// with the parameter sets in front of every key frame. Used from one MTA thread only.
/// </summary>
internal sealed class H264Encoder : IPictureEncoder
{
    private const int DefaultGopSeconds = 10;
    private const uint BaselineProfile = 66;
    private const uint Progressive = 2;
    private const uint Bt709 = 1;
    private const uint Bt601 = 2;
    private const uint LimitedRange = 2;
    private static readonly TimeSpan InputWait = TimeSpan.FromMilliseconds(500);
    private static readonly TimeSpan OutputWait = TimeSpan.FromMilliseconds(100);
    private readonly Stall stall = new(TimeSpan.FromSeconds(3));

    private readonly IMFTransform transform;
    private readonly IMFActivate? activate;
    private readonly IMFMediaEventGenerator? events;
    private readonly ICodecAPI codec;
    private readonly uint inputStream;
    private readonly uint outputStream;
    private readonly int frameBytes;
    private readonly long duration;
    private PreciseWait? pause;

    private byte[] parameterSets = [];
    private int rate;
    private bool forceNext;
    private int needInput;
    private int haveOutput;

    private H264Encoder(IMFTransform transform, IMFActivate? activate, int width, int height, int fps, int bitrate, int gopSeconds, IMFDXGIDeviceManager? manager)
    {
        this.transform = transform;
        this.activate = activate;
        frameBytes = width * height * 3 / 2;
        duration = TimeSpan.TicksPerSecond / fps;
        rate = bitrate;

        if (transform.GetAttributes(out var attributes) >= 0 && attributes is not null)
        {
            if (attributes.GetUINT32(MediaFoundation.TransformAsync, out var isAsync) >= 0 && isAsync != 0)
            {
                attributes.SetUINT32(MediaFoundation.TransformAsyncUnlock, 1);
                events = (IMFMediaEventGenerator)transform;
            }

            Marshal.ReleaseComObject(attributes);
        }

        // E_NOTIMPL means the streams are numbered from zero.
        var inputs = new uint[1];
        var outputs = new uint[1];
        if (transform.GetStreamIDs(1, inputs, 1, outputs) >= 0)
        {
            (inputStream, outputStream) = (inputs[0], outputs[0]);
        }

        codec = (ICodecAPI)transform;
        if (manager is not null)
        {
            // Before the types: the pictures to come are textures on this card.
            var pointer = Marshal.GetComInterfaceForObject<IMFDXGIDeviceManager, IMFDXGIDeviceManager>(manager);
            try
            {
                transform.ProcessMessage(MediaFoundation.MessageSetD3DManager, (nuint)pointer);
            }
            finally
            {
                Marshal.Release(pointer);
            }
        }

        // Some encoders take these only before the output type. One that refuses a property still encodes.
        Set(MediaFoundation.RateControlMode, 0u); // eAVEncCommonRateControlMode_CBR
        Set(MediaFoundation.MeanBitRate, (uint)bitrate);
        Set(MediaFoundation.LowLatency, true);
        Set(MediaFoundation.BPictureCount, 0u);
        Set(MediaFoundation.GopSize, (uint)(fps * gopSeconds));

        var output = NewType(MediaFoundation.VideoFormatH264, width, height, fps);
        output.SetUINT32(MediaFoundation.AverageBitrate, (uint)bitrate);
        output.SetUINT32(MediaFoundation.Mpeg2Profile, BaselineProfile);
        transform.SetOutputType(outputStream, output, 0);
        Marshal.ReleaseComObject(output);

        var input = NewType(MediaFoundation.VideoFormatNv12, width, height, fps);
        input.SetUINT32(MediaFoundation.DefaultStride, (uint)width);
        input.SetUINT32(MediaFoundation.YuvMatrix, height >= 720 ? Bt709 : Bt601);
        input.SetUINT32(MediaFoundation.NominalRange, LimitedRange);
        transform.SetInputType(inputStream, input, 0);
        Marshal.ReleaseComObject(input);

        transform.ProcessMessage(MediaFoundation.MessageBeginStreaming, 0);
        transform.ProcessMessage(MediaFoundation.MessageStartOfStream, 0);
    }

    /// <summary>
    /// The first hardware encoder that takes these types, or null when none does. <paramref name="software"/> asks for
    /// Microsoft's software encoder instead: for tests only, since the product never encodes in software.
    /// <paramref name="card"/> asks for an encoder of that adapter, fed textures of its device.
    /// </summary>
    public static H264Encoder? TryCreate(
        int width, int height, int fps, int bitrate, bool software = false, (long Luid, IMFDXGIDeviceManager Manager)? card = null, int gopSeconds = DefaultGopSeconds)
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

        var encoder = software
            ? Try("Microsoft software H.264", null, () => (IMFTransform)Activator.CreateInstance(Type.GetTypeFromCLSID(MediaFoundation.SoftwareH264Encoder)!)!, width, height, fps, bitrate, gopSeconds, null)
            : TryHardware(width, height, fps, bitrate, gopSeconds, card);

        if (encoder is null)
        {
            _ = MediaFoundation.MFShutdown();
        }

        return encoder;
    }

    /// <summary>One picture in, at most one access unit out; null when the encoder has nothing yet.</summary>
    public byte[]? Encode(ReadOnlySpan<byte> nv12, long time100ns, bool keyframe)
    {
        ArgumentOutOfRangeException.ThrowIfNotEqual(nv12.Length, frameBytes);
        forceNext |= keyframe;
        return Ready() ? Feed(NewSample(nv12, time100ns)) : null;
    }

    /// <summary>The same for an NV12 texture on the encoder's card, which is not copied out.</summary>
    public byte[]? Encode(nint texture, long time100ns, bool keyframe)
    {
        forceNext |= keyframe;
        return Ready() ? Feed(NewSample(texture, time100ns)) : null;
    }

    private bool Ready()
    {
        if (events is not null)
        {
            // A picture the encoder has no room for is dropped here, before it can be a reference; a forced key frame stays asked for.
            var waited = Stopwatch.StartNew();
            if (!Pump(() => needInput > 0, InputWait))
            {
                stall.Waited(waited.Elapsed);
                return false;
            }

            needInput--;
        }

        return true;
    }

    private byte[]? Feed(IMFSample sample)
    {
        if (forceNext)
        {
            Set(MediaFoundation.ForceKeyFrame, 1u);
            forceNext = false;
        }

        try
        {
            transform.ProcessInput(inputStream, sample, 0);
        }
        finally
        {
            Marshal.ReleaseComObject(sample);
        }

        if (events is not null)
        {
            // NeedInput may come first: only the output itself ends the wait.
            var waited = Stopwatch.StartNew();
            if (!Pump(() => haveOutput > 0, OutputWait))
            {
                stall.Waited(waited.Elapsed);
                return null;
            }

            haveOutput--;
        }

        return Take();
    }

    public void SetBitrate(int bitsPerSecond)
    {
        rate = bitsPerSecond;
        Set(MediaFoundation.MeanBitRate, (uint)bitsPerSecond);
    }

    /// <summary>An output that came after its picture's <see cref="Encode"/> returned; feeds nothing and does not wait.</summary>
    public byte[]? Collect()
    {
        if (events is null || !Pump(() => haveOutput > 0, TimeSpan.Zero))
        {
            return null;
        }

        haveOutput--;
        return Take();
    }

    public void Dispose()
    {
        try
        {
            transform.ProcessMessage(MediaFoundation.MessageEndStreaming, 0);
        }
        catch (Exception e) when (IsMediaError(e))
        {
            Log.Write($"The video encoder did not end cleanly: {e.Message}");
        }

        if (activate is not null)
        {
            _ = activate.ShutdownObject();
            Marshal.ReleaseComObject(activate);
        }

        Marshal.ReleaseComObject(transform);
        pause?.Dispose();
        _ = MediaFoundation.MFShutdown();
    }

    /// <summary>Whether an Annex B access unit holds a NAL unit of this type.</summary>
    internal static bool HasNal(ReadOnlySpan<byte> data, int type)
    {
        for (var i = 0; i + 3 < data.Length; i++)
        {
            if (data[i] == 0 && data[i + 1] == 0 && data[i + 2] == 1 && (data[i + 3] & 0x1F) == type)
            {
                return true;
            }
        }

        return false;
    }

    /// <summary>The SPS and PPS units of an access unit, each with its start code.</summary>
    internal static byte[] ParameterSets(ReadOnlySpan<byte> data)
    {
        var found = new List<byte>();
        var start = -1;
        for (var i = 0; i + 3 <= data.Length; i++)
        {
            if (data[i] != 0 || data[i + 1] != 0 || data[i + 2] != 1)
            {
                continue;
            }

            Keep(found, data, start, i > 0 && data[i - 1] == 0 ? i - 1 : i);
            start = i + 3;
            i += 2;
        }

        Keep(found, data, start, data.Length);
        return [.. found];

        static void Keep(List<byte> found, ReadOnlySpan<byte> data, int start, int end)
        {
            if (start >= 0 && start < end && (data[start] & 0x1F) is 7 or 8)
            {
                found.AddRange([0, 0, 0, 1]);
                found.AddRange(data[start..end]);
            }
        }
    }

    private static H264Encoder? TryHardware(int width, int height, int fps, int bitrate, int gopSeconds, (long Luid, IMFDXGIDeviceManager Manager)? card)
    {
        nint list = 0;
        uint count = 0;
        try
        {
            var output = new RegisterTypeInfo { Major = MediaFoundation.MediaTypeVideo, Subtype = MediaFoundation.VideoFormatH264 };
            const uint Hardware = MediaFoundation.EnumHardware | MediaFoundation.EnumSortAndFilter;
            if (card is { } on)
            {
                MediaFoundation.MFCreateAttributes(out var wanted, 1);
                wanted.SetBlob(MediaFoundation.EnumAdapterLuid, BitConverter.GetBytes(on.Luid), sizeof(long));
                MediaFoundation.MFTEnum2(MediaFoundation.CategoryVideoEncoder, Hardware, 0, output, wanted, out list, out count);
                Marshal.ReleaseComObject(wanted);
            }
            else
            {
                MediaFoundation.MFTEnumEx(MediaFoundation.CategoryVideoEncoder, Hardware, 0, output, out list, out count);
            }
        }
        catch (Exception e) when (IsMediaError(e) || e is EntryPointNotFoundException)
        {
            Log.Write($"The video encoders could not be listed: {e.Message}");
        }

        H264Encoder? encoder = null;
        for (var i = 0; i < count; i++)
        {
            var pointer = Marshal.ReadIntPtr(list, i * IntPtr.Size);
            var activate = (IMFActivate)Marshal.GetObjectForIUnknown(pointer);
            Marshal.Release(pointer);

            encoder ??= Try(Name(activate), activate, () =>
            {
                activate.ActivateObject(typeof(IMFTransform).GUID, out var activated);
                return (IMFTransform)activated;
            }, width, height, fps, bitrate, gopSeconds, card?.Manager);

            if (encoder?.activate != activate)
            {
                Marshal.ReleaseComObject(activate);
            }
        }

        Marshal.FreeCoTaskMem(list);
        if (count == 0)
        {
            Log.Write("No hardware H.264 encoder is listed");
        }

        return encoder;
    }

    private static H264Encoder? Try(
        string name, IMFActivate? activate, Func<IMFTransform> create, int width, int height, int fps, int bitrate, int gopSeconds, IMFDXGIDeviceManager? manager)
    {
        IMFTransform? made = null;
        try
        {
            var encoder = new H264Encoder(made = create(), activate, width, height, fps, bitrate, gopSeconds, manager);
            Log.Write($"Video encoder \"{name}\" accepted {width}x{height} at {fps} fps");
            return encoder;
        }
        catch (Exception e) when (IsMediaError(e))
        {
            Log.Write($"Video encoder \"{name}\" refused {width}x{height} at {fps} fps: 0x{e.HResult:X8} {e.Message}");
            _ = activate?.ShutdownObject();
            if (made is not null)
            {
                Marshal.ReleaseComObject(made);
            }

            return null;
        }
    }

    private static string Name(IMFActivate activate)
    {
        if (activate.GetAllocatedString(MediaFoundation.FriendlyName, out var text, out _) < 0)
        {
            return "unnamed";
        }

        var name = Marshal.PtrToStringUni(text) ?? "unnamed";
        Marshal.FreeCoTaskMem(text);
        return name;
    }

    // What a ComImport call throws for a failed HRESULT: a few codes arrive as the matching .NET exception.
    private static bool IsMediaError(Exception e) =>
        e is COMException or InvalidCastException or NotImplementedException or ArgumentException or UnauthorizedAccessException or InvalidOperationException;

    private static IMFMediaType NewType(in Guid subtype, int width, int height, int fps)
    {
        MediaFoundation.MFCreateMediaType(out var type);
        type.SetGUID(MediaFoundation.MajorType, MediaFoundation.MediaTypeVideo);
        type.SetGUID(MediaFoundation.Subtype, subtype);
        type.SetUINT64(MediaFoundation.FrameSize, Pair(width, height));
        type.SetUINT64(MediaFoundation.FrameRate, Pair(fps, 1));
        type.SetUINT64(MediaFoundation.PixelAspectRatio, Pair(1, 1));
        type.SetUINT32(MediaFoundation.InterlaceMode, Progressive);
        return type;
    }

    private static ulong Pair(int high, int low) => ((ulong)(uint)high << 32) | (uint)low;

    private static IMFSample NewBufferedSample(uint size, out IMFMediaBuffer buffer)
    {
        MediaFoundation.MFCreateMemoryBuffer(size, out buffer);
        MediaFoundation.MFCreateSample(out var sample);
        sample.AddBuffer(buffer);
        return sample;
    }

    private IMFSample NewSample(ReadOnlySpan<byte> nv12, long time100ns)
    {
        var sample = NewBufferedSample((uint)nv12.Length, out var buffer);
        buffer.Lock(out var data, out _, out _);
        unsafe
        {
            nv12.CopyTo(new Span<byte>((void*)data, nv12.Length));
        }

        buffer.Unlock();
        buffer.SetCurrentLength((uint)nv12.Length);
        Marshal.ReleaseComObject(buffer);
        sample.SetSampleTime(time100ns);
        sample.SetSampleDuration(duration);
        return sample;
    }

    private IMFSample NewSample(nint texture, long time100ns)
    {
        MediaFoundation.MFCreateDXGISurfaceBuffer(MediaFoundation.Texture2D, texture, 0, false, out var buffer);
        MediaFoundation.MFCreateSample(out var sample);
        buffer.SetCurrentLength((uint)frameBytes);
        sample.AddBuffer(buffer);
        Marshal.ReleaseComObject(buffer);
        sample.SetSampleTime(time100ns);
        sample.SetSampleDuration(duration);
        return sample;
    }

    private void Set(in Guid property, object value) => _ = codec.SetValue(property, ref value);

    // ponytail: polls with a 1 ms wait; a blocking GetEvent could hang on a stuck driver.
    private bool Pump(Func<bool> done, TimeSpan budget)
    {
        var clock = Stopwatch.StartNew();
        while (!done())
        {
            var result = events!.GetEvent(MediaFoundation.EventNoWait, out var next);
            if (result == MediaFoundation.NoEventsAvailable)
            {
                if (clock.Elapsed >= budget)
                {
                    return false;
                }

                (pause ??= new()).Sleep(1);
                continue;
            }

            Marshal.ThrowExceptionForHR(result);
            next!.GetEventType(out var type);
            next.GetStatus(out var status);
            Marshal.ReleaseComObject(next);
            Marshal.ThrowExceptionForHR(status);
            if (type == MediaFoundation.TransformNeedInput)
            {
                needInput++;
            }
            else if (type == MediaFoundation.TransformHaveOutput)
            {
                haveOutput++;
            }
        }

        return true;
    }

    private byte[]? Take()
    {
        var unit = TakeOnce(out var changed);

        // An asynchronous encoder asks again with its own event after a change of type; a synchronous one is asked here.
        return changed && events is null ? TakeOnce(out _) : unit;
    }

    // MF_E_TRANSFORM_STREAM_CHANGE: the encoder wants its output type set again, from the ones it now offers.
    private void Renegotiate()
    {
        Marshal.ThrowExceptionForHR(transform.GetOutputAvailableType(outputStream, 0, out var offered));
        var type = offered!;
        type.SetUINT32(MediaFoundation.AverageBitrate, (uint)rate);
        transform.SetOutputType(outputStream, type, 0);
        Marshal.ReleaseComObject(type);
        parameterSets = [];
    }

    private byte[]? TakeOnce(out bool changed)
    {
        changed = false;
        transform.GetOutputStreamInfo(outputStream, out var info);
        var output = new OutputDataBuffer { Stream = outputStream };
        IMFSample? ours = null;
        if ((info.Flags & (MediaFoundation.ProvidesSamples | MediaFoundation.CanProvideSamples)) == 0)
        {
            ours = NewBufferedSample(info.Size > 0 ? info.Size : (uint)frameBytes, out var room);
            Marshal.ReleaseComObject(room);
            output.Sample = Marshal.GetComInterfaceForObject<IMFSample, IMFSample>(ours);
        }

        try
        {
            var result = transform.ProcessOutput(0, 1, ref output, out _);
            if (result == MediaFoundation.StreamChange)
            {
                Renegotiate();
                changed = true;
                return null;
            }

            if (result == MediaFoundation.NeedMoreInput)
            {
                return null;
            }

            Marshal.ThrowExceptionForHR(result);
            var sample = (IMFSample)Marshal.GetObjectForIUnknown(output.Sample);
            sample.ConvertToContiguousBuffer(out var buffer);
            buffer.GetCurrentLength(out var length);
            var bytes = new byte[length];
            buffer.Lock(out var data, out _, out _);
            Marshal.Copy(data, bytes, 0, bytes.Length);
            buffer.Unlock();
            Marshal.ReleaseComObject(buffer);
            Marshal.ReleaseComObject(sample);

            stall.Progressed();
            return bytes.Length == 0 ? null : WithParameterSets(bytes);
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

    private byte[] WithParameterSets(byte[] unit)
    {
        if (HasNal(unit, 7))
        {
            parameterSets = ParameterSets(unit);
            return unit;
        }

        if (!HasNal(unit, 5))
        {
            return unit;
        }

        if (parameterSets.Length == 0)
        {
            parameterSets = SequenceHeader();
        }

        return [.. parameterSets, .. unit];
    }

    private byte[] SequenceHeader()
    {
        transform.GetOutputCurrentType(outputStream, out var type);
        var header = Array.Empty<byte>();
        if (type.GetBlobSize(MediaFoundation.SequenceHeader, out var size) >= 0 && size > 0)
        {
            header = new byte[size];
            if (type.GetBlob(MediaFoundation.SequenceHeader, header, size, out _) < 0)
            {
                header = [];
            }
        }

        Marshal.ReleaseComObject(type);
        return header;
    }
}
