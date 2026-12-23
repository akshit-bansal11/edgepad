using System.IO.Pipes;
using System.Security.AccessControl;
using System.Security.Principal;
using System.Text;
using Edgepad.Startup;

namespace Edgepad.Transfer;

/// <summary>
/// Explorer's context menu item (<see cref="ShellMenu"/>) starts <c>Edgepad.exe --send &lt;path&gt;...</c>, which hands the paths to the running copy through
/// this pipe and exits. The pipe is closed to every other user (<see cref="Access"/>) and a line read
/// from it is trusted no further than <see cref="Validate"/>: an existing folder, or a regular file under the transfer cap.
/// </summary>
internal sealed class SendPipe : IDisposable
{
    private const int MaxLine = 32 * 1024;
    private const int MaxTotal = 256 * 1024;
    internal const int MaxFiles = 100;
    private static readonly TimeSpan Patience = TimeSpan.FromSeconds(2);

    // A selection starts a process for each item, and they queue for the one pipe.
    private static readonly TimeSpan ConnectPatience = TimeSpan.FromSeconds(10);
    private static readonly TimeSpan RetryAfter = TimeSpan.FromSeconds(5);

    private readonly Action<IReadOnlyList<string>, int, int> onPaths;
    private readonly CancellationTokenSource stop = new();
    private readonly Lock gatherGate = new();
    private readonly SendGather gather = new();
    private readonly System.Threading.Timer flush;
    private int disposed;

    /// <summary>
    /// One pipe for each user, named after the account's SID: a name shared by everyone is held by the first user's copy,
    /// and a second user's copy could then never receive a Send to.
    /// </summary>
    internal static string PipeName { get; } = "Edgepad.Send." + (WindowsIdentity.GetCurrent().User?.Value ?? "user");

    public SendPipe(Action<IReadOnlyList<string>, int, int> onPaths)
    {
        this.onPaths = onPaths;
        flush = new System.Threading.Timer(_ => Flush(), null, Timeout.InfiniteTimeSpan, Timeout.InfiniteTimeSpan);
        _ = Task.Run(() => ServeAsync(stop.Token), CancellationToken.None);
    }

    /// <summary>
    /// <see cref="Validate"/> for every line: blank lines are ignored, a repeat counts once, at most <see cref="MaxFiles"/> are
    /// kept and the rest are dropped. Skipped is the number of non-blank lines that were not usable files; Over the number past the cap.
    /// </summary>
    internal static (IReadOnlyList<string> Valid, int Skipped, int Over) ValidateAll(IEnumerable<string?> lines)
    {
        var valid = new List<string>();
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        var skipped = 0;
        var over = 0;
        foreach (var line in lines)
        {
            if (string.IsNullOrWhiteSpace(line))
            {
                continue;
            }

            // Past the cap a line is not even looked at, but it still counts, so the toast says files were left out.
            if (valid.Count >= MaxFiles)
            {
                over++;
            }
            else if (Validate(line) is not { } path)
            {
                skipped++;
            }
            else if (seen.Add(path))
            {
                valid.Add(path);
            }
        }

        return (valid, skipped, over);
    }

    /// <summary>The full path when <paramref name="line"/> names an existing folder, or an existing file (not empty; its size is the sender's to check, by the link it goes on); else null. A folder's files are listed later, by <see cref="FolderWalker"/>.</summary>
    internal static string? Validate(string? line)
    {
        if (string.IsNullOrWhiteSpace(line) || line.Length > MaxLine || line.Contains('\0'))
        {
            return null;
        }

        try
        {
            var full = Path.GetFullPath(line.Trim());
            if (Directory.Exists(full))
            {
                return full;
            }

            if (!File.Exists(full))
            {
                return null;
            }

            var length = new FileInfo(full).Length;
            return length > 0 ? full : null;
        }
        catch (Exception e) when (e is ArgumentException or IOException or UnauthorizedAccessException or NotSupportedException)
        {
            return null;
        }
    }

    /// <summary>Hands <paramref name="paths"/> to the running copy over one connection, a path per line. False when none answered.</summary>
    public static bool Send(IEnumerable<string> paths)
    {
        try
        {
            using var client = new NamedPipeClientStream(".", PipeName, PipeDirection.Out);
            client.Connect((int)ConnectPatience.TotalMilliseconds);

            // CurrentUserOnly would compare the token's default owner, which is Administrators when elevated: compare the user.
            if (!User.Equals(client.GetAccessControl().GetOwner(typeof(SecurityIdentifier))))
            {
                Log.Write("Send to: the pipe belongs to another account, nothing was sent");
                return false;
            }

            using var writer = new StreamWriter(client, new UTF8Encoding(false));
            foreach (var path in paths)
            {
                writer.WriteLine(Path.GetFullPath(path));
            }

            writer.Flush();
            return true;
        }
        catch (Exception e) when (e is TimeoutException or IOException or UnauthorizedAccessException or ArgumentException)
        {
            Log.Write($"Send to: no running copy answered: {e.Message}");
            return false;
        }
    }

    /// <summary>
    /// The pipe's access: this account alone, as owner and in the only rule, so an elevated copy still takes the paths of the
    /// same user's Explorer, which runs with normal rights.
    /// </summary>
    internal static PipeSecurity Access(SecurityIdentifier user)
    {
        var security = new PipeSecurity();
        security.SetOwner(user);
        security.SetAccessRuleProtection(isProtected: true, preserveInheritance: false);
        security.AddAccessRule(new PipeAccessRule(user, PipeAccessRights.FullControl, AccessControlType.Allow));
        return security;
    }

    private static SecurityIdentifier User => WindowsIdentity.GetCurrent().User!;

    private async Task ServeAsync(CancellationToken cancel)
    {
        while (!cancel.IsCancellationRequested)
        {
            try
            {
                await using var server = NamedPipeServerStreamAcl.Create(
                    PipeName, PipeDirection.In, 1, PipeTransmissionMode.Byte, PipeOptions.Asynchronous, 0, 0, Access(User));
                await server.WaitForConnectionAsync(cancel);
                using var timeout = CancellationTokenSource.CreateLinkedTokenSource(cancel);
                timeout.CancelAfter(Patience);
                using var reader = new StreamReader(server, new UTF8Encoding(false), false, 1024, leaveOpen: true);
                var lines = new List<string?>();
                var total = 0;
                while (lines.Count < MaxFiles * 2 && total < MaxTotal && await ReadLineAsync(reader, timeout.Token) is { } line)
                {
                    lines.Add(line);
                    total += line.Length + 1;
                }

                var (valid, skipped, over) = ValidateAll(lines);

                // Stopped on a cap: what was left unread is not counted (reading on could block), so at least one is said
                // to be left out. ponytail: a list that ends exactly on a cap also reports one skipped.
                if (lines.Count >= MaxFiles * 2 || total >= MaxTotal)
                {
                    skipped++;
                }

                // Only refused files still reach SendFiles, which says why they were not sent.
                if (valid.Count > 0 || skipped > 0)
                {
                    Gather(valid, skipped, over);
                }
            }
            catch (OperationCanceledException)
            {
                // Stopping, or a client that connected and said nothing: either way the next one is waited for.
            }
            catch (Exception e)
            {
                Log.Write($"Send to pipe ({e.GetType().Name}): {e.Message}");

                // Without a pause a pipe that cannot be made would be tried again as fast as the loop turns.
                try
                {
                    await Task.Delay(RetryAfter, cancel);
                }
                catch (OperationCanceledException)
                {
                    // Stopping.
                }
            }
        }
    }

    private void Gather(IReadOnlyList<string> paths, int skipped, int over)
    {
        lock (gatherGate)
        {
            var now = DateTimeOffset.UtcNow;
            gather.Add(paths, skipped, now, over);
            Arm(now);
        }
    }

    private void Flush()
    {
        IReadOnlyList<string> paths;
        int skipped;
        int over;
        lock (gatherGate)
        {
            var now = DateTimeOffset.UtcNow;
            if (disposed != 0 || gather.Due(now) is not { } wait)
            {
                return;
            }

            if (wait > TimeSpan.Zero)
            {
                Arm(now);
                return;
            }

            (paths, skipped, over) = gather.Take();
        }

        onPaths(paths, skipped, over);
    }

    // Under gatherGate.
    private void Arm(DateTimeOffset now)
    {
        if (disposed == 0 && gather.Due(now) is { } wait)
        {
            _ = flush.Change(wait, Timeout.InfiniteTimeSpan);
        }
    }

    private static async Task<string?> ReadLineAsync(StreamReader reader, CancellationToken cancel)
    {
        var text = new StringBuilder();
        var one = new char[1];
        var ended = false;
        while (true)
        {
            if (await reader.ReadAsync(one.AsMemory(), cancel) != 1)
            {
                ended = true;
                break;
            }

            if (one[0] == '\n')
            {
                break;
            }

            // Past the cap the rest of the line is read and dropped, so its tail is never taken for a path of its own;
            // the head, over the cap, is refused as one skipped path. The pipe's timeout bounds the reading.
            if (text.Length <= MaxLine)
            {
                _ = text.Append(one[0]);
            }
        }

        return ended && text.Length == 0 ? null : text.ToString().TrimEnd('\r');
    }

    public void Dispose()
    {
        // A second call (shutdown reaches this twice on the update hand-over) would cancel a disposed source and throw.
        if (Interlocked.Exchange(ref disposed, 1) != 0)
        {
            return;
        }

        stop.Cancel();
        stop.Dispose();

        lock (gatherGate)
        {
            flush.Dispose();
        }
    }
}
