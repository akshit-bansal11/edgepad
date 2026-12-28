using System.Collections.ObjectModel;
using Avalonia;
using Avalonia.Automation;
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
///
/// Up to <see cref="MacroStore.MaxMacros"/> macros: the names sit in a virtualised list (only the rows on screen get
/// controls) and one editor beside it shows the macro chosen, so a long list never builds a control tree per macro.
/// </summary>
internal sealed class MacroEditorWindow
{
    private readonly MacroStore store;
    private readonly Look look = Look.Current;
    private readonly Window window;
    private readonly TextBlock empty;
    private readonly TextBlock count;
    private readonly Button add;
    private readonly TextBox search = new() { PlaceholderText = LinuxStrings.Macro_Search };
    private readonly ListBox list = new() { Height = 380, FontFamily = Look.Lato };
    private readonly Row editor;
    private readonly List<Macro> working;
    private readonly List<MacroFolder> folders;

    // The list as the window opened: what differs from it is what closing would lose.
    private readonly Macro[] opened;
    private readonly MacroFolder[] openedFolders;
    private readonly TaskCompletionSource closed = new(TaskCreationOptions.RunContinuationsAsynchronously);

    /// <summary>The list's rows: the indexes in <see cref="working"/> of the macros the search matches, and their names.</summary>
    private readonly List<int> shown = [];
    private readonly ObservableCollection<string> labels = [];

    /// <summary>The macro in the editor, by its index in <see cref="working"/>; -1 for none.</summary>
    private int current = -1;

    /// <summary>Set while the list is refilled, so its selection changes are not taken for the owner's.</summary>
    private bool rebuilding;

    /// <summary>What the editor read when it loaded, so only a macro the owner changed is written back.</summary>
    private Macro? loaded;

    /// <summary>Set once the edits are saved or given up, so closing asks nothing.</summary>
    private bool leaving;

    public MacroEditorWindow(MacroStore store)
    {
        this.store = store;
        working = [.. store.Macros];
        folders = [.. store.Folders];
        opened = [.. working];
        openedFolders = [.. folders];
        var body = new StackPanel { Margin = new Thickness(24), Spacing = 12 };
        body.Children.Add(look.Text(LinuxStrings.Macro_Title, 18, FontWeight.Bold));
        body.Children.Add(look.Text(Say.Format(LinuxStrings.Macro_Intro, MacroStore.MaxMacros), 14, dim: true));
        count = look.Text(string.Empty, 14, dim: true);
        body.Children.Add(count);
        empty = look.Text(LinuxStrings.Macro_EmptyHeadline, 14, dim: true);
        body.Children.Add(empty);

        Style(search);
        search.TextChanged += (_, _) => Guard(() =>
        {
            Commit();
            Rebuild(current);
        });
        // Enter in the search box searches, as typing does; handled, so it is not the window's Save.
        search.KeyDown += (_, e) => e.Handled |= e.Key == Key.Enter;
        list.ItemsSource = labels;
        list.SelectionChanged += (_, _) => Guard(Picked);
        editor = MakeEditor();
        var names = new StackPanel { Spacing = 8 };
        names.Children.Add(search);
        names.Children.Add(list);
        var columns = new Grid { ColumnDefinitions = new ColumnDefinitions("240,*"), ColumnSpacing = 16 };
        columns.Children.Add(names);
        Grid.SetColumn(editor.View!, 1);
        columns.Children.Add(editor.View!);
        body.Children.Add(columns);

        add = look.Button(LinuxStrings.Macro_AddButton);
        add.Click += (_, _) => Guard(() => Add(new Macro("", "", null)));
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

        window = look.Dialog(LinuxStrings.Macro_Title, 820, body);
        cancel.Click += (_, _) => window.Close();
        window.KeyDown += (_, e) =>
        {
            if (e.Key == Key.Escape)
            {
                window.Close();
            }
        };
        window.Closed += (_, _) => closed.TrySetResult();
        Rebuild(working.Count > 0 ? 0 : -1);

        // Closing any other way than Save (Cancel, Esc, the close box) asks first when there are edits to lose.
        window.Closing += (_, e) =>
        {
            if (leaving || e.CloseReason != WindowCloseReason.WindowClosing)
            {
                return;
            }

            Guard(Commit);
            if (working.SequenceEqual(opened) && folders.SequenceEqual(openedFolders))
            {
                return;
            }

            e.Cancel = true;
            _ = GuardAsync(DiscardAsync);
        };
    }

    private async Task DiscardAsync()
    {
        if (await Dialogs.Confirm(window, LinuxStrings.Macro_UnsavedText, LinuxStrings.Macro_DontSave, LinuxStrings.Common_Cancel, dangerous: true))
        {
            leaving = true;
            window.Close();
        }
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

    /// <summary>The one editor, made once: what the chosen macro does, in the fields of its kind.</summary>
    private Row MakeEditor()
    {
        var row = new Row
        {
            Kind = Choice([LinuxStrings.Macro_KindOpen, LinuxStrings.Macro_KindShortcut, LinuxStrings.Macro_KindText, LinuxStrings.Macro_KindCommand], 0),
            Folder = Choice([], 0),
        };
        row.Name.PlaceholderText = LinuxStrings.Macro_Name;
        row.Name.MaxLength = MacroStore.MaxNameBytes;
        row.Target.PlaceholderText = LinuxStrings.Macro_TargetHint;
        row.Arguments.PlaceholderText = $"{LinuxStrings.Macro_Arguments} ({LinuxStrings.Macro_ArgumentsOptional})";
        row.Recorder.IsReadOnly = true;
        row.Recorder.PlaceholderText = LinuxStrings.Macro_PressKeys;
        row.Recorder.AddHandler(InputElement.KeyDownEvent, (object? _, KeyEventArgs e) => Record(row, e), RoutingStrategies.Tunnel);
        Style(row.Name, row.Target, row.Arguments, row.Text, row.Recorder);
        // UI-12: a placeholder is not a name, and it goes once the box holds text. The text box is named in Show.
        AutomationProperties.SetName(row.Name, LinuxStrings.Macro_Name);
        AutomationProperties.SetName(row.Target, LinuxStrings.Macro_TargetHint);
        AutomationProperties.SetName(row.Arguments, LinuxStrings.Macro_Arguments);
        AutomationProperties.SetName(row.Recorder, LinuxStrings.Macro_PressKeys);
        AutomationProperties.SetName(row.Folder, LinuxStrings.Macro_Folders);

        var remove = look.Button(LinuxStrings.Macro_Remove, danger: true);
        remove.Click += (_, _) => Guard(Remove);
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
        return row;
    }

    /// <summary>What a row of the list reads as. A macro being filled in has neither yet, and a blank row looks broken.</summary>
    private static string Label(Macro macro) =>
        macro.Name.Length > 0 ? macro.Name : macro.Target.Length > 0 ? macro.Target : LinuxStrings.Macro_New;

    /// <summary>Writes macro <paramref name="index"/> of <see cref="working"/> into the editor, or hides it for -1.</summary>
    private void Load(int index)
    {
        current = index;
        editor.View!.IsVisible = index >= 0;
        if (index < 0)
        {
            return;
        }

        var macro = working[index];
        editor.Icon = macro.Icon;
        editor.FolderName = macro.Folder;
        editor.Name.Text = macro.Name;
        editor.Kind.SelectedIndex = (int)macro.Kind;
        editor.Target.Text = macro.Kind == MacroKind.Open ? macro.Target : string.Empty;
        editor.Arguments.Text = macro.Arguments;
        editor.Text.Text = macro.Kind is MacroKind.Text or MacroKind.Command ? macro.Target : string.Empty;
        editor.Recorder.Text = string.Empty;
        if (macro.Kind == MacroKind.Shortcut && ShortcutKeys.TryParse(macro.Target, out var chord))
        {
            editor.SetChord(chord);
        }

        FillFolders(editor);
        Show(editor);
        loaded = Collect(editor);
    }

    /// <summary>The editor's fields back into the macro they show, before anything else reads the list.</summary>
    private void Commit()
    {
        if (current >= 0 && Collect(editor) is var edited && edited != loaded)
        {
            working[current] = edited;
        }
    }

    /// <summary>A row of the list was chosen: the macro shown is kept and the chosen one shown, its old name refreshed.</summary>
    private void Picked()
    {
        if (rebuilding)
        {
            return;
        }

        Commit();
        var was = shown.IndexOf(current);
        if (was >= 0 && labels[was] != Label(working[current]))
        {
            labels[was] = Label(working[current]);
        }

        Load(list.SelectedIndex >= 0 && list.SelectedIndex < shown.Count ? shown[list.SelectedIndex] : -1);
    }

    /// <summary>
    /// Fills the list with the macros whose name holds the search, ignoring case, in their order, and shows macro
    /// <paramref name="select"/> when it is among them, else the first. Call <see cref="Commit"/> first.
    /// </summary>
    private void Rebuild(int select)
    {
        var query = search.Text ?? string.Empty;
        rebuilding = true;
        shown.Clear();
        labels.Clear();
        foreach (var index in Matches([.. working.Select(Label)], query))
        {
            shown.Add(index);
            labels.Add(Label(working[index]));
        }

        var at = shown.IndexOf(select);
        at = at < 0 && shown.Count > 0 ? 0 : at;
        list.SelectedIndex = at;
        rebuilding = false;
        Load(at >= 0 ? shown[at] : -1);
        if (at >= 0)
        {
            list.ScrollIntoView(at);
        }

        Refresh();
    }

    /// <summary>The places of the names that hold the query; of the near ones only when none does.</summary>
    internal static List<int> Matches(IReadOnlyList<string> names, string query)
    {
        var every = Enumerable.Range(0, names.Count).ToList();
        var found = every.FindAll(index => names[index].Contains(query, StringComparison.CurrentCultureIgnoreCase));
        return found.Count > 0 ? found : every.FindAll(index => NearName.Holds(names[index], query));
    }

    private void Add(Macro macro)
    {
        Commit();
        if (working.Count >= MacroStore.MaxMacros)
        {
            return;
        }

        working.Add(macro);
        current = -1;

        // A new macro has no name to match yet: the search is cleared so it shows.
        search.Text = string.Empty;
        Rebuild(working.Count - 1);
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
        AutomationProperties.SetName(row.Text, row.Text.PlaceholderText);
        // The store cuts a longer text, so the box says so by taking no more. 0 is no limit.
        row.Text.MaxLength = kind == MacroKind.Text ? MacroStore.MaxTextChars : 0;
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

    private void Remove()
    {
        if (current < 0)
        {
            return;
        }

        var next = current;
        working.RemoveAt(current);
        current = -1;
        Rebuild(Math.Min(next, working.Count - 1));
    }

    private void Refresh()
    {
        empty.IsVisible = working.Count == 0;
        add.IsEnabled = working.Count < MacroStore.MaxMacros;
        count.Text = Say.Format(LinuxStrings.Macro_Count, working.Count, MacroStore.MaxMacros);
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
        CloseOnEscape(picker);
        cancel.Click += (_, _) => picker.Close();
        pick.Click += (_, _) =>
        {
            if (list.SelectedIndex is >= 0 and var index && index < apps.Count)
            {
                var app = apps[index];
                Add(new Macro(app.Name, app.Target, app.Arguments, app.IconPath));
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
            AutomationProperties.SetName(entry.Name, LinuxStrings.Macro_FolderName);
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
        CloseOnEscape(picker);
        cancel.Click += (_, _) => picker.Close();
        save.Click += async (_, _) =>
        {
            if (Clash(entries.Select(entry => MacroStore.Plain(entry.Name.Text ?? string.Empty))) is { } twice)
            {
                await Dialogs.Inform(picker, Say.Format(LinuxStrings.Macro_FolderClash, twice));
                return;
            }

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

        Commit();
        folders.Clear();
        folders.AddRange(result);
        for (var index = 0; index < working.Count; index++)
        {
            if (working[index].Folder is { } inFolder)
            {
                working[index] = working[index] with { Folder = renames.GetValueOrDefault(inFolder) };
            }
        }

        Load(current);
    }

    private static void CloseOnEscape(Window dialog) => dialog.KeyDown += (_, e) =>
    {
        if (e.Key == Key.Escape)
        {
            dialog.Close();
        }
    };

    /// <summary>The first folder name that is used twice, ignoring case; null when none is. Blank names are not names.</summary>
    internal static string? Clash(IEnumerable<string> names)
    {
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        return names.FirstOrDefault(name => name.Length > 0 && !seen.Add(name));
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
        Commit();
        if (MacroStore.WithoutTarget(working) is var missing and >= 0)
        {
            var gap = working[missing].Kind switch
            {
                MacroKind.Shortcut => LinuxStrings.Macro_NoKeys,
                MacroKind.Text => LinuxStrings.Macro_NoText,
                MacroKind.Command => LinuxStrings.Macro_NoCommand,
                _ => LinuxStrings.Macro_NothingToOpen,
            };
            await Dialogs.Inform(window, Say.Format(gap, string.IsNullOrWhiteSpace(working[missing].Name) ? LinuxStrings.Macro_New : working[missing].Name));
            return;
        }

        if (store.Save(working, folders) is { } failure)
        {
            await Dialogs.Inform(window, Say.Format(LinuxStrings.Macro_SaveFailed, store.FilePath, failure));
            return;
        }

        leaving = true;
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

    private sealed class Row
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

        public string? Icon { get; set; }

        /// <summary>The folder the macro is in, by name; the drop-down shows it.</summary>
        public string? FolderName { get; set; }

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
