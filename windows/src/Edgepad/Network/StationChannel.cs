using System.Runtime.InteropServices;

namespace Edgepad.Network;

/// <summary>
/// The frequency of the channel this laptop's Wi-Fi is connected on. Windows' location switch guards the calls that name
/// a network or an access point (the current connection, the network lists, a scan); the channel number is not one of
/// them: https://learn.microsoft.com/windows/win32/nativewifi/wi-fi-access-location-changes
/// </summary>
internal static partial class StationChannel
{
    private const int ChannelNumber = 8; // wlan_intf_opcode_channel_number
    private const int Connected = 1; // wlan_interface_state_connected

    // WLAN_INTERFACE_INFO_LIST: two DWORDs, then entries of a GUID, 256 UTF-16 characters and the state.
    private const int ListHeader = 8;
    private const int EntrySize = 16 + 512 + 4;
    private const int StateAt = 16 + 512;

    /// <summary>The frequency in MHz, or 0 and why not. Nothing here identifies a network.</summary>
    public static (int Mhz, string Why) Read()
    {
        try
        {
            var error = WlanOpenHandle(2, 0, out _, out var client);
            if (error != 0)
            {
                return (0, $"Wi-Fi service error {error}");
            }

            try
            {
                return Read(client);
            }
            finally
            {
                _ = WlanCloseHandle(client, 0);
            }
        }
        catch (Exception e) when (e is DllNotFoundException or EntryPointNotFoundException)
        {
            return (0, "no Wi-Fi service");
        }
    }

    /// <summary>
    /// The centre of a 2.4 or 5 GHz channel, else 0. A 6 GHz channel has the same numbers and can read as one of these;
    /// the phone's join on it then fails and tries every channel.
    /// </summary>
    internal static int Megahertz(uint channel) => channel switch
    {
        >= 1 and <= 13 => 2407 + (5 * (int)channel),
        14 => 2484,
        >= 32 and <= 177 => 5000 + (5 * (int)channel),
        _ => 0,
    };

    private static (int Mhz, string Why) Read(nint client)
    {
        var error = WlanEnumInterfaces(client, 0, out var list);
        if (error != 0)
        {
            return (0, $"interface list error {error}");
        }

        try
        {
            var count = Marshal.ReadInt32(list);
            for (var i = 0; i < count; i++)
            {
                var entry = list + ListHeader + (i * EntrySize);
                if (Marshal.ReadInt32(entry, StateAt) != Connected)
                {
                    continue;
                }

                var id = Marshal.PtrToStructure<Guid>(entry);
                error = WlanQueryInterface(client, in id, ChannelNumber, 0, out var size, out var data, 0);
                if (error != 0)
                {
                    return (0, $"channel query error {error}");
                }

                try
                {
                    var channel = size >= sizeof(uint) ? (uint)Marshal.ReadInt32(data) : 0;
                    var mhz = Megahertz(channel);
                    return (mhz, mhz > 0 ? "" : $"unknown channel {channel}");
                }
                finally
                {
                    WlanFreeMemory(data);
                }
            }

            return (0, "Wi-Fi is not connected");
        }
        finally
        {
            WlanFreeMemory(list);
        }
    }

    [LibraryImport("wlanapi.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial uint WlanOpenHandle(uint clientVersion, nint reserved, out uint negotiated, out nint client);

    [LibraryImport("wlanapi.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial uint WlanCloseHandle(nint client, nint reserved);

    [LibraryImport("wlanapi.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial uint WlanEnumInterfaces(nint client, nint reserved, out nint list);

    [LibraryImport("wlanapi.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial uint WlanQueryInterface(
        nint client, in Guid interfaceId, int opcode, nint reserved, out uint size, out nint data, nint valueType);

    [LibraryImport("wlanapi.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial void WlanFreeMemory(nint memory);
}
