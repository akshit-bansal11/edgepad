using System.ComponentModel;
using System.Diagnostics;
using Edgepad.Dashboard;
using Edgepad.Net;
using Edgepad.Notify;
using Edgepad.Startup;
using Edgepad.Transfer;
using Edgepad.Ui;

namespace Edgepad;

internal sealed partial class TrayContext
{
    private void WaitForQuit(EventWaitHandle quit)
    {
        try
        {
            quit.WaitOne();
        }
        catch (ObjectDisposedException)
        {
            // This copy is already shutting down.
            return;
        }

        Log.Write("A newer Edgepad, or its setup, asked this one to quit");
        // As the tray's Quit, without its question: dialogs close and a download stops first.
        ui.Post(_ => QuitWhenIdle(), null);
    }

    private async Task StartMediaAsync()
    {
        try
        {
            await media.StartAsync();
        }
        catch (Exception e)
        {
            // Without it the media corner shows nothing; every other control still works.
            Log.Write($"Media sessions unavailable: {e}");
        }
    }

    private async Task StartServerAsync()
    {
        try
        {
            await server.StartAsync();
        }
        catch (Exception e)
        {
            // Top-level boundary of a fire-and-forget task: an escaped exception here would be lost silently.
            Log.Write($"Bluetooth service failed to start: {e}");
            SetStatus(LaptopStatus.BluetoothUnavailable);
        }
    }

    // A method rather than a lambda in the constructor, where the server is not assigned yet. A session can only
    // end once the server has started, after the constructor.
    private void OnSessionEnded(Func<bool> end) => server.OnSessionEnded(end);

    /// <summary>One notice, and what clicking it does. One card at a time, so the last wins.</summary>
    private void Balloon(string text, ToolTipIcon kind, Action? onClick = null, string title = "Edgepad") =>
        notices.Show(new PhoneNotification("", false, "Edgepad", title, text), _ => { }, onClick, CancellationToken.None);

    /// <summary>The first launch of a new exe with the network on: says why Windows is about to ask, then asks.</summary>
    private void FollowExe()
    {
        Balloon(Strings.Balloon_NewFile, ToolTipIcon.Info);
        AllowThenListen();
    }

    /// <summary>Says a macro was added from the phone. Called from a session's thread, so the balloon is posted to the UI thread.</summary>
    private void AnnounceMacro(string name) =>
        ui.Post(_ => Balloon(Strings.Balloon_MacroAdded.Fill(name), ToolTipIcon.Info), null);

    /// <summary>
    /// Restart as administrator: in the menu only while input is being refused, since that is when it is the answer; in
    /// Settings the rest of the time. Never offered to a copy that already has the rights.
    /// </summary>
    private void RefreshAdminRows()
    {
        var offer = !Environment.IsPrivilegedProcess;
        restartAdminRow.Available = offer && inputBlocked;
        restartAdminSettingsRow.Available = offer && !inputBlocked;
        restartSeparator.Available = restartAdminSettingsRow.Available;
        RestyleIfOpen();
    }

    /// <summary>From a session's thread: the injector started or stopped being refused.</summary>
    private void OnInputBlocked(bool blocked) => ui.Post(
        _ =>
        {
            inputBlocked = blocked;
            RefreshAdminRows();
        },
        null);

    /// <summary>A row shown or hidden while the menu is open changes its height, so it is measured again.</summary>
    private void RestyleIfOpen()
    {
        TrayRows.Trim(menu.Items);
        if (menu.Visible)
        {
            menu.Restyle();
        }
    }

    private string PhoneLabel()
    {
        if (host.CurrentAddress is { } address)
        {
            lastPhone = host.Shown(address);
        }

        return lastPhone;
    }

    /// <summary>The pairing window may open behind whatever has focus; the notification is what the owner notices.</summary>
    private void AnnouncePairing(string phoneName, Action front) => ui.Post(
        _ => Balloon(Strings.Balloon_WantsToPair.Fill(phoneName), ToolTipIcon.Info, front),
        null);

    /// <summary>A phone asked for the controller and there is no driver. Once per run; clicking it opens the download.</summary>
    private void OnDriverMissing() => ui.Post(
        _ =>
        {
            if (announcedDriver)
            {
                return;
            }

            announcedDriver = true;
            driverRow.Available = true;
            RestyleIfOpen();
            Balloon(Strings.Balloon_DriverMissing, ToolTipIcon.Info, () => Open(DriverUrl, Strings.What_DriverPage));
        },
        null);

    private void SetStatus(LaptopStatus status) => ui.Post(_ => ApplyStatus(status), null);

    /// <summary>The header, the tooltip, the icon's dot and the connect/drop notice, for one status. On the UI thread only.</summary>
    private void ApplyStatus(LaptopStatus status)
    {
        var now = Environment.TickCount64;
        if (statusMemory.ShouldAnnounce(status, now))
        {
            Balloon(status.Text, ToolTipIcon.Warning);
        }

        var shown = statusMemory.Resolve(status, now);
        shownNow = shown;
        menu.Header.SetStatus(shown);
        icon.Text = TooltipFor(shown.Text);

        var connected = shown.IsConnected;
        if (connected == wasConnected)
        {
            return;
        }

        wasConnected = connected;
        ArmDropCircle();
        if (!connected && inputBlocked)
        {
            // The refusal belonged to the session that just ended.
            inputBlocked = false;
            RefreshAdminRows();
        }

        ApplyTrayIcon();
        if (now - startedAt < SettleMs)
        {
            return;
        }

        // A drop the owner caused (Forget, the Security window) needs no pill; any other is the one they want to see.
        if (connected)
        {
            overlay.ShowNotice(Strings.Phone_Connected);
        }
        else if (!securing && now >= ownHangUpUntil)
        {
            overlay.ShowNotice(Strings.Phone_Disconnected, dropped: true);
        }
    }

    /// <summary>
    /// Starts a copy with administrator rights and quits this one, so the lock is free for it. Declining the UAC prompt
    /// (error 1223) leaves this copy running.
    /// </summary>
    private void RestartAsAdministrator()
    {
        var sid = SingleInstance.CurrentUserSid();
        var path = Environment.ProcessPath;
        if (sid is null || path is null)
        {
            Log.Write("Restart as administrator: the user or the exe path is unknown");
            return;
        }

        // Asked before the new copy starts, so declining leaves exactly one running.
        if (!ConfirmQuit())
        {
            return;
        }

        try
        {
            using var started = Process.Start(new ProcessStartInfo(path, SingleInstance.RestartArguments(sid))
            {
                UseShellExecute = true,
                Verb = "runas",
            });
        }
        catch (Win32Exception e) when (e.NativeErrorCode == SingleInstance.UacDeclined)
        {
            return;
        }
        catch (Exception e) when (e is Win32Exception or InvalidOperationException)
        {
            Log.Write($"Restart as administrator: {e.Message}");
            return;
        }

        QuitWhenIdle();
    }
}
