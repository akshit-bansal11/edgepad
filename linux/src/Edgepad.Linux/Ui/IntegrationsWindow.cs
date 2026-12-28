using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Media;
using Edgepad.Dashboard;

namespace Edgepad.Ui;

/// <summary>
/// The Integrations window: system stats, off until the owner turns it on. Switches write
/// <see cref="IntegrationSettings"/> at once. The AI tools live in <see cref="DevelopersWindow"/>. Non-modal.
/// </summary>
internal sealed class IntegrationsWindow
{
    private const double Width = 520;

    private readonly IntegrationSettings settings;
    private readonly Action<string, bool> switched;
    private readonly Look look = Look.Current;
    private readonly Window window;
    private readonly TaskCompletionSource closed = new(TaskCreationOptions.RunContinuationsAsynchronously);

    /// <param name="switched">An integration (an <see cref="IntegrationSettings"/> key) was switched on or off.</param>
    public IntegrationsWindow(IntegrationSettings settings, Action<string, bool> switched)
    {
        this.settings = settings;
        this.switched = switched;

        var body = new StackPanel { Margin = new Thickness(24), Spacing = 8 };
        body.Children.Add(look.Text(LinuxStrings.Integrations_Title, 18, FontWeight.Bold));
        body.Children.Add(look.Text(LinuxStrings.Integrations_Intro, 14, dim: true));
        body.Children.Add(Check(LinuxStrings.Integrations_Stats, settings.Flag(IntegrationSettings.Stats), on => Switch(IntegrationSettings.Stats, on)));

        var close = look.Button(LinuxStrings.Common_Close, primary: true);
        close.IsDefault = true;
        var footer = Look.Footer(close);
        footer.Margin = new Thickness(0, 10, 0, 0);
        body.Children.Add(footer);

        window = look.Dialog(LinuxStrings.Integrations_Title, Width, body);
        close.Click += (_, _) => window.Close();
        window.KeyDown += (_, e) =>
        {
            if (e.Key == Key.Escape)
            {
                window.Close();
            }
        };
        window.Closed += (_, _) => closed.TrySetResult();
    }

    /// <summary>Closes the window. Call on the UI thread.</summary>
    public void Close() => window.Close();

    /// <summary>Completes when the window has closed, however it closed.</summary>
    public Task Closed => closed.Task;

    /// <summary>Opens the window. Call on the UI thread.</summary>
    public void Show() => window.Show();

    private void Switch(string key, bool on)
    {
        var saved = settings.SetFlag(key, on);
        switched(key, on);
        if (!saved)
        {
            _ = Dialogs.Inform(window, LinuxStrings.Error_SettingNotSaved);
        }
    }

    private CheckBox Check(string text, bool on, Action<bool> changed)
    {
        var box = new CheckBox { Content = text, IsChecked = on, FontFamily = Look.Lato, FontSize = 14, Foreground = look.Ink };
        box.IsCheckedChanged += (_, _) => changed(box.IsChecked == true);
        return box;
    }
}
