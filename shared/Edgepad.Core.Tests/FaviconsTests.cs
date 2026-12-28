using System.Net;
using System.Text;
using Edgepad.Macros;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The site icon fetch, against a fake web: which link is chosen, what is refused, and that a cached or failed site is not
/// asked again. No test here reaches the network.
/// </summary>
public sealed class FaviconsTests : IDisposable
{
    private static readonly byte[] Png = [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3];
    private static readonly byte[] Ico = [0x00, 0x00, 0x01, 0x00, 1, 0];

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly FakeWeb web = new();
    private DateTime now = new(2026, 12, 4, 12, 0, 0, DateTimeKind.Utc);

    private Favicons NewFavicons() => new(dir, web, () => now);

    private static Macro Link(string url) => new("Site", url, null);

    [Fact]
    public async Task TheAppleTouchIconIsChosenFirst()
    {
        web.Page("https://claude.ai/new", """<link rel="icon" href="/small.ico"><link rel="apple-touch-icon" href="/big.png">""");
        web.Bytes("https://claude.ai/big.png", Png);
        web.Bytes("https://claude.ai/small.ico", Ico);

        var file = await Ensure("https://claude.ai/new");

        Assert.NotNull(file);
        Assert.EndsWith(".png", file, StringComparison.Ordinal);
        Assert.Equal(Png, await File.ReadAllBytesAsync(file, TestContext.Current.CancellationToken));
        Assert.Equal(["https://claude.ai/new", "https://claude.ai/big.png"], web.Asked);
    }

    [Fact]
    public async Task NoLinkFallsBackToFaviconIco()
    {
        web.Page("https://example.com/a/b", "<html><head><title>x</title></head></html>");
        web.Bytes("https://example.com/favicon.ico", Ico);

        Assert.EndsWith(".ico", await Ensure("https://example.com/a/b") ?? string.Empty, StringComparison.Ordinal);
    }

    [Fact]
    public void ARelativeHrefIsResolvedAgainstThePage()
    {
        var links = Favicons.IconLinks("<LINK REL='shortcut icon' HREF='img/fav.png?v=1&amp;x=2'>", new Uri("https://example.com/docs/page"));

        Assert.Equal(new Uri("https://example.com/docs/img/fav.png?v=1&x=2"), Assert.Single(links));
    }

    [Fact]
    public void AnSvgIconIsLeftOut()
    {
        Assert.Empty(Favicons.IconLinks("""<link rel="icon" href="/logo.svg">""", new Uri("https://example.com/")));
    }

    [Theory]
    [InlineData("93.184.216.34", true)]
    [InlineData("2606:2800:220:1::248", true)]
    [InlineData("127.0.0.1", false)]
    [InlineData("10.1.2.3", false)]
    [InlineData("172.16.0.1", false)]
    [InlineData("172.32.0.1", true)]
    [InlineData("192.168.1.1", false)]
    [InlineData("169.254.169.254", false)]
    [InlineData("100.64.0.1", false)]
    [InlineData("0.0.0.0", false)]
    [InlineData("224.0.0.1", false)]
    [InlineData("::1", false)]
    [InlineData("fe80::1", false)]
    [InlineData("fd00::1", false)]
    [InlineData("::ffff:192.168.1.1", false)]
    [InlineData("198.18.0.1", false)]
    [InlineData("192.0.0.8", false)]
    [InlineData("64:ff9b::a00:1", false)]
    [InlineData("2002:c0a8:101::1", false)]
    [InlineData("2001:0:4136:e378::1", false)]
    [InlineData("::10.0.0.1", false)]
    public void OnlyPublicAddressesCountAsPublic(string address, bool expected) =>
        Assert.Equal(expected, Favicons.IsPublic(IPAddress.Parse(address)));

    [Fact]
    public async Task AnIconOverTheCapIsRefused()
    {
        web.Page("https://example.com/", """<link rel="icon" href="/huge.png">""");
        web.Bytes("https://example.com/huge.png", [.. Png, .. new byte[Favicons.MaxIconBytes]]);
        web.Bytes("https://example.com/favicon.ico", Ico);

        Assert.EndsWith(".ico", await Ensure("https://example.com/") ?? string.Empty, StringComparison.Ordinal);
    }

    [Fact]
    public async Task ADeadIconLinkDoesNotStopTheNext()
    {
        web.Page("https://example.com/", """<link rel="icon" href="/dead.png">""");
        web.Dead("https://example.com/dead.png");
        web.Bytes("https://example.com/favicon.ico", Ico);

        Assert.EndsWith(".ico", await Ensure("https://example.com/") ?? string.Empty, StringComparison.Ordinal);
    }

    [Fact]
    public async Task ABodyThatIsNotAPictureIsRefusedAndTheSiteMarked()
    {
        web.Page("https://example.com/", "<html></html>");
        web.Bytes("https://example.com/favicon.ico", Encoding.UTF8.GetBytes("<html>not found</html>"));

        Assert.Null(await Ensure("https://example.com/"));
        Assert.Single(Directory.GetFiles(dir, "*.miss"));
    }

    [Theory]
    [InlineData("file:///C:/Windows/notepad.exe")]
    [InlineData("javascript:alert(1)")]
    [InlineData("notepad.exe")]
    [InlineData("ftp://example.com/")]
    public async Task OnlyAnHttpLinkIsEverFetched(string target)
    {
        Assert.Null(Favicons.SiteOf(Link(target)));
        Assert.Null(await Ensure(target));
        Assert.Empty(web.Asked);
    }

    [Fact]
    public void AMacroWithItsOwnIconOrAnotherKindIsNotFetched()
    {
        Assert.Null(Favicons.SiteOf(new Macro("Site", "https://example.com/", null, "mine.png")));
        Assert.Null(Favicons.SiteOf(new Macro("Site", "https://example.com/", null, Kind: MacroKind.Text)));
    }

    [Fact]
    public async Task ACachedIconMakesNoRequest()
    {
        web.Page("https://example.com/", "");
        web.Bytes("https://example.com/favicon.ico", Ico);
        var first = await Ensure("https://example.com/");
        web.Asked.Clear();

        Assert.NotNull(first);
        Assert.Equal(first, await Ensure("https://example.com/other"));
        Assert.Equal(first, NewFavicons().CachedPath(Link("http://example.com/")));
        Assert.Empty(web.Asked);
    }

    [Fact]
    public async Task AFailedSiteIsNotAskedAgainForSevenDays()
    {
        Assert.Null(await Ensure("https://down.example/"));
        web.Asked.Clear();

        now += TimeSpan.FromDays(6);
        Assert.Null(await Ensure("https://down.example/"));
        Assert.Empty(web.Asked);

        now += TimeSpan.FromDays(2);
        Assert.Null(await Ensure("https://down.example/"));
        Assert.NotEmpty(web.Asked);
    }

    [Fact]
    public async Task AnIconOnAnotherHostIsTakenOnlyOverHttps()
    {
        web.Page("http://example.com/", """<link rel="icon" href="http://cdn.example.net/i.png"><link rel="icon" href="https://cdn.example.net/j.png">""");
        web.Bytes("http://cdn.example.net/i.png", Png);
        web.Bytes("https://cdn.example.net/j.png", Ico);

        Assert.EndsWith(".ico", await Ensure("http://example.com/") ?? string.Empty, StringComparison.Ordinal);
        Assert.DoesNotContain("http://cdn.example.net/i.png", web.Asked);
    }

    [Fact]
    public async Task ARedirectToAnotherHostOverHttpIsNotFollowed()
    {
        web.Redirect("http://example.com/", "http://10.0.0.1/");
        web.Page("http://10.0.0.1/", "");

        Assert.Null(await Ensure("http://example.com/"));
        Assert.DoesNotContain("http://10.0.0.1/", web.Asked);
    }

    public void Dispose()
    {
        web.Dispose();
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    private Task<string?> Ensure(string url) => NewFavicons().EnsureAsync(Link(url), TestContext.Current.CancellationToken);

    /// <summary>Answers from a table and notes every address asked; anything not in the table is a 404.</summary>
    private sealed class FakeWeb : HttpMessageHandler
    {
        private readonly Dictionary<string, Func<HttpResponseMessage>> answers = [];

        public List<string> Asked { get; } = [];

        public void Page(string url, string html) =>
            answers[url] = () => new HttpResponseMessage(HttpStatusCode.OK) { Content = new StringContent(html) };

        public void Bytes(string url, byte[] body) =>
            answers[url] = () => new HttpResponseMessage(HttpStatusCode.OK) { Content = new ByteArrayContent(body) };

        public void Dead(string url) => answers[url] = () => throw new HttpRequestException("dead");

        public void Redirect(string url, string to) =>
            answers[url] = () =>
            {
                var response = new HttpResponseMessage(HttpStatusCode.Found);
                response.Headers.Location = new Uri(to);
                return response;
            };

        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            var url = request.RequestUri?.AbsoluteUri ?? string.Empty;
            Asked.Add(url);
            return Task.FromResult(answers.TryGetValue(url, out var answer) ? answer() : new HttpResponseMessage(HttpStatusCode.NotFound));
        }
    }
}
