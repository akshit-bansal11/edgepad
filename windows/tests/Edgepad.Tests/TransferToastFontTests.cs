using System.Reflection;
using Edgepad.Transfer;
using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The card's links are drawn in a font Theme.Font caches and shares: it must outlive every card.</summary>
public sealed class TransferToastFontTests
{
    [Fact]
    public void ACardWithALinkCanBeShownAgain()
    {
        Exception? failure = null;
        var thread = new Thread(() =>
        {
            try
            {
                using var toast = new TransferToast { Target = () => new OpenTarget(Path.GetTempPath(), false), PhoneName = () => "Pixel" };
                var type = typeof(TransferToast).GetNestedType("ToastWindow", BindingFlags.NonPublic)!;
                using var window = (Form)Activator.CreateInstance(type, toast)!;
                var present = type.GetMethod("Present")!;
                var running = new TransferView(TransferPhase.Running, true, 1, 1, "a.pdf", 37, 100, 4096, 0, [], 0, false);
                var finished = new TransferView(TransferPhase.Finished, false, 1, 1, "a.pdf", 0, 0, 0, 1, [], 0, false);
                foreach (var view in new[] { running, finished, finished })
                {
                    present.Invoke(window, [view]);
                    Application.DoEvents();
                    using var bitmap = new Bitmap(window.Width, window.Height);
                    window.DrawToBitmap(bitmap, new Rectangle(Point.Empty, window.Size));
                }

                Assert.True(Theme.Font(Theme.Scale(12, window.DeviceDpi), Weight.Bold).Height > 0);
            }
            catch (Exception e)
            {
                failure = e;
            }
        });
        thread.SetApartmentState(ApartmentState.STA);
        thread.Start();
        Assert.True(thread.Join(TimeSpan.FromSeconds(20)));
        Assert.Null(failure);
    }
}
