using Edgepad.Protocol;
using Edgepad.Streaming;

namespace Edgepad.Ui;

/// <summary>
/// The phone's volume and brightness: a slider under each one's button, and the wheel over the button. The phone's own
/// reports move them.
/// </summary>
internal sealed partial class DesktopWindow
{
    private const int LevelStep = 5;
    private const int SliderWide = 220;
    private const int AskEveryMs = 5000;

    // Sent only to be refused: a phone that may not dim asks its owner instead of setting it.
    private const byte AnyLevel = 50;

    // UI thread only, by LevelKind.
    private readonly byte[] levels = [MediaWire.LevelFixed, MediaWire.LevelFixed];
    private readonly LevelThrottle[] throttles = [new(), new()];
    private readonly System.Windows.Forms.Timer levelTimer = new() { Interval = LevelThrottle.EveryMs };
    private TrackBar? slider;
    private LevelKind sliding;
    private bool fromPhone;
    private long askedAt = -AskEveryMs;

    /// <summary>What the phone says a level is, or that it cannot be changed. UI thread.</summary>
    public void Level(PhoneControl control, LevelKind kind, byte value)
    {
        if (input != control || IsDisposed)
        {
            return;
        }

        SetLevel(kind, value);

        // Not under the hand that is moving it.
        if (slider is { Visible: true, Capture: false } && sliding == kind)
        {
            if (value == MediaWire.LevelFixed)
            {
                CloseSlider();
            }
            else
            {
                Slide(slider, value);
            }
        }
    }

    private static LevelKind KindOf(BarItem item) => item == BarItem.Volume ? LevelKind.Volume : LevelKind.Brightness;

    private void SetLevel(LevelKind kind, byte value)
    {
        levels[(int)kind] = value;
        bar.Level(kind, value != MediaWire.LevelFixed);
    }

    // No phone, or one that no longer allows control: what it last said no longer holds.
    private void ForgetLevels()
    {
        CloseSlider();
        SetLevel(LevelKind.Volume, MediaWire.LevelFixed);
        SetLevel(LevelKind.Brightness, MediaWire.LevelFixed);
    }

    private void Slide(TrackBar track, int value)
    {
        fromPhone = true;
        track.Value = Math.Clamp(value, track.Minimum, track.Maximum);
        fromPhone = false;
    }

    // The wheel over a level's button, a notch up or down.
    private void Wheeled(BarItem item, int delta)
    {
        if (item is not (BarItem.Volume or BarItem.Brightness) || bar[item].Off || delta == 0
            || levels[(int)KindOf(item)] == MediaWire.LevelFixed)
        {
            return;
        }

        var kind = KindOf(item);
        var value = (byte)Math.Clamp(levels[(int)kind] + (Math.Sign(delta) * LevelStep), 0, 100);
        SetLevel(kind, value);
        if (slider is { Visible: true } && sliding == kind)
        {
            Slide(slider, value);
        }

        Offer(kind, value);
    }

    private void Offer(LevelKind kind, byte value)
    {
        if (throttles[(int)kind].Set(value, Environment.TickCount64) is { } now)
        {
            input?.Level(kind, now);
        }
        else
        {
            levelTimer.Start();
        }
    }

    private void SendHeld(object? sender, EventArgs e)
    {
        foreach (var kind in Enum.GetValues<LevelKind>())
        {
            if (throttles[(int)kind].Due(Environment.TickCount64) is { } value)
            {
                input?.Level(kind, value);
            }
        }

        if (!throttles[0].Waiting && !throttles[1].Waiting)
        {
            levelTimer.Stop();
        }
    }

    // The button again closes it.
    private void ToggleSlider(BarItem item)
    {
        var kind = KindOf(item);

        // An unusable button is never pressed: an unknown value here is a brightness to be allowed.
        if (levels[(int)kind] == MediaWire.LevelFixed)
        {
            AskToDim();
            return;
        }

        if (slider is { Visible: true } && sliding == kind)
        {
            CloseSlider();
            return;
        }

        var button = bar[item];
        var keyboard = button.Reached;
        if (slider is null)
        {
            var palette = SystemInformation.HighContrast ? Palette.Current : Palette.Dark;
            var made = slider = new TrackBar
            {
                AutoSize = false,
                Maximum = 100,
                SmallChange = LevelStep,
                LargeChange = LevelStep * 2,
                TickStyle = TickStyle.None,
                BackColor = palette.Card,
                Visible = false,
                RightToLeft = Theme.Direction,
                RightToLeftLayout = Theme.IsRtl,
            };
            made.ValueChanged += (_, _) =>
            {
                if (!fromPhone)
                {
                    var value = (byte)made.Value;
                    SetLevel(sliding, value);
                    Offer(sliding, value);
                }
            };
            Controls.Add(slider);
        }

        levelTimer.Tick -= SendHeld;
        levelTimer.Tick += SendHeld;
        sliding = kind;
        slider.AccessibleName = button.AccessibleName;
        Slide(slider, levels[(int)kind]);
        var width = Math.Min(Theme.Scale(SliderWide, DeviceDpi), ClientSize.Width);
        var under = PointToClient(button.PointToScreen(new Point(button.Width / 2, button.Height)));
        slider.Bounds = new Rectangle(Math.Clamp(under.X - (width / 2), 0, ClientSize.Width - width), under.Y, width, Theme.Scale(PhoneBar.Tall, DeviceDpi));
        slider.Visible = true;
        slider.BringToFront();
        if (keyboard)
        {
            slider.Focus();
        }
    }

    private void AskToDim()
    {
        var now = Environment.TickCount64;
        if (now - askedAt < AskEveryMs)
        {
            return;
        }

        askedAt = now;
        CloseSlider();
        input?.Level(LevelKind.Brightness, AnyLevel);
        ShowHint(Strings.Bar_AllowBrightness);
    }

    private void CloseSlider()
    {
        if (slider is not { Visible: true })
        {
            return;
        }

        var keyboard = slider.Focused;
        slider.Visible = false;
        if (keyboard)
        {
            bar[sliding == LevelKind.Volume ? BarItem.Volume : BarItem.Brightness].Reach(true);
        }
    }

    // While the keyboard is on the slider its keys are its own; Escape, Tab, Enter and F6 put it away.
    private bool SliderKey(Keys key)
    {
        if (slider is not { Visible: true, Focused: true })
        {
            return false;
        }

        if (key is Keys.Escape or Keys.Tab or Keys.Enter or Keys.F6)
        {
            CloseSlider();
            return true;
        }

        return false;
    }
}
