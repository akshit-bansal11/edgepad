using System.Drawing;
using System.Globalization;
using Edgepad.Notify;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>Changes the language and closes every dialog of the process, so nothing else runs beside it.</summary>
[CollectionDefinition(nameof(DesktopShellTests), DisableParallelization = true)]
[Collection(nameof(DesktopShellTests))]
public sealed class DesktopShellTests
{
    [Fact]
    public void ALanguageChosenInAPostedCallbackStays()
    {
        var before = CultureInfo.CurrentUICulture;
        Assert.True(Program.UseLanguage("de"));

        // What a posted callback does: run under a copy of the context, which is dropped when it returns.
        ExecutionContext.Run(ExecutionContext.Capture()!, _ => Program.UseLanguage("fr"), null);
        var words = Strings.Common_Close;
        var expected = Strings.ResourceManager.GetString(nameof(Strings.Common_Close), CultureInfo.GetCultureInfo("fr"));

        Strings.Culture = null;
        CoreStrings.Culture = null;
        CultureInfo.DefaultThreadCurrentUICulture = null;
        CultureInfo.CurrentUICulture = before;
        Assert.Equal(expected, words);
    }

    [Fact]
    public void ClosingAllDialogsCancelsAModalWindow()
    {
        var result = DialogResult.None;
        var thread = new Thread(() =>
        {
            using var form = new Form();
            form.Shown += (_, _) => form.BeginInvoke(Dialogs.CloseAll);
            result = form.ShowDialog();
        });
        thread.SetApartmentState(ApartmentState.STA);

        thread.Start();

        Assert.True(thread.Join(TimeSpan.FromSeconds(30)));
        Assert.Equal(DialogResult.Cancel, result);
    }

    [Theory]
    [InlineData(900, 700)]
    [InlineData(750, 640)]
    public void ANoticeCardStandsOverTheCardsUnderIt(int otherTop, int expectedTop)
    {
        var wanted = new Rectangle(0, 700, 360, 100);
        Rectangle[] others = [new Rectangle(0, otherTop, 360, 100)];

        var placed = PhoneToast.Stacked(wanted, others, 10);

        Assert.Equal(expectedTop, placed.Y);
    }
}
