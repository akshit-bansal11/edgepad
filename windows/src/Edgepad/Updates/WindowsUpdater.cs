using System.ComponentModel;
using System.Diagnostics;
using System.Text;

namespace Edgepad.Updates;

internal enum UpdateOutcome
{
    /// <summary>The verified new copy was started; it asks this one to quit.</summary>
    Started,

    /// <summary>The signature, the list or the hash did not check out. Nothing was put in place.</summary>
    Unverified,

    /// <summary>The network, the disk or the start failed. Nothing was installed.</summary>
    Failed,
}

/// <summary>
/// Replaces the running exe with a newer release. The order is <see cref="UpdateVerifier"/>'s: nothing is renamed to
/// its final name, let alone started, before the signature and the hash both pass. With no key embedded it does nothing.
/// </summary>
internal static class WindowsUpdater
{
    public static async Task<UpdateOutcome> InstallAsync(Version version, string runningPath, IProgress<int>? progress, CancellationToken ct)
    {
        string? partial = null;
        try
        {
            if (!UpdateKey.IsSet)
            {
                return UpdateOutcome.Failed;
            }

            // CODE-D04: two small files with nothing between them, fetched at once. Either one missing still stops here.
            var sumsFetch = UpdateDownload.GetBytesAsync(UpdateCheck.SumsUrl(version), UpdateDownload.MaxSumsBytes, null, ct);
            var sigFetch = UpdateDownload.GetBytesAsync(UpdateCheck.SigUrl(version), UpdateDownload.MaxSignatureBytes, null, ct);
            await Task.WhenAll(sumsFetch, sigFetch);
            var sums = await sumsFetch;
            var sig = await sigFetch;
            if (sums is null || sig is null)
            {
                return UpdateOutcome.Failed;
            }

            if (!UpdateVerifier.VerifySums(sums, sig, UpdateKey.Spki())
                || !UpdateVerifier.TryHashFor(Encoding.UTF8.GetString(sums), UpdateCheck.ExeName(version), out var expected))
            {
                Log.Write($"Edgepad {version}: the signed list did not check out; nothing was installed");
                return UpdateOutcome.Unverified;
            }

            var directory = UpdatePaths.ChooseDirectory(
                Path.GetDirectoryName(runningPath) ?? string.Empty, UpdatePaths.FallbackDirectory(), UpdatePaths.IsWritable);
            Directory.CreateDirectory(directory);
            var target = Path.Combine(directory, UpdateCheck.ExeName(version));
            partial = target + ".download";

            var actual = await UpdateDownload.DownloadAsync(
                UpdateCheck.AssetUrl(version, UpdateCheck.ExeName(version)), target, UpdateDownload.MaxAssetBytes, progress, null, ct);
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
            var start = new ProcessStartInfo(target) { UseShellExecute = false };
            start.ArgumentList.Add(UpdatePaths.ReplacesOption);
            start.ArgumentList.Add(runningPath);
            using var started = Process.Start(start);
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
