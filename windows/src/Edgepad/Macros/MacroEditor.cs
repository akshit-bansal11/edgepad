using System.Drawing.Drawing2D;
using System.Drawing.Text;
using Edgepad.Ui;

namespace Edgepad.Macros;

/// <summary>
/// The tray menu's way into <see cref="MacroStore"/>. This dialog is the only place a macro is ever created,
/// which is the point: see the note at the top of <see cref="MacroStore"/> for why the owner typing a target
/// here, on the laptop, is what makes the phone's buttons safe to press.
/// </summary>
internal static class MacroEditor
{
    /// <summary>Opens the editor modally and saves on Save. Does nothing on Cancel.</summary>
    public static void Show(MacroStore store)
    {
        using var window = new MacroWindow(store);
        window.ShowDialog();
    }
}

/// <summary>
/// The design's dialog: a list on the left, the selected macro's fields on the right, Remove, Cancel and Save
/// along the bottom, and an empty state in place of both columns when there is nothing yet. One window rather
/// than a list plus an Add/Edit dialog on top of it — a second modal to fill in three text boxes is the kind of
/// ceremony that makes a setting feel expensive to change.
///
/// The working copy is a plain list that only reaches the store on Save, so Cancel needs to undo nothing.
///
/// Every measurement is the design's at 96 dpi, turned into pixels by <see cref="Relayout"/> for the monitor the
/// dialog is on, and again when it moves to another; WinForms' own scaling is off so the two do not compound.
/// </summary>
internal sealed class MacroWindow : Form
{
    // The design's measurements at 96 dpi.
    private const int DialogWidth = 760;
    private const int Pad = 24;
    private const int ListWidth = 300;
    private const int ColumnGap = 20;
    private const int BodyHeight = 350;
    private const int Box = 36;
    private const int RowHeight = 42;

    /// <summary>
    /// Says what is true rather than what is reassuring, and says it about the macro buttons only. The phone can
    /// also type and press keys through the keyboard screen, so a claim that it can never run anything else
    /// would be false; see <see cref="MacroStore"/>.
    /// </summary>
    private static readonly string Description = Strings.Macro_Description;

    private readonly List<Macro> working;

    // The macros as they were when the window opened: what "changed" is measured against, and what tells a macro the
    // phone added meanwhile from one the owner already saw.
    private readonly IReadOnlyList<Macro> opened;
    private readonly List<MacroFolder> folders;
    private readonly IReadOnlyList<MacroFolder> openedFolders;
    private readonly MacroStore store;

    // Ends a site icon fetch still running when the window goes.
    private readonly CancellationTokenSource closing = new();
    private readonly Palette palette = Palette.Current;
    private readonly Backdrop backdrop;

    /// <summary>
    /// Each macro's picture, keyed by where it comes from. Filled when a target or icon is settled — on leaving
    /// the box, or after a browse — and never per keystroke, because reading a half-typed network path can
    /// block the dialog for as long as Windows takes to give up on the server.
    /// </summary>
    private readonly Dictionary<string, Image?> pictures = [];

    /// <summary>The keys of the pictures being read on a worker, so one is never started twice.</summary>
    private readonly HashSet<string> reading = [];

    private readonly ListBox list = new() { DrawMode = DrawMode.OwnerDrawFixed, BorderStyle = BorderStyle.None, IntegralHeight = false };
    private readonly TextBox name = new() { BorderStyle = BorderStyle.None, AccessibleName = Strings.Macro_Name };
    private readonly TextBox target = new() { BorderStyle = BorderStyle.None, AccessibleName = Strings.Macro_Opens };
    private readonly TextBox arguments = new() { BorderStyle = BorderStyle.None, AccessibleName = Strings.Macro_Arguments, PlaceholderText = Strings.Macro_ArgumentsNone };
    private readonly Dropdown kind = Choice(Strings.Macro_KindOpen, Strings.Macro_KindShortcut, Strings.Macro_KindText, Strings.Macro_KindCommand);
    private readonly Dropdown folder = Choice();
    private readonly KeyRecorder recorder = new();
    private readonly Framed listFrame;
    private readonly Framed kindFrame;
    private readonly Framed folderFrame;
    private readonly Framed nameFrame;
    private readonly Framed targetFrame;
    private readonly Framed recorderFrame;
    private readonly Framed argumentsFrame;
    private readonly Tile preview;
    private readonly FlatButton manageFolders;
    private readonly FlatButton add;
    private readonly FlatButton browse;
    private readonly FlatButton chooseIcon;
    private readonly FlatButton ownIcon;
    private readonly FlatButton remove;
    private readonly FlatButton cancel;
    private readonly FlatButton save;
    private readonly EmptyState empty;

    /// <summary>What only shows while there are macros: both columns, and Remove.</summary>
    private readonly System.Windows.Forms.Control[] full;

    /// <summary>Where the painted captions go, set by <see cref="Relayout"/>: the field name, then any dim note after it.</summary>
    private readonly List<(Rectangle Slot, string Text, string? Note)> captions = [];

    // "Shortened to fit", after the Name caption, only once an input or paste was cut; the next edit that fits clears it.
    private string? nameNote;

    private Rectangle title;
    private Rectangle description;

    /// <summary>Set while the controls are being written to from the list, so the writes do not echo back.</summary>
    private bool filling;

    /// <summary>The row a mouse drag started on, or -1 when nothing is being dragged.</summary>
    private int dragging = -1;

    /// <summary>The kind the fields were last laid out for; they are laid out again only when it changes.</summary>
    private MacroKind laidKind = MacroKind.Open;

    public MacroWindow(MacroStore store)
    {
        this.store = store;
        backdrop = new Backdrop(PaintPage, palette);
        opened = [.. store.Macros];
        working = [.. store.Macros];
        openedFolders = [.. store.Folders];
        folders = [.. store.Folders];

        Text = Strings.Macro_Title;
        RightToLeft = Theme.Direction;
        RightToLeftLayout = Theme.IsRtl;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        ShowIcon = false;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.CenterScreen;
        AutoScaleMode = AutoScaleMode.None;
        BackColor = palette.Card;
        DoubleBuffered = true;

        listFrame = new Framed(list, palette, radius: 10, inset: 4);
        kindFrame = new Framed(kind, palette, radius: 8, inset: 4);
        folderFrame = new Framed(folder, palette, radius: 8, inset: 4);
        nameFrame = new Framed(name, palette, radius: 8, inset: 12);
        targetFrame = new Framed(target, palette, radius: 8, inset: 12);
        recorderFrame = new Framed(recorder, palette, radius: 8, inset: 12) { Visible = false };
        argumentsFrame = new Framed(arguments, palette, radius: 8, inset: 12);
        manageFolders = new FlatButton(Strings.Macro_Folders, ButtonKind.Outline, palette, Icons.FolderOpen);
        preview = new Tile(palette) { AccessibleName = Strings.Macro_IconPreview };
        add = new FlatButton(Strings.Macro_Add, ButtonKind.Outline, palette, Icons.Plus);
        browse = new FlatButton(Strings.Macro_Browse, ButtonKind.Outline, palette, Icons.FolderOpen) { AccessibleName = Strings.Macro_BrowseName };
        chooseIcon = new FlatButton(Strings.Macro_ChooseIcon, ButtonKind.Outline, palette) { AccessibleName = Strings.Macro_ChooseIconName };
        ownIcon = new FlatButton(Strings.Macro_OwnIcon, ButtonKind.Ghost, palette);
        remove = new FlatButton(Strings.Macro_Remove, ButtonKind.Ghost, palette, Icons.Trash) { Danger = true };
        cancel = new FlatButton(Strings.Common_Cancel, ButtonKind.Outline, palette) { DialogResult = DialogResult.Cancel };
        save = new FlatButton(Strings.Common_Save, ButtonKind.Primary, palette) { DialogResult = DialogResult.OK };
        empty = new EmptyState(palette);
        full = [listFrame, add, kindFrame, folderFrame, nameFrame, targetFrame, browse, argumentsFrame, preview, chooseIcon, ownIcon, remove];

        kind.SelectedIndex = 0;
        folder.AccessibleName = Strings.Macro_Folders;
        list.AccessibleName = Strings.Macro_Title;
        list.AccessibleDescription = Strings.Macro_ReorderHint;
        list.DrawItem += DrawRow;
        list.SelectedIndexChanged += (_, _) => Fill();
        list.MouseDown += (_, e) => dragging = e.Button == MouseButtons.Left ? list.IndexFromPoint(e.Location) : -1;
        list.MouseMove += (_, e) => Drag(e);
        list.MouseUp += (_, _) => dragging = -1;
        list.HandleCreated += (_, _) =>
        {
            if (palette.IsDark)
            {
                Theme.DarkScrollbars(list.Handle);
            }
        };

        // Only so much of a name survives the trip to the phone, and the store limits bytes, not characters. A MaxLength
        // cannot count bytes, so the box cuts to the store's own rule as the text changes (the note after the caption
        // names the limit), and a name the owner watched themselves type is never cut afterwards.
        name.TextChanged += (_, _) =>
        {
            var kept = Protocol.FrameCodec.Truncate(name.Text, MacroStore.MaxNameBytes);
            var cut = kept != name.Text;
            if (cut)
            {
                name.Text = kept;
                name.SelectionStart = kept.Length;
            }

            // After the rewrite, which comes back through here as an edit that fits.
            nameNote = cut ? Strings.Macro_Shortened : null;
            if (captions.Count > 0)
            {
                captions[0] = captions[0] with { Note = nameNote };
                Invalidate();
            }

            Edited();
        };
        target.TextChanged += (_, _) => Edited();
        arguments.TextChanged += (_, _) => Edited();
        recorder.Recorded += (_, _) =>
        {
            Edited();
            Relabel();
        };
        folder.SelectedIndexChanged += (_, _) => Edited();
        kind.SelectedIndexChanged += (_, _) => KindChanged();
        manageFolders.Click += (_, _) => ManageFolders();

        // The row's picture follows the target once the typing stops, not on every keystroke; see pictures.
        name.Leave += (_, _) => Relabel();
        target.Leave += (_, _) => Relabel();

        add.Click += (_, _) => Add();
        empty.Add.Click += (_, _) => Add();
        remove.Click += (_, _) => Remove();
        browse.Click += (_, _) => Browse();
        chooseIcon.Click += (_, _) => BrowseIcon();
        ownIcon.Click += (_, _) => SetIcon(null);
        save.Click += (_, _) => Save();
        AcceptButton = save;
        CancelButton = cancel;

        // Added in tab order: the list, then down the form, then the footer from left to right.
        Controls.AddRange([listFrame, add, kindFrame, folderFrame, nameFrame, targetFrame, recorderFrame, browse, argumentsFrame, chooseIcon, ownIcon, preview, empty, manageFolders, remove, save, cancel, backdrop]);

        foreach (var macro in working)
        {
            ReadPicture(macro);
        }

        Relayout();
        Rebuild(working.Count > 0 ? 0 : -1);
    }

    /// <summary>What a row reads as. A macro being filled in has neither yet, and a blank row looks broken.</summary>
    private static string Label(Macro macro) =>
        macro.Name.Length > 0 ? macro.Name : macro.Target.Length > 0 ? macro.Target : Strings.Macro_New;

    private static string Key(Macro macro) => $"{macro.Icon}|{macro.Target}";

    /// <summary>A drop-down that only offers its items; the Framed box round it draws the edge.</summary>
    private static Dropdown Choice(params string[] items)
    {
        var box = new Dropdown(Palette.Current);
        box.Items.AddRange(items);
        return box;
    }

    private MacroKind SelectedKind => kind.SelectedIndex switch
    {
        1 => MacroKind.Shortcut,
        2 => MacroKind.Text,
        3 => MacroKind.Command,
        _ => MacroKind.Open,
    };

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

        // The dialog can open on a monitor other than the one the constructor measured for.
        Relayout();
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        Relayout();
    }

    /// <summary>Alt+Up and Alt+Down move the selected macro, for anyone reordering without a mouse.</summary>
    protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
    {
        switch (keyData)
        {
            case Keys.Alt | Keys.Up:
                Reorder(list.SelectedIndex, list.SelectedIndex - 1);
                return true;
            case Keys.Alt | Keys.Down:
                Reorder(list.SelectedIndex, list.SelectedIndex + 1);
                return true;
            default:
                return base.ProcessCmdKey(ref msg, keyData);
        }
    }

    /// <summary>Places everything for the current dpi, from the design's 96 dpi measurements.</summary>
    private void Relayout()
    {
        var width = S(DialogWidth - (Pad * 2));
        var left = S(Pad);

        var titleFont = Theme.Font(Theme.Scale(18f, DeviceDpi), Weight.Black);
        title = new Rectangle(left, S(Pad), width, titleFont.Height);
        var body14 = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        var wrapped = TextRenderer.MeasureText(Description, body14, new Size(width, 0), TextFormatFlags.WordBreak | TextFormatFlags.NoPadding);
        description = new Rectangle(left, title.Bottom + S(6), width, wrapped.Height);

        var top = description.Bottom + S(18);
        listFrame.Place(new Rectangle(left, top, S(ListWidth), S(BodyHeight - Box - 8)), DeviceDpi);
        add.SetBounds(left, top + S(BodyHeight - Box), S(ListWidth), S(Box));
        list.ItemHeight = Math.Min(255, S(RowHeight));

        // The right column: three labelled boxes, then the icon row.
        var x = left + S(ListWidth + ColumnGap);
        var column = S(Pad) + width - x;
        var caption = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Bold).Height;
        var step = caption + S(6 + Box + 14);
        captions.Clear();

        // The kind and the folder share the first row, with no caption: what they hold is on their faces.
        var pair = (column - S(8)) / 2;
        kind.Font = folder.Font = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        kindFrame.Place(new Rectangle(x, top, pair, S(Box)), DeviceDpi);
        folderFrame.Place(new Rectangle(x + pair + S(8), top, column - pair - S(8), S(Box)), DeviceDpi);
        var fields = top + S(Box + 14);

        captions.Add((new Rectangle(x, fields, column, caption), Strings.Macro_Name, nameNote));
        nameFrame.Place(new Rectangle(x, fields + caption + S(6), column, S(Box)), DeviceDpi);

        var current = SelectedKind;
        string opensText = current switch
        {
            MacroKind.Shortcut => Strings.Macro_KindShortcut,
            MacroKind.Text => Strings.Macro_KindText,
            MacroKind.Command => Strings.Macro_KindCommand,
            _ => Strings.Macro_Opens,
        };
        captions.Add((new Rectangle(x, fields + step, column, caption), opensText, null));
        browse.Width = browse.FitWidth(DeviceDpi);
        var opens = fields + step + caption + S(6);
        var open = current == MacroKind.Open;
        var targetWidth = open ? column - browse.Width - S(8) : column;
        targetFrame.Place(new Rectangle(x, opens, targetWidth, S(Box)), DeviceDpi);
        recorderFrame.Place(new Rectangle(x, opens, column, S(Box)), DeviceDpi);
        browse.SetBounds(x + column - browse.Width, opens, browse.Width, S(Box));

        if (open)
        {
            captions.Add((new Rectangle(x, fields + (step * 2), column, caption), Strings.Macro_Arguments, Strings.Macro_ArgumentsOptional));
            captions.Add((new Rectangle(x, fields + (step * 3), column, caption), Strings.Macro_Icon, null));
        }

        argumentsFrame.Place(new Rectangle(x, fields + (step * 2) + caption + S(6), column, S(Box)), DeviceDpi);
        var icons = fields + (step * 3) + caption + S(6);
        preview.SetBounds(x, icons, S(Box), S(Box));
        chooseIcon.SetBounds(preview.Right + S(10), icons, chooseIcon.FitWidth(DeviceDpi), S(Box));
        ownIcon.SetBounds(chooseIcon.Right + S(4), icons, ownIcon.FitWidth(DeviceDpi), S(Box));

        empty.SetBounds(left, top, width, S(BodyHeight));

        // The footer: Folders, then Remove on the left; Cancel and Save on the right.
        var footer = top + S(BodyHeight + 18);
        manageFolders.SetBounds(left, footer, manageFolders.FitWidth(DeviceDpi), S(Box));
        remove.SetBounds(manageFolders.Right + S(8), footer, remove.FitWidth(DeviceDpi), S(Box));
        cancel.SetBounds(left + width - cancel.FitWidth(DeviceDpi), footer, cancel.FitWidth(DeviceDpi), S(Box));
        save.SetBounds(cancel.Left - S(8) - save.FitWidth(DeviceDpi), footer, save.FitWidth(DeviceDpi), S(Box));

        ClientSize = new Size(S(DialogWidth), footer + S(Box + Pad));
        backdrop.SetBounds(0, 0, ClientSize.Width, ClientSize.Height);
        Invalidate();
    }

    /// <summary>The page repaints whenever the form is invalidated, which is how the captions follow the columns.</summary>
    protected override void OnInvalidated(InvalidateEventArgs e)
    {
        base.OnInvalidated(e);
        backdrop.Invalidate();
    }

    /// <summary>Title, description and captions, drawn into <see cref="Backdrop"/>.</summary>
    private void PaintPage(Graphics graphics, Rectangle page)
    {
        const TextFormatFlags flags = TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix;

        // GDI+ rather than TextRenderer for the one Black line; Theme says why. GDI+ ignores mirroring, so in
        // Arabic the box is flipped here and the line drawn right to left, from the box's right edge.
        graphics.TextRenderingHint = TextRenderingHint.ClearTypeGridFit;
        using (var ink = new SolidBrush(palette.Ink))
        using (var typographic = StringFormat.GenericTypographic)
        {
            if (Theme.IsRtl)
            {
                typographic.FormatFlags |= StringFormatFlags.DirectionRightToLeft;
            }

            graphics.DrawString(Text, Theme.Font(Theme.Scale(18f, DeviceDpi), Weight.Black), ink, Theme.Flip(title with { Height = title.Height * 2 }, page), typographic);
        }

        TextRenderer.DrawText(
            graphics, Description, Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular), Theme.Flip(description, page), palette.Dim, flags | TextFormatFlags.WordBreak | Theme.Start);

        if (working.Count == 0)
        {
            return;
        }

        var bold = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Bold);
        var regular = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
        foreach (var (slot, text, note) in captions)
        {
            var box = Theme.Flip(slot, page);
            TextRenderer.DrawText(graphics, text, bold, box, palette.Ink, flags | TextFormatFlags.SingleLine | Theme.Start);
            if (note is not null)
            {
                // The note follows its caption: to its right, or in Arabic to its left.
                var after = TextRenderer.MeasureText(graphics, text + " ", bold, Size.Empty, flags).Width;
                var beside = Theme.IsRtl ? box with { Width = box.Width - after } : box with { X = box.X + after, Width = box.Width - after };
                TextRenderer.DrawText(graphics, note, regular, beside, palette.Dim, flags | TextFormatFlags.SingleLine | Theme.Start);
            }
        }
    }

    /// <summary>One list row: grip, picture, name, and the slot number the phone shows it under.</summary>
    private void DrawRow(object? sender, DrawItemEventArgs e)
    {
        var graphics = e.Graphics;
        using (var card = new SolidBrush(palette.Card))
        {
            graphics.FillRectangle(card, e.Bounds);
        }

        if (e.Index < 0 || e.Index >= working.Count)
        {
            return;
        }

        var dpi = DeviceDpi;
        var macro = working[e.Index];
        var selected = (e.State & DrawItemState.Selected) != 0;
        var row = Rectangle.Inflate(e.Bounds, 0, -Theme.Scale(1, dpi));

        // Laid out left to right below; Theme.Flip mirrors each box across the row for Arabic.
        var span = row;
        graphics.SmoothingMode = SmoothingMode.AntiAlias;
        graphics.InterpolationMode = InterpolationMode.HighQualityBicubic;
        if (selected)
        {
            using var faint = new SolidBrush(palette.Faint);
            using var shape = Theme.Rounded(row, Theme.Scale(6f, dpi));
            graphics.FillPath(faint, shape);
        }

        var x = row.X + Theme.Scale(8, dpi);
        var grip = Theme.Scale(14, dpi);
        Icons.Draw(graphics, Icons.Grip, Theme.Flip(new RectangleF(x, row.Y + ((row.Height - grip) / 2f), grip, grip), span), palette.Dim, 3.2f);
        x += grip + Theme.Scale(10, dpi);

        var size = Theme.Scale(22, dpi);
        var picture = Theme.Flip(new Rectangle(x, row.Y + ((row.Height - size) / 2), size, size), span);
        if (pictures.GetValueOrDefault(Key(macro)) is { } image)
        {
            graphics.DrawImage(image, picture);
        }
        else
        {
            using var faint = new SolidBrush(selected ? palette.Line : palette.Faint);
            using var shape = Theme.Rounded(picture, Theme.Scale(5f, dpi));
            graphics.FillPath(faint, shape);
        }

        x += size + Theme.Scale(10, dpi);

        // The slot badge: the number the button has on the phone, counted from one as a person counts.
        const TextFormatFlags flags = TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix | TextFormatFlags.SingleLine;
        var slot = (e.Index + 1).ToString(System.Globalization.CultureInfo.InvariantCulture);
        var badgeFont = Theme.Font(Theme.Scale(12f, dpi), Weight.Bold);
        var badgeWidth = Math.Max(Theme.Scale(20, dpi), TextRenderer.MeasureText(graphics, slot, badgeFont, Size.Empty, flags).Width + Theme.Scale(8, dpi));
        var ahead = new Rectangle(row.Right - Theme.Scale(8, dpi) - badgeWidth, row.Y + ((row.Height - Theme.Scale(20, dpi)) / 2), badgeWidth, Theme.Scale(20, dpi));
        var badge = Theme.Flip(ahead, span);
        using (var faint = new SolidBrush(selected ? palette.Card : palette.Faint))
        using (var shape = Theme.Rounded(badge, Theme.Scale(5f, dpi)))
        {
            graphics.FillPath(faint, shape);
        }

        TextRenderer.DrawText(graphics, slot, badgeFont, badge, palette.Dim, flags | TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter);

        var font = Theme.Font(Theme.Scale(14f, dpi), selected ? Weight.Bold : Weight.Regular);
        TextRenderer.DrawText(
            graphics,
            Label(macro),
            font,
            Theme.Flip(new Rectangle(x, row.Y, ahead.Left - Theme.Scale(8, dpi) - x, row.Height), span),
            palette.Ink,
            flags | TextFormatFlags.VerticalCenter | TextFormatFlags.EndEllipsis | Theme.Start);
    }

    /// <summary>Rebuilds the list and selects <paramref name="select"/>, clamped to what is left of it.</summary>
    private void Rebuild(int select)
    {
        filling = true;
        list.BeginUpdate();
        list.Items.Clear();
        foreach (var macro in working)
        {
            // The text is what a screen reader reads out for the row; the painting does not use it.
            list.Items.Add(Label(macro));
        }

        list.EndUpdate();
        filling = false;

        // Assigning the selection outside the guard so the fields follow it; -1 is a valid answer and clears them.
        list.SelectedIndex = working.Count == 0 ? -1 : Math.Clamp(select, 0, working.Count - 1);
        Fill();
    }

    /// <summary>Writes the selected macro into the fields, and settles what shows and what can be clicked.</summary>
    private void Fill()
    {
        if (filling)
        {
            return;
        }

        var index = list.SelectedIndex;
        var macro = index >= 0 ? working[index] : null;

        filling = true;
        name.Text = macro?.Name ?? string.Empty;
        kind.SelectedIndex = macro is null ? 0 : (int)macro.Kind;
        target.Text = macro is null || macro.Kind == MacroKind.Shortcut ? string.Empty : macro.Target;
        recorder.Chord = macro is { Kind: MacroKind.Shortcut } picked && ShortcutKeys.TryParse(picked.Target, out var chord) ? chord : [];
        arguments.Text = macro?.Arguments ?? string.Empty;
        folder.Items.Clear();
        folder.Items.Add(Strings.Macro_NoFolder);
        folder.Items.AddRange(folders.Select(item => item.Name));
        folder.SelectedIndex = macro?.Folder is { } inside ? Math.Max(0, folders.FindIndex(item => item.Name == inside) + 1) : 0;
        filling = false;

        var none = working.Count == 0;
        foreach (var control in full)
        {
            control.Visible = !none;
        }

        empty.Visible = none;
        ApplyKind();
        add.Enabled = working.Count < MacroStore.MaxMacros;

        // A button gone grey says why, in its own words, since a disabled control shows no tooltip.
        add.Text = add.Enabled ? Strings.Macro_AddButton : Strings.Macro_Full.Fill(MacroStore.MaxMacros);
        ownIcon.Enabled = macro?.Icon is not null;
        preview.Picture = macro is null ? null : pictures.GetValueOrDefault(Key(macro));

        // The captions are painted by the form and come and go with the columns.
        Invalidate();
    }

    private void Edited()
    {
        var index = list.SelectedIndex;
        if (filling || index < 0)
        {
            return;
        }

        var current = SelectedKind;
        working[index] = working[index] with
        {
            Name = name.Text,
            Target = current == MacroKind.Shortcut ? recorder.Text : target.Text,
            Arguments = current == MacroKind.Open && arguments.Text.Length > 0 ? arguments.Text : null,
            Kind = current,
            Folder = folder.SelectedIndex > 0 && folder.SelectedIndex <= folders.Count ? folders[folder.SelectedIndex - 1].Name : null,
        };

        // Owner-drawn, so the row's name follows the typing at the cost of one repaint.
        list.Invalidate();
    }

    /// <summary>
    /// The kind was changed: what the old kind held means nothing to the new one, so the fields start empty. Then the fields
    /// that belong to the new kind are shown.
    /// </summary>
    private void KindChanged()
    {
        if (filling || list.SelectedIndex < 0)
        {
            return;
        }

        filling = true;
        target.Text = string.Empty;
        recorder.Chord = [];
        arguments.Text = string.Empty;
        filling = false;
        Edited();
        ApplyKind();
        Relabel();
    }

    /// <summary>Shows the fields of the selected macro's kind, and lays the form out again when the kind is not the one it was laid out for.</summary>
    private void ApplyKind()
    {
        var current = SelectedKind;
        var shown = working.Count > 0;
        var open = shown && current == MacroKind.Open;
        targetFrame.Visible = shown && current != MacroKind.Shortcut;
        recorderFrame.Visible = shown && current == MacroKind.Shortcut;
        browse.Visible = open;
        argumentsFrame.Visible = open;
        chooseIcon.Visible = open;
        ownIcon.Visible = open;
        preview.Visible = open;
        target.AccessibleName = current switch
        {
            MacroKind.Text => Strings.Macro_KindText,
            MacroKind.Command => Strings.Macro_KindCommand,
            _ => Strings.Macro_Opens,
        };
        target.PlaceholderText = current switch
        {
            MacroKind.Text => Strings.Macro_TextHint,
            MacroKind.Command => "pwsh",
            _ => string.Empty,
        };
        if (laidKind != current)
        {
            laidKind = current;
            Relayout();
        }
    }

    /// <summary>The Folders window; what it changes reaches the macros here, so a renamed folder keeps its macros and a deleted one frees them.</summary>
    private void ManageFolders()
    {
        using var window = new FoldersWindow(folders);
        if (window.ShowDialog(this) != DialogResult.OK)
        {
            return;
        }

        folders.Clear();
        folders.AddRange(window.Result);
        for (var i = 0; i < working.Count; i++)
        {
            if (working[i].Folder is { } inside && window.Renames.TryGetValue(inside, out var now))
            {
                working[i] = working[i] with { Folder = now };
            }
        }

        Rebuild(list.SelectedIndex);
    }

    /// <summary>Settles the selected row once its typing stops: its text for a screen reader, and its picture.</summary>
    private void Relabel()
    {
        var index = list.SelectedIndex;
        if (index < 0)
        {
            return;
        }

        var macro = working[index];
        ReadPicture(macro);
        filling = true;
        list.Items[index] = Label(macro);
        list.SelectedIndex = index;
        filling = false;
        preview.Picture = pictures.GetValueOrDefault(Key(macro));
        ownIcon.Enabled = macro.Icon is not null;
        list.Invalidate();
    }

    /// <summary>
    /// Saves, unless a macro has nothing to open. The store would drop that row without a word, and every
    /// macro after it would move up a slot on the phone; so the dialog stays open on it and says why.
    /// </summary>
    private bool Save()
    {
        // A macro the phone added while this window was open is not in the working copy, and saving the copy would
        // drop it without a word. It is kept, after the owner's own.
        var arrived = store.Macros.Where(macro => !opened.Contains(macro) && !working.Contains(macro)).ToList();
        if (working.Count + arrived.Count > MacroStore.MaxMacros)
        {
            DialogResult = DialogResult.None;
            Ask.Message(
                this,
                Strings.Macro_NoRoom,
                Strings.Macro_Title,
                MessageBoxIcon.Warning);
            return false;
        }

        var missing = MacroStore.WithoutTarget(working);
        if (missing < 0)
        {
            if (store.Save([.. working, .. arrived], folders) is not { } failure)
            {
                return true;
            }

            // The edits stay in the dialog, so the owner can fix the cause and press OK again, or cancel.
            DialogResult = DialogResult.None;
            Ask.Message(
                this,
                Strings.Macro_SaveFailed.Fill(store.FilePath, failure),
                Strings.Macro_Title,
                MessageBoxIcon.Warning);
            return false;
        }

        // Save is the dialog's OK button, which has already set the result that closes it.
        DialogResult = DialogResult.None;
        list.SelectedIndex = missing;
        Ask.Message(
            this,
            Strings.Macro_NothingToOpen.Fill(Label(working[missing])),
            Strings.Macro_Title,
            MessageBoxIcon.Warning);
        if (working[missing].Kind == MacroKind.Shortcut)
        {
            recorder.Focus();
        }
        else
        {
            target.Focus();
        }

        return false;
    }

    /// <summary>
    /// Closing any other way than Save (Cancel, Esc, the close box) would throw the edits away, so a window with changes
    /// asks first: Save, Don't save, or Cancel to go back.
    /// </summary>
    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        base.OnFormClosing(e);
        if (e.Cancel || DialogResult == DialogResult.OK || (working.SequenceEqual(opened) && folders.SequenceEqual(openedFolders)))
        {
            return;
        }

        var saveIt = new TaskDialogButton(Strings.Dialog_Save);
        var discard = new TaskDialogButton(Strings.Macro_DontSave);
        var back = new TaskDialogButton(Strings.Common_Cancel);
        var page = new TaskDialogPage
        {
            Caption = Strings.Macro_Title,
            Heading = Strings.Macro_SaveHeading,
            Text = Strings.Macro_SaveText,
            Icon = TaskDialogIcon.Warning,
            RightToLeftLayout = Theme.IsRtl,
            AllowCancel = true,
            Buttons = { saveIt, discard, back },
            DefaultButton = saveIt,
        };

        TaskDialogButton answer;
        try
        {
            answer = TaskDialog.ShowDialog(this, page);
        }
        catch (Exception ex) when (ex is InvalidOperationException or System.ComponentModel.Win32Exception)
        {
            // Not asking would lose the edits; staying open keeps them.
            Log.Write($"Could not ask about unsaved macros: {ex.Message}");
            e.Cancel = true;
            return;
        }

        if (answer == discard)
        {
            return;
        }

        if (answer == saveIt && Save())
        {
            DialogResult = DialogResult.OK;
            return;
        }

        e.Cancel = true;
        DialogResult = DialogResult.None;
    }

    /// <summary>
    /// Starts reading the picture for <paramref name="macro"/> unless it is read or being read. The read can stall on a
    /// shell or network path, so it runs on a worker; the row shows its placeholder tile until the picture lands.
    /// </summary>
    private void ReadPicture(Macro macro)
    {
        // A shortcut or a text has no program to take a picture from; the phone draws its own glyph.
        var key = Key(macro);
        if (macro.Kind == MacroKind.Open && !pictures.ContainsKey(key) && reading.Add(key))
        {
            _ = LoadPicture(macro, key);
        }
    }

    private async Task LoadPicture(Macro macro, string key)
    {
        var png = await Task.Run(() => MacroIcons.Png(macro));

        // A link has no program to take a picture from: its site's icon, the same one the phone is sent.
        if (png is null && !IsDisposed && await store.Favicons.EnsureAsync(macro, closing.Token) is { } site)
        {
            png = await Task.Run(() => MacroIcons.PngForPath(site, MacroIconChunks.DefaultSize));
        }

        // Closed while it was reading: nothing is left to show it, and the images are already disposed.
        if (IsDisposed)
        {
            return;
        }

        Image? image = null;
        if (png is not null)
        {
            // Copied out of the stream: a GDI+ image made from a stream reads it lazily and needs it kept open.
            using var stream = new MemoryStream(png);
            using var decoded = Image.FromStream(stream);
            image = new Bitmap(decoded);
        }

        reading.Remove(key);
        pictures[key] = image;
        list.Invalidate();
        if (list.SelectedIndex >= 0 && Key(working[list.SelectedIndex]) == key)
        {
            preview.Picture = image;
        }
    }

    private void Add()
    {
        if (working.Count >= MacroStore.MaxMacros)
        {
            return;
        }

        working.Add(new Macro(string.Empty, string.Empty, null));
        Rebuild(working.Count - 1);
        name.Focus();
    }

    private void Remove()
    {
        var index = list.SelectedIndex;
        if (index < 0)
        {
            return;
        }

        working.RemoveAt(index);
        Rebuild(index);
        if (working.Count == 0)
        {
            empty.Add.Focus();
        }
    }

    /// <summary>
    /// Follows a mouse drag down or up the list, moving the dragged macro into each row the pointer reaches.
    /// The list itself moves its selection to the row under the pointer as it goes, which is the same row this
    /// moves the macro into, so the selection and the dragged macro stay together.
    /// </summary>
    private void Drag(MouseEventArgs e)
    {
        if (dragging < 0 || e.Button != MouseButtons.Left)
        {
            return;
        }

        var over = list.IndexFromPoint(e.Location);
        if (over >= 0 && over != dragging)
        {
            Reorder(dragging, over);
            dragging = over;
        }
    }

    /// <summary>
    /// Moves one macro to a new place, and the selection with it: the row is what is being moved. Named Reorder
    /// rather than Move because Control already has a Move event, and a method hiding it is an error under
    /// warnings-as-errors rather than the harmless shadowing it looks like.
    /// </summary>
    private void Reorder(int from, int to)
    {
        if (from < 0 || to < 0 || from >= working.Count || to >= working.Count || from == to)
        {
            return;
        }

        var macro = working[from];
        working.RemoveAt(from);
        working.Insert(to, macro);
        Rebuild(to);
    }

    private void Browse()
    {
        if (Pick(Strings.Macro_ChooseTarget, Strings.Macro_FilterPrograms + "|*.*") is not { } chosen)
        {
            return;
        }

        target.Text = chosen;
        if (name.Text.Length == 0)
        {
            // The file's own name is nearly always the right button label, and is far less work than typing it.
            name.Text = Path.GetFileNameWithoutExtension(chosen);
        }

        Relabel();
    }

    /// <summary>
    /// Overrides the picture the phone shows. Left alone for nearly every macro, because the program the
    /// button opens already carries its own icon; this is for the ones that do not — a folder, a URL, a
    /// script — and for the ones whose own icon is not what the owner wants to see on the grid.
    /// </summary>
    private void BrowseIcon()
    {
        var filter = $"{Strings.Macro_FilterIcons}|*.ico;*.exe;*.dll;*.png;*.bmp;*.jpg;*.jpeg;*.gif|{Strings.Macro_FilterAll}|*.*";
        if (Pick(Strings.Macro_ChoosePicture, filter) is { } chosen)
        {
            SetIcon(chosen);
        }
    }

    /// <summary>Sets or, given null, clears the selected macro's picture override.</summary>
    private void SetIcon(string? path)
    {
        var index = list.SelectedIndex;
        if (index < 0)
        {
            return;
        }

        working[index] = working[index] with { Icon = path };
        Relabel();
    }

    /// <summary>One file from the owner, or null when the dialog was cancelled.</summary>
    private string? Pick(string caption, string filter)
    {
        if (list.SelectedIndex < 0)
        {
            return null;
        }

        using var picker = new OpenFileDialog
        {
            Title = caption,
            Filter = filter,
            CheckFileExists = true,
        };

        return picker.ShowDialog(this) == DialogResult.OK ? picker.FileName : null;
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            closing.Cancel();
            closing.Dispose();
            foreach (var image in pictures.Values)
            {
                image?.Dispose();
            }
        }

        base.Dispose(disposing);
    }

    /// <summary>
    /// A child that fills the form behind its controls and paints the form's own words. The form is mirrored by
    /// Windows in Arabic, and a mirrored client area is drawn by GDI mirrored and by GDI+ not; a child is left to
    /// right whatever its form is, so everything painted here follows the one rule in <see cref="Theme.Flip(Rectangle, Rectangle)"/>.
    /// </summary>
    private sealed class Backdrop : System.Windows.Forms.Control
    {
        private readonly Action<Graphics, Rectangle> paint;
        private readonly Palette palette;

        public Backdrop(Action<Graphics, Rectangle> paint, Palette palette)
        {
            this.paint = paint;
            this.palette = palette;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            SetStyle(ControlStyles.Selectable, false);
            TabStop = false;
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            e.Graphics.Clear(palette.Card);
            paint(e.Graphics, ClientRectangle);
        }
    }

    /// <summary>
    /// What the dialog shows before there is a first macro: a dashed box with a word on what a macro can be, and
    /// the one thing to do next. Painted rather than built from labels, apart from its button.
    /// </summary>
    private sealed class EmptyState : System.Windows.Forms.Control
    {
        private static readonly string Headline = Strings.Macro_EmptyHeadline;
        private static readonly string Detail = Strings.Macro_EmptyDetail;

        private readonly Palette palette;

        public EmptyState(Palette palette)
        {
            this.palette = palette;
            Add = new FlatButton(Strings.Macro_Add, ButtonKind.Primary, palette, Icons.Plus);
            AccessibleName = Headline;
            AccessibleDescription = Detail;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            Controls.Add(Add);
        }

        public FlatButton Add { get; }

        private int S(int value) => Theme.Scale(value, DeviceDpi);

        /// <summary>The stack's parts, top to bottom, centred as one block in the box.</summary>
        private (Rectangle Tile, Rectangle Headline, Rectangle Detail, int Button) Arrange()
        {
            var headline = Theme.Font(Theme.Scale(16f, DeviceDpi), Weight.Bold);
            var detailFont = Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular);
            var detail = TextRenderer.MeasureText(
                Detail, detailFont, new Size(S(340), 0), TextFormatFlags.WordBreak | TextFormatFlags.NoPadding | TextFormatFlags.HorizontalCenter);
            var height = S(48 + 14) + headline.Height + S(10) + detail.Height + S(16 + 36);
            var top = (Height - height) / 2;

            var tile = new Rectangle((Width - S(48)) / 2, top, S(48), S(48));
            var words = new Rectangle(0, tile.Bottom + S(14), Width, headline.Height);
            var below = new Rectangle((Width - S(340)) / 2, words.Bottom + S(10), S(340), detail.Height);
            return (tile, words, below, below.Bottom + S(16));
        }

        /// <summary>Laid out again once it has a window, which is when it learns the dpi of the monitor it is on.</summary>
        protected override void OnHandleCreated(EventArgs e)
        {
            base.OnHandleCreated(e);
            PerformLayout();
        }

        protected override void OnLayout(LayoutEventArgs levent)
        {
            base.OnLayout(levent);
            var width = Add.FitWidth(DeviceDpi);
            Add.SetBounds((Width - width) / 2, Arrange().Button, width, S(36));
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            var graphics = e.Graphics;
            graphics.Clear(palette.Card);
            graphics.SmoothingMode = SmoothingMode.AntiAlias;

            using (var dashed = new Pen(palette.Hairline) { DashStyle = DashStyle.Dash })
            using (var box = Theme.Rounded(new RectangleF(0.5f, 0.5f, Width - 1, Height - 1), Theme.Scale(10f, DeviceDpi)))
            {
                graphics.DrawPath(dashed, box);
            }

            var (tile, headline, detail, _) = Arrange();
            using (var faint = new SolidBrush(palette.Faint))
            using (var shape = Theme.Rounded(tile, Theme.Scale(10f, DeviceDpi)))
            {
                graphics.FillPath(faint, shape);
            }

            var icon = S(22);
            Icons.Draw(graphics, Icons.Macro, new RectangleF(tile.X + ((tile.Width - icon) / 2f), tile.Y + ((tile.Height - icon) / 2f), icon, icon), palette.Ink);

            var centred = TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix | TextFormatFlags.HorizontalCenter | Theme.Reading;
            TextRenderer.DrawText(graphics, Headline, Theme.Font(Theme.Scale(16f, DeviceDpi), Weight.Bold), headline, palette.Ink, centred);
            TextRenderer.DrawText(
                graphics, Detail, Theme.Font(Theme.Scale(14f, DeviceDpi), Weight.Regular), detail, palette.Dim, centred | TextFormatFlags.WordBreak);
        }
    }
}
