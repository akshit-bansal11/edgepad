namespace Edgepad.Macros;

/// <summary>
/// Launches the macro in a slot the phone named. The phone sends the index and nothing else: what the slot opens
/// is this laptop's, which is why a slot past the list is dropped rather than guessed at.
/// </summary>
internal interface IMacroRunner
{
    /// <summary>
    /// The most macros a laptop keeps. A phone that pages (FEATURE macrolist) reaches every one by its index through
    /// TEXT 53 to 56; an older phone sees the first <see cref="LegacySlots"/>. Three digits, so an icon chunk's header
    /// stays inside <see cref="MacroIconChunks.ChunkBytes"/>' margin.
    /// </summary>
    const int MaxMacros = 1000;

    /// <summary>
    /// The old 5x3 grid: the macros TEXT 5 names and the ACTION macro blocks reach. Fifteen is exactly what one TEXT
    /// frame can name: 15 x <c>MacroStore.MaxNameBytes</c> plus 14 separators is 254 of the 255 a payload holds, so a
    /// full grid always reaches the phone labelled. It must not be raised without cutting the name budget to match.
    /// </summary>
    const int LegacySlots = 15;

    /// <summary>
    /// Folders, one level only. They count nothing against <see cref="MaxMacros"/>: the macros are spread over
    /// them. Twelve names of 16 bytes and their marks fit one TEXT 45 frame, and the phone's chip row stays one swipe.
    /// </summary>
    const int MaxFolders = 12;

    /// <summary>
    /// Launches every macro of scene <paramref name="folder"/> (1-based), one after another. False when that folder is
    /// not there, is not a scene, or another scene is still launching. Like <see cref="Run"/>, it takes a number and
    /// never a name.
    /// </summary>
    bool LaunchScene(int folder);

    /// <summary>Launches the macro in slot <paramref name="index"/>. False when it is empty or the launch failed.</summary>
    bool Run(int index);

    /// <summary>
    /// Closes the app in slot <paramref name="index"/>, as its own close button would. False when the slot is empty
    /// or this laptop cannot see windows. Like <see cref="Run"/>, it takes a slot and never a name.
    /// </summary>
    bool Close(int index);
}
