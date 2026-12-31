using System.Collections;
using System.Globalization;
using System.Resources;
using System.Text.RegularExpressions;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// Every language the app ships has a full set of Strings, and of the CoreStrings the laptop apps share: the keys the
/// English file has, no more and no fewer, each with the same {0} placeholders and the same number of access-key
/// ampersands. A string changed in English ships with all 14 translations in the same change, and this is what holds
/// the translations to it.
/// </summary>
public sealed partial class StringsTests
{
    private static readonly ResourceManager[] Files = [Strings.ResourceManager, CoreStrings.ResourceManager];

    public static TheoryData<string> Cultures
    {
        get
        {
            var all = new TheoryData<string>();
            foreach (var culture in new[] { "zh-Hans", "es", "hi", "de", "fr", "pt-BR", "ja", "ar", "ru", "ko", "it", "nl", "tr", "pl" })
            {
                all.Add(culture);
            }

            return all;
        }
    }

    [Fact]
    public void TheEnglishSetsAreNotEmpty() => Assert.All(Files, file => Assert.NotEmpty(Read(file, CultureInfo.InvariantCulture)));

    [Theory]
    [MemberData(nameof(Cultures))]
    public void TheMajorUpdateNoticeAsksAYesNoQuestionInEveryLanguage(string name)
    {
        var text = Strings.ResourceManager.GetString(nameof(Strings.Update_MajorWarning), CultureInfo.GetCultureInfo(name));
        Assert.NotNull(text);
        Assert.Contains(text.TrimEnd()[^1], "?？؟");
    }

    [Theory]
    [MemberData(nameof(Cultures))]
    public void EveryCultureHasExactlyTheEnglishKeys(string name)
    {
        foreach (var file in Files)
        {
            var english = Read(file, CultureInfo.InvariantCulture);
            var translated = Read(file, CultureInfo.GetCultureInfo(name));

            Assert.Empty(english.Keys.Except(translated.Keys));
            Assert.Empty(translated.Keys.Except(english.Keys));
        }
    }

    [Theory]
    [MemberData(nameof(Cultures))]
    public void EveryTranslationKeepsThePlaceholdersAndTheAccessKey(string name)
    {
        foreach (var file in Files)
        {
            var english = Read(file, CultureInfo.InvariantCulture);
            var translated = Read(file, CultureInfo.GetCultureInfo(name));

            foreach (var (key, source) in english)
            {
                var value = translated[key];
                Assert.True(Placeholders(source).SequenceEqual(Placeholders(value)), $"{name}: {key} has different placeholders");
                Assert.True(source.Count(c => c == '&') == value.Count(c => c == '&'), $"{name}: {key} has a different number of &");
            }
        }
    }

    /// <summary>Each menu level, by the keys of the rows that can be on screen together.</summary>
    private static readonly string[][] MenuLevels =
    [
        [nameof(Strings.Menu_Transfers), nameof(Strings.Menu_UpdateVersion), nameof(Strings.Menu_BluetoothSettings), nameof(Strings.Menu_Firewall), nameof(Strings.Menu_RestartAdmin), nameof(Strings.Menu_Driver), nameof(Strings.Tray_ShowScreen), nameof(Strings.Tray_ShowCamera), nameof(Strings.Menu_Send), nameof(Strings.Menu_ClipboardHistory), nameof(Strings.Menu_Macros), nameof(Strings.Menu_Group_Cameras), nameof(Strings.Menu_Group_Display), nameof(Strings.Menu_Group_Clipboard), nameof(Strings.Menu_Group_Notifications), nameof(Strings.Menu_Group_Connections), nameof(Strings.Menu_Group_Integrations), nameof(Strings.Menu_Settings), nameof(Strings.Menu_Quit)],
        [nameof(Strings.Menu_SendFiles), nameof(Strings.Menu_SendFolder)],
        [nameof(Strings.Menu_PhoneCamera), nameof(Strings.Camera_Allow), nameof(Strings.Menu_CameraSetup)],
        [nameof(Strings.Menu_DisplaySetUp), nameof(Strings.Menu_DisplayRemove)],
        [nameof(Strings.Menu_StartWithWindows), nameof(Strings.Menu_DropCircle), nameof(Strings.Menu_CheckUpdates), nameof(Strings.Menu_CheckUpdatesNow), nameof(Strings.Menu_OpenLog), nameof(Strings.Menu_Documentation), nameof(Strings.Menu_Discord), nameof(Strings.Menu_Support), nameof(Strings.Menu_RestartAdmin)],
        [nameof(Strings.Menu_ShareClipboard)],
        [nameof(Strings.Menu_ShowPhoneNotifications), nameof(Strings.Menu_ShowTransferNotifications), nameof(Strings.Menu_SendLaptopNotifications)],
        [nameof(Strings.Menu_Network), nameof(Strings.Menu_Security), nameof(Strings.Menu_QrPairing), nameof(Strings.Menu_Wake), nameof(Strings.Menu_Remote), nameof(Strings.Menu_SecondPlayer)],
        [nameof(Strings.Menu_Stats), nameof(Strings.Menu_DeveloperMode), nameof(Strings.Menu_ForDevelopers)],
        [nameof(Strings.Menu_UpdateInstall), nameof(Strings.Menu_UpdateLater), nameof(Strings.Menu_UpdateSkip)],
        [nameof(Strings.Menu_UpdateOpenPage), nameof(Strings.Menu_UpdateLater), nameof(Strings.Menu_UpdateSkip)],
    ];

    [Theory]
    [MemberData(nameof(Cultures))]
    public void EveryMenuRowHasItsOwnAccessKeyAtItsLevel(string name)
    {
        var culture = CultureInfo.GetCultureInfo(name);
        foreach (var level in MenuLevels)
        {
            var keys = level.Select(key => (key, access: Mnemonic.Key(Strings.ResourceManager.GetString(key, culture)))).ToList();

            Assert.All(keys, row => Assert.True(row.access is not null, $"{name}: {row.key} has no access key"));
            Assert.Equal(keys.Count, keys.Select(row => row.access).Distinct().Count());
        }
    }

    [Fact]
    public void EveryEnglishMenuRowHasItsOwnAccessKeyAtItsLevel()
    {
        foreach (var level in MenuLevels)
        {
            var keys = level.Select(key => (key, access: Mnemonic.Key(Strings.ResourceManager.GetString(key, CultureInfo.InvariantCulture)))).ToList();

            Assert.All(keys, row => Assert.True(row.access is not null, $"{row.key} has no access key"));
            Assert.Equal(keys.Count, keys.Select(row => row.access).Distinct().Count());
        }
    }

    /// <summary>The set the culture itself carries, with no fall back to its parent, so a missing file is a failure.</summary>
    private static Dictionary<string, string> Read(ResourceManager file, CultureInfo culture)
    {
        var set = file.GetResourceSet(culture, createIfNotExists: true, tryParents: false);
        Assert.NotNull(set);

        var all = new Dictionary<string, string>();
        foreach (DictionaryEntry entry in set)
        {
            all[(string)entry.Key] = (string)entry.Value!;
        }

        return all;
    }

    private static List<string> Placeholders(string text) =>
        [.. PlaceholderPattern().Matches(text).Select(match => match.Value).Order(StringComparer.Ordinal)];

    [GeneratedRegex(@"\{\d+\}")]
    private static partial Regex PlaceholderPattern();
}
