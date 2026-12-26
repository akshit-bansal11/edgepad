using Edgepad.Ui;
using Edgepad.Updates;

namespace Edgepad;

internal sealed partial class TrayContext
{
    /// <summary>
    /// Asks GitHub which release is newest and, when it is newer than this one and not skipped or put off, shows the
    /// update rows and says so once per version. With no update key embedded the row opens the release page instead.
    /// </summary>
    private async Task CheckForUpdateAsync()
    {
        try
        {
            var latest = await UpdateCheck.LatestAsync();
            if (latest is null || !UpdateCheck.IsNewer(latest, Program.Version))
            {
                return;
            }

            ui.Post(_ => ShowUpdate(latest), null);
        }
        catch (Exception e)
        {
            // Top-level boundary of a fire-and-forget task: an escaped exception here would be lost silently.
            Log.Write($"The update check failed: {e}");
        }
    }

    /// <summary>
    /// The Check for updates now row: asks GitHub and always answers, with the update rows when there is one (even one put
    /// off or skipped, which the owner asked for by clicking), a balloon saying this copy is current, or one saying the
    /// question could not be asked.
    /// </summary>
    private async Task CheckNowAsync()
    {
        try
        {
            var latest = await UpdateCheck.LatestAsync();
            ui.Post(_ => ShowCheckResult(latest), null);
        }
        catch (Exception e)
        {
            // Top-level boundary of a fire-and-forget task: an escaped exception here would be lost silently.
            Log.Write($"The update check failed: {e}");
        }
    }

    private void ShowCheckResult(Version? latest)
    {
        if (installing)
        {
            return;
        }

        if (latest is null)
        {
            Balloon(Strings.Balloon_UpdateCheckFailed, ToolTipIcon.Warning);
        }
        else if (!UpdateCheck.IsNewer(latest, Program.Version))
        {
            Balloon(Strings.Balloon_UpToDate.Fill(Program.Version), ToolTipIcon.Info);
        }
        else
        {
            ShowUpdate(latest, manual: true);
        }
    }

    /// <summary>Shows the rows for <paramref name="version"/> and the tray dot, and says so once per version. UI thread.</summary>
    private void ShowUpdate(Version version, bool manual = false)
    {
        // The rows say how the download goes; the daily check must not overwrite that.
        if (installing)
        {
            return;
        }

        var decision = UpdatePolicy.Decide(version, Program.Version, null, UpdateKey.IsSet);
        if (decision == UpdateDecision.NotNewer || (!manual && !updateChoice.ShouldShow(version, DateTimeOffset.UtcNow)))
        {
            HideUpdateRows();
            return;
        }

        offered = version;
        var canInstall = decision != UpdateDecision.NoKey;
        var text = version.ToString();
        update.Text = Strings.Menu_UpdateVersion.Fill(text);
        update.Available = true;
        update.DropDown = updateMenu;

        // With no update key the first row opens the release page (InstallUpdateAsync does that for a NoKey decision).
        installRow.Text = canInstall ? Strings.Menu_UpdateInstall.Fill(text) : Strings.Menu_UpdateOpenPage;
        installRow.Available = true;
        laterRow.Available = true;
        skipRow.Available = true;
        if (!updateReady)
        {
            updateReady = true;
            ApplyTrayIcon();
        }

        if (manual || !updateChoice.WasNotified(version))
        {
            updateChoice.MarkNotified(version);
            Log.Write($"Edgepad {text} is available");
            Balloon(
                canInstall ? Strings.Balloon_UpdateReady.Fill(text) : Strings.Balloon_UpdateAvailable.Fill(text),
                ToolTipIcon.Info,
                canInstall ? () => _ = InstallUpdateAsync() : () => Open(UpdateCheck.LatestUrl, Strings.What_ReleasePage));
        }
    }

    private void LaterUpdate()
    {
        updateChoice.Later(DateTimeOffset.UtcNow);
        HideUpdateRows();
    }

    private void SkipUpdate()
    {
        if (offered is { } version)
        {
            updateChoice.Skip(version);
        }

        HideUpdateRows();
    }

    private void HideUpdateRows()
    {
        update.Available = false;
        installRow.Available = false;
        laterRow.Available = false;
        skipRow.Available = false;
        if (updateReady)
        {
            updateReady = false;
            ApplyTrayIcon();
        }
    }

    /// <summary>The Install row: confirm a major step, then verify, download and start the new copy. Any failure installs nothing and offers the release page.</summary>
    private async Task InstallUpdateAsync()
    {
        if (installing || offered is not { } version || Environment.ProcessPath is not { } running)
        {
            return;
        }

        installing = true;
        using var deadline = new CancellationTokenSource();
        installDeadline = deadline;
        try
        {
            var decision = UpdatePolicy.Decide(version, Program.Version, null, UpdateKey.IsSet);
            if (decision is not (UpdateDecision.Install or UpdateDecision.InstallNeedsMajorConfirm))
            {
                Open(UpdateCheck.LatestUrl, Strings.What_ReleasePage);
                return;
            }

            if (decision == UpdateDecision.InstallNeedsMajorConfirm
                && !Ask.Confirm(null, Strings.Update_MajorWarning, "Edgepad", MessageBoxIcon.Question, Strings.Update_Install, Strings.Update_NotNow))
            {
                return;
            }

            // Started after the major-version question, so time spent reading it never counts against the install.
            deadline.CancelAfter(UpdateDownload.AssetTimeout);
            Log.Write($"Installing Edgepad {version}");
            SetInstallProgress(version, UpdateDownload.Checking, busy: true);

            // Created here, on the UI thread, so each report is posted back to it.
            var progress = new Progress<int>(percent => SetInstallProgress(version, percent, busy: true));
            var outcome = await WindowsUpdater.InstallAsync(version, running, progress, deadline.Token);
            if (outcome == UpdateOutcome.Unverified)
            {
                Balloon(Strings.Balloon_UpdateUnverified.Fill(version.ToString()), ToolTipIcon.Warning);
            }
            else if (outcome == UpdateOutcome.Elevated)
            {
                // With account control off there is no "start it normally": the release page is the way left.
                Balloon(
                    Strings.Balloon_UpdateElevated.Fill(version.ToString()),
                    ToolTipIcon.Warning,
                    () => Open(UpdateCheck.LatestUrl, Strings.What_ReleasePage));
            }
            else if (outcome == UpdateOutcome.Failed)
            {
                Balloon(
                    Strings.Balloon_UpdateFailed.Fill(version.ToString()),
                    ToolTipIcon.Warning,
                    () => Open(UpdateCheck.LatestUrl, Strings.What_ReleasePage));
            }
        }
        catch (OperationCanceledException) when (quitting)
        {
            // The download's own cleanup has already removed the partial file by the time this runs.
            Log.Write($"Update to {version} cancelled: Edgepad is quitting");
        }
        catch (OperationCanceledException) when (deadline.IsCancellationRequested)
        {
            Log.Write($"Edgepad {version}: the install took longer than {UpdateDownload.AssetTimeout.TotalMinutes:0} minutes and was stopped");
            InstallFailed(version);
        }
        catch (Exception e)
        {
            // Top-level boundary of a fire-and-forget task: an escaped exception here would be lost silently.
            Log.Write($"Edgepad {version} could not be installed: {e}");
            InstallFailed(version);
        }
        finally
        {
            installing = false;
            installDeadline = null;
            SetInstallProgress(version, 0, busy: false);
            if (quitting)
            {
                ExitThread();
            }
        }
    }

    /// <summary>
    /// Whether the app may go on quitting. With no install running, always. During one, asks first. Only asks: nothing
    /// is stopped until the quit really happens (<see cref="QuitWhenIdle"/>), so a quit that fails after this, such as a
    /// declined UAC prompt, leaves the install running.
    /// </summary>
    private bool ConfirmQuit() =>
        !installing
        || Ask.Confirm(null, Strings.Update_QuitWhileDownloading, "Edgepad", MessageBoxIcon.Question, Strings.Update_QuitAnyway, Strings.Update_KeepDownloading);

    /// <summary>
    /// Exits now. With an install running, stops it instead: its cleanup removes the partial download and then ends the app.
    /// </summary>
    private void QuitWhenIdle()
    {
        // As Cancel would: nothing left on screen may hold the loop, and the exit waits for them to go.
        Dialogs.CloseAll();
        if (!installing)
        {
            PostToUi(ExitThread);
            return;
        }

        quitting = true;
        installDeadline?.Cancel();
    }

    private void QuitFromMenu()
    {
        if (ConfirmQuit())
        {
            QuitWhenIdle();
        }
    }

    private void InstallFailed(Version version) =>
        Balloon(
            Strings.Balloon_UpdateFailed.Fill(version.ToString()),
            ToolTipIcon.Warning,
            () => Open(UpdateCheck.LatestUrl, Strings.What_ReleasePage));

    /// <summary>
    /// While an install runs the update row names the phase (checking the signed list, then the download with its percent or,
    /// when the size is unknown, its megabytes) and the rows under it are off; after, they come back. UI thread.
    /// </summary>
    private void SetInstallProgress(Version version, int percent, bool busy)
    {
        var text = version.ToString();
        if (!busy)
        {
            update.Text = Strings.Menu_UpdateVersion.Fill(text);
        }
        else if (percent == UpdateDownload.Checking)
        {
            update.Text = Strings.Menu_UpdateChecking.Fill(text);
        }
        else if (UpdateDownload.IsMegabytes(percent))
        {
            update.Text = Strings.Menu_UpdateDownloadingMb.Fill(text, UpdateDownload.MegabytesOf(percent));
        }
        else
        {
            update.Text = Strings.Menu_UpdateDownloading.Fill(text, percent);
        }

        installRow.Enabled = !busy;
        laterRow.Enabled = !busy;
        skipRow.Enabled = !busy;
    }

    /// <summary>
    /// Once now and once a day after, for a tray app that is left running for weeks; neither when the owner has turned
    /// "Check for updates daily" off.
    /// </summary>
    private void StartUpdateChecks()
    {
        if (updateSetting.Enabled)
        {
            updateTimer.Start();
            _ = CheckForUpdateAsync();
        }
    }

    /// <summary>
    /// The Check for updates daily switch. Off stops the daily timer; on starts it and checks once now. It holds from
    /// this moment whether or not it could be saved.
    /// </summary>
    private void SaveCheckUpdates(bool on)
    {
        if (!updateSetting.Set(on))
        {
            Balloon(Strings.Balloon_CheckUpdatesNotSaved, ToolTipIcon.Warning);
        }

        if (on)
        {
            updateTimer.Start();
            _ = CheckForUpdateAsync();
        }
        else
        {
            updateTimer.Stop();
        }
    }
}
