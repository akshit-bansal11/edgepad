using System.Security.Cryptography;
using Edgepad.Net;
using Xunit;

namespace Edgepad.Tests;

public sealed class CngDeviceKeyTests : IDisposable
{
    private static readonly byte[] Data = [1, 2, 3];

    private readonly string name = "edgepad-test-" + Guid.NewGuid().ToString("N");
    private readonly CngDeviceKey key;

    public CngDeviceKeyTests() => key = new CngDeviceKey(name);

    public void Dispose() => key.Delete();

    [Fact]
    public void ItSignsAsTheServerChecksAndCannotBeExported()
    {
        var pk = key.PublicKey;
        var signature = key.Sign(Data);

        Assert.Equal(65, pk.Length);
        Assert.Equal(pk, key.PublicKey);
        Assert.Equal(64, signature.Length);
        var point = new ECPoint { X = pk[1..33], Y = pk[33..] };
        using var check = ECDsa.Create(new ECParameters { Curve = ECCurve.NamedCurves.nistP256, Q = point });
        Assert.True(check.VerifyData(Data, signature, HashAlgorithmName.SHA256));

        using var held = CngKey.Open(name);
        Assert.Equal(CngExportPolicies.None, held.ExportPolicy);
        Assert.ThrowsAny<CryptographicException>(() => held.Export(CngKeyBlobFormat.EccPrivateBlob));
    }

    [Fact]
    public void ADeletedKeyIsGoneAndSigningDoesNotMakeAnother()
    {
        _ = key.PublicKey;

        key.Delete();

        Assert.False(CngKey.Exists(name));
        Assert.ThrowsAny<CryptographicException>(() => key.Sign(Data));
        Assert.False(CngKey.Exists(name));
    }
}
