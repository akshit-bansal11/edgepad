using System.Diagnostics;
using System.Net;
using System.Security.Cryptography;
using System.Text;
using Edgepad.Updates;
using Xunit;

namespace Edgepad.Tests;

public sealed class WindowsUpdaterTests : IDisposable
{
    private static readonly Version Next = new(6, 0, 1);
    private static readonly byte[] Setup = Encoding.ASCII.GetBytes("the new setup");

    private readonly string directory = Directory.CreateTempSubdirectory("edgepad-setup-").FullName;
    private readonly ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
    private readonly List<ProcessStartInfo> run = [];

    public void Dispose()
    {
        key.Dispose();
        Directory.Delete(directory, recursive: true);
    }

    [Fact]
    public async Task AVerifiedSetupRunsSilently()
    {
        Assert.Equal(UpdateOutcome.Started, await Install(Setup, key, 0));
        var start = Assert.Single(run);
        Assert.Equal(Path.Combine(directory, "Edgepad-6.0.1-setup.exe"), start.FileName);
        Assert.Equal(WindowsUpdater.SilentSetup, start.ArgumentList);
    }

    [Fact]
    public async Task ASetupThatFailsIsAFailedUpdate() => Assert.Equal(UpdateOutcome.Failed, await Install(Setup, key, 7));

    [Fact]
    public async Task ASetupWithTheWrongDigestNeverRuns()
    {
        Assert.Equal(UpdateOutcome.Unverified, await Install(Encoding.ASCII.GetBytes("another file"), key, 0));
        Assert.Empty(run);
    }

    [Fact]
    public async Task ASetupWithTheWrongSignatureNeverRuns()
    {
        using var stranger = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        Assert.Equal(UpdateOutcome.Unverified, await Install(Setup, stranger, 0));
        Assert.Empty(run);
    }

    // The list names the digest of Setup and is signed by signer; the download answers with served.
    private async Task<UpdateOutcome> Install(byte[] served, ECDsa signer, int exitCode)
    {
        var sums = Encoding.UTF8.GetBytes($"{Convert.ToHexStringLower(SHA256.HashData(Setup))}  {UpdateCheck.SetupName(Next)}\n");
        var signature = signer.SignData(sums, HashAlgorithmName.SHA256, DSASignatureFormat.Rfc3279DerSequence);
        using var release = new Release(sums, signature, served);
        return await WindowsUpdater.InstallAsync(
            Next,
            Path.Combine(directory, "Edgepad.exe"),
            installed: true,
            directory,
            key.ExportSubjectPublicKeyInfo(),
            release,
            (start, _) =>
            {
                run.Add(start);
                return Task.FromResult(exitCode);
            },
            null,
            TestContext.Current.CancellationToken);
    }

    private sealed class Release(byte[] sums, byte[] signature, byte[] asset) : HttpMessageHandler
    {
        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            var path = request.RequestUri?.AbsolutePath ?? string.Empty;
            var body = path.EndsWith(".sig", StringComparison.Ordinal) ? signature
                : path.EndsWith("SHA256SUMS.txt", StringComparison.Ordinal) ? sums
                : asset;
            return Task.FromResult(new HttpResponseMessage(HttpStatusCode.OK) { Content = new ByteArrayContent(body) });
        }
    }
}
