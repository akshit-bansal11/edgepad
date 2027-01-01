using Edgepad.Protocol;
using Edgepad.Streaming;
using Edgepad.Ui;

namespace Edgepad;

/// <summary>The phone's screen and camera, shown in a window of its own.</summary>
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

        phoneCamera.View(null);
        PhoneViewer.Lift();
        DesktopWindow.Open(activate: true);
        host.StartPhoneStream(PhoneScreen, front: false);
    }

    private void ToggleShowCamera()
    {
        if (phoneCamera.Viewing)
        {
            phoneCamera.View(null);
            DesktopWindow.CloseShown();
            return;
        }

        if (ShowingPhoneScreen)
        {
            host.StopPhoneStream(PhoneScreen);
        }

        var window = DesktopWindow.Open(activate: true);
        window.SwitchesCamera(phoneCamera.Flip);
        CameraView? view = null;
        view = new CameraView(SynchronizationContext.Current!, () => phoneCamera.Unview(view!));

        // Closed before the first picture, the view has no viewer of its own to hear it from.
        window.FormClosed += (_, _) => phoneCamera.Unview(view);
        phoneCamera.View(view);
    }

    private void RefreshScreenRow()
    {
        (showScreenRow.Text, showScreenRow.Enabled, showScreenRow.Hint) = TrayRows.Screen(ShowingPhoneScreen, host.PhoneStreamRefusal);
        (showCameraRow.Text, showCameraRow.Enabled, showCameraRow.Hint) = TrayRows.Camera(phoneCamera.Viewing, host.PhoneStreamRefusal);
    }
}
