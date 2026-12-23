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
    private static MacroWindow? open;

    /// <summary>
    /// Opens the editor modally and saves on Save. Does nothing on Cancel. While it is open, the menu row brings it
    /// to the front: two editors would each save their own copy of the list.
    /// </summary>
    public static void Show(MacroStore store)
    {
        if (open is { } shown)
        {
            shown.Activate();
            return;
        }

        using var window = new MacroWindow(store);
        open = window;
        try
        {
            window.ShowDialog();
        }
        finally
        {
            open = null;
        }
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
internal sealed partial class MacroWindow : Form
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
    private static readonly string Description = Strings.Macro_Description.Fill(MacroStore.MaxMacros);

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
    private readonly TextBox search = new() { BorderStyle = BorderStyle.None, AccessibleName = Strings.Macro_Search, PlaceholderText = Strings.Macro_Search };
    private readonly TextBox name = new() { BorderStyle = BorderStyle.None, AccessibleName = Strings.Macro_Name };
    private readonly TextBox target = new() { BorderStyle = BorderStyle.None, AccessibleName = Strings.Macro_Opens };
    private readonly TextBox arguments = new() { BorderStyle = BorderStyle.None, AccessibleName = Strings.Macro_Arguments, PlaceholderText = Strings.Macro_ArgumentsNone };
    private readonly Dropdown kind = Choice(Strings.Macro_KindOpen, Strings.Macro_KindShortcut, Strings.Macro_KindText, Strings.Macro_KindCommand);
    private readonly Dropdown folder = Choice();
    private readonly KeyRecorder recorder = new();
    private readonly Framed searchFrame;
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

        searchFrame = new Framed(search, palette, radius: 8, inset: 12);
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
        full = [searchFrame, listFrame, add, kindFrame, folderFrame, nameFrame, targetFrame, browse, argumentsFrame, preview, chooseIcon, ownIcon, remove];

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
        search.TextChanged += (_, _) => Find();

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
        Controls.AddRange([searchFrame, listFrame, add, kindFrame, folderFrame, nameFrame, targetFrame, recorderFrame, browse, argumentsFrame, chooseIcon, ownIcon, preview, empty, manageFolders, remove, save, cancel, backdrop]);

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
            // Enter in the search box searches; it is not the dialog's Save.
            case Keys.Enter when search.Focused:
                Find();
                return true;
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
}
