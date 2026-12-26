using System.Diagnostics;
using System.Net;
using System.Security.Cryptography;
using System.Text;
using Edgepad.DesktopApp;
using Edgepad.Updates;
using Xunit;

namespace Edgepad.Tests;

public sealed class WindowsUpdaterTests : IDisposable
{
    private static readonly Version Next = new(6, 0, 1);
    private static readonly byte[] Setup = Encoding.ASCII.GetBytes("the new setup");

    // Under LocalApplicationData, not %TEMP%, which a CI runner spells with a short name Windows' real path does not use.
    private readonly string directory = Directory.CreateDirectory(Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), $"edgepad-setup-{Guid.NewGuid():N}")).FullName;
    private readonly ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
    private readonly List<ProcessStartInfo> run = [];
    private int requests;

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

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public async Task AsAdministratorNothingIsDownloadedOrStarted(bool installed)
    {
        Assert.Equal(UpdateOutcome.Elevated, await Install(Setup, key, 0, elevated: true, installed));
        Assert.Equal(0, requests);
        Assert.Empty(run);
        Assert.Empty(Directory.GetFiles(directory));
    }

    [Fact]
    public async Task AVerifiedPortableExeIsStartedToReplaceThisOne()
    {
        Assert.Equal(UpdateOutcome.Started, await Install(Setup, key, 0, installed: false));
        var start = Assert.Single(run);
        Assert.Equal(Path.Combine(directory, "Edgepad-6.0.1.exe"), start.FileName, ignoreCase: true);
        Assert.Equal(new[] { UpdatePaths.ReplacesOption, Path.Combine(directory, "Edgepad.exe") }, start.ArgumentList);
    }

    [Fact]
    public void TheHeldFileIsCheckedWhereItWasPut()
    {
        var target = Path.Combine(directory, "setup.exe");
        File.WriteAllBytes(target, Setup);
        using var held = new FileStream(target, FileMode.Open, FileAccess.Read, FileShare.Read);
        Assert.Equal(target, WindowsUpdater.CheckedPath(held, target, SHA256.HashData(Setup)), ignoreCase: true);
        held.Position = 0;
        Assert.Null(WindowsUpdater.CheckedPath(held, Path.Combine(directory, "other.exe"), SHA256.HashData(Setup)));
    }

    [Fact]
    public void AChangedFileIsRefused()
    {
        var target = Path.Combine(directory, "setup.exe");
        File.WriteAllText(target, "changed");
        using var held = new FileStream(target, FileMode.Open, FileAccess.Read, FileShare.Read);
        Assert.Null(WindowsUpdater.CheckedPath(held, target, SHA256.HashData(Setup)));
    }

    [Fact]
    public void AFileReachedThroughAJunctionIsRefused()
    {
        var real = Directory.CreateDirectory(Path.Combine(directory, "real")).FullName;
        var link = Path.Combine(directory, "link");
        File.WriteAllBytes(Path.Combine(real, "setup.exe"), Setup);
        Junction(link, real);

        try
        {
            var target = Path.Combine(link, "setup.exe");
            using var held = new FileStream(target, FileMode.Open, FileAccess.Read, FileShare.Read);
            Assert.Null(WindowsUpdater.CheckedPath(held, target, SHA256.HashData(Setup)));
        }
        finally
        {
            // The link alone, so that the folder behind it is not emptied through it.
            Directory.Delete(link);
        }
    }

    [Fact]
    public async Task ADownloadFolderBehindAJunctionIsFollowedOnce()
    {
        var real = Directory.CreateDirectory(Path.Combine(directory, "real")).FullName;
        var link = Path.Combine(directory, "link");
        Junction(link, real);
        try
        {
            Assert.Equal(UpdateOutcome.Started, await Install(Setup, key, 0, installed: false, folder: link));
            var start = Assert.Single(run);
            Assert.Equal(Path.Combine(real, "Edgepad-6.0.1.exe"), start.FileName, ignoreCase: true);
            Assert.Equal(Path.Combine(real, "Edgepad.exe"), start.ArgumentList[1], ignoreCase: true);
        }
        finally
        {
            Directory.Delete(link);
        }
    }

    [Fact]
    public async Task AFolderSwappedForAJunctionAfterItWasResolvedIsRefused()
    {
        var folder = Directory.CreateDirectory(Path.Combine(directory, "updates")).FullName;
        var elsewhere = Directory.CreateDirectory(Path.Combine(directory, "elsewhere")).FullName;
        try
        {
            var outcome = await Install(
                Setup,
                key,
                0,
                folder: folder,
                onAsset: () =>
                {
                    Directory.Delete(folder);
                    Junction(folder, elsewhere);
                });

            Assert.Equal(UpdateOutcome.Unverified, outcome);
            Assert.Empty(run);
        }
        finally
        {
            Directory.Delete(folder);
        }
    }

    [Fact]
    public void ALinkAtTheFileItselfIsRefused()
    {
        var real = Path.Combine(directory, "real.exe");
        var link = Path.Combine(directory, "setup.exe");
        File.WriteAllBytes(real, Setup);
        File.CreateSymbolicLink(link, real);
        using var held = new FileStream(link, FileMode.Open, FileAccess.Read, FileShare.Read);
        Assert.Null(WindowsUpdater.CheckedPath(held, link, SHA256.HashData(Setup)));
    }

    [Theory]
    [InlineData(@"\\?\C:\Users\a\x", @"C:\Users\a\x")]
    [InlineData(@"\\?\UNC\server\share\x", @"\\server\share\x")]
    [InlineData(@"C:\x", @"C:\x")]
    public void AFinalPathLosesItsPrefix(string final, string expected) => Assert.Equal(expected, AppFiles.Unprefixed(final));

    private static void Junction(string link, string real)
    {
        var cmd = Path.Combine(Environment.SystemDirectory, "cmd.exe");
        using var mklink = Process.Start(new ProcessStartInfo(cmd, $"/d /c mklink /J \"{link}\" \"{real}\"") { CreateNoWindow = true })!;
        mklink.WaitForExit();
        Assert.Equal(0, mklink.ExitCode);
    }

    // The list names the digest of Setup and is signed by signer; the download answers with served.
    private async Task<UpdateOutcome> Install(
        byte[] served,
        ECDsa signer,
        int exitCode,
        bool elevated = false,
        bool installed = true,
        string? folder = null,
        Action? onAsset = null)
    {
        var name = installed ? UpdateCheck.SetupName(Next) : UpdateCheck.ExeName(Next);
        var sums = Encoding.UTF8.GetBytes($"{Convert.ToHexStringLower(SHA256.HashData(Setup))}  {name}\n");
        var signature = signer.SignData(sums, HashAlgorithmName.SHA256, DSASignatureFormat.Rfc3279DerSequence);
        folder ??= directory;
        using var release = new Release(sums, signature, served, () => requests++, onAsset);
        return await WindowsUpdater.InstallAsync(
            Next,
            Path.Combine(folder, "Edgepad.exe"),
            installed,
            elevated,
            folder,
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

    private sealed class Release(byte[] sums, byte[] signature, byte[] asset, Action asked, Action? onAsset) : HttpMessageHandler
    {
        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            asked();
            var path = request.RequestUri?.AbsolutePath ?? string.Empty;
            var body = path.EndsWith(".sig", StringComparison.Ordinal) ? signature
                : path.EndsWith("SHA256SUMS.txt", StringComparison.Ordinal) ? sums
                : asset;
            if (body == asset)
            {
                onAsset?.Invoke();
            }

            return Task.FromResult(new HttpResponseMessage(HttpStatusCode.OK) { Content = new ByteArrayContent(body) });
        }
    }
}
