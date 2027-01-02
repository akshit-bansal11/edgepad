using Edgepad.Protocol;

namespace Edgepad.Dispatch;

/// <summary>
/// The TEXT UNAVAILABLE entries for this laptop's own switches that are off, so the phone does not show what they
/// govern as missing. Said only to an admitted phone with full control. Each argument is the switch as it stands;
/// null is something this laptop does not have, which is said nothing about.
/// </summary>
internal static class LaptopSwitches
{
    public static List<string> Off(bool clipboard, bool? notify, bool? phoneNotify, bool? camera = null, bool? screen = null, bool? secondScreen = null, bool? screenPeek = null)
    {
        List<string> off = [];
        Add(clipboard, Feature.Clipboard);
        Add(notify, Feature.Notify);
        Add(phoneNotify, Feature.PhoneNotify);
        Add(camera, Feature.LaptopCamera);
        Add(screen, Feature.Screen);
        Add(secondScreen, Feature.Display);
        Add(screenPeek, Feature.ScreenPeek);
        return off;

        void Add(bool? on, string feature)
        {
            if (on == false)
            {
                off.Add($"{feature}:{UnavailableReason.Off}");
            }
        }
    }
}
