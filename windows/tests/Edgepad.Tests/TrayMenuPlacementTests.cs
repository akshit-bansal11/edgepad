using System.Drawing;
using System.Windows.Forms;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>Where the tray menu's submenus open.</summary>
public sealed class TrayMenuPlacementTests
{
    [Theory]
    // The main screen of two, the menu at its right edge: left, not on to the second screen.
    [InlineData(0, 0, 2560, 1392, 2255, 1100, false, 1955, 1092)]
    // Room on the right: right, and left in a right-to-left language.
    [InlineData(0, 0, 1920, 1040, 800, 500, false, 1090, 500)]
    [InlineData(0, 0, 1920, 1040, 800, 500, true, 500, 500)]
    // No room on the left in a right-to-left language: right.
    [InlineData(0, 0, 1920, 1040, 5, 500, true, 295, 500)]
    // A screen to the left of the main one.
    [InlineData(-1920, 0, 1920, 1040, -295, 500, false, -595, 500)]
    [InlineData(-1920, 0, 1920, 1040, -1915, 500, false, -1625, 500)]
    // The bottom edge: moved up.
    [InlineData(0, 0, 1920, 1040, 800, 1000, false, 1090, 740)]
    // Neither side fits: the usual one, moved inside.
    [InlineData(0, 0, 500, 1040, 105, 500, false, 200, 500)]
    [InlineData(0, 0, 500, 1040, 105, 500, true, 0, 500)]
    public void ASubmenuStaysOnItsParentsScreen(int x, int y, int width, int height, int rowX, int rowY, bool rtl, int atX, int atY)
    {
        var at = TrayMenu.Beside(new Rectangle(rowX, rowY, 290, 34), new Size(300, 300), new Rectangle(x, y, width, height), rtl);

        Assert.Equal(new Point(atX, atY), at);
    }

    // Through Windows' own showing of a submenu, which must not move it again.
    [Fact]
    public void AnOpenSubmenuIsInsideTheScreenOfItsMenu()
    {
        Exception? failure = null;
        var thread = new Thread(() =>
        {
            try
            {
                var work = Screen.PrimaryScreen!.WorkingArea;
                using var menu = new TrayMenu();
                using var submenu = new TrayMenu(withHeader: false);
                submenu.Items.Add(new MenuRow("One", Icons.Camera));
                submenu.Opening += (_, _) => submenu.Restyle();
                var row = new MenuRow("Cameras", Icons.Camera) { DropDown = submenu };
                menu.Items.Add(row);
                menu.Restyle();
                menu.Show(new Point(work.Right - menu.Width, work.Top));

                row.ShowDropDown();
                Application.DoEvents();

                Assert.True(work.Contains(submenu.Bounds), $"{submenu.Bounds} is not inside {work}");
                Assert.True(submenu.Right <= menu.Left + menu.Padding.Left + 1, $"{submenu.Bounds} is not left of {menu.Bounds}");
                menu.Close();
            }
            catch (Exception e)
            {
                failure = e;
            }
        });
        thread.SetApartmentState(ApartmentState.STA);
        thread.Start();
        thread.Join();

        Assert.Null(failure);
    }
}
