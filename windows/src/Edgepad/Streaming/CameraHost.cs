using System.Buffers.Binary;
using System.Collections.Concurrent;
using System.ComponentModel;
using System.Diagnostics;
using System.Text.Json;
using Edgepad.DesktopApp;
using Edgepad.Dispatch;
using Edgepad.Protocol;
using Edgepad.Trust;
using Microsoft.Win32.SafeHandles;

namespace Edgepad.Streaming;

/// <summary>Where "Edgepad Camera" stands. Waiting: a program watches and no picture arrives.</summary>
internal enum CameraHostState
{
    NotInstalled,
    Unsupported,
    Idle,
    Waiting,
    Live,
    Failed,
}

/// <summary>What <see cref="CameraHost"/> needs of the connected phone.</summary>
/// <param name="Link">Stands for the phone's link; null with no phone.</param>
/// <param name="State">The phone's camera as that link knows it.</param>
/// <param name="Ask">Asks for the camera, front or back; false when it could not be asked.</param>
/// <param name="Turn">Turns a camera already asked for to the front or the back.</param>
/// <param name="Stop">Tells the phone to stop its camera.</param>
internal sealed record CameraPhone(Func<object?> Link, Func<StreamState> State, Func<bool, bool> Ask, Action<bool> Turn, Action Stop);

/// <summary>
/// The phone's camera as this laptop's webcam. Runs <c>edgepad-camera-host.exe</c>, which holds "Edgepad Camera" for as long
/// as it runs, hands it the phone's pictures, and asks the phone for them only while a program watches
/// (<see cref="CameraDemand"/>). Any thread.
/// </summary>
internal sealed class CameraHost : IPhoneVideoOut, IDisposable
{
    private const int CameraStream = 3;

    // The frames of camera/host/src/serve.rs: kind u8, length u32 little-endian, payload.
    private const byte Json = 1;
    private const byte Video = 2;
    private const int ReplyCap = 4096;
    private const int QueueLimit = 64;
    private const int TickMs = 500;
    private const int CountedMs = 60_000;

    private static readonly byte[] OffMessage = """{"type":"off"}"""u8.ToArray();

    private readonly CameraPhone phone;
    private readonly Func<ProcessStartInfo>? program;
    private readonly WebcamSetting setting;
    private readonly Lock gate = new();
    private readonly CameraDemand demand = new();
    private readonly RestartBudget budget = new(3, TimeSpan.FromMinutes(5));
    private readonly SafeFileHandle job = KillOnClose.Create();
    private readonly System.Threading.Timer tick;

    // Under the gate.
    private Child? child;
    private IReadOnlyList<FileStream> files = [];
    private CameraHostState? broken;
    private CameraHostState told = CameraHostState.Idle;
    private bool picture;
    private bool programWatching;
    private volatile CameraView? view;
    private (PhoneVideoState State, int Width, int Height) last = (PhoneVideoState.Off, 0, 0);
    private bool mirrored;

    // Which camera is wanted, for as long as Edgepad runs. Written by the window's thread.
    private volatile bool front;
    private bool disposed;
    private int received;
    private int passed;
    private long countedAt = Environment.TickCount64;

    /// <param name="sessions">The connected phone.</param>
    /// <param name="settings">The settings folder, for <c>webcam.txt</c>.</param>
    public CameraHost(SessionHost sessions, string settings)
        : this(
            new CameraPhone(
                () => sessions.PhoneLink,
                () => sessions.PhoneStream(CameraStream),
                front => sessions.StartPhoneStream(CameraStream, front) is null,
                front => sessions.TurnPhoneStream(CameraStream, front),
                () => sessions.StopPhoneStream(CameraStream, always: true)),
            settings)
    {
    }

    /// <param name="phone">The connected phone.</param>
    /// <param name="settings">The settings folder, for <c>webcam.txt</c>.</param>
    /// <param name="program">What to run in place of the camera program; tests only.</param>
    internal CameraHost(CameraPhone phone, string settings, Func<ProcessStartInfo>? program = null)
    {
        this.phone = phone;
        this.program = program;
        setting = new WebcamSetting(Path.Combine(settings, "webcam.txt"));
        tick = new System.Threading.Timer(_ => Tick());
        PhoneVideo.Camera = this;
    }

    /// <summary>Raised on any thread when <see cref="State"/> changes.</summary>
    public event Action? StateChanged;

    public bool Enabled => setting.Enabled;

    public CameraHostState State
    {
        get
        {
            lock (gate)
            {
                return Current();
            }
        }
    }

    /// <summary>Makes the camera appear if it is enabled. Also the way back after it was installed or gave up.</summary>
    public void Start()
    {
        End();
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            budget.Reset();
            broken = null;
            if (Enabled)
            {
                Launch();
            }
        }

        tick.Change(TickMs, Timeout.Infinite);
        Tell();
    }

    /// <summary>Takes effect at once. False means the next launch will not remember it.</summary>
    public bool SetEnabled(bool on)
    {
        var saved = setting.Set(on);
        if (on)
        {
            lock (gate)
            {
                demand.Reopen();
            }
        }
        else if (view is null)
        {
            Stop();
        }

        Start();
        return saved;
    }

    /// <summary>Shows the picture left to right swapped, or as the phone sends it, which is how it starts.</summary>
    public void SetMirror(bool on)
    {
        lock (gate)
        {
            mirrored = on;
            child?.Queue(MirrorMessage(on));
        }
    }

    /// <summary>
    /// The other of the phone's cameras, for the window and the webcam alike. A camera asked for turns now; later asks name
    /// this one too.
    /// </summary>
    // ponytail: a locked phone ignores the turn and the protocol does not say so, so after its unlock one press does
    // nothing; a lens report from the phone would fix it.
    public void Flip()
    {
        front = !front;
        phone.Turn(front);
    }

    /// <summary>Whether the phone's camera is, or is to be, shown in the laptop's window.</summary>
    public bool Viewing => view is not null;

    /// <summary>
    /// Shows the phone's camera in <paramref name="next"/>, or in no window with null. A window counts as a program
    /// watching: the phone is asked for its camera, and told to stop a while after the last of them goes.
    /// </summary>
    public void View(CameraView? next)
    {
        CameraView? old;
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            (old, view) = (view, next);
            if (next is not null)
            {
                demand.Reopen();
                next.State(last.State, last.Width, last.Height);
            }

            Watch();
        }

        old?.Dispose();
        Tell();
    }

    /// <summary>Ends <paramref name="gone"/>'s view, unless another has taken its place.</summary>
    public void Unview(CameraView gone)
    {
        if (ReferenceEquals(view, gone))
        {
            View(null);
        }
    }

    /// <summary>The owner's Stop: the phone's camera stays stopped until no program has watched for a while.</summary>
    public void Stop()
    {
        View(null);
        lock (gate)
        {
            demand.Stopped(phone.Link());
        }

        phone.Stop();
    }

    public void Dispose()
    {
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            disposed = true;
        }

        PhoneVideo.Camera = null;
        if (view is { } shown)
        {
            view = null;
            shown.Dispose();

            // A recording is completed before the app may be gone.
            shown.Ended.Wait(TimeSpan.FromSeconds(3));
        }
        tick.Dispose();
        End();
        foreach (var file in files)
        {
            file.Dispose();
        }

        job.Dispose();
    }

    void IPhoneVideoOut.State(int stream, PhoneVideoState state, int width, int height)
    {
        lock (gate)
        {
            last = (state, width, height);
            view?.State(state, width, height);
            picture = state == PhoneVideoState.Live;
            if (!picture)
            {
                child?.Queue(OffMessage);
            }
        }

        Tell();
    }

    bool IPhoneVideoOut.Unit(int stream, bool key, byte[] frame)
    {
        Interlocked.Increment(ref received);
        var shown = view?.Unit(key, frame) ?? false;
        Child? to;
        lock (gate)
        {
            to = child;
        }

        if (to is null)
        {
            return shown;
        }

        // At most two wait; a late one is dropped, and everything after it up to a key frame.
        if (to.Units.Offer(stream, key, frame, out var ask))
        {
            Interlocked.Increment(ref passed);
            to.Queue([]);
        }

        // The program's own wish for a key frame goes out with the next unit.
        return Interlocked.Exchange(ref to.WantsKey, 0) == 1 || ask || shown;
    }

    private static byte[] MirrorMessage(bool on) =>
        on ? """{"type":"mirror","on":true}"""u8.ToArray() : """{"type":"mirror","on":false}"""u8.ToArray();

    private CameraHostState Current() =>
        broken ?? (!demand.Watched ? CameraHostState.Idle : picture ? CameraHostState.Live : CameraHostState.Waiting);

    private void Tell()
    {
        lock (gate)
        {
            var now = Current();
            if (now == told)
            {
                return;
            }

            told = now;
        }

        StateChanged?.Invoke();
    }

    // Under the gate.
    private void Watch() => demand.Watch(programWatching || view is not null, Environment.TickCount64);

    // One at a time: the timer is set again only when this is done.
    private void Tick()
    {
        var link = phone.Link();
        var state = phone.State();
        // One link's state is never judged as another's.
        if (!ReferenceEquals(link, phone.Link()))
        {
            link = null;
        }

        CameraStep step;
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            step = demand.Next(link, state, Environment.TickCount64);
            Count();
        }

        if (step == CameraStep.Stop)
        {
            phone.Stop();
        }
        else if (step == CameraStep.Ask && link is not null && phone.Ask(front))
        {
            bool wanted;
            lock (gate)
            {
                wanted = demand.Sent(link);
            }

            if (!wanted)
            {
                phone.Stop();
            }
        }

        Tell();
        lock (gate)
        {
            if (!disposed)
            {
                tick.Change(TickMs, Timeout.Infinite);
            }
        }
    }

    // Under the gate. Pictures in and out each minute, so that lag can be located on a device.
    private void Count()
    {
        if (Environment.TickCount64 - countedAt < CountedMs)
        {
            return;
        }

        countedAt = Environment.TickCount64;
        var (inward, outward) = (Interlocked.Exchange(ref received, 0), Interlocked.Exchange(ref passed, 0));
        if (inward > 0)
        {
            Log.Write($"Camera: {inward} pictures from the phone, {outward} passed on, in the last minute");
        }
    }

    // Under the gate. A start that fails counts as a crash.
    private void Launch()
    {
        do
        {
            Process? process = null;
            try
            {
                var start = program?.Invoke() ?? Unpacked();
                start.UseShellExecute = false;
                start.CreateNoWindow = true;
                start.RedirectStandardInput = true;
                start.RedirectStandardOutput = true;
                start.RedirectStandardError = true;
                process = new Process { StartInfo = start };
                process.ErrorDataReceived += (_, e) =>
                {
                    if (!string.IsNullOrEmpty(e.Data))
                    {
                        Log.Write($"Camera program: {e.Data[..Math.Min(e.Data.Length, 200)]}");
                    }
                };
                process.Start();
                KillOnClose.Add(job, process);
                process.BeginErrorReadLine();
                var next = new Child(process);
                child = next;
                if (mirrored)
                {
                    next.Queue(MirrorMessage(true));
                }

                new Thread(() => Write(next)) { IsBackground = true, Name = "camera-write" }.Start();
                new Thread(() => Read(next)) { IsBackground = true, Name = "camera-read" }.Start();
                return;
            }
            catch (Exception e) when (e is Win32Exception or IOException or InvalidDataException or InvalidOperationException
                or UnauthorizedAccessException)
            {
                process?.Dispose();
                Log.Write($"The camera program could not be started: {e.GetType().Name}");
            }
        }
        while (budget.TryTake(DateTimeOffset.UtcNow));

        broken = CameraHostState.Failed;
    }

    // Under the gate. The camera program this exe carries, held so that nothing can change it while it runs.
    private ProcessStartInfo Unpacked()
    {
        var (folder, held) = CameraSetup.Unpack();
        foreach (var file in files)
        {
            file.Dispose();
        }

        files = held;
        return new ProcessStartInfo(AppFiles.RealPath(held[0], Path.Combine(folder, CameraSetup.Host))) { WorkingDirectory = folder };
    }

    // Closing its input tells the program to leave.
    private void End()
    {
        Child? ending;
        lock (gate)
        {
            ending = child;
            child = null;
            programWatching = false;
            Watch();
        }

        if (ending is null)
        {
            return;
        }

        ending.Outgoing.CompleteAdding();
        try
        {
            if (!ending.Process.WaitForExit(TimeSpan.FromSeconds(2)))
            {
                ending.Kill();
                ending.Process.WaitForExit(TimeSpan.FromSeconds(2));
            }
        }
        catch (InvalidOperationException)
        {
            // It never started.
        }

        ending.Dispose();
    }

    // ponytail: a program that stops reading blocks this thread until End kills it; pictures are dropped meanwhile.
    private static void Write(Child to)
    {
        try
        {
            var input = to.Process.StandardInput.BaseStream;
            foreach (var json in to.Outgoing.GetConsumingEnumerable())
            {
                if (json.Length > 0)
                {
                    Put(input, Json, json);
                }

                while (to.Outgoing.Count == 0 && to.Units.Take() is { } unit)
                {
                    Put(input, Video, unit);
                }
            }

            to.Process.StandardInput.Close();
        }
        catch (Exception e) when (e is IOException or InvalidOperationException)
        {
            to.Kill();
        }
    }

    private static void Put(Stream input, byte kind, byte[] payload)
    {
        Span<byte> header = stackalloc byte[5];
        header[0] = kind;
        BinaryPrimitives.WriteUInt32LittleEndian(header[1..], (uint)payload.Length);
        input.Write(header);
        input.Write(payload);
        input.Flush();
    }

    private void Read(Child from)
    {
        try
        {
            var output = from.Process.StandardOutput.BaseStream;
            var header = new byte[5];
            while (true)
            {
                output.ReadExactly(header);
                var length = BinaryPrimitives.ReadUInt32LittleEndian(header.AsSpan(1));
                if (header[0] != Json || length == 0 || length > ReplyCap)
                {
                    Log.Write("The camera program sent what it may not");
                    break;
                }

                var payload = new byte[length];
                output.ReadExactly(payload);
                Heard(from, payload);
            }
        }
        // The end of the stream is an IOException too.
        catch (Exception e) when (e is IOException or InvalidOperationException or JsonException or KeyNotFoundException)
        {
            Log.Write($"The camera program's output ended: {e.GetType().Name}");
        }

        from.Kill();
        Exited(from);
    }

    private void Heard(Child from, byte[] payload)
    {
        using var message = JsonDocument.Parse(payload);
        var root = message.RootElement;
        var type = root.GetProperty("type").GetString();
        lock (gate)
        {
            if (child != from)
            {
                return;
            }

            switch (type)
            {
                case "ready":
                    broken = null;
                    break;
                case "notInstalled":
                    broken = CameraHostState.NotInstalled;
                    break;
                case "unsupported":
                    broken = CameraHostState.Unsupported;
                    break;
                case "inUse":
                    programWatching = root.GetProperty("on").GetBoolean();
                    Watch();
                    break;
                case "keyframe":
                    Interlocked.Exchange(ref from.WantsKey, 1);
                    from.Units.Want(CameraStream);
                    break;
                case "failed":
                    broken = CameraHostState.Failed;
                    Log.Write($"The camera failed: {root.GetProperty("why").GetString()}");
                    break;
                default:
                    break;
            }
        }

        Tell();
    }

    private void Exited(Child gone)
    {
        var mine = false;
        lock (gate)
        {
            if (child == gone)
            {
                mine = true;
                child = null;
                programWatching = false;
                Watch();
                if (!disposed && Enabled)
                {
                    if (budget.TryTake(DateTimeOffset.UtcNow))
                    {
                        Launch();
                    }
                    else
                    {
                        broken = CameraHostState.Failed;
                    }
                }
            }
        }

        // One that End has taken is End's to let go of: it may be waiting on the process this moment.
        if (mine)
        {
            gone.Dispose();
        }

        Tell();
    }

    /// <summary>One run of the program.</summary>
    private sealed class Child(Process process) : IDisposable
    {
        /// <summary>Changed with <see cref="Interlocked"/> only.</summary>
        public int WantsKey;

        public Process Process => process;

        /// <summary>JSON to send; an empty one only wakes the writer for <see cref="Units"/>.</summary>
        public BlockingCollection<byte[]> Outgoing { get; } = new(QueueLimit);

        public VideoQueue Units { get; } = new();

        public void Queue(byte[] payload)
        {
            try
            {
                if (!Outgoing.TryAdd(payload))
                {
                    Kill();
                }
            }
            catch (InvalidOperationException)
            {
                // Closing: there is nobody left to tell.
            }
        }

        public void Kill()
        {
            try
            {
                process.Kill();
            }
            catch (Exception e) when (e is InvalidOperationException or Win32Exception)
            {
                // Gone already.
            }
        }

        public void Dispose()
        {
            // The writer may still be draining the queue, which is left to the collector.
            if (!Outgoing.IsAddingCompleted)
            {
                Outgoing.CompleteAdding();
            }

            process.Dispose();
        }
    }

    private sealed class WebcamSetting(string path) : SwitchFile(path, "webcam", whenUnset: true);
}
