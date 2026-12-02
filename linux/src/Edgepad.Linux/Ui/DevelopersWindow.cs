using Avalonia;
using Avalonia.Automation;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Edgepad.Dashboard;

namespace Edgepad.Ui;

/// <summary>
/// What the For developers window needs from the rest of the app. <see cref="Agent"/> and <see cref="Opened"/>
/// may block (files, commands) and are called off the UI thread; the rest are called on it.
/// </summary>
internal sealed class DevelopersHooks
{
    /// <summary>The row state of an AI tool (its provider id) right now.</summary>
    public required Func<string, AgentState> Agent { get; init; }

    /// <summary>Connects (true) or disconnects (false) the tool; the state it ends in.</summary>
    public required Func<string, bool, Task<AgentState>> Connect { get; init; }

    /// <summary>An integration (an <see cref="IntegrationSettings"/> key) was switched on or off.</summary>
    public required Action<string, bool> Switched { get; init; }

    /// <summary>Puts the text on the desktop clipboard.</summary>
    public required Action<string> Copy { get; init; }

    /// <summary>The window opened: the installers' EnsureCurrent.</summary>
    public required Action Opened { get; init; }

    /// <summary>The Developer mode switch.</summary>
    public required Action<bool> SetDeveloper { get; init; }
}

/// <summary>
/// The For developers window: the Developer mode switch, then the AI tools, one row each, built from
/// <see cref="DevProviders"/>. A row is a mark, a name, one status line and one button; "How to connect" opens its steps. Not modal.
/// With Developer mode off every row is disabled and says why.
/// </summary>
internal sealed class DevelopersWindow
{
    private const double Width = 520;
    private static readonly FontFamily Mono = new("monospace");

    private readonly IntegrationSettings settings;
    private readonly DevelopersHooks hooks;
    private readonly Look look = Look.Current;
    private readonly Window window;
    private readonly TaskCompletionSource closed = new(TaskCreationOptions.RunContinuationsAsynchronously);
    private readonly StackPanel list = new() { Spacing = 8 };
    private readonly CheckBox developerSwitch;
    private readonly TextBlock hint;
    private readonly Dictionary<string, AgentState> states = [];
    private readonly HashSet<string> busy = [];
    // Counts each Connect or Disconnect that starts or ends on a row, so a read begun before one cannot overwrite it.
    private readonly Dictionary<string, int> epochs = [];
    private readonly HashSet<string> expanded = [];
    private readonly Dictionary<string, Control> tagged = [];

    // Set while the window writes its own controls, so their events do not echo into the settings.
    private bool filling;

    public DevelopersWindow(IntegrationSettings settings, DevelopersHooks hooks)
    {
        this.settings = settings;
        this.hooks = hooks;

        developerSwitch = Check(LinuxStrings.Menu_DeveloperMode, false, on =>
        {
            if (!filling)
            {
                // The dashboard applies it off the UI thread and raises DeveloperChanged, which refreshes this window.
                hooks.SetDeveloper(on);
            }
        });
        hint = look.Text(LinuxStrings.Dev_NeedDeveloper, 13, FontWeight.Bold);

        var body = new StackPanel { Margin = new Thickness(24), Spacing = 8 };
        body.Children.Add(look.Text(LinuxStrings.Integrations_ForDevelopers, 18, FontWeight.Bold));
        body.Children.Add(developerSwitch);
        body.Children.Add(look.Text(LinuxStrings.Dev_Subtitle, 13, dim: true));
        body.Children.Add(hint);
        body.Children.Add(list);
        var close = look.Button(LinuxStrings.Common_Close, primary: true);
        close.IsDefault = true;
        var footer = Look.Footer(close);
        footer.Margin = new Thickness(0, 10, 0, 0);
        body.Children.Add(footer);

        window = look.Dialog(LinuxStrings.Integrations_ForDevelopers, Width, new ScrollViewer { Content = body, VerticalScrollBarVisibility = Avalonia.Controls.Primitives.ScrollBarVisibility.Auto });
        window.MaxHeight = 760;
        close.Click += (_, _) => window.Close();
        window.KeyDown += (_, e) =>
        {
            if (e.Key == Key.Escape)
            {
                window.Close();
            }
        };
        window.Activated += (_, _) => Refresh();
        window.Closed += (_, _) => closed.TrySetResult();
        Render();
    }

    /// <summary>Completes when the window has closed, however it closed.</summary>
    public Task Closed => closed.Task;

    /// <summary>Opens the window and reads the tools' states off the UI thread. Call on the UI thread.</summary>
    public void Show()
    {
        window.Show();
        _ = Guard(() => LoadAsync(opened: true));
    }

    /// <summary>Reads every row again (a hook event, a changed switch, coming back to the window). Call on the UI thread.</summary>
    public void Refresh() => _ = Guard(() => LoadAsync(opened: false));

    private static async Task Guard(Func<Task> work)
    {
        try
        {
            await work();
        }
        catch (OperationCanceledException)
        {
            // The window closed under it.
        }
        catch (Exception e)
        {
            // The type and message only: neither ever holds a token or a code.
            Log.Write($"The For developers window hit {e.GetType().Name}: {e.Message}");
        }
    }

    private CheckBox Check(string text, bool on, Action<bool> changed)
    {
        var box = new CheckBox { Content = text, IsChecked = on, FontFamily = Look.Lato, FontSize = 14, Foreground = look.Ink };
        box.IsCheckedChanged += (_, _) => changed(box.IsChecked == true);
        return box;
    }

    private async Task LoadAsync(bool opened)
    {
        var before = new Dictionary<string, int>(epochs);
        var read = await Task.Run(() =>
        {
            if (opened)
            {
                hooks.Opened();
            }

            return DevProviders.Of(DevKind.Ai).ToDictionary(p => p.Id, p => hooks.Agent(p.Id));
        });
        foreach (var (id, state) in read)
        {
            if (!busy.Contains(id) && epochs.GetValueOrDefault(id) == before.GetValueOrDefault(id))
            {
                states[id] = state;
            }
        }

        Render();
    }

    // ---- drawing -------------------------------------------------------------------------------------------------------

    private void Render()
    {
        var focus = tagged.FirstOrDefault(pair => pair.Value.IsFocused).Key;
        tagged.Clear();
        list.Children.Clear();
        var developerOn = settings.Flag(IntegrationSettings.Developer);
        filling = true;
        developerSwitch.IsChecked = developerOn;
        filling = false;
        hint.IsVisible = !developerOn;
        var heading = look.Text(LinuxStrings.Dev_SectionAi.ToUpper(System.Globalization.CultureInfo.CurrentCulture), 11, FontWeight.Bold, dim: true);
        heading.Margin = new Thickness(0, 10, 0, 0);
        list.Children.Add(heading);
        foreach (var provider in DevProviders.Of(DevKind.Ai))
        {
            AddRow(provider, developerOn);
        }

        if (focus is not null && tagged.TryGetValue(focus, out var again))
        {
            again.Focus();
        }
    }

    private RowView View(DevProvider provider) =>
        DevRows.Ai(provider.Name, states.GetValueOrDefault(provider.Id), busy.Contains(provider.Id), DateTimeOffset.Now);

    private Button RowButton(DevProvider provider, string text, bool enabled, bool primary, string tag, Action click)
    {
        var button = look.Button(text, primary: primary);
        button.IsEnabled = enabled && settings.Flag(IntegrationSettings.Developer);
        AutomationProperties.SetName(button, text);
        AutomationProperties.SetHelpText(button, provider.Name);
        button.Click += (_, _) => click();
        tagged[provider.Id + tag] = button;
        return button;
    }

    private void AddRow(DevProvider provider, bool developerOn)
    {
        var view = View(provider);
        var id = provider.Id;
        var mark = new Border
        {
            Width = 32,
            Height = 32,
            CornerRadius = new CornerRadius(8),
            BorderBrush = look.Line,
            BorderThickness = new Thickness(1),
            Margin = new Thickness(0, 0, 12, 0),
            VerticalAlignment = VerticalAlignment.Top,
            Child = new TextBlock
            {
                Text = provider.Name[..1],
                FontFamily = Look.Lato,
                FontWeight = FontWeight.Bold,
                Foreground = look.Ink,
                HorizontalAlignment = HorizontalAlignment.Center,
                VerticalAlignment = VerticalAlignment.Center,
            },
        };

        var status = look.Text(view.Status, 13, dim: view.Calm);
        var statusLine = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        if (view.Dot)
        {
            statusLine.Children.Add(new Avalonia.Controls.Shapes.Ellipse { Width = 8, Height = 8, Fill = look.Accent, VerticalAlignment = VerticalAlignment.Center });
        }

        statusLine.Children.Add(status);
        var text = new StackPanel { Spacing = 2, VerticalAlignment = VerticalAlignment.Center };
        text.Children.Add(look.Text(provider.Name, 14, FontWeight.Bold));
        text.Children.Add(statusLine);

        var grid = new Grid { ColumnDefinitions = new ColumnDefinitions("Auto,*,Auto") };
        grid.Children.Add(mark);
        Grid.SetColumn(text, 1);
        grid.Children.Add(text);
        if (view.Go is { } go)
        {
            var button = RowButton(provider, go, view.GoEnabled, primary: true, ":go", () => Run(provider));
            Grid.SetColumn(button, 2);
            grid.Children.Add(button);
        }
        else if (view.Undo is { } undo)
        {
            var button = RowButton(provider, undo, view.UndoEnabled, primary: false, ":undo", () => Run(provider));
            Grid.SetColumn(button, 2);
            grid.Children.Add(button);
        }

        list.Children.Add(grid);

        var detail = new StackPanel { Spacing = 6, Margin = new Thickness(44, 0, 0, 0) };
        if (view.CanHowTo && DevRows.StepsFor(id).Length > 0)
        {
            var open = expanded.Contains(id);
            var howTo = look.Button(LinuxStrings.Dev_HowTo + (open ? " " + (char)0x2304 : " " + (char)0x203A));
            howTo.IsEnabled = developerOn;
            howTo.HorizontalAlignment = HorizontalAlignment.Left;
            AutomationProperties.SetName(howTo, LinuxStrings.Dev_HowTo);
            AutomationProperties.SetHelpText(howTo, provider.Name);
            howTo.Click += (_, _) =>
            {
                if (!expanded.Remove(id))
                {
                    expanded.Add(id);
                }

                Render();
            };
            tagged[id + ":how"] = howTo;
            detail.Children.Add(howTo);
            if (open)
            {
                detail.Children.Add(look.Text(DevRows.StepsFor(id), 13, dim: true));
            }
        }

        if (states.GetValueOrDefault(id) is { } state && !busy.Contains(id))
        {
            AddAiDetail(detail, state);
        }

        if (detail.Children.Count > 0)
        {
            list.Children.Add(detail);
        }

        list.Children.Add(new Border { Height = 1, Background = look.Line, Margin = new Thickness(0, 4, 0, 0) });
    }

    private void AddAiDetail(StackPanel detail, AgentState state)
    {
        if (state.Status == AgentStatus.AwaitingTrust)
        {
            detail.Children.Add(look.Text(LinuxStrings.Integrations_TrustCodex, 13));
        }

        if (state.Restart)
        {
            detail.Children.Add(look.Text(LinuxStrings.Integrations_Restart, 13, dim: true));
        }

        if (state.Commands is { Length: > 0 } commands)
        {
            detail.Children.Add(look.Text(LinuxStrings.Integrations_RunYourself, 13));
            detail.Children.Add(new TextBox
            {
                Text = commands,
                IsReadOnly = true,
                AcceptsReturn = true,
                TextWrapping = TextWrapping.Wrap,
                FontFamily = Mono,
                FontSize = 13,
                Foreground = look.Ink,
            });
            var copy = look.Button(LinuxStrings.Integrations_Copy);
            copy.HorizontalAlignment = HorizontalAlignment.Left;
            copy.Click += (_, _) => hooks.Copy(commands);
            detail.Children.Add(copy);
        }
    }

    // ---- actions -------------------------------------------------------------------------------------------------------

    private void Run(DevProvider provider) => _ = Guard(() => RunAsync(provider.Id));

    /// <summary>Connect or Disconnect, whichever the row offers; the row says "Working..." until it is done.</summary>
    private async Task RunAsync(string id)
    {
        if (!busy.Add(id))
        {
            return;
        }

        epochs[id] = epochs.GetValueOrDefault(id) + 1;
        var connect = !DevRows.IsConnected(states.GetValueOrDefault(id));
        Render();
        try
        {
            var state = await hooks.Connect(id, connect);
            var on = DevRows.IsConnected(state);
            _ = settings.SetFlag(id, on);
            hooks.Switched(id, on);
            states[id] = state;
        }
        finally
        {
            busy.Remove(id);
            epochs[id] = epochs.GetValueOrDefault(id) + 1;
            Render();
        }
    }
}
