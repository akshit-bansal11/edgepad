using System.Drawing;
using Edgepad.Notify;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>Closes every dialog of the process, so nothing else runs beside it.</summary>
[CollectionDefinition(nameof(ShellDialogTests), DisableParallelization = true)]
[Collection(nameof(ShellDialogTests))]
public sealed class ShellDialogTests
{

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
