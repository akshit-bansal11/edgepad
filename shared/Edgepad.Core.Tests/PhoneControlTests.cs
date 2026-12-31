using System.Drawing;
using System.Text;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>What the laptop sends to the phone's screen it controls, taken record by record with a clock of its own.</summary>
public sealed class PhoneControlTests
{
    [Theory]
    [InlineData(0, 0, 360, 720, 0, 0, 0, 0)]
    [InlineData(0, 0, 360, 720, 359, 719, 65535, 65535)]
    [InlineData(100, 0, 301, 601, 250, 300, 32768, 32768)]
    [InlineData(0, 50, 1000, 501, 999, 300, 65535, 32768)]
    public void APointMapsAcrossTheLetterboxedPicture(int left, int top, int width, int height, int px, int py, int x, int y) =>
        Assert.Equal(((ushort)x, (ushort)y), PhoneControl.Map(new Point(px, py), new Rectangle(left, top, width, height), clamp: false));

    [Fact]
    public void OutsideThePictureIsNothingUnlessADragIsClamped()
    {
        var target = new Rectangle(100, 0, 200, 400);

        Assert.Null(PhoneControl.Map(new Point(99, 10), target, clamp: false));
        Assert.Null(PhoneControl.Map(new Point(300, 10), target, clamp: false));
        Assert.Equal(((ushort)0, (ushort)65535), PhoneControl.Map(new Point(-50, 900), target, clamp: true));
        Assert.Null(PhoneControl.Map(new Point(0, 0), Rectangle.Empty, clamp: true));
    }

    [Fact]
    public void NothingIsTakenBeforeThePhoneAllowsIt()
    {
        var control = new PhoneControl(null);
        control.Press(1, 1);
        control.Move(2, 2);
        control.Release(2, 2);
        control.Scroll(1, 1, 0, 120);
        control.Key(PhoneKey.Back);
        Assert.True(control.Type("hi"));

        Assert.Empty(Drain(control));
    }

    [Fact]
    public void TheNewestMoveWinsAndDownAndUpKeepTheirPlace()
    {
        var control = Allowed();
        control.Press(1, 1);
        control.Move(2, 2);
        control.Move(3, 3);
        control.Release(4, 4);

        Assert.Equal(["Pointer 1 1,1", "Pointer 2 3,3", "Pointer 0 4,4"], Drain(control));
    }

    [Fact]
    public void ALoneMoveWaitsForItsTurn()
    {
        var control = Allowed();
        control.Press(1, 1);
        control.Next(0, out _);
        control.Move(2, 2);
        Assert.NotNull(control.Next(100, out _));

        control.Move(3, 3);
        Assert.Null(control.Next(103, out var wait));
        Assert.Equal(PhoneControl.MoveEveryMs - 3, wait);
        Assert.NotNull(control.Next(108, out _));
    }

    [Fact]
    public void ScrollingIsSummed()
    {
        var control = Allowed();
        control.Scroll(1, 1, 0, -30);
        control.Scroll(2, 2, 10, -90);

        var record = Assert.IsType<byte[]>(control.Next(0, out _));
        Assert.Equal(MediaWire.Encode(MediaType.Scroll, [2, 0, 2, 0, 10, 0, 0x88, 0xFF]), record);

        control.Scroll(1, 1, 0, 1);
        Assert.Null(control.Next(1, out var wait));
        Assert.Equal(PhoneControl.ScrollEveryMs - 1, wait);
    }

    [Fact]
    public void ACancelEndsARunningPressOnce()
    {
        var control = Allowed();
        Assert.False(control.Cancel());
        control.Press(1, 1);
        Assert.True(control.Cancel());
        control.Release(2, 2);
        control.Move(2, 2);

        Assert.Equal(["Pointer 1 1,1", "Pointer 3 0,0"], Drain(control));
    }

    [Fact]
    public void ARefusalDropsThePress()
    {
        var control = Allowed();
        control.Press(1, 1);
        control.Allow(false);
        control.Release(1, 1);
        control.Allow(true);
        control.Release(1, 1);

        Assert.Empty(Drain(control));
    }

    [Fact]
    public void AFullQueueGivesUpMovesAndScrollsFirstAndNeverAnUp()
    {
        var control = Allowed();
        control.Press(1, 1);
        control.Move(2, 2);
        for (var i = 0; i < PhoneControl.Limit; i++)
        {
            control.Key(PhoneKey.Left);
        }

        control.Release(3, 3);

        var sent = Drain(control);
        Assert.Equal(PhoneControl.Limit + 1, sent.Count);
        Assert.Equal("Pointer 1 1,1", sent[0]);
        Assert.Equal("Key", sent[1]);
        Assert.Equal("Pointer 0 3,3", sent[^1]);
    }

    [Fact]
    public void APasteWithNoRoomForAllOfItSendsNone()
    {
        var control = Allowed();
        for (var i = 0; i < PhoneControl.Limit - 1; i++)
        {
            control.Key(PhoneKey.Left);
        }

        Assert.False(control.Type(new string('a', MediaWire.MaxText * 2)));
        Assert.Equal(PhoneControl.Limit - 1, Drain(control).Count);
    }

    [Fact]
    public void PastedTextIsCutBetweenCharactersAndRefusedPastItsLimit()
    {
        var pieces = PhoneControl.Cut("a" + new string('é', 600))!;
        Assert.Equal([1023, 178], pieces.Select(piece => piece.Length));
        Assert.Equal("a" + new string('é', 600), string.Concat(pieces.Select(Encoding.UTF8.GetString)));

        Assert.Equal("a\nb\nc\td", Encoding.UTF8.GetString(PhoneControl.Cut("a\r\nb\rc\t\u0007d")![0]));
        Assert.Empty(PhoneControl.Cut("")!);
        Assert.NotNull(PhoneControl.Cut(new string('a', PhoneControl.MaxPaste)));
        Assert.Null(PhoneControl.Cut(new string('a', PhoneControl.MaxPaste + 1)));
    }

    private static PhoneControl Allowed()
    {
        var control = new PhoneControl(null);
        control.Allow(true);
        return control;
    }

    private static List<string> Drain(PhoneControl control)
    {
        var sent = new List<string>();
        for (var now = 0L; control.Next(now, out _) is { } record; now += 100)
        {
            var (type, payload) = MediaWire.Read(new MemoryStream(record), fromSink: true, phoneScreen: true);
            sent.Add(type == MediaType.Pointer
                ? $"Pointer {payload[0]} {BitConverter.ToUInt16(payload, 1)},{BitConverter.ToUInt16(payload, 3)}"
                : type.ToString());
        }

        return sent;
    }
}
