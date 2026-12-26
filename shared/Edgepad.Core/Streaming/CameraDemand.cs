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
/// none has watched for <see cref="IdleMs"/>. A refusal or a stop holds until the camera is opened anew. Not thread-safe.
/// </summary>
internal sealed class CameraDemand
{
    public const long IdleMs = 5000;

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
        if (on)
        {
            barred = false;
            asked = null;
        }
        else
        {
            unwatchedAt = now;
        }
    }

    /// <summary>The owner, on either end, stopped the camera.</summary>
    public void Stopped()
    {
        barred = true;
        ours = false;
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
        if (!Watched)
        {
            if (!ours || now - unwatchedAt < IdleMs)
            {
                return CameraStep.None;
            }

            ours = false;
            return CameraStep.Stop;
        }

        if (barred || link is null)
        {
            return CameraStep.None;
        }

        if (ReferenceEquals(asked, link))
        {
            // Refused, or ended by the phone's owner.
            if (phone is StreamState.Denied or StreamState.Off)
            {
                Stopped();
            }

            return CameraStep.None;
        }

        if (phone is StreamState.Asking or StreamState.Starting or StreamState.Live)
        {
            Sent(link);
            return CameraStep.None;
        }

        return CameraStep.Ask;
    }
}
