using System.Security.Cryptography;
using System.Text;
using Edgepad.Dashboard;
using Edgepad.Platform;

namespace Edgepad.Trust;

/// <summary>
/// Keeps the Wi-Fi and USB pairing keys encrypted at rest on Linux: AES-GCM under one random 32-byte wrapping key that
/// lives in the desktop's Secret Service (GNOME Keyring, KWallet), stored as nonce|cipher|tag. A copy of
/// <c>pairings.txt</c> alone then does not let anyone resume a phone's link. With no keyring answering, or a locked one,
/// <see cref="Protect"/> is null and <see cref="PairedLinks"/> keeps the keys plain in its private file, as before; a key
/// whose wrapping key is gone reads as no pairing, so that phone pairs again. A key whose keyring is only locked is not
/// gone (<see cref="Locked"/>): that phone is asked to try again later. Never throws.
/// </summary>
/// <param name="wrappingKey">
/// The 32-byte wrapping key, or null when it cannot be had; true asks for it to be made when there is none yet.
/// The keyring by default (<see cref="KeyringWrappingKey"/>); a seam for tests.
/// </param>
/// <param name="keyringLocked">Whether the last null from <paramref name="wrappingKey"/> was a locked keyring; a seam for tests.</param>
internal sealed class LinuxKeyProtector(Func<bool, byte[]?> wrappingKey, Func<bool>? keyringLocked = null) : IKeyProtector
{
    private const int KeySize = 32;
    private const int NonceSize = 12;
    private const int TagSize = 16;

    private int unencryptedLogged;

    public LinuxKeyProtector()
        : this(new KeyringWrappingKey(new DbusSecretService(Bus.OnSession())))
    {
    }

    private LinuxKeyProtector(KeyringWrappingKey keyring)
        : this(keyring.Get, () => keyring.Locked)
    {
    }

    public string Scheme => "secretservice";

    public bool Locked => keyringLocked?.Invoke() ?? false;

    public byte[]? Protect(byte[] key)
    {
        if (wrappingKey(true) is not { Length: KeySize } wrap)
        {
            if (Interlocked.Exchange(ref unencryptedLogged, 1) == 0)
            {
                Log.Write("No keyring answered, so pairing keys are stored unencrypted, in a file only this account can open");
            }

            return null;
        }

        try
        {
            var stored = new byte[NonceSize + key.Length + TagSize];
            var nonce = stored.AsSpan(0, NonceSize);
            RandomNumberGenerator.Fill(nonce);
            using var aes = new AesGcm(wrap, TagSize);
            aes.Encrypt(nonce, key, stored.AsSpan(NonceSize, key.Length), stored.AsSpan(NonceSize + key.Length, TagSize));
            return stored;
        }
        catch (CryptographicException)
        {
            return null;
        }
    }

    public byte[]? Unprotect(byte[] stored)
    {
        if (stored.Length < NonceSize + TagSize || wrappingKey(false) is not { Length: KeySize } wrap)
        {
            return null;
        }

        try
        {
            var key = new byte[stored.Length - NonceSize - TagSize];
            using var aes = new AesGcm(wrap, TagSize);
            aes.Decrypt(stored.AsSpan(0, NonceSize), stored.AsSpan(NonceSize, key.Length), stored.AsSpan(NonceSize + key.Length, TagSize), key);
            return key;
        }
        catch (CryptographicException)
        {
            // A wrong wrapping key or a changed byte: the tag does not match.
            return null;
        }
    }
}

/// <summary>
/// The pairing keys' wrapping key in the Secret Service, one item tagged <c>application=me.akshitbansal.edgepad</c>,
/// <c>kind=pairing-key-wrap</c>, kept as base64 text. Read once and then held in memory, so the keyring is not asked on
/// every connection. Made only when no such item exists at all: a locked one is never replaced, or every key it sealed
/// would be lost.
/// </summary>
internal sealed class KeyringWrappingKey(ISecretService service, Func<long>? clockMs = null)
{
    private const int KeySize = 32;

    private static readonly Dictionary<string, string> Attributes = new(StringComparer.Ordinal)
    {
        ["application"] = "me.akshitbansal.edgepad",
        ["kind"] = "pairing-key-wrap",
    };

    private readonly Lock gate = new();
    private byte[]? key;
    private bool locked;
    private long failedAt = long.MinValue;

    /// <summary>
    /// True when the last read could not get the key for now: no answer from the keyring, a locked item, or a failed read.
    /// The key is not lost, and opens once the keyring answers. False once the keyring answered with the key, or with none.
    /// </summary>
    public bool Locked
    {
        get
        {
            lock (gate)
            {
                return locked;
            }
        }
    }

    /// <summary>How long a read that could not get the key for now stands before the keyring is asked again.</summary>
    internal const long RetryMs = 10_000;

    // PairedLinks asks under its lock, and a keyring that is starting or hung would otherwise cost every lookup and write
    // up to the bus's 2 s deadline. Locked keeps the last read's answer meanwhile.
    public byte[]? Get(bool create)
    {
        lock (gate)
        {
            if (key is not null)
            {
                return key;
            }

            var at = clockMs?.Invoke() ?? Environment.TickCount64;
            if (failedAt != long.MinValue && at - failedAt < RetryMs)
            {
                return null;
            }

            key = Read(create);

            // Only "not now" stands: no item, or no Secret Service at all, is a quick answer and stays fresh.
            failedAt = key is null && locked ? at : long.MinValue;
            return key;
        }
    }

    private byte[]? Read(bool create)
    {
        // Not now, until the keyring says otherwise: no answer (it may still be starting after login), a locked item, or a
        // failed read all leave the key to open later. Only no item at all, or one that is not a key, is a key gone.
        // A bus with no Secret Service at all (nothing installed or activatable) is gone, not slow: those phones are told
        // to pair again and the owner is told why, rather than hearing "try again" forever.
        locked = true;
        if (service.OpenSession() is not { } session)
        {
            locked = !service.IsAbsent;
            return null;
        }

        if (service.Search(Attributes) is not { } found)
        {
            return null;
        }

        if (found.Unlocked.Length > 0)
        {
            if (service.GetSecret(found.Unlocked[0], session) is not { } secret)
            {
                return null;
            }

            locked = false;
            return Decode(secret);
        }

        if (found.Locked.Length > 0)
        {
            return null;
        }

        locked = false;
        if (!create || service.DefaultCollection() is not { } collection || collection == "/")
        {
            return null;
        }

        var fresh = RandomNumberGenerator.GetBytes(KeySize);
        if (service.Create(collection, session, "Edgepad pairing keys", Attributes, Encoding.ASCII.GetBytes(Convert.ToBase64String(fresh))))
        {
            return fresh;
        }

        // A locked collection answers with an unlock prompt, which is never run, so the owner sees nothing: "not now". Get
        // waits RetryMs and asks again, which also covers a keyring too slow to answer the first time; an unrun prompt
        // makes no item, so a retry never leaves two keys.
        locked = true;
        return null;
    }

    private static byte[]? Decode(byte[] secret)
    {
        try
        {
            var bytes = Convert.FromBase64String(Encoding.ASCII.GetString(secret));
            return bytes.Length == KeySize ? bytes : null;
        }
        catch (FormatException)
        {
            return null;
        }
    }
}
