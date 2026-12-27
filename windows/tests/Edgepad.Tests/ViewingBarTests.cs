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
                var stops = 0;
                var bar = new ViewingBar("Pixel", () => stops++, cross: true);
                bar.Show();
                // Topmost by its style: Form.TopMost would have WinForms give it the keyboard when shown.
                Assert.IsAssignableFrom<TopmostForm>(bar);
                Assert.False(bar.TopMost);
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

                // Another virtual desktop: whichever is up is shown again there, and stays the window probed.
                bar.Controls.OfType<Button>().Single(b => b.AccessibleName == Strings.Viewing_Hide).PerformClick();
                var asked = new List<nint>();
                bar.Cloaked = window =>
                {
                    asked.Add(window);
                    return true;
                };
                bar.Follow();
                Assert.Equal(mark.Handle, Assert.Single(asked));
                Assert.True(mark.Visible);
                Assert.False(bar.Visible);
                Assert.Equal(mark.Handle, bar.Window);

                ((Button)mark.Controls[0]).PerformClick();
                asked.Clear();
                bar.Follow();
                Assert.Equal(bar.Handle, Assert.Single(asked));
                Assert.True(bar.Visible);
                Assert.Equal(bar.Handle, bar.Window);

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
