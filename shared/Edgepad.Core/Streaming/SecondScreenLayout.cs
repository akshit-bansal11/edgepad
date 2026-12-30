namespace Edgepad.Streaming;

/// <summary>A source or a target as Windows names it: its adapter's LUID and its id there.</summary>
internal readonly record struct ScreenId(long Adapter, uint Id);

/// <summary>One active path: the monitor, the part of the desktop it shows, and where that lies.</summary>
internal readonly record struct ShownScreen(ScreenId Target, ScreenId Source, int X, int Y, int Width, int Height, bool BuiltIn = false);

/// <summary>Which screens each mode leaves active, and where. Pure.</summary>
internal static class SecondScreenLayout
{
    /// <summary>The built-in panel, or on a computer without one the primary monitor.</summary>
    public static ShownScreen Laptop(IReadOnlyList<ShownScreen> screens) =>
        screens.OrderByDescending(screen => screen.BuiltIn).ThenByDescending(screen => screen is { X: 0, Y: 0 }).First();

    /// <param name="before">The screens as they were before the monitor was added.</param>
    /// <param name="now">The active screens now.</param>
    /// <param name="ours">Our monitor.</param>
    /// <param name="source">A source for it that no other screen uses.</param>
    /// <returns>Every screen that is to be active. Other real monitors are as they are now.</returns>
    public static List<ShownScreen> Plan(
        SecondScreenMode mode, IReadOnlyList<ShownScreen> before, IReadOnlyList<ShownScreen> now, ScreenId ours, ScreenId source, int width, int height)
    {
        var laptop = Laptop(before);
        var target = laptop.Target;
        var mine = now.FirstOrDefault(screen => screen.Target == ours);
        foreach (var screen in now)
        {
            // As it is now, unless it is showing our source: then its size may be ours and not its own.
            if (screen.Target == target && screen.Source != mine.Source)
            {
                laptop = screen;
            }
        }

        var plan = now.Where(screen => screen.Target != ours && screen.Target != target).ToList();
        if (mode != SecondScreenMode.PhoneOnly)
        {
            plan.Insert(0, laptop);
        }

        if (mode == SecondScreenMode.Duplicate)
        {
            plan.Add(laptop with { Target = ours, BuiltIn = false });
        }
        else if (mode == SecondScreenMode.PhoneOnly)
        {
            plan.Add(new(ours, source, laptop.X, laptop.Y, width, height));
        }
        else if (mode == SecondScreenMode.Extend)
        {
            var extended = new ShownScreen(ours, source, laptop.X + laptop.Width, laptop.Y, width, height);
            if (plan.Any(screen => Overlap(screen, extended)))
            {
                extended = extended with { X = plan.Max(screen => screen.X + screen.Width) };
            }

            plan.Add(extended);
        }

        return plan;
    }

    /// <summary>
    /// Whether the screens from before may be put back: not over a screen that came since, which the old layout would
    /// switch off, perhaps the only one that can be seen with the lid closed.
    /// </summary>
    public static bool MayRestore(IReadOnlyList<ShownScreen> before, IReadOnlyList<ShownScreen> now) =>
        before.Count > 0 && now.All(screen => before.Any(old => old.Target == screen.Target));

    /// <summary>The mode Windows is in, or null when it shows nothing.</summary>
    public static SecondScreenMode? Classify(IReadOnlyList<ShownScreen> before, IReadOnlyList<ShownScreen> now, ScreenId ours)
    {
        if (now.Count == 0)
        {
            return null;
        }

        var target = Laptop(before).Target;
        if (!now.Any(screen => screen.Target == ours))
        {
            return SecondScreenMode.LaptopOnly;
        }

        if (!now.Any(screen => screen.Target == target))
        {
            return SecondScreenMode.PhoneOnly;
        }

        var source = now.First(screen => screen.Target == ours).Source;
        return now.First(screen => screen.Target == target).Source == source ? SecondScreenMode.Duplicate : SecondScreenMode.Extend;
    }

    private static bool Overlap(ShownScreen a, ShownScreen b) =>
        a.X < b.X + b.Width && b.X < a.X + a.Width && a.Y < b.Y + b.Height && b.Y < a.Y + a.Height;
}
