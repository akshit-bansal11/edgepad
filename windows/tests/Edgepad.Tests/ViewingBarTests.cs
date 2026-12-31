using Edgepad.Streaming;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

[Collection("live views")]
public sealed class ViewingBarTests
{
    // The screen's card takes any click; the camera's only one from a device at this computer. Stop takes every click.
    [Theory]
    [InlineData(false, false, true)]
    [InlineData(false, true, true)]
    [InlineData(true, false, false)]
    [InlineData(true, true, true)]
    public void TheCrossTakesTheCardOffTheScreenAndTheViewStaysListed(bool camera, bool hardware, bool goes)
    {
        Exception? failed = null;
        var thread = new Thread(() =>
        {
            try
            {
                var stops = 0;
                using var view = LiveViews.Shared.Begin("Pixel", () => { });
                var bar = new ViewingBar("Pixel", () => stops++, cross: true, hardwareOnly: camera) { Hardware = () => hardware };
                bar.Show();
                // Topmost by its style: Form.TopMost would have WinForms give it the keyboard when shown.
                Assert.IsAssignableFrom<TopmostForm>(bar);
                Assert.False(bar.TopMost);
                bar.Controls.OfType<Button>().Single(b => b.Text == Strings.Viewing_Stop).PerformClick();
                Assert.Equal(1, stops);

                bar.Controls.OfType<Button>().Single(b => b.AccessibleName == Strings.Viewing_Hide).PerformClick();
                Assert.Equal(!goes, bar.Visible);
                Assert.Equal(goes, bar.PutAway);

                if (goes)
                {
                    // Nothing brings it back within this view.
                    bar.Cloaked = _ => true;
                    bar.Follow();
                    bar.Raise();
                    Assert.False(bar.Visible);
                }

                bar.Dismiss();
                Assert.Equal(1, stops);
                // What the tray's mark and Stop row are made from.
                Assert.Contains(view, LiveViews.Shared.All);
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
