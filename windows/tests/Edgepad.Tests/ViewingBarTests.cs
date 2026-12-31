using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class ViewingBarTests
{
    [Fact]
    public void TheCrossTakesTheCardOffTheScreenAndTheViewStaysListed()
    {
        Exception? failed = null;
        var thread = new Thread(() =>
        {
            try
            {
                var stops = 0;
                using var view = Edgepad.Streaming.LiveViews.Shared.Begin("Pixel", () => stops++);
                var bar = new ViewingBar("Pixel", () => stops++, cross: true);
                bar.Show();
                // Topmost by its style: Form.TopMost would have WinForms give it the keyboard when shown.
                Assert.IsAssignableFrom<TopmostForm>(bar);
                Assert.False(bar.TopMost);
                var cross = bar.Controls.OfType<Button>().Single(b => b.AccessibleName == Strings.Viewing_Hide);

                // A click from the phone's trackpad is the same click: there is nothing that tells them apart here.
                cross.PerformClick();
                Assert.False(bar.Visible);
                Assert.True(bar.PutAway);

                // Nothing brings it back within this view.
                bar.Cloaked = _ => true;
                bar.Follow();
                bar.Raise();
                Assert.False(bar.Visible);

                bar.Dismiss();
                Assert.Equal(0, stops);
                // What the tray's mark and Stop row are made from.
                Assert.Contains(view, Edgepad.Streaming.LiveViews.Shared.All);
            }
            catch (Exception e)
            {
                failed = e;
            }
        });
        thread.SetApartmentState(ApartmentState.STA);
        thread.Start();
        thread.Join();
        Assert.Null(failed);
    }
}
