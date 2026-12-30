using System.Globalization;

namespace Edgepad.Streaming;

/// <summary>Where a screenshot, a photo or a recording of the phone goes: Edgepad's folder, named for its date and time.</summary>
internal static class SaveNames
{
    public static string Pictures => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyPictures), "Edgepad");

    public static string Videos => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyVideos), "Edgepad");

    /// <summary>A path in <paramref name="folder"/> that no file has yet.</summary>
    public static string Next(string folder, string extension, DateTime at, Func<string, bool> taken)
    {
        var name = string.Create(CultureInfo.InvariantCulture, $"Edgepad {at:yyyy-MM-dd HH-mm-ss}");
        var path = Path.Combine(folder, name + extension);
        for (var n = 2; taken(path); n++)
        {
            path = Path.Combine(folder, string.Create(CultureInfo.InvariantCulture, $"{name} ({n}){extension}"));
        }

        return path;
    }
}
