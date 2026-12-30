namespace Edgepad.Streaming;

/// <summary>The monitor made for a phone's page, and who may ask for one. Pure.</summary>
internal static class SecondScreenShape
{
    public const int DefaultRate = 60;

    private const int LongMax = 1920;
    private const int ShortMax = 1080;

    // The driver's smallest mode (driver/include/edgepad_display_logic.h): 640 wide, 360 high.
    private const int MinWidth = 640;
    private const int MinHeight = 360;

    // The driver's rates.
    private const int MinRate = 30;
    private const int MaxRate = 120;

    /// <summary>Stream 5 is for the connected phone over Wi-Fi or USB: never a guest, Bluetooth or remote access.</summary>
    public static bool Offered(bool network, bool remote, bool guest) => network && Named(remote, guest);

    /// <summary>FEATURES names it over Bluetooth too, so the phone can show the tile dimmed; the stream stays refused there.</summary>
    public static bool Named(bool remote, bool guest) => !remote && !guest;

    public static bool NeedsMonitor(SecondScreenMode mode) => mode is SecondScreenMode.PhoneOnly or SecondScreenMode.Extend;

    /// <summary>The page's shape and orientation, long side at most 1920, short at most 1080, even.</summary>
    public static (int Width, int Height) Size(int width, int height)
    {
        var portrait = height > width;
        var (longSide, shortSide) = (Math.Max(width, height), Math.Min(width, height));
        var scale = Math.Min(1.0, Math.Min((double)LongMax / longSide, (double)ShortMax / shortSide));
        longSide = Even(longSide * scale, MinWidth);
        shortSide = Even(shortSide * scale, portrait ? MinWidth : MinHeight);
        return portrait ? (shortSide, longSide) : (longSide, shortSide);

        static int Even(double side, int least) => Math.Max(least, (int)Math.Round(side) & ~1);
    }

    /// <summary>The highest rate the driver has at or under what the phone asked; 0 is a phone that asked none.</summary>
    public static int Rate(int asked) => asked == 0 ? DefaultRate : Math.Clamp(asked, MinRate, MaxRate);
}
