namespace Edgepad.DesktopApp;

/// <summary>
/// What one command came to: <paramref name="Error"/>, one of <see cref="DesktopError"/>, or null; or a
/// <paramref name="Dialog"/> still to be shown, in which case nothing has been done yet.
/// </summary>
internal readonly record struct DesktopOutcome(string? Error = null, Action? Dialog = null);

/// <summary>
/// The rules every command passes: each is answered once, before any dialog it opens; one dialog at a time; and what
/// changes who is trusted only while the phones are held off. UI thread only.
/// </summary>
internal sealed class DesktopDispatch(
    Func<DesktopCommand, DesktopOutcome> run,
    Func<bool> held,
    Action<uint, string?> answer,
    Action<Action> later,
    Action closed)
{
    public bool DialogOpen { get; private set; }

    /// <summary>The dialog on screen asks about the PIN or about who is trusted.</summary>
    public bool SecurityDialogOpen { get; private set; }

    /// <summary>What changes the PIN or who is trusted.</summary>
    public static bool IsSecurity(DesktopCommand command) => command is DesktopCommand.ChoosePin or DesktopCommand.SaveSecurity
        or DesktopCommand.ForgetDevice or DesktopCommand.ForgetAll or DesktopCommand.ResetSecurity;

    /// <summary>Why Later and Skip are refused, or null.</summary>
    public static string? UpdateRefusal(bool ready, bool installing) =>
        installing ? DesktopError.Busy : ready ? null : DesktopError.NotFound;

    public void Handle(uint id, DesktopCommand command)
    {
        if (IsSecurity(command) && !held())
        {
            answer(id, DesktopError.NotHeld);
            return;
        }

        DesktopOutcome outcome;
        try
        {
            outcome = run(command);
        }
        catch (Exception e)
        {
            // The type only: a command and what it throws can name files and phones.
            Log.Write($"A command of the app failed: {command.GetType().Name}, {e.GetType().Name}");
            answer(id, DesktopError.Failed);
            return;
        }

        if (outcome.Dialog is not { } dialog)
        {
            answer(id, outcome.Error);
            return;
        }

        // Quitting and updating never wait for another dialog: they close it, or ask their own question over it.
        if (command is DesktopCommand.Quit or DesktopCommand.InstallUpdate)
        {
            answer(id, null);
            later(dialog);
            return;
        }

        if (DialogOpen)
        {
            answer(id, DesktopError.Busy);
            return;
        }

        answer(id, null);
        DialogOpen = true;
        SecurityDialogOpen = IsSecurity(command);
        later(() =>
        {
            try
            {
                dialog();
            }
            finally
            {
                DialogOpen = false;
                SecurityDialogOpen = false;
                closed();
            }
        });
    }
}
