using Edgepad.Ui;

namespace Edgepad.Macros;

/// <summary>
/// The macro editor's Folders window: add, rename and delete folders, and say whether one is a scene and whether
/// launching it closes the other scenes' apps first. It edits a copy; nothing reaches the editor until Save, and a
/// folder renamed or deleted is reported in <see cref="Renames"/> so the editor can follow its macros.
/// </summary>
internal sealed class FoldersWindow : Form
{
    private const int DialogWidth = 540;
    private const int Pad = 24;
    private const int Box = 36;
    private const int ListWidth = 200;
    private const int ListHeight = 216;
    private const int Gap = 20;
    private const int RowHeight = 28;

    private readonly Palette palette = Palette.Current;
    private readonly List<string> originals;
    private readonly List<Entry> entries;
    private readonly Label heading = new() { AutoSize = false, Text = Strings.Macro_Folders };
    private readonly ListBox list = new() { DrawMode = DrawMode.OwnerDrawFixed, BorderStyle = BorderStyle.None, IntegralHeight = false };
    private readonly TextBox name = new() { BorderStyle = BorderStyle.None, AccessibleName = Strings.Macro_FolderName, PlaceholderText = Strings.Macro_FolderName, MaxLength = 16 };
    private readonly CheckBox scene = Switch(Strings.Macro_FolderScene);
    private readonly CheckBox closeOthers = Switch(Strings.Macro_FolderCloseOthers);
    private readonly Framed listFrame;
    private readonly Framed nameFrame;
    private readonly FlatButton add;
    private readonly FlatButton remove;
    private readonly FlatButton cancel;
    private readonly FlatButton save;

    // Set while the controls are written to from the list, so the writes do not echo back.
    private bool filling;

    public FoldersWindow(IReadOnlyList<MacroFolder> folders)
    {
        originals = [.. folders.Select(folder => folder.Name).Distinct()];
        entries = [.. folders.Select(folder => new Entry(folder.Name, folder.Name, folder.Scene, folder.CloseOthers))];

        Text = Strings.Macro_Folders;
        heading.Text = Text;
        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        ShowIcon = false;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.CenterParent;
        AutoScaleMode = AutoScaleMode.None;
        BackColor = palette.Card;

        listFrame = new Framed(list, palette, radius: 10, inset: 4);
        nameFrame = new Framed(name, palette, radius: 8, inset: 12);
        add = new FlatButton(Strings.Macro_FolderAdd, ButtonKind.Outline, palette, Icons.Plus);
        remove = new FlatButton(Strings.Macro_Remove, ButtonKind.Ghost, palette, Icons.Trash) { Danger = true };
        cancel = new FlatButton(Strings.Common_Cancel, ButtonKind.Outline, palette) { DialogResult = DialogResult.Cancel };
        save = new FlatButton(Strings.Common_Save, ButtonKind.Primary, palette) { DialogResult = DialogResult.OK };

        list.AccessibleName = Strings.Macro_Folders;
        list.DrawItem += DrawRow;
        list.SelectedIndexChanged += (_, _) => Fill();
        list.HandleCreated += (_, _) =>
        {
            if (palette.IsDark)
            {
                Theme.DarkScrollbars(list.Handle);
            }
        };

        name.TextChanged += (_, _) => Renamed();
        name.Leave += (_, _) => Fill();
        scene.CheckedChanged += (_, _) =>
        {
            if (!filling && Current is { } entry)
            {
                entry.Scene = scene.Checked;
                Fill();
            }
        };
        closeOthers.CheckedChanged += (_, _) =>
        {
            if (!filling && Current is { } entry)
            {
                entry.CloseOthers = closeOthers.Checked;
            }
        };
        add.Click += (_, _) => Add();
        remove.Click += (_, _) => Remove();
        save.Click += (_, _) => Finish();
        AcceptButton = save;
        CancelButton = cancel;

        Controls.AddRange([heading, listFrame, add, remove, nameFrame, scene, closeOthers, cancel, save]);
        Relayout();
        Rebuild(0);
    }

    /// <summary>The folders as saved, in order. Only meaningful after Save.</summary>
    public IReadOnlyList<MacroFolder> Result { get; private set; } = [];

    /// <summary>For each folder the window opened with, its name now, or null once it is deleted. Only meaningful after Save.</summary>
    public IReadOnlyDictionary<string, string?> Renames { get; private set; } = new Dictionary<string, string?>();

    private Entry? Current => list.SelectedIndex >= 0 && list.SelectedIndex < entries.Count ? entries[list.SelectedIndex] : null;

    private static CheckBox Switch(string text) => new() { AutoSize = false, Text = Mnemonic.Escape(text), AccessibleName = text, UseVisualStyleBackColor = false };

    private int S(int value) => Theme.Scale(value, DeviceDpi);

    protected override void OnShown(EventArgs e)
    {
        base.OnShown(e);
        Reveal.Window(this);
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        Theme.DarkTitleBar(Handle, palette.IsDark);
        Relayout();
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        Relayout();
    }

    private void Relayout()
    {
        var width = S(DialogWidth - (Pad * 2));
        var left = S(Pad);

        heading.Font = Theme.Font(Theme.Scale(18f, DeviceDpi), Weight.Bold);
        heading.ForeColor = palette.Ink;
        heading.BackColor = palette.Card;
        heading.SetBounds(left, S(Pad), width, heading.Font.Height);

        var top = heading.Bottom + S(16);
        listFrame.Place(new Rectangle(left, top, S(ListWidth), S(ListHeight)), DeviceDpi);
        list.ItemHeight = S(34);

        var x = left + S(ListWidth + Gap);
        var column = width - S(ListWidth + Gap);
        nameFrame.Place(new Rectangle(x, top, column, S(Box)), DeviceDpi);
        foreach (var (box, row) in new[] { (scene, 1), (closeOthers, 2) })
        {
            box.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
            box.ForeColor = palette.Ink;
            box.BackColor = palette.Card;
            box.SetBounds(x, top + S(Box + 14) + (S(RowHeight + 4) * (row - 1)), column, S(RowHeight));
        }

        var tools = top + S(ListHeight + 10);
        add.SetBounds(left, tools, add.FitWidth(DeviceDpi), S(Box));
        remove.SetBounds(add.Right + S(8), tools, remove.FitWidth(DeviceDpi), S(Box));

        var footer = tools + S(Box + 18);
        cancel.SetBounds(left + width - cancel.FitWidth(DeviceDpi), footer, cancel.FitWidth(DeviceDpi), S(Box));
        save.SetBounds(cancel.Left - S(8) - save.FitWidth(DeviceDpi), footer, save.FitWidth(DeviceDpi), S(Box));
        ClientSize = new Size(S(DialogWidth), footer + S(Box + Pad));
    }

    private void DrawRow(object? sender, DrawItemEventArgs e)
    {
        using (var card = new SolidBrush((e.State & DrawItemState.Selected) != 0 ? palette.Faint : palette.Card))
        {
            e.Graphics.FillRectangle(card, e.Bounds);
        }

        if (e.Index < 0 || e.Index >= entries.Count)
        {
            return;
        }

        TextRenderer.DrawText(
            e.Graphics,
            entries[e.Index].Name,
            Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular),
            Theme.Flip(Rectangle.Inflate(e.Bounds, -S(8), 0), e.Bounds),
            palette.Ink,
            TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix | TextFormatFlags.SingleLine | TextFormatFlags.VerticalCenter | TextFormatFlags.EndEllipsis | Theme.Start);
    }

    private void Rebuild(int select)
    {
        filling = true;
        list.BeginUpdate();
        list.Items.Clear();
        foreach (var entry in entries)
        {
            list.Items.Add(entry.Name);
        }

        list.EndUpdate();
        filling = false;
        list.SelectedIndex = entries.Count == 0 ? -1 : Math.Clamp(select, 0, entries.Count - 1);
        Fill();
    }

    private void Fill()
    {
        if (filling)
        {
            return;
        }

        var entry = Current;
        filling = true;
        name.Text = entry?.Name ?? string.Empty;
        scene.Checked = entry?.Scene == true;
        closeOthers.Checked = entry?.CloseOthers == true;
        filling = false;

        // "Close the other scenes' apps" means nothing for a folder that is not a scene.
        name.Enabled = entry is not null;
        scene.Enabled = entry is not null;
        closeOthers.Enabled = entry?.Scene == true;
        remove.Enabled = entry is not null;
        add.Enabled = entries.Count < IMacroRunner.MaxFolders;
        list.Invalidate();
    }

    /// <summary>Applies the typed name when it is usable: not empty, and not another folder's. The box is put right when it is left.</summary>
    private void Renamed()
    {
        if (filling || Current is not { } entry)
        {
            return;
        }

        var typed = MacroStore.Plain(name.Text);
        if (typed.Length == 0 || Taken(typed, entry))
        {
            return;
        }

        entry.Name = typed;
        filling = true;
        list.Items[list.SelectedIndex] = typed;
        filling = false;
        list.Invalidate();
    }

    private bool Taken(string folderName, Entry except) =>
        entries.Any(other => other != except && string.Equals(other.Name, folderName, StringComparison.OrdinalIgnoreCase));

    private void Add()
    {
        if (entries.Count >= IMacroRunner.MaxFolders)
        {
            return;
        }

        var fresh = Strings.Macro_FolderAdd;
        var candidate = fresh;
        for (var n = 2; entries.Any(other => string.Equals(other.Name, candidate, StringComparison.OrdinalIgnoreCase)); n++)
        {
            candidate = $"{fresh} {n}";
        }

        entries.Add(new Entry(null, candidate, false, false));
        Rebuild(entries.Count - 1);
        name.Focus();
        name.SelectAll();
    }

    private void Remove()
    {
        var index = list.SelectedIndex;
        if (index < 0)
        {
            return;
        }

        entries.RemoveAt(index);
        Rebuild(index);
    }

    private void Finish()
    {
        Result = [.. entries.Select(entry => new MacroFolder(entry.Name, entry.Scene, entry.Scene && entry.CloseOthers))];
        Renames = originals.ToDictionary(original => original, original => entries.FirstOrDefault(entry => entry.Original == original)?.Name);
    }

    private sealed class Entry(string? original, string name, bool scene, bool closeOthers)
    {
        public string? Original { get; } = original;

        public string Name { get; set; } = name;

        public bool Scene { get; set; } = scene;

        public bool CloseOthers { get; set; } = closeOthers;
    }
}
