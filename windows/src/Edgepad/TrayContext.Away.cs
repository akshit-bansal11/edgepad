using Edgepad.Streaming;
using Edgepad.Trust;
using Edgepad.Ui;

namespace Edgepad;

// The bar shown while a phone is connected from away, through the relay.
internal sealed partial class TrayContext
{
    // In the order they came, which is their place from the bottom.
    private readonly OrderedDictionary<string, ViewingBar> awayBars = [];

    /// <summary>From any thread; a null name when the phone is gone. A bar that cannot be shown costs only the bar.</summary>
    private void ShowAway(string id, string? name) => ui.Post(
        _ =>
        {
            if (awayBars.Remove(id, out var old))
            {
                old.Dismiss();
                StackAway();
            }

            if (name is null)
            {
                return;
            }

            try
            {
                var bar = new ViewingBar(name, () => StopAway(id), away: true);
                awayBars[id] = bar;
                bar.Sized += StackAway;
                bar.Show();
            }
            catch (Exception e)
            {
                Log.Write($"The bar for a phone connected from away did not show: {e.GetType().Name}");
            }
        },
        null);

    private void StackAway()
    {
        var bars = awayBars.Values.ToArray();
        if (bars.Length == 0)
        {
            return;
        }

        var work = Screen.PrimaryScreen?.WorkingArea ?? SystemInformation.WorkingArea;
        var places = BarStack.Place(work, [.. bars.Select(bar => bar.Size)], Theme.Scale(12, bars[0].DeviceDpi));
        for (var i = 0; i < bars.Length; i++)
        {
            bars[i].Location = places[i].Location;
        }
    }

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
            remote?.Refuse(id);
        }
    });
}
