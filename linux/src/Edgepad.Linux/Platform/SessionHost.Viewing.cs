using Edgepad.Bluetooth;

namespace Edgepad.Platform;

internal sealed partial class SessionHost
{
    /// <summary>
    /// The session a media socket may attach to, found as <see cref="LiveFor"/> finds one: the admitted one of exactly this
    /// address, which holds the stream for the caller.
    /// </summary>
    private LinuxSession? LiveForMedia(LinuxSession socket, byte kind)
    {
        LinuxSession? live;
        lock (gate)
        {
            _ = awaiting.Remove(socket);
            live = connected;
            if (live is null
                || !string.Equals(admission.CurrentAddress, socket.Address, StringComparison.OrdinalIgnoreCase)
                || !string.Equals(live.Address, socket.Address, StringComparison.OrdinalIgnoreCase))
            {
                return null;
            }
        }

        return live.ReserveMedia(socket, kind) ? live : null;
    }
}
