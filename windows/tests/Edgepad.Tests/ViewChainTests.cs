using System.Buffers.Binary;
using System.Drawing;
using System.Runtime.InteropServices;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>Which way draws the phone's picture, what a failure does, and RATE: no graphics card is needed.</summary>
public sealed class ViewChainTests
{
    private static readonly byte[] Key = [0, 0, 0, 1, 0x67, 1, 0, 0, 1, 0x65, 1];
    private static readonly byte[] Delta = [0, 0, 0, 1, 0x41, 1];

    private int asked;

    [Fact]
    public void TheCardDrawsWhenItStarts()
    {
        var card = new Way(onCard: true);
        using var chain = new ViewChain(() => card, () => throw new InvalidOperationException(), () => asked++);

        Assert.True(chain.Show(Key, 0));
        Assert.True(chain.Show(Delta, 1));
        Assert.Equal(2, card.Shown);
        Assert.Equal(0, asked);
    }

    [Fact]
    public void TheProcessorDrawsWhenTheCardDoesNotStart()
    {
        var plain = new Way(onCard: false);
        var tries = 0;
        using var chain = new ViewChain(() => { tries++; throw new InvalidOperationException("no"); }, () => plain, () => asked++);

        Assert.True(chain.Show(Key, 0));
        chain.Reset();
        Assert.True(chain.Show(Key, 1));
        Assert.Equal(1, tries);
        Assert.Equal(0, asked);
    }

    [Fact]
    public void AFailureInTheMiddleFreesTheCardAndWaitsForAKeyFrame()
    {
        var card = new Way(onCard: true);
        var plain = new Way(onCard: false);
        using var chain = new ViewChain(() => card, () => plain, () => asked++);
        Assert.True(chain.Show(Key, 0));

        card.Fails = unchecked((int)0x80004005);
        Assert.False(chain.Show(Delta, 1));
        Assert.True(card.Freed);
        Assert.Equal(1, asked);
        Assert.False(chain.Show(Delta, 2));
        Assert.Equal(0, plain.Shown);
        Assert.True(chain.Show(Key, 3));
        Assert.Equal(1, plain.Shown);
    }

    [Fact]
    public void ARemovedCardIsTakenAgainOnlyAFewTimes()
    {
        var made = 0;
        using var chain = new ViewChain(
            () => { made++; return new Way(onCard: true) { Fails = unchecked((int)0x887A0005) }; },
            () => new Way(onCard: false),
            () => asked++);

        for (var i = 0; i <= ViewChain.MaxLost; i++)
        {
            Assert.False(chain.Show(Key, i));
        }

        Assert.True(chain.Show(Key, 9));
        Assert.Equal(ViewChain.MaxLost + 1, made);
        Assert.False(chain.Path!.OnCard);
    }

    [Fact]
    public void AnotherMonitorTriesItsCardAndTheEndFreesTheWay()
    {
        var plain = new Way(onCard: false);
        var card = new Way(onCard: true);
        var works = false;
        var chain = new ViewChain(() => works ? card : null, () => plain, () => asked++);
        Assert.True(chain.Show(Key, 0));

        works = true;
        chain.Moved();
        Assert.True(plain.Freed);
        Assert.True(chain.Show(Key, 1));
        Assert.Equal(1, card.Shown);
        chain.Dispose();
        Assert.True(card.Freed);
        Assert.Null(chain.Path);
    }

    [Fact]
    public void NoWayAtAllIsRefused()
    {
        using var chain = new ViewChain(() => null, () => null, () => asked++);

        Assert.Throws<NotSupportedException>(() => chain.Show(Key, 0));
    }

    [Fact]
    public void RateIsSaidWithinItsBoundsAndOnlyWhenItChanges()
    {
        var sent = new List<int>();
        var rate = new RateTeller(record =>
        {
            Assert.Equal((byte)MediaType.Rate, record[0]);
            Assert.Equal(2u, BinaryPrimitives.ReadUInt32LittleEndian(record.AsSpan(1)));
            Assert.Equal(0, record[6]);
            sent.Add(record[5]);
        });

        foreach (var hertz in new[] { 144, 240, 60, 60, 0, 23, 75 })
        {
            rate.Tell(() => hertz);
        }

        Assert.Equal("120,60,24,75", string.Join(',', sent));
    }

    [Theory]
    [InlineData(400, 800, 400, 800, 0, 0)]
    [InlineData(800, 800, 400, 800, 200, 0)]
    [InlineData(400, 1000, 400, 800, 0, 100)]
    [InlineData(200, 400, 200, 400, 0, 0)]
    public void ThePictureSitsWhereTheMouseIsMapped(int width, int height, int across, int down, int left, int top)
    {
        var drawn = DesktopWindow.Fitted(new Size(width, height), new Size(720, 1440));

        Assert.Equal(new Rectangle(left, top, across, down), drawn);
        Assert.Equal(((ushort)0, (ushort)0), PhoneControl.Map(drawn.Location, drawn, clamp: false));
        Assert.Equal((ushort.MaxValue, ushort.MaxValue), PhoneControl.Map(new Point(drawn.Right - 1, drawn.Bottom - 1), drawn, clamp: false));
    }

    private sealed class Way(bool onCard) : IViewPath
    {
        public bool OnCard => onCard;

        public nint Monitor => 1;

        public double DecodeMs => 0;

        public double ConvertMs => 0;

        public double PresentMs => 0;

        public int Fails { get; set; }

        public int Shown { get; private set; }

        public bool Freed { get; private set; }

        public bool Show(byte[] unit, long time100ns)
        {
            if (Fails != 0)
            {
                Marshal.ThrowExceptionForHR(Fails);
            }

            Shown++;
            return true;
        }

        public void Dispose() => Freed = true;
    }
}
