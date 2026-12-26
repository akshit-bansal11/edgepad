using Edgepad.Streaming;

namespace Edgepad.DesktopApp;

/// <summary>
/// What the app's security page and the app's death do to the phones: the hold on them while the page is open, the PIN
/// chosen and not yet saved, and the end of everything that only the app gave a sign of. UI thread only.
/// </summary>
/// <param name="holdOff">Refuses phones.</param>
/// <param name="resume">Takes them again; called once for each <paramref name="holdOff"/>.</param>
/// <param name="asking">Whether a security question is on screen: the phones stay held off until it is gone.</param>
/// <param name="views">The views of this screen, all ended when the app dies.</param>
/// <param name="closePictures">Closes the phone's picture on this laptop.</param>
/// <param name="withdrawPairing">Takes the code to pair by back.</param>
/// <param name="clock">Milliseconds, only ever forward.</param>
internal sealed class DesktopSafety(
    Action holdOff,
    Action resume,
    Func<bool> asking,
    LiveViews views,
    Action closePictures,
    Action withdrawPairing,
    Func<long> clock)
{
    /// <summary>How long the hold lasts with no security command: an app that hangs must not keep the phones out.</summary>
    public const long IdleMs = 5 * 60 * 1000;

    private long touched;
    private bool closePending;

    public bool Held { get; private set; }

    /// <summary>Never sent, never logged.</summary>
    public string? StagedPin { get; private set; }

    public void Open()
    {
        closePending = false;
        Touch();
        if (!Held)
        {
            Held = true;
            holdOff();
        }
    }

    /// <summary>A security command arrived, or a security question was answered.</summary>
    public void Touch() => touched = clock();

    public void Stage(string pin)
    {
        if (Held && !closePending)
        {
            StagedPin = pin;
        }
    }

    public void Unstage() => StagedPin = null;

    public void AskClose()
    {
        if (asking())
        {
            closePending = true;
        }
        else
        {
            Close();
        }
    }

    /// <summary>The question now on screen ends the page once it is gone.</summary>
    public void CloseAfterDialog() => closePending = true;

    public void DialogClosed()
    {
        if (closePending && !asking())
        {
            Close();
        }
    }

    public void Expire()
    {
        // A question on screen is someone answering: the time counts from when it goes.
        if (asking())
        {
            Touch();
        }
        else if (Held && clock() - touched >= IdleMs)
        {
            Close();
        }
    }

    public void AppDied()
    {
        views.StopAll();
        closePictures();
        withdrawPairing();
        StagedPin = null;
        AskClose();
    }

    private void Close()
    {
        closePending = false;
        StagedPin = null;
        if (Held)
        {
            Held = false;
            resume();
        }
    }
}
