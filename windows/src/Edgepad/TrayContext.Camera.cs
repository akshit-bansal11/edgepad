using Edgepad.Streaming;
using Edgepad.Ui;

namespace Edgepad;

/// <summary>Both cameras: the phone's here, as "Edgepad Camera", and this laptop's on the phone.</summary>
internal sealed partial class TrayContext
{
    private void SetPhoneCamera(bool on)
    {
        if (!phoneCamera.SetEnabled(on))
        {
            Balloon(Strings.Error_SettingNotSaved, ToolTipIcon.Warning);
        }
    }

    private void SetLaptopCamera(bool on)
    {
        if (!LaptopCamera.In(pin.Folder).Set(on))
        {
            Balloon(Strings.Error_SettingNotSaved, ToolTipIcon.Warning);
        }
    }

    private void SetScreenSwitch(bool on)
    {
        if (!ScreenSwitch.In(pin.Folder).Set(on))
        {
            Balloon(Strings.Error_SettingNotSaved, ToolTipIcon.Warning);
        }

        // The phone is told at once.
        host.NotifyChanged();
    }

    private void RefreshCameraRows()
    {
        var unsupported = phoneCamera.State == CameraHostState.Unsupported;
        phoneCameraRow.Checked = phoneCamera.Enabled;
        phoneCameraRow.Enabled = !unsupported;
        phoneCameraRow.Hint = unsupported ? Strings.Menu_CameraUnsupported : null;
        laptopCameraRow.Checked = LaptopCamera.In(pin.Folder).Enabled;
        screenAllowRow.Checked = ScreenSwitch.In(pin.Folder).Enabled;
        cameraSetupRow.Available = !unsupported && !CameraSetup.IsCurrent();
    }

    // At sign-in no Windows prompt comes out of nowhere: the next start by hand asks, or the menu's row.
    private async Task StartCameraAsync(bool atSignIn)
    {
        if (!atSignIn && phoneCamera.Enabled && !CameraSetup.IsCurrent())
        {
            _ = await CameraSetup.InstallAsync(pin.Folder, byOwner: false);
        }

        phoneCamera.Start();
    }

    private async Task SetUpCameraAsync()
    {
        _ = await CameraSetup.InstallAsync(pin.Folder, byOwner: true);
        phoneCamera.Start();
    }
}
