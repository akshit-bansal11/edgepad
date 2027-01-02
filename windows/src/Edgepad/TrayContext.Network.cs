using System.ComponentModel;
using Edgepad.Net;
using Edgepad.Network;
using Edgepad.Power;
using Edgepad.Ui;
using Microsoft.Win32;

namespace Edgepad;

/// <summary>The tray's Wi-Fi and USB rows: the switch, its question, the firewall step, QR pairing and listening.</summary>
internal sealed partial class TrayContext
{
    /// <summary>
    /// The Wi-Fi and USB switch. Turning it on says first what will happen; a no there leaves it off.
    /// </summary>
    private void ToggleNetwork(bool on)
    {
        // The question or the elevation prompt is still open: a second toggle would start a second AllowThenListen.
        if (allowingNetwork)
        {
            networkRow.Checked = !on;
            return;
        }

        var answer = on ? AskNetwork(firstRun: false, null) : null;
        if (on && answer is not { On: true })
        {
            networkRow.Checked = false;

            // The question could not be shown: say so, or the switch would untick itself without a word.
            if (answer is null)
            {
                Balloon(Strings.Error_SettingNotSaved, ToolTipIcon.Warning);
            }

            return;
        }

        SaveNetwork(on);
    }

    /// <summary>
    /// The Wi-Fi and USB question, as one dialog wherever it is asked from. First run adds where Edgepad lives and the
    /// clipboard choice; null means the dialog could not be shown.
    /// </summary>
    private static (bool On, bool Share)? AskNetwork(bool firstRun, IWin32Window? owner = null)
    {
        var allow = new TaskDialogButton(firstRun ? Strings.Dialog_Allow : Strings.Dialog_TurnOn);
        var notNow = new TaskDialogButton(firstRun ? Strings.Common_NotNow : Strings.Common_Cancel);
        var share = firstRun ? new TaskDialogVerificationCheckBox(Strings.Dialog_ShareClipboard) : null;
        var page = new TaskDialogPage
        {
            Caption = firstRun ? "Edgepad" : Strings.Network_Title,
            Heading = firstRun ? Strings.Dialog_NetworkFirstHeading : Strings.Dialog_NetworkHeading,
            Text = firstRun ? $"{Strings.Network_Notice}\n\n{Strings.Network_ClipboardNotice}\n\n{Strings.Network_WhereItLives}" : Strings.Network_Notice,
            Icon = TaskDialogIcon.Shield,
            RightToLeftLayout = Theme.IsRtl,
            Buttons = { allow, notNow },
            DefaultButton = notNow,
            Verification = share,

            // Windows 11 (build 22000) parks a new tray icon behind the ^ arrow, and the first right-click then needs two.
            Footnote = firstRun && Environment.OSVersion.Version.Build >= 22000 ? new TaskDialogFootnote(Strings.Dialog_PinIcon) : null,
        };

        try
        {
            var pressed = owner is null
                ? TaskDialog.ShowDialog(page, TaskDialogStartupLocation.CenterScreen)
                : TaskDialog.ShowDialog(owner, page, TaskDialogStartupLocation.CenterScreen);
            var on = pressed == allow;
            return (on, share?.Checked ?? false);
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            Log.Write($"Could not ask about Wi-Fi and USB phones: {e.Message}");
            return null;
        }
    }

    /// <summary>
    /// Saves the owner's answer and acts on it: turning on runs the firewall step and listens only after it, whatever
    /// it reported, so the rule is in place first. A setting that cannot be saved leaves things as they were.
    /// </summary>
    private void SaveNetwork(bool on)
    {
        if (!networkSettings.SetEnabled(on))
        {
            networkRow.Checked = !on;
            Ask.Message(
                null,
                Strings.Error_SettingNotSaved,
                Strings.Network_Title,
                MessageBoxIcon.Error);
            return;
        }

        if (!on)
        {
            ApplyNetwork();
            return;
        }

        AllowThenListen();
    }

    /// <summary>The firewall step, then listening whatever it reported, so nothing listens before the rule exists.</summary>
    private void AllowThenListen()
    {
        allowingNetwork = true;
        AllowFirewall(allowed =>
        {
            allowingNetwork = false;
            ReportFirewall(allowed);
            ApplyNetwork();
        });
    }

    /// <summary>
    /// Every way to the firewall step. The exe is remembered whatever the answer, so a no is not asked again at the next
    /// launch; the menu's Allow row, shown after a no, is the way back.
    /// </summary>
    private void AllowFirewall(Action<bool> done)
    {
        Firewall.Allow(allowed =>
        {
            if (Environment.ProcessPath is { } exe)
            {
                firewallMemory.Remember(exe);
            }

            done(allowed);
        });
    }

    /// <summary>One notice when the rule did not go in, a declined prompt among the reasons. Asks nothing again.</summary>
    private void ReportFirewall(bool allowed)
    {
        firewallRefused = !allowed;
        RefreshNetworkRows();
        if (!allowed)
        {
            Balloon(
                Strings.Balloon_FirewallNotChanged,
                ToolTipIcon.Warning);
        }
    }

    /// <summary>
    /// The network switch and the rows that hang off it. Run as the menu opens and again whenever the switch, the firewall
    /// step or the listener changes, so an open menu never shows the old answer.
    /// </summary>
    private void RefreshNetworkRows()
    {
        networkRow.Checked = networkSettings.Load().Enabled;
        networkRow.Enabled = !allowingNetwork;
        pairPhoneRow.Enabled = network.Port is not null && qrSetting.Enabled;
        pairPhoneRow.Hint = pairPhoneRow.Enabled ? null : Mnemonic.Plain(qrSetting.Enabled ? Strings.Menu_Network : Strings.Menu_QrPairing);
        qrPairRow.Checked = qrSetting.Enabled;
        networkProblem.Text = Mnemonic.Escape(networkTrouble ?? string.Empty);
        networkProblem.Available = networkRow.Checked && networkTrouble is not null;
        firewallRow.Available = networkRow.Checked && firewallRefused && !allowingNetwork;
        RestyleIfOpen();
    }

    /// <summary>The second-player switch. It holds from this moment whether or not it could be saved; off ends the guest.</summary>
    private void SaveGuest(bool on)
    {
        // The setting first: an admission that ran before it is found by EndGuest, one after it reads it.
        SaveSwitch(guestSetting, on);
        if (!on)
        {
            host.EndGuest();
        }
    }

    /// <summary>
    /// The Pair with a QR code switch. Turning it on first shows the risks and asks once; Cancel leaves it off. Off takes
    /// effect at once: the code on screen dies with its window and the laptop refuses QR pairings. Phones already paired
    /// stay paired either way.
    /// </summary>
    private void SaveQrPairing(bool on)
    {
        if (on && !Ask.Confirm(null, CoreStrings.Qr_Risks, CoreStrings.Qr_Setting, MessageBoxIcon.Warning, Strings.Dialog_TurnOn, Strings.Common_Cancel))
        {
            on = false;
        }

        if (!qrSetting.Set(on))
        {
            Balloon(Strings.Error_SettingNotSaved, ToolTipIcon.Warning);
        }

        network.Qr.Allowed = on;
        if (!on)
        {
            PairPhoneWindow.CloseShown();
        }

        RefreshNetworkRows();
    }

    /// <summary>
    /// The wake switch. Turning it on says what it does and asks once, then Windows asks for administrator rights; turning
    /// it off puts the adapters back, behind the same prompt. A refusal or a failure leaves the switch where it was.
    /// Nothing is elevated without the owner's click.
    /// </summary>
    private void ToggleWake(bool on)
    {
        if (on && !Ask.Confirm(null, Strings.Wake_Explain, "Edgepad", MessageBoxIcon.Information, Strings.Dialog_TurnOn, Strings.Common_Cancel))
        {
            wakeRow.Checked = false;
            return;
        }

        wakeRow.Enabled = false;
        WakeAdapters.Apply(on, pin.Folder, done =>
        {
            wakeRow.Enabled = true;
            if (done == true)
            {
                SaveSwitch(wakeSetting, on);
                if (on)
                {
                    host.AnnounceWake();
                }

                return;
            }

            wakeRow.Checked = !on;
            if (done == false)
            {
                Balloon(Strings.Wake_Failed, ToolTipIcon.Warning);
            }
        });
    }

    /// <summary>
    /// The Remote access row: opens <see cref="RemoteForm"/> when direct remote access is on for this build,
    /// otherwise falls back to the relay address dialog only while the relay is offered.
    /// </summary>
    private void ChangeRemote()
    {
        if (RemoteOffered)
        {
            ShowRemote();
            return;
        }

        if (!RelayOffered)
        {
            return;
        }

        if (Ask.Address(relaySetting.Load()?.Text ?? "") is not { } typed)
        {
            return;
        }

        var next = RelayAddress.Parse(typed);
        if (!relaySetting.Save(next))
        {
            Balloon(Strings.Error_SettingNotSaved, ToolTipIcon.Warning);
            return;
        }

        // Told while the link it may be on still stands, then hung up from here, then switched. Off this thread: telling
        // waits behind whatever is being written to a phone that has vanished.
        _ = relay.Change(
            () =>
            {
                host.AnnounceRelay(next?.Text ?? "");
                host.HangUpRemote();
            },
            next);
    }

    /// <summary>
    /// Opens the direct remote access window under <c>SessionHost.HoldOff</c>, so a connected phone cannot click inside it.
    /// </summary>
    private void ShowRemote()
    {
        if (remoteOpen)
        {
            remoteForm?.Activate();
            return;
        }

        if (remote is not { } activeRemote || remoteStore is not { } activeStore)
        {
            Ask.Message(null, Strings.Remote_Unavailable, Strings.Remote_Title, MessageBoxIcon.Warning);
            return;
        }

        remoteOpen = true;
        host.HoldOff();
        network.DropPending();
        try
        {
            var actions = new RemoteActions(
                List: () =>
                {
                    var allowed = new HashSet<string>(
                        activeStore.Load()?.Phones.Select(p => p.Link) ?? [],
                        StringComparer.OrdinalIgnoreCase);
                    return RemoteRules.BuildRows(
                        pairedLinks.List(),
                        trust.IsPlayerTwoOnly,
                        trust.Connections.Snapshot(),
                        id => allowed.Contains(id) || activeRemote.IsAsked(id));
                },
                HasPin: () => pin.HasPin,
                State: () => activeRemote.State,
                Enable: activeRemote.Enable,
                Disable: activeRemote.Disable,
                Refuse: activeRemote.Refuse,
                HangUp: address => host.HangUpRemote(address),
                DeleteLocal: id =>
                {
                    if (activeStore.Load() is not { } record)
                    {
                        return true;
                    }

                    var remaining = record.Phones.Where(p => !string.Equals(p.Link, id, StringComparison.OrdinalIgnoreCase)).ToList();
                    return remaining.Count == record.Phones.Count || activeStore.Save(record with { Phones = remaining });
                },
                SendRemove: activeRemote.Reconcile,
                WatchState: handler => activeRemote.StateChanged += handler,
                UnwatchState: handler => activeRemote.StateChanged -= handler,
                Allow: activeRemote.Allow);
            using var window = new RemoteForm(actions);
            remoteForm = window;
            window.ShowDialog();
        }
        finally
        {
            remoteForm = null;
            host.Resume();
            remoteOpen = false;
        }
    }

    /// <summary>Listens or stops as network.txt says, and notes why not if it cannot. On the UI thread only.</summary>
    private void ApplyNetwork()
    {
        // The question or the firewall step is open, and the end of that calls this. A wake now must not listen first.
        if (allowingNetwork)
        {
            return;
        }

        host.HangUpNetwork();
        var config = networkSettings.Load();
        if (!config.Enabled)
        {
            network.Stop();
            networkTrouble = null;
        }
        else
        {
            networkTrouble = NetworkStatus.Problem(network.Start(config.Port), network.IsAnnounced);
        }

        RefreshNetworkRows();
    }

    // Sockets opened before sleep may not survive it. Raised on SystemEvents' thread; the listener is the UI thread's.
    private void OnPowerModeChanged(object sender, PowerModeChangedEventArgs e)
    {
        if (e.Mode == PowerModes.Resume)
        {
            ui.Post(
                _ =>
                {
                    ApplyNetwork();
                    relay.Restart();
                    remote?.Restart();
                },
                null);
        }
    }
}
