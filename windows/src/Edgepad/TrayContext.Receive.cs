using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
using Edgepad.Blob;
using Edgepad.Bluetooth;
using Edgepad.Controls;
using Edgepad.Dashboard;
using Edgepad.Dispatch;
using Edgepad.Gamepad;
using Edgepad.Injection;
using Edgepad.Macros;
using Edgepad.Net;
using Edgepad.Network;
using Edgepad.Startup;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Ui;
using Edgepad.Updates;
using Microsoft.Win32;
using NAudio.CoreAudioApi;

namespace Edgepad;

internal sealed partial class TrayContext
{
    private void PickAndSendFile()
    {
        using var dialog = new OpenFileDialog { CheckFileExists = true, Multiselect = true };
        if (dialog.ShowDialog() == DialogResult.OK)
        {
            var (valid, skipped) = SendPipe.ValidateAll(dialog.FileNames);
            SendFiles(valid, skipped);
        }
    }

    /// <summary>Queues files for the phone; a second call while one batch runs adds to it. UI thread.</summary>
    private void SendFiles(IReadOnlyList<string> paths, int skipped)
    {
        if (paths.Count == 0)
        {
            return;
        }

        // No phone: the queue would end at once with every file unsent; a notice is kinder than a toast flash.
        if (host.CurrentAddress is null && !queue.IsRunning)
        {
            overlay.ShowNotice(Strings.Xfer_NoPhone, dropped: true);
            Log.Write("Send to phone: no phone connected");
            return;
        }

        queue.Enqueue(paths, skipped);
    }

    // Receiving. The protocol has no file count, so the batch is a running count that closes 2 s after its last file.
    // While a send runs its events are not shown (one view at a time); an arrival is then told by a balloon.
    // A finished send that still has failures keeps the toast, and its Try again, until it is closed or a new send starts.
    private bool ReceiveHidden() =>
        queue.IsRunning || feed.View is { Phase: TransferPhase.Finished, Sending: true, Failed.Count: > 0 };

    // Session thread. Latest wins while the last update for this file is still waiting for the UI thread.
    private void PostReceiveProgress(string name, ulong held, ulong size)
    {
        ReceiveTick tick;
        lock (receiveGate)
        {
            if (openTick is { } waiting && waiting.Name == name)
            {
                waiting.Held = held;
                waiting.Size = size;
                return;
            }

            tick = openTick = new ReceiveTick(name) { Held = held, Size = size };
        }

        PostToUi(() => ShowReceiveTick(tick));
    }

    // Session thread. Closes the waiting update, so progress that comes after this end is posted after it, never before.
    private void PostReceiveEnd(Action end)
    {
        lock (receiveGate)
        {
            openTick = null;
        }

        PostToUi(end);
    }

    // A session ending at shutdown reports its open file after the WinForms context may be gone: nothing is left to show it.
    private void PostToUi(Action work)
    {
        try
        {
            ui.Post(_ => work(), null);
        }
        catch (Exception e) when (e is InvalidOperationException or ObjectDisposedException)
        {
            Log.Write($"Transfer update dropped at shutdown: {e.GetType().Name}");
        }
    }

    private void ShowReceiveTick(ReceiveTick tick)
    {
        ulong held;
        ulong size;
        lock (receiveGate)
        {
            if (ReferenceEquals(openTick, tick))
            {
                openTick = null;
            }

            held = tick.Held;
            size = tick.Size;
        }

        OnReceiveProgress(tick.Name, held, size);
    }

    // `incoming` is the name the phone sends under, and a new one there is a new file. An arrival's name can differ (a
    // numbered copy), so it only starts a file when none is open.
    private void OpenReceiveBatch(string name, ulong size, bool incoming)
    {
        if (!receiving)
        {
            receiving = true;
            feed.BeginBatch(sending: false, 0);
        }

        if (receivingName is null || (incoming && receivingName != name))
        {
            receivingName = name;
            feed.StartFile(name, size);
        }

        RestartReceiveEnd();
    }

    private void RestartReceiveEnd()
    {
        receiveEnd.Stop();
        receiveEnd.Interval = receivingName is null
            ? ReceiveLingerMs
            : (int)TransferLimits.IdleDrop.TotalMilliseconds + ReceiveLingerMs;
        receiveEnd.Start();
    }

    private void OnReceiveProgress(string name, ulong held, ulong size)
    {
        if (ReceiveHidden())
        {
            return;
        }

        OpenReceiveBatch(name, size, incoming: true);
        feed.Bytes(held);
    }

    private void OnReceived(string path)
    {
        var name = Path.GetFileName(path);
        if (ReceiveHidden() || toast.Stopped)
        {
            Balloon(Strings.Balloon_FileReceived.Fill(FileNames.Middle(name, 32)), ToolTipIcon.Info);
            if (ReceiveHidden())
            {
                return;
            }
        }

        OpenReceiveBatch(name, 0, incoming: false);
        feed.FileDone(receivingName ?? name, null);
        receivingName = null;
        RestartReceiveEnd();
    }

    private void OnReceiveFailed(string name, XferCode code)
    {
        Log.Write($"Receive from phone: {code}");
        if (ReceiveHidden())
        {
            return;
        }

        OpenReceiveBatch(name, 0, incoming: false);
        feed.FileDone(receivingName ?? name, TransferOutcome.Of(code) ?? TransferFailure.LinkLost);
        receivingName = null;
        RestartReceiveEnd();
    }

    private void EndReceiveBatch()
    {
        receiveEnd.Stop();
        if (!receiving)
        {
            return;
        }

        // A held receive is not idle: the receiver keeps its part for up to ten minutes, so the batch waits for the hold.
        if (feed.View.Paused && !ReceiveHidden())
        {
            RestartReceiveEnd();
            return;
        }

        receiving = false;

        // A file still open went quiet past the receiver's idle drop with no word from it: it did not arrive.
        if (receivingName is { } stalled && !ReceiveHidden())
        {
            feed.FileDone(stalled, TransferFailure.TimedOut);
        }

        receivingName = null;
        if (!queue.IsRunning)
        {
            feed.EndBatch();
        }
    }
}
