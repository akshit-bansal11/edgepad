using System.Buffers.Text;

namespace Edgepad.Net;

internal sealed partial class RemoteHost
{
    private async Task RunAsync(RemoteRecord initialRecord, bool isCreate, RunHandle handle)
    {
        var ended = handle.Token;
        var delay = firstDelay;
        string? lastTrouble = null;

        try
        {
            while (!ended.IsCancellationRequested)
            {
                var signal = makeSignal(server, initialRecord.AccountId);
                CancellationTokenSource? pingCts = null;
                Task? pingTask = null;
                AttemptResult result = default;
                long onlineSince = -1;

                try
                {
                    lock (gate)
                    {
                        if (ended.IsCancellationRequested || !ReferenceEquals(run, handle))
                        {
                            return;
                        }

                        currentSignal = signal;
                        addInFlight.Clear();
                    }

                    await signal.ConnectAsync(ended).ConfigureAwait(false);
                    var signIn = await SignInAsync(signal, initialRecord, isCreate, handle, ended).ConfigureAwait(false);
                    if (signIn.Created)
                    {
                        isCreate = false;
                    }

                    if (signIn.OnlineSince < 0 || signIn.StopRemoved)
                    {
                        result = signIn;
                    }
                    else
                    {
                        onlineSince = signIn.OnlineSince;
                        lastTrouble = null;
                        pingCts = CancellationTokenSource.CreateLinkedTokenSource(ended);
                        pingTask = RunPingLoopAsync(signal, pingCts.Token);
                        result = await PumpOnlineAsync(signal, handle, ended).ConfigureAwait(false);
                    }
                }
                catch (OperationCanceledException) when (ended.IsCancellationRequested)
                {
                    return;
                }
                catch (Exception e)
                {
                    result = new AttemptResult(false, false, false, -1, $"could not reach server ({e.GetType().Name})");
                }
                finally
                {
                    if (pingCts is not null)
                    {
                        await pingCts.CancelAsync().ConfigureAwait(false);
                        if (pingTask is not null)
                        {
                            try
                            {
                                await pingTask.ConfigureAwait(false);
                            }
                            catch (OperationCanceledException)
                            {
                                // Expected during teardown.
                            }
                        }

                        pingCts.Dispose();
                    }

                    lock (gate)
                    {
                        if (ReferenceEquals(currentSignal, signal))
                        {
                            currentSignal = null;
                        }
                    }

                    signal.Dispose();
                }

                if (ended.IsCancellationRequested)
                {
                    return;
                }

                if (result.StopRemoved)
                {
                    FinishRemoved(handle);
                    return;
                }

                if (result.StopForDenied)
                {
                    FinishDenied(handle);
                    return;
                }

                lock (gate)
                {
                    if (!ReferenceEquals(run, handle))
                    {
                        return;
                    }
                }

                if (result.Trouble is not null && result.Trouble != lastTrouble)
                {
                    log($"Remote access: {result.Trouble}");
                    lastTrouble = result.Trouble;
                }

                if (onlineSince >= 0 && clock() - onlineSince >= StableOnlineMs)
                {
                    delay = firstDelay;
                }

                SetStateForRun(handle, RemoteState.Connecting);
                try
                {
                    await Task.Delay(delay, ended).ConfigureAwait(false);
                }
                catch (OperationCanceledException)
                {
                    return;
                }

                delay = delay * 2 < MaxDelay ? delay * 2 : MaxDelay;
            }
        }
        finally
        {
            handle.Dispose();
        }
    }

    private async Task<AttemptResult> SignInAsync(
        RemoteSignal signal,
        RemoteRecord initialRecord,
        bool isCreate,
        RunHandle handle,
        CancellationToken ended)
    {
        using var signInLimit = CancellationTokenSource.CreateLinkedTokenSource(ended);
        signInLimit.CancelAfter(SignInTimeout);
        var first = await signal.ReceiveAsync(signInLimit.Token).ConfigureAwait(false);
        if (first is not SignalHello hello)
        {
            return signal.CloseStatus == RemoteSignal.CloseRemoved
                ? new AttemptResult(false, true, false, -1, null)
                : new AttemptResult(false, false, false, -1, "unexpected opening message");
        }

        string sig;
        if (isCreate)
        {
            var pk = Base64Url.EncodeToString(key.PublicKey);
            var text = RemoteCrypto.CreateText(signal.Host, initialRecord.AccountId, initialRecord.Dev, hello.Nonce, pk);
            sig = Base64Url.EncodeToString(key.Sign(text));
            await signal.SendCreateAsync(initialRecord.Dev, pk, sig, signInLimit.Token).ConfigureAwait(false);
        }
        else
        {
            var text = RemoteCrypto.AuthText(signal.Host, initialRecord.AccountId, initialRecord.Dev, hello.Nonce);
            sig = Base64Url.EncodeToString(key.Sign(text));
            await signal.SendAuthAsync(initialRecord.Dev, sig, signInLimit.Token).ConfigureAwait(false);
        }

        var reply = await signal.ReceiveAsync(signInLimit.Token).ConfigureAwait(false);
        if (reply is SignalOk ok)
        {
            long onlineSince;
            Action<RemoteState>? handler;
            RemoteState next;
            lock (gate)
            {
                if (ended.IsCancellationRequested || !ReferenceEquals(run, handle))
                {
                    return new AttemptResult(false, false, true, -1, null);
                }

                needsCreate = false;
                deniedStreak = 0;
                onlineSince = clock();
                (handler, next) = SetStateLocked(RemoteState.Online);
            }

            handler?.Invoke(next);
            return await HandleOkAsync(signal, ok.Devices, ended).ConfigureAwait(false)
                ? new AttemptResult(false, false, true, onlineSince, null)
                : new AttemptResult(false, true, true, onlineSince, null);
        }

        if (reply is SignalErr { Code: "denied" } || signal.CloseStatus == RemoteSignal.CloseDenied)
        {
            return new AttemptResult(RecordDenied(handle), false, false, -1, "sign-in denied");
        }

        if (reply is SignalErr { Code: "update" })
        {
            return new AttemptResult(false, false, false, -1, "server requires an update");
        }

        return signal.CloseStatus == RemoteSignal.CloseRemoved
            ? new AttemptResult(false, true, false, -1, null)
            : new AttemptResult(false, false, false, -1, "sign-in failed");
    }

    private async Task<AttemptResult> PumpOnlineAsync(RemoteSignal signal, RunHandle handle, CancellationToken ended)
    {
        while (!ended.IsCancellationRequested)
        {
            var ev = await signal.ReceiveAsync(ended).ConfigureAwait(false);
            if (ev is null)
            {
                if (signal.CloseStatus == RemoteSignal.CloseDenied)
                {
                    return new AttemptResult(RecordDenied(handle), false, false, -1, null);
                }

                if (signal.CloseStatus == RemoteSignal.CloseRemoved)
                {
                    return new AttemptResult(false, true, false, -1, null);
                }

                var trouble = signal.CloseStatus == RemoteSignal.CloseReplaced ? "connection replaced" : null;
                return new AttemptResult(false, false, false, -1, trouble);
            }

            switch (ev)
            {
                case SignalOk ok:
                    if (!await HandleOkAsync(signal, ok.Devices, ended).ConfigureAwait(false))
                    {
                        return new AttemptResult(false, true, false, -1, null);
                    }

                    break;
                case SignalRemoved removed:
                    if (HandleRemoved(removed.Dev))
                    {
                        return new AttemptResult(false, true, false, -1, null);
                    }

                    break;
                case SignalMsg msg:
                    await HandleMsgAsync(signal, msg, ended).ConfigureAwait(false);
                    break;
                case SignalErr err:
                    log($"Remote access: server error ({err.Code})");
                    break;
                case SignalPong:
                    break;
                default:
                    // Drop anything unexpected in the online state.
                    break;
            }
        }

        return default;
    }

    private void FinishRemoved(RunHandle handle)
    {
        Action<RemoteState>? handler;
        RemoteState next;
        var teardown = new PendingTeardown();
        lock (gate)
        {
            if (!ReferenceEquals(run, handle))
            {
                return;
            }

            activeRecord = null;
            run = null;
            addInFlight.Clear();
            StopAllPeersLocked(teardown);
            _ = store.Wipe();
            (handler, next) = SetStateLocked(RemoteState.Off);
        }

        teardown.Finish(log);
        DrainAway();
        log("Remote access: account removed");
        handler?.Invoke(next);
    }

    private void FinishDenied(RunHandle handle)
    {
        Action<RemoteState>? handler;
        RemoteState next;
        var teardown = new PendingTeardown();
        lock (gate)
        {
            if (!ReferenceEquals(run, handle))
            {
                return;
            }

            run = null;
            addInFlight.Clear();
            StopAllPeersLocked(teardown);
            (handler, next) = SetStateLocked(RemoteState.SetUpAgain);
        }

        teardown.Finish(log);
        DrainAway();
        log("Remote access: denied three times; set up again");
        handler?.Invoke(next);
    }

    private async Task RunPingLoopAsync(RemoteSignal signal, CancellationToken cancellationToken)
    {
        while (!cancellationToken.IsCancellationRequested)
        {
            await Task.Delay(pingInterval, cancellationToken).ConfigureAwait(false);
            try
            {
                await signal.SendPingAsync(cancellationToken).ConfigureAwait(false);
            }
            catch (OperationCanceledException)
            {
                return;
            }
            catch (Exception)
            {
                AbortQuietly(signal);
                return;
            }
        }
    }
}
