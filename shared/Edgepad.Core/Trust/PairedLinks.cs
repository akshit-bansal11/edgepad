using System.Globalization;
using Edgepad.Net;

namespace Edgepad.Trust;

/// <summary>
/// The phones paired over the network link, each with the 32-byte key its pairing left both ends. A phone that resumes
/// proves it holds its key; one not listed has to pair again, which needs the owner at the laptop.
///
/// They are kept in <see cref="FileName"/>, one per line:
/// <c>idHex&lt;TAB&gt;scheme&lt;TAB&gt;base64(stored key)&lt;TAB&gt;deviceId&lt;TAB&gt;added&lt;TAB&gt;name</c>. The scheme
/// says how the key is stored, the device id is the phone's own (TEXT 43 DEVICE_ID) or empty until it sends one, and
/// added is the Unix time in seconds the pairing was made or moved into this file. Up to 5.2.9 they were in
/// <c>paired-links.txt</c> as <c>idHex&lt;TAB&gt;base64(key)&lt;TAB&gt;name</c>; that file is moved over once, without
/// losing a pairing (<see cref="Migrate"/>). A 5.2.9 started afterwards finds no pairings, so its phones pair again.
///
/// The file is read the way <see cref="TrustStore"/> reads its own, for the same reason: a file that is there and
/// cannot be read, or holds a line this class would not have written, refuses every phone rather than being taken
/// for an empty list. Forget in the tray clears it with the trusted phones.
/// </summary>
internal sealed class PairedLinks
{
    /// <summary>The file the pairings are kept in, beside the trust file.</summary>
    public const string FileName = "pairings.txt";

    private const int KeyLength = 32;

    private const string LinkPrefix = "link:";

    // How the key is stored: plain is the key itself; otherwise the IKeyProtector.Scheme that sealed it (dpapi, secretservice).
    private const string Plain = "plain";

    private static readonly char[] LineBreaks = ['\r', '\n'];

    private readonly Lock gate = new();

    private readonly string path;

    // The 5.2.9 file, moved into `path` on the first read.
    private readonly string legacyPath;

    private readonly Func<DateTimeOffset> now;

    private readonly IKeyProtector? protector;

    // Phones already reported through KeyUnreadable, and whether a key that could not be protected was logged.
    private readonly HashSet<string> unreadableTold = new(StringComparer.OrdinalIgnoreCase);
    private bool protectFailedLogged;

    // Set when Forget could not delete or empty the file: every phone is refused until it can, as TrustStore does.
    private bool forgetFailed;

    // Pairings whose Forget did not reach the disk: refused for the rest of this run, until a later ForgetOne works or a
    // new pairing replaces them.
    private readonly HashSet<string> denied = new(StringComparer.OrdinalIgnoreCase);

    // Moved on by every Forget. A pairing reads it when it starts and hands it to Add, so a Forget chosen while the
    // phone was pairing is the later word.
    private int generation;

    // The 5.2.9 file has been looked at this run. When moving it over failed, `legacy` keeps this run on it, in its
    // own form: device ids and pairing times are then not kept, and the next start tries the move again.
    private bool migrated;
    private bool legacy;

    // The new file is there and could not be read or parsed during the move: every phone is refused this run, as the class
    // doc says, rather than falling back to the old file and ignoring the pairings the new one holds.
    private bool newFileBroken;

    // Plain rows were re-sealed once this run, after the protector started working.
    private bool resealed;

    // When ResealPlain last asked the protector, so a failing one (a locked keyring) is asked at most every ten seconds,
    // not on every connection.
    private DateTimeOffset? resealAsked;

    // When SweepIfDue last ran, this run.
    private DateTimeOffset? lastSweep;

    /// <summary>How long a pairing with no device id may go unused before <see cref="SweepIfDue"/> removes it.</summary>
    public static readonly TimeSpan MaxIdle = TimeSpan.FromDays(30);

    /// <summary>
    /// Run after anything that may have added or removed a pairing, outside the lock and on the caller's thread, so
    /// whatever holds something open for a phone can let go at once.
    /// </summary>
    public Action? Changed { get; set; }

    // After the method that took the lock has returned, so the listener may ask this class again.
    private T Told<T>(T result)
    {
        Changed?.Invoke();
        return result;
    }


    /// <param name="legacyPath">
    /// Where 5.2.9 kept the pairings (<c>paired-links.txt</c>); <see cref="FileName"/> is kept in the same folder.
    /// </param>
    /// <param name="now">The clock pairings are stamped with; the system's by default.</param>
    /// <param name="protector">How keys are kept at rest; null keeps them as they are, in a private file.</param>
    public PairedLinks(string legacyPath, Func<DateTimeOffset>? now = null, IKeyProtector? protector = null)
    {
        this.legacyPath = legacyPath;
        path = Path.Combine(Path.GetDirectoryName(legacyPath) ?? ".", FileName);
        this.now = now ?? (() => DateTimeOffset.UtcNow);
        this.protector = protector;
    }

    /// <summary>
    /// Told the name of a paired phone whose key cannot be opened on this account any more (DPAPI keys reset, the file
    /// copied from elsewhere), once per phone per run, when it tries to resume. That phone has to pair again; the tray
    /// says so. Called outside this class's lock, on the thread that looked the phone up.
    /// </summary>
    public Action<string>? KeyUnreadable { get; set; }

    /// <summary>Moved on by every <see cref="Forget"/>; read by a pairing as it starts, for <see cref="Add"/>.</summary>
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

    public static PairedLinks ForCurrentUser(IKeyProtector? protector = null) =>
        new(UserFolder.PathFor("paired-links.txt"), protector: protector);

    /// <summary>
    /// The pairing id inside a trust-file address (<c>link:&lt;hex&gt;</c>, as LinkResponder.AddressOf writes it), or
    /// null for a Bluetooth address. Forget needs it: a forgotten network phone whose pairing stayed would resume and
    /// meet only the trust question.
    /// </summary>
    public static string? IdOf(string address) =>
        address.StartsWith(LinkPrefix, StringComparison.OrdinalIgnoreCase) ? address[LinkPrefix.Length..] : null;

    /// <summary>The trust-file address of the pairing <paramref name="idHex"/>.</summary>
    public static string AddressOf(string idHex) => LinkPrefix + idHex.ToLowerInvariant();

    /// <summary>True for a device id as TEXT 43 carries it: exactly 32 lowercase hex characters.</summary>
    public static bool IsDeviceId(string text) => text.Length == 32 && text.All(c => char.IsAsciiDigit(c) || c is >= 'a' and <= 'f');

    /// <summary>The key and name a phone was paired with; false for a phone not paired, and for every phone while the file cannot be read.</summary>
    public bool TryGet(string idHex, out byte[] key, out string name) => TryGet(idHex, out key, out name, out _);

    /// <summary>
    /// As <see cref="TryGet(string, out byte[], out string)"/>; <paramref name="later"/> is true when the phone is paired
    /// but its key cannot be opened just now (<see cref="IKeyProtector.Locked"/>), so it should try again, not pair again.
    /// </summary>
    public bool TryGet(string idHex, out byte[] key, out string name, out bool later)
    {
        string? unreadable = null;
        lock (gate)
        {
            key = [];
            name = "";
            later = false;
            if (denied.Contains(idHex) || !TryRead(out var links) || Find(links, idHex) is not { } found)
            {
                return false;
            }

            if (Open(found) is { } opened)
            {
                ResealPlain(links, found);
                key = opened;
                name = found.Name;
                return true;
            }

            // A locked keyring: the key is fine and opens once the keyring is unlocked, so nobody is told it is lost.
            if (protector is { Locked: true } && found.Scheme == protector.Scheme)
            {
                later = true;
                return false;
            }

            // Kept on disk, never guessed at or crashed on: the phone is told it is not paired, pairs again, and that
            // pairing replaces this line.
            if (unreadableTold.Add(found.Id))
            {
                Log.Write($"The pairing key of {found.Name} cannot be opened on this account, so it has to pair again");
                unreadable = found.Name;
            }
        }

        // Outside the lock: the owner's notice may block, and must never hold up every other phone's lookup.
        if (unreadable is not null)
        {
            KeyUnreadable?.Invoke(unreadable);
        }

        return false;
    }

    /// <summary>
    /// Records a phone's pairing, replacing an older one for the same id. False when it could not be written, the
    /// file could not be read (written over, it would lose the phones the read could not see), or the pairings were
    /// forgotten since <paramref name="since"/> was read from <see cref="Generation"/>; the caller tells the last
    /// from the others by <see cref="Generation"/>.
    /// </summary>
    public bool Add(string idHex, byte[] key, string name, int? since = null) => Told(AddPairing(idHex, key, name, since));

    private bool AddPairing(string idHex, byte[] key, string name, int? since)
    {
        if (key.Length != KeyLength)
        {
            throw new ArgumentException($"A pairing key is {KeyLength} bytes", nameof(key));
        }

        lock (gate)
        {
            if ((since is { } started && started != generation) || !TryRead(out var links))
            {
                return false;
            }

            // The same id is the same install of the app, so its device id still holds.
            var deviceId = Find(links, idHex)?.DeviceId ?? "";
            links.RemoveAll(link => string.Equals(link.Id, idHex, StringComparison.OrdinalIgnoreCase));

            // The name is the phone's own say, shown and logged: cleaned, which also keeps a tab or line break out of its line.
            var clean = PhoneLabel.Clean(name);
            links.Add(new Link(idHex, Plain, [.. key], deviceId, now().ToUnixTimeSeconds(), clean));
            try
            {
                Write(links);
                denied.Remove(idHex);
                return true;
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"A paired phone could not be saved to {CurrentPath}: {e.Message}");
                return false;
            }
        }
    }

    /// <summary>The id and name of every paired phone, for a list the owner can forget from; empty while the file cannot be read.</summary>
    public IReadOnlyList<(string Id, string Name)> List()
    {
        lock (gate)
        {
            return TryRead(out var links) ? [.. links.Select(link => (link.Id, link.Name))] : [];
        }
    }

    /// <summary>
    /// Keeps <paramref name="deviceId"/> (TEXT 43, sent over the link <paramref name="idHex"/> just proved) beside that
    /// pairing, and removes every other pairing that carries the same device id: the same phone paired again, and the
    /// newest pairing wins. Returns the pairings removed, for the caller to take out of the trust file too; empty when
    /// nothing was removed, the id is not well formed, the pairing is gone, or the file cannot be read or written.
    /// Never moves <see cref="Generation"/>: a pairing under way with another phone is not this one's to stop.
    /// </summary>
    public IReadOnlyList<(string Id, string Name)> SetDeviceId(string idHex, string deviceId) => Told(KeepDeviceId(idHex, deviceId));

    private IReadOnlyList<(string Id, string Name)> KeepDeviceId(string idHex, string deviceId)
    {
        if (!IsDeviceId(deviceId))
        {
            return [];
        }

        lock (gate)
        {
            // In the 5.2.9 form there is nowhere to keep it; the next start tries the move again.
            if (!TryRead(out var links) || legacy || Find(links, idHex) is not { } own)
            {
                return [];
            }

            var older = links.FindAll(link => !ReferenceEquals(link, own) && link.DeviceId == deviceId);
            if (own.DeviceId == deviceId && older.Count == 0)
            {
                return [];
            }

            var rest = links
                .Where(link => !older.Contains(link))
                .Select(link => ReferenceEquals(link, own) ? link with { DeviceId = deviceId } : link)
                .ToList();
            try
            {
                Write(rest);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"A phone's device id could not be saved to {path}: {e.Message}");
                return [];
            }

            foreach (var gone in older)
            {
                Log.Write($"Removed an older pairing of {gone.Name}: the same phone paired again");
            }

            return [.. older.Select(link => (link.Id, link.Name))];
        }
    }

    /// <summary>Whether <see cref="SweepIfDue"/> would run now: it has not run this run, or not for a day.</summary>
    public bool SweepDue
    {
        get
        {
            lock (gate)
            {
                // A last sweep ahead of the clock (the clock was set back) counts as due, or the sweep would wait for it.
                return lastSweep is not { } last || now() - last is var gap && (gap >= TimeSpan.FromDays(1) || gap < TimeSpan.Zero);
            }
        }
    }

    /// <summary>
    /// Notes a sweep that could not run (the last-connected times were unreadable), so the next try waits a day instead of
    /// re-reading that file on every connection.
    /// </summary>
    public void SweepSkipped()
    {
        lock (gate)
        {
            lastSweep = now();
        }
    }

    /// <summary>
    /// Removes every pairing that has no device id and has not connected for <see cref="MaxIdle"/>: by
    /// <paramref name="lastConnected"/> (the trust file's last-connected time for its <c>link:</c> address), or by when
    /// it was paired or moved into this file, whichever is later. A phone that sent its device id is never removed this way:
    /// the id outlives a reinstall (ANDROID_ID), so pairing again replaces its old pairing instead.
    /// Runs at most once a day; returns the pairings removed, for the caller to take out of the trust file
    /// too. Each removal is logged by name only. Never moves <see cref="Generation"/>.
    /// </summary>
    public IReadOnlyList<(string Id, string Name)> SweepIfDue(Func<string, DateTimeOffset?> lastConnected) => Told(Sweep(lastConnected));

    private IReadOnlyList<(string Id, string Name)> Sweep(Func<string, DateTimeOffset?> lastConnected)
    {
        lock (gate)
        {
            var at = now();
            if (lastSweep is { } last && at - last is var gap && gap < TimeSpan.FromDays(1) && gap >= TimeSpan.Zero)
            {
                return [];
            }

            lastSweep = at;
            if (!TryRead(out var links) || legacy)
            {
                return [];
            }

            var stale = links.FindAll(link => link.DeviceId.Length == 0 && link.Added > 0 && at - LastUsed(link, lastConnected) > MaxIdle);
            if (stale.Count == 0)
            {
                return [];
            }

            var rest = links.FindAll(link => !stale.Contains(link));
            try
            {
                if (rest.Count == 0)
                {
                    File.Delete(path);
                }
                else
                {
                    Write(rest);
                }
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"Unused paired phones could not be removed from {path}: {e.Message}");
                return [];
            }

            foreach (var gone in stale)
            {
                Log.Write($"Removed the pairing of {gone.Name}: not connected for {(int)MaxIdle.TotalDays} days");
            }

            return [.. stale.Select(link => (link.Id, link.Name))];
        }
    }

    /// <summary>
    /// Forgets one phone's pairing and keeps the others. True when it is gone or was never there; false when the file
    /// could not be read or rewritten. Moves <see cref="Generation"/> on, as <see cref="Forget"/> does.
    /// </summary>
    public bool ForgetOne(string idHex) => Told(ForgetPairing(idHex));

    private bool ForgetPairing(string idHex)
    {
        lock (gate)
        {
            generation++;
            if (!TryRead(out var links))
            {
                denied.Add(idHex);
                return false;
            }

            // On the old file, a move that did not finish may have left this phone in pairings.txt too, and the next
            // start would keep it from there. It goes first, and before the check below, as the Mac's does.
            if (legacy && !RemoveFromNewFile(idHex))
            {
                denied.Add(idHex);
                return false;
            }

            var rest = links.Where(link => !string.Equals(link.Id, idHex, StringComparison.OrdinalIgnoreCase)).ToList();
            if (rest.Count == links.Count)
            {
                denied.Remove(idHex);
                return true;
            }

            try
            {
                if (rest.Count == 0)
                {
                    File.Delete(CurrentPath);
                }
                else
                {
                    Write(rest);
                }

                denied.Remove(idHex);
                return true;
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"A paired phone could not be forgotten at {CurrentPath}: {e.Message}");
                denied.Add(idHex);
                return false;
            }
        }
    }

    /// <summary>True when there is something for Forget to clear: a paired phone, or a file that cannot be read.</summary>
    public bool CanForget
    {
        get
        {
            lock (gate)
            {
                return !TryRead(out var links) || links.Count > 0;
            }
        }
    }

    /// <summary>
    /// True when every pairing is gone: both files (this one and 5.2.9's) deleted or, failing that, emptied. False when
    /// neither worked for one of them; every phone is then refused for this run, as for an unreadable file.
    /// </summary>
    public bool Forget() => Told(ForgetPairings());

    private bool ForgetPairings()
    {
        lock (gate)
        {
            generation++;
            denied.Clear();

            // The old file too, or the next start would move its phones back in.
            var oldCleared = Clear(legacyPath);
            var cleared = Clear(path);
            if (!oldCleared || !cleared)
            {
                forgetFailed = true;
                return false;
            }

            forgetFailed = false;
            newFileBroken = false;
            migrated = true;
            legacy = false;
            return true;
        }
    }

    // The file this run reads and writes.
    private string CurrentPath => legacy ? legacyPath : path;

    private static DateTimeOffset LastUsed(Link link, Func<string, DateTimeOffset?> lastConnected)
    {
        var added = DateTimeOffset.FromUnixTimeSeconds(link.Added);
        return lastConnected(AddressOf(link.Id)) is { } seen && seen > added ? seen : added;
    }

    private static Link? Find(List<Link> links, string idHex) =>
        links.Find(link => string.Equals(link.Id, idHex, StringComparison.OrdinalIgnoreCase));

    // The key itself, or null when it is stored in a way this build cannot open, or the protector cannot open it.
    private byte[]? Open(Link link) =>
        link.Scheme == Plain ? [.. link.Data]
        : protector is not null && link.Scheme == protector.Scheme ? protector.Unprotect(link.Data)
        : null;

    // A plain row written while the protector failed (a locked or starting keyring) is sealed once it works: one rewrite per
    // run, tried when a lookup finds such a row. Write seals every plain row. Called under the lock.
    private void ResealPlain(List<Link> links, Link found)
    {
        if (resealed || legacy || protector is null || found.Scheme != Plain)
        {
            return;
        }

        var at = now();
        if (resealAsked is { } asked && at - asked is var since && since >= TimeSpan.Zero && since < TimeSpan.FromSeconds(10))
        {
            return;
        }

        resealAsked = at;
        if (protector.Protect(found.Data) is null)
        {
            return;
        }

        resealed = true;
        try
        {
            Write(links);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The plain pairing keys at {path} could not be protected: {e.Message}");
        }
    }

    // A plain key protected, when there is a protector; unchanged when there is none, or it is already protected.
    // A key the protector refuses stays plain, as it was before this build, and that is logged once.
    private Link Seal(Link link)
    {
        if (protector is null || link.Scheme != Plain)
        {
            return link;
        }

        if (protector.Protect(link.Data) is { } data)
        {
            return link with { Scheme = protector.Scheme, Data = data };
        }

        if (!protectFailedLogged)
        {
            protectFailedLogged = true;
            Log.Write($"A pairing key could not be protected with {protector.Scheme}, so the keys stay unprotected for now");
        }

        return link;
    }

    /// <summary>Deletes <paramref name="file"/> or, failing that, empties it; false, logged, when neither worked.</summary>
    private static bool Clear(string file)
    {
        try
        {
            File.Delete(file);
            return true;
        }
        catch (DirectoryNotFoundException)
        {
            // Nothing was ever paired.
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            try
            {
                File.WriteAllText(file, "");
                Log.Write($"The paired phones' file could not be deleted at {file} and was emptied instead: {e.Message}");
                return true;
            }
            catch (Exception emptyError) when (emptyError is IOException or UnauthorizedAccessException)
            {
                Log.Write($"The paired phones could not be forgotten at {file}: {e.Message}");
                return false;
            }
        }
    }

    /// <summary>Writes <paramref name="links"/> over the file this run uses, whole. Throws what the write threw. Called under the lock.</summary>
    private void Write(List<Link> links)
    {
        if (legacy)
        {
            PrivateStorage.Replace(legacyPath, temp => File.WriteAllLines(
                temp,
                links.Select(link => $"{link.Id}\t{Convert.ToBase64String(link.Data)}\t{link.Name}")));
            return;
        }

        var sealedLinks = links.ConvertAll(Seal);
        PrivateStorage.Replace(path, temp => File.WriteAllLines(temp, sealedLinks.Select(Format)));
    }

    private static string Format(Link link) =>
        string.Join('\t', link.Id, link.Scheme, Convert.ToBase64String(link.Data), link.DeviceId, link.Added.ToString(CultureInfo.InvariantCulture), link.Name);

    /// <summary>
    /// Moves 5.2.9's <c>paired-links.txt</c> into <see cref="FileName"/>, once per run, losing nothing: the old file
    /// is read, the new one written and read back, and only when every pairing reads back the same is the old file
    /// removed. Any failure leaves this run on the old file (<c>legacy</c>), logged once, and the next start tries again.
    /// An old file that cannot be read, or holds a line 5.2.9 would not have written, is left for <c>legacy</c> to
    /// refuse every phone as 5.2.9 did. Called under the lock.
    /// </summary>
    private void Migrate()
    {
        migrated = true;
        string text;
        try
        {
            text = File.ReadAllText(legacyPath);
        }
        catch (Exception e) when (e is FileNotFoundException or DirectoryNotFoundException)
        {
            return;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The paired phones at {legacyPath} could not be read to move them: {e.Message}");
            legacy = true;
            return;
        }

        if (!TryParseAll(text, ParseLegacy, out var old))
        {
            legacy = true;
            return;
        }

        // A new file already there means 5.2.9 ran after this build (a downgrade and back): the pairings made here are
        // kept, and for a phone in both the old file's line wins, as it is the newer.
        List<Link> kept = [];
        string? before = null;
        if (File.Exists(path))
        {
            string current;
            try
            {
                current = File.ReadAllText(path);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"The paired phones at {path} could not be read to add {legacyPath} to them: {e.Message}");
                newFileBroken = true;
                return;
            }

            if (!TryParseAll(current, Parse, out kept))
            {
                newFileBroken = true;
                return;
            }

            before = current;
            kept.RemoveAll(link => Find(old, link.Id) is not null);
        }

        var stamp = now().ToUnixTimeSeconds();
        // A key the protector refuses (no keyring answering) moves over plain, as the old file held it, and Seal logged it;
        // Write protects it the next time the file is written and the protector works.
        var moved = old.ConvertAll(link => Seal(new Link(link.Id, Plain, [.. link.Data], "", stamp, link.Name)));

        var written = false;
        try
        {
            // Rows kept from the new file are sealed too: one written plain while the keyring was down is not left so.
            var all = kept.ConvertAll(Seal).Concat(moved).ToList();
            PrivateStorage.Replace(path, temp => File.WriteAllLines(temp, all.Select(Format)));
            written = true;
            if (!TryParseAll(File.ReadAllText(path), Parse, out var back) || back.Count != all.Count || !SameKeys(old, back))
            {
                Log.Write($"The paired phones did not read back the same from {path}, so they stay in {legacyPath} for now");
                Undo(before);
                legacy = true;
                return;
            }

            File.Delete(legacyPath);
            Log.Write($"Moved {old.Count} paired phone(s) from {legacyPath} to {path}");
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // Not deleted means it is still the truth: Forget must reach it, or the next start would move a forgotten
            // phone back in.
            Log.Write($"The paired phones could not be moved from {legacyPath} to {path}, so they stay there for now: {e.Message}");
            if (written)
            {
                Undo(before);
            }

            legacy = true;
        }
    }

    // Takes idHex out of pairings.txt while this run is on the old file. True when it is gone from there or the file is
    // absent; false, logged, when the file could not be read or rewritten. Called under the lock.
    private bool RemoveFromNewFile(string idHex)
    {
        try
        {
            if (!File.Exists(path))
            {
                return true;
            }

            if (!TryParseAll(File.ReadAllText(path), Parse, out var links))
            {
                Log.Write($"The paired phones at {path} could not be read to forget one");
                return false;
            }

            var rest = links.Where(link => !string.Equals(link.Id, idHex, StringComparison.OrdinalIgnoreCase)).ToList();
            if (rest.Count == links.Count)
            {
                return true;
            }

            if (rest.Count == 0)
            {
                File.Delete(path);
            }
            else
            {
                PrivateStorage.Replace(path, temp => File.WriteAllLines(temp, rest.ConvertAll(Seal).Select(Format)));
            }

            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"A paired phone could not be forgotten at {path}: {e.Message}");
            return false;
        }
    }

    // Puts the new file back as it was before a move that did not finish: legacy mode only keeps the old file current, so
    // a half-moved new file would bring a phone forgotten meanwhile back at the next start.
    private void Undo(string? before)
    {
        try
        {
            if (before is null)
            {
                File.Delete(path);
            }
            else
            {
                PrivateStorage.Replace(path, temp => File.WriteAllText(temp, before));
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The paired phones at {path} could not be put back after a move that did not finish: {e.Message}");
        }
    }

    // Every old pairing, read back from the new file, is there and opens to the same key under the same name.
    private bool SameKeys(List<Link> old, List<Link> back) =>
        old.TrueForAll(before => Find(back, before.Id) is { } after
            && after.Name == before.Name
            && Open(after) is { } key
            && key.AsSpan().SequenceEqual(before.Data));

    /// <summary>
    /// False when the file is there and cannot be read, holds a line this class would not have written, or a Forget
    /// failed; the caller refuses. An absent or blank file is no phone paired. Called under the lock.
    /// </summary>
    private bool TryRead(out List<Link> links)
    {
        links = [];
        if (forgetFailed)
        {
            return false;
        }

        if (!migrated)
        {
            Migrate();
        }

        if (newFileBroken)
        {
            Log.Write($"The paired phones in {path} could not be read, so every network phone is refused until they are forgotten");
            return false;
        }

        var file = CurrentPath;
        string text;
        try
        {
            text = File.ReadAllText(file);
        }
        catch (Exception e) when (e is FileNotFoundException or DirectoryNotFoundException)
        {
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The paired phones could not be read from {file}, so every network phone is refused: {e.Message}");
            return false;
        }

        if (!TryParseAll(text, legacy ? ParseLegacy : Parse, out links))
        {
            // The line itself is never logged: it holds a key.
            Log.Write($"The paired phones in {file} are not in a form Edgepad writes, so every network phone is refused until they are forgotten");
            return false;
        }

        return true;
    }

    private static bool TryParseAll(string text, Func<string, Link?> parse, out List<Link> links)
    {
        links = [];
        foreach (var line in text.Split(LineBreaks, StringSplitOptions.RemoveEmptyEntries))
        {
            if (parse(line) is not { } link)
            {
                links = [];
                return false;
            }

            links.Add(link);
        }

        return true;
    }

    private static bool IsId(string text) => text.Length == 32 && text.All(char.IsAsciiHexDigit);

    private static byte[]? Base64(string text)
    {
        try
        {
            return Convert.FromBase64String(text);
        }
        catch (FormatException)
        {
            return null;
        }
    }

    // idHex TAB scheme TAB base64 TAB deviceId TAB added TAB name. A scheme this build does not know is kept, so a
    // newer build's pairings survive a rewrite here; its key just does not open.
    private static Link? Parse(string line)
    {
        var parts = line.Split('\t', 6);
        if (parts.Length != 6
            || !IsId(parts[0])
            || parts[1].Length == 0
            || !parts[1].All(char.IsAsciiLetterOrDigit)
            || Base64(parts[2]) is not { } data
            || (parts[3].Length > 0 && !IsDeviceId(parts[3]))
            || !long.TryParse(parts[4], NumberStyles.None, CultureInfo.InvariantCulture, out var added)

            // Past 9999-12-31 DateTimeOffset.FromUnixTimeSeconds throws, and the sweep would on every start.
            || added > 253402300799
            || (parts[1] == Plain && data.Length != KeyLength))
        {
            return null;
        }

        return new Link(parts[0], parts[1], data, parts[3], added, PhoneLabel.Clean(parts[5]));
    }

    // 5.2.9's idHex TAB base64(key) TAB name.
    private static Link? ParseLegacy(string line)
    {
        var parts = line.Split('\t', 3);
        return parts.Length == 3 && IsId(parts[0]) && Base64(parts[1]) is { Length: KeyLength } key
            ? new Link(parts[0], Plain, key, "", 0, PhoneLabel.Clean(parts[2]))
            : null;
    }

    /// <summary>One pairing as stored: <see cref="Data"/> is the key in <see cref="Scheme"/>'s form; <see cref="Added"/> 0 is not known.</summary>
    private sealed record Link(string Id, string Scheme, byte[] Data, string DeviceId, long Added, string Name);
}
