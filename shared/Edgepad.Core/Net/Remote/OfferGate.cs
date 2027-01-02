using System.Buffers.Text;
using System.Security.Cryptography;
using System.Text;

namespace Edgepad.Net;

/// <summary>
/// The laptop's guard against a replayed exchange: each <c>hello</c> gets a fresh <c>nl</c>, which answers one offer
/// within 30 s. One exchange is pending per phone, so the caller passes only phones it has listed, and only after
/// the message opened under that phone's key.
/// </summary>
internal sealed class OfferGate
{
    private const long LifeMs = 30_000;
    private const long QuietMs = 2_000;
    private const int NonceBytes = 16;

    private readonly Lock gate = new();
    private readonly Dictionary<string, Pending> pending = new(StringComparer.Ordinal);

    /// <summary>The <c>nl</c> to answer a <c>hello</c> with; null to ignore it.</summary>
    /// <param name="nowMs">A clock that only goes forward, as <see cref="Environment.TickCount64"/>.</param>
    public string? Ready(string phone, string np, long nowMs)
    {
        if (!RemoteCrypto.IsExchangeNonce(np))
        {
            return null;
        }

        lock (gate)
        {
            if (pending.TryGetValue(phone, out var last) && nowMs - last.At < QuietMs)
            {
                return null;
            }

            var nl = Base64Url.EncodeToString(RandomNumberGenerator.GetBytes(NonceBytes));
            pending[phone] = new Pending(np, nl, nowMs);
            return nl;
        }
    }

    /// <summary>True once for the offer that carries the pending pair, in time.</summary>
    public bool Accept(string phone, string np, string nl, long nowMs)
    {
        lock (gate)
        {
            if (!pending.TryGetValue(phone, out var mine) || nowMs - mine.At > LifeMs || !Same(mine.Np, np) || !Same(mine.Nl, nl))
            {
                return false;
            }

            pending.Remove(phone);
            return true;
        }
    }

    private static bool Same(string a, string b) =>
        CryptographicOperations.FixedTimeEquals(Encoding.UTF8.GetBytes(a), Encoding.UTF8.GetBytes(b));

    private sealed record Pending(string Np, string Nl, long At);
}
