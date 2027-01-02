using System.Drawing.Imaging;
using System.Reflection;
using Edgepad.Annotation;
using Edgepad.Dashboard;
using Edgepad.Net;
using Edgepad.Transfer;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// Renders Windows surfaces to PNG for design review. Does nothing unless EDGEPAD_GALLERY_OUT names a folder, so a normal
/// test run is unaffected. To add a surface: build it, then call <see cref="Save"/> from inside <see cref="Shoot"/>.
/// </summary>
public sealed class DesignGallery
{
    private const string OutVariable = "EDGEPAD_GALLERY_OUT";

    [Fact]
    public void RenderSurfaces()
    {
        var folder = Environment.GetEnvironmentVariable(OutVariable);
        if (string.IsNullOrWhiteSpace(folder))
        {
            return;
        }

        Directory.CreateDirectory(folder);
        var cases = new (string Name, Action Draw)[]
        {
            ("toast", () => Shoot(folder)),
            ("laser", () => SaveLaser(folder, "laser-medium", 15)),
            ("tray", () => SaveTray(folder)),
            ("dev-window", () => SaveDevWindow(folder, "dev-window", Palette.Light)),
            ("dev-window-dark", () => SaveDevWindow(folder, "dev-window-dark", Palette.Dark)),
            ("remote", () => SaveRemoteForm(folder, "remote", Palette.Light, hasPin: true, state: RemoteState.Online)),
            ("remote-dark", () => SaveRemoteForm(folder, "remote-dark", Palette.Dark, hasPin: true, state: RemoteState.Online)),
            ("remote-nopin", () => SaveRemoteForm(folder, "remote-nopin", Palette.Light, hasPin: false, state: RemoteState.Off)),
        };
        foreach (var (name, draw) in cases)
        {
            RunCase(name, draw);
        }
    }

    // Each case gets its own STA thread and 20 s: one that fails or hangs is logged and skipped, the rest still render. A hung
    // thread is a background thread, so it cannot keep the test process alive.
    private static void RunCase(string name, Action draw)
    {
        Exception? failure = null;
        var thread = new Thread(() =>
        {
            try
            {
                draw();
            }
            catch (Exception e)
            {
                failure = e;
            }
        })
        {
            IsBackground = true,
        };
        thread.SetApartmentState(ApartmentState.STA);
        thread.Start();
        if (!thread.Join(TimeSpan.FromSeconds(20)))
        {
            Console.WriteLine($"Gallery case {name} skipped: it took more than 20 s.");
        }
        else if (failure is not null)
        {
            Console.WriteLine($"Gallery case {name} skipped: {failure}");
        }
    }

    private static void Shoot(string folder)
    {
        var running = new TransferView(TransferPhase.Running, false, 2, 5, "holiday-photos-final.zip", 37, 100, 4194304, 1, [], 0, false);
        var sent = new TransferView(TransferPhase.Finished, true, 1, 1, "holiday.mp4", 0, 0, 0, 1, [], 0, false);
        var longName = "edgepad-bench-d0121082-l2p-10mb-3-holiday-photos-from-the-long-weekend-final.bin";
        var failed = new TransferView(
            TransferPhase.Finished, true, 1, 1, "holiday.mp4", 0, 0, 0, 0, [new TransferFailed("holiday.mp4", TransferFailure.LinkLost)], 0, false);
        foreach (var (percent, dpi) in new[] { (100, 96), (150, 144) })
        {
            using var toast = new TransferToast
            {
                OnPause = _ => { },
                OnResume = _ => { },
                OnStop = _ => { },
                OnRetry = () => { },
                PhoneName = () => "Pixel 8",
                Target = () => new OpenTarget(Path.GetTempPath(), false),
                Dpi = dpi,
            };
            foreach (var (mode, colours) in new[] { ("light", Palette.Light), ("dark", Palette.Dark) })
            {
                toast.Colours = colours;
                Save(folder, $"toast-{mode}-run-{percent}", toast, running with { Total = 1, Index = 1 });
                Save(folder, $"toast-{mode}-paused-{percent}", toast, running with { Total = 1, Index = 1, Paused = true });
                Save(folder, $"toast-{mode}-starting-{percent}", toast, running with { Total = 1, Index = 1, Sent = 0, BytesPerSecond = 0 });
                Save(folder, $"toast-{mode}-several-run-{percent}", toast, running);
                Save(folder, $"toast-{mode}-received-{percent}", toast, sent with { Sending = false });
            }

            toast.Colours = Palette.Light;
            Save(folder, $"toast-sent-{percent}", toast, sent);
            Save(folder, $"toast-received-{percent}", toast, sent with { Sending = false });
            Save(folder, $"toast-long-{percent}", toast, sent with { Name = longName, Sending = false });
            Save(folder, $"toast-failed-{percent}", toast, failed);
            Save(folder, $"toast-several-{percent}", toast, sent with { Sending = false, Total = 3, Index = 3, Done = 3 });
            var culture = System.Globalization.CultureInfo.CurrentUICulture;
            System.Globalization.CultureInfo.CurrentUICulture = System.Globalization.CultureInfo.GetCultureInfo("de");
            try
            {
                Save(folder, $"toast-german-{percent}", toast, failed with { Failed = [new TransferFailed("holiday.mp4", TransferFailure.Refused)] });
            }
            finally
            {
                System.Globalization.CultureInfo.CurrentUICulture = culture;
            }

        }
    }

    // The For developers window with stub actions: Claude Code and OpenCode connected, the rest not. It is sized to all
    // its content, whatever the runner's screen, then drawn into a bitmap without being shown.
    private static void SaveDevWindow(string folder, string name, Palette palette)
    {
        using var dir = new TempFolder();
        var settings = new IntegrationSettings(Path.Combine(dir.Path, IntegrationSettings.FileName));
        _ = settings.SetFlag(IntegrationSettings.Developer, true);
        _ = settings.SetFlag(IntegrationSettings.Claude, true);
        _ = settings.SetFlag("opencode", true);

        var heard = new DateTimeOffset(DateTime.Today.AddHours(9).AddMinutes(56)).ToUnixTimeSeconds() / 60;
        var actions = new IntegrationActions(
            settings,
            id => new AgentStatus(settings.Flag(id) ? AgentState.Connected : AgentState.NotConnected),
            _ => Task.FromResult(new AgentStatus(AgentState.Connected)),
            _ => Task.FromResult(new AgentStatus(AgentState.NotConnected)),
            () => { },
            _ => heard,
            _ => { },
            _ => { },
            _ => { });
        using var window = new DevelopersWindow(actions, palette);
        window.ShowInFull();
        using var bitmap = window.Render();
        bitmap.Save(System.IO.Path.Combine(folder, name + ".png"), ImageFormat.Png);
    }

    private static void SaveRemoteForm(string folder, string name, Palette palette, bool hasPin, RemoteState state)
    {
        IReadOnlyList<RemotePhoneRow> phones =
        [
            new("00112233445566778899aabbccddeeff", "Pixel 8", DateTimeOffset.Now, Allowed: true),
            new("ffeeddccbbaa99887766554433221100", "Old phone", null, Allowed: false),
        ];
        var actions = new RemoteActions(
            () => phones,
            () => hasPin,
            () => state,
            () => { },
            () => { },
            _ => { },
            _ => { },
            _ => true,
            () => { });
        using var window = new RemoteForm(actions, palette);
        window.ShowInFull();
        using var bitmap = window.Render();
        bitmap.Save(Path.Combine(folder, name + ".png"), ImageFormat.Png);
    }


    private sealed class TempFolder : IDisposable
    {
        private readonly DirectoryInfo directory = Directory.CreateTempSubdirectory("edgepad-gallery-");

        public string Path => directory.FullName;

        public void Dispose() => directory.Delete(recursive: true);
    }

    // The tray menu is built here with stub callbacks and the same strings, icons and grouping as TrayContext; the
    // context itself owns the Bluetooth server and the whole app, so it is not constructed. A submenu is a second
    // TrayMenu, so it is drawn beside its parent at the row's height, as Windows places it.
    private static void SaveTray(string folder)
    {
        using var main = new TrayMenu();
        using var clipboardMenu = new TrayMenu(withHeader: false);
        using var connectionsMenu = new TrayMenu(withHeader: false);
        using var integrationsMenu = new TrayMenu(withHeader: false);
        using var settingsMenu = new TrayMenu(withHeader: false);
        using var camerasMenu = new TrayMenu(withHeader: false);
        var camerasGroup = new MenuRow(Strings.Menu_Group_Cameras, Icons.Camera) { DropDown = camerasMenu };
        camerasMenu.Items.Add(new MenuRow(Strings.Menu_PhoneCamera, Icons.Camera) { Switch = true, Checked = true });
        camerasMenu.Items.Add(new MenuRow(Strings.Camera_Allow, Icons.Camera) { Switch = true });
        camerasMenu.Items.Add(new MenuRow(Strings.Menu_CameraSetup, Icons.Download));
        main.Header.SetStatus(LaptopStatus.Paired("Pixel 8"));

        var clipboardGroup = new MenuRow(Strings.Menu_Group_Clipboard, Icons.Clipboard) { DropDown = clipboardMenu };
        clipboardMenu.Items.Add(new MenuRow(Strings.Menu_ShareClipboard, Icons.Clipboard) { Switch = true, Checked = true });

        var connectionsGroup = new MenuRow(Strings.Menu_Group_Connections, Icons.Wifi) { DropDown = connectionsMenu };
        connectionsMenu.Items.Add(new MenuRow(Strings.Menu_Network, Icons.Wifi) { Switch = true, Checked = true });
        connectionsMenu.Items.Add(new MenuRow(Strings.Menu_Security, Icons.Smartphone) { Hint = "PIN" });
        var integrationsGroup = new MenuRow(Strings.Menu_Group_Integrations, Icons.Plug) { DropDown = integrationsMenu };
        integrationsMenu.Items.Add(new MenuRow(Strings.Menu_Stats, Icons.Stats));
        integrationsMenu.Items.Add(new MenuRow(Strings.Menu_DeveloperMode, Icons.Code) { Switch = true, Checked = true });
        integrationsMenu.Items.Add(new MenuRow(Strings.Menu_ForDevelopers, Icons.Code));
        var settingsRow = new MenuRow(Strings.Menu_Settings, Icons.Settings) { DropDown = settingsMenu };
        settingsMenu.Items.Add(new MenuRow(Strings.Menu_StartWithWindows, Icons.Power) { Switch = true });
        settingsMenu.Items.Add(new MenuRow(Strings.Menu_CheckUpdates, Icons.Download) { Switch = true, Checked = true });
        settingsMenu.Items.Add(new MenuRow(Strings.Menu_OpenLog, Icons.FileText));
        settingsMenu.Items.Add(new MenuRow(Strings.Menu_Documentation, Icons.Docs) { Hint = "getedgepad.com" });

        main.Items.Add(new MenuRow(Strings.Tray_ShowScreen, Icons.Eye));
        main.Items.Add(new MenuRow(Strings.Menu_Send, Icons.Send));
        main.Items.Add(new MenuRow(Strings.Menu_Transfers, Icons.Send));
        main.Items.Add(new MenuRow(Strings.Menu_ClipboardHistory, Icons.Clipboard) { Hint = "Ctrl+Alt+V" });
        main.Items.Add(new MenuRow(Strings.Menu_Macros, Icons.Macro) { Hint = Strings.Menu_MacrosCount.Fill(3, 20) });
        main.Items.Add(new MenuSeparator());
        main.Items.Add(camerasGroup);
        main.Items.Add(clipboardGroup);
        main.Items.Add(new MenuSeparator());
        main.Items.Add(new MenuRow(Strings.Pair_Title, Icons.Smartphone));
        main.Items.Add(connectionsGroup);
        main.Items.Add(new MenuSeparator());
        main.Items.Add(integrationsGroup);
        main.Items.Add(settingsRow);
        main.Items.Add(new MenuSeparator());
        main.Items.Add(new MenuRow(Strings.Menu_Quit, Icons.Close));

        using var mainShot = Shot(main);
        mainShot.Save(Path.Combine(folder, "tray-main.png"), ImageFormat.Png);

        using var subShot = Shot(integrationsMenu);
        const int gap = 4;
        using var both = new Bitmap(mainShot.Width + gap + subShot.Width, mainShot.Height);
        using (var g = Graphics.FromImage(both))
        {
            g.Clear(Color.FromArgb(0x1B, 0x1C, 0x20));
            g.DrawImageUnscaled(mainShot, 0, 0);
            g.DrawImageUnscaled(subShot, mainShot.Width + gap, integrationsGroup.Bounds.Top);
        }

        both.Save(Path.Combine(folder, "tray-integrations.png"), ImageFormat.Png);
    }

    // A drop-down that was never shown has no window yet; making the handle lets it paint into a bitmap.
    private static Bitmap Shot(TrayMenu menu)
    {
        _ = menu.Handle;
        menu.Restyle();
        menu.Size = menu.GetPreferredSize(Size.Empty);
        var bitmap = new Bitmap(menu.Width, menu.Height);
        menu.DrawToBitmap(bitmap, new Rectangle(Point.Empty, menu.Size));
        return bitmap;
    }

    // The overlay's canvas is a private nested class over a DIB, so it is built and drawn directly, then composited
    // over a dark background: the laser is per-pixel alpha and would otherwise be saved on transparent.
    private static void SaveLaser(string folder, string name, int width)
    {
        const int w = 640;
        const int h = 300;
        var stroke = new Stroke(StrokeTool.LaserTrail, new PenStyle(0xFF0000, width, 100));
        const int steps = 12;
        for (var i = 0; i <= steps; i++)
        {
            var t = i / (float)steps;
            var x = (ushort)(65535 * (0.15f + (0.7f * t)));
            var y = (ushort)(65535 * (0.65f - (0.4f * MathF.Sin(t * MathF.PI))));
            stroke.Extend(new NormPoint(x, y), i * 20);
        }

        var now = steps * 20L;
        var frame = LaserFrame.Of(stroke, now, w, h) ?? throw new InvalidOperationException("No laser frame.");
        var canvasType = typeof(AnnotationOverlay).GetNestedType("Canvas", BindingFlags.NonPublic)
            ?? throw new InvalidOperationException("AnnotationOverlay.Canvas is gone.");
        using var canvas = (IDisposable)Activator.CreateInstance(canvasType, new Size(w, h))!;
        canvasType.GetMethod("Draw")!.Invoke(canvas, [Array.Empty<Stroke>(), frame]);
        var layer = (Bitmap)canvasType.GetField("bitmap", BindingFlags.NonPublic | BindingFlags.Instance)!.GetValue(canvas)!;
        using var output = new Bitmap(w, h);
        using (var g = Graphics.FromImage(output))
        {
            g.Clear(Color.FromArgb(0x1B, 0x1C, 0x20));
            g.DrawImageUnscaled(layer, 0, 0);
        }

        output.Save(Path.Combine(folder, name + ".png"), ImageFormat.Png);
    }

    // The toast's window is a private nested class that only Show() builds, and Show() posts to a message loop this test
    // does not run, so the window is built and fed directly.
    private static void Save(string folder, string name, TransferToast toast, TransferView view)
    {
        var type = typeof(TransferToast).GetNestedType("ToastWindow", BindingFlags.NonPublic)
            ?? throw new InvalidOperationException("TransferToast.ToastWindow is gone.");
        using var window = (Form)Activator.CreateInstance(type, toast)!;
        type.GetMethod("Present")!.Invoke(window, [view]);
        Application.DoEvents();
        using var bitmap = new Bitmap(window.Width, window.Height);
        window.DrawToBitmap(bitmap, new Rectangle(Point.Empty, window.Size));
        bitmap.Save(Path.Combine(folder, name + ".png"), ImageFormat.Png);
    }
}
