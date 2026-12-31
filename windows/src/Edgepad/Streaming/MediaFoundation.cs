using System.Runtime.InteropServices;

namespace Edgepad.Streaming;

// The part of Media Foundation the H.264 encoder calls. Every interface lists its methods in the vtable order of the
// Windows SDK headers (mfobjects.h, mftransform.h, strmif.h), the unused ones as empty slots: COM calls by position,
// so a missing or moved line calls the wrong function. ComImport interfaces do not inherit slots, so the ones derived
// from IMFAttributes repeat all thirty of them.

[ComImport, Guid("2cd2d921-c447-44a7-a13c-4adabfc247e3"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFAttributes
{
    void GetItem();
    void GetItemType();
    void CompareItem();
    void Compare();
    [PreserveSig] int GetUINT32(in Guid key, out uint value);
    void GetUINT64();
    void GetDouble();
    void GetGUID();
    void GetStringLength();
    void GetString();
    void GetAllocatedString();
    void GetBlobSize();
    void GetBlob();
    void GetAllocatedBlob();
    void GetUnknown();
    void SetItem();
    void DeleteItem();
    void DeleteAllItems();
    void SetUINT32(in Guid key, uint value);
    void SetUINT64(in Guid key, ulong value);
    void SetDouble();
    void SetGUID(in Guid key, in Guid value);
    void SetString();
    void SetBlob(in Guid key, [In, MarshalAs(UnmanagedType.LPArray)] byte[] value, uint size);
    void SetUnknown();
    void LockStore();
    void UnlockStore();
    void GetCount();
    void GetItemByIndex();
    void CopyAllItems();
}

[ComImport, Guid("44ae0fa8-ea31-4109-8d2e-4cae4997c555"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFMediaType
{
    void GetItem();
    void GetItemType();
    void CompareItem();
    void Compare();
    [PreserveSig] int GetUINT32(in Guid key, out uint value);
    [PreserveSig] int GetUINT64(in Guid key, out ulong value);
    void GetDouble();
    [PreserveSig] int GetGUID(in Guid key, out Guid value);
    void GetStringLength();
    void GetString();
    void GetAllocatedString();
    [PreserveSig] int GetBlobSize(in Guid key, out uint size);
    [PreserveSig] int GetBlob(in Guid key, [Out, MarshalAs(UnmanagedType.LPArray)] byte[] buffer, uint size, out uint written);
    void GetAllocatedBlob();
    void GetUnknown();
    void SetItem();
    void DeleteItem();
    void DeleteAllItems();
    void SetUINT32(in Guid key, uint value);
    void SetUINT64(in Guid key, ulong value);
    void SetDouble();
    void SetGUID(in Guid key, in Guid value);
    void SetString();
    void SetBlob(in Guid key, [In, MarshalAs(UnmanagedType.LPArray)] byte[] value, uint size);
    void SetUnknown();
    void LockStore();
    void UnlockStore();
    void GetCount();
    void GetItemByIndex();
    void CopyAllItems();
    void GetMajorType();
    void IsCompressedFormat();
    void IsEqual();
    void GetRepresentation();
    void FreeRepresentation();
}

[ComImport, Guid("c40a00f2-b93a-4d80-ae8c-5a1c634f58e4"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFSample
{
    void GetItem();
    void GetItemType();
    void CompareItem();
    void Compare();
    void GetUINT32();
    void GetUINT64();
    void GetDouble();
    void GetGUID();
    void GetStringLength();
    void GetString();
    void GetAllocatedString();
    void GetBlobSize();
    void GetBlob();
    void GetAllocatedBlob();
    void GetUnknown();
    void SetItem();
    void DeleteItem();
    void DeleteAllItems();
    void SetUINT32(in Guid key, uint value);
    void SetUINT64();
    void SetDouble();
    void SetGUID();
    void SetString();
    void SetBlob();
    void SetUnknown();
    void LockStore();
    void UnlockStore();
    void GetCount();
    void GetItemByIndex();
    void CopyAllItems();
    void GetSampleFlags();
    void SetSampleFlags();
    void GetSampleTime();
    void SetSampleTime(long time100ns);
    void GetSampleDuration();
    void SetSampleDuration(long duration100ns);
    void GetBufferCount();
    void GetBufferByIndex();
    void ConvertToContiguousBuffer(out IMFMediaBuffer buffer);
    void AddBuffer(IMFMediaBuffer buffer);
    void RemoveBufferByIndex();
    void RemoveAllBuffers();
    void GetTotalLength();
    void CopyToBuffer();
}

[ComImport, Guid("045FA593-8799-42b8-BC8D-8968C6453507"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFMediaBuffer
{
    void Lock(out nint data, out uint maxLength, out uint currentLength);
    void Unlock();
    void GetCurrentLength(out uint length);
    void SetCurrentLength(uint length);
    void GetMaxLength();
}

[ComImport, Guid("7FEE9E9A-4A89-47a6-899C-B6A53A70FB67"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFActivate
{
    void GetItem();
    void GetItemType();
    void CompareItem();
    void Compare();
    void GetUINT32();
    void GetUINT64();
    void GetDouble();
    void GetGUID();
    void GetStringLength();
    void GetString();
    [PreserveSig] int GetAllocatedString(in Guid key, out nint value, out uint length);
    void GetBlobSize();
    void GetBlob();
    void GetAllocatedBlob();
    void GetUnknown();
    void SetItem();
    void DeleteItem();
    void DeleteAllItems();
    void SetUINT32();
    void SetUINT64();
    void SetDouble();
    void SetGUID();
    void SetString();
    void SetBlob();
    void SetUnknown();
    void LockStore();
    void UnlockStore();
    void GetCount();
    void GetItemByIndex();
    void CopyAllItems();
    void ActivateObject(in Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object activated);
    [PreserveSig] int ShutdownObject();
    void DetachObject();
}

[ComImport, Guid("DF598932-F10C-4E39-BBA2-C308F101DAA3"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFMediaEvent
{
    void GetItem();
    void GetItemType();
    void CompareItem();
    void Compare();
    void GetUINT32();
    void GetUINT64();
    void GetDouble();
    void GetGUID();
    void GetStringLength();
    void GetString();
    void GetAllocatedString();
    void GetBlobSize();
    void GetBlob();
    void GetAllocatedBlob();
    void GetUnknown();
    void SetItem();
    void DeleteItem();
    void DeleteAllItems();
    void SetUINT32();
    void SetUINT64();
    void SetDouble();
    void SetGUID();
    void SetString();
    void SetBlob();
    void SetUnknown();
    void LockStore();
    void UnlockStore();
    void GetCount();
    void GetItemByIndex();
    void CopyAllItems();
    void GetEventType(out uint type);
    void GetExtendedType();
    void GetStatus(out int status);
    void GetValue();
}

[ComImport, Guid("2CD0BD52-BCD5-4B89-B62C-EADC0C031E7D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFMediaEventGenerator
{
    [PreserveSig] int GetEvent(uint flags, out IMFMediaEvent? mediaEvent);
    void BeginGetEvent();
    void EndGetEvent();
    void QueueEvent();
}

[ComImport, Guid("bf94c121-5b05-4e6f-8000-ba598961414d"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFTransform
{
    void GetStreamLimits();
    void GetStreamCount();
    [PreserveSig] int GetStreamIDs(uint inputSize, [Out, MarshalAs(UnmanagedType.LPArray)] uint[] inputIds, uint outputSize, [Out, MarshalAs(UnmanagedType.LPArray)] uint[] outputIds);
    void GetInputStreamInfo();
    void GetOutputStreamInfo(uint stream, out OutputStreamInfo info);
    [PreserveSig] int GetAttributes(out IMFAttributes? attributes);
    void GetInputStreamAttributes();
    void GetOutputStreamAttributes();
    void DeleteInputStream();
    void AddInputStreams();
    void GetInputAvailableType();
    [PreserveSig] int GetOutputAvailableType(uint stream, uint index, out IMFMediaType? type);
    void SetInputType(uint stream, IMFMediaType type, uint flags);
    void SetOutputType(uint stream, IMFMediaType type, uint flags);
    void GetInputCurrentType();
    void GetOutputCurrentType(uint stream, out IMFMediaType type);
    void GetInputStatus();
    void GetOutputStatus();
    void SetOutputBounds();
    void ProcessEvent();
    void ProcessMessage(uint message, nuint parameter);
    void ProcessInput(uint stream, IMFSample sample, uint flags);
    [PreserveSig] int ProcessOutput(uint flags, uint count, ref OutputDataBuffer buffer, out uint status);
}

[ComImport, Guid("901db4c7-31ce-41a2-85dc-8fa0bf41b8da"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface ICodecAPI
{
    void IsSupported();
    void IsModifiable();
    void GetParameterRange();
    void GetParameterValues();
    void GetDefaultValue();
    void GetValue();
    [PreserveSig] int SetValue(in Guid api, [In, MarshalAs(UnmanagedType.Struct)] ref object value);
}

[StructLayout(LayoutKind.Sequential)]
internal struct OutputStreamInfo
{
    public uint Flags;
    public uint Size;
    public uint Alignment;
}

[StructLayout(LayoutKind.Sequential)]
internal struct OutputDataBuffer
{
    public uint Stream;
    public nint Sample;
    public uint Status;
    public nint Events;
}

[StructLayout(LayoutKind.Sequential)]
internal struct RegisterTypeInfo
{
    public Guid Major;
    public Guid Subtype;
}

internal static class MediaFoundation
{
    public const uint Version = 0x00020070;
    public const uint StartupLite = 1;

    public const uint EnumSync = 0x01;
    public const uint EnumHardware = 0x04;
    public const uint EnumSortAndFilter = 0x40;

    public const uint MessageBeginStreaming = 0x10000000;
    public const uint MessageEndStreaming = 0x10000001;
    public const uint MessageStartOfStream = 0x10000003;
    public const uint MessageSetD3DManager = 2;

    public const uint ProvidesSamples = 0x100;
    public const uint CanProvideSamples = 0x200;

    public const uint EventNoWait = 1;
    public const uint TransformNeedInput = 601;
    public const uint TransformHaveOutput = 602;

    public const int NeedMoreInput = unchecked((int)0xC00D6D72);
    public const int StreamChange = unchecked((int)0xC00D6D61);
    public const int NoEventsAvailable = unchecked((int)0xC00D3E80);

    public static readonly Guid CategoryVideoEncoder = new("f79eac7d-e545-4387-bdee-d647d7bde42a");
    public static readonly Guid SoftwareH264Encoder = new("6ca50344-051a-4ded-9779-a43305165e35");
    public static readonly Guid CategoryVideoDecoder = new("d6c02d4b-6833-45b4-971a-05a4b04bab91");
    public static readonly Guid D3D11Aware = new("206b4fc8-fcf9-4c51-afe3-9764369e33a0");
    public static readonly Guid DxgiBuffer = new("e7174cfa-1c9e-48b1-8866-626226bfc258");
    public static readonly Guid Texture2D = new("6f15aaf2-d208-4e89-9ab4-489535d34f9c");
    public static readonly Guid EnumAdapterLuid = new("1d39518c-e220-4da8-a07f-ba172552d6b1");
    public static readonly Guid MediaTypeVideo = new("73646976-0000-0010-8000-00aa00389b71");

    // DEFINE_MEDIATYPE_GUID: the FourCC in the first field of MFVideoFormat_Base.
    public static readonly Guid VideoFormatH264 = new("34363248-0000-0010-8000-00aa00389b71");
    public static readonly Guid VideoFormatNv12 = new("3231564e-0000-0010-8000-00aa00389b71");

    public static readonly Guid MajorType = new("48eba18e-f8c9-4687-bf11-0a74c9f96a8f");
    public static readonly Guid Subtype = new("f7e34c9a-42e8-4714-b74b-cb29d72c35e5");
    public static readonly Guid FrameSize = new("1652c33d-d6b2-4012-b834-72030849a37d");
    public static readonly Guid FrameRate = new("c459a2e8-3d2c-4e44-b132-fee5156c7bb0");
    public static readonly Guid PixelAspectRatio = new("c6376a1e-8d0a-4027-be45-6d9a0ad39bb6");
    public static readonly Guid AverageBitrate = new("20332624-fb0d-4d9e-bd0d-cbf6786c102e");
    public static readonly Guid InterlaceMode = new("e2724bb8-e676-4806-b4b2-a8d6efb44ccd");
    public static readonly Guid Mpeg2Profile = new("ad76a80b-2d5c-4e0b-b375-64e520137036");
    public static readonly Guid DefaultStride = new("644b4e48-1e02-4516-b0eb-c01ca9d49ac6");
    public static readonly Guid YuvMatrix = new("3e23d450-2c75-4d25-a00e-b91670d12327");
    public static readonly Guid NominalRange = new("c21b8ee5-b956-4071-8daf-325edf5cab11");
    public static readonly Guid SequenceHeader = new("3c036de7-3ad0-4c9e-9216-ee6d6ac21cb3");
    public static readonly Guid TransformAsync = new("f81a699a-649a-497d-8c73-29f8fed6ad7a");
    public static readonly Guid TransformAsyncUnlock = new("e5666d6b-3422-4eb6-a421-da7db1f8e207");
    public static readonly Guid FriendlyName = new("314ffbae-5b41-4c95-9c19-4e7d586face3");

    public static readonly Guid RateControlMode = new("1c0608e9-370c-4710-8a58-cb6181c42423");
    public static readonly Guid MeanBitRate = new("f7222374-2144-4815-b550-a37f8e12ee52");
    public static readonly Guid GopSize = new("95f31b26-95a4-41aa-9303-246a7fc6eef1");
    public static readonly Guid BPictureCount = new("8d390aac-dc5c-4200-b57f-814d04babab2");
    public static readonly Guid LowLatency = new("9c27891a-ed7a-40e1-88e8-b22727a024ee");
    public static readonly Guid ForceKeyFrame = new("398c1b98-8353-475a-9ef2-8f265d260345");

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFStartup(uint version, uint flags);

    [DllImport("mfplat.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern int MFShutdown();

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFTEnumEx(Guid category, uint flags, nint inputType, in RegisterTypeInfo outputType, out nint activates, out uint count);

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFTEnum2(Guid category, uint flags, nint inputType, in RegisterTypeInfo outputType, IMFAttributes attributes, out nint activates, out uint count);

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFCreateAttributes(out IMFAttributes attributes, uint initialSize);

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFCreateDXGISurfaceBuffer(in Guid iid, nint surface, uint subresource, [MarshalAs(UnmanagedType.Bool)] bool bottomUp, out IMFMediaBuffer buffer);

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFCreateMediaType(out IMFMediaType type);

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFCreateSample(out IMFSample sample);

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFCreateMemoryBuffer(uint maxLength, out IMFMediaBuffer buffer);

    [DllImport("mfplat.dll", EntryPoint = "MFTEnumEx", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFTEnumExByInput(Guid category, uint flags, in RegisterTypeInfo inputType, nint outputType, out nint activates, out uint count);

    [DllImport("mfplat.dll", PreserveSig = false)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    public static extern void MFCreateDXGIDeviceManager(out uint resetToken, out IMFDXGIDeviceManager manager);
}

[ComImport, Guid("eb533d5d-2db6-40f8-97a9-494692014f07"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IMFDXGIDeviceManager
{
    void CloseDeviceHandle();
    void GetVideoService();
    void LockDevice();
    void OpenDeviceHandle();
    void ResetDevice([MarshalAs(UnmanagedType.IUnknown)] object device, uint resetToken);
    void TestDevice();
    void UnlockDevice();
}

[ComImport, Guid("9B7E4E00-342C-4106-A19F-4F2704F689F0"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface ID3D10Multithread
{
    void Enter();
    void Leave();
    [PreserveSig] int SetMultithreadProtected(int protect);
    void GetMultithreadProtected();
}
