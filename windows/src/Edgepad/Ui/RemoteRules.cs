using System.Globalization;
using Edgepad.Net;
using Edgepad.Trust;

namespace Edgepad.Ui;

/// <summary>One paired phone row shown in <see cref="RemoteForm"/>.</summary>
/// <param name="LinkId">The phone's pairing id (<see cref="PairedLinks"/>).</param>
/// <param name="Name">The phone's display name.</param>
/// <param name="LastUsed">When the phone last connected, or null if never recorded.</param>
/// <param name="Allowed">True when this phone is listed for remote access.</param>
internal sealed record RemotePhoneRow(string LinkId, string Name, DateTimeOffset? LastUsed, bool Allowed);

/// <summary>What <see cref="RemoteForm"/> reads and runs; the tray supplies the live stores and hosts.</summary>
internal sealed record RemoteActions(
    Func<IReadOnlyList<RemotePhoneRow>> List,
    Func<bool> HasPin,
    Func<RemoteState> State,
    Action Enable,
    Action Disable,
    Action<string> Refuse,
    Action<string> HangUp,
    Func<string, bool> DeleteLocal,
    Action SendRemove,
    Action<Action<RemoteState>>? WatchState = null,
    Action<Action<RemoteState>>? UnwatchState = null,
    Func<string, bool>? Allow = null);

/// <summary>Rules for the Windows remote access window, kept pure so unit tests cover them without UI.</summary>
internal static class RemoteRules
{
    /// <summary>Remote access may only be turned on while a laptop PIN is set.</summary>
    public static bool CanTurnOn(bool hasPin) => hasPin;

    /// <summary>
    /// Builds the phone rows from <paramref name="paired"/>, hiding player-2-only phones and attaching each phone's
    /// last connection time and whether it is listed for remote access.
    /// </summary>
    public static IReadOnlyList<RemotePhoneRow> BuildRows(
        IReadOnlyList<(string Id, string Name)> paired,
        Func<string, bool> isPlayerTwoOnly,
        Func<string, DateTimeOffset?> lastUsed,
        Func<string, bool> isAllowed)
    {
        ArgumentNullException.ThrowIfNull(paired);
        ArgumentNullException.ThrowIfNull(isPlayerTwoOnly);
        ArgumentNullException.ThrowIfNull(lastUsed);
        ArgumentNullException.ThrowIfNull(isAllowed);

        var rows = new List<RemotePhoneRow>(paired.Count);
        foreach (var (id, name) in paired)
        {
            var address = PairedLinks.AddressOf(id);
            if (isPlayerTwoOnly(address))
            {
                continue;
            }

            var label = string.IsNullOrWhiteSpace(name) ? Strings.Phone_Name : name;
            rows.Add(new RemotePhoneRow(id, label, lastUsed(address), isAllowed(id)));
        }

        return rows;
    }

    /// <summary>
    /// Removes or unticks a phone in order: refuse new exchanges, hang up any live remote session,
    /// delete the local entry, then send <c>remove</c> to the server only if local deletion succeeded.
    /// </summary>
    public static bool RemovePhone(string linkId, RemoteActions actions)
    {
        ArgumentNullException.ThrowIfNull(actions);
        actions.Refuse(linkId);
        actions.HangUp(PairedLinks.AddressOf(linkId));
        if (!actions.DeleteLocal(linkId))
        {
            return false;
        }

        actions.SendRemove();
        return true;
    }

    /// <summary>Plain label for the phone's last connection time.</summary>
    public static string LastUsedText(DateTimeOffset? lastUsed, DateTimeOffset now, TimeZoneInfo? zone = null, CultureInfo? culture = null)
    {
        if (lastUsed is not { } at)
        {
            return Strings.Remote_Never;
        }

        zone ??= TimeZoneInfo.Local;
        var shown = TimeZoneInfo.ConvertTime(at, zone);
        var current = TimeZoneInfo.ConvertTime(now, zone);
        if (shown.Date == current.Date)
        {
            return Strings.Remote_LastUsedToday;
        }

        var format = shown.Year == current.Year ? "d MMM" : "d MMM yyyy";
        return Strings.Remote_LastUsed.Fill(shown.ToString(format, culture ?? CultureInfo.CurrentCulture));
    }

    /// <summary>Plain label for <see cref="RemoteState"/>.</summary>
    public static string StateText(RemoteState state) => state switch
    {
        RemoteState.Connecting => Strings.Remote_Connecting,
        RemoteState.Online => Strings.Remote_Online,
        RemoteState.SetUpAgain => Strings.Remote_SetUpAgain,
        _ => Strings.Remote_Off,
    };
}
