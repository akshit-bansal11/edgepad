using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Globalization;
using System.Runtime.InteropServices;
using Microsoft.Win32;

namespace Edgepad.Macros;

/// <summary>
/// The picture on a macro button, taken from the thing the button opens.
///
/// This reads files on the laptop and sends pixels to the phone, which is the opposite direction to
/// everything in <see cref="MacroStore"/>, and worth saying plainly: nothing the phone sends ever reaches
/// a path here. The phone asks for "the icons" and gets whatever the owner's own list points at. A macro
/// whose icon cannot be read is a button with a label, not an error.
///
/// Where the picture comes from is decided by <see cref="SourceFor"/> and nothing else, because the three
/// cases behave differently in a way that is easy to get backwards: a program keeps its icon inside itself
/// as a resource, an ordinary document has no icon of its own and borrows its file type's, and a picture
/// IS the icon. Running a .png through the document path would put the image viewer's icon on the button,
/// which looks like a bug in the extractor rather than the wrong branch.
/// </summary>
internal static partial class MacroIcons
{
    /// <summary>
    /// The size asked of the shell, which is the jumbo icon where the program or file type has one. It is
    /// drawn down to the size asked for with bicubic filtering, so a modern icon's 256 image is the one read
    /// rather than whichever image the shell picks and stretches for a size the icon may not carry.
    /// </summary>
    private const int Extract = 256;

    /// <summary>The largest square sent. The source never has more, and scaling it up adds bytes and no detail.</summary>
    internal const int MaxSize = Extract;

    /// <summary>ASSOCSTR_DEFAULTICON: the "file,index" a file type's icon is read from.</summary>
    private const uint DefaultIconString = 15;

    /// <summary>The PNGs already made, so a phone reconnecting costs no work.</summary>
    private static readonly IconCache Cache = new();

    /// <summary>Extensions whose icon lives inside the file as a resource.</summary>
    private static readonly string[] Programs = [".exe", ".dll", ".ico", ".scr", ".cpl"];

    /// <summary>Extensions the platform decodes as an image, which is then the icon itself.</summary>
    private static readonly string[] Pictures = [".png", ".bmp", ".jpg", ".jpeg", ".gif"];

    /// <summary>Where a target's picture comes from, or that there is none.</summary>
    internal enum Source
    {
        /// <summary>A URL, a folder, or a path that is not there: no icon, and the button keeps its name.</summary>
        None,

        /// <summary>A program or an icon file, which carries its own icon as a resource.</summary>
        Resource,

        /// <summary>An ordinary document, which has no icon of its own and shows its file type's.</summary>
        Associated,

        /// <summary>An image file, which is the picture rather than merely having one.</summary>
        Picture,
    }

    /// <summary>
    /// The PNG for <paramref name="macro"/> at <paramref name="size"/>, a tier no larger than
    /// <see cref="MaxSize"/>, or null when it has no readable picture. Safe from any thread; two callers may
    /// extract the same icon at once, which costs a duplicate read and never a wrong answer.
    /// </summary>
    public static byte[]? Png(Macro macro, int size = MacroIconChunks.DefaultSize)
    {
        // A Shortcut's target is a key combination and a Text's is typed text: neither is a path to read a picture from.
        if (macro.Kind != MacroKind.Open)
        {
            return null;
        }

        // The override wins when it is there, and falls through to the target when it is not: a macro whose
        // icon file has been deleted should go back to the program's own icon, not to no icon at all.
        var path = Readable(macro.Icon) ?? Readable(macro.Target);
        if (path is null)
        {
            return null;
        }

        return Cache.Get(path, size, Render);
    }

    /// <summary>
    /// Which of the three ways <paramref name="path"/> yields a picture. Split out and given its own test
    /// because it is the whole decision: the Win32 calls it chooses between cannot be exercised on a build
    /// machine that has no real program icons on it, but which one gets called can.
    /// </summary>
    internal static Source SourceFor(string? name, Func<string, bool>? exists = null)
    {
        if (Readable(name, exists) is not { } path)
        {
            // Folders and URLs land here too. Both could be given an icon — the shell has one for a folder,
            // and a URL's site has a favicon — and neither is worth a web request or a shell interop layer
            // for a button that reads fine with a name on it.
            return Source.None;
        }

        var extension = Path.GetExtension(path);
        if (Programs.Contains(extension, StringComparer.OrdinalIgnoreCase))
        {
            return Source.Resource;
        }

        return Pictures.Contains(extension, StringComparer.OrdinalIgnoreCase) ? Source.Picture : Source.Associated;
    }

    /// <summary>
    /// The file to read a picture from, or null. Every picture is found through here, so this is where a file on another
    /// machine is left alone: looking at it would sign in there. Such a macro keeps its path and still runs when pressed;
    /// its button is the plain one.
    /// </summary>
    private static string? Readable(string? path, Func<string, bool>? exists = null) =>
        string.IsNullOrEmpty(path) ? null : LocalPath.Find(path, exists ?? File.Exists, SearchFolders(), AppPath);

    private static string[] SearchFolders() =>
    [
        Environment.CurrentDirectory,
        Environment.SystemDirectory,
        Environment.GetFolderPath(Environment.SpecialFolder.Windows),
        .. (Environment.GetEnvironmentVariable("PATH") ?? string.Empty).Split(';', StringSplitOptions.RemoveEmptyEntries),
    ];

    private static string? AppPath(string name)
    {
        var key = @"SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\" + name;
        using var found = Registry.CurrentUser.OpenSubKey(key) ?? Registry.LocalMachine.OpenSubKey(key);
        return found?.GetValue(null) as string;
    }

    /// <summary>The PNG for the file at <paramref name="path"/>, or null when it has no readable picture. Not cached; the caller does that.</summary>
    internal static byte[]? PngForPath(string path, int size) => Readable(path) is { } found ? Render(found, size) : null;

    private static byte[]? Render(string path, int size)
    {
        try
        {
            using var source = Load(path);
            if (source is null)
            {
                return null;
            }

            foreach (var side in MacroIconChunks.FallbackChain(size))
            {
                var png = Encode(source, side);
                if (png.Length <= MacroIconChunks.MaxBytes(side))
                {
                    return png;
                }
            }

            Log.Write($"Macro icon from {path} is too heavy even at {MacroIconChunks.Tiers[0]}px and was not sent");
            return null;
        }
        catch (Exception e) when (e is IOException or ArgumentException or UnauthorizedAccessException
            or OutOfMemoryException or ExternalException)
        {
            // GDI+ reports a file it cannot decode as OutOfMemoryException, which is its own long-standing
            // oddity rather than a machine out of memory; ExternalException covers the rest of it. This runs
            // on the session thread, so an escape here would drop the phone's connection over a bad .ico.
            Log.Write($"No icon for {path}: {e.Message}");
            return null;
        }
    }

    private static Bitmap? Load(string path) => SourceFor(path) switch
    {
        Source.Resource => FromIcon(Icon.ExtractIcon(path, 0, Extract)),
        Source.Associated => Associated(path),
        Source.Picture => new Bitmap(path),
        _ => null,
    };

    /// <summary>
    /// A document's file-type icon at <see cref="Extract"/>, read from where the type says its icon lives.
    /// <see cref="Icon.ExtractAssociatedIcon"/> alone answers with a 32 pixel icon, which the phone's big
    /// tiles showed as a blur; it stays as the fallback for a type whose icon is not in a file (a store app's
    /// type names a package resource instead).
    /// </summary>
    private static Bitmap? Associated(string path)
    {
        if (DefaultIcon(Path.GetExtension(path)) is { } icon && File.Exists(icon.File))
        {
            try
            {
                var found = FromIcon(Icon.ExtractIcon(icon.File, icon.Index, Extract));
                if (found is not null)
                {
                    return found;
                }
            }
            catch (Exception e) when (e is IOException or ArgumentException)
            {
                Log.Write($"No {Extract}px type icon in {icon.File}: {e.Message}");
            }
        }

        return FromIcon(Icon.ExtractAssociatedIcon(path));
    }

    /// <summary>The DefaultIcon of <paramref name="extension"/>'s file type, or null when it names none.</summary>
    private static unsafe (string File, int Index)? DefaultIcon(string extension)
    {
        if (string.IsNullOrEmpty(extension))
        {
            return null;
        }

        const int capacity = 1024;
        var buffer = stackalloc char[capacity];
        var length = (uint)capacity;
        return AssocQueryStringW(0, DefaultIconString, extension, null, buffer, ref length) == 0 && length > 1
            ? ParseDefaultIcon(Environment.ExpandEnvironmentVariables(new string(buffer, 0, (int)length - 1)))
            : null;
    }

    /// <summary>
    /// A DefaultIcon value, <c>"C:\path\app.exe",-101</c>, as the file and index <see cref="Icon.ExtractIcon"/>
    /// takes: quotes off, the index after the last comma (a negative one is a resource id), 0 with none.
    /// Null for <c>%1</c>, which means each file is its own icon and is the program case, not a type's.
    /// </summary>
    internal static (string File, int Index)? ParseDefaultIcon(string? value)
    {
        if (string.IsNullOrWhiteSpace(value))
        {
            return null;
        }

        var file = value.Trim();
        var index = 0;
        var comma = file.LastIndexOf(',');
        if (comma > 0 && int.TryParse(file.AsSpan(comma + 1), CultureInfo.InvariantCulture, out var parsed))
        {
            index = parsed;
            file = file[..comma];
        }

        file = file.Trim().Trim('"');
        return file.Length == 0 || file.Contains('%', StringComparison.Ordinal) ? null : (file, index);
    }

    [LibraryImport("shlwapi.dll", StringMarshalling = StringMarshalling.Utf16)]
    private static unsafe partial int AssocQueryStringW(
        uint flags, uint str, string assoc, string? extra, char* output, ref uint length);

    private static Bitmap? FromIcon(Icon? icon)
    {
        if (icon is null)
        {
            return null;
        }

        using (icon)
        {
            return icon.ToBitmap();
        }
    }

    /// <summary>
    /// <paramref name="source"/> as a PNG square of <paramref name="size"/>. Always 32-bit: an icon's
    /// transparent corners have to survive, because the phone draws it on black or on white depending on
    /// its theme, and a picture flattened against the wrong one is a white box on a black screen.
    /// </summary>
    internal static byte[] Encode(Bitmap source, int size)
    {
        using var square = new Bitmap(size, size, PixelFormat.Format32bppArgb);
        using (var graphics = Graphics.FromImage(square))
        {
            graphics.InterpolationMode = InterpolationMode.HighQualityBicubic;
            graphics.PixelOffsetMode = PixelOffsetMode.HighQuality;
            graphics.DrawImage(source, new Rectangle(0, 0, size, size));
        }

        using var stream = new MemoryStream();
        square.Save(stream, ImageFormat.Png);
        return stream.ToArray();
    }
}
