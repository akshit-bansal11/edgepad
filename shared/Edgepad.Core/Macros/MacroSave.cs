using System.Text;

namespace Edgepad.Macros;

internal enum MacroSaveFault { NoRoom, NoTarget, Failed }

/// <summary>Why a save did not happen: the macro with nothing to run, or what the disk said.</summary>
internal sealed record MacroSaveRefusal(MacroSaveFault Fault, int Index = -1, string? Reason = null);

/// <summary>What stands between an editor's copy of the list and <see cref="MacroStore"/>.</summary>
internal static class MacroSave
{
    /// <summary>The most characters of a target, arguments or an icon that an editor may hand over.</summary>
    public const int MaxTargetChars = 4096;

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

    /// <summary>
    /// Whether every value is within its limit, for a list that did not come from an editor which enforces them as they
    /// are typed. The store would cut a longer one without a word.
    /// </summary>
    public static bool WithinLimits(IReadOnlyList<Macro> macros, IReadOnlyList<MacroFolder> folders)
    {
        if (macros.Count > MacroStore.MaxMacros || folders.Count > IMacroRunner.MaxFolders)
        {
            return false;
        }

        var names = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        if (!folders.All(folder => Fits(folder.Name) && MacroStore.Plain(folder.Name).Length > 0 && !folder.Name.Contains('/') && names.Add(MacroStore.Plain(folder.Name))))
        {
            return false;
        }

        return macros.All(macro =>
            Fits(macro.Name)
            && macro.Target.Length <= (macro.Kind == MacroKind.Text ? MacroStore.MaxTextChars : MaxTargetChars)
            && macro.Arguments is not { Length: > MaxTargetChars }
            && macro.Icon is not { Length: > MaxTargetChars }
            && (macro.Folder is null || names.Contains(macro.Folder)));
    }

    private static bool Fits(string name) => Encoding.UTF8.GetByteCount(name) <= MacroStore.MaxNameBytes;
}
