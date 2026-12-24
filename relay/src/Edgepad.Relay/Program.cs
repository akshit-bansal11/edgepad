using System.Buffers;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Threading.RateLimiting;
using Microsoft.AspNetCore.Http.Features;

namespace Edgepad.Relay;

/// <summary>The limits. Only <see cref="TrustedProxy"/> is set from outside; the rest are changed by tests alone.</summary>
public sealed record RelayOptions
{
    public TimeSpan WaitExpiry { get; init; } = TimeSpan.FromMinutes(5);
    public TimeSpan Idle { get; init; } = TimeSpan.FromMinutes(2);
    public TimeSpan HeaderTimeout { get; init; } = TimeSpan.FromSeconds(10);
    public int MaxWaiters { get; init; } = 1000;
    public int MaxSplices { get; init; } = 2000;
    public int ConnectionsPerAddress { get; init; } = 32;
    public int RequestsPerMinute { get; init; } = 60;

    /// <summary>The network whose X-Forwarded-For is believed. Null: nobody's is.</summary>
    public IPNetwork? TrustedProxy { get; init; }
}

/// <summary>Joins two byte streams that name the same id and token. It never reads what passes, and logs no id, token or address.</summary>
public static class Program
{
    private const string Protocol = "edgepad-relay";
    private static readonly SearchValues<char> Hex = SearchValues.Create("0123456789abcdef");

    public static Task Main(string[] args)
    {
        var proxy = Environment.GetEnvironmentVariable("RELAY_TRUSTED_PROXY");
        var options = new RelayOptions { TrustedProxy = string.IsNullOrEmpty(proxy) ? null : IPNetwork.Parse(proxy) };
        return Build(args, options).RunAsync();
    }

    public static WebApplication Build(string[] args, RelayOptions options)
    {
        var builder = WebApplication.CreateSlimBuilder(args);

        // Warnings only, besides start and stop: the request logs of the framework carry addresses.
        builder.Logging.ClearProviders().AddSimpleConsole().SetMinimumLevel(LogLevel.Warning)
            .AddFilter("Microsoft.Hosting.Lifetime", LogLevel.Information);

        builder.WebHost.ConfigureKestrel(kestrel =>
        {
            kestrel.AddServerHeader = false;
            var limits = kestrel.Limits;
            limits.MaxConcurrentConnections = 6000;
            limits.MaxRequestBodySize = 0;
            limits.MaxRequestLineSize = 1024;
            limits.MaxRequestHeadersTotalSize = 4096;
            limits.MaxRequestHeaderCount = 32;
            limits.RequestHeadersTimeout = options.HeaderTimeout;
            limits.KeepAliveTimeout = TimeSpan.FromSeconds(30);

            // What one connection may hold in memory when the other side reads slowly.
            limits.MaxRequestBufferSize = 64 * 1024;
            limits.MaxResponseBufferSize = 64 * 1024;
        });

        builder.Services.AddSingleton(options);
        builder.Services.AddSingleton<Pairing>();
        builder.Services.AddRateLimiter(limiter =>
        {
            limiter.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
            limiter.OnRejected = (rejected, _) =>
            {
                rejected.HttpContext.Response.Headers.RetryAfter = "1";
                return ValueTask.CompletedTask;
            };

            // A connection's permit is held for as long as its request runs, which covers the wait and the splice.
            limiter.GlobalLimiter = PartitionedRateLimiter.CreateChained(
                PartitionedRateLimiter.Create<HttpContext, IPAddress>(context => RateLimitPartition.GetConcurrencyLimiter(
                    Key(context),
                    _ => new ConcurrencyLimiterOptions { PermitLimit = options.ConnectionsPerAddress, QueueLimit = 0 })),
                PartitionedRateLimiter.Create<HttpContext, IPAddress>(context => RateLimitPartition.GetTokenBucketLimiter(
                    Key(context),
                    _ => new TokenBucketRateLimiterOptions
                    {
                        TokenLimit = options.RequestsPerMinute,
                        TokensPerPeriod = 1,
                        ReplenishmentPeriod = TimeSpan.FromMinutes(1) / options.RequestsPerMinute,
                        QueueLimit = 0,
                    })));
        });

        var app = builder.Build();
        app.Use((context, next) =>
        {
            var client = Client(context, options.TrustedProxy);
            if (client is null)
            {
                context.Response.StatusCode = StatusCodes.Status403Forbidden;
                return Task.CompletedTask;
            }

            context.Connection.RemoteIpAddress = client;
            return next(context);
        });
        app.UseRateLimiter();
        app.MapGet("/healthz", () => Results.Ok());
        app.MapGet("/v1/wait", Wait);
        app.MapGet("/v1/join", Join);
        return app;
    }

    /// <summary>Who is asking. Null when a trusted proxy did not say, which is refused.</summary>
    private static IPAddress? Client(HttpContext context, IPNetwork? trusted)
    {
        var peer = context.Connection.RemoteIpAddress;
        if (peer is { IsIPv4MappedToIPv6: true })
        {
            peer = peer.MapToIPv4();
        }

        if (peer is null || trusted is not { } network || !network.Contains(peer))
        {
            return peer;
        }

        // The last entry is the one the proxy itself wrote.
        var forwarded = context.Request.Headers["X-Forwarded-For"].ToString();
        return IPAddress.TryParse(forwarded.AsSpan(forwarded.LastIndexOf(',') + 1).Trim(), out var client) ? client : null;
    }

    /// <summary>One IPv6 host is handed a whole /64, so the limits count that as one address.</summary>
    private static IPAddress Key(HttpContext context)
    {
        var address = context.Connection.RemoteIpAddress!;
        if (address.AddressFamily != AddressFamily.InterNetworkV6 || address.IsIPv4MappedToIPv6)
        {
            return address;
        }

        var bytes = address.GetAddressBytes();
        bytes.AsSpan(8).Clear();
        return new IPAddress(bytes);
    }

    private static bool TryRead(HttpContext context, out (string Id, string Kind) key, out byte[] tokenHash)
    {
        var headers = context.Request.Headers;
        var id = headers["Edgepad-Id"].ToString();
        var token = headers["Edgepad-Token"].ToString();
        var kind = headers["Edgepad-Kind"].ToString();
        key = (id, kind);
        tokenHash = SHA256.HashData(Encoding.ASCII.GetBytes(token));
        return context.Features.Get<IHttpUpgradeFeature>() is { IsUpgradableRequest: true }
            && string.Equals(headers.Upgrade.ToString(), Protocol, StringComparison.OrdinalIgnoreCase)
            && IsHex(id, 32)
            && IsHex(token, 64)
            && kind is "main" or "bulk" or "media";
    }

    private static bool IsHex(string value, int length) => value.Length == length && !value.AsSpan().ContainsAnyExcept(Hex);

    /// <summary>101 and the raw stream, or null when the client is already gone.</summary>
    private static async Task<Stream?> Upgrade(HttpContext context)
    {
        context.Response.Headers.Upgrade = Protocol;
        try
        {
            return await context.Features.GetRequiredFeature<IHttpUpgradeFeature>().UpgradeAsync();
        }
        catch (Exception e) when (e is IOException or OperationCanceledException or InvalidOperationException)
        {
            // The client left between being matched and being answered.
            return null;
        }
    }

    private static async Task Wait(HttpContext context, Pairing pairing, RelayOptions options, IHostApplicationLifetime lifetime)
    {
        if (!TryRead(context, out var key, out var tokenHash))
        {
            context.Response.StatusCode = StatusCodes.Status400BadRequest;
            return;
        }

        var (waiter, refused) = pairing.Add(key, tokenHash);
        if (waiter is null)
        {
            context.Response.StatusCode = refused;
            return;
        }

        int outcome;
        using (var stop = CancellationTokenSource.CreateLinkedTokenSource(context.RequestAborted, lifetime.ApplicationStopping))
        {
            try
            {
                outcome = await waiter.Outcome.Task.WaitAsync(options.WaitExpiry, stop.Token);
            }
            catch (Exception e) when (e is TimeoutException or OperationCanceledException)
            {
                if (pairing.Remove(key, waiter))
                {
                    context.Response.StatusCode = e is TimeoutException
                        ? StatusCodes.Status408RequestTimeout
                        : StatusCodes.Status503ServiceUnavailable;
                    return;
                }

                // A join or a replacement took this waiter first.
                outcome = await waiter.Outcome.Task;
            }
        }

        if (outcome != StatusCodes.Status101SwitchingProtocols)
        {
            context.Response.StatusCode = outcome;
            return;
        }

        Stream? stream = null;
        try
        {
            stream = await Upgrade(context);
        }
        finally
        {
            waiter.Upgraded.SetResult(stream is null ? null : (context, stream));
        }

        // The join request moves the bytes; this one stays open until it has finished.
        await waiter.Finished.Task;
    }

    private static async Task Join(HttpContext context, Pairing pairing, RelayOptions options, IHostApplicationLifetime lifetime)
    {
        if (!TryRead(context, out var key, out var tokenHash))
        {
            context.Response.StatusCode = StatusCodes.Status400BadRequest;
            return;
        }

        var (waiter, refused) = pairing.Claim(key, tokenHash);
        if (waiter is null)
        {
            context.Response.StatusCode = refused;
            return;
        }

        try
        {
            if (await waiter.Upgraded.Task is not { } waiting)
            {
                context.Response.StatusCode = StatusCodes.Status404NotFound;
                return;
            }

            if (await Upgrade(context) is { } joining)
            {
                await Splice.Run(waiting, (context, joining), options.Idle, lifetime.ApplicationStopping);
            }
        }
        finally
        {
            waiter.Finished.SetResult();
            pairing.Release();
        }
    }
}
