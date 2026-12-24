using Edgepad.Net;

namespace Edgepad.Transfer;

/// <summary>
/// What a laptop says about a file goes down the transfer socket while one is attached. A write that fails there drops the
/// socket and goes again on the control link: chunks carry their offset, so the phone takes them from either, and a
/// phone that lost some says where it stands and the sender goes back.
/// </summary>
internal static class BulkFallback
{
    public static void Send(FrameStream? bulk, FrameStream control, Action<FrameStream> write, Action broken)
    {
        if (bulk is not null)
        {
            try
            {
                write(bulk);
                return;
            }
            catch (Exception e) when (e is IOException or ObjectDisposedException)
            {
                broken();
            }
        }

        write(control);
    }
}
