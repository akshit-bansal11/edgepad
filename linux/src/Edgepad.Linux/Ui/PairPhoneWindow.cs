using System.Globalization;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Threading;
using Edgepad.Injection;
using Edgepad.Net;
using Edgepad.Network;

namespace Edgepad.Ui;

/// <summary>
/// The tray's "Pair a phone": a QR code a phone scans to pair, with the time it still lives and Cancel. One window at a
/// time; asking again puts a new code in the one that is up. It closes on Cancel, the close box, the countdown reaching
/// zero, or a phone using the code, and every close kills the code. The text holds the secret, so it is never logged.
/// UI thread only, except the code's Spent event, which is posted to it.
/// </summary>
internal sealed class PairPhoneWindow
{
    // The picture's side in pixels, to the whole module.
    private const int Side = 270;

    private static PairPhoneWindow? current;

    private readonly QrPairing qr;
    private readonly Action<string?> spent;
    private readonly Window window;
    private readonly QrView view = new();
    private readonly TextBlock clock;
    private readonly DispatcherTimer tick = new() { Interval = TimeSpan.FromMilliseconds(250) };
    private long deadline;
    private bool closed;

    // The phone's input is held while the code is on screen.
    private readonly IDisposable held;

    private PairPhoneWindow(QrPairing qr, string text)
    {
        this.qr = qr;
        var look = Look.Current;
        clock = look.Text("", 14, dim: true);
        clock.VerticalAlignment = VerticalAlignment.Center;
        var cancel = look.Button(LinuxStrings.Common_Cancel);

        var title = look.Text(LinuxStrings.Pair_Title, 18, FontWeight.Bold);
        var header = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
        header.Children.Add(title);
        Grid.SetColumn(clock, 1);
        header.Children.Add(clock);

        view.HorizontalAlignment = HorizontalAlignment.Center;
        var footer = Look.Footer(cancel);
        footer.HorizontalAlignment = HorizontalAlignment.Center;
        var body = new StackPanel { Margin = new Thickness(24), Spacing = 16 };
        body.Children.Add(header);
        body.Children.Add(look.Text(PairingText.Access(qr.PlayerTwoOnly), 14, dim: true));
        body.Children.Add(view);
        body.Children.Add(footer);
        window = look.Dialog(LinuxStrings.Pair_Title, Side + 48, body);

        spent = _ => Dispatcher.UIThread.Post(Close);
        qr.Spent += spent;
        cancel.Click += (_, _) => Close();
        window.Closed += (_, _) => Close();
        tick.Tick += (_, _) => Count();
        Replace(text);
        tick.Start();
        window.Show();
        held = PromptGate.Shared.Open();
    }

    /// <summary>The countdown text, whole seconds as m:ss.</summary>
    internal static string Clock(int seconds) =>
        string.Create(CultureInfo.InvariantCulture, $"{seconds / 60}:{seconds % 60:00}");

    /// <summary>
    /// Shows a new code, or puts the window that is up in front with its code unchanged: a new code while a phone is
    /// mid-pairing would be spent by that phone's proof for the old one. Call on the UI thread.
    /// </summary>
    public static void Open(NetworkServer network)
    {
        if (current is { } shown)
        {
            shown.window.Activate();
            return;
        }

        var text = network.NewQrText();
        if (text is null)
        {
            Log.Write("Pair a phone: no code, since the network is not listening or has no address.");
            _ = Dialogs.Inform(null, LinuxStrings.Pair_NoAddress);
            return;
        }

        current = new PairPhoneWindow(network.Qr, text);
    }

    /// <summary>Closes the window if one is up, killing its code: Pair with a QR code was turned off. UI thread only.</summary>
    public static void CloseShown() => current?.Close();

    private void Replace(string text)
    {
        view.Set(QrMatrix.Of(text));
        deadline = Environment.TickCount64 + (long)QrPairing.Lifetime.TotalMilliseconds;
        Count();
    }

    private void Count()
    {
        var left = PairingPrompt.SecondsLeft(deadline, Environment.TickCount64);
        clock.Text = Clock(left);
        if (left == 0)
        {
            Close();
        }
    }

    private void Close()
    {
        if (closed)
        {
            return;
        }

        closed = true;
        held?.Dispose();
        tick.Stop();
        qr.Spent -= spent;
        qr.Withdraw();
        current = null;
        try
        {
            window.Close();
        }
        catch (InvalidOperationException e)
        {
            Log.Write($"The Pair a phone window was already closed: {e.Message}");
        }
    }

    /// <summary>Black squares on white, one whole number of pixels each, no smoothing; the quiet zone is in the matrix.</summary>
    private sealed class QrView : Control
    {
        private bool[][] modules = [];

        private int Module => modules.Length == 0 ? 1 : Math.Max(1, Side / modules.Length);

        public void Set(bool[][] next)
        {
            modules = next;
            InvalidateMeasure();
            InvalidateVisual();
        }

        protected override Size MeasureOverride(Size availableSize)
        {
            var side = modules.Length * Module;
            return new Size(side, side);
        }

        public override void Render(DrawingContext context)
        {
            var step = Module;
            context.DrawRectangle(Brushes.White, null, new Rect(0, 0, modules.Length * step, modules.Length * step));
            for (var y = 0; y < modules.Length; y++)
            {
                for (var x = 0; x < modules[y].Length; x++)
                {
                    if (modules[y][x])
                    {
                        context.DrawRectangle(Brushes.Black, null, new Rect(x * step, y * step, step, step));
                    }
                }
            }
        }
    }
}
