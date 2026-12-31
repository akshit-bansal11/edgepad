using Edgepad.Platform;
using Xunit;

namespace Edgepad.Tests;

public sealed class NotifierTests
{
    [Fact]
    public void MarkupInAPhoneNameIsEscaped()
    {
        Assert.Equal("&lt;b&gt;Pixel&lt;/b&gt; &amp; co", Notifier.Markup("<b>Pixel</b> & co"));
    }

    [Fact]
    public void PlainTextIsUntouched() => Assert.Equal("Pixel 9", Notifier.Markup("Pixel 9"));

    [Fact]
    public void OnlyTheBodyIsEscaped() =>
        Assert.Equal(("Tom's & Co", "a &amp; b"), Notifier.Texts("Tom's & Co", "a & b"));
}
