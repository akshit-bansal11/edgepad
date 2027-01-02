using System.Buffers.Text;
using System.Security.Cryptography;
using System.Text;

namespace Edgepad.Net;

/// <summary>This device's remote access key: ECDSA P-256, kept where it cannot be read out.</summary>
internal interface IDeviceKey
{
    /// <summary>The public half as 65 bytes, <c>04 || X || Y</c>.</summary>
    byte[] PublicKey { get; }

    /// <summary>The 64 byte IEEE P1363 signature (<c>r || s</c>) of <paramref name="data"/>, hashed with SHA-256.</summary>
    byte[] Sign(byte[] data);
}

/// <summary>Which way a sealed signalling message goes; each way has its own key.</summary>
internal enum SignalDirection
{
    PhoneToLaptop,
    LaptopToPhone,
}

/// <summary>Who a sealed message is between, each an id of 32 hex characters; all of it is bound into the message.</summary>
internal readonly record struct SignalRoute(string AccountId, string From, string To, string Sid);

/// <summary>
/// The texts a device signs to the signalling server and the sealing of what the two devices say through it
/// (PROTOCOL.md, "Remote access (direct)"). Checked against protocol/remote-vectors.txt here and on the phone.
/// Nothing here logs, and no exception carries a value.
/// </summary>
internal static class RemoteCrypto
{
    /// <summary>The longest <c>body</c> the server passes on, in characters.</summary>
    public const int MaxBodyLength = 8192;

    private const int KeyLength = 32;
    private const int IdBytes = 16;
    private const int NonceLength = 12;
    private const int TagLength = 16;
    private const int PublicKeyLength = 65;

    // base64url characters of 65, 32 and 16 bytes.
    private const int PublicKeyChars = 87;
    private const int ServerNonceChars = 43;
    private const int ExchangeNonceChars = 22;

    // A nonce, a tag and at least one byte of text.
    private const int MinBodyLength = 39;

    /// <summary>The longest text <see cref="Seal"/> takes: what still fits in <see cref="MaxBodyLength"/>.</summary>
    public const int MaxJsonLength = (MaxBodyLength * 3 / 4) - NonceLength - TagLength;

    /// <summary>16 random bytes as 32 lowercase hex digits: an account, device or session id.</summary>
    public static string NewId() => Convert.ToHexStringLower(RandomNumberGenerator.GetBytes(IdBytes));

    public static bool IsId(string? text) =>
        text is { Length: IdBytes * 2 } && text.All(c => char.IsAsciiDigit(c) || c is >= 'a' and <= 'f');

    /// <summary>True for an <c>np</c> or <c>nl</c>: 16 bytes of base64url.</summary>
    public static bool IsExchangeNonce(string? text) => IsBase64Url(text, ExchangeNonceChars, ExchangeNonceChars);

    public static bool IsPublicKey(string? text)
    {
        if (!IsBase64Url(text, PublicKeyChars, PublicKeyChars))
        {
            return false;
        }

        try
        {
            var bytes = Base64Url.DecodeFromChars(text);
            return bytes.Length == PublicKeyLength && bytes[0] == 4;
        }
        catch (FormatException)
        {
            return false;
        }
    }

    /// <summary>What a listed device signs to sign in.</summary>
    public static byte[] AuthText(string host, string accountId, string dev, string nonce)
    {
        Require(IsHost(host) && IsId(accountId) && IsId(dev) && IsBase64Url(nonce, ServerNonceChars, ServerNonceChars));
        return Encoding.UTF8.GetBytes(string.Join('\n', "edgepad-auth-v1", host, accountId, dev, nonce));
    }

    /// <summary>What a laptop signs to create its account.</summary>
    public static byte[] CreateText(string host, string accountId, string dev, string nonce, string pk)
    {
        Require(IsHost(host) && IsId(accountId) && IsId(dev) && IsBase64Url(nonce, ServerNonceChars, ServerNonceChars) && IsPublicKey(pk));
        return Encoding.UTF8.GetBytes(string.Join('\n', "edgepad-create-v1", host, accountId, dev, nonce, pk));
    }

    /// <summary>The <c>body</c> of one message: a random nonce, then <paramref name="json"/> under AES-256-GCM.</summary>
    public static string Seal(byte[] pairingKey, SignalDirection direction, SignalRoute route, byte[] json) =>
        SealWith(RandomNumberGenerator.GetBytes(NonceLength), pairingKey, direction, route, json);

    /// <summary>For the vectors only: a nonce used twice under one key gives the key's secrets away.</summary>
    internal static string SealWith(byte[] nonce, byte[] pairingKey, SignalDirection direction, SignalRoute route, byte[] json)
    {
        Require(nonce.Length == NonceLength && pairingKey.Length == KeyLength && IsRoute(route));
        Require(json.Length is > 0 and <= MaxJsonLength);

        var sealedBytes = new byte[NonceLength + json.Length + TagLength];
        nonce.CopyTo(sealedBytes, 0);
        var key = Key(pairingKey, direction);
        try
        {
            using var aes = new AesGcm(key, TagLength);
            aes.Encrypt(nonce, json, sealedBytes.AsSpan(NonceLength, json.Length), sealedBytes.AsSpan(NonceLength + json.Length), Aad(route));
        }
        finally
        {
            CryptographicOperations.ZeroMemory(key);
        }

        return Base64Url.EncodeToString(sealedBytes);
    }

    /// <summary>
    /// False, with nothing to tell apart why, for a body that is too long or short, not base64url, changed, sealed
    /// the other way or for another route: the caller drops it silently.
    /// </summary>
    public static bool TryOpen(byte[] pairingKey, SignalDirection direction, SignalRoute route, string body, out byte[] json)
    {
        json = [];
        if (pairingKey.Length != KeyLength || !IsRoute(route) || !IsBase64Url(body, MinBodyLength, MaxBodyLength))
        {
            return false;
        }

        var key = Key(pairingKey, direction);
        try
        {
            var bytes = Base64Url.DecodeFromChars(body);
            var plain = new byte[bytes.Length - NonceLength - TagLength];
            using var aes = new AesGcm(key, TagLength);
            aes.Decrypt(bytes.AsSpan(0, NonceLength), bytes.AsSpan(NonceLength, plain.Length), bytes.AsSpan(NonceLength + plain.Length), plain, Aad(route));
            json = plain;
            return true;
        }
        catch (Exception e) when (e is FormatException or CryptographicException)
        {
            return false;
        }
        finally
        {
            CryptographicOperations.ZeroMemory(key);
        }
    }

    internal static byte[] Key(byte[] pairingKey, SignalDirection direction)
    {
        var info = direction == SignalDirection.PhoneToLaptop ? "edgepad remote signal v1 p2l"u8 : "edgepad remote signal v1 l2p"u8;
        var key = new byte[KeyLength];
        HKDF.DeriveKey(HashAlgorithmName.SHA256, pairingKey, key, [], info);
        return key;
    }

    private static byte[] Aad(SignalRoute route) =>
        Encoding.UTF8.GetBytes(string.Join('\n', "edgepad-signal-v1", route.AccountId, route.From, route.To, route.Sid));

    // Ids only, so no part can hold the line feed that separates them.
    private static bool IsRoute(SignalRoute route) => IsId(route.AccountId) && IsId(route.From) && IsId(route.To) && IsId(route.Sid);

    private static bool IsHost(string host) => host.Length is > 0 and <= 255 && !host.Contains('\n', StringComparison.Ordinal);

    private static bool IsBase64Url([System.Diagnostics.CodeAnalysis.NotNullWhen(true)] string? text, int min, int max) =>
        text is not null && text.Length >= min && text.Length <= max && text.All(c => char.IsAsciiLetterOrDigit(c) || c is '-' or '_');

    private static void Require(bool ok)
    {
        if (!ok)
        {
            throw new ArgumentException("A remote access value has the wrong shape or size");
        }
    }
}
