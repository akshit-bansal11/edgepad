using System.ComponentModel;
using Edgepad.Protocol;
using Pen = System.Drawing.Pen; // The protocol has one too.

namespace Edgepad.Ui;

/// <summary>
/// The slim row above the phone's picture: what can be done to the phone shown, and the speaker button at the far end
/// while the phone offers its sound. Dark in both app modes, as a frame round a picture is; a contrast theme keeps its
/// own colours.
/// </summary>
internal sealed class PhoneBar : Panel
{
    /// <summary>At 96 dpi.</summary>
    internal const int Tall = 40;

    private const int Separator = 9;

    private readonly Palette palette = SystemInformation.HighContrast ? Palette.Current : Palette.Dark;
    private readonly Dictionary<BarItem, BarButton> buttons = [];
    private readonly ToolTip tips = new();
    private bool camera;
    private bool sound;
    private bool allowed;
    private bool full;
    private bool recording;
    private string device = string.Empty;
    private string time = string.Empty;
    private bool volume;
    private bool brightness;

    public PhoneBar()
    {
        Dock = DockStyle.Top;
        Visible = false;
        BackColor = palette.Card;
        AccessibleName = Strings.Bar_Name;
        AccessibleRole = AccessibleRole.ToolBar;
        DoubleBuffered = true;
        // A child is left to right whatever its form is: the places are mirrored by hand.
        RightToLeft = RightToLeft.No;
        foreach (var item in Enum.GetValues<BarItem>())
        {
            var button = new BarButton(palette, item, IconOf(item), item is BarItem.Sound or BarItem.Record) { Visible = false };
            button.Pressed += pressed => Pressed?.Invoke(pressed.Item);
            button.Wheeled += delta => Wheeled?.Invoke(button.Item, delta);
            buttons[item] = button;
            Controls.Add(button);
        }

        Say();
    }

    /// <summary>A button was used.</summary>
    public event Action<BarItem>? Pressed;

    /// <summary>The wheel turned over a button; positive is up.</summary>
    public event Action<BarItem, int>? Wheeled;

    public BarButton this[BarItem item] => buttons[item];

    /// <summary>Whether the phone can change a level now.</summary>
    public void Level(LevelKind kind, bool open)
    {
        ref var known = ref kind == LevelKind.Volume ? ref volume : ref brightness;
        if (known != open)
        {
            known = open;
            Say();
        }
    }

    /// <summary>Whether the keyboard is on the bar.</summary>
    public bool Reached => buttons.Values.Any(button => button.Reached);

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool Camera
    {
        set
        {
            camera = value;
            Say();
        }
    }

    /// <summary>The phone allows control from the laptop.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool Allowed
    {
        set
        {
            allowed = value;
            Say();
        }
    }

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool Full
    {
        set
        {
            full = value;
            Say();
        }
    }

    /// <summary>The phone offers its sound.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool Sound
    {
        set
        {
            sound = value;
            Say();
        }
    }

    /// <summary>The recording's time, or null when nothing records.</summary>
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public string? Recording
    {
        set
        {
            recording = value is not null;
            time = value ?? string.Empty;
            Say();
            Invalidate();
        }
    }

    public void Named(string name)
    {
        device = name;
        Say();
    }

    /// <summary>The sizes for <paramref name="dpi"/>.</summary>
    public void Fit(int dpi)
    {
        Height = Theme.Scale(Tall, dpi);
        Font = Theme.Font(Theme.Scale(14f, dpi), Weight.Regular);
        PerformLayout();
    }

    /// <summary>F6 puts the keyboard on the bar and takes it off again; on it, arrows and Tab move and Space or Enter press.</summary>
    /// <param name="key">The key, without its modifiers.</param>
    /// <param name="back">Shift is held.</param>
    /// <param name="tabEnters">Tab may bring the keyboard here: the phone takes none of it.</param>
    public bool Key(Keys key, bool back, bool tabEnters)
    {
        var order = buttons.Values.Where(button => button.Visible).OrderBy(button => Theme.IsRtl ? -button.Left : button.Left).ToList();
        if (order.Count == 0)
        {
            return false;
        }

        var at = order.FindIndex(button => button.Reached);
        if (at < 0)
        {
            if (key != Keys.F6 && !(key == Keys.Tab && tabEnters))
            {
                return false;
            }

            order[0].Reach(true);
            return true;
        }

        switch (key)
        {
            case Keys.F6 or Keys.Escape:
                order[at].Reach(false);
                return true;
            case Keys.Space or Keys.Enter:
                order[at].Press();
                return true;
            case Keys.Tab or Keys.Left or Keys.Right:
                var step = key == Keys.Tab ? (back ? -1 : 1) : (key == Keys.Right) != Theme.IsRtl ? 1 : -1;
                var next = at + step;
                order[at].Reach(false);

                // Tab past either end leaves the bar; the arrows go round.
                if (key != Keys.Tab || (next >= 0 && next < order.Count))
                {
                    order[(next + order.Count) % order.Count].Reach(true);
                }

                return true;
            default:
                return false;
        }
    }

    protected override void OnLayout(LayoutEventArgs levent)
    {
        base.OnLayout(levent);
        if (buttons.Count == 0)
        {
            return;
        }

        var placed = BarRules.Place(camera, sound, Width, Theme.Scale(Tall, DeviceDpi), Theme.Scale(Separator, DeviceDpi));
        foreach (var button in buttons.Values)
        {
            var spot = placed.FirstOrDefault(entry => entry.Item == button.Item);
            if (spot.Width > 0)
            {
                button.Bounds = new Rectangle(Theme.IsRtl ? Width - spot.X - spot.Width : spot.X, 0, spot.Width, Height);
            }

            button.Visible = spot.Width > 0;
        }

        Invalidate();
    }

    // The separators, and in the room left over the recording's red dot and time, or else the phone's name.
    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        var dpi = DeviceDpi;
        var placed = BarRules.Place(camera, sound, Width, Theme.Scale(Tall, dpi), Theme.Scale(Separator, dpi));
        using var line = new Pen(palette.Faint, 1);
        var end = 0;
        foreach (var (item, x, width) in placed)
        {
            if (x != end && item != BarItem.Sound)
            {
                var at = Mirrored(x - (Theme.Scale(Separator, dpi) / 2) - 1, 1);
                e.Graphics.DrawLine(line, at, Height / 4, at, Height * 3 / 4);
            }

            if (item != BarItem.Sound)
            {
                end = x + width;
            }
        }

        var room = Width - end - (sound ? Theme.Scale(Tall + Separator, dpi) : 0) - Theme.Scale(16, dpi);
        if (room <= 0)
        {
            return;
        }

        var box = new Rectangle(Mirrored(end + Theme.Scale(8, dpi), room), 0, room, Height);
        var text = recording ? time : device;
        if (recording)
        {
            var dot = Theme.Scale(10, dpi);
            using var red = new SolidBrush(SystemInformation.HighContrast ? palette.Ink : Color.FromArgb(0xFF, 0x45, 0x3A));
            e.Graphics.SmoothingMode = System.Drawing.Drawing2D.SmoothingMode.AntiAlias;
            e.Graphics.FillEllipse(red, Theme.IsRtl ? box.Right - dot : box.Left, (Height - dot) / 2, dot, dot);
            box = new Rectangle(Theme.IsRtl ? box.Left : box.Left + dot + Theme.Scale(6, dpi), 0, Math.Max(0, box.Width - dot - Theme.Scale(6, dpi)), Height);
        }
        else if (TextRenderer.MeasureText(text, Font).Width > room)
        {
            // Too narrow for the whole name: the speaker's tooltip has it.
            return;
        }

        TextRenderer.DrawText(e.Graphics, text, Font, box, palette.Ink, TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix
            | (Theme.IsRtl ? TextFormatFlags.Right | TextFormatFlags.RightToLeft : TextFormatFlags.Left));
    }

    protected override void OnResize(EventArgs eventargs)
    {
        base.OnResize(eventargs);
        PerformLayout();
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            tips.Dispose();
        }

        base.Dispose(disposing);
    }

    private static string IconOf(BarItem item) => item switch
    {
        BarItem.Back => Icons.ChevronBack,
        BarItem.Home => Icons.PhoneHome,
        BarItem.Recents => Icons.PhoneRecents,
        BarItem.Notifications => Icons.Bell,
        BarItem.Volume => Icons.PhoneVolume,
        BarItem.Brightness => Icons.Sun,
        BarItem.Screenshot or BarItem.Photo => Icons.Shutter,
        BarItem.Record => Icons.RecordDot,
        BarItem.SwitchCamera => Icons.SwitchCamera,
        BarItem.FullScreen => Icons.Expand,
        _ => Icons.VolumeOff,
    };

    private int Mirrored(int x, int width) => Theme.IsRtl ? Width - x - width : x;

    // Names, tooltips and which buttons can be used, from what is known now.
    private void Say()
    {
        foreach (var (item, button) in buttons)
        {
            var name = item switch
            {
                BarItem.Back => Strings.Bar_Back,
                BarItem.Home => Strings.Bar_Home,
                BarItem.Recents => Strings.Bar_Recents,
                BarItem.Notifications => Strings.Bar_Notifications,
                BarItem.Volume => Strings.Bar_Volume,
                BarItem.Brightness => Strings.Bar_Brightness,
                BarItem.Screenshot => Strings.Bar_Screenshot,
                BarItem.Photo => Strings.Bar_Photo,
                BarItem.Record => recording ? Strings.Bar_StopRecording : Strings.Bar_Record,
                BarItem.SwitchCamera => Strings.Bar_SwitchCamera,
                BarItem.FullScreen => full ? Strings.Bar_LeaveFullScreen : Strings.Bar_FullScreen,
                _ => Strings.Window_Sound,
            };
            var forbidden = !allowed && BarRules.NeedsControl(item);
            var shut = item is BarItem.Volume or BarItem.Brightness
                && BarRules.Use(item, allowed, item == BarItem.Volume ? volume : brightness) == LevelUse.Shut;
            button.Off = forbidden || shut;
            var tip = forbidden ? Strings.Bar_NeedsControl
                : shut ? Strings.Bar_AllowOnPhone
                : item == BarItem.Sound && device.Length > 0 ? $"{name}: {device}"
                : name;
            button.AccessibleName = name;
            button.AccessibleDescription = tip == name ? null : tip;
            if (tips.GetToolTip(button) != tip)
            {
                tips.SetToolTip(button, tip);
            }
        }

        buttons[BarItem.Record].On = recording;
        buttons[BarItem.Record].Icon = recording ? Icons.StopSquare : Icons.RecordDot;
        buttons[BarItem.FullScreen].Icon = full ? Icons.Shrink : Icons.Expand;
        PerformLayout();
    }
}
