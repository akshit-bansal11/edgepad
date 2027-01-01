using System.Globalization;
using System.Text;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Edgepad.Ui;

namespace Edgepad.Bluetooth;

/// <summary>Stream 4, this laptop's camera on the phone.</summary>
internal sealed partial class Session
{
    private const byte LaptopCameraStream = 4;

    private LaptopCamera Lens => LaptopCamera.In(pin.Folder);

    // Named only while it can be used: a network link, a window for the card, the switch on and a camera there.
    private bool OffersLaptopCamera => OnNetwork && Ui is not null && Lens.Enabled && CameraCapture.Present();

    private bool OffersScreen => OnNetwork && ScreenCapture.Supported;

    private bool LaptopCameraOff => OnNetwork && Ui is not null && !Lens.Enabled && CameraCapture.Present();

    private void ServeLaptopCamera(Session socket, SynchronizationContext ui) =>
        new LaptopCameraStreamer(
            socket.frames,
            Lens,
            link.Label,
            address,
            new CameraSeams(
                DesktopGate.Now,
                stop => CameraCard.Show(ui, link.Label, stop),
                CameraCapture.Open,
                (width, height, bitrate) => H264Encoder.TryCreate(width, height, 30, bitrate)),
            () => !Holds(socket, LaptopCameraStream),
            socket.Dispose,
            socket.ended.Token).Run();

    /// <summary>The viewing card with the camera's words, one place below the screen's so that neither covers the other.</summary>
    private sealed class CameraCard : ICameraCard
    {
        private const int ShowWaitMs = 5000;
        private static readonly CompositeFormat Using = CompositeFormat.Parse(Strings.Viewing_Camera);

        private readonly SynchronizationContext ui;
        private ViewingBar? bar;

        private CameraCard(SynchronizationContext ui) => this.ui = ui;

        public bool InView => bar is { } shown && Screen.PrimaryScreen is { } screen && (shown.PutAway || ViewingBar.Probe(shown.Window, screen.Bounds).Shown);

        public static CameraCard? Show(SynchronizationContext ui, string phone, Action stop)
        {
            var card = new CameraCard(ui);
            var shown = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
            ui.Post(
                _ =>
                {
                    try
                    {
                        card.bar = new ViewingBar(phone, stop, cross: true, says: string.Format(CultureInfo.CurrentCulture, Using, phone), below: 1, hardwareOnly: true);
                        card.bar.Show();
                        shown.SetResult();
                    }
                    catch (Exception e)
                    {
                        shown.SetException(e);
                    }
                },
                null);
            try
            {
                if (shown.Task.Wait(ShowWaitMs))
                {
                    return card;
                }
            }
            catch (AggregateException e)
            {
                Log.Write($"The camera card could not be made: {e.InnerException?.Message}");
            }

            card.Dispose();
            return null;
        }

        public void Tick() => ui.Post(_ => bar?.Raise(), null);

        // Posted after the one that shows it, so the card exists by the time this runs.
        public void Dispose() => ui.Post(_ => bar?.Dismiss(), null);
    }
}
