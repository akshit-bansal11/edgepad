using System.Globalization;
using Edgepad.Net;
using Edgepad.Trust;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class RemoteFormTests
{
    private const string PhoneOneId = "00112233445566778899aabbccddeeff";
    private const string PhoneTwoId = "ffeeddccbbaa99887766554433221100";

    [Fact]
    public void OnIsDisabledWithoutAPin()
    {
        Assert.False(RemoteRules.CanTurnOn(hasPin: false));
        Assert.True(RemoteRules.CanTurnOn(hasPin: true));
    }

    [Fact]
    public void PlayerTwoOnlyPhonesAreHidden()
    {
        IReadOnlyList<(string Id, string Name)> paired =
        [
            (PhoneOneId, "Pixel 8"),
            (PhoneTwoId, "Guest phone"),
        ];
        var last = new DateTimeOffset(2027, 1, 2, 10, 0, 0, TimeSpan.Zero);

        var rows = RemoteRules.BuildRows(
            paired,
            address => string.Equals(address, PairedLinks.AddressOf(PhoneTwoId), StringComparison.OrdinalIgnoreCase),
            address => string.Equals(address, PairedLinks.AddressOf(PhoneOneId), StringComparison.OrdinalIgnoreCase) ? last : null,
            id => string.Equals(id, PhoneOneId, StringComparison.OrdinalIgnoreCase));

        var only = Assert.Single(rows);
        Assert.Equal(PhoneOneId, only.LinkId);
        Assert.Equal("Pixel 8", only.Name);
        Assert.Equal(last, only.LastUsed);
        Assert.True(only.Allowed);
    }

    [Fact]
    public void RemoveRunsRefuseHangUpDeleteLocalThenSendRemove()
    {
        var steps = new List<string>();
        var actions = new RemoteActions(
            () => [],
            () => true,
            () => RemoteState.Online,
            () => steps.Add("enable"),
            () => steps.Add("disable"),
            id => steps.Add("refuse:" + id),
            address => steps.Add("hangup:" + address),
            id =>
            {
                steps.Add("delete:" + id);
                return true;
            },
            () => steps.Add("send-remove"));

        var removed = RemoteRules.RemovePhone(PhoneOneId, actions);

        Assert.True(removed);
        Assert.Equal(
            [
                "refuse:" + PhoneOneId,
                "hangup:" + PairedLinks.AddressOf(PhoneOneId),
                "delete:" + PhoneOneId,
                "send-remove",
            ],
            steps);
    }

    [Fact]
    public void RemoveStopsBeforeSendRemoveWhenDeleteLocalFails()
    {
        var steps = new List<string>();
        var actions = new RemoteActions(
            () => [],
            () => true,
            () => RemoteState.Online,
            () => { },
            () => { },
            id => steps.Add("refuse:" + id),
            address => steps.Add("hangup:" + address),
            id =>
            {
                steps.Add("delete:" + id);
                return false;
            },
            () => steps.Add("send-remove"));

        var removed = RemoteRules.RemovePhone(PhoneOneId, actions);

        Assert.False(removed);
        Assert.Equal(
            [
                "refuse:" + PhoneOneId,
                "hangup:" + PairedLinks.AddressOf(PhoneOneId),
                "delete:" + PhoneOneId,
            ],
            steps);
    }

    [Fact]
    public void LastUsedTextFormatsTodayDateAndNever()
    {
        var now = new DateTimeOffset(2027, 1, 2, 15, 0, 0, TimeSpan.Zero);
        var culture = CultureInfo.InvariantCulture;

        Assert.Equal(Strings.Remote_Never, RemoteRules.LastUsedText(null, now, TimeZoneInfo.Utc, culture));
        Assert.Equal(Strings.Remote_LastUsedToday, RemoteRules.LastUsedText(now.AddHours(-2), now, TimeZoneInfo.Utc, culture));
        Assert.Equal(Strings.Remote_LastUsed.Fill("28 Dec 2026"), RemoteRules.LastUsedText(new DateTimeOffset(2026, 12, 28, 9, 0, 0, TimeSpan.Zero), now, TimeZoneInfo.Utc, culture));
    }
}
