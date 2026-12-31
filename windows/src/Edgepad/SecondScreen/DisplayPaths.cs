using System.Diagnostics;
using System.Runtime.InteropServices;
using Edgepad.Streaming;

namespace Edgepad.SecondScreen;

/// <summary>
/// Windows' display paths (QueryDisplayConfig, SetDisplayConfig). Layouts are always supplied path by path and never
/// saved to Windows' database, so a restart cannot bring back one that Edgepad made.
/// </summary>
internal static partial class DisplayPaths
{
    private const uint AllPaths = 1; // QDC_ALL_PATHS
    private const uint ActivePaths = 2; // QDC_ONLY_ACTIVE_PATHS
    private const uint UseSupplied = 0x20;
    private const uint Validate = 0x40;
    private const uint ApplyNow = 0x80;
    private const uint AllowChanges = 0x400;
    private const uint NoMode = 0xFFFFFFFF;
    private const uint PathActive = 1;
    private const uint SourceModeType = 1;
    private const uint Bgra32 = 4; // DISPLAYCONFIG_PIXELFORMAT_32BPP
    private const int InsufficientBuffer = 122;

    internal sealed record ActivePath(ShownScreen Screen, PathInfo Path, ModeInfo Source, ModeInfo? Target);

    /// <summary>The active paths; empty when Windows does not answer.</summary>
    public static List<ActivePath> Read()
    {
        var (paths, modes) = Query(ActivePaths);
        var active = new List<ActivePath>();
        foreach (var path in paths)
        {
            if (path.Source.Mode >= modes.Length)
            {
                continue;
            }

            var source = modes[path.Source.Mode];
            // INTERNAL, embedded DisplayPort, embedded UDI.
            var builtIn = path.Target.Technology is 0x80000000 or 11 or 13;
            var screen = new ShownScreen(
                Id(path.Target.Adapter, path.Target.Id), Id(path.Source.Adapter, path.Source.Id),
                source.X, source.Y, (int)source.Width, (int)source.Height, builtIn);
            active.Add(new(screen, path, source, path.Target.Mode < modes.Length ? modes[path.Target.Mode] : null));
        }

        return active;
    }

    /// <summary>
    /// The GDI device name and the desktop rectangle of this monitor as Windows shows it at this moment; null once it
    /// shows nothing. Any thread.
    /// </summary>
    public static (string Device, Rectangle Bounds)? ShownBy(ScreenId monitor)
    {
        foreach (var path in Read())
        {
            if (path.Screen.Target != monitor)
            {
                continue;
            }

            var name = new SourceName { Type = 1, Size = 84, Adapter = path.Path.Source.Adapter, Id = path.Path.Source.Id };
            return DisplayConfigGetDeviceInfo(ref name) == 0
                ? (name.Device, new Rectangle(path.Screen.X, path.Screen.Y, path.Screen.Width, path.Screen.Height))
                : null;
        }

        return null;
    }

    /// <summary>Whether Windows lists this monitor, active or not.</summary>
    public static bool Listed(ScreenId monitor) => Query(AllPaths).Paths.Any(path => Is(path, monitor));

    /// <summary>Whether Windows shows part of the desktop on this monitor.</summary>
    public static bool Active(ScreenId monitor) => Read().Any(path => path.Screen.Target == monitor);

    public static SecondScreenMode? Current(IReadOnlyList<ActivePath> before, ScreenId ours) =>
        SecondScreenLayout.Classify(Screens(before), Screens(Read()), ours);

    /// <summary>
    /// False when the layout did not take; what is there afterwards is for <see cref="Current"/> to say. Waits for Windows to
    /// accept it and then for it to stay, in this mode and at this size, for 250 ms, trying again for about five seconds:
    /// Windows can refuse while it is still settling a monitor that has just arrived, and it arranges a new monitor from
    /// memory, without saying when it has finished, so a layout it accepted can be replaced by a remembered one a moment later.
    /// </summary>
    public static bool Apply(SecondScreenMode mode, IReadOnlyList<ActivePath> before, ScreenId ours, int width, int height, int refresh)
    {
        var limit = Stopwatch.StartNew();
        while (limit.Elapsed < TimeSpan.FromSeconds(5))
        {
            if (!TryApply(mode, before, ours, width, height, refresh))
            {
                Thread.Sleep(200);
                continue;
            }

            if (Holds(mode, before, ours, width, height))
            {
                return true;
            }

            var shown = Screens(Read()).Where(screen => screen.Target == ours).Select(screen => $"{screen.Width}x{screen.Height}");
            Log.Write($"second screen: Windows put another layout over {mode}, our monitor is {shown.FirstOrDefault("not shown")}");
        }

        return false;
    }

    // The size too: a remembered layout can be in the same mode at the size of an earlier monitor.
    private static bool Holds(SecondScreenMode mode, IReadOnlyList<ActivePath> before, ScreenId ours, int width, int height)
    {
        var watched = Stopwatch.StartNew();
        while (Screens(Read()) is var now && SecondScreenLayout.Classify(Screens(before), now, ours) == mode
            && now.Any(screen => screen.Target == ours && screen.Width == width && screen.Height == height))
        {
            if (watched.ElapsedMilliseconds >= 250)
            {
                return true;
            }

            Thread.Sleep(25);
        }

        return false;
    }

    private static bool TryApply(SecondScreenMode mode, IReadOnlyList<ActivePath> before, ScreenId ours, int width, int height, int refresh)
    {
        var now = Read();
        var candidates = Query(AllPaths).Paths.Where(path => Is(path, ours)).ToArray();
        var laptop = SecondScreenLayout.Laptop(Screens(before));
        var used = now.Select(path => path.Screen).Where(screen => screen.Target != ours).Select(screen => screen.Source).Append(laptop.Source).ToHashSet();
        var free = candidates.Where(path => !used.Contains(Id(path.Source.Adapter, path.Source.Id))).ToArray();
        if (now.Count == 0 || free.Length == 0)
        {
            Log.Write($"second screen: nothing to lay out yet, {now.Count} active, {candidates.Length} paths, {free.Length} free");
            return false;
        }

        var source = free[0].Source;
        var plan = SecondScreenLayout.Plan(mode, Screens(before), Screens(now), ours, Id(source.Adapter, source.Id), width, height);
        var paths = new List<PathInfo>();
        var modes = new List<ModeInfo>();
        var sources = new Dictionary<ScreenId, uint>();
        foreach (var screen in plan)
        {
            var kept = screen.Target == ours ? null : now.Concat(before).FirstOrDefault(other => other.Screen == screen);
            if (kept is not null)
            {
                Add(kept, paths, modes, sources);
                continue;
            }

            var path = free[0];
            path.Source.Adapter = screen.Source == Id(source.Adapter, source.Id)
                ? source.Adapter
                : now.Concat(before).First(other => other.Screen.Source == screen.Source).Path.Source.Adapter;
            path.Source.Id = screen.Source.Id;
            path.Target.Mode = NoMode;
            path.Target.RefreshNumerator = (uint)refresh;
            path.Target.RefreshDenominator = 1;
            path.Target.ScanLine = 1; // progressive
            path.Target.Rotation = 1; // identity
            path.Target.Scaling = 128; // preferred
            path.Flags |= PathActive;
            if (!sources.TryGetValue(screen.Source, out var index))
            {
                index = (uint)modes.Count;
                sources[screen.Source] = index;
                modes.Add(new ModeInfo
                {
                    Type = SourceModeType,
                    Id = screen.Source.Id,
                    Adapter = path.Source.Adapter,
                    Width = (uint)screen.Width,
                    Height = (uint)screen.Height,
                    PixelFormat = Bgra32,
                    X = screen.X,
                    Y = screen.Y,
                });
            }

            path.Source.Mode = index;
            paths.Add(path);
        }

        return Set(paths, modes);
    }

    /// <summary>Puts back the screens as they were, if they are not so already.</summary>
    public static void Restore(IReadOnlyList<ActivePath> before)
    {
        var now = Screens(Read());
        if (now.ToHashSet().SetEquals(Screens(before)) || !SecondScreenLayout.MayRestore(Screens(before), now))
        {
            return;
        }

        var paths = new List<PathInfo>();
        var modes = new List<ModeInfo>();
        var sources = new Dictionary<ScreenId, uint>();
        foreach (var path in before)
        {
            Add(path, paths, modes, sources);
        }

        _ = Set(paths, modes);
    }

    internal static List<ShownScreen> Screens(IReadOnlyList<ActivePath> paths) => [.. paths.Select(path => path.Screen)];

    private static void Add(ActivePath active, List<PathInfo> paths, List<ModeInfo> modes, Dictionary<ScreenId, uint> sources)
    {
        var path = active.Path;
        if (!sources.TryGetValue(active.Screen.Source, out var index))
        {
            index = (uint)modes.Count;
            sources[active.Screen.Source] = index;
            modes.Add(active.Source);
        }

        path.Source.Mode = index;
        path.Target.Mode = NoMode;
        if (active.Target is { } target)
        {
            path.Target.Mode = (uint)modes.Count;
            modes.Add(target);
        }

        paths.Add(path);
    }

    private static bool Set(List<PathInfo> paths, List<ModeInfo> modes)
    {
        PathInfo[] p = [.. paths];
        ModeInfo[] m = [.. modes];
        var call = "SetDisplayConfig (validate)";
        var error = SetDisplayConfig((uint)p.Length, p, (uint)m.Length, m, Validate | UseSupplied | AllowChanges);
        if (error == 0)
        {
            call = "SetDisplayConfig (apply)";
            error = SetDisplayConfig((uint)p.Length, p, (uint)m.Length, m, ApplyNow | UseSupplied | AllowChanges);
        }

        if (error != 0)
        {
            Log.Write($"second screen: {call} refused the layout, error {error}");
        }

        return error == 0;
    }

    private static (PathInfo[] Paths, ModeInfo[] Modes) Query(uint flags)
    {
        int error;
        do
        {
            error = GetDisplayConfigBufferSizes(flags, out var pathCount, out var modeCount);
            if (error != 0)
            {
                break;
            }

            var paths = new PathInfo[pathCount];
            var modes = new ModeInfo[modeCount];
            error = QueryDisplayConfig(flags, ref pathCount, paths, ref modeCount, modes, 0);
            if (error == 0)
            {
                return (paths[..(int)pathCount], modes[..(int)modeCount]);
            }
        }
        while (error == InsufficientBuffer);

        return ([], []);
    }

    private static bool Is(PathInfo path, ScreenId monitor) =>
        path.Target.Available != 0 && Id(path.Target.Adapter, path.Target.Id) == monitor;

    private static ScreenId Id(Luid adapter, uint id) => new(((long)adapter.High << 32) | adapter.Low, id);

    /// <summary>DISPLAYCONFIG_SOURCE_DEVICE_NAME.</summary>
    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    private struct SourceName
    {
        public uint Type;
        public uint Size;
        public Luid Adapter;
        public uint Id;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)]
        public string Device;
    }

    [DllImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static extern int DisplayConfigGetDeviceInfo(ref SourceName request);

    [StructLayout(LayoutKind.Sequential)]
    internal struct Luid
    {
        public uint Low;
        public int High;
    }

    [StructLayout(LayoutKind.Sequential)]
    internal struct PathSource
    {
        public Luid Adapter;
        public uint Id;
        public uint Mode;
        public uint Status;
    }

    [StructLayout(LayoutKind.Sequential)]
    internal struct PathTarget
    {
        public Luid Adapter;
        public uint Id;
        public uint Mode;
        public uint Technology;
        public uint Rotation;
        public uint Scaling;
        public uint RefreshNumerator;
        public uint RefreshDenominator;
        public uint ScanLine;
        public int Available;
        public uint Status;
    }

    [StructLayout(LayoutKind.Sequential)]
    internal struct PathInfo
    {
        public PathSource Source;
        public PathTarget Target;
        public uint Flags;
    }

    /// <summary>DISPLAYCONFIG_MODE_INFO: a source mode or a target mode in the same 48 bytes.</summary>
    [StructLayout(LayoutKind.Explicit, Size = 64)]
    internal struct ModeInfo
    {
        [FieldOffset(0)] public uint Type;
        [FieldOffset(4)] public uint Id;
        [FieldOffset(8)] public Luid Adapter;

        // Source mode.
        [FieldOffset(16)] public uint Width;
        [FieldOffset(20)] public uint Height;
        [FieldOffset(24)] public uint PixelFormat;
        [FieldOffset(28)] public int X;
        [FieldOffset(32)] public int Y;

        // Target mode: the size the monitor is driven at.
        [FieldOffset(40)] public uint SignalWidth;
        [FieldOffset(44)] public uint SignalHeight;

        // The rest of a target mode, carried along unread.
        [FieldOffset(16)] public ulong PixelRate;
        [FieldOffset(24)] public ulong HorizontalSync;
        [FieldOffset(32)] public ulong VerticalSync;
        [FieldOffset(48)] public ulong TotalSize;
        [FieldOffset(56)] public ulong Standard;
    }

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial int GetDisplayConfigBufferSizes(uint flags, out uint paths, out uint modes);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial int QueryDisplayConfig(
        uint flags, ref uint pathCount, [Out] PathInfo[] paths, ref uint modeCount, [Out] ModeInfo[] modes, nint topology);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial int SetDisplayConfig(uint pathCount, [In] PathInfo[] paths, uint modeCount, [In] ModeInfo[] modes, uint flags);
}
