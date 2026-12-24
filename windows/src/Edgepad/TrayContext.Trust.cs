using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
using Edgepad.Blob;
using Edgepad.Bluetooth;
using Edgepad.Controls;
using Edgepad.Dashboard;
using Edgepad.Dispatch;
using Edgepad.Gamepad;
using Edgepad.Injection;
using Edgepad.Macros;
using Edgepad.Net;
using Edgepad.Network;
using Edgepad.Startup;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Ui;
using Edgepad.Updates;
using Microsoft.Win32;
using NAudio.CoreAudioApi;

namespace Edgepad;

internal sealed partial class TrayContext
{
    /// <summary>The trusted phones as the Security window lists them, newest knowledge first: a name Windows or a pairing gave.</summary>
    private List<PhoneEntry> TrustedPhones()
    {
        var pairings = pairedLinks.List();
        var last = trust.Connections.Snapshot();
        return [.. trust.TrustedPhones.Select(address => PhoneEntry.Describe(address, pairings, host.Shown) with { Last = last(address) })];
    }

    /// <summary>
    /// Forgets one trusted phone from the Security window, where connections are already held off. Its Wi-Fi and USB
    /// pairing goes with it, and the PIN-verified list is emptied, so a phone that is trusted again meets the PIN once
    /// more instead of skipping it on one mistaken yes. False, with the owner told why, when it could not be done.
    /// </summary>
    private bool ForgetPhone(IWin32Window owner, PhoneEntry phone)
    {
        var forgotten = trust.ForgetOne(phone.Address);
        var unpaired = phone.LinkId is not { } id || pairedLinks.ForgetOne(id);
        var verifiedForgotten = pin.ForgetVerified();

        // Started before the hold ends, so there is no instant in which this phone would be taken again.
        HangUpForgotten();
        if (forgotten && unpaired && verifiedForgotten)
        {
            Balloon(Strings.Balloon_ForgotOne.Fill(phone.Name, (int)QuietAfterForget.TotalSeconds), ToolTipIcon.Info);
            return true;
        }

        Ask.Message(
            owner,
            Strings.Error_ForgetOne.Fill(pin.Folder, phone.Name),
            Strings.Security_Title,
            MessageBoxIcon.Error);
        return false;
    }

    /// <summary>
    /// Forgets every trusted phone, once the Security window's Forget all question has been answered Forget. Each phone has
    /// to be trusted again, the one connected included. Connections are refused for the quiet period after it. If a file
    /// cannot be removed the owner is told, and the store refuses every phone until a later Forget succeeds.
    /// </summary>
    private void ForgetAllPhones(IWin32Window owner)
    {
        var forgotten = trust.Forget();

        // A forgotten phone that had entered the PIN would otherwise skip it at level 2 after one mistaken yes.
        var verifiedForgotten = pin.ForgetVerified();

        // Started before the hold ends, so there is no instant in which a connection would be taken.
        HangUpForgotten();
        if (!forgotten)
        {
            Ask.Message(
                owner,
                Strings.Error_ForgetAllTrust.Fill(trust.FilePath),
                Strings.Security_Title,
                MessageBoxIcon.Error);
        }

        // The Wi-Fi and USB pairings too, or a forgotten phone would resume its link and only meet the trust
        // question, not a new pairing.
        ForgetPairedLinks(owner);

        if (!verifiedForgotten)
        {
            Ask.Message(
                owner,
                Strings.Error_ForgetAllPin.Fill(pin.Folder),
                Strings.Security_Title,
                MessageBoxIcon.Error);
        }

        if (forgotten)
        {
            Balloon(Strings.Balloon_ForgotAll.Fill((int)QuietAfterForget.TotalSeconds), ToolTipIcon.Info);
        }
    }

    /// <summary>Hangs up on the phones and says, in the header, when they may connect again.</summary>
    private void HangUpForgotten()
    {
        host.HangUp(QuietAfterForget);
        var until = Environment.TickCount64 + (long)QuietAfterForget.TotalMilliseconds;
        ownHangUpUntil = until + 2000;
        statusMemory.Clear();
        statusMemory.Quiet(LaptopStatus.QuietUntil($"{DateTime.Now.Add(QuietAfterForget):t}"), until);

        // Nothing posts a status when the quiet period ends, so a line that names a time would outlive it.
        _ = Task.Delay(QuietAfterForget + TimeSpan.FromSeconds(1)).ContinueWith(
            t => ui.Post(
                _ =>
                {
                    if (shownNow?.Kind == StatusKind.QuietUntil)
                    {
                        ApplyStatus(LaptopStatus.Waiting);
                    }
                },
                null),
            TaskScheduler.Default);
    }

    /// <summary>
    /// Forgets the Wi-Fi and USB pairings, and tells the owner when they could not be. Every way of forgetting phones
    /// (Forget all, Reset PIN in the Security window) goes through here.
    /// </summary>
    private void ForgetPairedLinks(IWin32Window owner)
    {
        if (pairedLinks.Forget())
        {
            return;
        }

        Ask.Message(
            owner,
            Strings.Error_ForgetLinks.Fill(pin.Folder),
            Strings.Security_Title,
            MessageBoxIcon.Error);
    }

    /// <summary>
    /// The Integrations window (stats), not modal: a second click brings the open one to the front.
    /// </summary>
    private void ShowIntegrations()
    {
        if (integrationsWindow is { IsDisposed: false } open)
        {
            open.Activate();
            return;
        }

        var window = new IntegrationsWindow(IntegrationActionsForWindow());
        window.FormClosed += (_, _) => integrationsWindow = null;
        integrationsWindow = window;
        window.Show();
    }

    /// <summary>The For developers window, not modal: a second click brings the open one to the front.</summary>
    private void ShowDevelopers()
    {
        if (developersWindow is { IsDisposed: false } open)
        {
            open.Activate();
            return;
        }

        var window = new DevelopersWindow(IntegrationActionsForWindow());
        window.FormClosed += (_, _) => developersWindow = null;
        developersWindow = window;
        window.Show();
    }

    private IntegrationActions IntegrationActionsForWindow() => new(
        integrations.Settings,
        integrations.Status,
        integrations.ConnectAsync,
        integrations.DisconnectAsync,
        EnsureIntegrationsCurrent,
        integrations.LastHeard,
        text => _ = clipboard.SetTextQuietly(text),
        integrations.Changed,
        integrations.SetDeveloper);

    // Developer mode moved (the window, the tray or the phone). UI thread. The developer window stays open: its switch is how it is turned back on.
    private void OnDeveloperChanged() => ReloadIntegrations();

    private void ReloadIntegrations()
    {
        if (integrationsWindow is { IsDisposed: false } open)
        {
            open.Reload();
        }

        if (developersWindow is { IsDisposed: false } developers)
        {
            developers.Reload();
        }
    }

    /// <summary>
    /// Re-stamps a plugin left behind by an update off the UI thread, then shows the result in an open window. Codex skips
    /// changed hooks without a word until they are trusted again, so that one is said in a balloon, once per re-stamp.
    /// </summary>
    private void EnsureIntegrationsCurrent() => _ = Task.Run(async () =>
    {
        var retrust = await integrations.EnsureCurrentAsync();
        ui.Post(
            _ =>
            {
                ReloadIntegrations();
                if (retrust)
                {
                    Balloon(Strings.Balloon_CodexTrust, ToolTipIcon.Warning, title: Strings.Balloon_CodexTrustTitle);
                }
            },
            null);
    });

    /// <summary>
    /// The Security window, with connections refused while it is open: a connected phone is a keyboard and could
    /// otherwise answer it, or change the level it is held by. The window says so. This is also where trusted phones are
    /// listed and forgotten.
    /// </summary>
    private void ShowSecurity()
    {
        if (securing)
        {
            securityWindow?.Activate();
            return;
        }

        securing = true;
        host.HoldOff();
        network.DropPending();
        try
        {
            var phones = new PhoneActions(TrustedPhones, ForgetPhone, ForgetAllPhones);
            using var window = new SecurityWindow(pin, trust, phones, ForgetPairedLinks, HangUpForgotten);
            securityWindow = window;
            window.ShowDialog();
        }
        finally
        {
            securityWindow = null;
            host.Resume();
            securing = false;
        }
    }

    /// <summary>
    /// Asks the owner whether to trust <paramref name="address"/>, and waits for the answer. Called on a session
    /// thread, which holds the phone's HELLO_ACK until this returns; the question itself is shown on this
    /// context's thread, which owns every window the app has. No answer within <see cref="TrustPromptTimeout"/>
    /// is a no, and so is a session that ends meanwhile (<paramref name="ended"/>: a hold, a hang-up), which also
    /// closes the question. The phone is named as the status line names it once it has connected (SessionHost.Shown).
    /// </summary>
    private bool AskTrust(string address, CancellationToken ended)
    {
        var phone = host.Shown(address);

        // Windows' name for a Bluetooth phone is looked up as it connects and may not be back yet. This is the session's
        // own thread, which is about to block on the owner anyway, so a short wait costs nothing; no name by then, the
        // address stands in as before. The wait is kept (the balloon and the dialog are built from the name, and a
        // question that renames itself under the owner's eyes is worse), but the header says "asking" at once.
        SetStatus(LaptopStatus.Asking(phone));
        for (var tries = 0; tries < 10 && phone == address && !ended.IsCancellationRequested; tries++)
        {
            Thread.Sleep(200);
            phone = host.Shown(address);
        }

        if (phone != address)
        {
            SetStatus(LaptopStatus.Asking(phone));
        }

        var deadline = Environment.TickCount64 + (long)TrustPromptTimeout.TotalMilliseconds;
        var answer = new TaskCompletionSource<bool>(TaskCreationOptions.RunContinuationsAsynchronously);
        ui.Post(
            _ =>
            {
                // Only while the session is still waiting: a question whose answer nobody would read must not
                // be left on screen for the owner to answer.
                if (!answer.Task.IsCompleted && !ended.IsCancellationRequested)
                {
                    // The dialog is kept above other windows, but a game or full-screen video may still hide it,
                    // so the notification is there too.
                    Balloon(Strings.Balloon_WantsToConnect.Fill(phone), ToolTipIcon.Info);
                    answer.TrySetResult(ShowTrustPrompt(phone, address, deadline, ended));
                }
            },
            null);

        bool trusted;
        try
        {
            trusted = answer.Task.Wait(TrustPromptTimeout, ended) && answer.Task.Result;
        }
        catch (OperationCanceledException)
        {
            trusted = false;
        }

        answer.TrySetResult(false);
        Log.Write(trusted ? $"The owner trusted {address}" : $"The owner did not trust {address}");
        return trusted;
    }

    /// <summary>
    /// The question itself: "Trust NAME?" with the address as secondary text, Trust or Don't trust, and Don't trust the
    /// default so a stray Enter trusts nothing. It stays above other windows, counts the seconds down, and answers
    /// itself with Don't trust at <paramref name="deadline"/>, when the session stops waiting, or once
    /// <paramref name="ended"/> is cancelled.
    /// </summary>
    private static bool ShowTrustPrompt(string phone, string address, long deadline, CancellationToken ended)
    {
        var yes = new TaskDialogButton(Strings.Dialog_Trust);
        var no = new TaskDialogButton(Strings.Dialog_DontTrust);
        string Words() =>
            (phone == address ? string.Empty : $"{address}\n\n")
            + Strings.Dialog_TrustText.Fill(PairingPrompt.SecondsLeft(deadline, Environment.TickCount64));
        var page = new TaskDialogPage
        {
            Caption = "Edgepad",
            Heading = Strings.Dialog_TrustHeading.Fill(phone),
            Text = Words(),
            Icon = TaskDialogIcon.Shield,
            RightToLeftLayout = Theme.IsRtl,
            AllowCancel = true,
            Buttons = { yes, no },
            DefaultButton = no,
        };

        // Polled on this thread rather than registered on the token, so the click can never land on a dialog that
        // has already closed.
        using var timeout = new System.Windows.Forms.Timer { Interval = 250 };
        timeout.Tick += (_, _) =>
        {
            if (ended.IsCancellationRequested || Environment.TickCount64 >= deadline)
            {
                timeout.Stop();
                no.PerformClick();
                return;
            }

            page.Text = Words();
        };
        timeout.Start();

        // A tray app cannot take the foreground, so the dialog gets a topmost, invisible owner: a dialog stays above
        // its owner, and the question is no longer opened behind whatever has focus while its clock runs.
        using var owner = new Form
        {
            TopMost = true,
            ShowInTaskbar = false,
            FormBorderStyle = FormBorderStyle.None,
            Opacity = 0,
            StartPosition = FormStartPosition.Manual,
            Location = new Point(-32000, -32000),
            Size = new Size(1, 1),
        };
        try
        {
            owner.Show();
            return TaskDialog.ShowDialog(owner, page, TaskDialogStartupLocation.CenterScreen) == yes;
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            // Refusing is the safe answer when the question cannot even be put.
            Log.Write($"Could not ask whether to trust {address}: {e.Message}");
            return false;
        }
    }

    // SystemEvents raises on its own thread; the icon is the UI thread's.
}
