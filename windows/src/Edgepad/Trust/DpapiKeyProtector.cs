using Edgepad.Dashboard;

namespace Edgepad.Trust;

/// <summary>
/// Keeps the Wi-Fi and USB pairing keys with DPAPI for this Windows user (CurrentUser scope, no UI), the way
/// <see cref="WindowsSecretStore"/> keeps its secrets: a copy of <c>pairings.txt</c> taken off this account, or off this
/// machine, does not let anyone resume a phone's link. A key Windows can no longer open (the account's keys were
/// reset) reads as no pairing, so that phone pairs again.
/// </summary>
internal sealed class DpapiKeyProtector : IKeyProtector
{
    public string Scheme => "dpapi";

    public byte[]? Protect(byte[] key) => WindowsSecretStore.Protect(key);

    public byte[]? Unprotect(byte[] stored) => WindowsSecretStore.Unprotect(stored);
}
