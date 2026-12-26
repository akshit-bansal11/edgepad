using Edgepad.Protocol;
using Edgepad.Streaming;
using Edgepad.Ui;

namespace Edgepad;

/// <summary>The phone's screen, shown in a window of its own.</summary>
internal sealed partial class TrayContext
{
    private const int PhoneScreen = 2;

    private bool ShowingPhoneScreen => host.PhoneStream(PhoneScreen) is StreamState.Asking or StreamState.Starting or StreamState.Live;

    private void ToggleShowScreen()
    {
        if (ShowingPhoneScreen)
        {
            host.StopPhoneStream(PhoneScreen);
            DesktopWindow.CloseShown();
            return;
        }

        PhoneViewer.Lift();
        DesktopWindow.Open(activate: true);
        host.StartPhoneStream(PhoneScreen, front: false);
    }

    private void RefreshScreenRow() =>
        (showScreenRow.Text, showScreenRow.Enabled, showScreenRow.Hint) = TrayRows.Screen(ShowingPhoneScreen, host.PhoneStreamRefusal);
}
