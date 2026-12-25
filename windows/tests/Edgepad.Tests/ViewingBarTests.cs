using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class ViewingBarTests
{
    [Fact]
    public void TheCrossShrinksTheCardToAMarkAndAClickBringsItBack()
    {
        Exception? failed = null;
        var thread = new Thread(() =>
        {
            try
            {
                var (stops, restores) = (0, 0);
                var bar = new ViewingBar("Pixel", () => stops++, hidden: () => true, restored: () => restores++);
                bar.Show();
                bar.Controls.OfType<Button>().Single(b => b.AccessibleName == Strings.Viewing_Hide).PerformClick();

                Assert.False(bar.Visible);
                var mark = bar.Mark!;
                Assert.True(mark.Visible);
                Assert.Equal(mark.Handle, bar.Window);
                Assert.Contains("Pixel", mark.AccessibleName, StringComparison.Ordinal);

                ((Button)mark.Controls[0]).PerformClick();
                Assert.True(bar.Visible);
                Assert.False(mark.Visible);
                Assert.Equal(bar.Handle, bar.Window);
                Assert.Equal(1, restores);

                bar.Dismiss();
                Assert.True(mark.IsDisposed);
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
