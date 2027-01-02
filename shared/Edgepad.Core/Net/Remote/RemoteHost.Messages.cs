using System.Buffers;
using System.Text;
using System.Text.Json;

namespace Edgepad.Net;

internal sealed partial class RemoteHost
{
    private static readonly JsonDocumentOptions ParseOptions = new()
    {
        AllowTrailingCommas = false,
        CommentHandling = JsonCommentHandling.Disallow,
        MaxDepth = 2,
    };

    private static bool TryParseSealed(byte[] json, out string? helloNp, out string? offerNp, out string? offerNl, out string? offerSdp)
    {
        helloNp = null;
        offerNp = null;
        offerNl = null;
        offerSdp = null;

        try
        {
            using var doc = JsonDocument.Parse(json, ParseOptions);
            var root = doc.RootElement;
            if (root.ValueKind != JsonValueKind.Object)
            {
                return false;
            }

            var fields = new Dictionary<string, JsonElement>(StringComparer.Ordinal);
            foreach (var prop in root.EnumerateObject())
            {
                if (!fields.TryAdd(prop.Name, prop.Value))
                {
                    return false;
                }
            }

            if (!fields.TryGetValue("k", out var kindEl) || kindEl.ValueKind != JsonValueKind.String)
            {
                return false;
            }

            switch (kindEl.GetString())
            {
                case "hello":
                    if (fields.Count != 2 || !fields.TryGetValue("np", out var hnp) || hnp.ValueKind != JsonValueKind.String)
                    {
                        return false;
                    }

                    var hnpValue = hnp.GetString();
                    if (!RemoteCrypto.IsExchangeNonce(hnpValue))
                    {
                        return false;
                    }

                    helloNp = hnpValue;
                    return true;

                case "offer":
                    if (fields.Count != 4
                        || !fields.TryGetValue("np", out var onp) || onp.ValueKind != JsonValueKind.String
                        || !fields.TryGetValue("nl", out var onl) || onl.ValueKind != JsonValueKind.String
                        || !fields.TryGetValue("sdp", out var osdp) || osdp.ValueKind != JsonValueKind.String)
                    {
                        return false;
                    }

                    var npValue = onp.GetString();
                    var nlValue = onl.GetString();
                    var sdpValue = osdp.GetString();
                    if (!RemoteCrypto.IsExchangeNonce(npValue)
                        || !RemoteCrypto.IsExchangeNonce(nlValue)
                        || sdpValue is null
                        || Encoding.UTF8.GetByteCount(sdpValue) is 0 or > RtcPeer.MaxSdp)
                    {
                        return false;
                    }

                    offerNp = npValue;
                    offerNl = nlValue;
                    offerSdp = sdpValue;
                    return true;

                default:
                    return false;
            }
        }
        catch (JsonException)
        {
            return false;
        }
    }

    private static byte[] EncodeReady(string np, string nl)
    {
        var buffer = new ArrayBufferWriter<byte>(128);
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("k", "ready");
            writer.WriteString("np", np);
            writer.WriteString("nl", nl);
            writer.WriteEndObject();
        }

        return buffer.WrittenSpan.ToArray();
    }

    private static byte[] EncodeAnswer(string np, string nl, string sdp)
    {
        var buffer = new ArrayBufferWriter<byte>(Math.Min(RemoteCrypto.MaxJsonLength, sdp.Length + 128));
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("k", "answer");
            writer.WriteString("np", np);
            writer.WriteString("nl", nl);
            writer.WriteString("sdp", sdp);
            writer.WriteEndObject();
        }

        return buffer.WrittenSpan.ToArray();
    }

    private static byte[] EncodeNo(string np, string why)
    {
        var buffer = new ArrayBufferWriter<byte>(96);
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("k", "no");
            writer.WriteString("np", np);
            writer.WriteString("why", why);
            writer.WriteEndObject();
        }

        return buffer.WrittenSpan.ToArray();
    }
}
