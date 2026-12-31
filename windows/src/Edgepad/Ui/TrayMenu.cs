using System.ComponentModel;
using System.Drawing.Drawing2D;
using Edgepad.Net;

namespace Edgepad.Ui;

/// <summary>
/// The tray menu, drawn as the design's dropdown: a status header, then rows with a muted icon, a label and a
/// hint, hairline separators and a destructive item. It stays a ContextMenuStrip underneath, so keyboard
/// navigation, focus, the accessibility tree and the shell's own show-and-dismiss handling are all Windows'
/// rather than reimplemented; only the painting and the measurements are this class's.
///
/// Every row sizes itself here rather than through the menu's own layout. ToolStripDropDownMenu measures its
/// items from their text alone and gives them all one height, which a 62 px header and 34 px rows cannot share,
/// so each item is set to a fixed size and the menu reports its own.
/// </summary>
internal sealed class TrayMenu : ContextMenuStrip
{
    // The design's measurements at 96 dpi.
    private const int DefaultWidth96 = 300;
    private const int Inset = 4;
    private const int RowHeight = 34;
    private const int HeaderHeight = 62;
    private const int SeparatorHeight = 9;

    // One more line of the header's status text, at 96 dpi.
    private const int StatusLineHeight = 17;

    private readonly int width96;

    // Every row's width as last restyled: the design's, or what the longest label needs.
    private int rowWidth;
    private bool rounded;

    // Known limit (UX-D25): WinForms has no interpolator, so the reveal is stepped by hand, on a timer that runs only while
    // the menu opens. If a device shows corner artefacts from the clip, set this to false and the menu fades in instead.
    private static bool RevealByClip => true;

    private readonly System.Windows.Forms.Timer reveal = new() { Interval = 15 };
    private readonly bool revealed;
    private long revealStart;
    private int revealMs;
    private bool fromBottom;

    /// <param name="withHeader">The status header on top: the tray menu has it, a submenu does not.</param>
    /// <param name="width">The menu's width at 96 dpi; a drop-down's list is as wide as its box.</param>
    public TrayMenu(bool withHeader = true, int width = DefaultWidth96)
    {
        width96 = width;
        ShowImageMargin = false;
        ShowCheckMargin = false;
        Renderer = new MenuRenderer();
        revealed = withHeader;
        reveal.Tick += (_, _) => StepReveal();
        if (withHeader)
        {
            Items.Add(Header);
        }
    }

    private bool keepOpen;

    /// <summary>
    /// Whether the click being handled leaves the menu open: a switch row is flipped where it can be seen, every other row
    /// closes the menu as in any Windows menu. Told to the menu above too, since a click in a submenu dismisses both.
    /// </summary>
    public void KeepOpen(bool on)
    {
        keepOpen = on;
        if (OwnerItem?.Owner is TrayMenu parent)
        {
            parent.KeepOpen(on);
        }
    }

    /// <summary>
    /// A submenu opens on the screen its parent menu is on: Windows would let it run on to the next one. Placed after the
    /// Opening handlers, which restyle it, so the size is the one it opens at.
    /// </summary>
    protected override void OnOpening(CancelEventArgs e)
    {
        base.OnOpening(e);
        if (!e.Cancel && OwnerItem is ToolStripDropDownItem { Owner: TrayMenu parent } owner)
        {
            var row = parent.RectangleToScreen(owner.Bounds);
            var at = Beside(row, GetPreferredSize(Size.Empty), Screen.FromRectangle(parent.Bounds).WorkingArea, Theme.IsRtl);

            // Kept for Windows too, which places it again when the row moves under an open submenu.
            owner.DropDownDirection = at.X < row.X ? ToolStripDropDownDirection.Left : ToolStripDropDownDirection.Right;
            Location = at;
        }
    }

    /// <summary>
    /// Where a submenu goes on the desktop: at its row's right (left in a right-to-left language) if it fits in the
    /// screen's working area, else on the other side; then moved as far as it takes to be inside.
    /// </summary>
    internal static Point Beside(Rectangle row, Size menu, Rectangle work, bool rtl)
    {
        var right = row.Right + menu.Width <= work.Right;
        var left = row.Left - menu.Width >= work.Left;
        var goesLeft = rtl ? left || !right : left && !right;
        return new Point(
            Math.Clamp(goesLeft ? row.Left - menu.Width : row.Right, work.Left, Math.Max(work.Left, work.Right - menu.Width)),
            Math.Clamp(row.Top, work.Top, Math.Max(work.Top, work.Bottom - menu.Height)));
    }

    protected override void OnClosing(ToolStripDropDownClosingEventArgs e)
    {
        if (e.CloseReason == ToolStripDropDownCloseReason.ItemClicked && keepOpen)
        {
            e.Cancel = true;
        }

        base.OnClosing(e);
    }

    public HeaderRow Header { get; } = new();

    /// <summary>The colours of the last open. Read by the rows as they paint.</summary>
    public Palette Palette { get; private set; } = Palette.Current;

    /// <summary>
    /// The one-pixel border plus the design's four-pixel inset. The base class resets Padding to this on every
    /// layout, which is why it is an override and not an assignment.
    /// </summary>
    protected override Padding DefaultPadding => new(Theme.Scale(Inset + 1, DeviceDpi));

    /// <summary>Picks up the current theme and sizes every row for the monitor. Called as the menu opens.</summary>
    public void Restyle()
    {
        Theme.RefreshTextScale();
        Palette = Palette.Current;
        if (rounded)
        {
            Theme.RoundCorners(Handle, Palette.Line);
        }

        // As wide as the longest label in this language needs, but never wider than the screen.
        var width = Theme.Scale(width96 - ((Inset + 1) * 2), DeviceDpi);
        var needed = Items.OfType<MenuRow>().Where(row => row.Available).Select(row => row.ContentWidth(DeviceDpi)).DefaultIfEmpty().Max();
        var room = Screen.FromPoint(Cursor.Position).WorkingArea.Width - Theme.Scale((Inset + 1) * 2, DeviceDpi);
        width = Math.Max(width, Math.Min(needed, room));
        rowWidth = width;
        foreach (ToolStripItem item in Items)
        {
            item.AutoSize = false;
            item.Margin = Padding.Empty;
            var rows = item switch
            {
                HeaderRow header => HeaderHeight + (header.ExtraLines(DeviceDpi, width) * StatusLineHeight),
                ToolStripSeparator => SeparatorHeight,
                _ => RowHeight,
            };

            // Windows' Text size grows the rows with the words in them; a rule between rows stays a hairline.
            item.Size = new Size(width, (int)Math.Round(Theme.Scale(rows, DeviceDpi) * (item is ToolStripSeparator ? 1.0 : Theme.TextScale)));
        }

        Padding = DefaultPadding;
        PerformLayout();
    }

    public override Size GetPreferredSize(Size proposedSize)
    {
        var height = Padding.Vertical;
        foreach (ToolStripItem item in Items)
        {
            if (item.Available)
            {
                height += item.Height + item.Margin.Vertical;
            }
        }

        return new Size(Math.Max(Theme.Scale(width96, DeviceDpi), rowWidth + Padding.Horizontal), height);
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        rounded = Theme.RoundCorners(Handle, Palette.Line);
    }

    protected override void OnOpened(EventArgs e)
    {
        base.OnOpened(e);
        Header.Animate(true);
        StartReveal();
    }

    /// <summary>
    /// The menu clips open from the edge nearest the tray icon, which is the edge the pointer is on the far side of. The rows
    /// are drawn at once underneath (UX-28); only the window around them grows. Nothing happens while animations are off.
    /// </summary>
    private void StartReveal()
    {
        revealMs = revealed ? Theme.Motion.Reveal : 0;
        if (revealMs == 0)
        {
            return;
        }

        fromBottom = Cursor.Position.Y > Top + (Height / 2);
        revealStart = Environment.TickCount64;
        StepReveal();
        reveal.Start();
    }

    private void StepReveal()
    {
        var progress = Progress.Of(Environment.TickCount64 - revealStart, revealMs);
        if (progress >= 1)
        {
            EndReveal();
            return;
        }

        if (RevealByClip)
        {
            var shown = Reveal.ClipHeight(progress, Height);
            Region = new Region(new Rectangle(0, fromBottom ? Height - shown : 0, Width, shown));
        }
        else
        {
            Opacity = progress;
        }
    }

    private void EndReveal()
    {
        reveal.Stop();
        Region = null;
        Opacity = 1;
    }

    protected override void OnClosed(ToolStripDropDownClosedEventArgs e)
    {
        // Nothing is on screen to animate, so the timer stops rather than ticking behind a closed menu.
        Header.Animate(false);
        EndReveal();
        base.OnClosed(e);
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            Header.Dispose();
            reveal.Dispose();
        }

        base.Dispose(disposing);
    }

    /// <summary>
    /// The card, its border and the separators. Separators are drawn from here rather than by themselves
    /// because the design runs them to the border, through the inset an item cannot paint outside of.
    /// </summary>
    private sealed class MenuRenderer : ToolStripRenderer
    {
        protected override void OnRenderToolStripBackground(ToolStripRenderEventArgs e)
        {
            if (e.ToolStrip is not TrayMenu menu)
            {
                return;
            }

            using var card = new SolidBrush(menu.Palette.Card);
            e.Graphics.FillRectangle(card, new Rectangle(Point.Empty, menu.Size));

            using var line = new Pen(menu.Palette.Hairline);
            foreach (ToolStripItem item in menu.Items)
            {
                if (item is ToolStripSeparator && item.Available)
                {
                    var y = item.Bounds.Top + (item.Height / 2);
                    e.Graphics.DrawLine(line, 0, y, menu.Width, y);
                }
            }
        }

        /// <summary>
        /// Square, and drawn on Windows 11 too: there the system's rounded border in the same colour lies over
        /// its straight runs, and the corners it cuts away were never visible.
        /// </summary>
        protected override void OnRenderToolStripBorder(ToolStripRenderEventArgs e)
        {
            if (e.ToolStrip is TrayMenu menu)
            {
                using var line = new Pen(menu.Palette.Hairline);
                e.Graphics.DrawRectangle(line, 0, 0, menu.Width - 1, menu.Height - 1);
            }
        }
    }
}

/// <summary>A separator that paints nothing itself: <see cref="TrayMenu"/> draws the line across the whole card.</summary>
internal sealed class MenuSeparator : ToolStripSeparator
{
    protected override void OnPaint(PaintEventArgs e)
    {
    }
}

/// <summary>
/// One row of the tray menu: a 16 px muted icon, the label, and on the right either a dim hint or a switch.
/// Still a ToolStripMenuItem, so it is a menu item to the keyboard and to a screen reader — the switch row
/// reports checked and unchecked through <see cref="ToolStripMenuItem.Checked"/> like any checkable item.
/// </summary>
internal sealed class MenuRow(string text, string glyph) : ToolStripMenuItem(text)
{
    /// <summary>How far a disabled row fades toward the card, as the design's 45% opacity does.</summary>
    private const float Disabled = 0.55f;

    /// <summary>The dim words at the right. Narrator reads them as the row's description.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public string? Hint
    {
        get;
        set
        {
            field = value;
            AccessibleDescription = value;
        }
    }

    /// <summary>Drawn in the danger colour: the one row that throws something away.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool Danger { get; init; }

    /// <summary>Drawn as a switch showing <see cref="ToolStripMenuItem.Checked"/> in place of a hint.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool Switch { get; init; }

    protected override void OnClick(EventArgs e)
    {
        (Owner as TrayMenu)?.KeepOpen(Switch);
        base.OnClick(e);
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        if (Owner is not TrayMenu menu)
        {
            base.OnPaint(e);
            return;
        }

        var palette = menu.Palette;
        var dpi = menu.DeviceDpi;
        var graphics = e.Graphics;
        graphics.SmoothingMode = SmoothingMode.AntiAlias;

        // Laid out left to right below; Theme.Flip mirrors each box for Arabic as it is drawn.
        var row = new Rectangle(0, 0, Width, Height);

        // Selected is both the hover and the keyboard's position, so the one highlight serves as the focus cue.
        if (Selected && Enabled)
        {
            using var faint = new SolidBrush(palette.Faint);
            using var highlight = Theme.Rounded(new RectangleF(0, 0, Width, Height), Theme.Scale(6f, dpi));
            graphics.FillPath(faint, highlight);

            // The fill alone is about 1.1:1 against the card, too faint to be the keyboard's position. A bar in the
            // accent says which row Enter will act on.
            using var bar = new SolidBrush(palette.Accent);
            using var mark = Theme.Rounded(
                Theme.Flip(new RectangleF(Theme.Scale(1f, dpi), Height * 0.25f, Theme.Scale(3f, dpi), Height * 0.5f), row), Theme.Scale(1.5f, dpi));
            graphics.FillPath(bar, mark);

            if (palette.HighContrast)
            {
                using var outline = new Pen(palette.Line, Theme.Scale(2f, dpi));
                graphics.DrawRectangle(outline, 1, 1, Width - 3, Height - 3);
            }
        }

        var ink = Danger ? palette.Danger : palette.Ink;
        var muted = Danger ? palette.Danger : Selected ? palette.Ink : palette.Dim;
        if (!Enabled)
        {
            ink = Theme.Mix(ink, palette.Card, Disabled);
            muted = Theme.Mix(muted, palette.Card, Disabled);
        }

        var pad = Theme.Scale(8, dpi);
        var icon = Theme.Scale(16, dpi);
        if (glyph.Length > 0)
        {
            Icons.Draw(graphics, glyph, Theme.Flip(new RectangleF(pad, (Height - icon) / 2f, icon, icon), row), muted);
        }

        var left = pad + icon + Theme.Scale(10, dpi);
        var right = Width - pad;
        if (Switch)
        {
            right -= DrawSwitch(graphics, palette, dpi, right, row) + pad;
        }
        else if (HasDropDownItems)
        {
            // Points the way the submenu opens: toward the trailing edge.
            Icons.Draw(graphics, Theme.IsRtl ? Icons.ChevronLeft : Icons.ChevronRight, Theme.Flip(new RectangleF(right - icon, (Height - icon) / 2f, icon, icon), row), muted);
            right -= icon + pad;
        }

        // Beside a switch too: a switch that cannot be flipped has to say why.
        if (!HasDropDownItems && !string.IsNullOrEmpty(Hint))
        {
            var hintFont = Theme.Font(Theme.Scale(13f, dpi), Weight.Regular);
            var hintWidth = TextRenderer.MeasureText(graphics, Hint, hintFont, Size.Empty, TextFormatFlags.NoPadding).Width;
            TextRenderer.DrawText(
                graphics, Hint, hintFont, Theme.Flip(new Rectangle(right - hintWidth, 0, hintWidth, Height), row), muted, Line | Theme.End);
            right -= hintWidth + pad;
        }

        // Drawn with the prefix, so the access key is underlined as in any Windows menu.
        TextRenderer.DrawText(
            graphics,
            Text,
            Theme.Font(Theme.Scale(14f, dpi), Weight.Regular),
            Theme.Flip(new Rectangle(left, 0, right - left, Height), row),
            ink,
            (Line & ~TextFormatFlags.NoPrefix) | Theme.Start);
    }

    /// <summary>How wide this row has to be for none of its words to be cut.</summary>
    internal int ContentWidth(int dpi)
    {
        var pad = Theme.Scale(8, dpi);
        var icon = Theme.Scale(16, dpi);
        var label = TextRenderer.MeasureText(Text, Theme.Font(Theme.Scale(14f, dpi), Weight.Regular), Size.Empty, TextFormatFlags.NoPadding).Width;
        var width = pad + icon + Theme.Scale(10, dpi) + label + pad;
        if (Switch)
        {
            width += (int)Math.Ceiling(Theme.Scale(32f, dpi)) + pad;
        }

        if (HasDropDownItems)
        {
            width += icon + pad;
        }
        else if (!string.IsNullOrEmpty(Hint))
        {
            width += TextRenderer.MeasureText(Hint, Theme.Font(Theme.Scale(13f, dpi), Weight.Regular), Size.Empty, TextFormatFlags.NoPadding).Width + pad;
        }

        return width;
    }

    /// <summary>Narrator reads the label without its access-key marker.</summary>
    public override string? Text
    {
        get => base.Text;
        set
        {
            base.Text = value;
            AccessibleName = Mnemonic.Plain(value);
        }
    }

    private const TextFormatFlags Line =
        TextFormatFlags.VerticalCenter | TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix | TextFormatFlags.NoPadding;

    /// <summary>The design's 32 by 18 switch, ending at <paramref name="right"/> (before mirroring). Returns its width.</summary>
    private int DrawSwitch(Graphics graphics, Palette palette, int dpi, int right, Rectangle row)
    {
        var width = Theme.Scale(32f, dpi);
        var height = Theme.Scale(18f, dpi);
        var track = Theme.Flip(new RectangleF(right - width, (Height - height) / 2f, width, height), row);
        var color = Checked ? palette.Accent : palette.Off;
        using (var fill = new SolidBrush(Enabled ? color : Theme.Mix(color, palette.Card, Disabled)))
        using (var shape = Theme.Rounded(track, height / 2))
        {
            graphics.FillPath(fill, shape);
        }

        var knob = Theme.Scale(16f, dpi);
        var inset = Theme.Scale(1f, dpi);
        // On is the trailing end: the right, or the left once the switch is mirrored.
        var x = Checked != Theme.IsRtl ? track.Right - inset - knob : track.Left + inset;
        using (var shadow = new SolidBrush(Color.FromArgb(64, 0, 0, 0)))
        {
            graphics.FillEllipse(shadow, x, track.Top + inset + inset, knob, knob);
        }

        using (var thumb = new SolidBrush(palette.HighContrast ? palette.Card : Color.White))
        {
            graphics.FillEllipse(thumb, x, track.Top + inset, knob, knob);
        }

        return (int)Math.Ceiling(width);
    }
}

/// <summary>
/// The header: the Edgepad logo, a headline with a Trusted or Waiting badge, and the status line under it. While
/// the laptop waits for a phone, rings ripple out from the logo — the design's one decorative animation, run
/// only while the menu is open and only when Windows' animations are on.
/// </summary>
internal sealed class HeaderRow : ToolStripMenuItem
{
    /// <summary>One ring's journey outward, and the gap between rings, as the design's CSS keyframes have them.</summary>
    private const double RipplePeriodMs = 2400;
    private const double RippleStaggerMs = 800;
    private const int Rings = 3;

    private readonly System.Windows.Forms.Timer ripple = new() { Interval = 33 };
    private long startedAt;

    public HeaderRow()
    {
        // Not a command, so the keyboard passes over it; a screen reader still reads its name and description.
        Enabled = false;
        ripple.Tick += (_, _) =>
        {
            // Two periods say it is waiting; after that the menu holds still.
            if (Environment.TickCount64 - startedAt >= 2 * RipplePeriodMs)
            {
                ripple.Stop();
            }

            Invalidate();
        };
        SetStatus(LaptopStatus.Starting);
    }

    public TrayStatus Status { get; private set; } = TrayStatus.Describe(LaptopStatus.Starting);

    /// <summary>Takes a status line from the Bluetooth side, already marshalled onto the UI thread.</summary>
    public void SetStatus(LaptopStatus status)
    {
        Status = TrayStatus.Describe(status);
        Text = Status.Headline;
        AccessibleDescription = Status.Badge.Length > 0 ? $"{Status.Badge}. {Status.Line}" : Status.Line;
        if (!Status.Waiting)
        {
            ripple.Stop();
        }
        else if (Owner is { Visible: true })
        {
            Animate(true);
        }

        // A longer line while the menu is open (a phone connecting, a refusal) needs its extra rows now, not at the next open.
        if (Owner is TrayMenu { Visible: true } open)
        {
            open.Restyle();
        }

        Invalidate();
    }

    /// <summary>Starts the ripple when it should run — waiting, animations on — and stops it otherwise.</summary>
    public void Animate(bool open)
    {
        if (open && Status.Waiting && Theme.AnimationsEnabled)
        {
            if (!ripple.Enabled)
            {
                startedAt = Environment.TickCount64;
                ripple.Start();
            }
        }
        else
        {
            ripple.Stop();
        }
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        if (Owner is not TrayMenu menu)
        {
            base.OnPaint(e);
            return;
        }

        var palette = menu.Palette;
        var dpi = menu.DeviceDpi;
        var graphics = e.Graphics;
        graphics.SmoothingMode = SmoothingMode.AntiAlias;

        var size = Theme.Scale(40f, dpi);
        var row = new Rectangle(0, 0, Width, Height);
        var tile = Theme.Flip(new RectangleF(Theme.Scale(8f, dpi), Theme.Scale(10f, dpi), size, size), row);
        if (ripple.Enabled)
        {
            DrawRipple(graphics, palette, dpi, tile);
        }

        var waiting = !Status.Connected;

        // The Edgepad logo stands in the tile, finished (no pop), so the menu says whose it is before it says anything else.
        var placed = graphics.Save();
        graphics.TranslateTransform(tile.X, tile.Y);
        LogoMark.Draw(graphics, palette, size, LogoMotion.TotalMs);
        graphics.Restore(placed);

        // Worked out left to right from the tile's unmirrored place, and flipped where each piece is drawn.
        var left = (int)(Theme.Scale(8f, dpi) + size + Theme.Scale(12f, dpi));
        var right = Width - Theme.Scale(8, dpi);
        var headlineFont = Theme.Font(Theme.Scale(15f, dpi), Weight.Bold);
        var statusFont = Theme.Font(Theme.Scale(13f, dpi), Weight.Regular);
        var gap = Theme.Scale(3, dpi);
        var top = (int)(tile.Top + ((size - headlineFont.Height - gap - statusFont.Height) / 2));

        var flags = TextFormatFlags.SingleLine | TextFormatFlags.NoPrefix | TextFormatFlags.NoPadding;
        var headline = TextRenderer.MeasureText(graphics, Status.Headline, headlineFont, Size.Empty, flags);
        TextRenderer.DrawText(
            graphics, Status.Headline, headlineFont, Theme.Flip(new Rectangle(left, top, headline.Width, headline.Height), row), palette.Ink, flags | Theme.Start);

        // The badge, only for a problem: 20 px tall, 7 px either side of its word, 8 px after the headline.
        if (Status.Badge.Length > 0)
        {
            DrawBadge(graphics, palette, dpi, row, left + headline.Width, top, headline.Height, waiting, flags);
        }

        // Wrapped, not cut: a refusal or a long phone name is the thing the owner opened the menu to read.
        TextRenderer.DrawText(
            graphics,
            Status.Line,
            statusFont,
            Theme.Flip(new Rectangle(left, top + headlineFont.Height + gap, right - left, Height - (top + headlineFont.Height + gap)), row),
            palette.Dim,
            TextFormatFlags.WordBreak | TextFormatFlags.NoPrefix | TextFormatFlags.NoPadding | TextFormatFlags.EndEllipsis | Theme.Start);
    }

    private void DrawBadge(Graphics graphics, Palette palette, int dpi, Rectangle row, int headlineEnd, int top, int headlineHeight, bool waiting, TextFormatFlags flags)
    {
        var badgeFont = Theme.Font(Theme.Scale(12f, dpi), Weight.Bold);
        var word = TextRenderer.MeasureText(graphics, Status.Badge, badgeFont, Size.Empty, flags);
        var badgeHeight = Theme.Scale(20f, dpi);
        var badge = Theme.Flip(
            new RectangleF(
                headlineEnd + Theme.Scale(8f, dpi),
                top + ((headlineHeight - badgeHeight) / 2),
                word.Width + Theme.Scale(14f, dpi),
                badgeHeight),
            row);
        using (var fill = new SolidBrush(waiting ? palette.Faint : palette.AccentSoft))
        using (var shape = Theme.Rounded(badge, Theme.Scale(6f, dpi)))
        {
            graphics.FillPath(fill, shape);
        }

        TextRenderer.DrawText(
            graphics,
            Status.Badge,
            badgeFont,
            Rectangle.Round(badge),
            Status.Problem ? palette.Danger : waiting ? palette.Dim : palette.Accent,
            flags | TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | Theme.Reading);
    }

    /// <summary>How many lines past the first the status text needs in a row <paramref name="rowWidth"/> wide.</summary>
    public int ExtraLines(int dpi, int rowWidth)
    {
        var font = Theme.Font(Theme.Scale(13f, dpi), Weight.Regular);
        var available = rowWidth - Theme.Scale(8 + 40 + 12 + 8, dpi);
        var height = TextRenderer.MeasureText(
            Status.Line, font, new Size(available, 0), TextFormatFlags.WordBreak | TextFormatFlags.NoPrefix | TextFormatFlags.NoPadding).Height;
        return Math.Clamp((height / Math.Max(1, font.Height)) - 1, 0, 2);
    }

    /// <summary>
    /// Three rings, each growing from 0.6 to 1.9 times a 44 px circle and fading as it goes, a third of a period
    /// apart. The rings are clipped to this row where the design lets them spill over the menu's edge; by the
    /// time one reaches the edge it is nearly transparent, so little of it is lost.
    /// </summary>
    // ponytail: a cubic ease-out stands in for the design's cubic-bezier(.2,.6,.3,1); they differ by a few pixels.
    private void DrawRipple(Graphics graphics, Palette palette, int dpi, RectangleF tile)
    {
        var elapsed = Environment.TickCount64 - startedAt;
        var centre = new PointF(tile.X + (tile.Width / 2), tile.Y + (tile.Height / 2));
        using var pen = new Pen(palette.Accent, Theme.Scale(1.5f, dpi));
        for (var ring = 0; ring < Rings; ring++)
        {
            var since = elapsed - (ring * RippleStaggerMs);
            if (since < 0)
            {
                continue;
            }

            var t = since % RipplePeriodMs / RipplePeriodMs;
            var eased = 1 - Math.Pow(1 - t, 3);
            var radius = Theme.Scale(22f, dpi) * (float)(0.6 + (1.3 * eased));
            pen.Color = Color.FromArgb((int)(255 * 0.55 * (1 - eased)), palette.Accent);
            graphics.DrawEllipse(pen, centre.X - radius, centre.Y - radius, radius * 2, radius * 2);
        }
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            ripple.Dispose();
        }

        base.Dispose(disposing);
    }
}

/// <summary>
/// What the header says for a status line from the Bluetooth side. The headline says whether a phone is connected, so the
/// badge is only for what it cannot say: a problem. Empty otherwise, and then nothing is drawn.
/// </summary>
internal sealed record TrayStatus(string Headline, string Badge, string Line, bool Waiting, bool Problem = false)
{
    /// <summary>A live phone: neither waiting for one nor stuck.</summary>
    public bool Connected => !Waiting && !Problem;

    public static TrayStatus Describe(LaptopStatus status)
    {
        if (status.IsConnected)
        {
            return new TrayStatus(Strings.Phone_Connected, string.Empty, status.PhoneLine, Waiting: false);
        }

        return status.IsProblem
            ? new TrayStatus(Strings.Phone_NoneConnected, Strings.Badge_Problem, status.Text, Waiting: false, Problem: true)
            : new TrayStatus(Strings.Phone_NoneConnected, string.Empty, status.Text, Waiting: true);
    }

    /// <summary>
    /// The tray icon's tooltip, cut at a word and ended with an ellipsis when the shell's limit would otherwise cut it
    /// mid-word.
    /// </summary>
    public static string Tooltip(string status, int max)
    {
        var text = $"Edgepad: {status}";
        if (text.Length <= max)
        {
            return text;
        }

        var cut = text.LastIndexOf(' ', max - 2);
        return (cut > "Edgepad:".Length ? text[..cut] : text[..(max - 1)]).TrimEnd(',', ':', ';', '.') + "…";
    }
}
