namespace Edgepad.Notify;

/// <summary>What a session needs from the tray for notifications, both ways. Each is read again when it is used.</summary>
/// <param name="ShowPhone">The Show phone notifications switch.</param>
/// <param name="Show">
/// Puts a phone notification on screen; any thread. The second argument sends a typed reply; the third is cancelled when the
/// session that sent it ends, which takes the card down.
/// </param>
/// <param name="Forward">The Send laptop notifications to phone switch, false where Windows does not let this exe read them.</param>
internal sealed record NotifyHooks(Func<bool> ShowPhone, Action<PhoneNotification, Action<string>, CancellationToken> Show, Func<bool> Forward);
