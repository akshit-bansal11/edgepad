using Edgepad.Dispatch;
using Xunit;

namespace Edgepad.Tests;

public sealed class MediaKeyFallbackTests
{
    [Theory]
    [InlineData(true, false, false)]
    [InlineData(false, true, false)]
    [InlineData(false, false, true)]
    public void The_media_key_is_pressed_only_when_nothing_was_sent_and_no_player_is_shown(bool sent, bool hasPlayer, bool expected) =>
        Assert.Equal(expected, WindowsPlatform.PressesMediaKey(sent, hasPlayer));
}
