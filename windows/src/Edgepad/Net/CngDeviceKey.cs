using System.Security.Cryptography;

namespace Edgepad.Net;

/// <summary>
/// This laptop's remote access ECDSA P-256 device key, kept non-exportable inside Windows CNG.
/// The private half never leaves the provider.
/// </summary>
internal sealed class CngDeviceKey : IDeviceKey, IDisposable
{
    /// <summary>The persisted CNG key name for this user's remote access device identity.</summary>
    public const string KeyName = "edgepad-remote-device";

    private const int CoordinateBytes = 32;

    private readonly string name;
    private readonly Lock gate = new();
    private readonly CngKey key;
    private readonly ECDsaCng ecdsa;
    private readonly byte[] publicKey;
    private bool disposed;

    /// <summary>Opens the existing non-exportable key or creates a new one under <paramref name="name"/>.</summary>
    public CngDeviceKey(string name = KeyName)
    {
        if (string.IsNullOrWhiteSpace(name))
        {
            throw new ArgumentException("A CNG key name is required", nameof(name));
        }

        this.name = name;
        key = OpenOrCreate(name);
        ECDsaCng? signing = null;
        try
        {
            signing = new ECDsaCng(key);
            var q = signing.ExportParameters(includePrivateParameters: false).Q;
            if (q.X is not { Length: CoordinateBytes } x || q.Y is not { Length: CoordinateBytes } y)
            {
                throw new CryptographicException("The remote access device public key is invalid");
            }

            publicKey = [0x04, .. x, .. y];
            ecdsa = signing;
        }
        catch
        {
            signing?.Dispose();
            key.Dispose();
            throw;
        }
    }

    /// <inheritdoc />
    public byte[] PublicKey => [.. publicKey];

    /// <inheritdoc />
    public byte[] Sign(byte[] data)
    {
        ArgumentNullException.ThrowIfNull(data);
        lock (gate)
        {
            ObjectDisposedException.ThrowIf(disposed, this);
            return ecdsa.SignData(data, HashAlgorithmName.SHA256, DSASignatureFormat.IeeeP1363FixedFieldConcatenation);
        }
    }

    /// <summary>Deletes this persisted device key from Windows CNG and disposes this instance.</summary>
    public void Delete()
    {
        lock (gate)
        {
            if (!disposed)
            {
                disposed = true;
                ecdsa.Dispose();
                key.Delete();
                key.Dispose();
                return;
            }

            DeleteExisting(name);
        }
    }

    /// <summary>Deletes a persisted device key by name if it exists in Windows CNG.</summary>
    public static void DeleteExisting(string keyName = KeyName)
    {
        var provider = CngProvider.MicrosoftSoftwareKeyStorageProvider;
        if (CngKey.Exists(keyName, provider))
        {
            using var stored = CngKey.Open(keyName, provider);
            stored.Delete();
        }
    }

    /// <inheritdoc />
    public void Dispose()
    {
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            disposed = true;
            ecdsa.Dispose();
            key.Dispose();
        }
    }

    private static CngKey OpenOrCreate(string keyName)
    {
        var provider = CngProvider.MicrosoftSoftwareKeyStorageProvider;
        if (CngKey.Exists(keyName, provider))
        {
            var existing = CngKey.Open(keyName, provider);
            if (existing.Algorithm == CngAlgorithm.ECDsaP256 && existing.ExportPolicy == CngExportPolicies.None)
            {
                return existing;
            }

            existing.Dispose();
            throw new CryptographicException("The stored remote access device key is invalid");
        }

        var parameters = new CngKeyCreationParameters
        {
            ExportPolicy = CngExportPolicies.None,
            KeyCreationOptions = CngKeyCreationOptions.None,
            KeyUsage = CngKeyUsages.Signing,
            Provider = provider,
        };
        return CngKey.Create(CngAlgorithm.ECDsaP256, keyName, parameters);
    }
}
