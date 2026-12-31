namespace Edgepad.Trust;

/// <summary>
/// A switch kept as <c>enabled=0|1</c> in a private file, read once and kept. With no file it is <c>whenUnset</c>; with
/// an unreadable one or one holding anything Edgepad would not have written it is <c>whenUnreadable</c>, which is
/// <c>whenUnset</c> unless the switch says otherwise. A switch that lets something leave the laptop is off then.
/// </summary>
internal abstract class SwitchFile
{
    private const string Off = "enabled=0";
    private const string On = "enabled=1";

    private readonly string what;
    private volatile bool enabled;

    /// <param name="path">The file.</param>
    /// <param name="what">The switch's name in a log line, such as "clipboard".</param>
    /// <param name="whenUnset">The value with no file.</param>
    /// <param name="whenUnreadable">The value with a file that cannot be read or understood; null for the same.</param>
    protected SwitchFile(string path, string what, bool whenUnset, bool? whenUnreadable = null)
    {
        FilePath = path;
        this.what = what;
        enabled = Load(path, what, whenUnset, whenUnreadable ?? whenUnset);
    }

    public bool Enabled => enabled;

    protected string FilePath { get; }

    /// <summary>Takes effect at once whatever the disk says; false, logged, means the next launch will not remember it.</summary>
    public bool Set(bool on)
    {
        enabled = on;
        try
        {
            PrivateStorage.Replace(FilePath, temp => File.WriteAllText(temp, (on ? On : Off) + "\n"));
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The {what} setting could not be saved to {FilePath}: {e.Message}");
            return false;
        }
    }

    private static bool Load(string file, string what, bool whenUnset, bool whenUnreadable)
    {
        string text;
        try
        {
            text = File.ReadAllText(file).Trim();
        }
        catch (Exception e) when (e is FileNotFoundException or DirectoryNotFoundException)
        {
            return whenUnset;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The {what} setting could not be read from {file}, so it stays {(whenUnreadable ? "on" : "off")}: {e.Message}");
            return whenUnreadable;
        }

        if (text is not (On or Off))
        {
            Log.Write($"The {what} setting in {file} holds something Edgepad did not write, so it stays {(whenUnreadable ? "on" : "off")}");
            return whenUnreadable;
        }

        return text == On;
    }
}
