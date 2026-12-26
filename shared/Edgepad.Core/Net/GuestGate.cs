using Edgepad.Dispatch;
using Edgepad.Protocol;

namespace Edgepad.Net;

/// <summary>
/// Everything a guest phone (player 2) can cause on this laptop. A guest is trusted and past the PIN like any phone,
/// but it may only drive a virtual controller: no pointer, keyboard, text, action, clipboard, file, macro or setting.
/// An allow list, so a frame type added later is refused until someone adds it here.
/// </summary>
internal static class GuestGate
{
    public static bool Allows(Frame frame) =>
        frame is Ping
            or PadState
            or RunAction { Id: (byte)ActionId.PadAttach or (byte)ActionId.PadDetach or (byte)ActionId.Goodbye };

    /// <summary>
    /// A guest's one path from its read loop to this laptop, on both platforms: a PING is answered, an allowed frame
    /// goes to the guest's own <paramref name="dispatcher"/>. False for anything else, for the caller to count.
    /// </summary>
    public static bool Handle(Frame frame, Dispatcher dispatcher, Action<Frame> send)
    {
        if (!Allows(frame))
        {
            return false;
        }

        if (frame is Ping ping)
        {
            send(new Pong(ping.Time));
        }
        else
        {
            dispatcher.Handle(frame);
        }

        return true;
    }
}
