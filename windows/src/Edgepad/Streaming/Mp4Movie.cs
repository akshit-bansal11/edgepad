using System.Runtime.InteropServices;

namespace Edgepad.Streaming;

/// <summary>
/// An MP4 written by Media Foundation's sink writer from H.264 as it is: the input type is the output type, so nothing is
/// encoded again. Used from MTA threads, one at a time.
/// </summary>
internal sealed class Mp4Movie : IMovie
{
    // MFSampleExtension_CleanPoint: a keyframe, which a player may seek to.
    private static readonly Guid CleanPoint = new("9cdf01d8-a0f0-43ba-b077-eaa06cbd728a");

    private const uint Progressive = 2;

    // Required of an H.264 type; the stream's own rate is what is written.
    private const uint NominalBitrate = 8_000_000;

    private IMFSinkWriter? writer;
    private readonly uint stream;

    public Mp4Movie(string path, int width, int height, byte[] first)
    {
        MediaFoundation.MFStartup(MediaFoundation.Version, MediaFoundation.StartupLite);
        MediaFoundation.MFCreateMediaType(out var type);
        try
        {
            type.SetGUID(MediaFoundation.MajorType, MediaFoundation.MediaTypeVideo);
            type.SetGUID(MediaFoundation.Subtype, MediaFoundation.VideoFormatH264);
            type.SetUINT64(MediaFoundation.FrameSize, ((ulong)(uint)width << 32) | (uint)height);
            type.SetUINT64(MediaFoundation.FrameRate, (30UL << 32) | 1);
            type.SetUINT64(MediaFoundation.PixelAspectRatio, (1UL << 32) | 1);
            type.SetUINT32(MediaFoundation.InterlaceMode, Progressive);
            type.SetUINT32(MediaFoundation.AverageBitrate, NominalBitrate);
            var parameters = H264Encoder.ParameterSets(first);
            if (parameters.Length > 0)
            {
                type.SetBlob(MediaFoundation.SequenceHeader, parameters, (uint)parameters.Length);
            }

            MFCreateSinkWriterFromURL(path, 0, 0, out writer);
            writer.AddStream(type, out stream);
            writer.SetInputMediaType(stream, type, 0);
            writer.BeginWriting();
        }
        catch
        {
            Release();
            throw;
        }
        finally
        {
            Marshal.ReleaseComObject(type);
        }
    }

    public void Write(byte[] unit, long time100ns, long duration100ns, bool key)
    {
        MediaFoundation.MFCreateMemoryBuffer((uint)unit.Length, out var buffer);
        MediaFoundation.MFCreateSample(out var sample);
        try
        {
            buffer.Lock(out var data, out _, out _);
            Marshal.Copy(unit, 0, data, unit.Length);
            buffer.Unlock();
            buffer.SetCurrentLength((uint)unit.Length);
            sample.AddBuffer(buffer);
            sample.SetSampleTime(time100ns);
            sample.SetSampleDuration(duration100ns);
            if (key)
            {
                sample.SetUINT32(CleanPoint, 1);
            }

            writer!.WriteSample(stream, sample);
        }
        finally
        {
            Marshal.ReleaseComObject(sample);
            Marshal.ReleaseComObject(buffer);
        }
    }

    public void Finish()
    {
        try
        {
            writer?.Complete();
        }
        finally
        {
            Release();
        }
    }

    private void Release()
    {
        if (writer is not null)
        {
            Marshal.ReleaseComObject(writer);
            writer = null;
        }
    }

    [DllImport("mfreadwrite.dll", PreserveSig = false, CharSet = CharSet.Unicode)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern void MFCreateSinkWriterFromURL(
        [MarshalAs(UnmanagedType.LPWStr)] string url, nint byteStream, nint attributes, out IMFSinkWriter writer);
}

// mfreadwrite.h, in vtable order, as MediaFoundation.cs says.
[ComImport, Guid("3137f1cd-fe5e-4805-a5d8-fb477448cb3d"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFSinkWriter
{
    void AddStream(IMFMediaType type, out uint stream);
    void SetInputMediaType(uint stream, IMFMediaType type, nint parameters);
    void BeginWriting();
    void WriteSample(uint stream, IMFSample sample);
    void SendStreamTick();
    void PlaceMarker();
    void NotifyEndOfSegment();
    void Flush();

    // IMFSinkWriter::Finalize, which C# keeps for itself.
    void Complete();
}
