using System.ComponentModel;
using System.Drawing.Drawing2D;
using System.Globalization;
using System.Text;
using Edgepad.Blob;

namespace Edgepad.Ui;

/// <summary>What the panel needs from the tray: each callback runs on the UI thread, none is given the panel.</summary>
/// <param name="PhoneName">The phone's name, for its column's heading; empty when no phone is known, and the heading says Phone.</param>
internal sealed record ClipPanelHost(
    bool SharingOn,
    Func<bool> PhoneConnected,
    Action<ClipEntry> Paste,
    Func<ClipEntry, Task<bool>> SendToPhone,
    Action<ClipEntry> Remove,
    Action ClearAll,
    string PhoneName = "");

/// <summary>Where the panel opens. Pure, so a test needs no screen.</summary>
internal static class ClipPanelPlacement
{
    private const int Offset = 8;

    /// <summary>
    /// The panel's top-left: just right of and below <paramref name="cursor"/>, flipped to the left of or above it when it
    /// would run past <paramref name="work"/>, then held <paramref name="margin"/> inside it. A panel too big to fit
    /// sits at the work area's origin plus the margin.
    /// </summary>
    public static Point Place(Point cursor, Size panel, Rectangle work, int margin)
    {
        var x = cursor.X + Offset;
        if (x + panel.Width > work.Right - margin)
        {
            x = cursor.X - Offset - panel.Width;
        }

        var y = cursor.Y + Offset;
        if (y + panel.Height > work.Bottom - margin)
        {
            y = cursor.Y - Offset - panel.Height;
        }

        return new Point(
            Fit(x, work.Left + margin, work.Right - margin - panel.Width),
            Fit(y, work.Top + margin, work.Bottom - margin - panel.Height));
    }

    /// <summary>Clamps, and when the range is inverted the low end wins: the top-left corner stays reachable.</summary>
    private static int Fit(int value, int low, int high) => Math.Max(low, Math.Min(value, high));
}

/// <summary>Splits the history into the panel's two columns. Pure, so a test needs no window.</summary>
internal static class ClipColumns
{
    /// <summary>What each end copied, in the order given (newest first): this laptop's, then the phone's.</summary>
    public static (List<ClipEntry> Laptop, List<ClipEntry> Phone) Split(IReadOnlyList<ClipEntry> items) =>
        ([.. items.Where(entry => entry.Side == ClipSide.Laptop)], [.. items.Where(entry => entry.Side == ClipSide.Phone)]);

    /// <summary>The first matching row, looking in column <paramref name="from"/> first: the same text may stand in both.</summary>
    public static (int Side, int Row)? Find<T>(List<T>[] columns, int from, Predicate<T> match)
    {
        for (var step = 0; step < columns.Length; step++)
        {
            var side = (from + step) % columns.Length;
            var row = columns[side].FindIndex(match);
            if (row >= 0)
            {
                return (side, row);
            }
        }

        return null;
    }
}

/// <summary>
/// The clipboard history, opened at the cursor by the clipboard shortcut or the tray row: two columns, this laptop's
/// copies and the phone's, newest first in each. Enter or a click picks one, Ctrl+Enter or the phone button sends it to
/// the phone, Delete forgets it, Left and Right change column, Esc or a click elsewhere closes. It takes the keyboard, so
/// it is a real window, unlike the level readout. It stays current while open: <see cref="Reload"/> takes a newer list
/// and keeps the selection and scroll. The text it shows is never logged.
/// </summary>
internal sealed class ClipboardPanel : Form
{
    private const int Width96 = 620;
    private const int MaxHeight96 = 440;
    private const int HeaderHeight96 = 44;
    private const int ColumnHeadHeight96 = 28;
    private const int MinBody96 = 96;
    private const int Pad96 = 8;
    private const int Gap96 = 4;
    private const int EmptyHeight96 = 200;
    private const int WsExToolWindow = 0x00000080;

    private readonly Palette palette = Palette.Current;
    private readonly ClipPanelHost host;
    private readonly List<ClipEntry> items;
    private readonly List<ClipRow>[] rows = [[], []];
    private readonly ToolTip tip = new();
    private readonly Label title;
    private readonly Label[] heads;
    private readonly FlatButton clearAll;
    private readonly Panel[] bodies;
    private Control? emptyView;
    private bool keyboard;
    private bool asking;
    private bool square;
    private int column;
    private int selected;

    public ClipboardPanel(IReadOnlyList<ClipEntry> items, ClipPanelHost host)
    {
        this.host = host;
        this.items = [.. items];

        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.Manual;
        ShowInTaskbar = false;
        TopMost = true;
        BackColor = palette.Card;
        DoubleBuffered = true;
        AutoScaleMode = AutoScaleMode.None;
        Text = Strings.Clip_Title;
        AccessibleName = Strings.Clip_Title;

        title = new Label
        {
            Text = Strings.Clip_Title,
            BackColor = palette.Card,
            ForeColor = palette.Ink,
            AutoSize = false,
            TextAlign = ContentAlignment.MiddleLeft,
            UseMnemonic = false,
            RightToLeft = Theme.Direction,
        };
        heads =
        [
            Head(Strings.Clip_FromLaptop),
            Head(host.PhoneName.Length > 0 ? host.PhoneName : Strings.Clip_FromPhone),
        ];
        clearAll = new FlatButton(Strings.Clip_ClearAll, ButtonKind.Ghost, palette);
        clearAll.Click += (_, _) => ClearAll();
        bodies = [NewBody(heads[0].Text), NewBody(heads[1].Text)];

        Controls.AddRange([title, clearAll, heads[0], heads[1], bodies[0], bodies[1]]);
        Build();
    }

    /// <summary>A tool window: out of Alt-Tab, and it does not leave a taskbar button when it takes focus.</summary>
    protected override CreateParams CreateParams
    {
        get
        {
            var parameters = base.CreateParams;
            parameters.ExStyle |= WsExToolWindow;
            return parameters;
        }
    }

    /// <summary>Text cut to what a row shows: runs of blanks become one space, blank lines go, three lines of 240 characters at most.</summary>
    internal static string Preview(string text)
    {
        const int MaxChars = 240;
        var lines = new List<string>(3);
        var more = false;
        foreach (var raw in text.Replace("\r", string.Empty).Split('\n'))
        {
            var line = Collapse(raw);
            if (line.Length == 0)
            {
                continue;
            }

            if (lines.Count == 3)
            {
                more = true;
                break;
            }

            lines.Add(line);
        }

        var joined = string.Join('\n', lines);
        if (joined.Length > MaxChars)
        {
            var cut = MaxChars - 1;
            if (char.IsHighSurrogate(joined[cut - 1]))
            {
                cut--;
            }

            return joined[..cut].TrimEnd() + "…";
        }

        return more ? joined + "…" : joined;
    }

    private static string Collapse(string line)
    {
        var sb = new StringBuilder(line.Length);
        var space = false;
        foreach (var c in line)
        {
            if (char.IsWhiteSpace(c))
            {
                space = sb.Length > 0;
                continue;
            }

            if (space)
            {
                sb.Append(' ');
                space = false;
            }

            sb.Append(c);
        }

        return sb.ToString();
    }

    private static readonly CompositeFormat MinutesFormat = CompositeFormat.Parse(Strings.Clip_MinutesAgo);
    private static readonly CompositeFormat HoursFormat = CompositeFormat.Parse(Strings.Clip_HoursAgo);
    private static readonly CompositeFormat DaysFormat = CompositeFormat.Parse(Strings.Clip_DaysAgo);

    /// <summary>How long ago it was copied. Which end it came from is the column it stands in.</summary>
    private static string Meta(ClipEntry entry)
    {
        var age = RelativeAge.Of(DateTimeOffset.Now - entry.At);
        var culture = CultureInfo.CurrentCulture;
        return age.Unit switch
        {
            AgeUnit.Minutes => string.Format(culture, MinutesFormat, age.Count),
            AgeUnit.Hours => string.Format(culture, HoursFormat, age.Count),
            AgeUnit.Days => string.Format(culture, DaysFormat, age.Count),
            _ => Strings.Clip_JustNow,
        };
    }

    private Label Head(string text) => new()
    {
        Text = text,
        BackColor = palette.Card,
        ForeColor = palette.Dim,
        AutoSize = false,
        AutoEllipsis = true,
        TextAlign = ContentAlignment.MiddleLeft,
        UseMnemonic = false,
        RightToLeft = Theme.Direction,
    };

    private Panel NewBody(string name)
    {
        var body = new Panel
        {
            AutoScroll = true,
            BackColor = palette.Card,
            AccessibleRole = AccessibleRole.List,
            AccessibleName = name,
        };
        body.HandleCreated += (_, _) =>
        {
            // The list scrolls natively, and its bars would otherwise be Windows' light ones on a dark card.
            if (palette.IsDark)
            {
                Theme.DarkScrollbars(body.Handle);
            }
        };
        return body;
    }

    private ClipEntry? CurrentEntry => rows[column].Count > 0 && selected < rows[column].Count ? rows[column][selected].Entry : null;

    /// <summary>
    /// Takes a newer list while the panel is open: the rows are made again, and the selected copy stays selected and each
    /// column keeps its scroll. A copy that was not there before, or came in again, shows a short highlight.
    /// </summary>
    public void Reload(IReadOnlyList<ClipEntry> latest)
    {
        if (IsDisposed || Disposing)
        {
            return;
        }

        var keep = CurrentEntry?.Text;
        var from = column;
        var known = items.GroupBy(entry => entry.Text).ToDictionary(group => group.Key, group => group.First().At);
        var scrolls = new[] { -bodies[0].AutoScrollPosition.Y, -bodies[1].AutoScrollPosition.Y };

        items.Clear();
        items.AddRange(latest);
        Build();

        if (keep is not null && ClipColumns.Find(rows, from, candidate => candidate.Entry.Text == keep) is { } kept)
        {
            SelectRow(kept.Side, kept.Row);
        }

        for (var side = 0; side < bodies.Length; side++)
        {
            bodies[side].AutoScrollPosition = new Point(0, scrolls[side]);
            foreach (var fresh in rows[side].Where(candidate => !known.TryGetValue(candidate.Entry.Text, out var before) || before != candidate.Entry.At))
            {
                fresh.Arrived();
            }
        }

        // Taller than before, it must not run off the bottom of the screen.
        var work = Screen.FromControl(this).WorkingArea;
        if (Bottom > work.Bottom - Pad96)
        {
            Top = Math.Max(work.Top + Pad96, work.Bottom - Pad96 - Height);
        }
    }

    /// <summary>Lays the whole panel out for the current dpi and the items left: header, then the columns or the empty state.</summary>
    private void Build()
    {
        var dpi = DeviceDpi;
        var width = Theme.Scale(Width96, dpi);
        var headerH = Theme.Scale(HeaderHeight96, dpi);
        var headH = Theme.Scale(ColumnHeadHeight96, dpi);
        var pad = Theme.Scale(Pad96, dpi);
        var maxBody = Theme.Scale(MaxHeight96, dpi) - headerH - headH;
        var half = width / 2;

        SuspendLayout();
        foreach (var side in rows)
        {
            foreach (var row in side)
            {
                row.Dispose();
            }

            side.Clear();
        }

        foreach (var body in bodies)
        {
            body.Controls.Clear();
            body.AutoScrollPosition = Point.Empty;
        }

        emptyView?.Dispose();
        emptyView = null;

        var empty = items.Count == 0;
        int bodyH;
        if (empty)
        {
            bodyH = Theme.Scale(EmptyHeight96, dpi);
            emptyView = new EmptyState(palette, host.SharingOn) { Bounds = new Rectangle(0, headerH, width, bodyH) };
            Controls.Add(emptyView);
            headH = 0;
        }
        else
        {
            var connected = host.PhoneConnected();
            var (laptop, phone) = ClipColumns.Split(items);
            var content = Math.Max(Fill(0, laptop, half, maxBody, connected), Fill(1, phone, half, maxBody, connected));
            bodyH = Math.Clamp(content, Theme.Scale(MinBody96, dpi), maxBody);
            if (rows[column].Count == 0)
            {
                column = 1 - column;
            }

            selected = Math.Clamp(selected, 0, Math.Max(0, rows[column].Count - 1));
            rows[column][selected].IsSelected = true;
        }

        foreach (var control in new Control[] { heads[0], heads[1], bodies[0], bodies[1] })
        {
            control.Visible = !empty;
        }

        clearAll.Visible = !empty;
        var button = new Size(clearAll.FitWidth(dpi), Theme.Scale(36, dpi));
        title.Font = Theme.Font(Theme.Scale(14f, dpi), Weight.Bold);
        var headerBox = new Rectangle(0, 0, width, headerH);
        title.Bounds = Theme.Flip(new Rectangle(pad + pad, 0, width - (4 * pad) - button.Width, headerH), headerBox);
        clearAll.Bounds = Theme.Flip(new Rectangle(width - (2 * pad) - button.Width, (headerH - button.Height) / 2, button.Width, button.Height), headerBox);

        var page = new Rectangle(0, 0, width, headerH + headH + bodyH);
        for (var side = 0; side < 2; side++)
        {
            heads[side].Font = Theme.Font(Theme.Scale(12f, dpi), Weight.Bold);
            heads[side].Bounds = Theme.Flip(new Rectangle((side * half) + pad + pad, headerH, half - (3 * pad), headH), page);
            bodies[side].Bounds = Theme.Flip(new Rectangle(side * half, headerH + headH, half, bodyH), page);
        }

        ClientSize = new Size(width, headerH + headH + bodyH);
        ResumeLayout(true);
    }

    /// <summary>
    /// Makes one column's rows and returns the height they need, 0 for none. A scrollbar takes its share of the width,
    /// which can wrap a line more, so the column is laid out again once when it will scroll.
    /// </summary>
    private int Fill(int side, List<ClipEntry> list, int half, int maxBody, bool connected)
    {
        if (list.Count == 0)
        {
            return 0;
        }

        var dpi = DeviceDpi;
        var pad = Theme.Scale(Pad96, dpi);
        var gap = Theme.Scale(Gap96, dpi);
        var fullWidth = half - (2 * pad);
        var rowWidth = fullWidth;
        int content;
        while (true)
        {
            foreach (var row in rows[side])
            {
                row.Dispose();
            }

            rows[side].Clear();
            var y = pad;
            foreach (var entry in list)
            {
                var row = new ClipRow(entry, Meta(entry), palette, connected, tip);
                row.Picked += (_, _) => host.Paste(row.Entry);
                row.SendRequested += (_, _) => _ = host.SendToPhone(row.Entry);
                row.RemoveRequested += (_, _) =>
                {
                    SelectRow(side, rows[side].IndexOf(row));
                    RemoveSelected();
                };
                row.Hovered += (_, _) =>
                {
                    keyboard = false;
                    SelectRow(side, rows[side].IndexOf(row));
                };
                var height = row.Fit(rowWidth);
                row.Bounds = new Rectangle(pad, y, rowWidth, height);
                rows[side].Add(row);
                y += height + gap;
            }

            content = y - gap + pad;
            if (content <= maxBody || rowWidth < fullWidth)
            {
                break;
            }

            rowWidth = fullWidth - SystemInformation.VerticalScrollBarWidth;
        }

        bodies[side].Controls.AddRange([.. rows[side]]);
        return content;
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        square = !Theme.RoundCorners(Handle, palette.Line);
        ResizeRedraw = square;
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        if (square)
        {
            Theme.SquareBorder(e.Graphics, ClientSize, palette.Line);
        }
    }

    protected override void OnShown(EventArgs e)
    {
        base.OnShown(e);
        Activate();
        Reveal.Window(this);
    }

    protected override void OnDpiChanged(DpiChangedEventArgs e)
    {
        base.OnDpiChanged(e);
        Build();
    }

    /// <summary>A click elsewhere ends the panel, like a menu. Not while the Clear all question is open. A send already under way carries on without it.</summary>
    protected override void OnDeactivate(EventArgs e)
    {
        base.OnDeactivate(e);
        if (!asking && !IsDisposed && !Disposing)
        {
            Close();
        }
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            tip.Dispose();
        }

        base.Dispose(disposing);
    }

    private void SelectRow(int side, int index)
    {
        if (side < 0 || side >= rows.Length || index < 0 || index >= rows[side].Count)
        {
            return;
        }

        if (side != column || index != selected)
        {
            if (selected < rows[column].Count)
            {
                rows[column][selected].IsSelected = false;
            }

            column = side;
            selected = index;
        }

        var row = rows[column][selected];
        row.IsSelected = true;
        row.KeyboardRing = keyboard;
        if (keyboard)
        {
            bodies[column].ScrollControlIntoView(row);
        }
    }

    private void RemoveSelected()
    {
        if (CurrentEntry is not { } entry)
        {
            return;
        }

        host.Remove(entry);
        items.Remove(entry);
        Build();
        keyboard = true;
        SelectRow(column, selected);
    }

    private void ClearAll()
    {
        asking = true;
        bool confirmed;
        try
        {
            confirmed = Ask.Confirm(this, Strings.Clip_ClearBody.Fill(items.Count), Strings.Clip_ClearTitle, MessageBoxIcon.Warning, Strings.Clip_ClearAll, Strings.Common_Cancel);
        }
        finally
        {
            asking = false;
        }

        if (!confirmed)
        {
            return;
        }

        host.ClearAll();
        items.Clear();
        Build();
    }

    /// <summary>Keys go to the panel whichever control has focus; Enter and Space stay with the Clear all button when it has it.</summary>
    protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
    {
        var onButton = ActiveControl is Button;
        var any = rows[0].Count + rows[1].Count > 0;
        switch (keyData)
        {
            case Keys.Escape:
                Close();
                return true;
            case Keys.Down or Keys.Up or Keys.Home or Keys.End when any:
                keyboard = true;
                SelectRow(column, keyData switch
                {
                    Keys.Down => Math.Min(selected + 1, rows[column].Count - 1),
                    Keys.Up => Math.Max(selected - 1, 0),
                    Keys.Home => 0,
                    _ => rows[column].Count - 1,
                });
                return true;
            case Keys.Left or Keys.Right when any:
                // Left is the column on the left of the screen, which in a right-to-left language is the second.
                var toward = (keyData == Keys.Left) == Theme.IsRtl ? 1 : 0;
                if (rows[toward].Count > 0)
                {
                    keyboard = true;
                    SelectRow(toward, Math.Min(selected, rows[toward].Count - 1));
                }

                return true;
            case Keys.Enter when any && !onButton && CurrentEntry is { } paste:
                host.Paste(paste);
                return true;
            case Keys.Control | Keys.Enter when CurrentEntry is { } send:
                _ = host.SendToPhone(send);
                return true;
            case Keys.Delete when any:
                RemoveSelected();
                return true;
            default:
                return base.ProcessCmdKey(ref msg, keyData);
        }
    }

    /// <summary>The list's empty state: the clipboard icon, what is missing and, when sharing is off, how to turn it on.</summary>
    private sealed class EmptyState : Control
    {
        private readonly Palette palette;
        private readonly string hint;

        public EmptyState(Palette palette, bool sharingOn)
        {
            this.palette = palette;
            hint = sharingOn ? Strings.Clip_EmptyHint : Strings.Clip_EmptyOff;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer, true);
            BackColor = palette.Card;
            AccessibleRole = AccessibleRole.StaticText;
            AccessibleName = Strings.Clip_Empty + ". " + hint;
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            var dpi = DeviceDpi;
            var graphics = e.Graphics;
            graphics.Clear(palette.Card);
            graphics.SmoothingMode = SmoothingMode.AntiAlias;

            var icon = Theme.Scale(32, dpi);
            var top = Theme.Scale(32, dpi);
            Icons.Draw(graphics, Icons.Clipboard, new RectangleF((Width - icon) / 2f, top, icon, icon), palette.Dim);

            const TextFormatFlags centred = TextFormatFlags.HorizontalCenter | TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix | TextFormatFlags.WordBreak;
            var headFont = Theme.Font(Theme.Scale(14f, dpi), Weight.Bold);
            var headY = top + icon + Theme.Scale(12, dpi);
            var head = new Rectangle(0, headY, Width, headFont.Height);
            TextRenderer.DrawText(graphics, Strings.Clip_Empty, headFont, head, palette.Ink, centred | Theme.Reading);

            var hintFont = Theme.Font(Theme.Scale(12f, dpi), Weight.Regular);
            var hintWidth = Math.Min(Theme.Scale(280, dpi), Width);
            var hintBox = new Rectangle((Width - hintWidth) / 2, head.Bottom + Theme.Scale(4, dpi), hintWidth, Height - head.Bottom);
            TextRenderer.DrawText(graphics, hint, hintFont, hintBox, palette.Dim, centred | Theme.Reading);
        }
    }

    /// <summary>
    /// One copied text: a preview of up to three lines, then how long ago. Custom-drawn like
    /// <see cref="CodeBoxes"/>, but a real control so a screen reader meets a list item, not a picture. Never focused
    /// itself: the panel owns the keyboard and tells the row whether it is the selected one.
    /// </summary>
    private sealed class ClipRow : Control
    {
        private const int PadX = 12;
        private const int PadY = 12;
        private const int LineHeight = 18;
        private const int SendSize = 28;
        private const int SendGap = 8;

        private readonly string preview;
        private readonly string meta;
        private readonly Palette palette;
        private readonly bool canSend;
        private readonly ToolTip tip;
        private System.Windows.Forms.Timer? fade;
        private long fadeStart;
        private double glow;
        private int lines = 1;
        private bool selected;
        private bool ring;
        private bool overSend;
        private bool overBin;

        public ClipRow(ClipEntry entry, string meta, Palette palette, bool canSend, ToolTip tip)
        {
            Entry = entry;
            this.meta = meta;
            this.palette = palette;
            this.canSend = canSend;
            this.tip = tip;
            preview = Preview(entry.Text);
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.StandardClick, true);
            SetStyle(ControlStyles.Selectable, false);
            TabStop = false;
            BackColor = palette.Card;
            AccessibleRole = AccessibleRole.ListItem;
            AccessibleName = preview.Replace('\n', ' ') + ". " + meta;
        }

        public event EventHandler? Picked;

        public event EventHandler? SendRequested;

        public event EventHandler? RemoveRequested;

        public event EventHandler? Hovered;

        /// <summary>The copy this row shows.</summary>
        public ClipEntry Entry { get; }

        [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
        public bool IsSelected
        {
            get => selected;
            set
            {
                if (selected == value)
                {
                    return;
                }

                selected = value;
                Invalidate();
                if (value)
                {
                    AccessibilityNotifyClients(AccessibleEvents.Focus, -1);
                }
            }
        }

        /// <summary>The focus ring, drawn only once the keyboard is what moved the selection.</summary>
        [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
        public bool KeyboardRing
        {
            set
            {
                if (ring != value)
                {
                    ring = value;
                    Invalidate();
                }
            }
        }

        /// <summary>A copy that just came in: the accent shows behind it and fades away over the reveal tier. Nothing while animations are off.</summary>
        public void Arrived()
        {
            var duration = Theme.Motion.Reveal;
            if (duration == 0)
            {
                return;
            }

            fade?.Dispose();
            fadeStart = Environment.TickCount64;
            glow = 1;
            fade = new System.Windows.Forms.Timer { Interval = 15 };
            fade.Tick += (_, _) =>
            {
                var progress = Progress.Of(Environment.TickCount64 - fadeStart, duration);
                glow = 1 - progress;
                if (progress >= 1)
                {
                    fade?.Dispose();
                    fade = null;
                }

                Invalidate();
            };
            fade.Start();
            Invalidate();
        }

        private static int Pitch(int dpi) => Math.Max(Theme.Scale(LineHeight, dpi), PreviewFont(dpi).Height);

        private static Font PreviewFont(int dpi) => Theme.Font(Theme.Scale(13f, dpi), Weight.Regular);

        private static TextFormatFlags TextFlags => TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix | TextFormatFlags.WordBreak | TextFormatFlags.EndEllipsis | Theme.Start;

        private int TextWidth(int width, int dpi) =>
            width - (2 * Theme.Scale(PadX, dpi)) - ((canSend ? 2 : 1) * Theme.Scale(SendSize + SendGap, dpi));

        /// <summary>Sizes the row for <paramref name="width"/> and returns its height: the text's lines, its meta line, and the padding.</summary>
        public int Fit(int width)
        {
            var dpi = DeviceDpi;
            var font = PreviewFont(dpi);
            var measured = TextRenderer.MeasureText(preview, font, new Size(TextWidth(width, dpi), int.MaxValue), TextFlags).Height;
            lines = Math.Clamp((int)Math.Ceiling(measured / (double)font.Height), 1, 3);
            return (2 * Theme.Scale(PadY, dpi)) + (lines * Pitch(dpi)) + Theme.Scale(LineHeight, dpi);
        }

        private Rectangle SendRect(int dpi)
        {
            var size = Theme.Scale(SendSize, dpi);
            return Theme.Flip(new Rectangle(Width - Theme.Scale(PadX, dpi) - size, (Height - size) / 2, size, size), ClientRectangle);
        }

        // Before the send button, or in its place while there is no phone to send to.
        private Rectangle BinRect(int dpi)
        {
            var size = Theme.Scale(SendSize, dpi);
            var right = Width - Theme.Scale(PadX, dpi) - (canSend ? Theme.Scale(SendSize + SendGap, dpi) : 0);
            return Theme.Flip(new Rectangle(right - size, (Height - size) / 2, size, size), ClientRectangle);
        }

        protected override void Dispose(bool disposing)
        {
            if (disposing)
            {
                fade?.Dispose();
            }

            base.Dispose(disposing);
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            var dpi = DeviceDpi;
            var graphics = e.Graphics;
            graphics.Clear(palette.Card);
            graphics.SmoothingMode = SmoothingMode.AntiAlias;

            var radius = Theme.Scale(8f, dpi);
            var shape = new RectangleF(0.5f, 0.5f, Width - 1, Height - 1);
            using (var path = Theme.Rounded(shape, radius))
            {
                if (selected && !palette.HighContrast)
                {
                    using var fill = new SolidBrush(palette.Faint);
                    graphics.FillPath(fill, path);
                }

                if (glow > 0)
                {
                    using var arrived = new SolidBrush(Color.FromArgb((int)(glow * (palette.IsDark ? 72 : 52)), palette.Accent));
                    graphics.FillPath(arrived, path);
                }

                // A contrast theme tells the selected row apart by its outline, not a tint (as the tray menu does).
                if (selected && (ring || palette.HighContrast))
                {
                    using var pen = new Pen(palette.Accent, Theme.Scale(2f, dpi));
                    using var inner = Theme.Rounded(RectangleF.Inflate(shape, -1, -1), Theme.Inner(radius, 1f));
                    graphics.DrawPath(pen, inner);
                }
            }

            var padX = Theme.Scale(PadX, dpi);
            var padY = Theme.Scale(PadY, dpi);
            var pitch = Pitch(dpi);
            var width = TextWidth(Width, dpi);
            var textBox = new Rectangle(padX, padY, width, lines * pitch);
            TextRenderer.DrawText(graphics, preview, PreviewFont(dpi), Theme.Flip(textBox, ClientRectangle), palette.Ink, TextFlags);

            var metaFont = Theme.Font(Theme.Scale(11f, dpi), Weight.Regular);
            var metaBox = new Rectangle(padX, textBox.Bottom, width, Theme.Scale(LineHeight, dpi));
            TextRenderer.DrawText(
                graphics, meta, metaFont, Theme.Flip(metaBox, ClientRectangle), palette.Dim,
                TextFormatFlags.NoPadding | TextFormatFlags.NoPrefix | TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | Theme.Start);

            if (selected)
            {
                DrawButton(graphics, BinRect(dpi), Icons.Trash, overBin);
                if (canSend)
                {
                    DrawButton(graphics, SendRect(dpi), Icons.Smartphone, overSend);
                }
            }
        }

        private void DrawButton(Graphics graphics, Rectangle button, string glyph, bool over)
        {
            var dpi = DeviceDpi;
            if (over)
            {
                using var path = Theme.Rounded(button, Theme.Scale(8f, dpi));
                using var fill = new SolidBrush(Theme.Mix(palette.Faint, palette.Ink, 0.12f));
                graphics.FillPath(fill, path);
            }

            var icon = Theme.Scale(16, dpi);
            Icons.Draw(
                graphics, glyph,
                new RectangleF(button.Left + ((button.Width - icon) / 2f), button.Top + ((button.Height - icon) / 2f), icon, icon),
                over ? palette.Ink : palette.Dim);
        }

        private void SetOver(bool send, bool bin)
        {
            if (overSend == send && overBin == bin)
            {
                return;
            }

            overSend = send;
            overBin = bin;
            Cursor = send || bin ? Cursors.Hand : Cursors.Default;
            Invalidate();
            if (send || bin)
            {
                var button = send ? SendRect(DeviceDpi) : BinRect(DeviceDpi);
                tip.Show(send ? Strings.Clip_SendToPhone : Mnemonic.Plain(Strings.Macro_Remove), this, button.Left, button.Bottom + 2);
            }
            else
            {
                tip.Hide(this);
            }
        }

        protected override void OnMouseEnter(EventArgs e)
        {
            base.OnMouseEnter(e);
            Hovered?.Invoke(this, EventArgs.Empty);
        }

        protected override void OnMouseMove(MouseEventArgs e)
        {
            base.OnMouseMove(e);
            SetOver(
                send: selected && canSend && SendRect(DeviceDpi).Contains(e.Location),
                bin: selected && BinRect(DeviceDpi).Contains(e.Location));
        }

        protected override void OnMouseLeave(EventArgs e)
        {
            base.OnMouseLeave(e);
            SetOver(send: false, bin: false);
        }

        protected override void OnMouseUp(MouseEventArgs e)
        {
            base.OnMouseUp(e);
            if (e.Button != MouseButtons.Left || !ClientRectangle.Contains(e.Location))
            {
                return;
            }

            if (selected && canSend && SendRect(DeviceDpi).Contains(e.Location))
            {
                SendRequested?.Invoke(this, EventArgs.Empty);
            }
            else if (selected && BinRect(DeviceDpi).Contains(e.Location))
            {
                RemoveRequested?.Invoke(this, EventArgs.Empty);
            }
            else
            {
                Picked?.Invoke(this, EventArgs.Empty);
            }
        }
    }
}
