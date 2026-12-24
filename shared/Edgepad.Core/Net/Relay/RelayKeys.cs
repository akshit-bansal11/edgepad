using System.Security.Cryptography;

namespace Edgepad.Net;

/// <summary>
/// What a relay is told of a pairing: an id to meet under and a token to prove the two belong together, both from the
/// pairing key by HKDF-SHA256, which gives nothing back about the key. Checked against protocol/relay-vectors.txt
/// here and on the phone. Neither is ever logged.
/// </summary>
internal static class RelayKeys
{
    public static string Id(byte[] pairingKey) => Derive(pairingKey, "edgepad relay id v1"u8, 16);

    public static string Token(byte[] pairingKey) => Derive(pairingKey, "edgepad relay token v1"u8, 32);

    private static string Derive(byte[] pairingKey, ReadOnlySpan<byte> info, int length)
    {
        Span<byte> output = stackalloc byte[length];
        HKDF.DeriveKey(HashAlgorithmName.SHA256, pairingKey, output, [], info);
        return Convert.ToHexStringLower(output);
    }
}
