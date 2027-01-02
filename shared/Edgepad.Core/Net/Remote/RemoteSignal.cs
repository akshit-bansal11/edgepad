using System.Buffers;
using System.Net.WebSockets;
using System.Text.Json;

namespace Edgepad.Net;

/// <summary>One device listed by the signalling server in an <c>ok</c> message.</summary>
/// <param name="Dev">The device's 32-hex id.</param>
/// <param name="Role"><c>laptop</c> or <c>phone</c>.</param>
/// <param name="Added">UTC day number when the device was added.</param>
/// <param name="Seen">UTC day number when the device last signed in, or 0 if never.</param>
/// <param name="Online">Whether the server currently holds a socket for this device.</param>
internal sealed record SignalDevice(string Dev, string Role, long Added, long Seen, bool Online);

/// <summary>One validated message received from the signalling server.</summary>
internal abstract record SignalEvent;

/// <summary>The server's opening challenge.</summary>
/// <param name="Nonce">32 random bytes encoded as base64url (43 characters).</param>
internal sealed record SignalHello(string Nonce) : SignalEvent;

/// <summary>The current device list, sent after sign-in and after a laptop's <c>add</c>.</summary>
/// <param name="Devices">The devices listed on the account.</param>
internal sealed record SignalOk(IReadOnlyList<SignalDevice> Devices) : SignalEvent;

/// <summary>A sealed message forwarded from a peer device.</summary>
/// <param name="From">The sender's 32-hex device id.</param>
/// <param name="Sid">The 32-hex session id for this exchange.</param>
/// <param name="Body">The base64url ciphertext body (at most 8,192 characters).</param>
internal sealed record SignalMsg(string From, string Sid, string Body) : SignalEvent;

/// <summary>A device that was removed from the account.</summary>
/// <param name="Dev">The removed device's 32-hex id.</param>
internal sealed record SignalRemoved(string Dev) : SignalEvent;

/// <summary>A protocol-level error code from the server.</summary>
/// <param name="Code">One of <c>denied</c>, <c>offline</c>, <c>full</c>, <c>rate</c>, <c>update</c>, or <c>bad</c>.</param>
internal sealed record SignalErr(string Code) : SignalEvent;

/// <summary>The server's auto-response to a keep-alive <c>ping</c>.</summary>
internal sealed record SignalPong : SignalEvent;

/// <summary>
/// Client for the direct-access signalling WebSocket (PROTOCOL.md, "Remote access (direct)").
/// Caps every receive at <see cref="MaxMessageBytes"/>, rejects binary frames and unknown fields,
/// drops unrecognized text frames, and never logs or includes addresses, keys, or account ids in exceptions.
/// </summary>
internal sealed class RemoteSignal : IDisposable
{
    /// <summary>Maximum frame size in UTF-8 bytes allowed in either direction.</summary>
    public const int MaxMessageBytes = 16_384;

    /// <summary>Close code when a newer socket for the same device replaces this one.</summary>
    public const int CloseReplaced = 4001;

    /// <summary>Close code for a protocol error.</summary>
    public const int CloseProtocol = 4400;

    /// <summary>Close code when sign-in is denied.</summary>
    public const int CloseDenied = 4401;

    /// <summary>Close code when the sign-in nonce expired.</summary>
    public const int CloseExpired = 4408;

    /// <summary>Close code when this device or its account was removed.</summary>
    public const int CloseRemoved = 4410;

    /// <summary>Close code when the per-socket rate limit is repeatedly exceeded.</summary>
    public const int CloseRate = 4429;

    private const int ServerNonceChars = 43;
    private const int SignatureChars = 86;
    private const int MaxDevices = 7;
    private const int MaxEmptyFragments = 4;

    private static readonly TimeSpan ConnectTimeout = TimeSpan.FromSeconds(10);
    private static readonly byte[] PingBytes = "{\"t\":\"ping\"}"u8.ToArray();

    private static readonly JsonDocumentOptions ParseOptions = new()
    {
        AllowTrailingCommas = false,
        CommentHandling = JsonCommentHandling.Disallow,
        MaxDepth = 4,
    };

    private readonly ClientWebSocket socket = new();
    private readonly SemaphoreSlim sendGate = new(1, 1);
    private readonly byte[] receiveBuffer = new byte[MaxMessageBytes];
    private readonly Uri endpoint;
    private readonly string host;
    private int closeStatus = -1;
    private int disposed;

    /// <summary>
    /// Creates a signalling client for a production <c>wss://</c> server origin and account id.
    /// </summary>
    /// <param name="server">Absolute <c>wss://</c> origin URI with no path, query, fragment, or user info.</param>
    /// <param name="accountId">The 32-hex account identifier.</param>
    public RemoteSignal(Uri server, string accountId)
        : this(server, accountId, allowLoopback: false)
    {
    }

    /// <summary>
    /// Test constructor that may additionally allow <c>ws://127.0.0.1</c> when <paramref name="allowLoopback"/> is true.
    /// </summary>
    /// <param name="server">Absolute <c>wss://</c> origin URI, or <c>ws://127.0.0.1</c> when allowed for tests.</param>
    /// <param name="accountId">The 32-hex account identifier.</param>
    /// <param name="allowLoopback">True to permit <c>ws://127.0.0.1</c> only.</param>
    internal RemoteSignal(Uri server, string accountId, bool allowLoopback)
    {
        endpoint = BuildEndpoint(server, accountId, allowLoopback);
        host = server.Authority;
        // Disable control-frame pings so the app's JSON ping keeps the Durable Object asleep.
        socket.Options.KeepAliveInterval = Timeout.InfiniteTimeSpan;
    }

    /// <summary>The host (with port only when non-default) used in signed <c>auth</c> and <c>create</c> texts.</summary>
    public string Host => host;

    /// <summary>The WebSocket close code received from the server, or null if none was received.</summary>
    public int? CloseStatus => Volatile.Read(ref closeStatus) is var code and >= 0 ? code : null;

    /// <summary>Opens the WebSocket connection without sending an <c>Origin</c> header.</summary>
    public async Task ConnectAsync(CancellationToken cancellationToken)
    {
        ObjectDisposedException.ThrowIf(Volatile.Read(ref disposed) != 0, this);
        using var limit = CancellationTokenSource.CreateLinkedTokenSource(cancellationToken);
        limit.CancelAfter(ConnectTimeout);
        await socket.ConnectAsync(endpoint, limit.Token).ConfigureAwait(false);
    }

    /// <summary>
    /// Reads the next valid server message. Unknown or malformed text frames are dropped silently.
    /// Returns null on close, binary frames, or frames larger than <see cref="MaxMessageBytes"/> (aborting the socket).
    /// </summary>
    public async Task<SignalEvent?> ReceiveAsync(CancellationToken cancellationToken)
    {
        while (true)
        {
            ObjectDisposedException.ThrowIf(Volatile.Read(ref disposed) != 0, this);
            var total = 0;
            var empties = 0;
            while (true)
            {
                if (total == MaxMessageBytes)
                {
                    Abort();
                    return null;
                }

                var result = await socket.ReceiveAsync(receiveBuffer.AsMemory(total), cancellationToken).ConfigureAwait(false);
                if (result.MessageType == WebSocketMessageType.Close)
                {
                    if (socket.CloseStatus is { } status)
                    {
                        Volatile.Write(ref closeStatus, (int)status);
                    }

                    return null;
                }

                if (result.MessageType != WebSocketMessageType.Text)
                {
                    Abort();
                    return null;
                }

                total += result.Count;
                if (result.EndOfMessage)
                {
                    break;
                }

                if (result.Count == 0 && ++empties >= MaxEmptyFragments)
                {
                    Abort();
                    return null;
                }
            }

            if (TryParse(receiveBuffer.AsSpan(0, total), out var message) && message is not null)
            {
                return message;
            }
        }
    }

    /// <summary>Sends a <c>create</c> message to register this laptop on an empty account.</summary>
    public Task SendCreateAsync(string dev, string pk, string sig, CancellationToken cancellationToken)
    {
        Require(RemoteCrypto.IsId(dev) && RemoteCrypto.IsPublicKey(pk) && IsSignature(sig));
        var buffer = new ArrayBufferWriter<byte>(256);
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("t", "create");
            writer.WriteNumber("v", 1);
            writer.WriteString("dev", dev);
            writer.WriteString("pk", pk);
            writer.WriteString("sig", sig);
            writer.WriteEndObject();
        }

        return SendRawAsync(buffer.WrittenMemory, cancellationToken);
    }

    /// <summary>Sends an <c>auth</c> message to sign in as a listed device.</summary>
    public Task SendAuthAsync(string dev, string sig, CancellationToken cancellationToken)
    {
        Require(RemoteCrypto.IsId(dev) && IsSignature(sig));
        var buffer = new ArrayBufferWriter<byte>(256);
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("t", "auth");
            writer.WriteNumber("v", 1);
            writer.WriteString("dev", dev);
            writer.WriteString("sig", sig);
            writer.WriteEndObject();
        }

        return SendRawAsync(buffer.WrittenMemory, cancellationToken);
    }

    /// <summary>Sends an <c>add</c> message (laptop role only) to register a phone's device key.</summary>
    public Task SendAddAsync(string dev, string pk, CancellationToken cancellationToken)
    {
        Require(RemoteCrypto.IsId(dev) && RemoteCrypto.IsPublicKey(pk));
        var buffer = new ArrayBufferWriter<byte>(256);
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("t", "add");
            writer.WriteString("dev", dev);
            writer.WriteString("pk", pk);
            writer.WriteEndObject();
        }

        return SendRawAsync(buffer.WrittenMemory, cancellationToken);
    }

    /// <summary>Sends a <c>remove</c> message; removing the laptop deletes the account.</summary>
    public Task SendRemoveAsync(string dev, CancellationToken cancellationToken)
    {
        Require(RemoteCrypto.IsId(dev));
        var buffer = new ArrayBufferWriter<byte>(96);
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("t", "remove");
            writer.WriteString("dev", dev);
            writer.WriteEndObject();
        }

        return SendRawAsync(buffer.WrittenMemory, cancellationToken);
    }

    /// <summary>Sends a sealed <c>msg</c> to a peer device on the account.</summary>
    public Task SendMsgAsync(string to, string sid, string body, CancellationToken cancellationToken)
    {
        Require(RemoteCrypto.IsId(to) && RemoteCrypto.IsId(sid) && IsBody(body));
        var buffer = new ArrayBufferWriter<byte>(Math.Min(MaxMessageBytes, body.Length + 128));
        using (var writer = new Utf8JsonWriter(buffer))
        {
            writer.WriteStartObject();
            writer.WriteString("t", "msg");
            writer.WriteString("to", to);
            writer.WriteString("sid", sid);
            writer.WriteString("body", body);
            writer.WriteEndObject();
        }

        return SendRawAsync(buffer.WrittenMemory, cancellationToken);
    }

    /// <summary>Sends the exact <c>{"t":"ping"}</c> text frame handled without waking the Durable Object.</summary>
    public Task SendPingAsync(CancellationToken cancellationToken) => SendRawAsync(PingBytes, cancellationToken);

    /// <summary>Attempts an orderly WebSocket close output handshake.</summary>
    public async Task CloseAsync(CancellationToken cancellationToken)
    {
        if (Volatile.Read(ref disposed) != 0)
        {
            return;
        }

        try
        {
            if (socket.State is WebSocketState.Open or WebSocketState.CloseReceived)
            {
                await socket.CloseOutputAsync(WebSocketCloseStatus.NormalClosure, "", cancellationToken).ConfigureAwait(false);
            }
        }
        catch (Exception e) when (e is WebSocketException or ObjectDisposedException or InvalidOperationException or OperationCanceledException)
        {
            // Best effort; Abort/Dispose finishes teardown.
        }
    }

    /// <summary>Aborts the underlying socket immediately, waking any blocked send or receive.</summary>
    public void Abort() => socket.Abort();

    /// <summary>Aborts and disposes the underlying socket and send gate.</summary>
    public void Dispose()
    {
        if (Interlocked.Exchange(ref disposed, 1) == 0)
        {
            socket.Abort();
            socket.Dispose();
            sendGate.Dispose();
        }
    }

    /// <summary>Strictly parses one UTF-8 JSON server frame; returns false for anything unknown or malformed.</summary>
    internal static bool TryParse(ReadOnlySpan<byte> utf8, out SignalEvent? message)
    {
        message = null;
        if (utf8.IsEmpty || utf8.Length > MaxMessageBytes)
        {
            return false;
        }

        try
        {
            using var doc = JsonDocument.Parse(utf8.ToArray(), ParseOptions);
            var root = doc.RootElement;
            if (root.ValueKind != JsonValueKind.Object)
            {
                return false;
            }

            if (!TryReadFields(root, out var fields) || !fields.TryGetValue("t", out var typeEl) || typeEl.ValueKind != JsonValueKind.String)
            {
                return false;
            }

            message = typeEl.GetString() switch
            {
                "hello" => ParseHello(fields),
                "ok" => ParseOk(fields),
                "msg" => ParseMsg(fields),
                "removed" => ParseRemoved(fields),
                "err" => ParseErr(fields),
                "pong" => fields.Count == 1 ? new SignalPong() : null,
                _ => null,
            };
            return message is not null;
        }
        catch (JsonException)
        {
            return false;
        }
    }

    private static SignalHello? ParseHello(Dictionary<string, JsonElement> fields)
    {
        if (fields.Count != 3
            || !fields.TryGetValue("v", out var versionEl)
            || versionEl.ValueKind != JsonValueKind.Number
            || !versionEl.TryGetInt64(out var version)
            || version != 1
            || !fields.TryGetValue("nonce", out var nonceEl)
            || nonceEl.ValueKind != JsonValueKind.String)
        {
            return null;
        }

        var nonce = nonceEl.GetString();
        return IsBase64Url(nonce, ServerNonceChars, ServerNonceChars) ? new SignalHello(nonce) : null;
    }

    private static SignalOk? ParseOk(Dictionary<string, JsonElement> fields)
    {
        if (fields.Count != 2
            || !fields.TryGetValue("devices", out var devicesEl)
            || devicesEl.ValueKind != JsonValueKind.Array
            || devicesEl.GetArrayLength() > MaxDevices)
        {
            return null;
        }

        var devices = new List<SignalDevice>(devicesEl.GetArrayLength());
        var seenDevs = new HashSet<string>(StringComparer.Ordinal);
        foreach (var item in devicesEl.EnumerateArray())
        {
            if (item.ValueKind != JsonValueKind.Object || !TryReadFields(item, out var deviceFields) || deviceFields.Count != 5)
            {
                return null;
            }

            if (!deviceFields.TryGetValue("dev", out var devEl) || devEl.ValueKind != JsonValueKind.String
                || !deviceFields.TryGetValue("role", out var roleEl) || roleEl.ValueKind != JsonValueKind.String
                || !deviceFields.TryGetValue("added", out var addedEl) || addedEl.ValueKind != JsonValueKind.Number || !addedEl.TryGetInt64(out var added) || added < 0
                || !deviceFields.TryGetValue("seen", out var seenEl) || seenEl.ValueKind != JsonValueKind.Number || !seenEl.TryGetInt64(out var seen) || seen < 0
                || !deviceFields.TryGetValue("online", out var onlineEl) || onlineEl.ValueKind is not (JsonValueKind.True or JsonValueKind.False))
            {
                return null;
            }

            var dev = devEl.GetString();
            var role = roleEl.GetString();
            if (!RemoteCrypto.IsId(dev) || role is not ("laptop" or "phone") || !seenDevs.Add(dev!))
            {
                return null;
            }

            devices.Add(new SignalDevice(dev!, role, added, seen, onlineEl.GetBoolean()));
        }

        return new SignalOk(devices);
    }

    private static SignalMsg? ParseMsg(Dictionary<string, JsonElement> fields)
    {
        if (fields.Count != 4
            || !fields.TryGetValue("from", out var fromEl) || fromEl.ValueKind != JsonValueKind.String
            || !fields.TryGetValue("sid", out var sidEl) || sidEl.ValueKind != JsonValueKind.String
            || !fields.TryGetValue("body", out var bodyEl) || bodyEl.ValueKind != JsonValueKind.String)
        {
            return null;
        }

        var from = fromEl.GetString();
        var sid = sidEl.GetString();
        var body = bodyEl.GetString();
        return RemoteCrypto.IsId(from) && RemoteCrypto.IsId(sid) && IsBody(body)
            ? new SignalMsg(from!, sid!, body!)
            : null;
    }

    private static SignalRemoved? ParseRemoved(Dictionary<string, JsonElement> fields)
    {
        if (fields.Count != 2 || !fields.TryGetValue("dev", out var devEl) || devEl.ValueKind != JsonValueKind.String)
        {
            return null;
        }

        var dev = devEl.GetString();
        return RemoteCrypto.IsId(dev) ? new SignalRemoved(dev!) : null;
    }

    private static SignalErr? ParseErr(Dictionary<string, JsonElement> fields)
    {
        if (fields.Count != 2 || !fields.TryGetValue("code", out var codeEl) || codeEl.ValueKind != JsonValueKind.String)
        {
            return null;
        }

        var code = codeEl.GetString();
        return code is "denied" or "offline" or "full" or "rate" or "update" or "bad"
            ? new SignalErr(code)
            : null;
    }

    // Rejects duplicate keys explicitly so no second value can silently shadow the first.
    private static bool TryReadFields(JsonElement obj, out Dictionary<string, JsonElement> fields)
    {
        fields = new Dictionary<string, JsonElement>(StringComparer.Ordinal);
        foreach (var prop in obj.EnumerateObject())
        {
            if (!fields.TryAdd(prop.Name, prop.Value))
            {
                return false;
            }
        }

        return true;
    }

    private async Task SendRawAsync(ReadOnlyMemory<byte> payload, CancellationToken cancellationToken)
    {
        Require(payload.Length <= MaxMessageBytes);
        ObjectDisposedException.ThrowIf(Volatile.Read(ref disposed) != 0, this);
        await sendGate.WaitAsync(cancellationToken).ConfigureAwait(false);
        try
        {
            ObjectDisposedException.ThrowIf(Volatile.Read(ref disposed) != 0, this);
            await socket.SendAsync(payload, WebSocketMessageType.Text, endOfMessage: true, cancellationToken).ConfigureAwait(false);
        }
        finally
        {
            try
            {
                _ = sendGate.Release();
            }
            catch (ObjectDisposedException)
            {
                // Disposed while this send was finishing.
            }
        }
    }

    private static Uri BuildEndpoint(Uri server, string accountId, bool allowLoopback)
    {
        ArgumentNullException.ThrowIfNull(server);
        if (!server.IsAbsoluteUri
            || !string.IsNullOrEmpty(server.UserInfo)
            || !string.IsNullOrEmpty(server.Query)
            || !string.IsNullOrEmpty(server.Fragment)
            || (server.AbsolutePath.Length > 0 && server.AbsolutePath != "/"))
        {
            throw new ArgumentException("Invalid signalling server URI", nameof(server));
        }

        var isWss = string.Equals(server.Scheme, "wss", StringComparison.OrdinalIgnoreCase);
        var isLoopbackWs = allowLoopback
            && string.Equals(server.Scheme, "ws", StringComparison.OrdinalIgnoreCase)
            && string.Equals(server.Host, "127.0.0.1", StringComparison.Ordinal);
        if ((!isWss && !isLoopbackWs) || string.IsNullOrEmpty(server.Host))
        {
            throw new ArgumentException("Invalid signalling server URI", nameof(server));
        }

        if (!RemoteCrypto.IsId(accountId))
        {
            throw new ArgumentException("Invalid account id", nameof(accountId));
        }

        return new UriBuilder(server) { Path = "/v1/a/" + accountId, Query = "", Fragment = "" }.Uri;
    }

    private static bool IsSignature(string? text) => IsBase64Url(text, SignatureChars, SignatureChars);

    private static bool IsBody(string? text) => IsBase64Url(text, 1, RemoteCrypto.MaxBodyLength);

    private static bool IsBase64Url([System.Diagnostics.CodeAnalysis.NotNullWhen(true)] string? text, int min, int max) =>
        text is not null && text.Length >= min && text.Length <= max && text.All(c => char.IsAsciiLetterOrDigit(c) || c is '-' or '_');

    private static void Require(bool ok)
    {
        if (!ok)
        {
            throw new ArgumentException("A signalling message value has the wrong shape or size");
        }
    }
}
