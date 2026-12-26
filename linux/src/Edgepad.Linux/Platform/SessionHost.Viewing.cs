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

            // Primary is never the guest, so a socket from player 2's phone attaches to nothing.
            if (live is null || !ReferenceEquals(admission.Primary(socket.Address), live))
            {
                return null;
            }
        }

        return live.ReserveMedia(socket, kind) ? live : null;
    }
}
