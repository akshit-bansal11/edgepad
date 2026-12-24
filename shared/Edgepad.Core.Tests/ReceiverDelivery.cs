using Edgepad.Protocol;
using Edgepad.Transfer;

namespace Edgepad.Tests;

/// <summary>A frame off the wire, handed to the receiver as the link would; what is not a transfer's goes nowhere.</summary>
internal static class ReceiverDelivery
{
    public static void Deliver(this TransferReceiver receiver, Frame? sent)
    {
        switch (sent)
        {
            case XferBegin f:
                receiver.Take(f);
                break;
            case XferChunk f:
                receiver.Take(f);
                break;
            case XferEnd f:
                receiver.Take(f);
                break;
            case XferStatus f:
                receiver.Take(f);
                break;
        }
    }
}
