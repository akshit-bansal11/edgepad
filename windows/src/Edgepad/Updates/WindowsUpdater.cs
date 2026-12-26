using System.ComponentModel;
using System.Diagnostics;
using System.Text;
using Edgepad.DesktopApp;

namespace Edgepad.Updates;

internal enum UpdateOutcome
{
    /// <summary>The verified new copy, or setup, was started; it asks this one to quit.</summary>
    Started,

    /// <summary>The signature, the list or the hash did not check out. Nothing was put in place.</summary>
    Unverified,

    /// <summary>The network, the disk or the start failed. Nothing was installed.</summary>
    Failed,

    /// <summary>Edgepad runs as administrator: nothing a user's own program can write is downloaded to be run with that token.</summary>
    Elevated,
}

/// <summary>
/// Replaces the running exe with a newer release: a portable copy with the new exe, an installed one with the new setup,
/// run silently. The order is <see cref="UpdateVerifier"/>'s: nothing is renamed to its final name, let alone started,
/// before the signature and the hash both pass. With no key embedded, or as administrator, it does nothing.
/// </summary>
internal static class WindowsUpdater
{
    /// <summary>What an installed copy's setup is started with: no window, no question, no restart of Windows.</summary>
    internal static readonly string[] SilentSetup = ["/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/SP-"];

    public static Task<UpdateOutcome> InstallAsync(Version version, string runningPath, IProgress<int>? progress, CancellationToken ct)
    {
        if (!UpdateKey.IsSet)
        {
            return Task.FromResult(UpdateOutcome.Failed);
        }

        var installed = InstalledCopy.Is(runningPath);
        var directory = installed
            ? UpdatePaths.FallbackDirectory()
            : UpdatePaths.ChooseDirectory(
                Path.GetDirectoryName(runningPath) ?? string.Empty, UpdatePaths.FallbackDirectory(), UpdatePaths.IsWritable);
        return InstallAsync(
            version, runningPath, installed, Environment.IsPrivilegedProcess, directory, UpdateKey.Spki(), null,
            installed ? RunSetupAsync : StartAsync, progress, ct);
    }

    /// <summary>
    /// The same, with everything it asks of the machine passed in. <paramref name="run"/> starts a program: a setup's exit
    /// code is returned, and a setup that succeeds asks this copy to quit first, so anything but 0 is a failed update; a
    /// new portable exe is not waited for.
    /// </summary>
    internal static async Task<UpdateOutcome> InstallAsync(
        Version version,
        string runningPath,
        bool installed,
        bool elevated,
        string directory,
        byte[] spki,
        HttpMessageHandler? handler,
        Func<ProcessStartInfo, CancellationToken, Task<int>> run,
        IProgress<int>? progress,
        CancellationToken ct)
    {
        // Which copy this is, where it goes and what gets started all rest on what the user's own programs can write (HKCU,
        // the folder, the file): none of it gets this token.
        if (elevated)
        {
            Log.Write($"Edgepad {version}: not installed while Edgepad runs as administrator");
            return UpdateOutcome.Elevated;
        }

        string? partial = null;
        var name = installed ? UpdateCheck.SetupName(version) : UpdateCheck.ExeName(version);
        try
        {
            // CODE-D04: two small files with nothing between them, fetched at once. Either one missing still stops here.
            var sumsFetch = UpdateDownload.GetBytesAsync(UpdateCheck.SumsUrl(version), UpdateDownload.MaxSumsBytes, handler, ct);
            var sigFetch = UpdateDownload.GetBytesAsync(UpdateCheck.SigUrl(version), UpdateDownload.MaxSignatureBytes, handler, ct);
            await Task.WhenAll(sumsFetch, sigFetch);
            var sums = await sumsFetch;
            var sig = await sigFetch;
            if (sums is null || sig is null)
            {
                return UpdateOutcome.Failed;
            }

            if (!UpdateVerifier.VerifySums(sums, sig, spki)
                || !UpdateVerifier.TryHashFor(Encoding.UTF8.GetString(sums), name, out var expected))
            {
                Log.Write($"Edgepad {version}: the signed list did not check out; nothing was installed");
                return UpdateOutcome.Unverified;
            }

            Directory.CreateDirectory(directory);
            // A junction, a subst drive or a mapped drive on the way here is followed now, once: every check below holds
            // the file to this real path, so one that moves afterwards is refused.
            var real = AppFiles.RealFolder(directory);
            if (string.Equals(Path.GetDirectoryName(runningPath), directory, StringComparison.OrdinalIgnoreCase))
            {
                // The new copy may delete the old one only when both are named in the same folder.
                runningPath = Path.Combine(real, Path.GetFileName(runningPath));
            }

            directory = real;
            if (IsLink(directory))
            {
                Log.Write($"Edgepad {version}: the download folder is a link; nothing was installed");
                return UpdateOutcome.Unverified;
            }

            var target = Path.Combine(directory, name);
            partial = target + ".download";

            var actual = await UpdateDownload.DownloadAsync(
                UpdateCheck.AssetUrl(version, name), target, UpdateDownload.MaxAssetBytes, progress, handler, ct);
            if (actual is null)
            {
                return UpdateOutcome.Failed;
            }

            if (!UpdateVerifier.HashesMatch(actual, expected))
            {
                Log.Write($"Edgepad {version}: the download does not match the signed hash; it was discarded");
                return UpdateOutcome.Unverified;
            }

            File.Move(partial, target, overwrite: true);
            partial = null;
            // Held from before the check until the new program has started, a setup until it ends, so that nothing can
            // change it. One that asks this copy to quit is running by then, and Windows lets nobody write a running program.
            await using var held = new FileStream(target, FileMode.Open, FileAccess.Read, FileShare.Read);
            if (CheckedPath(held, target, expected) is not { } checkedPath)
            {
                Log.Write($"Edgepad {version}: the file to start is not the one that was downloaded; it was not run");
                return UpdateOutcome.Unverified;
            }

            if (installed)
            {
                var setup = new ProcessStartInfo(checkedPath) { UseShellExecute = false };
                foreach (var argument in SilentSetup)
                {
                    setup.ArgumentList.Add(argument);
                }

                var code = await run(setup, ct);
                if (code != 0)
                {
                    Log.Write($"Edgepad {version}: its setup ended with {code}");
                }

                return code == 0 ? UpdateOutcome.Started : UpdateOutcome.Failed;
            }

            var start = new ProcessStartInfo(checkedPath) { UseShellExecute = false };
            start.ArgumentList.Add(UpdatePaths.ReplacesOption);
            start.ArgumentList.Add(runningPath);
            _ = await run(start, ct);
            return UpdateOutcome.Started;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or Win32Exception or InvalidOperationException)
        {
            Log.Write($"Edgepad {version} could not be put in place: {e.Message}");
            return UpdateOutcome.Failed;
        }
        finally
        {
            if (partial is not null)
            {
                try
                {
                    File.Delete(partial);
                }
                catch (Exception e) when (e is IOException or UnauthorizedAccessException)
                {
                    Log.Write($"The partial update {partial} could not be removed: {e.Message}");
                }
            }
        }
    }

    /// <summary>
    /// The path to start <paramref name="held"/> by: the one Windows gives the open file, when that is
    /// <paramref name="target"/> with no link in it and the file still has the signed list's digest. Else null.
    /// </summary>
    internal static string? CheckedPath(FileStream held, string target, byte[] expected)
    {
        if (IsLink(target) || Path.GetDirectoryName(target) is not { } folder || IsLink(folder))
        {
            return null;
        }

        try
        {
            var path = AppFiles.RealPath(held, target);
            return UpdateVerifier.HashesMatch(UpdateVerifier.HashFile(held), expected) ? path : null;
        }
        catch (InvalidDataException)
        {
            return null;
        }
    }

    // A junction or a symbolic link. Not every reparse point: a OneDrive folder is one and leads nowhere else.
    private static bool IsLink(string path) =>
        (Directory.Exists(path) ? (FileSystemInfo)new DirectoryInfo(path) : new FileInfo(path)).LinkTarget is not null;

    private static Task<int> StartAsync(ProcessStartInfo start, CancellationToken ct)
    {
        using var started = Process.Start(start);
        return Task.FromResult(0);
    }

    private static async Task<int> RunSetupAsync(ProcessStartInfo start, CancellationToken ct)
    {
        using var setup = Process.Start(start) ?? throw new InvalidOperationException("Setup did not start");
        await setup.WaitForExitAsync(ct);
        return setup.ExitCode;
    }

    /// <summary>Removes the setups earlier updates downloaded. One still running stays until the next start.</summary>
    public static void DeleteSetups(string directory)
    {
        try
        {
            if (!Directory.Exists(directory))
            {
                return;
            }

            foreach (var file in Directory.GetFiles(directory, "Edgepad-*-setup.exe"))
            {
                try
                {
                    File.Delete(file);
                }
                catch (Exception e) when (e is IOException or UnauthorizedAccessException)
                {
                    Log.Write($"A downloaded setup stayed: {e.GetType().Name}");
                }
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"Downloaded setups could not be listed: {e.GetType().Name}");
        }
    }

    /// <summary>
    /// Every start: remembers the exe an update just replaced, and deletes the remembered ones once Windows has restarted
    /// (<see cref="ReplacedExe"/>), each only if <see cref="UpdatePaths.IsReplaceable"/> says it may.
    /// </summary>
    public static async Task CleanReplacedAsync(string? justReplaced, string record, string selfPath, Version self)
    {
        IReadOnlyList<string> delete;
        try
        {
            var remembered = File.Exists(record) ? ReplacedExe.Parse(File.ReadAllText(record)) : null;
            if (justReplaced is not null && !UpdatePaths.IsReplaceable(justReplaced, selfPath, self))
            {
                justReplaced = null;
            }

            var boot = DateTimeOffset.UtcNow - TimeSpan.FromMilliseconds(Environment.TickCount64);
            (delete, var keep) = ReplacedExe.Plan(remembered, justReplaced, boot);
            if (keep is null)
            {
                File.Delete(record);
            }
            else if (keep != remembered)
            {
                if (Path.GetDirectoryName(record) is { } folder)
                {
                    Directory.CreateDirectory(folder);
                }

                File.WriteAllText(record, keep.Format());
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // Nothing remembered, nothing deleted: a leftover exe does no harm.
            Log.Write($"The replaced Edgepad's record could not be kept: {e.GetType().Name}");
            return;
        }

        foreach (var old in delete)
        {
            if (File.Exists(old) && UpdatePaths.IsReplaceable(old, selfPath, self))
            {
                await DeleteAsync(old);
            }
        }
    }

    private static async Task DeleteAsync(string candidate)
    {
        const int tries = 5;
        for (var i = 0; i < tries; i++)
        {
            try
            {
                File.Delete(candidate);
                Log.Write("The replaced Edgepad was removed");
                return;
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                if (i == tries - 1)
                {
                    Log.Write($"The replaced Edgepad could not be removed: {e.Message}");
                    return;
                }
            }

            await Task.Delay(TimeSpan.FromSeconds(1));
        }
    }
}
