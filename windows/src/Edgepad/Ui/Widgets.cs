using System.ComponentModel;
using System.Drawing.Drawing2D;

namespace Edgepad.Ui;

/// <summary>The design's three kinds of button.</summary>
internal enum ButtonKind
{
    /// <summary>Bordered, on the card: Cancel, Browse, Add macro.</summary>
    Outline,

    /// <summary>Filled in the accent: Save, and the empty state's Add macro.</summary>
    Primary,

    /// <summary>No border or fill until hovered: Remove, and the icon field's secondary action.</summary>
    Ghost,
}

/// <summary>
/// A shadcn-style button: 36 px tall, 8 px corners, bold 14 px text with an optional 16 px icon before it.
/// Still a Button, so Enter and Space press it, it can be the dialog's accept or cancel button, and a screen
/// reader meets a button; only its painting is replaced.
/// </summary>
internal sealed class FlatButton : Button
{
    private readonly Palette palette;
    private readonly ButtonKind kind;
    private readonly string? glyph;

    // The left mouse button, or Space or Enter, is held on the button.
    private bool mouseDown;
    private bool keyDown;

    public FlatButton(string text, ButtonKind kind, Palette palette, string? glyph = null)
    {
        this.palette = palette;
        this.kind = kind;
        this.glyph = glyph;
        Text = text;

        // Narrator reads the label without its access-key marker; a caller may still set a fuller name.
        AccessibleName = Mnemonic.Plain(text);
        BackColor = palette.Card;
        SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer, true);
    }

    /// <summary>Drawn in the danger colour, for the one button that throws a macro away.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool Danger { get; init; }

    /// <summary>The width that fits the text and icon with the design's padding, at <paramref name="dpi"/>.</summary>
    public int FitWidth(int dpi)
    {
        var text = TextRenderer.MeasureText(Text, Theme.Font(Theme.Scale(14f, dpi), Weight.Bold), Size.Empty, TextFormatFlags.NoPadding).Width;
        var icon = glyph is null ? 0 : Theme.Scale(16 + 6, dpi);
        return text + icon + Theme.Scale(kind == ButtonKind.Primary ? 36 : 24, dpi);
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        var dpi = DeviceDpi;
        var graphics = e.Graphics;
        graphics.Clear(palette.Card);
        graphics.SmoothingMode = SmoothingMode.AntiAlias;

        var hovered = Enabled && ClientRectangle.Contains(PointToClient(Cursor.Position));
        var radius = Theme.Scale(8f, dpi);
        var shape = new RectangleF(0.5f, 0.5f, Width - 1, Height - 1);

        var ink = kind == ButtonKind.Primary ? palette.OnAccent : Danger ? palette.Danger : palette.Ink;
        // Held by the mouse while it is still over the button, or by Space or Enter: one treatment for every kind, a
        // step further along the hover's way, toward the ink.
        var pressed = Enabled && (keyDown || (mouseDown && hovered));
        Color? fill = kind switch
        {
            ButtonKind.Primary when !Enabled => palette.Faint,
            ButtonKind.Primary when pressed => Theme.Mix(palette.Accent, palette.Ink, 0.2f),
            ButtonKind.Primary => hovered ? Theme.Mix(palette.Accent, palette.Card, 0.12f) : palette.Accent,
            _ when pressed => Theme.Mix(palette.Faint, palette.Ink, 0.12f),
            _ when hovered => palette.Faint,
            _ => null,
        };

        using (var path = Theme.Rounded(shape, radius))
        {
            if (fill is { } colour)
            {
                using var brush = new SolidBrush(colour);
                graphics.FillPath(brush, path);
            }

            if (kind == ButtonKind.Outline)
            {
                using var line = new Pen(palette.Off, palette.HighContrast ? Theme.Scale(2f, dpi) : 1f);
                graphics.DrawPath(line, path);
            }

            // The keyboard's position, only when the keyboard is what moved it: a mouse click needs no ring.
            if (Focused && ShowFocusCues)
            {
                using var ring = new Pen(kind == ButtonKind.Primary ? palette.Ink : palette.Accent, Theme.Scale(2f, dpi));
                using var inner = Theme.Rounded(RectangleF.Inflate(shape, -1, -1), Theme.Inner(radius, 1f));
                graphics.DrawPath(ring, inner);
            }
        }

        if (!Enabled)
        {
            // A disabled filled button is a muted tile with dim words, not a faded accent that still looks pressable.
            ink = kind == ButtonKind.Primary ? palette.Dim : Theme.Mix(ink, fill ?? palette.Card, 0.55f);
        }

        var font = Theme.Font(Theme.Scale(14f, dpi), Weight.Bold);
        // With the prefix, so the access key is underlined.
        const TextFormatFlags flags = TextFormatFlags.NoPadding | TextFormatFlags.SingleLine;
        var text = TextRenderer.MeasureText(graphics, Text, font, Size.Empty, flags);
        var icon = glyph is null ? 0 : Theme.Scale(16, dpi);
        var gap = glyph is null ? 0 : Theme.Scale(6, dpi);
        var x = (Width - icon - gap - text.Width) / 2;
        if (glyph is not null)
        {
            Icons.Draw(graphics, glyph, Theme.Flip(new RectangleF(x, (Height - icon) / 2f, icon, icon), ClientRectangle), ink);
        }

        // The icon comes first in reading order, so in Arabic it is on the right of its words.
        TextRenderer.DrawText(
            graphics, Text, font, Theme.Flip(new Rectangle(new Point(x + icon + gap, (Height - text.Height) / 2), text), ClientRectangle), ink, flags | Theme.Start);
    }

    protected override void OnMouseEnter(EventArgs e)
    {
        base.OnMouseEnter(e);
        Invalidate();
    }

    protected override void OnMouseLeave(EventArgs e)
    {
        base.OnMouseLeave(e);
        Invalidate();
    }

    protected override void OnMouseDown(MouseEventArgs mevent)
    {
        base.OnMouseDown(mevent);
        Hold(mouseDown: mevent.Button == MouseButtons.Left);
    }

    protected override void OnMouseUp(MouseEventArgs mevent)
    {
        base.OnMouseUp(mevent);
        Hold(mouseDown: false);
    }

    protected override void OnMouseCaptureChanged(EventArgs e)
    {
        base.OnMouseCaptureChanged(e);
        Hold(mouseDown: false);
    }

    protected override void OnKeyDown(KeyEventArgs kevent)
    {
        base.OnKeyDown(kevent);
        Hold(keyDown: kevent.KeyCode is Keys.Space or Keys.Enter);
    }

    protected override void OnKeyUp(KeyEventArgs kevent)
    {
        base.OnKeyUp(kevent);
        Hold(keyDown: false);
    }

    protected override void OnLostFocus(EventArgs e)
    {
        base.OnLostFocus(e);
        Hold(keyDown: false);
    }

    private void Hold(bool? mouseDown = null, bool? keyDown = null)
    {
        this.mouseDown = mouseDown ?? this.mouseDown;
        this.keyDown = keyDown ?? this.keyDown;
        Invalidate();
    }
}

/// <summary>
/// The design's bordered box round a native control: a rounded hairline, and a soft accent ring outside it while
/// the control has focus. The control inside is a borderless TextBox or ListBox, so typing, selection, the
/// caret, the clipboard and the accessibility tree are all still Windows' own.
///
/// The ring is drawn in a margin the frame keeps round the border, so a frame is <see cref="Ring"/> larger on
/// every side than the box the design draws; <see cref="Place"/> takes the design's box and allows for it.
/// </summary>
internal sealed class Framed : Panel
{
    private readonly Palette palette;
    private readonly int radius;
    private readonly int inset;

    public Framed(Control inner, Palette palette, int radius, int inset)
    {
        this.palette = palette;
        this.radius = radius;
        this.inset = inset;
        Inner = inner;
        BackColor = palette.Card;
        inner.BackColor = palette.Card;
        inner.ForeColor = palette.Ink;
        SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);

        inner.GotFocus += (_, _) => Invalidate();
        inner.LostFocus += (_, _) => Invalidate();
        Controls.Add(inner);
    }

    public Control Inner { get; }

    /// <summary>The focus ring's width, and so the margin kept round the border for it.</summary>
    private int Ring => Theme.Scale(3, DeviceDpi);

    /// <summary>Puts the design's box at <paramref name="box"/>, with the inner control inset inside the border.</summary>
    public void Place(Rectangle box, int dpi)
    {
        var ring = Theme.Scale(3, dpi);
        Bounds = Rectangle.Inflate(box, ring, ring);

        var pad = Theme.Scale(inset, dpi);
        if (Inner is TextBox text)
        {
            // A single-line TextBox is as tall as its font says, whatever it is told, so it is centred instead.
            text.Font = Theme.Font(Theme.Scale(14f, dpi), Weight.Regular);
            Inner.SetBounds(ring + pad, ring + ((box.Height - text.PreferredHeight) / 2), box.Width - (pad * 2), text.PreferredHeight);
        }
        else
        {
            var edge = ring + pad;
            Inner.SetBounds(edge, edge, box.Width - (pad * 2), box.Height - (pad * 2));
        }
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        var graphics = e.Graphics;
        graphics.Clear(palette.Card);
        graphics.SmoothingMode = SmoothingMode.AntiAlias;

        var ring = Ring;
        var focused = Inner.ContainsFocus;
        var border = new RectangleF(ring + 0.5f, ring + 0.5f, Width - (ring * 2) - 1, Height - (ring * 2) - 1);
        var corner = Theme.Scale((float)radius, DeviceDpi);
        if (focused)
        {
            using var glow = new SolidBrush(Color.FromArgb(palette.IsDark ? 64 : 46, palette.Accent));
            using var outer = Theme.Rounded(RectangleF.Inflate(border, ring, ring), corner + ring);
            graphics.FillPath(glow, outer);
        }

        using var shape = Theme.Rounded(border, corner);
        using (var card = new SolidBrush(palette.Card))
        {
            graphics.FillPath(card, shape);
        }

        // Off, not Line: the hairline is 1.2:1 against the card, and an empty field must show its edge (3:1).
        using var line = new Pen(focused ? palette.Accent : palette.Off, palette.HighContrast ? Theme.Scale(2f, DeviceDpi) : 1f);
        graphics.DrawPath(line, shape);
    }

    /// <summary>A click on the padding round the box still means the box.</summary>
    protected override void OnMouseDown(MouseEventArgs e)
    {
        base.OnMouseDown(e);
        Inner.Focus();
    }
}

/// <summary>
/// A drop-down drawn like the app's other fields: the value in the app's font and ink, a chevron on the trailing side, and
/// its list a <see cref="TrayMenu"/> opened under it with the current item ticked. It sits inside a <see cref="Framed"/>,
/// which draws the edge and the focus ring. Up, Down, Home and End change the value without opening; Alt+Down, F4, Space
/// and Enter open the list; Esc closes it, as in any menu.
/// </summary>
internal sealed class Dropdown : Control
{
    private readonly Palette palette;
    private TrayMenu? menu;
    private int selected = -1;

    public Dropdown(Palette palette)
    {
        this.palette = palette;
        SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
        TabStop = true;
        AccessibleRole = AccessibleRole.ComboBox;
    }

    public event EventHandler? SelectedIndexChanged;

    /// <summary>What the list offers. Change it, then set <see cref="SelectedIndex"/>.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public List<string> Items { get; } = [];

    /// <summary>The chosen item, or -1 for none. Out of range is none.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public int SelectedIndex
    {
        get => selected;
        set
        {
            var next = value >= 0 && value < Items.Count ? value : -1;
            var changed = next != selected;
            selected = next;
            Invalidate();
            if (changed)
            {
                AccessibilityNotifyClients(AccessibleEvents.ValueChange, -1);
                SelectedIndexChanged?.Invoke(this, EventArgs.Empty);
            }
        }
    }

    private string Current => selected >= 0 ? Items[selected] : string.Empty;

    private bool IsOpen => menu is { Visible: true };

    protected override void OnPaint(PaintEventArgs e)
    {
        var dpi = DeviceDpi;
        var graphics = e.Graphics;
        graphics.Clear(palette.Card);
        graphics.SmoothingMode = SmoothingMode.AntiAlias;

        var ink = Enabled ? palette.Ink : Theme.Mix(palette.Ink, palette.Card, 0.55f);
        var dim = Enabled ? palette.Dim : Theme.Mix(palette.Dim, palette.Card, 0.55f);
        var pad = Theme.Scale(8, dpi);
        var icon = Theme.Scale(16, dpi);
        var row = ClientRectangle;

        Icons.Draw(graphics, Icons.ChevronDown, Theme.Flip(new RectangleF(Width - pad - icon, (Height - icon) / 2f, icon, icon), row), dim);

        var textRight = Width - (pad * 2) - icon;
        TextRenderer.DrawText(
            graphics,
            Current,
            Font,
            Theme.Flip(new Rectangle(pad, 0, textRight - pad, Height), row),
            ink,
            TextFormatFlags.VerticalCenter | TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix | TextFormatFlags.NoPadding | Theme.Start);
    }

    protected override void OnEnabledChanged(EventArgs e)
    {
        base.OnEnabledChanged(e);
        Invalidate();
    }

    /// <summary>The arrow keys and Enter belong to the drop-down, not to the dialog's focus walk and its default button.</summary>
    protected override bool IsInputKey(Keys keyData) =>
        (keyData & Keys.KeyCode) is Keys.Up or Keys.Down or Keys.Home or Keys.End or Keys.Enter || base.IsInputKey(keyData);

    /// <summary>Alt+Down is the window's "move the macro down"; on a drop-down it opens the list, so it is taken before the window sees it.</summary>
    protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
    {
        if (keyData == (Keys.Alt | Keys.Down))
        {
            Open();
            return true;
        }

        return base.ProcessCmdKey(ref msg, keyData);
    }

    protected override void OnKeyDown(KeyEventArgs e)
    {
        base.OnKeyDown(e);
        if (e.Alt || e.Control)
        {
            return;
        }

        switch (e.KeyCode)
        {
            case Keys.Up:
                StepTo(selected - 1);
                break;
            case Keys.Down:
                StepTo(selected + 1);
                break;
            case Keys.Home:
                StepTo(0);
                break;
            case Keys.End:
                StepTo(Items.Count - 1);
                break;
            case Keys.F4 or Keys.Space or Keys.Enter:
                Open();
                break;
            default:
                return;
        }

        e.Handled = true;
        e.SuppressKeyPress = true;
    }

    protected override void OnMouseDown(MouseEventArgs e)
    {
        base.OnMouseDown(e);
        if (e.Button == MouseButtons.Left)
        {
            Focus();
            Open();
        }
    }

    protected override void OnGotFocus(EventArgs e)
    {
        base.OnGotFocus(e);
        Invalidate();
    }

    protected override void OnLostFocus(EventArgs e)
    {
        base.OnLostFocus(e);
        Invalidate();
    }

    private void StepTo(int index)
    {
        if (Items.Count > 0)
        {
            SelectedIndex = Math.Clamp(index, 0, Items.Count - 1);
        }
    }

    private void Open()
    {
        if (IsOpen || Items.Count == 0)
        {
            return;
        }

        var list = new TrayMenu(withHeader: false, width: Width * 96 / DeviceDpi);
        for (var index = 0; index < Items.Count; index++)
        {
            var item = index;
            var row = new MenuRow(Items[item].Replace("&", "&&", StringComparison.Ordinal), item == selected ? Icons.Check : string.Empty);
            row.Click += (_, _) => SelectedIndex = item;
            list.Items.Add(row);
        }

        // The current item is where the keyboard starts, so Down and Up move from the value on show.
        list.Opened += (_, _) =>
        {
            if (selected >= 0 && selected < list.Items.Count)
            {
                list.Items[selected].Select();
            }
        };

        // Disposed after the click that closed it has finished with it.
        list.Closed += (_, _) => BeginInvoke(list.Dispose);
        menu = list;
        list.Restyle();
        list.Show(PointToScreen(new Point(0, Height)));
        AccessibilityNotifyClients(AccessibleEvents.StateChange, -1);
    }

    protected override AccessibleObject CreateAccessibilityInstance() => new Accessible(this);

    /// <summary>Narrator reads the chosen item as the combo box's value, and whether the list is open.</summary>
    private sealed class Accessible(Dropdown dropdown) : ControlAccessibleObject(dropdown)
    {
        public override string? Value => dropdown.Current;

        public override AccessibleStates State => base.State | (dropdown.IsOpen ? AccessibleStates.Expanded : AccessibleStates.Collapsed);
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            menu?.Dispose();
        }

        base.Dispose(disposing);
    }
}

/// <summary>A faint rounded tile holding a picture: the icon field's preview.</summary>
internal sealed class Tile : Control
{
    // The picture's share of the tile: 24 of 36.
    private const float PictureShare = 24f / 36f;

    private readonly Palette palette;

    public Tile(Palette palette)
    {
        this.palette = palette;
        SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
        SetStyle(ControlStyles.Selectable, false);
        TabStop = false;
    }

    /// <summary>A picture to show. Not owned: the caller disposes it.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public Image? Picture
    {
        get;
        set
        {
            field = value;
            Invalidate();
        }
    }


    protected override void OnPaint(PaintEventArgs e)
    {
        var graphics = e.Graphics;
        graphics.Clear(palette.Card);
        graphics.SmoothingMode = SmoothingMode.AntiAlias;
        graphics.InterpolationMode = InterpolationMode.HighQualityBicubic;

        using (var faint = new SolidBrush(palette.Faint))
        using (var shape = Theme.Rounded(new RectangleF(0, 0, Width, Height), Theme.Scale(Width > Theme.Scale(40, DeviceDpi) ? 10f : 8f, DeviceDpi)))
        {
            graphics.FillPath(faint, shape);
        }

        if (Picture is not null)
        {
            var size = Width * PictureShare;
            graphics.DrawImage(Picture, new RectangleF((Width - size) / 2, (Height - size) / 2, size, size));
        }
    }
}
