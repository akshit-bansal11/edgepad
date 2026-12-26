using Edgepad.Protocol;

namespace Edgepad.Streaming;

/// <summary>What is to be done about the phone's camera.</summary>
internal enum CameraStep
{
    None,
    Ask,
    Stop,
}

/// <summary>
/// When the phone is asked for its camera: while a program watches "Edgepad Camera", once on each link, and stopped when
/// none has watched for <see cref="IdleMs"/>. A refusal or a stop holds until the camera has been unwatched that long, so
/// that a program restarting its stream asks nothing, or until the owner switches the camera on anew. Not thread-safe.
/// </summary>
internal sealed class CameraDemand
{
    public const long IdleMs = 5000;

    /// <summary>How long after a locked phone or a failed stream it is asked again; the protocol says no unlock.</summary>
    public const long RetryMs = 15_000;

    private long? failedAt;

    private long unwatchedAt;

    // The camera streams because a program watched, so it is ours to stop.
    private bool ours;
    private bool barred;

    // The link the camera was asked for on.
    private object? asked;

    public bool Watched { get; private set; }

    public void Watch(bool on, long now)
    {
        if (on == Watched)
        {
            return;
        }

        Watched = on;
        if (!on)
        {
            unwatchedAt = now;
        }
        else if (now - unwatchedAt >= IdleMs)
        {
            Reopen();
        }
    }

    /// <summary>An earlier stop or refusal is over.</summary>
    public void Reopen() => (barred, asked) = (false, null);

    /// <summary>The owner stopped the camera while <paramref name="link"/> was the phone's, null in a gap.</summary>
    public void Stopped(object? link)
    {
        barred = true;

        // On the link it was asked on the stop is told at once; otherwise it waits for Next.
        if (link is not null && ReferenceEquals(link, asked))
        {
            ours = false;
        }
    }

    /// <summary>The camera was asked for on <paramref name="link"/>. False: it was stopped meanwhile.</summary>
    public bool Sent(object link)
    {
        if (barred)
        {
            return false;
        }

        asked = link;
        ours = true;
        return true;
    }

    /// <param name="link">Stands for the connected phone's link; null with no phone.</param>
    /// <param name="phone">The phone's camera as that link knows it.</param>
    /// <param name="now">Milliseconds.</param>
    public CameraStep Next(object? link, StreamState phone, long now)
    {
        var streaming = phone is StreamState.Asking or StreamState.Starting or StreamState.Live;
        if (barred || (!Watched && now - unwatchedAt >= IdleMs))
        {
            // A stop stays pending until there is a link to tell it on.
            if (link is null || !(ours || streaming))
            {
                return CameraStep.None;
            }

            ours = false;
            return CameraStep.Stop;
        }

        if (!Watched || link is null)
        {
            return CameraStep.None;
        }

        if (ReferenceEquals(asked, link))
        {
            // Refused, or ended by the phone's owner.
            if (phone is StreamState.Denied or StreamState.Off)
            {
                (barred, ours) = (true, false);
            }
            else if (phone is StreamState.Locked or StreamState.Error)
            {
                failedAt ??= now;
                if (now - failedAt >= RetryMs)
                {
                    failedAt = null;
                    return CameraStep.Ask;
                }
            }
            else
            {
                failedAt = null;
            }

            return CameraStep.None;
        }

        failedAt = null;
        if (streaming)
        {
            Sent(link);
            return CameraStep.None;
        }

        return CameraStep.Ask;
    }
}
