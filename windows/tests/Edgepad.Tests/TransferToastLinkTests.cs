using System.Globalization;
using System.Reflection;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The card's links are measured whole, fit side by side in every language, and take no focus from behind.</summary>
public sealed class TransferToastLinkTests
{
    [Theory]
    [InlineData(-1, false, 3, -1)]
    [InlineData(2, false, 3, -1)]
    [InlineData(-1, true, 3, 0)]
    [InlineData(2, true, 3, 2)]
    [InlineData(-1, true, 0, -1)]
    public void OnlyTheForegroundCardHasARing(int focused, bool foreground, int slots, int expected) =>
        Assert.Equal(expected, ToastHold.Focus(focused, foreground, slots));

    [Theory]
    [InlineData("en")]
    [InlineData("ar")]
    [InlineData("de")]
    [InlineData("es")]
    [InlineData("fr")]
    [InlineData("hi")]
    [InlineData("it")]
    [InlineData("ja")]
    [InlineData("ko")]
    [InlineData("nl")]
    [InlineData("pl")]
    [InlineData("pt-BR")]
    [InlineData("ru")]
    [InlineData("tr")]
    [InlineData("zh-Hans")]
    public void LinksAreWholeAndSideBySideInsideTheCard(string culture)
    {
        var before = CultureInfo.CurrentUICulture;
        try
        {
            CultureInfo.CurrentUICulture = CultureInfo.GetCultureInfo(culture);
            var type = typeof(TransferToast).GetNestedType("ToastWindow", BindingFlags.NonPublic)!;
            var measure = type.GetMethod("LinkWidth", BindingFlags.NonPublic | BindingFlags.Static)!;
            var font = Theme.Font(12, Weight.Bold);
            int Width(string text) => (int)measure.Invoke(null, [text, font])!;

            var open = Width(Strings.Xfer_OpenFolder);
            var whole = TextRenderer.MeasureText(
                Strings.Xfer_OpenFolder, font, new Size(int.MaxValue, int.MaxValue),
                TextFormatFlags.NoPadding | TextFormatFlags.SingleLine | TextFormatFlags.NoPrefix).Width;
            Assert.True(open >= whole, $"{open} < {whole}");

            // From the text's left edge (60) to the card's right padding (16), with 16 between the two.
            Assert.InRange(Width(Strings.Xfer_Retry) + 16 + open, 1, TransferToast.CardWidth - 60 - 16);
        }
        finally
        {
            CultureInfo.CurrentUICulture = before;
        }
    }
}
