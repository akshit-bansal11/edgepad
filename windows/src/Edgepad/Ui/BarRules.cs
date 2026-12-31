namespace Edgepad.Ui;

/// <summary>What the bar over the phone's picture holds.</summary>
internal enum BarItem
{
    Back,
    Home,
    Recents,
    Notifications,
    Volume,
    Brightness,
    Screenshot,
    Photo,
    Record,
    SwitchCamera,
    FullScreen,
    Sound,
}

/// <summary>What Escape does over the picture.</summary>
internal enum EscapeDoes
{
    PhoneBack,
    LeaveFullScreen,
    Close,
}

/// <summary>What a level's button does now.</summary>
internal enum LevelUse
{
    /// <summary>Grey: control from the laptop is off.</summary>
    NoControl,

    /// <summary>Grey: the phone cannot change it, and there is nothing to allow.</summary>
    Shut,

    /// <summary>A click asks the phone to allow it.</summary>
    Ask,

    /// <summary>A slider and the wheel set it.</summary>
    Slide,
}

/// <summary>The bar's rules apart from the window, so that they can be tested.</summary>
internal static class BarRules
{
    /// <summary>Left to right, a separator between groups. The speaker is apart: it sits at the far end.</summary>
    public static IReadOnlyList<IReadOnlyList<BarItem>> Groups(bool camera) => camera
        ? [[BarItem.Photo, BarItem.Record, BarItem.SwitchCamera, BarItem.FullScreen]]
        :
        [
            [BarItem.Back, BarItem.Home, BarItem.Recents, BarItem.Notifications],
            [BarItem.Volume, BarItem.Brightness, BarItem.Screenshot],
            [BarItem.FullScreen],
        ];

    /// <summary>Back on a phone that takes control; else out of full screen first, and only then the window closes.</summary>
    public static EscapeDoes Escape(bool control, bool full) =>
        control ? EscapeDoes.PhoneBack : full ? EscapeDoes.LeaveFullScreen : EscapeDoes.Close;

    /// <param name="item">Volume or brightness.</param>
    /// <param name="allowed">The phone allows control.</param>
    /// <param name="known">The phone gave a value; not 255.</param>
    public static LevelUse Use(BarItem item, bool allowed, bool known) =>
        !allowed ? LevelUse.NoControl
        : known ? LevelUse.Slide
        : item == BarItem.Brightness ? LevelUse.Ask
        : LevelUse.Shut;

    /// <summary>Works on the phone only while it allows control from the laptop.</summary>
    public static bool NeedsControl(BarItem item) => item <= BarItem.Brightness;

    /// <summary>
    /// Where each item goes in a bar <paramref name="width"/> pixels wide: <paramref name="side"/> wide each, narrower
    /// where all of them would not fit.
    /// </summary>
    public static IReadOnlyList<(BarItem Item, int X, int Width)> Place(bool camera, bool sound, int width, int side, int separator)
    {
        var groups = Groups(camera);
        var count = groups.Sum(group => group.Count) + (sound ? 1 : 0);
        var separators = groups.Count - 1 + (sound ? 1 : 0);
        var each = Math.Max(1, Math.Min(side, (width - (separators * separator)) / count));
        var placed = new List<(BarItem, int, int)>(count);
        var x = 0;
        foreach (var group in groups)
        {
            foreach (var item in group)
            {
                placed.Add((item, x, each));
                x += each;
            }

            x += separator;
        }

        if (sound)
        {
            placed.Add((BarItem.Sound, width - each, each));
        }

        return placed;
    }

    /// <summary>
    /// Whether the bar shows over a full screen. It comes when the pointer reaches the top edge with no button held, so
    /// that a drag on the phone's picture never brings it, and stays while the pointer is on it or it is in use.
    /// </summary>
    /// <param name="shown">Whether it shows now.</param>
    /// <param name="y">The pointer's distance from the top; negative when it is not over the window.</param>
    /// <param name="edge">How near the top brings the bar.</param>
    /// <param name="bar">The bar's height.</param>
    /// <param name="pressed">A mouse button is held.</param>
    /// <param name="inUse">The keyboard is on it, or a slider is open.</param>
    public static bool Reveal(bool shown, int y, int edge, int bar, bool pressed, bool inUse) =>
        inUse || (shown ? y >= 0 && y < bar : !pressed && y >= 0 && y < edge);
}
