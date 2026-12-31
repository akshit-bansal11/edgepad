using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.Globalization;
using System.Runtime.InteropServices;
using Microsoft.Win32;

namespace Edgepad.Ui;

/// <summary>The weights the design uses. Lato ships each as its own file, so this is a choice of file, not a flag.</summary>
internal enum Weight
{
    Regular,
    Bold,
    Black,
}

/// <summary>
/// Edgepad 2.0's colours, the same two sets the phone draws with. The laptop follows Windows' own light or dark
/// app mode rather than having a setting of its own: the tray menu sits next to the system's, and one that
/// ignored the mode would be the only white menu on a dark taskbar.
/// </summary>
internal sealed record Palette(
    Color Card,
    Color Line,
    Color Faint,
    Color Ink,
    Color Dim,
    Color Accent,
    Color OnAccent,
    Color AccentSoft,
    Color Off,
    Color Danger,
    bool IsDark)
{
    private const int HairlineAlpha = 31;

    /// <summary>True for the set built from Windows' contrast theme: borders are thicker and nothing relies on a tint.</summary>
    public bool HighContrast { get; init; }

    /// <summary>
    /// Dividers and outlines drawn on a card: the ink at low alpha, so the contrast is the same over any surface (DES-D22).
    /// Line stays the opaque twin for what cannot take alpha, such as the window border Windows draws. A contrast theme
    /// keeps its solid colour.
    /// </summary>
    public Color Hairline => HighContrast ? Line : Color.FromArgb(HairlineAlpha, Ink);

    public static readonly Palette Dark = new(
        Hex(0x1B1C20), Hex(0x2B2D33), Hex(0x24262B), Hex(0xF2F3F5), Hex(0x9A9CA3), Hex(0x4DA3FF),
        Hex(0x0B1A2E), Hex(0x1B2A3D), Hex(0x666971), Hex(0xFF6961), IsDark: true);

    public static readonly Palette Light = new(
        Hex(0xFFFFFF), Hex(0xE3E5EA), Hex(0xEBEDF2), Hex(0x16171A), Hex(0x62656D), Hex(0x0068D6),
        Hex(0xFFFFFF), Hex(0xE6F0FC), Hex(0x8A8D96), Hex(0xD70015), IsDark: false);

    /// <summary>
    /// The set for Windows' app mode right now. Read fresh on every call, because the owner can flip the mode
    /// while the tray app runs and the next menu should follow without a restart.
    /// </summary>
    public static Palette Current =>
        SystemInformation.HighContrast ? FromSystemColours() : PrefersDark("AppsUseLightTheme") ? Dark : Light;

    /// <summary>
    /// A contrast theme is the owner's own colours, so none of the design's are used: the system's window, text and
    /// selection colours stand in for the card, ink and accent, and the selected row is told apart by a bar and an
    /// outline rather than a tint.
    /// </summary>
    private static Palette FromSystemColours() => new(
        SystemColors.Window,
        SystemColors.WindowText,
        SystemColors.Window,
        SystemColors.WindowText,
        SystemColors.WindowText,
        SystemColors.HotTrack,
        SystemColors.Window,
        SystemColors.Window,
        SystemColors.WindowText,
        SystemColors.WindowText,
        IsDark: SystemColors.Window.GetBrightness() < 0.5f)
    {
        HighContrast = true,
    };

    /// <summary>Whether the taskbar is dark: it follows Windows' System mode, which is not the app mode.</summary>
    public static bool TaskbarIsDark => PrefersDark("SystemUsesLightTheme");

    private static bool PrefersDark(string lightThemeValue)
    {
        try
        {
            // Absent on a fresh install, which is light: that is Windows' own default.
            var value = Registry.GetValue(
                @"HKEY_CURRENT_USER\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize", lightThemeValue, 1);
            return value is 0;
        }
        catch (Exception e) when (e is System.Security.SecurityException or IOException or UnauthorizedAccessException)
        {
            return false;
        }
    }

    private static Color Hex(int rgb) => Color.FromArgb(unchecked((int)0xFF000000) | rgb);
}

/// <summary>
/// Fonts, measurements and the handful of window calls the design needs. Everything here runs on the UI thread,
/// which is the only thread that paints.
/// </summary>
internal static partial class Theme
{
    /// <summary>Every measurement in the UI is written for 96 dpi and scaled from it, as the design is drawn.</summary>
    private const double BaselineDpi = 96.0;

    private const int DwmForceIconic = 7; // DWMWA_FORCE_ICONIC_REPRESENTATION
    private const int DwmUseImmersiveDarkMode = 20;
    private const int DwmWindowCornerPreference = 33;
    private const int DwmBorderColour = 34;
    private const int DwmCornerRound = 2;
    private const uint SpiGetClientAreaAnimation = 0x1042;

    /// <summary>
    /// Holds Lato for the life of the process. AddMemoryFont reads the bytes where they lie rather than copying
    /// them, so the memory behind each font is allocated outside the managed heap and deliberately never freed:
    /// the collection is static, and freeing it would leave GDI+ reading released memory on the next paint.
    /// </summary>
    private static readonly PrivateFontCollection Collection = new();

    /// <summary>
    /// Lato Black, kept apart and only ever drawn through GDI+. Its file carries two family names, and GDI+ reports
    /// "Lato Black" on one run and plain "Lato" on the next — seen in about half of repeated test runs. In a shared
    /// collection that sometimes left no Black family at all; apart, it is always the collection's one family,
    /// whatever it is called. GDI finds a face by name, so a Black font handed to TextRenderer or a native control
    /// could come out Regular: Black text is drawn with Graphics.DrawString instead.
    /// </summary>
    private static readonly PrivateFontCollection BlackCollection = new();

    // Concurrent: the countdown windows draw from threads of their own.
    private static readonly System.Collections.Concurrent.ConcurrentDictionary<(float Size, Weight Weight), Font> Fonts = new();

    private static readonly FontFamily Family;

    /// <summary>Lato's 900, which is its own file rather than a style of "Lato"; null with the fallback.</summary>
    private static readonly FontFamily? BlackFamily;

    static Theme()
    {
        // Loaded whatever the language, so whether Lato is there never depends on which language picked the face.
        var loaded = Load();
        LatoLoaded = loaded && BlackCollection.Families.Length > 0;

        // Lato has no glyphs for these scripts, so their language gets the Windows face that does.
        var system = SystemFace(Words.TwoLetterISOLanguageName);
        if (system is null && loaded)
        {
            Family = Collection.Families.First(family => family.Name == "Lato");
            BlackFamily = BlackCollection.Families.FirstOrDefault();
            return;
        }

        // Segoe UI is on every Windows this runs on, and is what the menu would have been drawn in anyway.
        Family = Installed(system ?? "Segoe UI");
    }

    /// <summary>True when the UI language reads right to left (Arabic).</summary>
    public static bool IsRtl => Words.TextInfo.IsRightToLeft;

    // The language of the words: the one chosen in the app, or Windows'.
    private static CultureInfo Words => Strings.Culture ?? CultureInfo.CurrentUICulture;

    /// <summary>What a form sets as its RightToLeft: its labels and boxes then read and align from the right.</summary>
    public static RightToLeft Direction => IsRtl ? RightToLeft.Yes : RightToLeft.No;

    /// <summary>
    /// Everything custom-drawn is worked out left to right, as the design draws it, and mirrored on its way out:
    /// <see cref="Flip(Rectangle, Rectangle)"/> for a painted box and the flags below for text. A form with a
    /// caption is mirrored by Windows instead (RightToLeftLayout: title bar, and the place of every control in it);
    /// its controls are not mirrored inside, so what they paint is flipped here and never twice.
    /// </summary>
    public static Rectangle Flip(Rectangle box, Rectangle within) =>
        IsRtl ? box with { X = within.Left + within.Right - box.Right } : box;

    public static RectangleF Flip(RectangleF box, RectangleF within) =>
        IsRtl ? box with { X = within.Left + within.Right - box.Right } : box;

    /// <summary>Right-to-left reading order for drawn text; nothing left to right.</summary>
    public static TextFormatFlags Reading => IsRtl ? TextFormatFlags.RightToLeft : TextFormatFlags.Default;

    /// <summary>Text that starts at the leading edge: the left, or the right in Arabic.</summary>
    public static TextFormatFlags Start => IsRtl ? Reading | TextFormatFlags.Right : TextFormatFlags.Left;

    /// <summary>Text that ends at the trailing edge: the right, or the left in Arabic.</summary>
    public static TextFormatFlags End => IsRtl ? Reading | TextFormatFlags.Left : TextFormatFlags.Right;

    /// <summary>The Windows UI face for a language Lato has no glyphs for, or null where Lato covers it.</summary>
    private static string? SystemFace(string language) => language switch
    {
        "zh" => "Microsoft YaHei UI",
        "ja" => "Yu Gothic UI",
        "ko" => "Malgun Gothic",
        "hi" => "Nirmala UI",
        "ar" or "ru" or "tr" => "Segoe UI",
        _ => null,
    };

    /// <summary>The face <paramref name="name"/>, or Segoe UI on an edition of Windows that does not ship it.</summary>
    private static FontFamily Installed(string name)
    {
        try
        {
            return new FontFamily(name);
        }
        catch (ArgumentException)
        {
            return new FontFamily("Segoe UI");
        }
    }

    public static int Scale(int value, int dpi) => (int)Math.Round(value * dpi / BaselineDpi);

    /// <summary>
    /// Windows' Accessibility › Text size, 1.0 to 1.5: fonts follow it, and so do the menu's row heights. Read once and
    /// again by <see cref="RefreshTextScale"/>, because asking Windows for it on every font would cost a WinRT call
    /// per paint.
    /// </summary>
    public static double TextScale { get; private set; } = ReadTextScale();

    public static void RefreshTextScale() => TextScale = ReadTextScale();

    private static double ReadTextScale()
    {
        try
        {
            return Math.Clamp(new Windows.UI.ViewManagement.UISettings().TextScaleFactor, 1.0, 1.5);
        }
        catch (Exception e)
        {
            // Without it the text stays the size the design draws. Any failure here would end the app inside Theme's static
            // initializer, so nothing is let through.
            Log.Write($"Text size not read: {e.Message}");
            return 1.0;
        }
    }

    public static float Scale(float value, int dpi) => (float)(value * dpi / BaselineDpi);

    /// <summary>
    /// A font <paramref name="pixels"/> high in the given weight, shared and never disposed by the caller. The
    /// set is small — a few sizes at a few dpis — and building one per paint is the cost this avoids.
    /// A <see cref="Weight.Black"/> font must be drawn with Graphics.DrawString; see <see cref="BlackCollection"/>.
    /// </summary>
    public static Font Font(float pixels, Weight weight)
    {
        pixels = (float)Math.Round(pixels * TextScale, 1);
        if (!Fonts.TryGetValue((pixels, weight), out var font))
        {
            font = weight switch
            {
                Weight.Black when BlackFamily is not null => new Font(BlackFamily, pixels, FontStyle.Regular, GraphicsUnit.Pixel),
                Weight.Regular => new Font(Family, pixels, FontStyle.Regular, GraphicsUnit.Pixel),
                _ => new Font(Family, pixels, FontStyle.Bold, GraphicsUnit.Pixel),
            };
            Fonts[(pixels, weight)] = font;
        }

        return font;
    }

    /// <summary>True once all three weights of Lato loaded. Exposed for the test that the resources are really there.</summary>
    internal static bool LatoLoaded { get; }

    /// <summary><paramref name="from"/> moved <paramref name="amount"/> of the way to <paramref name="to"/>, opaque.</summary>
    public static Color Mix(Color from, Color to, float amount) => Color.FromArgb(
        (int)Math.Round(from.R + ((to.R - from.R) * amount)),
        (int)Math.Round(from.G + ((to.G - from.G) * amount)),
        (int)Math.Round(from.B + ((to.B - from.B) * amount)));

    /// <summary>
    /// The radius of a shape set <paramref name="gap"/> inside one of radius <paramref name="outer"/>: the difference, never the
    /// same number, so the two corners share a centre (DES-D20). Zero when the gap is wider than the outer radius.
    /// </summary>
    public static float Inner(float outer, float gap) => Math.Max(outer - gap, 0f);

    public static GraphicsPath Rounded(RectangleF bounds, float radius)
    {
        var path = new GraphicsPath();
        var diameter = Math.Min(radius * 2, Math.Min(bounds.Width, bounds.Height));
        if (diameter <= 0)
        {
            path.AddRectangle(bounds);
            return path;
        }

        path.AddArc(bounds.Left, bounds.Top, diameter, diameter, 180f, 90f);
        path.AddArc(bounds.Right - diameter, bounds.Top, diameter, diameter, 270f, 90f);
        path.AddArc(bounds.Right - diameter, bounds.Bottom - diameter, diameter, diameter, 0f, 90f);
        path.AddArc(bounds.Left, bounds.Bottom - diameter, diameter, diameter, 90f, 90f);
        path.CloseFigure();
        return path;
    }

    /// <summary>
    /// Whether Windows' "Show animations" is on. The ripple is decoration, and someone who has turned motion off
    /// has said so here; UIEffectsEnabled alone misses that switch.
    /// </summary>
    public static bool AnimationsEnabled =>
        SystemInformation.UIEffectsEnabled && (!Native.SystemParametersInfoW(SpiGetClientAreaAnimation, 0, out var on, 0) || on != 0);

    /// <summary>The green of a live phone: the tray icon's dot, and the check in the connected notice.</summary>
    public static Color Connected => Color.FromArgb(0x22, 0xA5, 0x59);

    /// <summary>
    /// The three durations every transition is one of (UX-27), in milliseconds, and all zero while Windows has animations
    /// off, so a caller that steps by them simply jumps. Read live, never cached: the setting can change while the app runs.
    /// The tray's rows and controls take none of them: they stay instant (UX-28).
    /// </summary>
    public static class Motion
    {
        public const int PressMs = 160;
        public const int RevealMs = 300;
        public const int SceneMs = 400;

        /// <summary>A control answering a touch, and the failure shake.</summary>
        public static int Press => ScaledFor(AnimationsEnabled, PressMs);

        /// <summary>A menu or window appearing, and the level readout fading away.</summary>
        public static int Reveal => ScaledFor(AnimationsEnabled, RevealMs);

        /// <summary>A change of whole screen. Nothing on Windows has one; kept so the three tiers are defined once.</summary>
        public static int Scene => ScaledFor(AnimationsEnabled, SceneMs);

        /// <summary><paramref name="milliseconds"/> while animations are on, else zero. Pure, so a test needs no system call.</summary>
        public static int ScaledFor(bool animations, int milliseconds) => animations ? milliseconds : 0;
    }

    /// <summary>
    /// Asks Windows 11 for rounded corners and a border in <paramref name="border"/>. False on Windows 10, which
    /// has neither attribute, and the window keeps its square corners there.
    /// </summary>
    public static bool RoundCorners(nint window, Color border)
    {
        var round = DwmCornerRound;
        if (Native.DwmSetWindowAttribute(window, DwmWindowCornerPreference, ref round, sizeof(int)) != 0)
        {
            return false;
        }

        var colour = ColorTranslator.ToWin32(border);
        _ = Native.DwmSetWindowAttribute(window, DwmBorderColour, ref colour, sizeof(int));
        return true;
    }

    /// <summary>The one-pixel edge of a borderless window where <see cref="RoundCorners"/> said no: without it a card has none.</summary>
    public static void SquareBorder(Graphics graphics, Size size, Color border)
    {
        using var pen = new Pen(border);
        graphics.DrawRectangle(pen, 0, 0, size.Width - 1, size.Height - 1);
    }

    /// <summary>A dark caption on a dark dialog. Harmless where unsupported: the caption simply stays light.</summary>
    public static void DarkTitleBar(nint window, bool dark)
    {
        var on = dark ? 1 : 0;
        _ = Native.DwmSetWindowAttribute(window, DwmUseImmersiveDarkMode, ref on, sizeof(int));
    }

    /// <summary>Frees an icon handle made with GetHicon, which the Icon built from it does not own.</summary>
    public static void DestroyIcon(nint handle) => _ = Native.DestroyIcon(handle);

    /// <summary>The taskbar shows this window's icon, never a picture of what is in it.</summary>
    public static void IconicOnly(nint window)
    {
        var on = 1;
        _ = Native.DwmSetWindowAttribute(window, DwmForceIconic, ref on, sizeof(int));
    }

    /// <summary>Dark scroll bars for a list in a dark dialog, from the theme Explorer uses for the same thing.</summary>
    public static void DarkScrollbars(nint window) => _ = Native.SetWindowTheme(window, "DarkMode_Explorer", null);

    /// <summary>
    /// Registers the three embedded Lato files with GDI+ and with GDI. Both, because they are separate font
    /// tables: GDI+ draws the overlay and the painted text, but a TextBox is a native control that asks GDI for
    /// its face by name, and a font only GDI+ knew about would quietly become the system default there.
    /// Any failure falls back to Segoe UI whole rather than mixing two faces.
    /// </summary>
    private static bool Load()
    {
        try
        {
            var assembly = typeof(Theme).Assembly;
            foreach (var name in new[] { "Lato-Regular.ttf", "Lato-Bold.ttf", "Lato-Black.ttf" })
            {
                using var stream = assembly.GetManifestResourceStream($"Edgepad.Fonts.{name}");
                if (stream is null)
                {
                    return false;
                }

                var bytes = new byte[stream.Length];
                stream.ReadExactly(bytes);
                var memory = Marshal.AllocCoTaskMem(bytes.Length);
                Marshal.Copy(bytes, 0, memory, bytes.Length);
                (name == "Lato-Black.ttf" ? BlackCollection : Collection).AddMemoryFont(memory, bytes.Length);

                uint installed = 0;
                if (Native.AddFontMemResourceEx(memory, (uint)bytes.Length, 0, ref installed) == 0)
                {
                    return false;
                }
            }

            return Collection.Families.Any(family => family.Name == "Lato");
        }
        catch (Exception e) when (e is IOException or ExternalException or ArgumentException or OutOfMemoryException)
        {
            // A static constructor must not throw: every paint in the app goes through this class.
            Log.Write($"Lato could not be loaded, using Segoe UI: {e.Message}");
            return false;
        }
    }

    private static partial class Native
    {
        [LibraryImport("gdi32.dll")]
        public static partial nint AddFontMemResourceEx(nint font, uint size, nint reserved, ref uint installed);

        [LibraryImport("dwmapi.dll")]
        public static partial int DwmSetWindowAttribute(nint window, int attribute, ref int value, int size);

        [LibraryImport("user32.dll")]
        [return: MarshalAs(UnmanagedType.Bool)]
        public static partial bool SystemParametersInfoW(uint action, uint parameter, out int value, uint update);

        [LibraryImport("user32.dll")]
        [return: MarshalAs(UnmanagedType.Bool)]
        public static partial bool DestroyIcon(nint icon);

        [LibraryImport("uxtheme.dll", StringMarshalling = StringMarshalling.Utf16)]
        public static partial int SetWindowTheme(nint window, string? application, string? idList);
    }
}

/// <summary>Where a transition has got to, from the time spent. Pure.</summary>
internal static class Progress
{
    /// <summary>
    /// The share of <paramref name="durationMs"/> that <paramref name="elapsedMs"/> has covered, clamped to 0..1 and eased out
    /// (fast first, settling last). A duration of zero or less is already done.
    /// </summary>
    public static double Of(long elapsedMs, int durationMs)
    {
        if (durationMs <= 0)
        {
            return 1;
        }

        var left = 1 - Math.Clamp(elapsedMs / (double)durationMs, 0, 1);
        return 1 - (left * left * left);
    }

    /// <summary>
    /// The share of <paramref name="durationMs"/> that <paramref name="elapsedMs"/> has covered for something leaving, clamped to 0..1
    /// and eased in (slow first, quickening last), the mirror of <see cref="Of"/> (DES-D30). A duration of zero or less is already done.
    /// </summary>
    public static double Leaving(long elapsedMs, int durationMs)
    {
        if (durationMs <= 0)
        {
            return 1;
        }

        var spent = Math.Clamp(elapsedMs / (double)durationMs, 0, 1);
        return spent * spent * spent;
    }
}

/// <summary>
/// How a menu or window appears (the reveal tier). WinForms has no interpolator and no scene transform, so these step by hand
/// on a timer that exists only while the transition runs, and a window cannot grow from its source: it fades in and rises a
/// short way toward its place, the same known limit as the level readout's fade.
/// </summary>
internal static class Reveal
{
    private const int StepMs = 15;
    private const int RisePx = 10;

    /// <summary>The part of a <paramref name="full"/> height that is showing at <paramref name="progress"/>.</summary>
    public static int ClipHeight(double progress, int full) => (int)Math.Round(full * Math.Clamp(progress, 0, 1));

    /// <summary>Fades <paramref name="form"/> in and lifts it into the place it was shown at. Does nothing while animations are off.</summary>
    public static void Window(Form form)
    {
        var duration = Theme.Motion.Reveal;
        if (duration == 0)
        {
            return;
        }

        var rest = form.Top;
        var rise = Theme.Scale(RisePx, form.DeviceDpi);
        var start = Environment.TickCount64;
        var timer = new System.Windows.Forms.Timer { Interval = StepMs };
        form.Opacity = 0;
        form.Top = rest + rise;
        timer.Tick += (_, _) =>
        {
            var progress = Progress.Of(Environment.TickCount64 - start, duration);
            form.Opacity = progress;
            form.Top = rest + (int)Math.Round(rise * (1 - progress));
            if (progress >= 1)
            {
                timer.Dispose();
            }
        };
        form.FormClosed += (_, _) => timer.Dispose();
        timer.Start();
    }
}
