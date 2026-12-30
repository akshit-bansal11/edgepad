using System.Drawing.Drawing2D;

namespace Edgepad.Ui;

/// <summary>
/// On or off, drawn as a speaker with waves on the accent, or with a cross. It takes no key of its own: the window
/// passes Space and Enter on only while the keyboard was put here (<see cref="Reached"/>), so typing meant for the phone
/// never presses it.
/// </summary>
internal sealed class SpeakerButton : Control
{
    private readonly Palette palette;
    private bool on;
    private bool reached;
    private bool hovered;

    public SpeakerButton(Palette palette)
    {
        this.palette = palette;
        AccessibleName = Strings.Window_Sound;
        AccessibleRole = AccessibleRole.CheckButton;
        BackColor = palette.Card;
        SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
        SetStyle(ControlStyles.StandardClick, true);
    }

    /// <summary>The owner pressed it; <see cref="On"/> is already the new state.</summary>
    public event Action? Toggled;

    public bool On => on;

    /// <summary>The keyboard was put on the button, not merely left there by Windows.</summary>
    public bool Reached => reached && Focused;

    public void Set(bool value)
    {
        if (on != value)
        {
            on = value;
            Invalidate();
            AccessibilityNotifyClients(AccessibleEvents.StateChange, -1);
        }
    }

    public void Toggle()
    {
        Set(!on);
        Toggled?.Invoke();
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
            Toggle();
        }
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

        var side = Theme.Scale(32, dpi);
        var shape = new RectangleF((Width - side) / 2f, (Height - side) / 2f, side, side);
        var radius = Theme.Scale(8f, dpi);
        using (var path = Theme.Rounded(shape, radius))
        {
            Color? fill = on
                ? hovered ? Theme.Mix(palette.Accent, palette.Card, 0.12f) : palette.Accent
                : hovered ? palette.Faint : null;
            if (fill is { } colour)
            {
                using var brush = new SolidBrush(colour);
                graphics.FillPath(brush, path);
            }

            // A contrast theme's colours may not tell hover or state apart by their fill alone.
            if (palette.HighContrast && (on || hovered))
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

        var icon = Theme.Scale(20, dpi);
        Icons.Draw(
            graphics,
            on ? Icons.Volume : Icons.VolumeOff,
            new RectangleF((Width - icon) / 2f, (Height - icon) / 2f, icon, icon),
            on ? palette.OnAccent : palette.Ink);
    }

    private sealed class Accessible(SpeakerButton button) : ControlAccessibleObject(button)
    {
        public override AccessibleStates State =>
            base.State | (button.On ? AccessibleStates.Checked | AccessibleStates.Pressed : AccessibleStates.None);

        public override string DefaultAction => "Press";

        public override void DoDefaultAction() => button.Toggle();
    }
}
