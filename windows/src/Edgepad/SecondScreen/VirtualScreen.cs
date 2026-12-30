using System.Runtime.InteropServices;
using Edgepad.Streaming;
using Microsoft.Win32.SafeHandles;

namespace Edgepad.SecondScreen;

internal enum DriverState
{
    Ready,
    Missing,
    WrongVersion,
}

/// <summary>
/// The monitor of our own driver (driver/include/edgepad_display_control.h). The driver takes it away when this handle
/// closes, also when the process dies, or after 3 seconds without a ping. Any thread.
/// </summary>
internal sealed partial class VirtualScreen : IDisposable
{
    private const uint Version = 1;
    private const uint GetVersion = 0;
    private const uint AddMonitor = 1;
    private const uint RemoveMonitor = 2;
    private const uint PingMonitor = 3;
    private const int NotReady = 21; // ERROR_NOT_READY
    private const uint ReadWrite = 0xC0000000; // GENERIC_READ | GENERIC_WRITE
    private const uint ShareReadWrite = 3;
    private const uint OpenExisting = 3;
    private const uint Present = 0; // CM_GET_DEVICE_INTERFACE_LIST_PRESENT

    private static readonly Guid Interface = new("0dc40a2d-8bfd-47bc-a95c-85ade96d6c3d");

    private readonly Lock gate = new();
    private readonly SafeFileHandle device;
    private readonly System.Threading.Timer pings;
    private bool added;

    private VirtualScreen(SafeFileHandle device)
    {
        this.device = device;
        pings = new(_ => Ping(), null, TimeSpan.FromSeconds(1), TimeSpan.FromSeconds(1));
    }

    /// <summary>No ping goes out while this says no, and the driver then takes the monitor away after its 3 seconds.</summary>
    public Func<bool> Healthy { get; set; } = () => true;

    /// <summary>The monitor went away although nobody asked: a ping was refused.</summary>
    public event Action? Lost;

    /// <summary>Null when the driver is not installed or speaks another version; <paramref name="state"/> says which.</summary>
    public static VirtualScreen? Open(out DriverState state)
    {
        state = DriverState.Missing;
        var list = new char[4096];
        if (CM_Get_Device_Interface_ListW(Interface, 0, list, list.Length, Present) != 0)
        {
            return null;
        }

        var path = new string(list, 0, Math.Max(0, Array.IndexOf(list, '\0')));
        if (path.Length == 0)
        {
            return null;
        }

        var device = CreateFileW(path, ReadWrite, ShareReadWrite, 0, OpenExisting, 0, 0);
        if (device.IsInvalid)
        {
            device.Dispose();
            return null;
        }

        var answer = new uint[1];
        if (!DeviceIoControl(device, Code(GetVersion), null, 0, answer, sizeof(uint), out var read, 0)
            || read != sizeof(uint) || answer[0] != Version)
        {
            state = DriverState.WrongVersion;
            device.Dispose();
            return null;
        }

        state = DriverState.Ready;
        return new(device);
    }

    /// <summary>The target Windows lists the monitor under, or null when the driver refuses. Blocks up to 20 s after an install.</summary>
    public ScreenId? Add(int width, int height, int refresh)
    {
        uint[] mode = [(uint)width, (uint)height, (uint)refresh];
        var answer = new uint[3]; // LUID low, LUID high, target id
        for (var tries = 0; tries < 100; tries++)
        {
            lock (gate)
            {
                if (device.IsClosed)
                {
                    return null;
                }

                if (DeviceIoControl(device, Code(AddMonitor), mode, 3 * sizeof(uint), answer, 3 * sizeof(uint), out _, 0))
                {
                    added = true;
                    return new(((long)answer[1] << 32) | answer[0], answer[2]);
                }

                var error = Marshal.GetLastPInvokeError();
                if (error != NotReady)
                {
                    Log.Write($"second screen: the driver refused a monitor, error {error}");
                    return null;
                }
            }

            Thread.Sleep(200);
        }

        return null;
    }

    public void Remove()
    {
        lock (gate)
        {
            if (added && !device.IsClosed)
            {
                added = false;
                if (!Send(RemoveMonitor))
                {
                    // Without pings the driver takes it away by itself.
                    Log.Write($"second screen: remove failed, error {Marshal.GetLastPInvokeError()}");
                }
            }
        }
    }

    public void Dispose()
    {
        pings.Dispose();
        lock (gate)
        {
            added = false;
            device.Dispose();
        }
    }

    private void Ping()
    {
        lock (gate)
        {
            if (!added || device.IsClosed || !Healthy() || Send(PingMonitor))
            {
                return;
            }

            added = false;
        }

        Lost?.Invoke();
    }

    private bool Send(uint code) => DeviceIoControl(device, Code(code), null, 0, null, 0, out _, 0);

    // CTL_CODE(FILE_DEVICE_UNKNOWN, 0x800 + n, METHOD_BUFFERED, FILE_READ_DATA | FILE_WRITE_DATA)
    private static uint Code(uint n) => (0x22u << 16) | (3u << 14) | ((0x800 + n) << 2);

    [LibraryImport("cfgmgr32.dll", StringMarshalling = StringMarshalling.Utf16)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial int CM_Get_Device_Interface_ListW(in Guid type, nint instance, [Out] char[] buffer, int length, uint flags);

    [LibraryImport("kernel32.dll", StringMarshalling = StringMarshalling.Utf16, SetLastError = true)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial SafeFileHandle CreateFileW(string name, uint access, uint share, nint security, uint disposition, uint flags, nint template);

    [LibraryImport("kernel32.dll", SetLastError = true)]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool DeviceIoControl(
        SafeFileHandle device, uint code, [In] uint[]? input, int inputSize, [Out] uint[]? output, int outputSize, out int returned, nint overlapped);
}
