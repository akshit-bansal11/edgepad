using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class LiveViewsTests
{
    [Fact]
    public void ViewsThatBeginAndEndAtOnceLeaveNoViewerBehind()
    {
        var views = new LiveViews();

        Parallel.For(0, 500, i =>
        {
            var view = views.Begin($"phone {i}", () => { });
            view.Dispose();
            view.Dispose();
        });

        Assert.Empty(views.All);
    }

    [Fact]
    public void StoppingAllViewsStopsEach()
    {
        var views = new LiveViews();
        var stopped = 0;
        var changes = 0;
        views.Changed += () => changes++;
        using var first = views.Begin("first", () => stopped++);
        using var second = views.Begin("second", () => stopped++);

        views.StopAll();

        Assert.Equal(2, stopped);
        Assert.Equal(2, changes);
        Assert.Equal("first", views.All[0].Phone);
    }
}
