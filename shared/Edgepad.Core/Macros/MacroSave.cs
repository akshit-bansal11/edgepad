namespace Edgepad.Macros;

internal enum MacroSaveFault { NoRoom, NoTarget, Failed }

/// <summary>Why a save did not happen: the macro with nothing to run, or what the disk said.</summary>
internal sealed record MacroSaveRefusal(MacroSaveFault Fault, int Index = -1, string? Reason = null);

/// <summary>What stands between an editor's copy of the list and <see cref="MacroStore"/>.</summary>
internal static class MacroSave
{
    /// <summary>
    /// Saves <paramref name="working"/>, an editor's copy taken when the list was <paramref name="opened"/>. A macro the
    /// phone added since is not in the copy, and saving the copy would drop it without a word: it is kept, after the
    /// editor's own. Null on success. Saving never runs anything.
    /// </summary>
    public static MacroSaveRefusal? Save(
        MacroStore store, IReadOnlyList<Macro> opened, IReadOnlyList<Macro> working, IReadOnlyList<MacroFolder> folders)
    {
        while (true)
        {
            var seen = store.Macros;
            var arrived = seen.Where(macro => !opened.Contains(macro) && !working.Contains(macro)).ToList();
            if (working.Count + arrived.Count > MacroStore.MaxMacros)
            {
                return new(MacroSaveFault.NoRoom);
            }

            var missing = MacroStore.WithoutTarget(working);
            if (missing >= 0)
            {
                return new(MacroSaveFault.NoTarget, missing);
            }

            // False: the phone added one between the look and the write, so look again.
            if (store.TrySave(seen, [.. working, .. arrived], folders, out var failure))
            {
                return failure is null ? null : new(MacroSaveFault.Failed, Reason: failure);
            }
        }
    }
}
