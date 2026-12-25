using Edgepad.Dashboard;
using Edgepad.DesktopApp;
using Edgepad.Ui;

namespace Edgepad.Macros;

/// <summary><see cref="DesktopPages"/> with this laptop's dialogs, pictures and agents behind it.</summary>
internal static class DesktopPagesWindows
{
    /// <param name="post">Runs on the UI thread.</param>
    /// <param name="copy">Puts text on the laptop's clipboard without sharing it to the phone.</param>
    /// <param name="retrust">Says that Codex must trust Edgepad's hooks again.</param>
    /// <param name="owner">The window a dialog belongs to.</param>
    public static DesktopPages Create(
        MacroStore macros,
        WindowsIntegrations integrations,
        Action<Action> post,
        Action<string> copy,
        Action retrust,
        Func<IWin32Window?> owner)
    {
        var pages = new DesktopPages(macros, integrations.Settings, new DesktopPageHost(
            icon => PickFile(icon, owner()),
            current => RecordShortcut(current, owner()),
            (macro, fetch) => IconPng(macros, macro, fetch),
            integrations.Status,
            integrations.ConnectAsync,
            integrations.DisconnectAsync,
            integrations.EnsureCurrentAsync,
            integrations.LastHeard,
            DevelopersWindow.StepsFor,
            copy,
            integrations.Changed,
            retrust,
            post));
        integrations.Trusted += () => post(pages.Refresh);
        integrations.DeveloperChanged += () => post(pages.Refresh);
        return pages;
    }

    private static string? PickFile(bool icon, IWin32Window? owner)
    {
        using var picker = new OpenFileDialog
        {
            Title = icon ? Strings.Macro_ChoosePicture : Strings.Macro_ChooseTarget,
            Filter = icon
                ? $"{Strings.Macro_FilterIcons}|*.ico;*.exe;*.dll;*.png;*.bmp;*.jpg;*.jpeg;*.gif|{Strings.Macro_FilterAll}|*.*"
                : Strings.Macro_FilterPrograms + "|*.*",
            CheckFileExists = true,
        };

        return picker.ShowDialog(owner) == DialogResult.OK ? picker.FileName : null;
    }

    private static string? RecordShortcut(string current, IWin32Window? owner)
    {
        string? recorded = null;
        using var window = new HotkeyWindow(
            ShortcutKeys.TryParse(current, out var chord) ? chord : [],
            keys =>
            {
                recorded = ShortcutKeys.Format(keys, "Win");
                return true;
            },
            forMacro: true);
        return window.ShowDialog(owner) == DialogResult.OK ? recorded : null;
    }

    // The same picture the old editor showed: the program's own, or for a link its site's.
    private static async Task<byte[]?> IconPng(MacroStore macros, Macro macro, bool fetch)
    {
        var png = await Task.Run(() => MacroIcons.Png(macro)).ConfigureAwait(false);
        if (png is null
            && (fetch
                ? await macros.Favicons.EnsureAsync(macro, CancellationToken.None).ConfigureAwait(false)
                : macros.Favicons.CachedPath(macro)) is { } site)
        {
            png = await Task.Run(() => MacroIcons.PngForPath(site, MacroIconChunks.DefaultSize)).ConfigureAwait(false);
        }

        return png;
    }
}
