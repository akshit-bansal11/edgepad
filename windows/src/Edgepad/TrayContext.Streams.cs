using Edgepad.DesktopApp;
using Edgepad.Protocol;
using Edgepad.Streaming;

namespace Edgepad;

/// <summary>The phone's screen and camera as the desktop app asks for them and takes them.</summary>
internal sealed partial class TrayContext
{
    private DesktopFacing cameraFacing = DesktopFacing.Back;

    private DesktopOutcome SetPhoneMedia(int stream, bool on, bool front)
    {
        if (!on)
        {
            host.StopPhoneStream(stream);
            return default;
        }

        return new(host.StartPhoneStream(stream, front));
    }

    private DesktopMediaStatus PhoneMediaStatus(int stream) => host.PhoneStream(stream) switch
    {
        StreamState.Asking => DesktopMediaStatus.Asking,
        StreamState.Starting => DesktopMediaStatus.Starting,
        StreamState.Live => DesktopMediaStatus.Live,
        StreamState.Denied => DesktopMediaStatus.Denied,
        StreamState.Locked => DesktopMediaStatus.Locked,
        StreamState.Error => DesktopMediaStatus.Error,
        _ => DesktopMediaStatus.Off,
    };

    /// <summary>A closed screen page stops the screen. The camera flows on: it is the webcam, page or no page.</summary>
    private void CloseVideo(int stream)
    {
        if (stream == 2)
        {
            host.StopPhoneStream(stream);
        }
    }

    // Called on a media socket's thread.
    private sealed class VideoOut(TrayContext tray) : IPhoneVideoOut
    {
        public void State(int stream, DesktopVideoState state, int width, int height) => tray.PostToUi(() =>
        {
            tray.app.Send(new VideoMessage(stream, state, width, height, 0));
            tray.Publish();
        });

        public bool Unit(int stream, bool key, byte[] frame) => tray.app.SendVideo(stream, key, frame);
    }
}
