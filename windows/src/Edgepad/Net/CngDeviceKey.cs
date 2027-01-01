using System.Security.Cryptography;

namespace Edgepad.Net;

/// <summary>
/// This laptop's remote access key, in the Windows key store for this user, made on first use with no export
/// policy: it signs, and its private half cannot be read out. A copy of Edgepad's files holds nothing of it.
/// </summary>
internal sealed class CngDeviceKey(string name = CngDeviceKey.DefaultName) : IDeviceKey
{
    public const string DefaultName = "edgepad-remote-device";

    public byte[] PublicKey
    {
        get
        {
            using var key = CngKey.Exists(name) ? CngKey.Open(name) : Create();
            using var ecdsa = new ECDsaCng(key);
            var point = ecdsa.ExportParameters(false).Q;
            if (point.X is not { Length: 32 } x || point.Y is not { Length: 32 } y)
            {
                throw new CryptographicException("The device key is not a P-256 key");
            }

            return [4, .. x, .. y];
        }
    }

    /// <summary>Throws <see cref="CryptographicException"/> when there is no key: one is never made to sign with.</summary>
    public byte[] Sign(byte[] data)
    {
        using var key = CngKey.Open(name);
        using var ecdsa = new ECDsaCng(key);
        return ecdsa.SignData(data, HashAlgorithmName.SHA256);
    }

    public void Delete()
    {
        if (CngKey.Exists(name))
        {
            using var key = CngKey.Open(name);
            key.Delete();
        }
    }

    private CngKey Create() => CngKey.Create(
        CngAlgorithm.ECDsaP256,
        name,
        new CngKeyCreationParameters { ExportPolicy = CngExportPolicies.None, KeyUsage = CngKeyUsages.Signing });
}
