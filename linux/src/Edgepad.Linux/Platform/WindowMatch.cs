namespace Edgepad.Platform;

/// <summary>
/// What a window is matched against: <paramref name="Image"/>, the program with its symlinks followed, as
/// /proc/pid/exe reads, and <paramref name="Name"/>, the file name the macro reached it by, for WM_CLASS.
/// </summary>
internal sealed record WindowProgram(string Image, string Name, string? WmClass = null);

/// <summary>Which windows belong to a macro's program. Pure: everything it asks of the machine is passed in.</summary>
internal static class WindowMatch
{
    /// <summary>
    /// The program a macro runs, or null when it is not followed: what goes to xdg-open is a URL, a folder or a
    /// document, and a program that cannot be found has no windows to find.
    /// </summary>
    public static WindowProgram? Program(
        string target,
        Func<string, PathKind> classify,
        string home,
        string? searchPath,
        Func<string, bool> exists,
        Func<string, string?> linkTarget,
        string? arguments = null)
    {
        // Arguments make the launch something else (a program opened on a folder), so its windows are not the macro's.
        if (!string.IsNullOrWhiteSpace(arguments))
        {
            return null;
        }

        var plan = LinuxLauncher.Plan(target, null, classify, home);
        if (plan.File == "xdg-open" || Find(plan.File, searchPath, exists) is not { } path)
        {
            return null;
        }

        return new WindowProgram(linkTarget(path) ?? path, Path.GetFileName(path));
    }

    /// <summary>The <c>.desktop</c> file a macro for a listed app launches (<c>gio launch FILE</c>), or null.</summary>
    public static string? LaunchedEntry(string target, string? arguments) =>
        target == "gio" && LinuxLauncher.SplitArguments(arguments) is ["launch", var entry] ? entry : null;

    /// <summary>
    /// The program of a desktop entry. Its <c>Exec</c> is followed only when it is one program with nothing but field
    /// codes after it (an <c>env</c> prefix aside): with more, as for a web app or a Flatpak, that program's other
    /// windows are not this app's, and only <c>StartupWMClass</c> can tell them apart.
    /// </summary>
    public static WindowProgram? Entry(
        IEnumerable<string> lines,
        Func<string, PathKind> classify,
        string home,
        string? searchPath,
        Func<string, bool> exists,
        Func<string, string?> linkTarget)
    {
        string? exec = null;
        string? wmClass = null;
        foreach (var (key, value) in DesktopEntry.MainGroup(lines))
        {
            if (key == "Exec")
            {
                exec ??= DesktopEntryCatalog.Unescape(value);
            }
            else if (key == "StartupWMClass" && value.Length > 0)
            {
                wmClass ??= DesktopEntryCatalog.Unescape(value);
            }
        }

        var words = LinuxLauncher.SplitArguments(exec)
            .Where(word => word is not ['%', _])
            .SkipWhile(word => word is "env" or "/usr/bin/env" || word.Contains('=', StringComparison.Ordinal))
            .ToList();
        var program = words is [var only] ? Program(only, classify, home, searchPath, exists, linkTarget) : null;
        if (wmClass is null)
        {
            return program;
        }

        return program is null ? new WindowProgram("", wmClass) : program with { WmClass = wmClass };
    }

    /// <summary>
    /// A window is the program's when its process runs that file, or, for wrapper scripts and Electron apps, whose
    /// process is some other file, when either WM_CLASS string is the program's name.
    /// </summary>
    public static bool Belongs(WindowProgram program, string? image, IEnumerable<string> classes) =>
        image == program.Image
        || classes.Any(name => name.Equals(program.Name, StringComparison.OrdinalIgnoreCase)
            || name.Equals(program.WmClass, StringComparison.OrdinalIgnoreCase));

    /// <summary>A file with a slash in it is that path; a bare name is the first hit on PATH, as starting it would find.</summary>
    private static string? Find(string file, string? searchPath, Func<string, bool> exists)
    {
        if (file.Contains('/', StringComparison.Ordinal))
        {
            return exists(file) ? file : null;
        }

        return (searchPath ?? "")
            .Split(':', StringSplitOptions.RemoveEmptyEntries)
            .Select(folder => Path.Combine(folder, file))
            .FirstOrDefault(exists);
    }
}
