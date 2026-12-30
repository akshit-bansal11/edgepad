namespace Edgepad.Ui;

/// <summary>
/// The slim strip above the phone's picture while it offers its sound: the phone's name, and a speaker button that
/// starts off. Dark in both app modes, as a frame round a picture is; a contrast theme keeps its own colours.
/// </summary>
internal sealed class SoundStrip : Panel
{
    /// <summary>At 96 dpi.</summary>
    internal const int Tall = 40;

    private readonly Label name = new() { Dock = DockStyle.Fill, UseMnemonic = false, AutoEllipsis = true };

    public SoundStrip()
    {
        var palette = SystemInformation.HighContrast ? Palette.Current : Palette.Dark;
        Dock = DockStyle.Top;
        Visible = false;
        BackColor = palette.Card;
        name.ForeColor = palette.Ink;
        name.BackColor = palette.Card;
        name.TextAlign = ContentAlignment.MiddleLeft;
        name.RightToLeft = Theme.Direction;
        Button = new SpeakerButton(palette) { Dock = Theme.IsRtl ? DockStyle.Left : DockStyle.Right };
        Controls.Add(name);
        Controls.Add(Button);
    }

    public SpeakerButton Button { get; }

    public void Named(string device) => name.Text = device;

    /// <summary>The sizes for <paramref name="dpi"/>.</summary>
    public void Fit(int dpi)
    {
        Height = Theme.Scale(Tall, dpi);
        Padding = new Padding(Theme.Scale(4, dpi), 0, Theme.Scale(4, dpi), 0);
        name.Padding = new Padding(Theme.Scale(8, dpi), 0, Theme.Scale(8, dpi), 0);
        name.Font = Theme.Font(Theme.Scale(14f, dpi), Weight.Regular);
        Button.Width = Theme.Scale(Tall, dpi);
    }
}
