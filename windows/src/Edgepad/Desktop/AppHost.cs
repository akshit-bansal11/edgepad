using System.Collections.Concurrent;
using System.ComponentModel;
using System.Diagnostics;
using System.Text.Json;
using System.Text.Unicode;
using Edgepad.Streaming;
using Microsoft.Win32.SafeHandles;

namespace Edgepad.DesktopApp;

/// <summary>
/// What the engine hears from the app, all on the UI context. <paramref name="Ready"/>: the hellos agreed, send the
/// <see cref="StateMessage"/>; nothing else goes out before it. <paramref name="Died"/>: the app ended on its own; a new one may follow. <paramref name="GaveUp"/>: it
/// ended too often and none follows until <see cref="AppHost.Start"/>.
/// </summary>
internal sealed record AppHostEvents(Action<uint, DesktopCommand> Command, Action Ready, Action Died, Action GaveUp);

/// <summary>Runs the desktop app as a child and speaks <see cref="DesktopWire"/> over its standard input and output.</summary>
internal sealed class AppHost(Func<ProcessStartInfo> start, Func<HelloMessage> hello, SynchronizationContext ui, AppHostEvents events) : IDisposable
{
    /// <summary>Commands posted to the UI and not yet handled; one more ends the app.</summary>
    internal const int PendingLimit = 64;

    private const int QueueLimit = 1000;

    private readonly Lock gate = new();
    private readonly RestartBudget budget = new(3, TimeSpan.FromMinutes(5));
    private readonly SafeFileHandle job = KillOnClose.Create();
    private Child? child;

    // Under the gate. Whether the app may be started again is one question, asked only when one has ended.
    private bool stopped;
    private bool signedOut;
    private long? signOutAsked;
    private System.Threading.Timer? restartLater;

    public TimeSpan HandshakeTimeout { get; init; } = TimeSpan.FromSeconds(10);

    public TimeSpan WriteTimeout { get; init; } = TimeSpan.FromSeconds(10);

    /// <summary>The running app's process id.</summary>
    internal int? ProcessId
    {
        get
        {
            lock (gate)
            {
                return child?.Process.Id;
            }
        }
    }

    /// <summary>How long after Windows asked about signing out the answer may still be out.</summary>
    public TimeSpan SignOutWait { get; init; } = TimeSpan.FromSeconds(10);

    /// <summary>
    /// Windows asks about signing out, which may yet be cancelled: an app that ends now is started again only after
    /// <see cref="SignOutWait"/>, when this is still running.
    /// </summary>
    public void SignOutAsked()
    {
        lock (gate)
        {
            signOutAsked = Environment.TickCount64;
        }
    }

    /// <summary>The sign-out really happens: no app is started any more.</summary>
    public void SignedOut()
    {
        lock (gate)
        {
            signedOut = true;
        }
    }

    /// <summary>Starts the app if it is down, with a full restart budget again.</summary>
    public void Start()
    {
        lock (gate)
        {
            stopped = false;
            budget.Reset();
            if (child is null)
            {
                Launch();
            }
        }
    }

    /// <summary>Asks the app to quit, and ends it if it has not within two seconds.</summary>
    public void Stop()
    {
        Child? ending;
        lock (gate)
        {
            stopped = true;
            restartLater?.Dispose();
            ending = child;
            child = null;
        }

        if (ending is null)
        {
            return;
        }

        ending.Queue(new QuitMessage().Encode());
        ending.Outgoing.CompleteAdding();
        try
        {
            if (!ending.Process.WaitForExit(TimeSpan.FromSeconds(2)))
            {
                ending.Kill();
                // Its files are held for as long as it runs.
                ending.Process.WaitForExit(TimeSpan.FromSeconds(2));
            }
        }
        catch (InvalidOperationException)
        {
            // Already gone and let go of.
        }
    }

    /// <summary>
    /// Queued for the app, from the UI context. Dropped until that app has been given its <see cref="StateMessage"/>,
    /// which covers whatever was dropped: an update never goes out ahead of the state it changes.
    /// </summary>
    public void Send(DesktopMessage message)
    {
        Child? to;
        lock (gate)
        {
            to = child;
        }

        if (to is { Greeted: true } && (to.Ready || message is StateMessage))
        {
            to.Queue(message.Encode());
            to.Ready = true;
        }
    }

    public void Dispose()
    {
        Stop();
        job.Dispose();
    }

    /// <summary>
    /// One framed unit of video for the app, from any thread; dropped while the app is behind or away. True: a key frame
    /// is to be asked for. It goes out only when no message waits.
    /// </summary>
    public bool SendVideo(int stream, bool key, byte[] frame)
    {
        Child? to;
        lock (gate)
        {
            to = child;
        }

        if (to is not { Ready: true })
        {
            return false;
        }

        if (to.Units.Offer(stream, key, frame, out var ask))
        {
            // Wakes the writer.
            to.Queue([]);
        }

        return ask;
    }

    /// <summary>The app's decoder asked for a key frame.</summary>
    public void WantKey(int stream)
    {
        lock (gate)
        {
            child?.Units.Want(stream);
        }
    }

    /// <summary>A child gets no console, pipes for both directions, and when elevated no say from the user's environment.</summary>
    internal static ProcessStartInfo Harden(ProcessStartInfo info, bool elevated)
    {
        if (!Path.IsPathFullyQualified(info.FileName))
        {
            throw new ArgumentException("A program is started by its full path only", nameof(info));
        }

        info.UseShellExecute = false;
        info.CreateNoWindow = true;
        info.RedirectStandardInput = true;
        info.RedirectStandardOutput = true;
        info.WorkingDirectory = Path.GetDirectoryName(info.FileName);
        if (elevated)
        {
            foreach (var name in info.Environment.Keys.Where(k => k.StartsWith("WEBVIEW2_", StringComparison.OrdinalIgnoreCase)).ToList())
            {
                info.Environment.Remove(name);
            }
        }

        return info;
    }

    /// <summary>Under the gate. A start that fails counts as a crash.</summary>
    private void Launch()
    {
        do
        {
            Process? process = null;
            try
            {
                process = new Process { StartInfo = Harden(start(), Environment.IsPrivilegedProcess), EnableRaisingEvents = true };
                var next = new Child(process);
                process.Exited += (_, _) => Exited(next);
                process.Start();
                KillOnClose.Add(job, process);
                child = next;
                next.Queue(hello().Encode());
                next.Watch(HandshakeTimeout, WriteTimeout);
                new Thread(() => Write(next)) { IsBackground = true, Name = "app-write" }.Start();
                new Thread(() => Read(next)) { IsBackground = true, Name = "app-read" }.Start();
                return;
            }
            // What unpacking and starting can throw. A null or out-of-range argument is a mistake in the code, and is not caught.
            catch (Exception e) when (e is Win32Exception or IOException or InvalidDataException or InvalidOperationException
                or UnauthorizedAccessException or (ArgumentException and not (ArgumentNullException or ArgumentOutOfRangeException)))
            {
                process?.Dispose();
                Log.Write($"The app could not be started: {e.GetType().Name}");
            }
        }
        while (budget.TryTake(DateTimeOffset.UtcNow));

        Post(events.GaveUp);
    }

    private void Exited(Child gone)
    {
        lock (gate)
        {
            gone.Dispose();
            if (child != gone)
            {
                return;
            }

            child = null;

            // Always, for Stop has let go of the child it ends. Posted before the next start, so the clean-up runs before
            // that one's Ready.
            Post(events.Died);
            if (signOutAsked is { } asked && Environment.TickCount64 - asked < SignOutWait.TotalMilliseconds)
            {
                restartLater?.Dispose();
                restartLater = new System.Threading.Timer(_ => Restart(), null, SignOutWait, Timeout.InfiniteTimeSpan);
            }
            else
            {
                Restart();
            }
        }
    }

    private void Restart()
    {
        lock (gate)
        {
            if (stopped || signedOut || child is not null)
            {
                return;
            }

            if (budget.TryTake(DateTimeOffset.UtcNow))
            {
                Launch();
            }
            else
            {
                Post(events.GaveUp);
            }
        }
    }

    private void Post(Action action) => ui.Post(_ => action(), null);

    private static void Write(Child to)
    {
        try
        {
            var input = to.Process.StandardInput.BaseStream;
            foreach (var payload in to.Outgoing.GetConsumingEnumerable())
            {
                if (payload.Length > 0)
                {
                    Put(to, input, DesktopWire.Json, payload);
                }

                while (to.Outgoing.Count == 0 && to.Units.Take() is { } unit)
                {
                    Put(to, input, DesktopWire.Video, unit);
                }
            }

            // The end of its input tells the app to leave.
            to.Process.StandardInput.Close();
        }
        catch (Exception e) when (e is IOException or InvalidOperationException)
        {
            to.Kill();
        }
    }

    private static void Put(Child to, Stream input, byte kind, byte[] payload)
    {
        to.WritingSince = Environment.TickCount64;
        DesktopWire.Write(input, kind, payload);
        input.Flush();
        to.WritingSince = 0;
    }

    private void Read(Child from)
    {
        try
        {
            var output = from.Process.StandardOutput.BaseStream;
            while (true)
            {
                var (kind, payload) = DesktopWire.Read(output, DesktopWire.ToEngineCap);
                if (kind != DesktopWire.Json || !Receive(from, payload))
                {
                    Log.Write("The app sent what it may not");
                    break;
                }
            }
        }
        // The end of the stream is an IOException too.
        catch (Exception e) when (e is IOException or InvalidDataException or InvalidOperationException or JsonException or NotSupportedException)
        {
            Log.Write($"The app's output ended: {e.GetType().Name}");
        }

        from.Kill();
    }

    /// <summary>False ends the app.</summary>
    private bool Receive(Child from, byte[] payload)
    {
        if (!from.Greeted)
        {
            var ours = hello();
            if (!Utf8.IsValid(payload)
                || JsonSerializer.Deserialize(payload, DesktopJson.Default.DesktopMessage) is not HelloMessage theirs
                || theirs.ProtocolVersion != ours.ProtocolVersion || theirs.Version != ours.Version)
            {
                return false;
            }

            from.Greeted = true;
            PostFrom(from, events.Ready);
            return true;
        }

        var accepted = DesktopCommand.TryParse(payload, out var id, out var command);
        if (id is not { } number)
        {
            return false;
        }

        if (accepted && command is not null)
        {
            if (Interlocked.Increment(ref from.Pending) > PendingLimit)
            {
                return false;
            }

            PostFrom(from, () =>
            {
                Interlocked.Decrement(ref from.Pending);
                events.Command(number, command);
            });
        }
        else
        {
            from.Queue(new AnswerMessage(number, false, DesktopError.Invalid).Encode());
        }

        return true;
    }

    /// <summary>Nothing is heard from an app that has since gone.</summary>
    private void PostFrom(Child from, Action action) => Post(() =>
    {
        bool current;
        lock (gate)
        {
            current = child == from;
        }

        if (current)
        {
            action();
        }
    });

    /// <summary>One run of the app.</summary>
    private sealed class Child(Process process) : IDisposable
    {
        private readonly long started = Environment.TickCount64;
        private System.Threading.Timer? watchdog;
        private long writingSince;
        private volatile bool greeted;

        /// <summary>Changed with <see cref="Interlocked"/> only.</summary>
        public int Pending;

        public Process Process => process;

        public BlockingCollection<byte[]> Outgoing { get; } = new(QueueLimit);

        public VideoQueue Units { get; } = new();

        /// <summary>Its hello was accepted.</summary>
        public bool Greeted
        {
            get => greeted;
            set => greeted = value;
        }

        /// <summary>The state has been queued for it. UI context only.</summary>
        public bool Ready { get; set; }

        /// <summary>When the write now under way began; 0 while there is none.</summary>
        public long WritingSince
        {
            get => Interlocked.Read(ref writingSince);
            set => Interlocked.Exchange(ref writingSince, value);
        }

        /// <summary>No JSON is ever dropped: an app too far behind, or a message too large to send, ends it instead.</summary>
        public void Queue(byte[] payload)
        {
            try
            {
                if (payload.Length > DesktopWire.ToAppCap || !Outgoing.TryAdd(payload))
                {
                    Kill();
                }
            }
            catch (InvalidOperationException)
            {
                // Closing: there is nobody left to tell.
            }
        }

        /// <summary>A blocked pipe write cannot be cancelled, so the hello and each write are timed from outside.</summary>
        public void Watch(TimeSpan handshake, TimeSpan write)
        {
            var every = TimeSpan.FromMilliseconds(Math.Min(handshake.TotalMilliseconds, write.TotalMilliseconds) / 4);
            watchdog = new System.Threading.Timer(
                _ =>
                {
                    var now = Environment.TickCount64;
                    var since = WritingSince;
                    if ((!Greeted && now - started > handshake.TotalMilliseconds) || (since != 0 && now - since > write.TotalMilliseconds))
                    {
                        Kill();
                    }
                },
                null,
                every,
                every);
        }

        public void Kill()
        {
            try
            {
                process.Kill(entireProcessTree: true);
            }
            catch (Exception e) when (e is InvalidOperationException or Win32Exception or AggregateException)
            {
                // Gone already.
            }
        }

        public void Dispose()
        {
            watchdog?.Dispose();
            // The writer may still be draining the queue, which is left to the collector.
            if (!Outgoing.IsAddingCompleted)
            {
                Outgoing.CompleteAdding();
            }

            process.Dispose();
        }
    }
}
