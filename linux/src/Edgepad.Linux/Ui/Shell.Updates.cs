using Avalonia.Threading;
using Edgepad.Platform;
using Edgepad.Updates;

namespace Edgepad.Ui;

/// <summary>The tray's update rows: the daily check, and finding, deferring, skipping and installing a release.</summary>
internal sealed partial class Shell
{
    /// <summary>
    /// The Check for updates daily switch. Off stops the timer, so no check is made until it is on again; on checks once
    /// now and then daily. An update already found stays in the menu.
    /// </summary>
    private async Task ToggleUpdatesAsync()
    {
        if (!updateSetting.Set(!updateSetting.Enabled))
        {
            await Dialogs.Inform(null, LinuxStrings.Error_NotSavedAfterRestart);
        }

        ApplyUpdateTimer();
        RefreshViews();
    }

    /// <summary>Runs or stops the daily check as the setting says. A manual check does not exist on Linux, so off means none.</summary>
    private void ApplyUpdateTimer()
    {
        var old = Interlocked.Exchange(ref updateTimer, updateSetting.Enabled ? new Timer(_ => _ = Guard(CheckForUpdateAsync), null, TimeSpan.FromSeconds(5), UpdateCheck.Every) : null);
        old?.Dispose();
    }

    /// <summary>Asks GitHub for the newest release; a newer one shows "Update available" and says so once.</summary>
    private async Task CheckForUpdateAsync()
    {
        var latest = await UpdateCheck.LatestAsync();
        if (latest is null)
        {
            return;
        }

        // Skipped, or Later said within a day: no rows and no notice. With no embedded key the rows are only
        // Later and Skip and the notice opens the release page (fail closed).
        var decision = UpdatePolicy.Decide(latest, version, null, UpdateKey.IsSet && UpdateCheck.LinuxName(latest) is not null);
        if (decision is UpdateDecision.NotNewer || !updateChoice.ShouldShow(latest, DateTimeOffset.UtcNow))
        {
            return;
        }

        var number = latest.ToString(3);
        var installable = decision is UpdateDecision.Install or UpdateDecision.InstallNeedsMajorConfirm;
        var needsConfirm = decision is UpdateDecision.InstallNeedsMajorConfirm;
        Dispatcher.UIThread.Post(() =>
        {
            // While an install runs, what is offered stays the release being installed (as on Windows), so a
            // failed install never leaves the menu naming one version while Install fetches another.
            if (installing)
            {
                return;
            }

            offered = latest;
            offeredInstallable = installable;
            offeredNeedsConfirm = needsConfirm;
            tray?.SetUpdate(number, installable);
            fallback?.SetUpdate(number, installable);
        });
        if (!updateChoice.WasNotified(latest))
        {
            updateChoice.MarkNotified(latest);
            Notifier.SendClickable(LinuxStrings.Menu_Update, Say.Format(LinuxStrings.Notice_UpdateAvailable, number), () => Tray.OpenWithDesktop(UpdateCheck.LatestUrl, LinuxStrings.What_ReleasePage));
        }
    }

    private void HideUpdate()
    {
        offered = null;
        tray?.ClearUpdate();
        fallback?.ClearUpdate();
    }

    /// <summary>Later: the update stays out of sight until the next daily check after a day has passed.</summary>
    private void LaterUpdate()
    {
        if (!updateChoice.Later(DateTimeOffset.UtcNow))
        {
            Log.Write("Later could not be saved, so the update will show again after a restart.");
        }

        HideUpdate();
    }

    /// <summary>Skip: this version is never offered again; a newer one is.</summary>
    private void SkipUpdate()
    {
        if (offered is { } skipped && !updateChoice.Skip(skipped))
        {
            Log.Write("Skip could not be saved, so the update will show again after a restart.");
        }

        HideUpdate();
    }

    /// <summary>
    /// Install: verify, download and replace (see <see cref="LinuxUpdater"/>). A different first number asks first, because
    /// the phone must be updated too. Failure installs nothing and says so.
    /// </summary>
    private async Task InstallUpdateAsync()
    {
        if (installing || offered is not { } target || !offeredInstallable)
        {
            return;
        }

        if (offeredNeedsConfirm
            && !await Dialogs.Confirm(null, Say.Format(LinuxStrings.Update_MajorConfirm, target.ToString(3)), LinuxStrings.Common_Install, LinuxStrings.Common_NotNow))
        {
            return;
        }

        // A second click on Install opens a second question; only the first yes installs.
        if (installing)
        {
            return;
        }

        installing = true;
        using var deadline = new CancellationTokenSource(UpdateDownload.AssetTimeout);
        installDeadline = deadline;
        var number = target.ToString(3);
        try
        {
            Log.Write($"Installing Edgepad {number}");
            tray?.SetInstallProgress(number, UpdateDownload.Checking, busy: true);
            fallback?.SetInstallProgress(number, UpdateDownload.Checking, busy: true);

            // Created here, on the UI thread, so each report is posted back to it.
            var progress = new Progress<int>(percent =>
            {
                tray?.SetInstallProgress(number, percent, busy: true);
                fallback?.SetInstallProgress(number, percent, busy: true);
            });
            var outcome = await LinuxUpdater.InstallAsync(target, Path.Combine(Xdg.CacheFolder, "update"), Environment.ProcessPath, progress, deadline.Token);
            switch (outcome)
            {
                case UpdateOutcome.Started:
                    HideUpdate();
                    break;
                case UpdateOutcome.NeedsRoot:
                    HideUpdate();
                    await Dialogs.Inform(null, $"{Say.Format(LinuxStrings.Update_NeedsRoot, target.ToString(3))}\n\n{LinuxUpdater.RootCommand(Path.Combine(Xdg.CacheFolder, "update", UpdateCheck.LinuxName(target) ?? string.Empty), target)}");
                    break;
                case UpdateOutcome.Failed:
                    await Dialogs.Inform(null, LinuxStrings.Update_InstallFailed);
                    break;
                default:
                    break;
            }
        }
        catch (OperationCanceledException) when (quittingDuringInstall)
        {
            // The download's own cleanup has already removed the partial file by the time this runs.
            Log.Write($"Update to {number} cancelled: Edgepad is quitting");
        }
        catch (OperationCanceledException) when (deadline.IsCancellationRequested)
        {
            Log.Write($"Edgepad {number}: the install took longer than {UpdateDownload.AssetTimeout.TotalMinutes:0} minutes and was stopped");
            await Dialogs.Inform(null, LinuxStrings.Update_InstallFailed);
        }
        catch (Exception e)
        {
            // Top-level boundary of a fire-and-forget task: an escaped exception here would be lost silently.
            Log.Write($"Edgepad {number} could not be installed: {e}");
            await Dialogs.Inform(null, LinuxStrings.Update_InstallFailed);
        }
        finally
        {
            installing = false;
            installDeadline = null;
            tray?.SetInstallProgress(number, 0, busy: false);
            fallback?.SetInstallProgress(number, 0, busy: false);
            if (quittingDuringInstall)
            {
                RequestQuit();
            }
        }
    }
}
