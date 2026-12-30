using System.Drawing.Imaging;
using System.Globalization;
using System.Windows.Forms.Automation;
using Edgepad.Streaming;
using Edgepad.Transfer;

namespace Edgepad.Ui;

/// <summary>Screenshot, photo and recording of the picture shown, and the short "Saved" that opens its folder.</summary>
internal sealed partial class DesktopWindow
{
    // UI thread only.
    private readonly System.Windows.Forms.Timer recordingTimer = new() { Interval = 500 };
    private readonly System.Windows.Forms.Timer savedTimer = new() { Interval = HintMs };
    private Button? saved;
    private string savedPath = string.Empty;
    private long recordingSince;
    private (object Owner, Action Toggle)? recordable;

    // Reads the picture back from the card, on any thread; null while the processor draws.
    private (object Owner, Func<Bitmap?> Grab)? grab;

    /// <summary><paramref name="owner"/>'s picture is on the graphics card, and this reads it back. UI thread.</summary>
    public void Grabs(object owner, Func<Bitmap?> read) => grab = (owner, read);

    /// <summary><paramref name="owner"/>'s stream can be recorded. UI thread.</summary>
    public void CanRecord(object owner, Action toggle) => recordable = (owner, toggle);

    /// <summary><paramref name="owner"/>'s stream ended. UI thread.</summary>
    public void Forget(object owner)
    {
        if (recordable?.Owner == owner)
        {
            recordable = null;
        }

        if (grab?.Owner == owner)
        {
            grab = null;
        }
    }

    /// <summary>A recording started. UI thread.</summary>
    public void Recording()
    {
        if (IsDisposed)
        {
            return;
        }

        recordingSince = Environment.TickCount64;
        recordingTimer.Tick -= ShowTime;
        recordingTimer.Tick += ShowTime;
        recordingTimer.Start();
        ShowTime(this, EventArgs.Empty);
    }

    /// <summary>The recording ended: its file, or null when there is none. UI thread.</summary>
    public void Recorded(string? path)
    {
        if (IsDisposed)
        {
            return;
        }

        recordingTimer.Stop();
        bar.Recording = null;
        if (path is null)
        {
            ShowHint(Strings.Bar_SaveFailed);
        }
        else
        {
            Saved(path);
        }
    }

    private void ShowTime(object? sender, EventArgs e)
    {
        var time = TimeSpan.FromMilliseconds(Environment.TickCount64 - recordingSince);
        bar.Recording = time.ToString(time.TotalHours >= 1 ? @"h\:mm\:ss" : @"m\:ss", CultureInfo.InvariantCulture);
    }

    // The picture shown, at its own size, as a PNG. Read and written off the window's thread.
    private void Shot()
    {
        Bitmap? copy;
        lock (gate)
        {
            if (shown.IsEmpty)
            {
                return;
            }

            copy = picture is null ? null : new Bitmap(picture);
        }

        var read = grab?.Grab;
        _ = Task.Run(() =>
        {
            string? path = null;
            try
            {
                using var shot = copy ?? read?.Invoke();
                if (shot is not null)
                {
                    Directory.CreateDirectory(SaveNames.Pictures);
                    var file = SaveNames.Next(SaveNames.Pictures, ".png", DateTime.Now, File.Exists);
                    shot.Save(file, ImageFormat.Png);
                    path = file;
                }
            }
            catch (Exception e)
            {
                // The card and GDI+ report a refusal as whatever exception matches the error.
                Log.Write($"The screenshot was not saved: 0x{e.HResult:X8} {e.Message}");
            }

            ui.Post(
                _ =>
                {
                    if (IsDisposed)
                    {
                        return;
                    }

                    if (path is null)
                    {
                        ShowHint(Strings.Bar_SaveFailed);
                    }
                    else
                    {
                        Saved(path);
                    }
                },
                null);
        });
    }

    // Over the picture or the note, at the bottom; a button, so that the keyboard and a screen reader reach it.
    private void Saved(string path)
    {
        savedPath = path;
        if (saved is null)
        {
            var palette = SystemInformation.HighContrast ? Palette.Current : Palette.Dark;
            saved = new Button
            {
                FlatStyle = FlatStyle.Flat,
                BackColor = palette.Card,
                ForeColor = palette.Ink,
                UseMnemonic = false,
                TabStop = false,
                Visible = false,
                RightToLeft = Theme.Direction,
            };
            saved.Click += (_, _) =>
            {
                FolderOpener.Open(new OpenTarget(savedPath, Select: true));
                HideSaved();
            };
            savedTimer.Tick += (_, _) => HideSaved();
            Controls.Add(saved);
        }

        saved.Font = note.Font;
        saved.Text = $"{Strings.Bar_Saved}  ·  {Strings.Bar_OpenFolder}";
        var tall = Theme.Scale(40, DeviceDpi);
        saved.Bounds = new Rectangle(0, ClientSize.Height - tall, ClientSize.Width, tall);
        saved.Anchor = AnchorStyles.Left | AnchorStyles.Right | AnchorStyles.Bottom;
        saved.Visible = true;
        saved.BringToFront();
        savedTimer.Stop();
        savedTimer.Start();
        _ = saved.AccessibilityObject.RaiseAutomationNotification(
            AutomationNotificationKind.ActionCompleted, AutomationNotificationProcessing.ImportantMostRecent, saved.Text);
    }

    private void HideSaved()
    {
        savedTimer.Stop();
        if (saved is not null)
        {
            saved.Visible = false;
        }
    }
}
