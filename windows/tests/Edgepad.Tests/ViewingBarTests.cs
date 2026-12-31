using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class ViewingBarTests
{
    [Fact]
    public void TheCrossTakesTheCardOffTheScreenAndOnlyForThePersonHere()
    {
        Exception? failed = null;
        var thread = new Thread(() =>
        {
            try
            {
                var stops = 0;
                var bar = new ViewingBar("Pixel", () => stops++, cross: true) { Injected = () => true };
                bar.Show();
                // Topmost by its style: Form.TopMost would have WinForms give it the keyboard when shown.
                Assert.IsAssignableFrom<TopmostForm>(bar);
                Assert.False(bar.TopMost);
                var cross = bar.Controls.OfType<Button>().Single(b => b.AccessibleName == Strings.Viewing_Hide);

                // The phone's own click leaves the card where it is.
                cross.PerformClick();
                Assert.True(bar.Visible);
                Assert.False(bar.PutAway);

                bar.Injected = () => false;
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
