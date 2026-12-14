import AppKit
import EdgepadCore
import Foundation

extension AppDelegate {
    /// The start-up check and the daily timer, both only while "Check for updates daily" is on (a missing setting
    /// reads as on).
    func scheduleUpdateChecks() {
        updateTimer?.invalidate()
        updateTimer = nil
        guard checksDaily else { return }
        checkForUpdate()
        updateTimer = Timer.scheduledTimer(withTimeInterval: UpdateCheck.every, repeats: true) { [weak self] _ in
            self?.checkForUpdate()
        }
    }

    var checksDaily: Bool {
        UserDefaults.standard.object(forKey: Self.dailyUpdatesKey) as? Bool ?? true
    }

    @objc func toggleDailyUpdates() {
        UserDefaults.standard.set(!checksDaily, forKey: Self.dailyUpdatesKey)
        scheduleUpdateChecks()
    }

    /// One row: "Update available" with Install, Later and Skip inside it. While an install runs the row reads the
    /// download progress and the three are dimmed. An app that cannot replace itself gets "Open the release page"
    /// in place of Install.
    func updateRow(_ version: Version) -> NSMenuItem {
        let busy = updater.installing
        let canInstall = busy || (UpdateKey.isSet && MacUpdater.canReplaceSelf())
        let submenu = NSMenu()
        let first: (String, Selector) =
            canInstall
            ? (tr("Menu_Install", "Install Edgepad %1$@", "\(version)"), #selector(installUpdate))
            : (tr("Menu_UpdateOpenPage", "Open the release page"), #selector(openRelease))
        let rows: [(String, Selector)] = [
            first,
            (tr("Menu_Later", "Later"), #selector(updateLater)),
            (tr("Menu_Skip", "Skip this version"), #selector(skipUpdate)),
        ]
        for (title, action) in rows { submenu.addItem(busy ? disabled(title) : item(title, action)) }
        let parent = group(
            busy ? downloadingTitle(version) : tr("Menu_UpdateAvailable", "Update available: %1$@", "\(version)"),
            submenu)
        updateParent = busy ? parent : nil
        return parent
    }

    private func downloadingTitle(_ version: Version) -> String {
        if updatePercent == UpdateDownload.checking {
            return tr("Menu_Checking", "Checking Edgepad %1$@…", "\(version)")
        }
        if updatePercent < 0 {
            return tr("Menu_DownloadingMb", "Downloading %1$@… %2$@ MB", "\(version)", "\(-1 - updatePercent)")
        }
        return tr("Menu_Downloading", "Downloading %1$@… %2$@%%", "\(version)", "\(updatePercent)")
    }

    private func checkForUpdate() {
        UpdateCheck.latest { [weak self] version in
            DispatchQueue.main.async {
                guard let self, let version, UpdateCheck.isNewer(version, than: self.runningVersion) else { return }
                self.newerVersion = version
                // One notification per version, and none for a skipped version or while "Later" holds.
                if !self.updateChoice.wasNotified(version), self.updateChoice.shouldShow(version, now: Date()) {
                    Log.write("Edgepad \(version) is available")
                    self.updateChoice.markNotified(version)
                    self.notifier?.post(
                        id: "update", title: tr("Note_UpdateTitle", "Edgepad %1$@ is available", "\(version)"),
                        body: tr("Note_UpdateBody", "Click to open the download page."))
                }
            }
        }
    }

    @objc private func updateLater() {
        updateChoice.later(now: Date())
    }

    @objc private func skipUpdate() {
        if let version = newerVersion { updateChoice.skip(version) }
    }

    @objc private func installUpdate() {
        guard let version = newerVersion else { return }
        let decision = UpdatePolicy.decide(
            offered: version, running: runningVersion, skipped: nil, keySet: UpdateKey.isSet)
        switch decision {
        case .install:
            break
        case .installNeedsMajorConfirm:
            let alert = NSAlert()
            alert.messageText = tr(
                "Alert_MajorTitle", "Edgepad %1$@ needs the phone app updated too.", "\(version)")
            alert.informativeText = tr(
                "Alert_MajorBody", "Install both together, or the phone and this Mac will not connect.")
            alert.addButton(withTitle: tr("Common_Install", "Install"))
            alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
            NSApp.activate(ignoringOtherApps: true)
            guard alert.runModal() == .alertFirstButtonReturn else { return }
        case .noKey, .notNewer, .skipped:
            openRelease()
            return
        }
        updatePercent = UpdateDownload.checking
        updater.install(
            version,
            progress: { [weak self] value in
                guard let self else { return }
                self.updatePercent = value
                self.updateParent?.title = self.downloadingTitle(version)
            },
            done: { [weak self] failure in
                guard let failure else { return }
                self?.notifier?.post(
                    id: "update", title: tr("Note_NotUpdated", "Edgepad was not updated"), body: failure)
            }
        )
    }

    @objc func openRelease() {
        open(UpdateCheck.latestUrl)
    }
}
