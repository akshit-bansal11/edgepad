using Edgepad.SecondScreen;
using Edgepad.Ui;

namespace Edgepad;

/// <summary>Act as display in the tray: the driver's setup and removal. Without a package beside the program neither shows.</summary>
internal sealed partial class TrayContext
{
    private void RefreshDisplayRows()
    {
        var package = DriverSetup.HasPackage;
        var installed = package && DriverSetup.Installed;
        var setup = DriverSetup.CanInstall && !installed;
        displayGroup.Available = setup || installed;
        displaySetupRow.Available = setup;
        displayRemoveRow.Available = installed;
    }

    private async Task ChangeDriverAsync(bool install)
    {
        // No handle is kept on a driver that is about to change.
        SecondScreenHost.Shared.Dispose();
        if (!await (install ? DriverSetup.InstallAsync() : DriverSetup.RemoveAsync()))
        {
            Balloon(Strings.Display_SetupFailed, ToolTipIcon.Warning);
        }
    }
}
