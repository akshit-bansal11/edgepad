namespace Edgepad.Transfer;

/// <summary>
/// A file whose every byte went out but whose answer the lost link took along (<see cref="TransferSender.Unanswered"/>): waits
/// for the next link to the same peer and offers the file again there. A peer that saved it answers as holding it and then
/// SAVED, writing nothing (<see cref="UnconfirmedSaves"/>); one that did not takes what it lacks. With no link in
/// <see cref="Wait"/>, the file ends as SESSION_ENDED, as before. The protocol is unchanged.
/// </summary>
internal static class SendAgain
{
    public static readonly TimeSpan Wait = TimeSpan.FromSeconds(60);
    private const int PollMs = 250;

    /// <param name="link">The link the file goes on first.</param>
    /// <param name="send">Sends it on a link, and says how it ended and whether only the answer is missing.</param>
    /// <param name="next">The link to the same peer that has taken the given one's place and is ready, or null.</param>
    /// <param name="cancel">The owner's Stop: it ends a wait too.</param>
    /// <param name="wait">How long for the next link; <see cref="Wait"/> when null.</param>
    public static XferCode Run<T>(
        T link,
        Func<T, (XferCode Code, bool Unanswered)> send,
        Func<T, T?> next,
        CancellationToken cancel,
        TimeSpan? wait = null)
        where T : class
    {
        var (code, unanswered) = send(link);
        while (unanswered)
        {
            var deadline = Environment.TickCount64 + (long)(wait ?? Wait).TotalMilliseconds;
            T? to;
            while ((to = next(link)) is null)
            {
                if (Environment.TickCount64 >= deadline)
                {
                    return code;
                }

                if (cancel.WaitHandle.WaitOne(PollMs))
                {
                    return XferCode.Cancelled;
                }
            }

            // A Stop pressed just as the link came back: nothing is sent.
            if (cancel.IsCancellationRequested)
            {
                return XferCode.Cancelled;
            }

            link = to;
            (code, _) = send(link);

            // Once unanswered, a link lost again at any point still leaves the truth with the peer.
            unanswered = code == XferCode.SessionEnded;
        }

        return code;
    }
}
