using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Interactivity;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Platform.Storage;
using Edgepad.Macros;
using Edgepad.Platform;

namespace Edgepad.Ui;

/// <summary>
/// The Macros… editor: the phone's launcher buttons, without a hand-edited text file. A macro is a name and what it does:
/// open a program, a document, a folder or a link (with optional arguments), press a keyboard shortcut, or type a text.
/// It can sit in a folder, and the Folders… window makes the folders. Nothing is saved until Save; the store checks the list
/// again and tells every connected phone. Call on the UI thread.
/// </summary>
internal sealed class MacroEditorWindow
{
    private readonly MacroStore store;
    private readonly Look look = Look.Current;
    private readonly Window window;
    private readonly StackPanel rowsPanel = new() { Spacing = 10 };
    private readonly TextBlock empty;
    private readonly Button add;
    private readonly List<Row> rows = [];
    private readonly List<MacroFolder> folders;
    private readonly TaskCompletionSource closed = new(TaskCreationOptions.RunContinuationsAsynchronously);

    public MacroEditorWindow(MacroStore store)
    {
        this.store = store;
        folders = [.. store.Folders];
        var body = new StackPanel { Margin = new Thickness(24), Spacing = 12 };
        body.Children.Add(look.Text(LinuxStrings.Macro_Title, 18, FontWeight.Bold));
        body.Children.Add(look.Text(Say.Format(LinuxStrings.Macro_Intro, MacroStore.MaxMacros), 14, dim: true));
        empty = look.Text(LinuxStrings.Macro_EmptyHeadline, 14, dim: true);
        body.Children.Add(empty);
        body.Children.Add(new ScrollViewer { MaxHeight = 380, Content = rowsPanel });

        add = look.Button(LinuxStrings.Macro_AddButton);
        add.Click += (_, _) => Guard(() => AddRow(new Macro("", "", null)));
        var choose = look.Button(LinuxStrings.Macro_AddApp);
        choose.Click += (_, _) => _ = GuardAsync(ChooseAsync);
        var manage = look.Button(LinuxStrings.Macro_Folders);
        manage.Click += (_, _) => _ = GuardAsync(FoldersAsync);
        var tools = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        tools.Children.Add(add);
        tools.Children.Add(choose);
        tools.Children.Add(manage);
        body.Children.Add(tools);

        var cancel = look.Button(LinuxStrings.Common_Cancel);
        var save = look.Button(LinuxStrings.Common_Save, primary: true);
        save.IsDefault = true;
        save.Click += (_, _) => _ = GuardAsync(SaveAsync);
        body.Children.Add(Look.Footer(cancel, save));

        window = look.Dialog(LinuxStrings.Macro_Title, 640, body);
        cancel.Click += (_, _) => window.Close();
        window.KeyDown += (_, e) =>
        {
            if (e.Key == Key.Escape)
            {
                window.Close();
            }
        };
        window.Closed += (_, _) => closed.TrySetResult();
        foreach (var macro in store.Macros)
        {
            AddRow(macro);
        }

        Refresh();
    }

    /// <summary>Completes when the window has closed, however it closed.</summary>
    public Task Closed => closed.Task;

    public void Show() => window.Show();

    private static void Style(params TextBox[] boxes)
    {
        foreach (var box in boxes)
        {
            box.FontFamily = Look.Lato;
            box.FontSize = 14;
        }
    }

    private static ComboBox Choice(IEnumerable<string> items, int selected) => new()
    {
        ItemsSource = items.ToList(),
        SelectedIndex = selected,
        FontFamily = Look.Lato,
        FontSize = 14,
        HorizontalAlignment = HorizontalAlignment.Stretch,
    };

    private void AddRow(Macro macro)
    {
        if (rows.Count >= MacroStore.MaxMacros)
        {
            return;
        }

        var row = new Row(macro.Icon, macro.Folder)
        {
            Kind = Choice([LinuxStrings.Macro_KindOpen, LinuxStrings.Macro_KindShortcut, LinuxStrings.Macro_KindText, LinuxStrings.Macro_KindCommand], (int)macro.Kind),
            Folder = Choice([], 0),
        };
        row.Name.Text = macro.Name;
        row.Name.PlaceholderText = LinuxStrings.Macro_Name;
        row.Name.MaxLength = MacroStore.MaxNameBytes;
        row.Target.Text = macro.Kind == MacroKind.Open ? macro.Target : string.Empty;
        row.Target.PlaceholderText = LinuxStrings.Macro_TargetHint;
        row.Arguments.Text = macro.Arguments;
        row.Arguments.PlaceholderText = $"{LinuxStrings.Macro_Arguments} ({LinuxStrings.Macro_ArgumentsOptional})";
        row.Text.Text = macro.Kind is MacroKind.Text or MacroKind.Command ? macro.Target : string.Empty;
        row.Recorder.IsReadOnly = true;
        row.Recorder.PlaceholderText = LinuxStrings.Macro_PressKeys;
        if (macro.Kind == MacroKind.Shortcut && ShortcutKeys.TryParse(macro.Target, out var chord))
        {
            row.SetChord(chord);
        }

        row.Recorder.AddHandler(InputElement.KeyDownEvent, (object? _, KeyEventArgs e) => Record(row, e), RoutingStrategies.Tunnel);
        Style(row.Name, row.Target, row.Arguments, row.Text, row.Recorder);

        var remove = look.Button(LinuxStrings.Macro_Remove, danger: true);
        remove.Click += (_, _) => Guard(() => Remove(row));
        var browse = look.Button(LinuxStrings.Macro_Browse);
        browse.Click += (_, _) => _ = GuardAsync(() => BrowseAsync(row));
        row.Kind.SelectionChanged += (_, _) => Show(row);
        row.Folder.SelectionChanged += (_, _) =>
        {
            if (!row.Filling)
            {
                row.FolderName = row.Folder.SelectedIndex > 0 && row.Folder.SelectedIndex <= folders.Count ? folders[row.Folder.SelectedIndex - 1].Name : null;
            }
        };

        var first = new Grid { ColumnDefinitions = new ColumnDefinitions("*,120,140,Auto"), ColumnSpacing = 8 };
        first.Children.Add(row.Name);
        Grid.SetColumn(row.Kind, 1);
        first.Children.Add(row.Kind);
        Grid.SetColumn(row.Folder, 2);
        first.Children.Add(row.Folder);
        Grid.SetColumn(remove, 3);
        first.Children.Add(remove);
        var second = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 8 };
        second.Children.Add(row.Target);
        Grid.SetColumn(browse, 1);
        second.Children.Add(browse);
        row.OpenFields = [second, row.Arguments];
        var view = new StackPanel { Spacing = 6 };
        view.Children.Add(first);
        view.Children.Add(second);
        view.Children.Add(row.Arguments);
        view.Children.Add(row.Recorder);
        view.Children.Add(row.Text);
        row.View = new Border
        {
            Child = view,
            Padding = new Thickness(12),
            CornerRadius = new CornerRadius(8),
            BorderBrush = look.Line,
            BorderThickness = new Thickness(1),
        };
        rows.Add(row);
        rowsPanel.Children.Add(row.View);
        FillFolders(row);
        Show(row);
        Refresh();
    }

    /// <summary>Shows the fields of the row's kind and hides the others.</summary>
    private static void Show(Row row)
    {
        var kind = row.SelectedKind;
        foreach (var field in row.OpenFields)
        {
            field.IsVisible = kind == MacroKind.Open;
        }

        row.Recorder.IsVisible = kind == MacroKind.Shortcut;
        row.Text.IsVisible = kind is MacroKind.Text or MacroKind.Command;
        row.Text.PlaceholderText = kind == MacroKind.Command ? LinuxStrings.Macro_KindCommand : LinuxStrings.Macro_TextHint;
    }

    /// <summary>Takes the combination pressed in the box. Tab, Esc and Enter on their own keep their usual jobs.</summary>
    private static void Record(Row row, KeyEventArgs e)
    {
        if (e.KeyModifiers == KeyModifiers.None && e.Key is Key.Tab or Key.Escape or Key.Enter)
        {
            return;
        }

        e.Handled = true;
        if (KeyChords.From(e.Key, e.KeyModifiers) is { } chord)
        {
            row.SetChord(chord);
        }
    }

    /// <summary>The folder box lists None and each folder, with the row's own folder chosen when it still exists.</summary>
    private void FillFolders(Row row)
    {
        row.Filling = true;
        row.Folder.ItemsSource = new[] { LinuxStrings.Macro_NoFolder }.Concat(folders.Select(folder => folder.Name)).ToList();
        var at = row.FolderName is { } name ? folders.FindIndex(folder => folder.Name == name) + 1 : 0;
        row.Folder.SelectedIndex = Math.Max(0, at);
        row.Filling = false;
    }

    private void Remove(Row row)
    {
        rows.Remove(row);
        rowsPanel.Children.Remove(row.View!);
        Refresh();
    }

    private void Refresh()
    {
        empty.IsVisible = rows.Count == 0;
        add.IsEnabled = rows.Count < MacroStore.MaxMacros;
    }

    private async Task BrowseAsync(Row row)
    {
        var picked = await window.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions { Title = LinuxStrings.Macro_ChooseTarget, AllowMultiple = false });
        if (picked.Count == 1 && picked[0].TryGetLocalPath() is { } path)
        {
            row.Target.Text = path;
            row.Icon = null;
            if (string.IsNullOrWhiteSpace(row.Name.Text))
            {
                row.Name.Text = Path.GetFileNameWithoutExtension(path);
            }
        }
    }

    /// <summary>Adds the installed app the owner picks: the same list the phone's "add from the laptop's apps" offers.</summary>
    private async Task ChooseAsync()
    {
        var apps = await Task.Run(() => new DesktopEntryCatalog().Scan());
        var list = new ListBox { ItemsSource = apps.Select(app => app.Name).ToList(), MaxHeight = 320, FontFamily = Look.Lato };
        var cancel = look.Button(LinuxStrings.Common_Cancel);
        var pick = look.Button(LinuxStrings.Common_Add, primary: true);
        pick.IsDefault = true;
        var body = new StackPanel { Margin = new Thickness(24), Spacing = 12 };
        body.Children.Add(look.Text(apps.Count == 0 ? LinuxStrings.Macro_NoApps : LinuxStrings.Macro_AddApp, 18, FontWeight.Bold));
        body.Children.Add(list);
        body.Children.Add(Look.Footer(cancel, pick));
        var picker = look.Dialog(LinuxStrings.Macro_AddApp, 420, body);
        cancel.Click += (_, _) => picker.Close();
        pick.Click += (_, _) =>
        {
            if (list.SelectedIndex is >= 0 and var index && index < apps.Count)
            {
                var app = apps[index];
                AddRow(new Macro(app.Name, app.Target, app.Arguments, app.IconPath));
            }

            picker.Close();
        };
        await picker.ShowDialog(window);
    }

    /// <summary>
    /// The Folders window: one line per folder with its name, whether it is a scene, and whether launching it closes the other
    /// scenes' apps first. Save hands the result back; a folder renamed keeps its macros and a deleted one frees them.
    /// </summary>
    private async Task FoldersAsync()
    {
        var entries = new List<FolderRow>();
        var panel = new StackPanel { Spacing = 8 };
        var cancel = look.Button(LinuxStrings.Common_Cancel);
        var save = look.Button(LinuxStrings.Common_Save, primary: true);
        save.IsDefault = true;
        var more = look.Button(LinuxStrings.Common_Add);

        void Put(FolderRow entry)
        {
            var remove = look.Button(LinuxStrings.Macro_Remove, danger: true);
            remove.Click += (_, _) =>
            {
                entries.Remove(entry);
                panel.Children.Remove(entry.View!);
                more.IsEnabled = entries.Count < IMacroRunner.MaxFolders;
            };
            entry.Name.PlaceholderText = LinuxStrings.Macro_FolderName;
            entry.Name.MaxLength = 16;
            Style(entry.Name);
            foreach (var box in new[] { entry.Scene, entry.CloseOthers })
            {
                box.FontFamily = Look.Lato;
                box.FontSize = 14;
                box.Foreground = look.Ink;
            }

            entry.CloseOthers.IsEnabled = entry.Scene.IsChecked == true;
            entry.Scene.IsCheckedChanged += (_, _) => entry.CloseOthers.IsEnabled = entry.Scene.IsChecked == true;
            var line = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), ColumnSpacing = 8 };
            line.Children.Add(entry.Name);
            Grid.SetColumn(remove, 1);
            line.Children.Add(remove);
            var inside = new StackPanel { Spacing = 6 };
            inside.Children.Add(line);
            inside.Children.Add(entry.Scene);
            inside.Children.Add(entry.CloseOthers);
            entry.View = new Border
            {
                Child = inside,
                Padding = new Thickness(12),
                CornerRadius = new CornerRadius(8),
                BorderBrush = look.Line,
                BorderThickness = new Thickness(1),
            };
            entries.Add(entry);
            panel.Children.Add(entry.View);
            more.IsEnabled = entries.Count < IMacroRunner.MaxFolders;
        }

        foreach (var folder in folders)
        {
            Put(new FolderRow(folder));
        }

        more.Click += (_, _) => Guard(() => Put(new FolderRow(new MacroFolder(NewFolderName(entries), false, false), original: null)));

        var saved = false;
        var body = new StackPanel { Margin = new Thickness(24), Spacing = 12 };
        body.Children.Add(look.Text(LinuxStrings.Macro_Folders, 18, FontWeight.Bold));
        body.Children.Add(new ScrollViewer { MaxHeight = 380, Content = panel });
        body.Children.Add(more);
        body.Children.Add(Look.Footer(cancel, save));
        var picker = look.Dialog(LinuxStrings.Macro_Folders, 460, body);
        cancel.Click += (_, _) => picker.Close();
        save.Click += (_, _) =>
        {
            saved = true;
            picker.Close();
        };
        await picker.ShowDialog(window);
        if (!saved)
        {
            return;
        }

        var result = new List<MacroFolder>();
        var renames = new Dictionary<string, string?>();
        foreach (var entry in entries)
        {
            var typed = MacroStore.Plain(entry.Name.Text ?? string.Empty);
            var name = typed.Length > 0 && !result.Exists(done => string.Equals(done.Name, typed, StringComparison.OrdinalIgnoreCase)) ? typed : entry.Original;
            if (name is null || result.Exists(done => string.Equals(done.Name, name, StringComparison.OrdinalIgnoreCase)))
            {
                continue;
            }

            var scene = entry.Scene.IsChecked == true;
            result.Add(new MacroFolder(name, scene, scene && entry.CloseOthers.IsChecked == true));
            if (entry.Original is not null)
            {
                renames[entry.Original] = name;
            }
        }

        folders.Clear();
        folders.AddRange(result);
        foreach (var row in rows)
        {
            if (row.FolderName is { } inFolder)
            {
                row.FolderName = renames.GetValueOrDefault(inFolder);
            }

            FillFolders(row);
        }
    }

    /// <summary>"New folder", or "New folder 2" and on when that is taken.</summary>
    private static string NewFolderName(List<FolderRow> entries)
    {
        var fresh = LinuxStrings.Macro_FolderAdd;
        var candidate = fresh;
        for (var n = 2; entries.Exists(entry => string.Equals(entry.Name.Text, candidate, StringComparison.OrdinalIgnoreCase)); n++)
        {
            candidate = $"{fresh} {n}";
        }

        return candidate;
    }

    private async Task SaveAsync()
    {
        var macros = rows.Select(Collect).ToList();
        if (MacroStore.WithoutTarget(macros) is var missing and >= 0)
        {
            await Dialogs.Inform(window, Say.Format(LinuxStrings.Macro_NothingToOpen, string.IsNullOrWhiteSpace(rows[missing].Name.Text) ? LinuxStrings.Macro_New : rows[missing].Name.Text));
            return;
        }

        if (store.Save(macros, folders) is { } failure)
        {
            await Dialogs.Inform(window, Say.Format(LinuxStrings.Macro_SaveFailed, store.FilePath, failure));
            return;
        }

        window.Close();
    }

    /// <summary>The row as a macro: what it does depends on its kind, and the other kinds' fields are left behind.</summary>
    private static Macro Collect(Row row)
    {
        var kind = row.SelectedKind;
        var target = kind switch
        {
            MacroKind.Shortcut => row.Recorder.Text ?? string.Empty,
            MacroKind.Text or MacroKind.Command => row.Text.Text ?? string.Empty,
            _ => row.Target.Text ?? string.Empty,
        };
        return new Macro(
            row.Name.Text ?? string.Empty,
            target,
            kind == MacroKind.Open ? row.Arguments.Text : null,
            kind == MacroKind.Open ? row.Icon : null,
            Kind: kind,
            Folder: row.FolderName);
    }

    /// <summary>Nothing may throw out of a handler: an exception on the UI thread ends the whole tray app.</summary>
    private static void Guard(Action work)
    {
        try
        {
            work();
        }
        catch (Exception e)
        {
            Log.Write($"The Macros window hit {e.GetType().Name}: {e.Message}");
        }
    }

    private static async Task GuardAsync(Func<Task> work)
    {
        try
        {
            await work();
        }
        catch (Exception e)
        {
            Log.Write($"The Macros window hit {e.GetType().Name}: {e.Message}");
        }
    }

    private sealed class Row(string? icon, string? folder)
    {
        public TextBox Name { get; } = new();

        public ComboBox Kind { get; init; } = new();

        public ComboBox Folder { get; init; } = new();

        public TextBox Target { get; } = new();

        public TextBox Arguments { get; } = new();

        public TextBox Text { get; } = new();

        public TextBox Recorder { get; } = new();

        /// <summary>The fields that only an Open macro has: the target line and the arguments.</summary>
        public Control[] OpenFields { get; set; } = [];

        public string? Icon { get; set; } = icon;

        /// <summary>The folder the macro is in, by name; the drop-down shows it.</summary>
        public string? FolderName { get; set; } = folder;

        /// <summary>Set while the folder drop-down is refilled, so its changes are not taken for the owner's.</summary>
        public bool Filling { get; set; }

        public Control? View { get; set; }

        public MacroKind SelectedKind => Kind.SelectedIndex switch
        {
            1 => MacroKind.Shortcut,
            2 => MacroKind.Text,
            3 => MacroKind.Command,
            _ => MacroKind.Open,
        };

        /// <summary>Shows the recorded combination, in the words the shortcut is saved in.</summary>
        public void SetChord(IReadOnlyList<ushort> chord) => Recorder.Text = ShortcutKeys.Format(chord, "Super");
    }

    private sealed class FolderRow(MacroFolder folder, string? original)
    {
        public FolderRow(MacroFolder folder)
            : this(folder, folder.Name)
        {
        }

        /// <summary>The name the folder had when the window opened, or null for one made in it.</summary>
        public string? Original { get; } = original;

        public TextBox Name { get; } = new() { Text = folder.Name };

        public CheckBox Scene { get; } = new() { Content = LinuxStrings.Macro_FolderScene, IsChecked = folder.Scene };

        public CheckBox CloseOthers { get; } = new() { Content = LinuxStrings.Macro_FolderCloseOthers, IsChecked = folder.CloseOthers };

        public Control? View { get; set; }
    }
}
