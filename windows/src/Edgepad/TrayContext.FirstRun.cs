using System.ComponentModel;
using Edgepad.Startup;
using Edgepad.Ui;

namespace Edgepad;

/// <summary>The first run's questions and the Start with Windows row.</summary>
internal sealed partial class TrayContext
{
    private void SaveStartWithWindows(bool on)
    {
        if (RunAtLogin.Set(on))
        {
            return;
        }

        // The tick must not claim what the registry refused: policy can block the Run key, and the owner would find
        // out at the next sign-in, when Edgepad is not there.
        startWithWindows.Checked = !on;
        Balloon(Strings.Balloon_StartWithWindowsNotSaved, ToolTipIcon.Warning);
    }

    /// <summary>
    /// The first launch's one screen, with Not now the default so a stray Enter opens nothing. Nothing listens until it is
    /// answered, and closing it is not an answer. Not now is saved, so it is never asked again; the switch in the menu
    /// is the way back. It carries the clipboard question too, a separate choice: nothing is shared until it is ticked.
    /// </summary>
    private void AskFirstRun()
    {
        allowingNetwork = true;
        (bool On, bool Share)? answer;
        try
        {
            answer = AskNetwork(firstRun: true);
        }
        finally
        {
            allowingNetwork = false;
        }

        if (answer is not { } chosen)
        {
            // Nothing listens, and the next launch asks again.
            return;
        }

        if (!clipboardSetting.Set(chosen.Share))
        {
            Balloon(Strings.Balloon_ShareClipboardNotSaved, ToolTipIcon.Warning);
        }

        // A dialog holds one tick box, so this third choice is its own short question. Off unless chosen.
        if (AskStartWithWindows() && !RunAtLogin.Set(true))
        {
            Balloon(Strings.Balloon_StartWithWindowsNotSaved, ToolTipIcon.Warning);
        }

        SaveNetwork(chosen.On);
    }

    /// <summary>The first run's third question, with Not now the default. False when declined or when it cannot be put.</summary>
    private static bool AskStartWithWindows()
    {
        var start = new TaskDialogButton(Strings.Dialog_StartWithWindows);
        var notNow = new TaskDialogButton(Strings.Common_NotNow);
        var page = new TaskDialogPage
        {
            Caption = "Edgepad",
            Heading = Strings.Dialog_StartHeading,
            Text = Strings.Dialog_StartText,
            Icon = TaskDialogIcon.Information,
            RightToLeftLayout = Theme.IsRtl,
            Buttons = { start, notNow },
            DefaultButton = notNow,
        };

        try
        {
            return TaskDialog.ShowDialog(page, TaskDialogStartupLocation.CenterScreen) == start;
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            Log.Write($"Could not ask about starting with Windows: {e.Message}");
            return false;
        }
    }
}
