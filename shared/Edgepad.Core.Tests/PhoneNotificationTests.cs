using System.Text;
using Edgepad.Notify;
using Xunit;

namespace Edgepad.Tests;

public sealed class PhoneNotificationTests
{
    private static PhoneNotification? Decode(string label, string body) =>
        PhoneNotification.TryDecode(label, Encoding.UTF8.GetBytes(body), out var notification) ? notification : null;

    [Fact]
    public void WhatTheEncoderSendsDecodesToTheSameFields()
    {
        var bytes = NotifyMessage.Encode("Chat", "Asha", "See you at 6")!;

        Assert.True(PhoneNotification.TryDecode("a7/r", bytes, out var notification));
        Assert.Equal(new PhoneNotification("a7", true, "Chat", "Asha", "See you at 6"), notification);
    }

    [Fact]
    public void NoReplyFlagMeansNoReply()
    {
        Assert.False(Decode("12/", "App\nTitle\nBody")!.CanReply);
    }

    [Fact]
    public void FieldsOverTheirCapsAreCut()
    {
        var notification = Decode("1/", $"{new string('a', 50)}\n{new string('t', 70)}\n{new string('b', 250)}")!;

        Assert.Equal(new string('a', NotifyMessage.MaxAppCodePoints), notification.App);
        Assert.Equal(new string('t', NotifyMessage.MaxTitleCodePoints), notification.Title);
        Assert.Equal(new string('b', NotifyMessage.MaxBodyCodePoints), notification.Body);
    }

    [Fact]
    public void ControlCharactersAndExtraLineFeedsBecomeSpaces()
    {
        var notification = Decode("1/", "A\u0007pp\nT\u001Bitle\nline one\nline\rtwo\u0000")!;

        Assert.Equal("A pp", notification.App);
        Assert.Equal("T itle", notification.Title);
        Assert.Equal("line one line two ", notification.Body);
    }

    [Theory]
    [InlineData("App")]
    [InlineData("App\nTitle")]
    [InlineData("")]
    public void AMissingLineFeedIsRefused(string body)
    {
        Assert.Null(Decode("1/r", body));
    }

    [Fact]
    public void NothingToShowIsRefused()
    {
        Assert.Null(Decode("1/", "App\n \n\u0001"));
    }

    [Fact]
    public void ABodyOverTheByteCapIsRefused()
    {
        var oversize = Encoding.UTF8.GetBytes("A\nT\n" + new string('b', NotifyMessage.MaxBytes));

        Assert.False(PhoneNotification.TryDecode("1/", oversize, out _));
    }

    [Fact]
    public void BytesThatAreNotUtf8AreRefused()
    {
        byte[] bytes = [(byte)'A', (byte)'\n', 0xC3, 0x28, (byte)'\n', (byte)'b'];

        Assert.False(PhoneNotification.TryDecode("1/", bytes, out _));
    }

    [Theory]
    [InlineData("")]
    [InlineData("1")]
    [InlineData("/r")]
    [InlineData("1/R")]
    [InlineData("1/r/x")]
    [InlineData("1 2/r")]
    [InlineData("\u00e91/r")]
    [InlineData("1/rrrrrrrrr")]
    [InlineData("123456789012345678901234567890123/r")]
    public void AMalformedLabelIsRefused(string label)
    {
        Assert.Null(Decode(label, "App\nTitle\nBody"));
    }

    [Fact]
    public void AnUnknownFlagIsIgnored()
    {
        Assert.True(Decode("ab-_9/xr", "App\nTitle\nBody")!.CanReply);
    }

    [Fact]
    public void AReplyIsTheIdATabAndTheCutText()
    {
        var notification = Decode("a7/r", "App\nTitle\nBody")!;

        Assert.Equal("a7\tok see you", notification.Reply("ok\tsee\nyou"));
        Assert.Equal("a7\t" + new string('x', NotifyMessage.MaxBodyCodePoints), notification.Reply(new string('x', 300)));
    }
}
