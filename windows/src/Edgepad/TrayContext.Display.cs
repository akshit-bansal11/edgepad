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
        displayGroup.Available = package;
        displaySetupRow.Available = package && !installed;
        displayRemoveRow.Available = installed;
    }

    private async Task ChangeDriverAsync(bool install)
    {
        if (!await (install ? DriverSetup.InstallAsync() : DriverSetup.RemoveAsync()))
        {
            Balloon(Strings.Display_SetupFailed, ToolTipIcon.Warning);
        }
    }
}
