using Edgepad.Notify;
using Edgepad.Trust;
using Edgepad.Ui;

namespace Edgepad;

/// <summary>The notification switches: phone notifications, file transfer notifications, and laptop notifications to phone.</summary>
internal sealed partial class TrayContext
{
    /// <summary>Holds from this moment whether or not it could be saved, and a phone already connected hears of it now.</summary>
    private void SaveSwitch(SwitchFile setting, bool on)
    {
        if (!setting.Set(on))
        {
            Balloon(Strings.Error_SettingNotSaved, ToolTipIcon.Warning);
        }

        host.NotifyChanged();
    }

    /// <summary>Turning it on asks Windows for access first; a refusal leaves it off, and the app hides the row.</summary>
    private async Task SaveLaptopNotifyAsync(bool on)
    {
        if (on && !await WindowsNotificationMonitor.AskAsync())
        {
            // The app hides the row, so say why.
            Balloon(Strings.Error_NotifyRefused, ToolTipIcon.Warning);
            return;
        }

        SaveSwitch(laptopNotifySetting, on);
    }

    /// <summary>
    /// A switch left on from an earlier run asks again at launch, so a refusal (access taken back in Windows' settings) is
    /// known before a phone connects. Posted: the ask belongs on the UI thread once the message loop runs.
    /// </summary>
    private void AskNotificationAccessAtStart()
    {
        if (laptopNotifySetting.Enabled && WindowsNotificationMonitor.Offered)
        {
            ui.Post(_ => _ = WindowsNotificationMonitor.AskAsync(), null);
        }
    }
}
