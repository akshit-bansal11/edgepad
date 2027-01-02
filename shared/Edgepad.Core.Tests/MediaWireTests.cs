using System.Buffers.Binary;
using System.Globalization;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

/// <summary>Runs protocol/media-vectors.txt, the same records the Android suite runs.</summary>
public sealed class MediaWireTests
{
    public static TheoryData<string> Records() => [.. Lines().Where(line => !line.StartsWith("REJECT", StringComparison.Ordinal))];

    public static TheoryData<string> Rejected() => [.. Lines().Where(line => line.StartsWith("REJECT", StringComparison.Ordinal))];

    [Theory]
    [MemberData(nameof(Records))]
    public void RoundTripsTheGoldenBytes(string line)
    {
        var (fields, bytes) = Split(line);
        var second = fields[0] == "SECOND";
        fields = second ? fields[1..] : fields;
        var bySink = fields[0] == "SINK";
        var (type, payload, fromSink) = Parse(bySink ? fields[1..] : fields);
        fromSink |= bySink;

        Assert.Equal(bytes, MediaWire.Encode(type, payload));
        var read = MediaWire.Read(new MemoryStream(bytes), fromSink, phoneScreen: !second, secondScreen: second);
        Assert.Equal(type, read.Type);
        Assert.Equal(payload, read.Payload);
    }

    [Theory]
    [MemberData(nameof(Rejected))]
    public void RefusesARejectedRecord(string line)
    {
        var (fields, bytes) = Split(line);

        // The word names the end that reads, so the record came from the other one.
        var second = fields.Contains("SECOND");
        Assert.Throws<InvalidDataException>(() =>
            MediaWire.Read(new MemoryStream(bytes), fields[1] == "source", phoneScreen: !second, secondScreen: second));
    }

    [Theory]
    [InlineData("08 05 00 00 00 01 00 80 ff ff", true)]
    [InlineData("0a 02 00 00 00 68 69", true)]
    [InlineData("0c 01 00 00 00 01", false)]
    public void ControlCrossesOnlyOnThePhonesScreen(string hex, bool fromSink) =>
        Assert.Throws<InvalidDataException>(() =>
            MediaWire.Read(new MemoryStream(Convert.FromHexString(hex.Replace(" ", "", StringComparison.Ordinal))), fromSink));

    [Theory]
    [InlineData("07")]
    [InlineData("0d")]
    [InlineData("c2 85")]
    [InlineData("ff")]
    public void TextWithAControlCharacterOrBadUtf8IsRefused(string hex)
    {
        var record = MediaWire.Encode(MediaType.Text, Convert.FromHexString(hex.Replace(" ", "", StringComparison.Ordinal)));

        Assert.Throws<InvalidDataException>(() => MediaWire.Read(new MemoryStream(record), fromSink: true, phoneScreen: true));
    }

    [Fact]
    public void OnlyAPhonesScreenSaysItsSoundIsElsewhere()
    {
        var record = MediaWire.Encode(MediaType.Sound, [MediaWire.SoundElsewhere]);

        Assert.Equal(MediaType.Sound, MediaWire.Read(new MemoryStream(record), fromSink: false, phoneScreen: true).Type);
        Assert.Throws<InvalidDataException>(() => MediaWire.Read(new MemoryStream(record), fromSink: false));
        Assert.Throws<InvalidDataException>(() => MediaWire.Read(new MemoryStream(record), fromSink: true, phoneScreen: true));
    }

    [Fact]
    public void ACutRecordEndsTheStream() =>
        Assert.Throws<EndOfStreamException>(() => MediaWire.Read(new MemoryStream([4, 4, 0, 0, 0, 1]), fromSink: true));

    private static string[] Lines() => Fixtures.Lines("media-vectors.txt");

    private static (string[] Fields, byte[] Bytes) Split(string line)
    {
        var halves = line.Split('=');
        return (
            halves[0].Split(' ', StringSplitOptions.RemoveEmptyEntries),
            Convert.FromHexString(halves[1].Replace(" ", "", StringComparison.Ordinal)));
    }

    private static (MediaType Type, byte[] Payload, bool FromSink) Parse(string[] fields)
    {
        uint Field(int i) => uint.Parse(fields[i], CultureInfo.InvariantCulture);

        uint Signed(int i) => unchecked((ushort)short.Parse(fields[i], CultureInfo.InvariantCulture));

        byte[] Words(params uint[] values)
        {
            var bytes = new byte[values.Length * 2];
            for (var i = 0; i < values.Length; i++)
            {
                BinaryPrimitives.WriteUInt16LittleEndian(bytes.AsSpan(i * 2), (ushort)values[i]);
            }

            return bytes;
        }

        byte[] Sequence()
        {
            var bytes = new byte[4];
            BinaryPrimitives.WriteUInt32LittleEndian(bytes, Field(1));
            return bytes;
        }

        return fields[0] switch
        {
            "POINTER" => (MediaType.Pointer, [(byte)Field(1), .. Words(Field(2), Field(3))], true),
            "SCROLL" => (
                MediaType.Scroll,
                [.. Words(Field(1), Field(2), Signed(3), Signed(4))],
                true),
            "TEXT" => (MediaType.Text, Convert.FromHexString(fields[1]), true),
            "KEY" => (MediaType.Key, [(byte)Field(1), (byte)Field(2)], true),
            "CONTROL" => (MediaType.Control, [(byte)Field(1)], false),
            "REQUEST" => (MediaType.Request, Words(Field(1), Field(2)), true),
            "CONFIG" => (MediaType.Config, [.. Words(Field(1), Field(2)), (byte)Field(3)], false),
            "FRAME" => (
                MediaType.Frame,
                [.. Sequence(), (byte)Field(2), .. Words(Field(3)), .. Convert.FromHexString(fields[4])],
                false),
            "ACK" => (MediaType.Ack, Sequence(), true),
            "KEYFRAME" => (MediaType.Keyframe, [], true),
            "STATE" => (MediaType.State, [(byte)Field(1)], false),
            "ALIVE" => (MediaType.Alive, [], false),
            "SOUND" => (MediaType.Sound, [(byte)Field(1)], false),
            // A sink's MODE is the choice alone; a source's carries its flags.
            "MODE" => (MediaType.Mode, fields.Length == 2 ? [(byte)Field(1)] : [(byte)Field(1), (byte)Field(2)], fields.Length == 2),
            "LEVEL" => (MediaType.Level, [(byte)Field(1), (byte)Field(2)], false),
            "AUDIO" => (MediaType.Audio, Convert.FromHexString(fields[1]), false),
            "RATE" => (MediaType.Rate, [(byte)Field(1), (byte)Field(2)], true),
            _ => throw new InvalidDataException($"Unknown fixture record {fields[0]}"),
        };
    }
}
