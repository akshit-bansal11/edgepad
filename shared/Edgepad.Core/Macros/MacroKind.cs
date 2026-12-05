namespace Edgepad.Macros;

/// <summary>What a macro button does. The target means something different for each, and only the laptop knows it.</summary>
public enum MacroKind
{
    /// <summary>Opens the target: an app, a document, a folder or a link. Every macro before 5.4.0.</summary>
    Open,

    /// <summary>Presses a key combination, stored as <see cref="ShortcutKeys"/>' canonical text such as <c>Ctrl+Shift+S</c>.</summary>
    Shortcut,

    /// <summary>Types the target as text. It never leaves the laptop and is never logged: it can be a password.</summary>
    Text,

    /// <summary>
    /// Runs the target as a command line, as typed in the Windows Run box (<see cref="CommandLine"/>). Typed on the
    /// laptop like every target and never logged.
    /// </summary>
    Command,
}

/// <summary>
/// One folder of the macro list, one level only. A scene is a folder whose macros can all be launched at once;
/// <paramref name="CloseOthers"/> then closes the apps of every other scene first, and means nothing on a plain folder.
/// </summary>
public sealed record MacroFolder(string Name, bool Scene, bool CloseOthers);
