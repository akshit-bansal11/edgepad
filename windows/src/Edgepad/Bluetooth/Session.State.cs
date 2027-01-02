using System.Globalization;
using Edgepad.Annotation;
using Edgepad.Blob;
using Edgepad.Capture;
using Edgepad.Controls;
using Edgepad.Dashboard;
using Edgepad.Dispatch;
using Edgepad.Foreground;
using Edgepad.Macros;
using Edgepad.Net;
using Edgepad.Notify;
using Edgepad.Power;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Ui;
using Edgepad.Wake;
using Microsoft.Win32;

namespace Edgepad.Bluetooth;

internal sealed partial class Session
{
    private void ReportState()
    {
        // The same id the link's INFO reply gives, so a phone sees one laptop over Bluetooth and Wi-Fi.
        Send(new Text((byte)TextKind.Device, identity.DeviceText(DeviceOs.Windows)));
        SendState(ControlId.Volume, speakers.Read());
        SendState(ControlId.MicLevel, microphone.Read());
        if (brightness.Read() is { } level)
        {
            SendBrightness(level);
        }

        ReportRefreshRates();
        ReportPad();

        // Captures go to the phone once it asks (SET CAPTURE_TARGET); until then, and after the session, they stay here.
        var build = Environment.OSVersion.Version.Build;
        var capture = new CaptureToPhone(new WindowsCaptureFolders(clipboard.Read, build), Send, () => dispatcher.LastInputMs)
        {
            ScreenAllowed = () => ScreenSwitch.In(pin.Folder).Enabled,
            Asked = asked =>
            {
                if (WindowsPlatform.ShotCannotBeSent(asked, build, shareClipboard()))
                {
                    ShotNeedsClipboard?.Invoke();
                }
            },
        };
        dispatcher.Capture = capture;
        Keep(capture);

        // The phone starts and stops this as its macro grid opens and closes. Set before FEATURES names it.
        var open = macros.CreateWatcher(frame => Guarded(() => Send(frame)));
        if (open is not null)
        {
            Keep(open);
            dispatcher.MacroWatch = on => WatchMacros(open, on);
        }

        // Which app is in front, only once the phone sets CONTROL 11; until then no hook exists. The app is never logged.
        // TEXT 40, the kind of app in front, rides on the same watch: the token in front, and what the media session says plays.
        var kind = new ForegroundKind("windows", SameWindows, text => Guarded(() => Send(new Text((byte)TextKind.ForegroundKind, text))));
        appKind = kind;
        var front = new ForegroundReporter(foreground, text => Guarded(() => Send(new Text((byte)TextKind.ForegroundApp, text))), kind: kind);
        Keep(front);
        dispatcher.ForegroundWatch = front.Watch;

        // The clipboard stays here until the phone asks (SET CLIPBOARD), and the owner's switch is read at every step, so
        // turning it off holds even for a phone that was told it was on. It only reaches FEATURES at the next connection.
        // One sender for the session, as on Linux: it sends one blob at a time, and the phone holds one transfer, so a
        // second sender's BLOB_BEGIN (the app list's beside the clipboard's) would abort the first.
        var blobs = new BlobSender(Send, link.Kind, () => dispatcher.LastInputMs, ended.Token);
        blobSender = blobs;
        var sharing = new ClipboardSync(clipboard, blobs, shareClipboard, ended.Token)
        {
            ImagesAllowed = () => ScreenSwitch.In(pin.Folder).Enabled,
            Held = () => Edgepad.Injection.PromptGate.Shared.Held,
        };
        dispatcher.Clipboard = sharing;
        clipboardSync = sharing;
        Keep(clipboard.Watch(sharing.LocalChanged));

        // The Start menu apps the phone may pick from. A pick is a token into the list built here, and the owner is told
        // when one lands, since it is the one macro that appears without anyone typing it on the laptop.
        dispatcher.Apps = new AppPicker(new StartMenuCatalog(), macros, blobs, ended.Token);
        dispatcher.OpenApps = () =>
        {
            // One TEXT per chunk of whole lines: a TEXT is cut at 255 bytes.
            foreach (var chunk in OpenApps.Chunks(WindowsOpenApps.Body(macros.Macros)))
            {
                Guarded(() => Send(new Text((byte)TextKind.OpenApps, chunk)));
            }

            return true;
        };
        dispatcher.AppAddReply = status =>
        {
            Send(new Text((byte)TextKind.AppAddStatus, status));
            if (status == AppAddStatus.Added && macros.Macros is [.., var added])
            {
                onMacroAdded(added.Name);
            }
        };

        // Files, both ways, one at a time each. A part is kept when the session ends, for the next BEGIN of the same file.
        var incoming = new TransferReceiver(
            WindowsTransfers.Destination(), WindowsTransfers.PartialFolder(), status => Guarded(() => SendTransfer(status)), onFileArrived, savingStarted: onFileSaving, beforeSave: WindowsTransfers.MarkFromWeb, progress: onFileProgress, failed: onFileFailed, pausedChanged: held => onTransferPaused?.Invoke(false, held), bigFiles: () => dispatcher.BigFilesOn, bluetooth: link.Kind == LinkKind.Bluetooth, folders: () => dispatcher.FoldersOn, folderAnnounced: onFolder, peer: address, unconfirmed: UnconfirmedSaves.Shared, tellStop: id => Guarded(() => SendStop(id)));
        Keep(incoming);
        dispatcher.Transfers = incoming;
        receiver = incoming;
        var outgoing = new TransferSender(
            SendTransfer, link.Kind, () => dispatcher.LastInputMs, ended.Token, pausedChanged: held => onTransferPaused?.Invoke(true, held), onBulkSocket: OnBulkSocket, bigFiles: () => dispatcher.BigFilesOn, sendBulk: SendTransferBytes, tellsStop: () => PhoneTakesStop);
        dispatcher.Sending = outgoing;
        sender = outgoing;
        dispatcher.StopKnown = () => Guarded(() => Send(new Text((byte)TextKind.XferStop, "")));

        // Only what this build can do: the phone hides a feature that is not named, so naming one that is
        // not there would be a button that quietly does nothing.
        // Sleep, hibernate, restart and shut down (ACTIONs 7 to 11), named only for what this laptop can do. The countdown
        // window is one for the app, so a phone that reconnects mid-countdown is told it below.
        var power = new WindowsPower();
        Action<string> sendPower = text => Guarded(() => Send(new Text((byte)TextKind.PowerState, text)));
        WindowsPower.Listen(sendPower);
        Keep(new Subscription(() => WindowsPower.Unlisten(sendPower)));
        var powerControl = new PowerControl(power, WindowsPower.Report);
        dispatcher.Power = powerControl;

        List<string> features = [Feature.Annotate, Feature.Capture, Feature.Apps, Feature.Foreground, Feature.AppKind, Feature.OpenApps, PowerControl.Features(power.Caps), Feature.NavKeys, Feature.Seek, Feature.MacroFolders];
        if (open is not null)
        {
            features.Add(Feature.Running);
        }

        // Eraser and laser pen, and the media card's player switch.
        features.AddRange([Feature.Annotate2, Feature.MediaSwitch, Feature.BigFiles, Feature.Folders]);

        // The phone's screen and camera in the app here: media sockets too.
        if (OnNetwork && Ui is not null)
        {
            features.Add(Feature.PhoneScreen);
            features.Add(Feature.Camera);
        }

        // Up to 1000 macros, paged by TEXT 53 to 56 when the phone names it too; else the first-15 grid.
        features.Add(Feature.MacroList);
        dispatcher.OffersMacroList = true;

        // The tray's "Pair a phone" shows a QR code a phone can pair by.
        features.Add(Feature.QrPair);

        // Wake-on-LAN, only while the tray's wake switch is on; a switch moved while linked reaches the phone next time.
        var wake = wakeOn?.Invoke() == true;
        if (wake)
        {
            features.Add(Feature.Wake);
        }

        // Auto-lock: the phone switches it with CONTROL 15 (the host listens) and sends GOODBYE before it closes on purpose.
        features.Add(Feature.AutoLock);
        dispatcher.Goodbye = () => saidGoodbye = true;
        dispatcher.MediaSwitch = delta => _ = media.SwitchAsync(delta);
        // A click of this phone's may leave a text box focused; only this phone hears of it, and only "yes".
        textBoxes = new TextBoxWatch(Injection.FocusedTextBox.Editable, () => Guarded(() => Send(new Text((byte)TextKind.TextBox, ""))));
        dispatcher.Clicked = textBoxes.Clicked;
        features.Add(Feature.TextBox);
        dispatcher.ScreenPeek = StartScreenPeek;
        dispatcher.Annotating = () => annotator.Annotating;

        // Notifications, both ways, each behind its own tray switch, named only while it is on: a switch moved while linked
        // sends FEATURES again, and is read again for every notification. Nothing from a notification is logged.
        if (notify is not null)
        {
            dispatcher.ShowPhoneNotification = shown =>
            {
                if (notify.ShowPhone())
                {
                    // The card is tied to this session: its reply goes only here, never once it ended, and its end
                    // takes the card down. The reply leaves the UI thread first: a slow link must not hold the card up.
                    notify.Show(
                        shown,
                        text =>
                        {
                            if (!ended.IsCancellationRequested)
                            {
                                Task.Run(() => Guarded(() => Send(new Text((byte)TextKind.NotifyReply, FrameCodec.Truncate(shown.Reply(text))))));
                            }
                        },
                        ended.Token);
                }
            };

            // Idle until the phone's SET NOTIFY, and reads nothing while the switch is off.
            if (WindowsNotificationMonitor.Offered)
            {
                var monitor = new WindowsNotificationMonitor((label, data) => blobs.Send(BlobKind.Notification, label, data, () => ended.IsCancellationRequested), notify.Forward);
                Keep(monitor);
                notifications = monitor;
            }
        }

        // The dashboard (stats, Claude Code, Codex, Gemini, OpenCode) only while the owner has turned one of them on in the
        // Integrations window: with every switch off nothing is made here and the phone hears what it always heard. A switch
        // changed while connected reaches FEATURES at the next connection, as the clipboard's does.
        var dash = integrations?.Attach(frame => Guarded(() => Send(frame)), blobs);
        unavailable = [];
        if (dash is not null)
        {
            Keep(dash);
            // Through the link, not its current host or broker: an agent switched on or off while linked moves it to new ones.
            dispatcher.DashWatch = dash.OnWatch;
            dispatcher.SpeedTest = dash.OnSpeedTest;
            dispatcher.PermAnswer = dash.Answer;
            dispatcher.Developer = on => integrations?.SetDeveloper(on);

        }

        unavailable = [.. dash?.Host.Unavailable() ?? [], .. SwitchedOff()];

        // The switches of this laptop that are off, for what the phone would otherwise show as missing.
        List<string> SwitchedOff() => LaptopSwitches.Off(
            shareClipboard(),
            WindowsNotificationMonitor.Offered ? notify?.Forward() : null,
            notify?.ShowPhone(),
            HasLaptopCamera ? Lens.Enabled : null,
            OffersScreen ? ScreenSwitch.In(pin.Folder).Enabled : null,
            NamesSecondScreen ? ScreenSwitch.In(pin.Folder).Enabled : null,
            ScreenSwitch.In(pin.Folder).Enabled);

        void SendFeatures()
        {
            List<string> named = [.. features];

            // This screen on the phone: a media socket, so a network link only, and only while the tray allows it.
            if (OffersScreen && ScreenSwitch.In(pin.Folder).Enabled)
            {
                named.Add(Feature.Screen);
            }

            // The screen picture behind Annotate, and the phone as a second screen (only with its driver; named over
            // Bluetooth too, where the stream is refused; never in remote access): the same switch allows both.
            if (ScreenSwitch.In(pin.Folder).Enabled)
            {
                named.Add(Feature.ScreenPeek);
                if (NamesSecondScreen)
                {
                    named.Add(Feature.Display);
                }
            }

            if (shareClipboard())
            {
                named.Add(Feature.Clipboard);
            }

            if (notify?.ShowPhone() == true)
            {
                named.Add(Feature.PhoneNotify);
            }

            if (notify?.Forward() == true)
            {
                named.Add(Feature.Notify);
            }

            if (OffersLaptopCamera)
            {
                named.Add(Feature.LaptopCamera);
            }

            if (dash is not null)
            {
                named.AddRange(dash.Host.Features());
            }

            // Held together, so two threads naming features cannot cross their pairs.
            lock (frames.SendGate)
            {
                foreach (var part in FeatureList.Frames(string.Join('/', named)))
                {
                    Send(part);
                }
            }
        }

        SendFeatures();

        // After FEATURES: where this phone can reach the laptop from away.
        AnnounceRelay();
        AnnounceRemoteJoin();

        // From here a notification switch moved in the tray, or an agent that starts working with Edgepad (first hook
        // heard, Codex trusted), is named at once.
        // TEXT 24 goes with it, empty too: a switch turned on here must clear the phone's "off".
        resendFeatures = () => Guarded(() =>
        {
            SendFeatures();
            unavailable = [.. dash?.Host.Unavailable() ?? [], .. SwitchedOff()];
            Send(new Text((byte)TextKind.Unavailable, string.Join('/', unavailable)));
        });
        if (OnNetwork && Ui is not null)
        {
            var lens = Lens;
            var moved = resendFeatures;
            lens.Switched += moved;
            Keep(new Subscription(() => lens.Switched -= moved));
        }

        if (dash is not null)
        {
            dash.FeaturesChanged = resendFeatures;
        }

        // TEXT 51: this admitted phone's network link only, never Bluetooth, and never logged.
        if (LocalMac.Announce(link, wake) is { } mac)
        {
            Send(mac);
        }

        if (unavailable.Count > 0)
        {
            Send(new Text((byte)TextKind.Unavailable, string.Join('/', unavailable)));
        }

        var countdown = powerControl.CurrentState();
        if (countdown.Length > 0)
        {
            Send(new Text((byte)TextKind.PowerState, countdown));
        }

        dash?.Host.Start();
        ReportScreen();

        Watch(speakers, ControlId.Volume);
        Watch(microphone, ControlId.MicLevel);
        Keep(media.Watch(state => Guarded(() => SendMedia(state))));

        // The macro names label buttons the phone only ever names by index, and the list changes while the
        // phone is connected: the owner adds one in the tray editor and expects the button, not a reason to
        // restart the app. Watching rather than asking once also covers the empty list, which is what tells
        // the phone to say "add some on the laptop" instead of drawing a grid that looks broken.
        // TEXT 45 (folders) and TEXT 44 (kind and folder per named macro) go just before the names they describe, so a phone
        // that knows folders has them when the grid redraws. An older phone ignores both.
        // A phone that pages the list (FEATURE macrolist) is not sent the old grid's TEXT 44; it asks by TEXT 53 and 56.
        Keep(macros.WatchList(list => Guarded(() =>
        {
            lock (frames.SendGate)
            {
                Send(new Text((byte)TextKind.MacroFolders, MacroWire.Folders(list.Folders)));
                Send(new Text((byte)TextKind.MacroPreview, MacroWire.Preview(list.Macros, list.Folders)));
                if (!dispatcher.MacroListOn)
                {
                    Send(new Text((byte)TextKind.MacroInfo, MacroWire.Info(list.Macros, list.Folders, list.Count)));
                }

                Send(new Text((byte)TextKind.Macros, list.Names));
            }
        })));
        dispatcher.MacroListAsk = (start, folder, query) =>
            Send(new Text((byte)TextKind.MacroPage, MacroWire.Page(macros.Macros, macros.Folders, start, folder, query)));
        dispatcher.MacroIconsAsk = (side, indexes) => StartIcons(MacroIconChunks.Snap(side, MacroIcons.MaxSize), indexes);
        Send(new Text((byte)TextKind.MacroCap, IMacroRunner.MaxMacros.ToString(CultureInfo.InvariantCulture)));

        // Whether a capture is recording: idle first, then every toggle. A feature Windows cannot do is left out of FEATURES;
        // TEXT 24 is sent above only for a dashboard switch that is on but cannot work.
        dispatcher.CaptureStateReply = state => Guarded(() => Send(new Text((byte)TextKind.CaptureState, state)));
        Send(new Text((byte)TextKind.CaptureState, CaptureStateToken.Idle));

        // Brightness changed on the laptop itself (keys, Windows' slider) reaches the phone as it does for audio.
        Keep(brightness.Watch(level => Guarded(() => SendBrightness(level))));
        ReportPower();
    }

    /// <summary>
    /// Holds a watch until the session ends. One that arrives after the end, because another thread disposed
    /// the session while this one was still setting it up, is released at once: nothing else ever would, and it
    /// would go on writing reports to a closed socket for the life of the app.
    /// </summary>
    private void Keep(IDisposable? watch)
    {
        if (watch is null)
        {
            return;
        }

        lock (watchGate)
        {
            if (!disposed)
            {
                watches.Add(watch);
                return;
            }
        }

        watch.Dispose();
    }

    /// <summary>
    /// Under the watch gate, because the read loop can land here after Dispose has been through the list: a start
    /// then would leave the timer running against a closed socket for the life of the app.
    /// </summary>
    private void WatchMacros(MacroOpenWatcher watcher, bool on)
    {
        lock (watchGate)
        {
            if (disposed)
            {
                return;
            }

            if (on)
            {
                watcher.Start();
            }
            else
            {
                watcher.Stop();
            }
        }
    }

    /// <summary>
    /// The rates this display offers and which one is in force. The list goes first because the level is an
    /// index into it, though the phone corrects itself either way if they arrive the other way round.
    /// A display that offers nothing sends an empty list, and the phone's dial then has no travel.
    /// </summary>
    private void ReportRefreshRates()
    {
        display.Refresh();
        Send(new Text((byte)TextKind.RefreshRates, string.Join('/', display.Rates)));
        if (display.Current >= 0)
        {
            Send(new StateReport((byte)ControlId.RefreshRate, (byte)display.Current, 0));
        }
    }

    /// <summary>
    /// The primary display's size, which the phone shapes its drawing surface to, now and whenever it changes
    /// (a resolution switch, a docked monitor taking over as primary), and where SIGN_SAVE's answer goes.
    /// </summary>
    private void ReportScreen()
    {
        // From this thread when there is no ink, like the pad's answer; otherwise from the export's own thread,
        // where the annotator guards it, because a dead socket is the read loop's to notice.
        annotator.SignStatusReply = status => Send(new Text((byte)TextKind.SignStatus, status));
        SendScreenSize();
        annotator.ScreenChanged = SendScreenSize;

        // SystemEvents may raise this on the UI thread. The write is moved off it, because a write to a phone that
        // has stopped reading blocks, and the tray must not freeze with it.
        // The refresh rates are read again too: a resolution change makes the list read at connect stale, and the
        // dial's next switch would replay a mode at the old resolution, switching the desktop back.
        EventHandler changed = (_, _) =>
        {
            annotator.Refresh();
            _ = Task.Run(() =>
            {
                Guarded(SendScreenSize);
                Guarded(ReportRefreshRates);
            });
        };
        SystemEvents.DisplaySettingsChanged += changed;
        Keep(new Subscription(() => SystemEvents.DisplaySettingsChanged -= changed));
    }

    /// <summary>
    /// The battery list and the audio output, now and on change. Batteries are polled every minute and at once on a
    /// power event (plugged in, unplugged, resumed); the output at once when the default device changes or a device
    /// comes or goes, and every 30 s as the fallback. The reporter and the device watch are kept before their source,
    /// so they stop before the source is released.
    /// </summary>
    private void ReportPower()
    {
        var source = new PowerSource();
        var reporter = new PowerReporter(
            source.ReadBatteries, source.ReadOutput, text => Send(text), TimeSpan.FromSeconds(60), TimeSpan.FromSeconds(30));
        Keep(reporter);
        source.DevicesChanged = () => Guarded(reporter.Poke);
        Keep(source.WatchOutput(() => Guarded(reporter.Poke)));
        Keep(source);

        // Raised on the UI thread, like DisplaySettingsChanged, and moved off it for the same reason.
        PowerModeChangedEventHandler changed = (_, _) => _ = Task.Run(() => Guarded(reporter.Poke));
        SystemEvents.PowerModeChanged += changed;
        Keep(new Subscription(() => SystemEvents.PowerModeChanged -= changed));
        reporter.Start();
    }

    /// <summary>
    /// SCREEN_PEEK: one picture of the screen the annotation layer covers, with its ink in it (the phone draws over it), sent as BLOB 8 from a pool thread.
    /// False (dropped and counted) while the last one is still on its way.
    /// </summary>
    private bool StartScreenPeek()
    {
        if (!ScreenSwitch.In(pin.Folder).Enabled || blobSender is not { } blobs || Interlocked.CompareExchange(ref screenPeekBusy, 1, 0) != 0)
        {
            return false;
        }

        var screen = annotator.Bounds();
        _ = Task.Run(() =>
        {
            try
            {
                blobs.Send(
                    BlobKind.ScreenPeek, "", ScreenPeek.Capture(screen),
                    () => ended.IsCancellationRequested || !ScreenSwitch.In(pin.Folder).Enabled);
            }
            catch (Exception e)
            {
                // Top-level boundary of a fire-and-forget: a failed picture must not touch the session.
                Log.Write($"Screen peek failed: {e.Message}");
            }
            finally
            {
                Volatile.Write(ref screenPeekBusy, 0);
            }
        });
        return true;
    }

    private void SendScreenSize()
    {
        var screen = annotator.Bounds();
        Send(new Text((byte)TextKind.ScreenSize, string.Create(CultureInfo.InvariantCulture, $"{screen.Width}/{screen.Height}")));
    }

    /// <summary>
    /// Whether this laptop can offer a virtual controller, and where the answers to PAD_ATTACH and
    /// PAD_DETACH go from here on. Both land on the read loop's thread, so they are written like a PONG and
    /// not like a watcher's report: a dead socket here should end the session, not be swallowed as a lost
    /// update. The opening one is sent before the phone can ask, so it can hide the pad rather than offer a
    /// button that quietly does nothing.
    /// </summary>
    private void ReportPad()
    {
        dispatcher.PadStatusReply = status => Send(new Text((byte)TextKind.PadStatus, status));
        Send(new Text((byte)TextKind.PadStatus, pad.Probe()));
    }
}
