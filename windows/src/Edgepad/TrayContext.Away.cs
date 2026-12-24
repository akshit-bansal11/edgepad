using Edgepad.Trust;
using Edgepad.Ui;

namespace Edgepad;

// The bar shown while a phone is connected from away, through the relay.
internal sealed partial class TrayContext
{
    private readonly Dictionary<string, ViewingBar> awayBars = [];

    /// <summary>From any thread; a null name when the phone is gone. A bar that cannot be shown costs only the bar.</summary>
    private void ShowAway(string id, string? name) => ui.Post(
        _ =>
        {
            if (awayBars.Remove(id, out var old))
            {
                old.Dismiss();
            }

            if (name is null)
            {
                return;
            }

            try
            {
                var bar = new ViewingBar(name, () => StopAway(id), away: true);
                awayBars[id] = bar;
                bar.Show();
            }
            catch (Exception e)
            {
                Log.Write($"The bar for a phone connected from away did not show: {e.GetType().Name}");
            }
        },
        null);

    // Hung up from here first, so auto-lock does not take it for a lost phone. Off the UI thread: ending a session can
    // wait behind a write to a stalled phone.
    private void StopAway(string id) => _ = Task.Run(() =>
    {
        try
        {
            host.HangUpRemote(PairedLinks.AddressOf(id));
        }
        finally
        {
            relay?.Refuse(id);
        }
    });
}
