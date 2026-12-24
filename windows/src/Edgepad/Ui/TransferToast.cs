using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.Globalization;
using Edgepad.Controls;
using Edgepad.Transfer;

namespace Edgepad.Ui;

/// <summary>
/// The words of a transfer card, with no window behind them, so a table can pin every phase and every failure. Everything
/// comes from <see cref="Strings"/>; nothing here is a literal a translator could not reach.
/// </summary>
internal static class ToastText
{
    /// <summary>The share moved so far, 0-100: of the batch when it is one, else of the file.</summary>
    public static int Percent(TransferView view) => view.Percent;

    /// <summary>"Sending to Pixel 8" while one file runs, the folder's name or "N files" while several do; what a finished batch came to otherwise. Names are whole unless the card asks for <paramref name="nameMax"/>.</summary>
    public static string Title(TransferView view, string phone, int nameMax = int.MaxValue)
    {
        if (view.Phase == TransferPhase.Running)
        {
            if (view.Cancelling)
            {
                return Strings.Xfer_Cancelling;
            }

            if (view.Folder.Length > 0)
            {
                return FileNames.Middle(view.Folder, nameMax);
            }

            return view.Several
                ? Strings.Xfer_Files.Fill(view.Total.ToString("N0", CultureInfo.CurrentCulture))
                : (view.Sending ? Strings.Xfer_PanelSending : Strings.Xfer_PanelReceiving).Fill(phone);
        }

        var failed = view.Failed.Count;
        if (failed == 0)
        {
            if (view.Done == 1)
            {
                return (view.Sending ? Strings.Xfer_SentOne : Strings.Balloon_FileReceived).Fill(FileNames.Middle(view.Name, nameMax));
            }

            return (view.Sending ? Strings.Xfer_SentMany : Strings.Xfer_ReceivedMany).Fill(view.Done);
        }

        if (view.Done > 0)
        {
            return (view.Sending ? Strings.Xfer_SentSome : Strings.Xfer_ReceivedSome).Fill(view.Done, view.Done + failed);
        }

        return failed == 1
            ? Strings.Xfer_FailedOne.Fill(FileNames.Middle(view.Failed[0].Name, nameMax))
            : Strings.Xfer_FailedMany.Fill(failed);
    }

    /// <summary>
    /// "file · 2 of 5 · 4.2 MB/s" while it runs: the count only when the batch has more than one file (receiving has no total,
    /// so its running index stands in), the speed only once the meter has one. A hold says so instead. A failure says "Not sent: why".
    /// </summary>
    public static string Subtitle(TransferView view, int nameMax = int.MaxValue)
    {
        if (view.Phase == TransferPhase.Running)
        {
            var file = FileNames.Middle(view.Name, nameMax);
            if (view.Paused)
            {
                return Strings.Xfer_PanelHeld.Fill(file);
            }

            var total = Math.Max(view.Total, view.Index);
            var speed = view.BytesPerSecond > 0 ? ByteSize.Format((ulong)view.BytesPerSecond) : null;
            var at = view.Index.ToString("N0", CultureInfo.CurrentCulture);
            var of = total.ToString("N0", CultureInfo.CurrentCulture);
            return (total > 1, speed) switch
            {
                (true, { } rate) => Strings.Xfer_PanelDetail.Fill(file, at, of, rate),
                (true, null) => Strings.Xfer_PanelCount.Fill(file, at, of),
                (false, { } rate) => Strings.Xfer_PanelSpeed.Fill(file, rate),
                _ => file,
            };
        }

        if (view.Failed.Count > 0)
        {
            return (view.Sending ? Strings.Xfer_NotSent : Strings.Xfer_NotReceived).Fill(Reason(view.Failed[^1].Why));
        }

        return view.Skipped > 0 ? Strings.Xfer_SkippedNote.Fill(view.Skipped) : string.Empty;
    }

    /// <summary>The card's first line: the file, or the folder, or "N files". The sentence with the outcome is for the screen reader.</summary>
    public static string Name(TransferView view, int nameMax = int.MaxValue)
    {
        if (view.Folder.Length > 0)
        {
            return FileNames.Middle(view.Folder, nameMax);
        }

        var running = view.Phase == TransferPhase.Running;
        var total = running ? view.Total : view.Done + view.Failed.Count;
        if (running ? view.Several : total > 1)
        {
            return Strings.Xfer_Files.Fill(total.ToString("N0", CultureInfo.CurrentCulture));
        }

        return FileNames.Middle(!running && view.Done == 0 && view.Failed.Count == 1 ? view.Failed[0].Name : view.Name, nameMax);
    }

    /// <summary>The card's other line: how far it is, or what became of it.</summary>
    public static string Status(TransferView view, int nameMax = int.MaxValue)
    {
        if (view.Phase == TransferPhase.Running)
        {
            if (view.Cancelling)
            {
                return Strings.Xfer_Cancelling;
            }

            // Several files: the one moving is named here, with its count.
            if (view.Several || view.Size <= 0)
            {
                return Subtitle(view, nameMax);
            }

            var sent = ByteSize.Format((ulong)view.Sent);
            var size = ByteSize.Format((ulong)view.Size);
            if (view.Paused)
            {
                return Strings.Xfer_BytesPaused.Fill(sent, size);
            }

            return view.BytesPerSecond > 0
                ? Strings.Xfer_BytesSpeed.Fill(sent, size, ByteSize.Format((ulong)view.BytesPerSecond))
                : Strings.Xfer_Bytes.Fill(sent, size);
        }

        if (view.Failed.Count > 0)
        {
            return view.Done > 0 ? $"{Title(view, string.Empty)}. {Subtitle(view)}" : Subtitle(view);
        }

        var word = view.Sending ? Strings.Xfer_Sent : Strings.Xfer_Received;
        return view.Skipped > 0 ? $"{word} · {Subtitle(view)}" : word;
    }

    public static string Reason(TransferFailure why) => why switch
    {
        TransferFailure.Refused => Strings.Xfer_WhyRefused,
        TransferFailure.Damaged => Strings.Xfer_WhyDamaged,
        TransferFailure.WriteFailed => Strings.Xfer_WhyWrite,
        TransferFailure.Busy => Strings.Xfer_WhyBusy,
        TransferFailure.TimedOut => Strings.Xfer_WhyTimeout,
        TransferFailure.LinkLost => Strings.Xfer_WhyLost,
        TransferFailure.Unreadable => Strings.Xfer_WhyUnreadable,
        TransferFailure.Cancelled or TransferFailure.Stopped => Strings.Xfer_WhyCancelled,
        _ => Strings.Xfer_WhySkipped,
    };
}

/// <summary>Which of the card's three buttons a view offers. Close is always there; Pause and Stop only while a batch runs and is not already stopping.</summary>
internal readonly record struct ToastButtons(bool Pause, bool Stop, bool Close)
{
    public static ToastButtons Of(TransferView view)
    {
        var live = view.Phase == TransferPhase.Running && !view.Cancelling;
        return new ToastButtons(live, live, view.Phase != TransferPhase.Idle);
    }
}

/// <summary>What keeps a finished card from hiding itself.</summary>
internal enum ToastHeld { No, Pointer, Focus }

/// <summary>
/// Whether a finished card stays. A pointer that only rests where the card appeared holds nothing: it has to have moved over
/// the card since the result appeared, and lets go <see cref="PointerMs"/> after its last movement. The keyboard holds it
/// while the card is the active window. Pure.
/// </summary>
internal static class ToastHold
{
    public const int PointerMs = 30_000;

    /// <summary>The time to hide at from now on: <paramref name="hideAt"/>, or <paramref name="linger"/> from now while held.</summary>
    public static (long HideAt, ToastHeld Held) Step(long now, long hideAt, bool inside, long? movedAt, bool active, int linger)
    {
        var held = active ? ToastHeld.Focus
            : inside && movedAt is { } at && now - at <= PointerMs ? ToastHeld.Pointer
            : ToastHeld.No;
        return (held == ToastHeld.No ? hideAt : now + linger, held);
    }

    /// <summary>
    /// The control the ring is on, -1 for none: only a card that is the foreground window has one. A card that never
    /// takes focus can still be its thread's active window and be told it was activated.
    /// </summary>
    public static int Focus(int focused, bool foreground, int slots) =>
        !foreground || slots == 0 ? -1 : Math.Max(focused, 0);
}

/// <summary>Where a card's rows go, in pixels at its own DPI. Pure: the widths of text come from the caller's measure.</summary>
internal readonly record struct ToastLayout(int Height, int TitleTop, int SubtitleTop, int BarTop, int LinkTop, int LineHeight)
{
    private const int Pad = 14;
    private const int ButtonSize = 32;
    private const int Rows = 2;
    private const int ShortestName = 8;

    /// <summary>The row a text link is drawn in; a click is taken <see cref="LinkReach"/> above and below it, 24 in all.</summary>
    public const int LinkHeight = 20;
    public const int LinkReach = 2;

    /// <summary>
    /// The name, then on a running card the bar, then the status with its links beside it, or on a row of their own where they do
    /// not fit (<paramref name="ownRow"/>). A row with nothing in it takes no height, and the padding above and below is the same.
    /// </summary>
    public static ToastLayout Of(int dpi, bool running, bool links, bool ownRow, int titleRows, int titleLine, int lineRows, int lineHeight)
    {
        int S(int v) => Theme.Scale(v, dpi);
        var title = titleRows * titleLine;

        // Beside the status a link makes its row as tall as a link.
        var row = links && !ownRow && lineRows == 1 ? Math.Max(lineHeight, S(LinkHeight)) : lineHeight;
        var line = lineRows * row;
        var extra = links && ownRow ? S(LinkHeight) : 0;
        if (running)
        {
            // Close is centred on the title's first row, so it can end below the title.
            var bar = Math.Max(S(Pad) + title, S(Pad) + ((titleLine + S(ButtonSize)) / 2)) + S(2);
            var status = bar + S(TransferToast.BarHeight) + S(6);
            return new ToastLayout(status + line + extra + S(Pad), S(Pad), status, bar, ownRow ? status + line : status, row);
        }

        // The mark and Close are as tall as a button, so a shorter block of text is centred beside them.
        var block = title + line + extra;
        var height = Math.Max(block, S(ButtonSize)) + (2 * S(Pad));
        var top = (height - block) / 2;
        return new ToastLayout(height, top, top + title, 0, ownRow ? top + title + line : top + title, row);
    }

    /// <summary><paramref name="text"/> in rows of at most <paramref name="width"/>: broken at a space, else inside the word.</summary>
    public static List<string> Wrap(string text, int width, Func<string, int> measure)
    {
        var rows = new List<string>();
        var rest = text;
        while (rest.Length > 1 && measure(rest) > width)
        {
            var cut = 1;
            while (cut < rest.Length - 1 && measure(rest[..(cut + 1)]) <= width)
            {
                cut++;
            }

            var space = rest.LastIndexOf(' ', cut);
            if (space > cut / 2)
            {
                cut = space;
            }
            else if (char.IsHighSurrogate(rest[cut - 1]))
            {
                cut = cut > 1 ? cut - 1 : 2;
            }

            rows.Add(rest[..cut].TrimEnd());
            rest = rest[cut..].TrimStart();
        }

        if (rest.Length > 0)
        {
            rows.Add(rest);
        }

        return rows;
    }

    /// <summary>
    /// <see cref="Wrap"/>, with the name in the text shortened in its middle only when the whole takes more than two rows.
    /// Words with no name to give up keep every row, so a failure's reason is read in full.
    /// </summary>
    public static List<string> Fit(Func<int, string> compose, int nameLength, int width, Func<string, int> measure)
    {
        var rows = Wrap(compose(int.MaxValue), width, measure);
        for (var max = nameLength - 1; rows.Count > Rows && max >= ShortestName; max--)
        {
            rows = Wrap(compose(max), width, measure);
        }

        return rows;
    }
}

/// <summary>
/// The progress and result of a batch of transfers, as a card in the corner of the screen: app mark, "Sending to Pixel 8", the
/// file line, a 4 px bar, and three icon buttons (Pause or Resume, Stop, Close). It does not take focus from what the owner is
/// doing, is not in Alt-Tab or the taskbar, and sits above the taskbar. Close only hides it while a batch runs; the tray's
/// Transfers row brings it back (<see cref="Reveal"/>). Same lifecycle as <see cref="LevelOverlay"/>: <see cref="Show"/> may be
/// called from any thread (it only posts, so it is safe from inside the feed's event), the window is built once on the UI
/// thread, repainted, rebuilt after a throw, and given up on after three throws in a row.
/// </summary>
internal sealed class TransferToast : IDisposable
{
    // Measurements at 96 dpi.
    internal const int CardWidth = 420;
    internal const int BarHeight = 4;

    private const int MaxFailures = 3;

    private readonly SynchronizationContext ui;
    private ToastWindow? window;
    private int failures;
    private volatile bool stopped;
    private TransferView? latest;
    private int posted;

    public TransferToast() => ui = SynchronizationContext.Current ?? new WindowsFormsSynchronizationContext();

    /// <summary>Pause was pressed; the argument is whether the batch is a send. Set before the first <see cref="Show"/>; read on the UI thread.</summary>
    public Action<bool>? OnPause { get; set; }

    public Action<bool>? OnResume { get; set; }

    /// <summary>Stop was pressed, for a send or a receive alike.</summary>
    public Action<bool>? OnStop { get; set; }

    public Action? OnRetry { get; set; }

    public Action? OnClose { get; set; }

    /// <summary>What a finished receive's "Open folder" shows; null when there is nothing.</summary>
    public Func<OpenTarget?> Target { get; set; } = static () => null;

    /// <summary>The phone's name as the owner knows it, for the title. UI thread.</summary>
    public Func<string> PhoneName { get; set; } = static () => string.Empty;

    /// <summary>The owner's Show file transfer notifications switch. UI thread.</summary>
    public Func<bool> Notices { get; set; } = static () => true;

    /// <summary>The DPI to lay out at in place of the screen's, so the design gallery can draw a card at 150%.</summary>
    internal int? Dpi { get; set; }

    /// <summary>True once the toast has given up; the caller then falls back to a balloon.</summary>
    public bool Stopped => stopped;

    /// <summary>Newest view wins; any thread. Does nothing but post, so it may be called under the feed's lock.</summary>
    public void Show(TransferView view)
    {
        if (stopped)
        {
            return;
        }

        Volatile.Write(ref latest, view);
        if (Interlocked.Exchange(ref posted, 1) == 0)
        {
            ui.Post(_ => Drain(), null);
        }
    }

    /// <summary>Brings back a card the owner closed while its batch still runs. UI thread.</summary>
    public void Reveal() => window?.Reveal();

    /// <summary>Whether there is a card for <see cref="Reveal"/> to show: a batch running, or a result still up.</summary>
    public bool CanReveal => window?.Built == true;

    private void Drain()
    {
        Interlocked.Exchange(ref posted, 0);
        if (Volatile.Read(ref latest) is { } view)
        {
            Present(view);
        }
    }

    private void Present(TransferView view)
    {
        if (stopped)
        {
            return;
        }

        try
        {
            window ??= new ToastWindow(this);
            window.Present(view);
            failures = 0;
        }
        catch (Exception e)
        {
            var broken = window;
            window = null;
            broken?.Dispose();
            if (++failures < MaxFailures)
            {
                Log.Write($"Transfer toast failed, rebuilding it: {e.Message}");
            }
            else
            {
                Log.Write($"Transfer toast disabled after {MaxFailures} failures in a row: {e}");
                stopped = true;
            }
        }
    }

    public void Dispose()
    {
        stopped = true;
        if (window is null)
        {
            return;
        }

        if (window.InvokeRequired)
        {
            var open = window;
            open.BeginInvoke(() => open.Dispose());
        }
        else
        {
            window.Dispose();
        }

        window = null;
    }

    private enum Mode { Running, Done, Failed }

    private enum Button { Pause, Stop, Close }

    private sealed class ToastWindow : Form
    {
        private const int WsExToolWindow = 0x00000080;
        private const int WsExNoActivate = 0x08000000;
        private const int Corner = 12;
        private const int EdgeMargin = 16;
        private const int Pad = 14;
        private const int LogoLeft = 16;
        private const int LogoSize = 32;
        private const int TextLeft = 60;
        private const int ButtonSize = 32;
        private const int ButtonGap = 2;
        private const int ButtonRight = 10;
        private const int ButtonRadius = 6;
        private const int HideAfterMs = 4000;
        private const string Separator = " · ";

        // Longer when there is something to press.
        private const int HideWithLinkMs = 8000;

        private const TextFormatFlags Line =
            TextFormatFlags.NoPadding | TextFormatFlags.SingleLine | TextFormatFlags.EndEllipsis | TextFormatFlags.NoPrefix | TextFormatFlags.VerticalCenter;

        // The exe's own icon, the app mark; null (the file glyph stands in) where the shell cannot give one.
        private static readonly Lazy<Bitmap?> Mark = new(LoadMark);

        private readonly TransferToast owner;

        // One timer, started only while a finished toast waits to hide itself; stopped the moment it hides.
        private readonly System.Windows.Forms.Timer clock = new() { Interval = 25 };

        private Palette palette = Palette.Current;
        private TransferView view = TransferView.Idle;
        private Mode mode;
        private bool built;

        public bool Built => built;

        private bool cancelClicked;
        private bool userHidden;
        private long hideAt;
        // The words as laid out, and where: worked out by Relayout, drawn by OnPaint.
        private List<string> titleRows = [];
        private List<string> lineRows = [];
        private ToastLayout layout;
        private int titleWidth;
        private int lineWidth;
        private int titleHeight;
        private int lineHeight;

        // A running card only grows within its batch, so the speed changing does not move it up and down.
        private int mostTitleRows;
        private int mostLineRows;

        // While a result waits to hide: when it appeared, where the pointer last was, and when it last moved over the card.
        private long shownAt;
        private Point pointer;
        private long? movedAt;
        private bool heldLogged;
        private int hot = -1;
        private int focused = -1;
        private (Mode, int, int, bool, bool, int, int)? announced;

        // Hit areas in client coordinates, laid out with the card, in Tab order; only what the view offers.
        private readonly List<(Button Kind, Rectangle Area)> buttons = [];
        // The text links under a result: Try again, Open folder.
        private readonly List<(string Text, Rectangle Area, Action Go)> links = [];

        public ToastWindow(TransferToast owner)
        {
            this.owner = owner;
            FormBorderStyle = FormBorderStyle.None;
            StartPosition = FormStartPosition.Manual;
            ShowInTaskbar = false;
            TopMost = true;
            DoubleBuffered = true;
            AutoScaleMode = AutoScaleMode.None;
            KeyPreview = true;
            RightToLeft = Theme.Direction;
            AccessibleRole = AccessibleRole.Alert;
            clock.Tick += OnTick;
        }

        // The toast is clickable (the buttons, Try again) but must never take the foreground from what the owner is doing.
        protected override CreateParams CreateParams
        {
            get
            {
                var parameters = base.CreateParams;
                parameters.ExStyle |= WsExNoActivate | WsExToolWindow;
                return parameters;
            }
        }

        protected override bool ShowWithoutActivation => true;

        protected override AccessibleObject CreateAccessibilityInstance() => new CardAccessible(this);

        private static Bitmap? LoadMark()
        {
            try
            {
                if (Environment.ProcessPath is { } exe && Icon.ExtractAssociatedIcon(exe) is { } icon)
                {
                    using (icon)
                    {
                        return icon.ToBitmap();
                    }
                }
            }
            catch (Exception e) when (e is ArgumentException or IOException or System.ComponentModel.Win32Exception)
            {
                Log.Write($"Transfer card mark not read: {e.Message}");
            }

            return null;
        }

        public void Present(TransferView next)
        {
            if (next.Phase == TransferPhase.Idle)
            {
                Dismiss();
                return;
            }

            var on = owner.Notices();
            if (next.Phase == TransferPhase.Finished && !TransferNotice.Shows(next, on, cancelClicked))
            {
                Dismiss();
                owner.OnClose?.Invoke();
                return;
            }

            if (next.Phase != TransferPhase.Running)
            {
                cancelClicked = false;
            }
            else if (cancelClicked)
            {
                next = next with { Cancelling = true };
            }

            var was = built ? mode : (Mode?)null;
            view = next;
            mode = next.Phase == TransferPhase.Running ? Mode.Running : next.Failed.Count == 0 ? Mode.Done : Mode.Failed;

            if (was != Mode.Running)
            {
                mostTitleRows = mostLineRows = 0;
            }

            // A closed card stays closed until its batch is over (the result shows) or the tray asks for it. With the switch
            // off a batch starts closed.
            if (mode != Mode.Running || was != Mode.Running)
            {
                userHidden = mode == Mode.Running && !TransferNotice.Shows(next, on, stoppedHere: false);
            }

            var current = Palette.Current;
            if (was != mode || current != palette || !built)
            {
                palette = current;
                BackColor = palette.Card;
                built = true;
            }

            Relayout();
            if (userHidden)
            {
                if (Visible)
                {
                    Hide();
                }

                return;
            }

            if (!Visible)
            {
                Opacity = 1;
                Show();
            }

            Opacity = 1;
            if (mode == Mode.Done)
            {
                if (was != mode)
                {
                    shownAt = Environment.TickCount64;
                    hideAt = shownAt + (links.Count > 0 ? HideWithLinkMs : HideAfterMs);
                    pointer = Cursor.Position;
                    movedAt = null;
                    heldLogged = false;
                }

                clock.Start();
            }
            else
            {
                clock.Stop();
            }

            Announce();
            Invalidate();
        }

        /// <summary>
        /// Shows the card, closed or not, and asks for the keyboard so Tab, Enter and Space work on it: a result's links
        /// have no other way in from the keyboard.
        /// </summary>
        public void Reveal()
        {
            if (!built)
            {
                return;
            }

            userHidden = false;
            Relayout();
            Opacity = 1;
            if (!Visible)
            {
                Show();
            }

            Activate();
            // A card that is already its thread's active window is not told it was activated again.
            SyncFocus();
            Announce();
            Invalidate();
        }

        private void Dismiss()
        {
            clock.Stop();
            built = false;
            cancelClicked = false;
            userHidden = false;
            focused = -1;
            if (Visible)
            {
                Hide();
            }
        }

        private int CardDpi => owner.Dpi ?? DeviceDpi;

        private int LinkAt(Point where)
        {
            var reach = Theme.Scale(ToastLayout.LinkReach, CardDpi);
            return links.FindIndex(link => Rectangle.Inflate(link.Area, 0, reach).Contains(where));
        }

        private void Relayout()
        {
            var dpi = CardDpi;
            var target = mode != Mode.Running && !view.Sending && view.Done > 0 ? owner.Target() : null;
            var retry = mode == Mode.Failed && view.Sending ? owner.OnRetry : null;
            var width = Theme.Scale(CardWidth, dpi);
            var box = Theme.Scale(ButtonSize, dpi);
            var gap = Theme.Scale(ButtonGap, dpi);
            var wants = ToastButtons.Of(view);

            // Built from the trailing edge in: Close, then Stop, then Pause, so Tab runs Pause, Stop, Close.
            var kinds = new List<Button>(3);
            if (wants.Pause)
            {
                kinds.Add(Button.Pause);
            }

            if (wants.Stop)
            {
                kinds.Add(Button.Stop);
            }

            if (wants.Close)
            {
                kinds.Add(Button.Close);
            }

            // Only Close is an icon, beside the name; Pause and Stop are words beside the status.
            var x = width - Theme.Scale(ButtonRight, dpi) - box;
            titleWidth = Math.Max(0, x - Theme.Scale(8, dpi) - Theme.Scale(TextLeft, dpi));
            lineWidth = mode == Mode.Running ? width - Theme.Scale(TextLeft, dpi) - Theme.Scale(LogoLeft, dpi) : titleWidth;
            MeasureRows(dpi);

            var linkFont = Theme.Font(Theme.Scale(12, dpi), Weight.Bold);
            var between = Theme.Scale(16, dpi);
            var words = new List<(string Text, Button? Kind, Action? Go)>(2);
            foreach (var kind in kinds)
            {
                if (kind != Button.Close)
                {
                    words.Add((NameOf(kind), kind, null));
                }
            }

            if (retry is not null)
            {
                words.Add((Strings.Xfer_Retry, null, retry));
            }

            if (target is { } open)
            {
                words.Add((Strings.Xfer_OpenFolder, null, () => FolderOpener.Open(open)));
            }

            var wides = words.ConvertAll(word => LinkWidth(word.Text, linkFont));
            var wordsWidth = words.Count == 0 ? 0 : wides.Sum() + ((words.Count - 1) * between);
            var statusWidth = lineRows.Count == 1
                ? TextRenderer.MeasureText(lineRows[0] + Separator, LineFont(dpi), new Size(int.MaxValue, int.MaxValue), Line | Theme.Start).Width
                : int.MaxValue;
            var ownRow = words.Count > 0 && (lineRows.Count > 1 || statusWidth + wordsWidth > lineWidth);
            if (words.Count > 0 && !ownRow && mode != Mode.Running)
            {
                lineRows[0] += Separator;
            }

            layout = ToastLayout.Of(dpi, mode == Mode.Running, words.Count > 0, ownRow, mostTitleRows, titleHeight, mostLineRows, lineHeight);
            var height = layout.Height;
            var size = new Size(width, height);

            // The primary screen's work area: above the taskbar, in the bottom-right corner.
            var work = Screen.PrimaryScreen?.WorkingArea ?? SystemInformation.WorkingArea;
            var margin = Theme.Scale(EdgeMargin, dpi);
            var where = new Rectangle(new Point(work.Right - size.Width - margin, work.Bottom - size.Height - margin), size);
            var all = new Rectangle(Point.Empty, size);

            // Centred on the title's first row, which on a one-line card is the card's middle.
            var top = layout.TitleTop + ((titleHeight - box) / 2);
            buttons.Clear();
            links.Clear();
            var left = Theme.Scale(TextLeft, dpi);

            // A running card's words end at the trailing edge of the bar; a result's follow what became of it.
            var at = ownRow ? left
                : mode == Mode.Running ? width - Theme.Scale(LogoLeft, dpi) - wordsWidth
                : left + statusWidth;
            var tall = ownRow ? Theme.Scale(ToastLayout.LinkHeight, dpi) : layout.LineHeight;
            for (var i = 0; i < words.Count; i++)
            {
                var area = Theme.Flip(new Rectangle(at, layout.LinkTop, wides[i], tall), all);
                if (words[i].Kind is { } kind)
                {
                    buttons.Add((kind, area));
                }
                else
                {
                    links.Add((words[i].Text, area, words[i].Go!));
                }

                at += wides[i] + between;
            }

            // Close last, so Tab runs Pause, Stop, Close.
            buttons.Add((Button.Close, Theme.Flip(new Rectangle(x, top, box, box), all)));

            if (focused >= FocusSlots)
            {
                focused = FocusSlots - 1;
            }

            if (Bounds != where)
            {
                Bounds = where;
                using var shape = Theme.Rounded(new RectangleF(0, 0, size.Width, size.Height), Theme.Scale(Corner, dpi));
                Region = new Region(shape);
            }
        }

        // An empty proposed size would let EndEllipsis measure the text as already cut to "O...".
        private static int LinkWidth(string text, Font font) => TextRenderer.MeasureText(
            text, font, new Size(int.MaxValue, int.MaxValue), Line | TextFormatFlags.NoClipping).Width;

        private static Font TitleFont(int dpi) => Theme.Font(Theme.Scale(14, dpi), Weight.Bold);

        private static Font LineFont(int dpi) => Theme.Font(Theme.Scale(12, dpi), Weight.Regular);

        // Measured with the flags the rows are drawn with.
        private void MeasureRows(int dpi)
        {
            var most = Math.Max(view.Name.Length, view.Folder.Length);
            if (view.Failed.Count > 0)
            {
                most = Math.Max(most, view.Failed[0].Name.Length);
            }

            List<string> Rows(Func<int, string> compose, Font font, int width, int lowest, out int tall)
            {
                Size Measure(string text) => TextRenderer.MeasureText(text, font, new Size(int.MaxValue, int.MaxValue), Line | Theme.Start);
                tall = Math.Max(Theme.Scale(lowest, dpi), Measure("Ag").Height);
                return ToastLayout.Fit(compose, most, width, text => Measure(text).Width);
            }

            titleRows = Rows(max => ToastText.Name(view, max), TitleFont(dpi), titleWidth, 20, out titleHeight);
            lineRows = Rows(max => ToastText.Status(view, max), LineFont(dpi), lineWidth, 16, out lineHeight);
            var running = mode == Mode.Running;
            mostTitleRows = running ? Math.Max(mostTitleRows, titleRows.Count) : titleRows.Count;
            mostLineRows = running ? Math.Max(mostLineRows, lineRows.Count) : lineRows.Count;
        }

        private string NameOf(Button kind) => kind switch
        {
            Button.Pause => view.Paused ? Strings.Xfer_Resume : Strings.Xfer_Pause,
            Button.Stop => Strings.Xfer_Stop,
            _ => Strings.Xfer_Close,
        };

        private void Announce()
        {
            var key = (mode, view.Failed.Count, view.Done, view.Cancelling, view.Paused, view.Index, ToastText.Percent(view) / 10);
            if (key == announced)
            {
                return;
            }

            announced = key;
            AccessibleName = ToastText.Title(view, owner.PhoneName()) + ". " + ToastText.Subtitle(view);
            AccessibilityNotifyClients(AccessibleEvents.NameChange, -1);
        }

        private void OnTick(object? sender, EventArgs e)
        {
            var now = Environment.TickCount64;
            var at = Cursor.Position;
            var inside = Bounds.Contains(at);
            if (at != pointer)
            {
                pointer = at;
                movedAt = inside ? now : movedAt;
            }

            (hideAt, var held) = ToastHold.Step(now, hideAt, inside, movedAt, ActiveForm == this, HideAfterMs);
            if (held != ToastHeld.No)
            {
                if (!heldLogged && now - shownAt >= ToastHold.PointerMs)
                {
                    heldLogged = true;
                    Log.Write($"Transfer card held open past 30 s: {(held == ToastHeld.Pointer ? "pointer" : "focus")}");
                }

                Opacity = 1;
                return;
            }

            var left = hideAt - now;
            if (left <= 0)
            {
                Dismiss();
                Opacity = 1;
                return;
            }

            var fade = Theme.Motion.Reveal;
            if (left < fade)
            {
                Opacity = 1 - Progress.Leaving(fade - left, fade);
            }
        }

        private int ButtonAt(Point where)
        {
            for (var i = 0; i < buttons.Count; i++)
            {
                if (buttons[i].Area.Contains(where))
                {
                    return i;
                }
            }

            return -1;
        }

        protected override void OnMouseMove(MouseEventArgs e)
        {
            base.OnMouseMove(e);
            var over = ButtonAt(e.Location);
            Cursor = over >= 0 || LinkAt(e.Location) >= 0 ? Cursors.Hand : Cursors.Default;
            if (over != hot)
            {
                hot = over;
                Invalidate();
            }
        }

        protected override void OnMouseLeave(EventArgs e)
        {
            base.OnMouseLeave(e);
            if (hot >= 0)
            {
                hot = -1;
                Invalidate();
            }
        }

        protected override void OnMouseUp(MouseEventArgs e)
        {
            base.OnMouseUp(e);
            if (e.Button != MouseButtons.Left)
            {
                return;
            }

            if (ButtonAt(e.Location) is var index and >= 0)
            {
                Press(index);
            }
            else if (LinkAt(e.Location) is var link and >= 0)
            {
                links[link].Go();
            }
        }

        // Where the keyboard can stop: each button, then each link, so none is a mouse-only control.
        private int FocusSlots => buttons.Count + links.Count;

        /// <summary>What a button does. Pause toggles, Stop works for sends and receives, Close only hides a running card.</summary>
        private void Press(int index)
        {
            if (index >= buttons.Count && index < FocusSlots)
            {
                links[index - buttons.Count].Go();
                return;
            }

            if (index < 0 || index >= buttons.Count)
            {
                return;
            }

            switch (buttons[index].Kind)
            {
                case Button.Pause when view.Paused:
                    owner.OnResume?.Invoke(view.Sending);
                    break;
                case Button.Pause:
                    owner.OnPause?.Invoke(view.Sending);
                    break;
                case Button.Stop:
                    cancelClicked = true;
                    view = view with { Cancelling = true };
                    owner.OnStop?.Invoke(view.Sending);
                    Relayout();
                    Announce();
                    Invalidate();
                    break;
                default:
                    if (mode == Mode.Running)
                    {
                        userHidden = true;
                        clock.Stop();
                        Hide();
                    }
                    else if (mode == Mode.Failed)
                    {
                        owner.OnClose?.Invoke();
                    }
                    else
                    {
                        Dismiss();
                    }

                    break;
            }
        }

        // Keys only reach the card while it is the active window, which the tray's Transfers row asks for.
        protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
        {
            if (FocusSlots == 0)
            {
                return base.ProcessCmdKey(ref msg, keyData);
            }

            switch (keyData)
            {
                case Keys.Tab:
                    focused = (focused + 1) % FocusSlots;
                    Invalidate();
                    return true;
                case Keys.Tab | Keys.Shift:
                    focused = focused <= 0 ? FocusSlots - 1 : focused - 1;
                    Invalidate();
                    return true;
                case Keys.Enter or Keys.Space when focused >= 0:
                    Press(focused);
                    return true;
                default:
                    return base.ProcessCmdKey(ref msg, keyData);
            }
        }

        protected override void OnActivated(EventArgs e)
        {
            base.OnActivated(e);
            SyncFocus();
        }

        // ActiveForm is the foreground window's form (GetForegroundWindow), not the thread's active one.
        private void SyncFocus()
        {
            var next = ToastHold.Focus(focused, ActiveForm == this, FocusSlots);
            if (next != focused)
            {
                focused = next;
                Invalidate();
            }
        }

        protected override void OnDeactivate(EventArgs e)
        {
            base.OnDeactivate(e);
            if (focused >= 0)
            {
                focused = -1;
                Invalidate();
            }
        }

        protected override void OnDpiChanged(DpiChangedEventArgs e)
        {
            base.OnDpiChanged(e);
            if (built)
            {
                Relayout();
                Invalidate();
            }
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            base.OnPaint(e);
            var g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.TextRenderingHint = TextRenderingHint.AntiAliasGridFit;

            var dpi = CardDpi;
            var all = ClientRectangle;
            using (var hairline = new Pen(palette.Hairline))
            using (var outline = Theme.Rounded(new RectangleF(0, 0, Width - 1, Height - 1), Theme.Scale(Corner, dpi)))
            {
                g.DrawPath(hairline, outline);
            }

            int S(int v) => Theme.Scale(v, dpi);

            var markTop = (Height - S(LogoSize)) / 2;
            PaintMark(g, Theme.Flip(new Rectangle(S(LogoLeft), markTop, S(LogoSize), S(LogoSize)), all), S(8));
            for (var i = 0; i < buttons.Count; i++)
            {
                PaintButton(g, i, S(ButtonRadius));
            }

            void Draw(List<string> rows, Font font, Color colour, int top, int width, int tall)
            {
                foreach (var row in rows)
                {
                    TextRenderer.DrawText(
                        g, row, font, Theme.Flip(new Rectangle(S(TextLeft), top, width, tall), all), colour, Line | Theme.Start);
                    top += tall;
                }
            }

            Draw(titleRows, TitleFont(dpi), palette.Ink, layout.TitleTop, titleWidth, titleHeight);
            Draw(lineRows, LineFont(dpi), palette.Dim, layout.SubtitleTop, lineWidth, layout.LineHeight);
            if (mode == Mode.Running)
            {
                PaintTrack(g, new RectangleF(S(TextLeft), layout.BarTop, Width - S(TextLeft) - S(LogoLeft), S(BarHeight)), all);
            }

            PaintLinks(g, S(2), S(1));
        }

        private void PaintLinks(Graphics g, int wide, int tall)
        {
            var bold = Theme.Font(Theme.Scale(12, CardDpi), Weight.Bold);
            for (var i = 0; i < links.Count; i++)
            {
                TextRenderer.DrawText(g, links[i].Text, bold, links[i].Area, palette.Accent, Line | TextFormatFlags.NoClipping | Theme.Start);
                if (focused == buttons.Count + i)
                {
                    using var ring = new Pen(palette.Accent, Math.Max(1, wide));
                    g.DrawRectangle(ring, Rectangle.Inflate(links[i].Area, wide, tall));
                }
            }
        }

        private void PaintMark(Graphics g, Rectangle box, int radius)
        {
            var tint = mode switch { Mode.Running => palette.Accent, Mode.Done => Theme.Connected, _ => palette.Danger };
            if (Mark.Value is { } mark)
            {
                var state = g.Save();
                using var clip = Theme.Rounded(box, radius);
                g.SetClip(clip);
                g.InterpolationMode = InterpolationMode.HighQualityBicubic;
                g.DrawImage(mark, box);
                g.Restore(state);
                return;
            }

            using var fill = new SolidBrush(palette.AccentSoft);
            using var shape = Theme.Rounded(box, radius);
            g.FillPath(fill, shape);
            Icons.Draw(g, Icons.FileText, RectangleF.Inflate(box, -box.Width / 4f, -box.Height / 4f), tint);
        }

        private void PaintButton(Graphics g, int index, int radius)
        {
            var (kind, area) = buttons[index];
            var dpi = CardDpi;
            if (kind != Button.Close)
            {
                var colour = kind == Button.Stop ? palette.Danger : palette.Accent;
                var bold = Theme.Font(Theme.Scale(12, dpi), Weight.Bold);
                TextRenderer.DrawText(g, NameOf(kind), bold, area, colour, Line | TextFormatFlags.NoClipping | Theme.Start);
                if (index == focused)
                {
                    using var around = new Pen(palette.Accent, Math.Max(1, Theme.Scale(2, dpi)));
                    g.DrawRectangle(around, Rectangle.Inflate(area, Theme.Scale(2, dpi), Theme.Scale(1, dpi)));
                }

                return;
            }

            if (index == hot)
            {
                using var fill = new SolidBrush(palette.Faint);
                using var shape = Theme.Rounded(area, radius);
                g.FillPath(fill, shape);
            }

            if (index == focused)
            {
                using var ring = new Pen(palette.Accent, 2);
                using var shape = Theme.Rounded(RectangleF.Inflate(area, -1, -1), radius);
                g.DrawPath(ring, shape);
            }

            var glyph = Theme.Scale(16, dpi);
            var box = new RectangleF(area.X + ((area.Width - glyph) / 2f), area.Y + ((area.Height - glyph) / 2f), glyph, glyph);
            Icons.Draw(g, Icons.Close, box, palette.Dim);
        }

        /// <summary>The track fills from the leading edge, so in Arabic from the right.</summary>
        private void PaintTrack(Graphics g, RectangleF track, Rectangle all)
        {
            var radius = track.Height / 2f;
            using (var off = new SolidBrush(palette.Off))
            using (var shape = Theme.Rounded(Theme.Flip(track, all), radius))
            {
                g.FillPath(off, shape);
            }

            var filled = (int)Math.Round(track.Width * ToastText.Percent(view) / 100.0);
            if (filled > 0)
            {
                using var accent = new SolidBrush(palette.Accent);
                using var shape = Theme.Rounded(Theme.Flip(track with { Width = filled }, all), radius);
                g.FillPath(accent, shape);
            }
        }

        protected override void Dispose(bool disposing)
        {
            if (disposing)
            {
                clock.Stop();
                clock.Dispose();
            }

            base.Dispose(disposing);
        }

        // The card is drawn, not made of controls, so a screen reader is given its buttons and links here: a name, a role,
        // and the same press a click makes.
        private sealed class CardAccessible(ToastWindow card) : ControlAccessibleObject(card)
        {
            public override int GetChildCount() => card.FocusSlots;

            public override AccessibleObject? GetChild(int index) =>
                index >= 0 && index < card.FocusSlots ? new ButtonAccessible(card, this, index) : null;
        }

        private sealed class ButtonAccessible(ToastWindow card, AccessibleObject parent, int index) : AccessibleObject
        {
            private bool Live => index < card.FocusSlots;

            private bool IsLink => index >= card.buttons.Count;

            public override string? Name =>
                !Live ? string.Empty : IsLink ? card.links[index - card.buttons.Count].Text : card.NameOf(card.buttons[index].Kind);

            public override AccessibleRole Role => IsLink ? AccessibleRole.Link : AccessibleRole.PushButton;

            public override AccessibleObject? Parent => parent;

            public override Rectangle Bounds => !Live
                ? Rectangle.Empty
                : card.RectangleToScreen(IsLink ? card.links[index - card.buttons.Count].Area : card.buttons[index].Area);

            public override string? DefaultAction => Name;

            public override AccessibleStates State =>
                AccessibleStates.Focusable | (card.focused == index ? AccessibleStates.Focused : AccessibleStates.None);

            public override void DoDefaultAction() => card.Press(index);
        }
    }
}
