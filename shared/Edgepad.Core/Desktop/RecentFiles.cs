using Edgepad.Transfer;

namespace Edgepad.DesktopApp;

/// <summary>One finished file. <paramref name="Target"/> stays in the engine: the app names a file by its id only.</summary>
internal sealed record RecentFile(uint Id, string Name, ulong Size, bool Sending, bool Failed, OpenTarget? Target, DateTimeOffset When);

/// <summary>The files of this run, newest first, in memory only. Safe from any thread.</summary>
internal sealed class RecentFiles
{
    public const int Max = 50;

    private readonly Lock gate = new();
    private readonly List<RecentFile> files = [];
    private uint last;

    public uint Add(string name, ulong size, bool sending, bool failed, OpenTarget? target, DateTimeOffset now)
    {
        lock (gate)
        {
            files.Insert(0, new RecentFile(++last, name, size, sending, failed, target, now));
            if (files.Count > Max)
            {
                files.RemoveAt(Max);
            }

            return last;
        }
    }

    public IReadOnlyList<RecentFile> All
    {
        get
        {
            lock (gate)
            {
                return [.. files];
            }
        }
    }

    public OpenTarget? Target(uint id) => All.FirstOrDefault(file => file.Id == id)?.Target;
}
