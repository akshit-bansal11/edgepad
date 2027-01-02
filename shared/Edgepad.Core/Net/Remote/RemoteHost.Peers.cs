using System.Security.Cryptography;
using System.Text;
using Edgepad.Trust;

namespace Edgepad.Net;

internal sealed partial class RemoteHost
{
    private async Task HandleMsgAsync(RemoteSignal signal, SignalMsg msg, CancellationToken cancellationToken)
    {
        string accountId;
        string ownDev;
        RemotePhone? phone;
        bool isRefused;

        lock (gate)
        {
            if (activeRecord is not { } record)
            {
                return;
            }

            accountId = record.AccountId;
            ownDev = record.Dev;
            phone = record.Phones.FirstOrDefault(p => p.Dev == msg.From);
            if (phone is null)
            {
                return;
            }

            isRefused = refused.Contains(phone.Link);
        }

        if (!paired.TryGet(phone.Link, out var pairingKey, out _))
        {
            return;
        }

        try
        {
            var incomingRoute = new SignalRoute(accountId, msg.From, ownDev, msg.Sid);
            if (!RemoteCrypto.TryOpen(pairingKey, SignalDirection.PhoneToLaptop, incomingRoute, msg.Body, out var plain))
            {
                return;
            }

            if (!TryParseSealed(plain, out var helloNp, out var offerNp, out var offerNl, out var offerSdp))
            {
                return;
            }

            var now = clock();
            if (helloNp is not null)
            {
                await HandleHelloAsync(signal, accountId, ownDev, phone, msg, helloNp, isRefused, pairingKey, now, cancellationToken).ConfigureAwait(false);
                return;
            }

            if (offerNp is null || offerNl is null || offerSdp is null)
            {
                return;
            }

            if (isRefused || refusing() || !offerGate.Accept(phone.Dev, offerNp, offerNl, now))
            {
                return;
            }

            lock (gate)
            {
                if (disposed
                    || !IsPhoneActiveLocked(accountId, ownDev, phone.Dev, phone.Pk, phone.Link)
                    || !TryReserveAnswerSlotLocked(phone.Link))
                {
                    return;
                }
            }

            var offerPairingToken = RelayKeys.Token(pairingKey);
            var capturedPhone = phone;
            _ = Task.Run(
                () => AnswerAsync(signal, accountId, ownDev, capturedPhone, msg.Sid, offerNp, offerNl, offerSdp, offerPairingToken, cancellationToken),
                CancellationToken.None);
        }
        finally
        {
            CryptographicOperations.ZeroMemory(pairingKey);
        }
    }

    private async Task HandleHelloAsync(
        RemoteSignal signal,
        string accountId,
        string ownDev,
        RemotePhone phone,
        SignalMsg msg,
        string helloNp,
        bool isRefused,
        byte[] pairingKey,
        long now,
        CancellationToken cancellationToken)
    {
        var busy = refusing();
        var atCapacity = false;
        if (!busy && !isRefused)
        {
            lock (gate)
            {
                atCapacity = IsAtAnswerCapacityLocked(phone.Link);
            }
        }

        if (busy || isRefused || atCapacity)
        {
            lock (gate)
            {
                if (lastNoMs.TryGetValue(phone.Dev, out var last) && now - last < QuietNoMs)
                {
                    return;
                }

                lastNoMs[phone.Dev] = now;
            }

            var noJson = EncodeNo(helloNp, busy || atCapacity ? "busy" : "off");
            var outgoingRoute = new SignalRoute(accountId, ownDev, msg.From, msg.Sid);
            var body = RemoteCrypto.Seal(pairingKey, SignalDirection.LaptopToPhone, outgoingRoute, noJson);
            await signal.SendMsgAsync(msg.From, msg.Sid, body, cancellationToken).ConfigureAwait(false);
            return;
        }

        var nl = offerGate.Ready(phone.Dev, helloNp, now);
        if (nl is null)
        {
            return;
        }

        var readyJson = EncodeReady(helloNp, nl);
        var readyRoute = new SignalRoute(accountId, ownDev, msg.From, msg.Sid);
        var readyBody = RemoteCrypto.Seal(pairingKey, SignalDirection.LaptopToPhone, readyRoute, readyJson);
        await signal.SendMsgAsync(msg.From, msg.Sid, readyBody, cancellationToken).ConfigureAwait(false);
    }

    private async Task AnswerAsync(
        RemoteSignal signal,
        string accountId,
        string ownDev,
        RemotePhone phone,
        string sid,
        string np,
        string nl,
        string offerSdp,
        string offerPairingToken,
        CancellationToken cancellationToken)
    {
        IRemotePeer? peer = null;
        var ownedBySession = false;
        var slotHeld = true;

        try
        {
            if (cancellationToken.IsCancellationRequested || refusing() || IsRefused(phone.Link))
            {
                return;
            }

            peer = makePeer(stunUrl);
            var answerSdp = peer.Answer(offerSdp, IceTimeout);
            if (Encoding.UTF8.GetByteCount(answerSdp) is 0 or > RtcPeer.MaxSdp)
            {
                return;
            }

            lock (gate)
            {
                if (cancellationToken.IsCancellationRequested
                    || refusing()
                    || !IsPhoneActiveLocked(accountId, ownDev, phone.Dev, phone.Pk, phone.Link))
                {
                    return;
                }
            }

            if (!paired.TryGet(phone.Link, out var pairingKey, out _))
            {
                return;
            }

            string answerBody;
            string answerPairingToken;
            try
            {
                answerPairingToken = RelayKeys.Token(pairingKey);
                if (!TokensEqual(offerPairingToken, answerPairingToken))
                {
                    return;
                }

                var answerJson = EncodeAnswer(np, nl, answerSdp);
                var outgoingRoute = new SignalRoute(accountId, ownDev, phone.Dev, sid);
                answerBody = RemoteCrypto.Seal(pairingKey, SignalDirection.LaptopToPhone, outgoingRoute, answerJson);
            }
            finally
            {
                CryptographicOperations.ZeroMemory(pairingKey);
            }

            await signal.SendMsgAsync(phone.Dev, sid, answerBody, cancellationToken).ConfigureAwait(false);

            PeerSession session;
            lock (gate)
            {
                if (cancellationToken.IsCancellationRequested
                    || refusing()
                    || !IsPhoneActiveLocked(accountId, ownDev, phone.Dev, phone.Pk, phone.Link)
                    || !TryGetPairingToken(phone.Link, out var currentToken)
                    || !TokensEqual(answerPairingToken, currentToken))
                {
                    return;
                }

                if (!phones.TryGetValue(phone.Link, out var entry))
                {
                    entry = new PhoneState(phone.Link);
                    phones[phone.Link] = entry;
                }

                if (entry.Sessions.Count >= MaxPeersPerPhone)
                {
                    return;
                }

                session = new PeerSession(accountId, ownDev, phone.Dev, phone.Pk, phone.Link, answerPairingToken, peer, entry, cancellationToken);
                entry.Sessions.Add(session);
                ReleaseAnswerSlotLocked(phone.Link);
                slotHeld = false;
                ownedBySession = true;
            }

            AcceptChannels(session);
        }
        catch (OperationCanceledException)
        {
            // Ending cleanly.
        }
        catch (Exception e)
        {
            log($"Remote access: could not answer offer ({e.GetType().Name})");
        }
        finally
        {
            if (slotHeld)
            {
                lock (gate)
                {
                    ReleaseAnswerSlotLocked(phone.Link);
                }
            }

            if (!ownedBySession)
            {
                peer?.Dispose();
            }
        }
    }

    private void AcceptChannels(PeerSession session)
    {
        var startedAt = clock();
        var gotMain = false;

        try
        {
            while (!session.Stopped && !session.Peer.Failed)
            {
                if (!gotMain && clock() - startedAt > (long)FirstChannelTimeout.TotalMilliseconds)
                {
                    break;
                }

                var channel = session.Peer.AcceptRemoteChannel(ChannelAcceptPoll);
                if (channel is null)
                {
                    continue;
                }

                var slotTaken = false;
                lock (gate)
                {
                    if (!session.Stopped && session.OpenChannels < MaxChannelsPerPeer)
                    {
                        session.OpenChannels++;
                        slotTaken = true;
                    }
                }

                if (!slotTaken)
                {
                    channel.Dispose();
                    continue;
                }

                string label;
                try
                {
                    label = channel.Label;
                }
                catch (IOException)
                {
                    ReleaseChannelSlot(session);
                    channel.Dispose();
                    continue;
                }
                catch
                {
                    ReleaseChannelSlot(session);
                    channel.Dispose();
                    throw;
                }

                if (label is not (MainLabel or "bulk" or "media"))
                {
                    ReleaseChannelSlot(session);
                    channel.Dispose();
                    continue;
                }

                if (label == MainLabel)
                {
                    gotMain = true;
                }

                _ = Task.Run(() => HandOn(session, channel, label), CancellationToken.None);
            }
        }
        catch (Exception e)
        {
            if (!session.Stopped)
            {
                log($"Remote access: channel loop ended ({e.GetType().Name})");
            }
        }
        finally
        {
            var teardown = new PendingTeardown();
            lock (gate)
            {
                StopSessionLocked(session, teardown);
                _ = session.Phone.Sessions.Remove(session);
            }

            teardown.Finish(log);
            DrainAway();
        }
    }

    private void HandOn(PeerSession session, IRemoteChannel channel, string label)
    {
        void Abort() => channel.Dispose();

        LinkResult? result;
        try
        {
            result = LinkResponder.AcceptResume(channel.Stream, identity, paired, PairedLinks.AddressOf(session.Link), log, Abort);
        }
        catch (Exception e)
        {
            log($"Remote access: could not resume phone ({e.GetType().Name})");
            ReleaseChannelSlot(session);
            channel.Dispose();
            return;
        }

        if (result is null)
        {
            ReleaseChannelSlot(session);
            channel.Dispose();
            return;
        }

        RelayLink? link = null;
        link = new RelayLink(
            Abort,
            new DeviceIdTap(result.Secure, static _ => { }),
            result.Address,
            result.PhoneName,
            () => ChannelClosed(session, link!, label));

        var admitted = false;
        var teardown = new PendingTeardown();
        lock (gate)
        {
            var phoneActive = !session.Stopped
                && !session.Ended.IsCancellationRequested
                && !refusing()
                && IsPhoneActiveLocked(session.AccountId, session.OwnDev, session.Dev, session.Pk, session.Link);
            if (phoneActive)
            {
                if (TryGetPairingToken(session.Link, out var currentToken)
                    && TokensEqual(session.PairingToken, currentToken))
                {
                    session.Links.Add(link);
                    if (label == MainLabel)
                    {
                        session.Mains++;
                        if (session.Phone.Mains++ == 0)
                        {
                            EnqueueAwayLocked(session.Link, result.PhoneName);
                        }
                    }

                    admitted = true;
                }
                else
                {
                    StopSessionLocked(session, teardown);
                }
            }
        }

        if (!admitted)
        {
            ReleaseChannelSlot(session);
            link.Release();
            teardown.Finish(log);
            DrainAway();
            return;
        }

        DrainAway();
        seen(result.Address);
        try
        {
            accept(link);
        }
        catch (Exception e)
        {
            log($"A phone from away could not be served: {e.GetType().Name}");
            link.Release();
        }
    }

    private void ChannelClosed(PeerSession session, RelayLink link, string label)
    {
        var teardown = new PendingTeardown();
        lock (gate)
        {
            if (!session.Links.Remove(link))
            {
                return;
            }

            if (session.OpenChannels > 0)
            {
                session.OpenChannels--;
            }

            if (label == MainLabel)
            {
                session.Mains--;
                if (--session.Phone.Mains == 0)
                {
                    EnqueueAwayLocked(session.Link, null);
                }

                if (session.Mains == 0)
                {
                    StopSessionLocked(session, teardown);
                }
            }
        }

        teardown.Finish(log);
        DrainAway();
    }

    private void ReleaseChannelSlot(PeerSession session)
    {
        lock (gate)
        {
            if (session.OpenChannels > 0)
            {
                session.OpenChannels--;
            }
        }
    }

    private bool IsRefused(string link)
    {
        lock (gate)
        {
            return refused.Contains(link);
        }
    }
}
