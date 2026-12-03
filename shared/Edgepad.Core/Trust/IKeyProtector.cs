namespace Edgepad.Trust;

/// <summary>
/// How <see cref="PairedLinks"/> keeps a pairing key at rest: DPAPI for this Windows user (DpapiKeyProtector in the
/// Windows app), AES-GCM under a wrapping key from the desktop's Secret Service on Linux (LinuxKeyProtector). When it
/// fails, the key is kept as it is, in a 0600 file in a 0700 folder (<see cref="PrivateStorage"/>).
/// Neither method throws: a failure is null.
/// </summary>
internal interface IKeyProtector
{
    /// <summary>The name written beside each key it protected, letters and digits only; never <c>plain</c>.</summary>
    string Scheme { get; }

    /// <summary>The key in its protected form; null when it could not be protected.</summary>
    byte[]? Protect(byte[] key);

    /// <summary>The key back from what <see cref="Protect"/> made; null when it cannot be opened here.</summary>
    byte[]? Unprotect(byte[] stored);

    /// <summary>
    /// True when the last <see cref="Unprotect"/> failed only for now: the keyring holding the wrapping key is locked, as
    /// GNOME Keyring often is after an autologin, or not answering yet. Such a key is not lost, so the phone is not told to pair again.
    /// </summary>
    bool Locked => false;
}
