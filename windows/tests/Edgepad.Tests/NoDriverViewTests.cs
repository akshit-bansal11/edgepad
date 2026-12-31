using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

// LiveViews.Shared is one list for the whole process: its changes are counted here and made by the bar's tests.
[Collection("live views")]
public sealed class NoDriverViewTests
{
    // The phone's REQUEST, then silence until the laptop closes.
    private sealed class Phone(byte[] says) : MemoryStream(says)
    {
        public ManualResetEventSlim Closed { get; } = new();

        public override int Read(byte[] buffer, int offset, int count) => Read(buffer.AsSpan(offset, count));

        public override int Read(Span<byte> buffer)
        {
            var left = (int)Math.Min(buffer.Length, Length - Position);
            if (left > 0)
            {
                ReadExactlyFrom(buffer[..left]);
                return left;
            }

            Closed.Wait(TimeSpan.FromSeconds(10));
            return 0;
        }

        public override int ReadByte()
        {
            Span<byte> one = stackalloc byte[1];
            return Read(one) == 1 ? one[0] : -1;
        }

        private void ReadExactlyFrom(Span<byte> buffer)
        {
            ToArray().AsSpan((int)Position, buffer.Length).CopyTo(buffer);
            Position += buffer.Length;
        }
    }

    private sealed class Ui : SynchronizationContext
    {
        public int Posts;

        public override void Post(SendOrPostCallback d, object? state) => Interlocked.Increment(ref Posts);
    }

    [Fact]
    public void WithoutTheDriverNothingIsSharedAndThePhoneIsToldSo() =>
        NothingIsShared(switchedOff: false, MediaWire.Encode(MediaType.Mode, [0, MediaWire.ModeNoDriver]));

    [Fact]
    public void WithTheOwnersSwitchOffTheViewIsRefused() =>
        NothingIsShared(switchedOff: true, MediaWire.Encode(MediaType.State, [(byte)MediaCode.Stopped]));

    private static void NothingIsShared(bool switchedOff, byte[] said)
    {
        using var phone = new Phone(MediaWire.Encode(MediaType.Request, [0x80, 0x07, 0x38, 0x04]));
        using var sent = new MemoryStream();
        var ui = new Ui();
        var views = 0;
        void Count() => views++;
        LiveViews.Shared.Changed += Count;
        try
        {
            var streamer = new ScreenStreamer(
                new FrameStream(phone, sent), "Pixel", ui, null, () => switchedOff, () => false,
                phone.Closed.Set, _ => { }, TestContext.Current.CancellationToken)
            {
                Second = (_, _, _) => (null, Task.CompletedTask),
            };
            Assert.ThrowsAny<IOException>(streamer.Run);
        }
        finally
        {
            LiveViews.Shared.Changed -= Count;
        }

        // No bar, no view, and only the one record.
        Assert.Equal(0, ui.Posts);
        Assert.Equal(0, views);
        Assert.Equal(said, sent.ToArray());
    }
}
