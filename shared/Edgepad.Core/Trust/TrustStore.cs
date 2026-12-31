namespace Edgepad.Trust;

/// <summary>
/// The phones this laptop takes input from, each one with the owner's say-so. Pairing already limits connections
/// to bonded devices; this narrows them to the phones the owner chose, so some other paired device cannot drive
/// the laptop. A phone that completes the handshake and is not on the list is not taken on its word: the owner is
/// asked, on the laptop, and only a yes writes it down, one address per line. Any number of phones can be trusted
/// that way, each asked about once. The tray menu's Forget clears them all, and each is asked about again the
/// next time it connects.
///
/// A phone may be trusted as player 2 only: its line is then the address, a TAB and <c>player2</c>, and it is never the
/// connected phone, only the guest (see <c>Admission</c>). Any other text after the TAB reads the same way, so a
/// damaged or newer mark never widens what a phone may do. A line with just an address is a full-control phone. The
/// mark is set when the owner is asked and changes only by <see cref="SetPlayerTwoOnly"/>, by a pairing shown to the
/// owner as giving full control (<see cref="Grant"/>), or by forgetting the phone.
///
/// Every file operation here is guarded, and the guards are not all the same. Reading is the one that
/// matters: a file that is there and cannot be read is <em>not</em> the same as no file, and treating it
/// as one would re-arm the question for every phone while the file was locked, and write a list of one over
/// the phones the read could not see the moment the owner said yes. So a failed read refuses every phone, and
/// only a genuinely absent file is an empty list.
/// </summary>
internal sealed class TrustStore(string path, Func<long>? clock = null)
{
    /// <summary>
    /// How long a phone the owner just said no to is turned away unasked. Long enough that a phone's automatic
    /// retries cannot put the question straight back under the owner's cursor.
    /// </summary>
    private static readonly TimeSpan QuietAfterDecline = TimeSpan.FromSeconds(30);

    // One address per line, so a file edited by hand reads the same with Windows or Unix line endings.
    private static readonly char[] LineBreaks = ['\r', '\n'];

    private readonly Lock gate = new();

    // Milliseconds, from a clock that only moves forward; a test hands in its own.
    private readonly Func<long> now = clock ?? (() => Environment.TickCount64);

    // The phones admitted when their addresses could not be written down. Kept for this run, so the owner is
    // not asked again about a phone they already said yes to just because the disk refused the write.
    private readonly HashSet<string> unsaved = new(StringComparer.OrdinalIgnoreCase);

    // Phones whose Forget did not reach the disk. They stay trusted on disk but are refused for the rest of this run,
    // as Forget does with everyone; a later ForgetOne that works, or a Forget, lets them be asked about again.
    private readonly HashSet<string> denied = new(StringComparer.OrdinalIgnoreCase);

    // The phone the owner last said no to, and until when it is not asked about again.
    private string? declined;
    private long declinedUntil;

    private const string PlayerTwoMark = "player2";

    // Marked phones whose mark did not reach the disk: held for this run all the same.
    private readonly HashSet<string> unsavedMarks = new(StringComparer.OrdinalIgnoreCase);

    // Addresses a player-2 pairing under way has been promised: nothing may give them full control until it is over.
    private readonly HashSet<string> reserved = new(StringComparer.OrdinalIgnoreCase);

    // Set while the owner is being asked about one phone. A second phone arriving then is refused unasked
    // rather than stacking a second question on the first, which the owner could answer for the wrong phone.
    private bool asking;

    // Set when Forget could not delete the file. Until it really is gone every phone is refused, exactly as for
    // a file that cannot be read: the phones are still trusted on disk, and the owner believes they are not.
    private bool forgetFailed;

    // Bumped by every Forget. A question that was open across one belongs to a list the owner has since cleared,
    // and the Forget is the later word, so its yes writes nothing down.
    private int generation;

    // Raised by every mark the owner sets, so that a pairing which promised full control before it does not undo it.
    private int restrictions;

    public static TrustStore ForCurrentUser() => new(UserFolder.PathFor("trusted-phone.txt"));

    /// <summary>When each trusted phone last connected, in a file beside the trust file. Stamped by the handshake.</summary>
    public LastConnected Connections { get; } = LastConnected.Beside(path);

    /// <summary>Where the trusted phones are kept, for a message that has to send the owner there.</summary>
    public string FilePath => path;

    /// <summary>
    /// Whether a phone not yet trusted would be player 2 only if it were trusted now; set by the session host. Null is
    /// the address of a phone not known yet (a QR code going up). Never called under this store's lock.
    /// </summary>
    public Func<string?, bool> JoinsAsPlayerTwo { get; set; } = _ => false;

    /// <summary>Told of a phone that has just become player 2 only, to end what it has as the connected phone.</summary>
    public Action<string>? Restricted { get; set; }

    /// <summary>What the question open now will grant, for its text; fixed when the question is decided on.</summary>
    public bool AskingPlayerTwoOnly { get; private set; }

    /// <summary>
    /// Whether <paramref name="address"/> may only be player 2. True too when the trust file cannot be read.
    /// </summary>
    public bool IsPlayerTwoOnly(string address)
    {
        lock (gate)
        {
            return !TryRead(out var trusted) || Marked(trusted, address);
        }
    }

    /// <summary>
    /// What a pairing under <paramref name="address"/> may get now: player 2 only when it is marked, or when any phone is
    /// the connected one with the switch on. The id is the pairing phone's own say, so one naming the connected phone, or
    /// any trusted one, is not taken for it.
    /// An unmarked trusted one is refused later by <see cref="CanPairAsPlayerTwo"/> on purpose: full control for being
    /// trusted would let a guest claim the owner's phone while the switch is on. A phone that really lost its key is
    /// paired again with no phone connected, with the switch off, or after Forget.
    /// </summary>
    public bool WouldBePlayerTwoOnly(string address)
    {
        lock (gate)
        {
            if (TryRead(out var trusted) && Marked(trusted, address))
            {
                return true;
            }
        }

        return JoinsAsPlayerTwo(null);
    }

    /// <summary>
    /// Whether a player-2-only pairing may take <paramref name="address"/>: not one already trusted with full control,
    /// and none while the trust file cannot be read.
    /// </summary>
    public bool CanPairAsPlayerTwo(string address)
    {
        lock (gate)
        {
            return TryRead(out var trusted) && (!Holds(trusted, address) || Marked(trusted, address));
        }
    }

    /// <summary>
    /// <see cref="CanPairAsPlayerTwo"/>, held until <see cref="Release"/>: asked before the phone is told anything that
    /// makes it keep a key, so that the answer cannot change under it.
    /// </summary>
    public bool TryReservePlayerTwo(string address)
    {
        lock (gate)
        {
            if (!CanPairAsPlayerTwo(address))
            {
                return false;
            }

            reserved.Add(address);
            return true;
        }
    }

    /// <summary>Ends a <see cref="TryReservePlayerTwo"/>.</summary>
    public void Release(string address)
    {
        lock (gate)
        {
            reserved.Remove(address);
        }
    }

    /// <summary>
    /// The owner's choice for a trusted phone. False when it could not be written down: a mark being set then still
    /// holds for this run, and a mark being lifted stays.
    /// </summary>
    public bool SetPlayerTwoOnly(string address, bool playerTwoOnly)
    {
        bool saved;
        lock (gate)
        {
            if (playerTwoOnly)
            {
                restrictions++;
            }

            var read = TryRead(out var trusted);
            if ((read && !Holds(trusted, address)) || (!playerTwoOnly && reserved.Contains(address)))
            {
                return false;
            }

            saved = WriteMark(trusted, read, address, playerTwoOnly);
        }

        if (playerTwoOnly)
        {
            Restricted?.Invoke(address);
        }

        return saved;
    }

    /// <summary>
    /// Sets or lifts the mark of a trusted phone. False when it could not be written down: a mark being set then holds
    /// for this run, and one being lifted stays. <paramref name="read"/> is whether <paramref name="trusted"/> is what
    /// the file says. Called under the lock.
    /// </summary>
    private bool WriteMark(List<(string Address, bool PlayerTwoOnly)> trusted, bool read, string address, bool playerTwoOnly)
    {
        var at = trusted.FindIndex(known => Same(known.Address, address));
        var saved = read;
        if (at >= 0)
        {
            trusted[at] = (trusted[at].Address, playerTwoOnly);
            try
            {
                PrivateStorage.Replace(path, temp => File.WriteAllLines(temp, trusted.Select(Line)));
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"A trusted phone could not be changed in {path}: {e.Message}");
                saved = false;
            }
        }

        if (playerTwoOnly && (!saved || at < 0))
        {
            unsavedMarks.Add(address);
        }
        else if (!playerTwoOnly && saved)
        {
            unsavedMarks.Remove(address);
        }

        return saved;
    }

    /// <summary>The trusted addresses, for messages and the log; empty when there are none or they cannot be read.</summary>
    public IReadOnlyList<string> TrustedPhones
    {
        get
        {
            lock (gate)
            {
                if (!TryRead(out var trusted))
                {
                    return [];
                }

                return [.. trusted.Select(known => known.Address).Union(unsaved, StringComparer.OrdinalIgnoreCase)];
            }
        }
    }

    /// <summary>
    /// True when <paramref name="address"/> may connect. A phone not yet trusted is put to the owner through
    /// <paramref name="ask"/> and a yes is remembered; a trusted one is admitted without it being called. It
    /// blocks for as long as the owner takes, so it runs outside the lock: the tray menu reads
    /// <see cref="TrustedPhones"/> on the very thread that is showing the question, and would otherwise wait on
    /// its own answer.
    /// </summary>
    public bool Admit(string address, Func<bool> ask)
    {
        // Decided here, before the question goes up, so that what is written down is what the question said.
        var playerTwoOnly = JoinsAsPlayerTwo(address);
        int askedIn;
        lock (gate)
        {
            if (Decided(address) is { } known)
            {
                return known;
            }

            if (IsDeclined(address))
            {
                return false;
            }

            if (asking)
            {
                return false;
            }

            asking = true;
            AskingPlayerTwoOnly = playerTwoOnly;
            askedIn = generation;
        }

        bool yes;
        try
        {
            yes = ask();
        }
        finally
        {
            lock (gate)
            {
                asking = false;
            }
        }

        if (!yes)
        {
            lock (gate)
            {
                declined = address;
                declinedUntil = now() + (long)QuietAfterDecline.TotalMilliseconds;
            }

            return false;
        }

        lock (gate)
        {
            if (generation != askedIn)
            {
                Log.Write($"Did not trust {address}: every trusted phone was forgotten while the owner was being asked");
                return false;
            }

            // Settled again after the wait: a file edited by hand in that minute is still the one that counts.
            if (!TryRead(out var trusted) || (!playerTwoOnly && reserved.Contains(address)))
            {
                return false;
            }

            if (!Holds(trusted, address))
            {
                Save(trusted, address, playerTwoOnly);
            }
            else if (playerTwoOnly && !Marked(trusted, address))
            {
                // Trusted with full control while the owner was being asked about a player 2: whoever asked is not let
                // in on that.
                Log.Write($"Did not admit {address}: it was asked about as player 2 and is already trusted with full control");
                return false;
            }

            return true;
        }
    }

    /// <summary>
    /// Moved on by every <see cref="Forget"/>. A network pairing reads it when it starts and hands it to
    /// <see cref="Grant"/>, so a Forget chosen while the phone was pairing is the later word.
    /// </summary>
    public int Generation
    {
        get
        {
            lock (gate)
            {
                return generation;
            }
        }
    }

    /// <summary>
    /// Moved on by every mark set (<see cref="SetPlayerTwoOnly"/>). Read when a pairing's promise is made and handed to
    /// <see cref="Grant"/>, so a mark set while the phone was pairing is the later word.
    /// </summary>
    public int Restrictions
    {
        get
        {
            lock (gate)
            {
                return restrictions;
            }
        }
    }

    /// <summary>
    /// Trusts <paramref name="address"/> without a question, lifting a player 2 mark when
    /// <paramref name="playerTwoOnly"/> is false: the pairing must have shown the owner that, and hand in as
    /// <paramref name="promised"/> what <see cref="Restrictions"/> was then. Without it, or when a mark was set since,
    /// a marked phone is refused and stays marked.
    /// For a phone the owner has already said yes to some other
    /// way: a network pairing, where typing the phone's code on this laptop is the owner's yes. False, with nothing
    /// written, when the trusted phones were forgotten since <paramref name="since"/> was read from
    /// <see cref="Generation"/>: the pairing must then not trust the phone again. False too when the trust file
    /// cannot be read: it is left as it is, and the pairing ends rather than claim a trust it did not write.
    /// </summary>
    public bool Grant(string address, int? since = null, bool playerTwoOnly = false, int? promised = null)
    {
        lock (gate)
        {
            if (since is { } started && started != generation)
            {
                Log.Write($"Did not trust {address}: the trusted phones were forgotten while it was pairing");
                return false;
            }

            if (!TryRead(out var trusted))
            {
                Log.Write($"Did not trust {address}: the trusted phones cannot be read");
                return false;
            }

            if (!playerTwoOnly && reserved.Contains(address))
            {
                Log.Write($"Did not trust {address}: it is pairing as player 2");
                return false;
            }

            if (!Holds(trusted, address))
            {
                Save(trusted, address, playerTwoOnly);
            }
            else if (playerTwoOnly && !Marked(trusted, address))
            {
                Log.Write($"Did not trust {address} as player 2: it is already trusted with full control");
                return false;
            }
            else if (!playerTwoOnly && Marked(trusted, address))
            {
                if (promised != restrictions)
                {
                    Log.Write($"Did not trust {address}: it is player 2 only, and no full control promised since that was set");
                    return false;
                }

                // The pairing window said full control; without the write the phone would be refused it all the same.
                if (!WriteMark(trusted, true, address, false))
                {
                    Log.Write($"Did not trust {address}: its player 2 mark could not be lifted");
                    return false;
                }
            }

            // A new pairing is the owner's later word over a ForgetOne that did not reach the disk.
            denied.Remove(address);
            return true;
        }
    }

    /// <summary>Writes <paramref name="address"/> down after <paramref name="trusted"/>. Called under the lock.</summary>
    private void Save(List<(string Address, bool PlayerTwoOnly)> trusted, string address, bool playerTwoOnly)
    {
        // A mark set by a pairing or the trust question is a later word than a QR code already on the screen.
        if (playerTwoOnly)
        {
            restrictions++;
        }

        try
        {
            PrivateStorage.Replace(path, temp => File.WriteAllLines(temp, trusted.Append((address, playerTwoOnly)).Select(Line)));
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // Admitted anyway, and remembered until the app quits. Refusing the owner's own phone
            // because the disk is full would be a worse answer than forgetting it at the next start.
            unsaved.Add(address);
            if (playerTwoOnly)
            {
                unsavedMarks.Add(address);
            }

            Log.Write($"A trusted phone could not be saved to {path}: {e.Message}");
        }
    }

    /// <summary>
    /// Whether <paramref name="address"/> is admitted without asking: true for a trusted phone, false for every
    /// phone while the trust file cannot be read, null for a phone the owner has not been asked about yet.
    /// Called under the lock.
    /// </summary>
    private bool? Decided(string address)
    {
        if (denied.Contains(address))
        {
            return false;
        }

        if (!TryRead(out var trusted))
        {
            // Fail closed. The phone sees a refusal, the log says why, and Forget in the tray menu is the way
            // out; the alternative is a laptop that quietly re-pairs itself whenever its own trust file is
            // unreadable, which is the single thing this class exists to prevent.
            return false;
        }

        if (Holds(trusted, address))
        {
            return true;
        }

        return null;
    }

    /// <summary>Whether <paramref name="address"/> is trusted, on disk or for this run. Called under the lock.</summary>
    private bool Holds(List<(string Address, bool PlayerTwoOnly)> trusted, string address) =>
        unsaved.Contains(address) || trusted.Any(known => Same(known.Address, address));

    /// <summary>Whether <paramref name="address"/> is marked player 2 only, on disk or for this run. Called under the lock.</summary>
    private bool Marked(List<(string Address, bool PlayerTwoOnly)> trusted, string address) =>
        unsavedMarks.Contains(address) || trusted.Any(known => known.PlayerTwoOnly && Same(known.Address, address));

    private static bool Same(string one, string other) => string.Equals(one, other, StringComparison.OrdinalIgnoreCase);

    private static string Line((string Address, bool PlayerTwoOnly) phone) =>
        phone.PlayerTwoOnly ? $"{phone.Address}\t{PlayerTwoMark}" : phone.Address;

    /// <summary>Whether the owner said no to <paramref name="address"/> recently. Called under the lock.</summary>
    private bool IsDeclined(string address) =>
        declined is not null && now() < declinedUntil && string.Equals(declined, address, StringComparison.OrdinalIgnoreCase);

    /// <summary>
    /// True when <paramref name="address"/> is certain to be refused: the owner is being asked about a phone right
    /// now, or just said no to this one, or the trust file cannot be read. A connection arriving during the
    /// question, or from a phone the owner just declined, is turned away without disturbing the phone being asked
    /// about. A phone that is simply not trusted yet is not refused here: it is asked about. Unlike
    /// <see cref="Admit"/> it never grants trust.
    /// </summary>
    public bool Refuses(string address)
    {
        lock (gate)
        {
            return asking || IsDeclined(address) || !TryRead(out _);
        }
    }

    /// <summary>
    /// True when there is something for Forget to clear: a trusted phone, or a trust file that cannot be read,
    /// which refuses every phone until it is removed.
    /// </summary>
    public bool CanForget
    {
        get
        {
            lock (gate)
            {
                return !TryRead(out var trusted) || trusted.Count > 0 || unsaved.Count > 0;
            }
        }
    }

    /// <summary>
    /// True when every phone is forgotten: the trust file is gone (deleted or never there) or, when it could not be
    /// deleted, emptied, which reads the same. False when neither worked: the phones are then still named on disk,
    /// so every phone is refused for this run, as for an unreadable file, until a later Forget succeeds, and those
    /// phones would be trusted again after a restart. A question open while this runs saves nothing.
    /// </summary>
    public bool Forget()
    {
        lock (gate)
        {
            generation++;
            Connections.ForgetAll();
            unsaved.Clear();
            unsavedMarks.Clear();
            declined = null;
            denied.Clear();
            try
            {
                File.Delete(path);
            }
            catch (DirectoryNotFoundException)
            {
                // Delete is silent about a missing file and not about a missing folder, which is the state
                // before any phone was ever trusted. Nothing is there either way.
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                // This runs from a click on a tray menu item, where an unhandled exception ends the
                // process. The menu item failing to do its one job is not worth the app, but pretending it
                // worked would leave phones trusted that the owner believes are forgotten. A blank file already
                // means nothing is trusted, and emptying needs different rights from deleting (a handle that
                // allows writing but not deleting, say), so that is tried before giving up.
                try
                {
                    File.WriteAllText(path, "");
                    Log.Write($"The trusted phones' file could not be deleted at {path} and was emptied instead: {e.Message}");
                }
                catch (Exception emptyError) when (emptyError is IOException or UnauthorizedAccessException)
                {
                    Log.Write($"The trusted phones could not be forgotten at {path}: {e.Message}");
                    forgetFailed = true;
                    return false;
                }
            }

            forgetFailed = false;
            return true;
        }
    }

    /// <summary>
    /// Forgets one phone and keeps the others, for a Forget chosen from the list. True when <paramref name="address"/>
    /// is no longer trusted: it was removed, or was not there. False when the file could not be read or rewritten; the
    /// phone is then still trusted. Like <see cref="Forget"/> it moves <see cref="Generation"/> on, so a question open
    /// across it saves nothing, unless <paramref name="closeQuestions"/> is false.
    /// </summary>
    public bool ForgetOne(string address, bool closeQuestions = true)
    {
        lock (gate)
        {
            // A pairing removed on its own (the sweep, a newer pairing of the same phone) leaves every other phone's open
            // question to be answered; only a Forget the owner chose closes them.
            if (closeQuestions)
            {
                generation++;
            }

            Connections.Forget(address);
            unsaved.Remove(address);
            unsavedMarks.Remove(address);
            if (IsDeclined(address))
            {
                declined = null;
            }

            if (!TryRead(out var trusted))
            {
                denied.Add(address);
                return false;
            }

            var rest = trusted.Where(known => !Same(known.Address, address)).ToList();
            if (rest.Count == trusted.Count)
            {
                denied.Remove(address);
                return true;
            }

            try
            {
                if (rest.Count == 0)
                {
                    File.Delete(path);
                }
                else
                {
                    PrivateStorage.Replace(path, temp => File.WriteAllLines(temp, rest.Select(Line)));
                }

                denied.Remove(address);
                return true;
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"A trusted phone could not be forgotten at {path}: {e.Message}");
                denied.Add(address);
                return false;
            }
        }
    }

    /// <summary>
    /// False when the file is there and could not be read, or a Forget could not delete it — the caller must
    /// then refuse rather than guess.
    /// True with an empty list means nothing is trusted yet, which is what an absent file and a blank one
    /// both mean: Forget deletes the file, and a blank one is the same intent written by hand. A file from
    /// before several phones could be trusted holds one address, and reads as a list of one.
    /// </summary>
    private bool TryRead(out List<(string Address, bool PlayerTwoOnly)> trusted)
    {
        trusted = [];
        if (forgetFailed)
        {
            return false;
        }

        try
        {
            // A phone named twice is player 2 only if either line says so.
            trusted = [.. File.ReadAllText(path)
                .Split(LineBreaks, StringSplitOptions.RemoveEmptyEntries)
                .Where(line => !string.IsNullOrWhiteSpace(line))
                .Select(line => line.Split('\t', 2))
                .GroupBy(parts => parts[0].Trim(), StringComparer.OrdinalIgnoreCase)
                .Select(phone => (phone.Key, phone.Any(parts => parts.Length > 1)))];
            return true;
        }
        catch (Exception e) when (e is FileNotFoundException or DirectoryNotFoundException)
        {
            // Genuinely absent. Not File.Exists, which also answers false when the folder cannot be read.
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The trusted phones could not be read from {path}: {e.Message}");
            return false;
        }
    }
}
