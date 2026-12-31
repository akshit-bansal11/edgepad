using System.Globalization;
using System.Runtime.InteropServices;
using Edgepad.Power;
using Edgepad.Protocol;
using Microsoft.Win32.SafeHandles;
using Windows.Devices.Bluetooth;
using Windows.Devices.Bluetooth.GenericAttributeProfile;
using Windows.Storage.Streams;

namespace Edgepad.Controls;

/// <summary>The reads behind <see cref="DeviceBatteries"/>: the listing of what is connected, HID reports and GATT.</summary>
internal sealed partial class DeviceBatteries
{
    // IOCTL_HID_GET_FEATURE, _INPUT_REPORT and _PRODUCT_STRING (hidclass.h), sent directly so they can be overlapped:
    // HidD_GetFeature and its siblings cannot be cancelled.
    private static readonly TimeSpan HidLimit = TimeSpan.FromSeconds(1);
    private static readonly TimeSpan BleLimit = TimeSpan.FromSeconds(5);
    private const uint GetFeature = 0xB0192;
    private const uint GetInputReport = 0xB01A2;
    private const uint GetProductString = 0xB01BA;
    private const uint ReadReport = 0;
    private const uint WriteReport = 1;

    private const int HidpSuccess = 0x00110000;
    private const int ValueCapsSize = 72; // HIDP_VALUE_CAPS
    private const int InputType = 0; // HIDP_REPORT_TYPE
    private const int FeatureType = 2;
    private const int IoPending = 997; // ERROR_IO_PENDING
    private const uint Overlapped = 0x40000000; // FILE_FLAG_OVERLAPPED
    private const uint ReadWrite = 0xC0000000; // GENERIC_READ | GENERIC_WRITE
    private const uint ShareReadWrite = 3;
    private const uint OpenExisting = 3;
    private const uint PropertyTypeGuid = 0x0D;
    private const uint PropertyTypeBoolean = 0x11;
    private const uint MaxInterfaceList = 1 << 20;
    private const int BufferSmall = 26; // CR_BUFFER_SMALL
    private const int ListTries = 3;
    private const int HeliosReportLength = 65;
    private const ushort HeliosUsagePage = 0xFF01;

    // The read-only GetBattery request of Cosmic Byte's own Orbit site, after the report id 0.
    private static readonly byte[] HeliosRequest = [0x55, 0x30, 0x01, 0x0B, 0x2E, 0x01, 0x01, 0x01];

    // DEVPKEY_Device_ContainerId; Windows gives parts built into the computer the one below.
    private static readonly PowerSource.DevPropKey ContainerKey = new(new Guid("8C7ED206-3F8A-4827-B3AB-AE9E1FAEFC6C"), 2);
    private static readonly Guid BuiltInContainer = new("00000000-0000-0000-ffff-ffffffffffff");

    // DEVPKEY_Device_IsConnected, which a paired Bluetooth LE device carries.
    private static readonly PowerSource.DevPropKey ConnectedKey = new(new Guid("83DA6326-97A6-4088-9453-A1923F573B29"), 15);

    /// <summary>USB HID interfaces that are present and Bluetooth LE devices that are connected. Reads no device.</summary>
    private static HashSet<string> Present()
    {
        HashSet<string> found = new(HidPaths(), StringComparer.OrdinalIgnoreCase);
        found.UnionWith(ConnectedLe().Select(address => BlePrefix + address));
        return found;
    }

    // ponytail: only USB HID paths, as the owner's script; a classic Bluetooth device with a HID battery field has another path.
    private static unsafe List<string> HidPaths()
    {
        HidD_GetHidGuid(out var hid);
        var status = 0;
        // An interface that arrives between the size and the list call makes the buffer too small: ask again.
        for (var attempt = 0; attempt < ListTries; attempt++)
        {
            status = CM_Get_Device_Interface_List_SizeW(out var length, in hid, null, 0);
            if (status != 0 || length is 0 or > MaxInterfaceList)
            {
                break;
            }

            var list = new char[length];
            int result;
            fixed (char* buffer = list)
            {
                result = CM_Get_Device_Interface_ListW(in hid, null, buffer, length, 0);
            }

            status = result;

            if (result == 0)
            {
                return new string(list).Split('\0', StringSplitOptions.RemoveEmptyEntries).Where(p => UsbHidPath().IsMatch(p)).ToList();
            }

            if (result != BufferSmall)
            {
                break;
            }
        }

        // Thrown, not an empty list: that would forget every device and ask them all again.
        throw new InvalidOperationException($"Windows did not list the HID devices ({status}).");
    }

    /// <summary>Addresses of the connected Bluetooth LE devices, as X12; a paired one that is not connected is not listed.</summary>
    private static unsafe List<string> ConnectedLe()
    {
        List<string> found = [];
        foreach (var id in PowerSource.DeviceIds("BTHLE"))
        {
            const string prefix = @"BTHLE\DEV_";
            if (!id.StartsWith(prefix, StringComparison.OrdinalIgnoreCase) || id.Length < prefix.Length + 12
                || PowerSource.CM_Locate_DevNodeW(out var node, id, 0) != 0)
            {
                continue;
            }

            byte connected;
            var size = 1u;
            if (PowerSource.CM_Get_DevNode_PropertyW(node, in ConnectedKey, out var type, &connected, ref size, 0) != 0
                || type != PropertyTypeBoolean || size != 1 || connected == 0)
            {
                continue;
            }

            var address = id.Substring(prefix.Length, 12).ToUpperInvariant();
            if (address.All(char.IsAsciiHexDigit))
            {
                found.Add(address);
            }
        }

        return found;
    }

    /// <summary>Asks the one device <paramref name="id"/> names, as <see cref="Present"/> listed it.</summary>
    private static Task<Node?> ReadDeviceAsync(string id, CancellationToken stop) =>
        id.StartsWith(BlePrefix, StringComparison.Ordinal)
            ? ReadLeAsync(id[BlePrefix.Length..], stop)
            : Task.FromResult(ReadHid(id));

    private static Node? ReadHid(string path)
    {
        var match = UsbHidPath().Match(path);
        if (!match.Success || IsBuiltIn(path))
        {
            return null;
        }

        var vid = ushort.Parse(match.Groups[1].Value, NumberStyles.HexNumber, CultureInfo.InvariantCulture);
        var pid = ushort.Parse(match.Groups[2].Value, NumberStyles.HexNumber, CultureInfo.InvariantCulture);

        // Access 0 is enough to query a device and works while Windows itself owns the keyboard or mouse.
        using var handle = CreateFileW(path, 0, ShareReadWrite, 0, OpenExisting, Overlapped, 0);
        if (handle.IsInvalid || !HidD_GetPreparsedData(handle, out var data))
        {
            return null;
        }

        try
        {
            Span<ushort> caps = stackalloc ushort[32]; // HIDP_CAPS
            if (GetCaps(data, caps) != HidpSuccess)
            {
                return null;
            }

            // What the device declares is read from Windows' own copy: nothing has been sent to it so far.
            var input = BatteryFields(data, InputType, caps[24]);
            var feature = BatteryFields(data, FeatureType, caps[30]);
            var helios = IsHelios(vid, pid);
            var asked = helios && caps[1] == HeliosUsagePage;
            var deadline = Environment.TickCount64 + (long)HidLimit.TotalMilliseconds;
            var product = AsksName(input.Count + feature.Count, helios) ? Product(handle, deadline) : "";
            var level = ReadBattery(handle, data, InputType, input, caps[2], deadline)
                ?? ReadBattery(handle, data, FeatureType, feature, caps[4], deadline);
            if (asked)
            {
                level = AskHelios(path);
            }

            return HidNode(vid, pid, caps[1], caps[0], product, asked || input.Count + feature.Count > 0, level);
        }
        finally
        {
            _ = HidD_FreePreparsedData(data);
        }
    }

    private static unsafe int GetCaps(nint data, Span<ushort> caps)
    {
        fixed (ushort* buffer = caps)
        {
            return HidP_GetCaps(data, buffer);
        }
    }

    private static unsafe bool IsBuiltIn(string path)
    {
        // \\?\hid#vid_x&pid_y#instance#{class} names the device node HID\VID_X&PID_Y\INSTANCE.
        var parts = path.Split('#');
        if (parts.Length < 4 || PowerSource.CM_Locate_DevNodeW(out var node, $@"HID\{parts[1]}\{parts[2]}", 0) != 0)
        {
            return false;
        }

        Guid container;
        var size = (uint)sizeof(Guid);
        return PowerSource.CM_Get_DevNode_PropertyW(node, in ContainerKey, out var type, (byte*)&container, ref size, 0) == 0
            && type == PropertyTypeGuid && size == sizeof(Guid) && container == BuiltInContainer;
    }

    private static unsafe string Product(SafeFileHandle handle, long deadline)
    {
        var text = new char[127];
        fixed (char* buffer = text)
        {
            var bytes = (uint)((text.Length - 1) * sizeof(char));
            if (!Transfer(handle, GetProductString, (byte*)buffer, bytes, deadline, out _))
            {
                return "";
            }
        }

        var end = Array.IndexOf(text, '\0');
        return new string(text, 0, end < 0 ? text.Length : end).Trim();
    }

    /// <summary>The battery values a report type declares: Generic Device "Battery Strength", or the Battery System's charge.</summary>
    private static unsafe List<BatteryField> BatteryFields(nint data, int type, ushort count)
    {
        List<BatteryField> found = [];
        if (count == 0)
        {
            return found;
        }

        var caps = new byte[ValueCapsSize * count];
        var returned = count;
        fixed (byte* buffer = caps)
        {
            if (HidP_GetValueCaps(type, buffer, ref returned, data) != HidpSuccess)
            {
                return found;
            }
        }

        for (var at = 0; at < Math.Min(returned, count) * ValueCapsSize; at += ValueCapsSize)
        {
            var page = BitConverter.ToUInt16(caps, at);
            var usage = BitConverter.ToUInt16(caps, at + 56);
            if ((page == 0x06 && usage == 0x20) || (page == 0x85 && usage is 0x64 or 0x65))
            {
                found.Add(new BatteryField(
                    page,
                    usage,
                    BitConverter.ToUInt16(caps, at + 6),
                    caps[at + 2],
                    BitConverter.ToInt32(caps, at + 40),
                    BitConverter.ToInt32(caps, at + 44)));
            }
        }

        return found;
    }

    private static unsafe int? ReadBattery(
        SafeFileHandle handle, nint data, int type, List<BatteryField> fields, ushort reportLength, long deadline)
    {
        if (fields.Count == 0 || reportLength == 0)
        {
            return null;
        }

        var report = new byte[reportLength];
        int? level = null;
        foreach (var field in fields)
        {
            Array.Clear(report);
            report[0] = field.ReportId;
            fixed (byte* buffer = report)
            {
                var code = type == InputType ? GetInputReport : GetFeature;
                if (!Transfer(handle, code, buffer, reportLength, deadline, out _)
                    || HidP_GetUsageValue(type, field.Page, field.Link, field.Usage, out var raw, data, buffer, reportLength) != HidpSuccess)
                {
                    continue;
                }

                level = ToPercent(field.Page, raw, field.Min, field.Max) ?? level;
            }
        }

        return level;
    }

    private static unsafe int? AskHelios(string path)
    {
        using var handle = CreateFileW(path, ReadWrite, ShareReadWrite, 0, OpenExisting, Overlapped, 0);
        if (handle.IsInvalid)
        {
            return null;
        }

        var deadline = Environment.TickCount64 + (long)HidLimit.TotalMilliseconds;
        var request = new byte[HeliosReportLength];
        HeliosRequest.CopyTo(request, 1);
        fixed (byte* buffer = request)
        {
            if (!Transfer(handle, WriteReport, buffer, HeliosReportLength, deadline, out _))
            {
                return null;
            }
        }

        var reply = new byte[HeliosReportLength];
        fixed (byte* buffer = reply)
        {
            while (Environment.TickCount64 < deadline)
            {
                if (!Transfer(handle, ReadReport, buffer, HeliosReportLength, deadline, out var read))
                {
                    break;
                }

                if (TryHeliosReply(reply.AsSpan(0, (int)Math.Min(read, HeliosReportLength)), out var percent))
                {
                    return percent;
                }
            }
        }

        return null;
    }

    /// <summary>
    /// One overlapped read, write or HID request, over by <paramref name="deadline"/>. One that is late is cancelled, and
    /// this returns only when Windows has let go of the OVERLAPPED and the buffer, which the caller keeps pinned.
    /// </summary>
    private static unsafe bool Transfer(
        SafeFileHandle handle, uint code, byte* buffer, uint length, long deadline, out uint moved)
    {
        moved = 0;
        using var done = new ManualResetEvent(false);
        NativeOverlapped overlapped = default;
        overlapped.EventHandle = done.SafeWaitHandle.DangerousGetHandle();
        var started = code switch
        {
            ReadReport => ReadFile(handle, buffer, length, null, &overlapped),
            WriteReport => WriteFile(handle, buffer, length, null, &overlapped),
            _ => DeviceIoControl(handle, code, buffer, length, buffer, length, null, &overlapped),
        };
        if (!started && Marshal.GetLastPInvokeError() != IoPending)
        {
            return false;
        }

        if (!done.WaitOne((int)Math.Clamp(deadline - Environment.TickCount64, 0, int.MaxValue)))
        {
            _ = CancelIoEx(handle, &overlapped);
        }

        var completed = GetOverlappedResult(handle, &overlapped, out moved, true);
        return Answered(completed, moved);
    }

    /// <summary>A request that succeeds and moves nothing is no answer: its empty buffer would read as 0 %.</summary>
    internal static bool Answered(bool completed, uint moved) => completed && moved > 0;

    /// <summary>A connected device's name, kind and level.</summary>
    private static async Task<Node?> ReadLeAsync(string address, CancellationToken stop)
    {
        using var limit = CancellationTokenSource.CreateLinkedTokenSource(stop);
        limit.CancelAfter(BleLimit);
        var token = limit.Token;

        var number = ulong.Parse(address, NumberStyles.HexNumber, CultureInfo.InvariantCulture);
        using var device = await Bounded(
            BluetoothLEDevice.FromBluetoothAddressAsync(number).AsTask(token), late => late?.Dispose(), token).ConfigureAwait(false);
        if (device is null || device.ConnectionStatus != BluetoothConnectionStatus.Connected)
        {
            // Listed as connected and not reachable yet: asked again at the next normal read.
            return new Node(BlePrefix + address, BatteryKind.Other, "", true, null, address);
        }

        var services = await Bounded(
            device.GetGattServicesForUuidAsync(GattServiceUuids.Battery).AsTask(token), Release, token).ConfigureAwait(false);
        int? level = null;
        var canReport = false;
        try
        {
            // An answer other than Success says nothing about whether there is a battery.
            canReport = services.Status != GattCommunicationStatus.Success || services.Services.Count > 0;
            foreach (var service in services.Services)
            {
                var found = await service.GetCharacteristicsForUuidAsync(GattCharacteristicUuids.BatteryLevel)
                    .AsTask(token).WaitAsync(token).ConfigureAwait(false);
                foreach (var characteristic in found.Characteristics)
                {
                    var read = await characteristic.ReadValueAsync(BluetoothCacheMode.Uncached)
                        .AsTask(token).WaitAsync(token).ConfigureAwait(false);
                    if (read.Status == GattCommunicationStatus.Success && read.Value.Length > 0)
                    {
                        using var reader = DataReader.FromBuffer(read.Value);
                        var percent = reader.ReadByte();
                        level = percent <= 100 ? percent : level;
                    }
                }
            }
        }
        finally
        {
            Release(services);
        }

        var appearance = device.Appearance;
        var kind = (appearance.Category, appearance.SubCategory) switch
        {
            (15, 1) => BatteryKind.Keyboard, // Human Interface Device
            (15, 2) => BatteryKind.Mouse,
            (37, _) => BatteryKind.Headphones, // Wearable audio
            _ => BatteryKind.Other,
        };
        return new Node(BlePrefix + address, kind, device.Name, canReport, level, address);
    }

    private static void Release(GattDeviceServicesResult result)
    {
        foreach (var service in result.Services)
        {
            service.Dispose();
        }
    }

    /// <summary>
    /// Waits for <paramref name="task"/> until <paramref name="token"/>. A result that arrives after that goes to
    /// <paramref name="release"/>, so a late one does not leave the device held.
    /// </summary>
    internal static async Task<T> Bounded<T>(Task<T> task, Action<T> release, CancellationToken token)
    {
        try
        {
            return await task.WaitAsync(token).ConfigureAwait(false);
        }
        catch (OperationCanceledException)
        {
            _ = task.ContinueWith(
                late => release(late.Result),
                CancellationToken.None,
                TaskContinuationOptions.OnlyOnRanToCompletion,
                TaskScheduler.Default);
            throw;
        }
    }

    private readonly record struct BatteryField(ushort Page, ushort Usage, ushort Link, byte ReportId, int Min, int Max);

    [LibraryImport("hid.dll")]
    private static partial void HidD_GetHidGuid(out Guid guid);

    [LibraryImport("hid.dll")]
    [return: MarshalAs(UnmanagedType.U1)]
    private static partial bool HidD_GetPreparsedData(SafeFileHandle handle, out nint data);

    [LibraryImport("hid.dll")]
    [return: MarshalAs(UnmanagedType.U1)]
    private static partial bool HidD_FreePreparsedData(nint data);

    [LibraryImport("hid.dll")]
    private static unsafe partial int HidP_GetCaps(nint data, ushort* caps);

    [LibraryImport("hid.dll")]
    private static unsafe partial int HidP_GetValueCaps(int type, byte* caps, ref ushort count, nint data);

    [LibraryImport("hid.dll")]
    private static unsafe partial int HidP_GetUsageValue(
        int type, ushort page, ushort link, ushort usage, out uint value, nint data, byte* report, uint length);

    [LibraryImport("cfgmgr32.dll", StringMarshalling = StringMarshalling.Utf16)]
    private static partial int CM_Get_Device_Interface_List_SizeW(out uint length, in Guid guid, string? id, uint flags);

    [LibraryImport("cfgmgr32.dll", StringMarshalling = StringMarshalling.Utf16)]
    private static unsafe partial int CM_Get_Device_Interface_ListW(in Guid guid, string? id, char* buffer, uint length, uint flags);

    [LibraryImport("kernel32.dll", StringMarshalling = StringMarshalling.Utf16)]
    private static partial SafeFileHandle CreateFileW(
        string name, uint access, uint share, nint security, uint disposition, uint flags, nint template);

    [LibraryImport("kernel32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static unsafe partial bool ReadFile(SafeFileHandle handle, byte* buffer, uint length, uint* read, NativeOverlapped* overlapped);

    [LibraryImport("kernel32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static unsafe partial bool WriteFile(SafeFileHandle handle, byte* buffer, uint length, uint* written, NativeOverlapped* overlapped);

    [LibraryImport("kernel32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static unsafe partial bool DeviceIoControl(
        SafeFileHandle handle, uint code, byte* input, uint inputLength, byte* output, uint outputLength, uint* returned, NativeOverlapped* overlapped);

    [LibraryImport("kernel32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static unsafe partial bool CancelIoEx(SafeFileHandle handle, NativeOverlapped* overlapped);

    [LibraryImport("kernel32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static unsafe partial bool GetOverlappedResult(
        SafeFileHandle handle, NativeOverlapped* overlapped, out uint moved, [MarshalAs(UnmanagedType.Bool)] bool wait);
}
