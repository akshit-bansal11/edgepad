using System.Buffers.Binary;
using Edgepad.Net;
using Edgepad.Protocol;

namespace Edgepad.Streaming;

/// <summary>What shows the video a sink receives. Called on the sink's reading thread only.</summary>
internal interface ISinkPicture
{
    /// <summary>REQUEST has gone out: the moment for what a sink says next, RATE.</summary>
    void Requested()
    {
    }

    /// <summary>The size of the pictures that follow; the next one is a key frame.</summary>
    void Configure(int width, int height);

    /// <summary>The pictures a second the source said with the size.</summary>
    void Rate(int fps)
    {
    }

    /// <summary>How long the source says its last picture took to be acknowledged, in ms; 65535 when it does not know.</summary>
    void Delay(int ms)
    {
    }

    /// <summary>One access unit, Annex B.</summary>
    void Show(byte[] unit);

    /// <summary>The source's state. Anything but live takes the picture away at once.</summary>
    void State(MediaCode code);

    /// <summary>The source's once-a-second sign of life.</summary>
    void Alive()
    {
    }

    /// <summary>Whether the phone allows control. Only the phone's screen says.</summary>
    void Control(bool allowed)
    {
    }

    /// <summary>A volume or brightness as the source has it now. Only the phone's screen says.</summary>
    void Level(LevelKind kind, byte value)
    {
    }

    /// <summary>Whether the source can send its sound. Only a screen says.</summary>
    void Sound(bool offered)
    {
    }

    /// <summary>The source cannot send its sound, and it can be had over Bluetooth. Only a phone's screen says.</summary>
    void SoundElsewhere()
    {
    }

    /// <summary>A piece of the source's sound, as <see cref="MediaType.Audio"/> holds it. Must not block.</summary>
    void Audio(byte[] pcm)
    {
    }
}

/// <summary>
/// The sink of a media socket: asks, then reads the source's records, each checked for order, size and rate before it
/// reaches the picture, and acknowledges every frame. A source silent for <c>patience</c> is closed.
/// </summary>
internal static class MediaSink
{
    private const int MinSide = 160;
    private const int MaxSide = 4096;
    private const int MaxFps = RateControl.MaxFps;

    /// <summary>Sixty pictures, the once-a-second ALIVE and the odd CONFIG or STATE fit well under it.</summary>
    internal const int MaxRecordsPerSecond = 200;

    /// <summary>AUDIO is counted apart: a hundred a second as a rule, and more after a stall.</summary>
    internal const int MaxAudioPerSecond = 500;

    /// <summary>Each CONFIG and each state but live costs a new decoder.</summary>
    internal const int MaxRestartsPerSecond = 4;

    private const int FrameHeader = 7;

    public static void Run(
        FrameStream frames, ISinkPicture picture, int maxWidth, int maxHeight, TimeSpan patience, Action close, bool phoneScreen = false)
    {
        var request = new byte[4];
        BinaryPrimitives.WriteUInt16LittleEndian(request, (ushort)maxWidth);
        BinaryPrimitives.WriteUInt16LittleEndian(request.AsSpan(2), (ushort)maxHeight);
        frames.SendRaw(MediaWire.Encode(MediaType.Request, request));
        picture.Requested();

        using var silence = new Timer(_ => close(), null, patience, Timeout.InfiniteTimeSpan);
        var configured = false;
        var needKey = true;
        var asked = false;
        var (second, records, sounds, restarts) = (Environment.TickCount64, 0, 0, 0);
        while (true)
        {
            var (type, payload) = MediaWire.Read(frames.Input, fromSink: false, phoneScreen);
            silence.Change(patience, Timeout.InfiniteTimeSpan);
            // A fixed one-second window, not a sliding one: a burst across its edge passes up to twice the cap.
            if (Environment.TickCount64 - second >= 1000)
            {
                (second, records, sounds, restarts) = (Environment.TickCount64, 0, 0, 0);
            }

            if (type == MediaType.Audio ? ++sounds > MaxAudioPerSecond : ++records > MaxRecordsPerSecond)
            {
                throw new InvalidDataException("A media source sends too fast");
            }

            switch (type)
            {
                case MediaType.Config:
                    var width = BinaryPrimitives.ReadUInt16LittleEndian(payload);
                    var height = BinaryPrimitives.ReadUInt16LittleEndian(payload.AsSpan(2));
                    // Either way up: a phone held upright is as tall as the asked width.
                    if (!Allowed(width) || !Allowed(height) || payload[4] is 0 or > MaxFps
                        || Math.Max(width, height) > Math.Max(maxWidth, maxHeight) || Math.Min(width, height) > Math.Min(maxWidth, maxHeight))
                    {
                        throw new InvalidDataException("A media source's CONFIG is out of range");
                    }

                    Restarted(ref restarts);
                    picture.Rate(payload[4]);
                    picture.Configure(width, height);
                    (configured, needKey, asked) = (true, true, false);
                    break;

                case MediaType.Frame:
                    if (!configured || !IsAnnexB(payload.AsSpan(FrameHeader)))
                    {
                        throw new InvalidDataException("A media source's FRAME came before CONFIG or is not Annex B");
                    }

                    picture.Delay(BinaryPrimitives.ReadUInt16LittleEndian(payload.AsSpan(5)));
                    if (!needKey || (payload[4] & 1) != 0)
                    {
                        needKey = asked = false;
                        picture.Show(payload[FrameHeader..]);
                    }
                    else if (!asked)
                    {
                        asked = true;
                        frames.SendRaw(MediaWire.Encode(MediaType.Keyframe, []));
                    }

                    // Once per frame, shown or dropped.
                    frames.SendRaw(MediaWire.Encode(MediaType.Ack, payload.AsSpan(0, 4)));
                    break;

                case MediaType.State:
                    var code = (MediaCode)payload[0];
                    if (code is < MediaCode.Live or > MediaCode.Failed)
                    {
                        throw new InvalidDataException("A media source's STATE is unknown");
                    }

                    if (code != MediaCode.Live)
                    {
                        Restarted(ref restarts);
                    }

                    needKey |= code != MediaCode.Live;
                    picture.State(code);
                    break;

                case MediaType.Alive:
                    picture.Alive();
                    break;

                case MediaType.Control:
                    picture.Control(payload[0] == 1);
                    break;

                case MediaType.Level:
                    picture.Level((LevelKind)payload[0], payload[1]);
                    break;

                case MediaType.Sound when payload[0] == MediaWire.SoundElsewhere:
                    picture.SoundElsewhere();
                    break;

                case MediaType.Sound:
                    picture.Sound(payload[0] == 1);
                    break;

                case MediaType.Audio:
                    picture.Audio(payload);
                    break;
            }
        }

        static bool Allowed(int side) => side is >= MinSide and <= MaxSide && (side & 1) == 0;

        static void Restarted(ref int restarts)
        {
            if (++restarts > MaxRestartsPerSecond)
            {
                throw new InvalidDataException("A media source starts over too often");
            }
        }

        static bool IsAnnexB(ReadOnlySpan<byte> unit) => unit is [0, 0, 1, ..] or [0, 0, 0, 1, ..];
    }
}
