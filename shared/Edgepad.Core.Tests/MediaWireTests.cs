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
        var bySink = fields[0] == "SINK";
        var (type, payload, fromSink) = Parse(bySink ? fields[1..] : fields);
        fromSink |= bySink;

        Assert.Equal(bytes, MediaWire.Encode(type, payload));
        var read = MediaWire.Read(new MemoryStream(bytes), fromSink);
        Assert.Equal(type, read.Type);
        Assert.Equal(payload, read.Payload);
    }

    [Theory]
    [MemberData(nameof(Rejected))]
    public void RefusesARejectedRecord(string line)
    {
        var (fields, bytes) = Split(line);

        // The word names the end that reads, so the record came from the other one.
        Assert.Throws<InvalidDataException>(() => MediaWire.Read(new MemoryStream(bytes), fields[1] == "source"));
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
            "RATE" => (MediaType.Rate, [(byte)Field(1), (byte)Field(2)], true),
            _ => throw new InvalidDataException($"Unknown fixture record {fields[0]}"),
        };
    }
}
