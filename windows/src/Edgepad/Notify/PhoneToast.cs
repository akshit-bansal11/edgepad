using System.Windows.Forms.Automation;
using Edgepad.Injection;
using Edgepad.Ui;

namespace Edgepad.Notify;

/// <summary>
/// A phone's notification as a card in the bottom-right corner, like the transfer card: the app, the title, the body and
/// Close, plus a reply box and Send only when the phone's notification takes a reply. It is topmost and shown without taking
/// the foreground; a click into the box activates it, so it can be typed in. The newest notification replaces the one shown,
/// unless the owner is in it or has typed a reply: then the newest waits for the card to close.
/// It hides itself after <see cref="Card.HideAfterMs"/> unless the owner is in it or has typed a reply. Nothing is kept once
/// it is replaced or hidden, and nothing is logged. <see cref="Show"/> may be called from any thread; it only posts.
/// </summary>
internal sealed class PhoneToast : IDisposable
{
    /// <summary>The name of a window that sits in the bottom-right corner, so that these cards stack over it.</summary>
    internal const string CornerCard = "edgepadCornerCard";

    private readonly SynchronizationContext ui;
    private Card? card;
    private volatile bool disposed;

    // The newest notification that arrived while a reply was being written; shown when that card closes. UI thread.
    private (PhoneNotification Notification, Action<string> Reply, CancellationToken SessionEnded, Action? Clicked)? waiting;

    // The session the card on screen came from; its end takes the card down, since a reply could no longer reach that phone.
    private CancellationToken shownFrom;
    private CancellationTokenRegistration endsWith;

    private readonly Func<bool> enabled;

    /// <param name="enabled">The owner's switch for phone notifications, asked again before a waiting one is shown.</param>
    public PhoneToast(Func<bool> enabled)
    {
        this.enabled = enabled;
        ui = SynchronizationContext.Current ?? new WindowsFormsSynchronizationContext();
    }

    /// <param name="notification">What the phone sent.</param>
    /// <param name="reply">Sends the typed text as the reply; called on the UI thread.</param>
    /// <param name="sessionEnded">Cancelled when the session that sent it ends.</param>
    public void Show(PhoneNotification notification, Action<string> reply, CancellationToken sessionEnded)
        => Show(notification, reply, clicked: null, sessionEnded);

    /// <summary>As above; a click on the card's title or body runs <paramref name="clicked"/> and closes it.</summary>
    public void Show(PhoneNotification notification, Action<string> reply, Action? clicked, CancellationToken sessionEnded)
    {
        if (!disposed)
        {
            ui.Post(_ => Present(notification, reply, clicked, sessionEnded), null);
        }
    }

    public void Dispose()
    {
        disposed = true;
        endsWith.Dispose();
        if (card is not { } open)
        {
            return;
        }

        card = null;
        if (open.InvokeRequired)
        {
            open.BeginInvoke(() => open.Dispose());
        }
        else
        {
            open.Dispose();
        }
    }

    private void Present(PhoneNotification notification, Action<string> reply, Action? clicked, CancellationToken sessionEnded)
    {
        if (disposed || sessionEnded.IsCancellationRequested)
        {
            return;
        }

        // Someone is answering the one shown: a new one would take the box over, erasing what they typed or sending the rest
        // to the wrong person.
        if (card is { Replying: true })
        {
            waiting = (notification, reply, sessionEnded, clicked);
            return;
        }

        endsWith.Dispose();
        shownFrom = sessionEnded;
        endsWith = sessionEnded.Register(() =>
        {
            if (!disposed)
            {
                ui.Post(_ => Withdraw(sessionEnded), null);
            }
        });

        // A card built for the other theme is thrown away: its buttons hold the palette they were made with.
        if (card is { } stale && (stale.Palette != Palette.Current || stale.Actionable != clicked is not null))
        {
            card = null;
            stale.Dispose();
        }

        try
        {
            if (card is null)
            {
                card = new Card(Palette.Current, actionable: clicked is not null);

                // Posted: the card is still closing when it says so.
                card.Cleared += () => ui.Post(_ => ShowWaiting(), null);
            }

            card.Present(notification, reply, clicked);
        }
        catch (Exception e) when (e is InvalidOperationException or ArgumentException or ObjectDisposedException or System.ComponentModel.Win32Exception)
        {
            // The type only: the notification's words are never logged.
            Log.Write($"A phone notification could not be shown: {e.GetType().Name}");
            var broken = card;
            card = null;
            broken?.Dispose();
        }
    }

    /// <summary><paramref name="wanted"/>, moved up until it covers none of <paramref name="others"/>.</summary>
    internal static Rectangle Stacked(Rectangle wanted, IReadOnlyList<Rectangle> others, int gap)
    {
        var box = wanted;
        while (others.FirstOrDefault(box.IntersectsWith) is { IsEmpty: false } under)
        {
            box.Y = under.Top - gap - box.Height;
        }

        return box;
    }

    private void ShowWaiting()
    {
        if (waiting is { } next)
        {
            waiting = null;
            if (enabled())
            {
                Present(next.Notification, next.Reply, next.Clicked, next.SessionEnded);
            }
        }
    }

    /// <summary>Takes the card down if it still shows a notification from the session that ended.</summary>
    private void Withdraw(CancellationToken sessionEnded)
    {
        if (!disposed && sessionEnded == shownFrom)
        {
            card?.Clear();
        }
    }

    private sealed class Card : TopmostForm
    {
        public const int HideAfterMs = 8000;

        // Ctrl+Alt+Enter, held only while a card with a button shows: a tool window is in no Alt+Tab.
        private const int ReachId = 0x45;
        private const uint ReachModifiers = NativeMethods.ModAlt | NativeMethods.ModControl;
        private const string ReachName = "Ctrl+Alt+Enter";

        // Measurements at 96 dpi.
        private const int WsExToolWindow = 0x00000080;
        private const int CardWidth = 360;
        private const int EdgeMargin = 16;
        private const int Pad = 14;
        private const int Gap = 6;
        private const int ButtonHeight = 36;
        private const int BodyLines = 3;

        private readonly Label app = new();
        private readonly Label title = new();
        private readonly Label body = new();
        private readonly TextBox replyBox = new() { BorderStyle = BorderStyle.None, MaxLength = NotifyMessage.MaxBodyCodePoints, PlaceholderText = Strings.Notify_Reply };
        private readonly Framed replyFrame;
        private readonly FlatButton send;
        private readonly FlatButton close;
        private readonly FlatButton action;
        private readonly System.Windows.Forms.Timer hide = new() { Interval = HideAfterMs };

        // ponytail: looked at while shown, as the transfer card may come or grow at any time; an event if it shows.
        private readonly System.Windows.Forms.Timer stack = new() { Interval = 250 };
        private Rectangle home;
        private long shownAt;
        private Action<string>? reply;
        private Action? clicked;
        private bool square;

        public Card(Palette palette, bool actionable)
        {
            Palette = palette;
            Actionable = actionable;
            Name = CornerCard;
            Text = "Edgepad";
            FormBorderStyle = FormBorderStyle.None;
            StartPosition = FormStartPosition.Manual;
            ShowInTaskbar = false;
            AutoScaleMode = AutoScaleMode.None;
            RightToLeft = Theme.Direction;
            AccessibleRole = AccessibleRole.Alert;
            BackColor = palette.Card;

            foreach (var label in new[] { app, title, body })
            {
                // The words are the phone's: an ampersand in them is text, not an access key.
                label.UseMnemonic = false;
                label.AutoEllipsis = true;
                label.BackColor = palette.Card;
                label.ForeColor = palette.Ink;
            }

            app.ForeColor = palette.Dim;
            replyFrame = new Framed(replyBox, palette, radius: 8, inset: 10);
            send = new FlatButton(Strings.Notify_Send, ButtonKind.Primary, palette);
            close = new FlatButton(Strings.Common_Close, ButtonKind.Ghost, palette);
            action = new FlatButton(Strings.Macro_KindOpen, ButtonKind.Primary, palette) { Visible = actionable };
            action.Click += (_, _) => Clicked();
            stack.Tick += (_, _) => Restack();
            send.Click += (_, _) => Send();
            close.Click += (_, _) => Clear();
            hide.Tick += (_, _) => HideIfIdle();
            title.Click += (_, _) => Clicked();
            body.Click += (_, _) => Clicked();
            AcceptButton = actionable ? action : send;
            CancelButton = close;
            Controls.AddRange([app, title, body, action, replyFrame, send, close]);
        }

        public Palette Palette { get; }

        public bool Actionable { get; }

        /// <summary>The card has the keyboard, which it never takes by itself, or holds a typed reply.</summary>
        public bool Replying => Visible && (ContainsFocus || replyBox.TextLength > 0);

        /// <summary>The card was closed, sent from, hidden or withdrawn.</summary>
        public event Action? Cleared;

        // Not WS_EX_NOACTIVATE: the reply box has to be able to take the keyboard when clicked.
        protected override CreateParams CreateParams
        {
            get
            {
                var parameters = base.CreateParams;
                parameters.ExStyle |= WsExToolWindow;
                return parameters;
            }
        }

        protected override void OnVisibleChanged(EventArgs e)
        {
            base.OnVisibleChanged(e);
            if (!Actionable)
            {
                return;
            }

            if (Visible)
            {
                // Another program may hold the keys; the card is then reached by mouse.
                _ = NativeMethods.RegisterHotKey(Handle, ReachId, ReachModifiers | NativeMethods.ModNoRepeat, (uint)Keys.Enter);
            }
            else if (IsHandleCreated)
            {
                _ = NativeMethods.UnregisterHotKey(Handle, ReachId);
            }
        }

        protected override void WndProc(ref Message m)
        {
            if (m.Msg == NativeMethods.WmHotkey && m.WParam == ReachId)
            {
                Activate();
                action.Focus();
                return;
            }

            base.WndProc(ref m);
        }

        public void Present(PhoneNotification notification, Action<string> sendReply, Action? onClick)
        {
            clicked = onClick;
            title.Cursor = body.Cursor = onClick is null ? Cursors.Default : Cursors.Hand;
            reply = notification.CanReply ? sendReply : null;
            app.Text = notification.App;
            title.Text = notification.Title;
            body.Text = notification.Body;
            AccessibleName = notification.Title.Length > 0 ? notification.Title : notification.App;
            replyBox.Text = "";
            replyFrame.Visible = notification.CanReply;
            send.Visible = notification.CanReply;
            Relayout();
            if (!Visible)
            {
                shownAt = Environment.TickCount64;
                Show();
            }

            Restack();
            stack.Start();
            hide.Stop();
            hide.Start();

            // Said to a screen reader: the card never takes the focus, so nothing else would tell of it.
            _ = AccessibilityObject.RaiseAutomationNotification(
                AutomationNotificationKind.Other, AutomationNotificationProcessing.All, Actionable ? $"{AccessibleName}. {body.Text}. {action.Text}: {ReachName}" : $"{AccessibleName}. {body.Text}");
        }

        protected override void OnHandleCreated(EventArgs e)
        {
            base.OnHandleCreated(e);
            square = !Theme.RoundCorners(Handle, Palette.Line);
            ResizeRedraw = square;
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            base.OnPaint(e);
            if (square)
            {
                Theme.SquareBorder(e.Graphics, ClientSize, Palette.Line);
            }
        }

        protected override void Dispose(bool disposing)
        {
            if (disposing)
            {
                hide.Dispose();
                stack.Dispose();
            }

            base.Dispose(disposing);
        }

        private void Relayout()
        {
            var dpi = DeviceDpi;
            var width = Theme.Scale(CardWidth, dpi);
            var pad = Theme.Scale(Pad, dpi);
            var gap = Theme.Scale(Gap, dpi);
            var buttonHeight = Theme.Scale(ButtonHeight, dpi);
            app.Font = Theme.Font(Theme.Scale(12f, dpi), Weight.Regular);
            title.Font = Theme.Font(Theme.Scale(14f, dpi), Weight.Bold);
            body.Font = Theme.Font(Theme.Scale(14f, dpi), Weight.Regular);

            var closeWidth = close.FitWidth(dpi);
            var all = new Rectangle(0, 0, width, 0);
            var inner = width - (pad * 2);
            var y = pad;
            close.Bounds = Theme.Flip(new Rectangle(width - pad - closeWidth, y, closeWidth, buttonHeight), all);
            app.Bounds = Theme.Flip(new Rectangle(pad, y, inner - closeWidth - gap, app.Font.Height), all);
            y += app.Font.Height + gap;
            title.Bounds = Theme.Flip(new Rectangle(pad, y, inner - closeWidth - gap, title.Font.Height), all);
            y = Math.Max(y + title.Font.Height, close.Bottom) + gap;

            // As many lines as the body needs, up to three; the last one ends in an ellipsis.
            var measured = TextRenderer.MeasureText(body.Text, body.Font, new Size(inner, int.MaxValue), TextFormatFlags.WordBreak | TextFormatFlags.NoPrefix).Height;
            var bodyHeight = Math.Min(Math.Max(measured, body.Font.Height), body.Font.Height * BodyLines);
            body.Bounds = Theme.Flip(new Rectangle(pad, y, inner, bodyHeight), all);
            y += bodyHeight + pad;

            if (replyFrame.Visible)
            {
                var sendWidth = send.FitWidth(dpi);
                replyFrame.Place(Theme.Flip(new Rectangle(pad, y, inner - sendWidth - gap, buttonHeight), all), dpi);
                send.Bounds = Theme.Flip(new Rectangle(width - pad - sendWidth, y, sendWidth, buttonHeight), all);
                y += buttonHeight + pad;
            }

            // The primary screen's work area: above the taskbar, in the bottom-right corner, as the transfer card.
            var work = Screen.PrimaryScreen?.WorkingArea ?? SystemInformation.WorkingArea;
            var margin = Theme.Scale(EdgeMargin, dpi);
            if (Actionable)
            {
                var actionWidth = action.FitWidth(dpi);
                action.Bounds = Theme.Flip(new Rectangle(width - pad - actionWidth, y, actionWidth, buttonHeight), new Rectangle(0, 0, width, 0));
                y += buttonHeight + pad;
            }

            home = new Rectangle(work.Right - width - margin, work.Bottom - y - margin, width, y);
            Restack();
        }

        // Over the cards already there: the transfer card, and a phone's card shown before this one.
        private void Restack()
        {
            var others = Application.OpenForms.Cast<Form>()
                .Where(form => form != this && form.Visible && form.Name == CornerCard && (form is not Card earlier || earlier.shownAt < shownAt))
                .Select(form => form.Bounds)
                .ToList();
            Bounds = Stacked(home, others, Theme.Scale(Gap, DeviceDpi));
        }

        private void Send()
        {
            var text = replyBox.Text;
            if (reply is { } answer && !string.IsNullOrWhiteSpace(text))
            {
                answer(text);
                Clear();
            }
        }

        private void HideIfIdle()
        {
            if (!ContainsFocus && replyBox.TextLength == 0)
            {
                Clear();
            }
        }

        /// <summary>Hides the card and lets go of everything it showed.</summary>
        private void Clicked()
        {
            if (clicked is { } run)
            {
                Clear();
                run();
            }
        }

        public void Clear()
        {
            hide.Stop();
            stack.Stop();
            reply = null;
            clicked = null;
            app.Text = "";
            title.Text = "";
            body.Text = "";
            replyBox.Text = "";
            Hide();
            Cleared?.Invoke();
        }
    }
}
