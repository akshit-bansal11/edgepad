using System.ComponentModel;
using System.Drawing.Drawing2D;

namespace Edgepad.Ui;

/// <summary>
/// One button of the <see cref="PhoneBar"/>. It takes no key of its own: the window passes Space and Enter on only while
/// the keyboard was put here (<see cref="Reached"/>), so typing meant for the phone never presses it. One that cannot be
/// used now is drawn faint and does nothing, but stays enabled, so that its tooltip can say why.
/// </summary>
internal sealed class BarButton : Control
{
    private readonly Palette palette;
    private string icon;
    private bool on;
    private bool off;
    private bool reached;
    private bool hovered;

    public BarButton(Palette palette, BarItem item, string icon, bool toggles = false)
    {
        this.palette = palette;
        this.icon = icon;
        Item = item;
        AccessibleRole = toggles ? AccessibleRole.CheckButton : AccessibleRole.PushButton;
        BackColor = palette.Card;
        SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
        SetStyle(ControlStyles.StandardClick, true);
        SetStyle(ControlStyles.StandardDoubleClick, false);
        SetStyle(ControlStyles.Selectable, true);
        TabStop = false;
    }

    /// <summary>A click, Space or Enter on a button that can be used.</summary>
    public event Action<BarButton>? Pressed;

    /// <summary>The wheel turned over the button; positive is up.</summary>
    public event Action<int>? Wheeled;

    public BarItem Item { get; }

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public string Icon
    {
        get => icon;
        set
        {
            if (icon != value)
            {
                icon = value;
                Invalidate();
            }
        }
    }

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool On
    {
        get => on;
        set
        {
            if (on != value)
            {
                on = value;
                Invalidate();
                AccessibilityNotifyClients(AccessibleEvents.StateChange, -1);
            }
        }
    }

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool Off
    {
        get => off;
        set
        {
            if (off != value)
            {
                off = value;
                Invalidate();
                AccessibilityNotifyClients(AccessibleEvents.StateChange, -1);
            }
        }
    }

    /// <summary>The keyboard was put on the button, not merely left there by Windows.</summary>
    public bool Reached => reached && Focused;

    public void Press()
    {
        if (!off)
        {
            Pressed?.Invoke(this);
        }
    }

    public void Reach(bool there)
    {
        reached = there;
        if (there)
        {
            Focus();
        }

        Invalidate();
    }

    protected override AccessibleObject CreateAccessibilityInstance() => new Accessible(this);

    protected override void OnMouseClick(MouseEventArgs e)
    {
        base.OnMouseClick(e);
        if (e.Button == MouseButtons.Left)
        {
            Press();
        }
    }

    protected override void OnMouseWheel(MouseEventArgs e)
    {
        base.OnMouseWheel(e);

        // Taken here: the window's own wheel is for the phone's picture.
        if (e is HandledMouseEventArgs taken)
        {
            taken.Handled = true;
        }

        Wheeled?.Invoke(e.Delta);
    }

    protected override void OnMouseEnter(EventArgs e)
    {
        base.OnMouseEnter(e);
        hovered = true;
        Invalidate();
    }

    protected override void OnMouseLeave(EventArgs e)
    {
        base.OnMouseLeave(e);
        hovered = false;
        Invalidate();
    }

    protected override void OnLostFocus(EventArgs e)
    {
        base.OnLostFocus(e);
        reached = false;
        Invalidate();
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        var dpi = DeviceDpi;
        var graphics = e.Graphics;
        graphics.Clear(palette.Card);
        graphics.SmoothingMode = SmoothingMode.AntiAlias;

        var side = Math.Min(Theme.Scale(32, dpi), Width);
        var shape = new RectangleF((Width - side) / 2f, (Height - side) / 2f, side, side);
        var radius = Theme.Scale(8f, dpi);
        var hover = hovered && !off;
        using (var path = Theme.Rounded(shape, radius))
        {
            Color? fill = on
                ? hover ? Theme.Mix(palette.Accent, palette.Card, 0.12f) : palette.Accent
                : hover ? palette.Faint : null;
            if (fill is { } colour)
            {
                using var brush = new SolidBrush(colour);
                graphics.FillPath(brush, path);
            }

            // A contrast theme's colours may not tell hover or state apart by their fill alone.
            if (palette.HighContrast && (on || hover))
            {
                using var line = new Pen(palette.Ink, Theme.Scale(2f, dpi));
                graphics.DrawPath(line, path);
            }

            if (Reached)
            {
                using var ring = new Pen(on ? palette.Ink : palette.Accent, Theme.Scale(2f, dpi));
                using var inner = Theme.Rounded(RectangleF.Inflate(shape, -1, -1), Theme.Inner(radius, 1f));
                graphics.DrawPath(ring, inner);
            }
        }

        var size = Math.Min(Theme.Scale(20, dpi), Width);
        var ink = on ? palette.OnAccent : off ? Theme.Mix(palette.Ink, palette.Card, 0.6f) : palette.Ink;
        Icons.Draw(graphics, icon, new RectangleF((Width - size) / 2f, (Height - size) / 2f, size, size), ink);
    }

    private sealed class Accessible(BarButton button) : ControlAccessibleObject(button)
    {
        public override AccessibleStates State =>
            base.State
            | (button.On ? AccessibleStates.Checked | AccessibleStates.Pressed : AccessibleStates.None)
            | (button.Off ? AccessibleStates.Unavailable : AccessibleStates.None);

        public override string DefaultAction => "Press";

        public override void DoDefaultAction() => button.Press();
    }
}
