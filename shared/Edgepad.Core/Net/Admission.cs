using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>
/// Who is connected, who is waiting to be, and who was just taken over from: the hand-off rules both laptops serve
/// phones by, kept apart from any transport so they can be tested. One phone
/// at a time. A new connection is a candidate beside the connected phone and leaves it alone until the handshake
/// has passed trust and the PIN; only then does it replace the old one, because after a dropped link the phone
/// reconnects before the old socket has noticed it is dead. The phone it took over from is refused for 30 s, so
/// two trusted phones cannot go on taking the laptop from each other.
///
/// With <see cref="TakesGuest"/> on, a second phone does not take over: it is admitted beside the connected one as
/// the guest, player 2, which may drive a gamepad and nothing else (see <c>GuestGate</c>). Off, the default,
/// nothing above changes. Once the connected phone has left, or has been lost for 30 s, a guest is told the place is
/// free (<see cref="MayPromote"/>) and connects again as the connected phone, through the whole handshake.
///
/// A phone <see cref="PlayerTwoOnly"/> names is never the connected phone, whoever else is here: it is the guest or
/// it is refused.
///
/// It only decides. Ending a session is the caller's, outside this class's lock, because a session's own exit
/// comes back here through <see cref="Ended"/>.
/// </summary>
internal sealed class Admission<T>(Func<long>? clock = null)
    where T : class
{
    /// <summary>
    /// How long the phone another one took over from is refused. It outlasts the phone's own automatic retries
    /// (10 attempts, 2 s apart), so the displaced phone stops by itself instead of taking the laptop back.
    /// </summary>
    private static readonly TimeSpan QuietAfterHandOff = TimeSpan.FromSeconds(30);

    private readonly Lock gate = new();

    // Milliseconds, from a clock that only moves forward; a test hands in its own.
    private readonly Func<long> now = clock ?? (() => Environment.TickCount64);

    // Connections not yet admitted, with their phone's address. They touch nothing of the connected phone.
    private readonly Dictionary<T, string> candidates = new(ReferenceEqualityComparer.Instance);

    // Every phone a different one took over from, and until when it is refused. One per address, not just the
    // last: with a single record three trusted phones could still take the laptop round in a circle. Expired
    // entries are pruned on every use, so it cannot grow.
    private readonly Dictionary<string, long> handedOff = new(StringComparer.OrdinalIgnoreCase);

    // The guest that was switched off with the first phone still here, refused until the time given: its own retries
    // would otherwise make it the connected phone and lock the first one out. Pruned as handedOff is.
    private readonly Dictionary<string, long> held = new(StringComparer.OrdinalIgnoreCase);

    // The last guest to end, and until when it may come back as the guest while the first phone's place is kept: after a
    // sleep or a Wi-Fi loss of both, player 2 returning first must not become player 1.
    private string? lostGuest;
    private long lostGuestUntil;

    // Until when the first phone's place is kept for it after its link was only lost; past once it left on purpose.
    private long keptUntil;

    private T? current;
    private string? currentAddress;
    private T? guest;
    private string? guestAddress;
    private bool closed;

    // Owner dialogs that change security (HoldOff/Resume), and the clock reading before which everything is
    // refused after a HangUp; separate, so that ending one cannot end the other. A count rather than a flag: with
    // two dialogs open, closing the first must not let a phone in while the second is still on screen, where a
    // connected phone could answer it.
    private int holds;
    private long refuseUntil;

    /// <summary>Whether a second phone joins as the guest instead of replacing the first: the owner's switch.</summary>
    public Func<bool> TakesGuest { get; set; } = () => false;

    /// <summary>Whether this phone may only ever be the guest: the owner's mark on it in the trust file.</summary>
    public Func<string, bool> PlayerTwoOnly { get; set; } = _ => false;

    /// <summary>
    /// The rules of this laptop: the owner's switch and the trust file's marks, and the other way round, what a phone
    /// trusted now would be. <paramref name="end"/> ends a connected phone's session once it is marked.
    /// </summary>
    public static Admission<T> For(TrustStore trust, Func<bool> takesGuest, Action<T> end)
    {
        var admission = new Admission<T> { TakesGuest = takesGuest, PlayerTwoOnly = trust.IsPlayerTwoOnly };
        trust.JoinsAsPlayerTwo = admission.JoinsAsPlayerTwo;
        trust.Restricted = address =>
        {
            if (admission.Primary(address) is { } session)
            {
                end(session);
            }
        };
        return admission;
    }

    /// <summary>
    /// Whether a phone trusted now would be player 2 only: the switch is on and a different phone is the connected one.
    /// Null stands for a phone not known yet.
    /// </summary>
    public bool JoinsAsPlayerTwo(string? address)
    {
        lock (gate)
        {
            return current is not null && !(address is not null && Same(currentAddress, address)) && TakesGuest();
        }
    }

    /// <summary>Whether <paramref name="session"/> was admitted as the guest.</summary>
    public bool IsGuest(T session)
    {
        lock (gate)
        {
            return ReferenceEquals(guest, session);
        }
    }

    /// <summary>
    /// Whether <paramref name="session"/>, the guest, can now be the connected phone by connecting again: there is none,
    /// and none is in its 30 s. Never a phone marked player 2 only. It changes nothing.
    /// </summary>
    public bool MayPromote(T session)
    {
        lock (gate)
        {
            return ReferenceEquals(guest, session) && current is null && !closed && !Refusing()
                && now() >= keptUntil && !PlayerTwoOnly(guestAddress!);
        }
    }

    /// <summary>
    /// The guest, for the caller to end because the switch was turned off; null with none. Its place is freed only
    /// when it has ended (<see cref="Ended"/>), so a HangUp or a quit in between still reaches it. While the first
    /// phone is here, the guest's address is refused for 30 s.
    /// </summary>
    public T? GuestToEnd()
    {
        lock (gate)
        {
            if (guest is not null && current is not null)
            {
                held[guestAddress!] = now() + (long)QuietAfterHandOff.TotalMilliseconds;
            }

            return guest;
        }
    }

    /// <summary>The guest's address, or null with no guest.</summary>
    public string? GuestAddress
    {
        get
        {
            lock (gate)
            {
                return guestAddress;
            }
        }
    }

    /// <summary>The connected phone's address, or null.</summary>
    public string? CurrentAddress
    {
        get
        {
            lock (gate)
            {
                return currentAddress;
            }
        }
    }

    /// <summary>
    /// The connected phone's session if <paramref name="address"/> is its phone, else null: what a transfer or media
    /// socket may attach to. Never the guest, and never anything while no phone is connected.
    /// </summary>
    public T? Primary(string address)
    {
        lock (gate)
        {
            return current is not null && Same(currentAddress, address) ? current : null;
        }
    }

    /// <summary>Whether a hold or a quiet period refuses every new connection right now; no pairing may start then.</summary>
    public bool IsRefusing
    {
        get
        {
            lock (gate)
            {
                return Refusing();
            }
        }
    }

    /// <summary>
    /// Why a new connection from <paramref name="address"/> is turned away before it costs a thread, or null when
    /// it may become a candidate.
    /// </summary>
    public string? Refusal(string address)
    {
        lock (gate)
        {
            if (closed)
            {
                return $"Refused {address}: Edgepad is quitting";
            }

            if (Refusing())
            {
                return $"Refused {address}: the owner is changing security settings, or this laptop is forgetting its phones or just forgot them";
            }

            if (Held(address))
            {
                return $"Refused {address}: {SwitchedOff}";
            }

            if (PlayerTwoOnly(address))
            {
                return GuestRefusal(address) is { } why ? $"Refused {address}: {why}" : null;
            }

            return HandedOff(address) && !JoinsBeside(address) ? $"Refused {address}: {TookOver}" : null;
        }
    }

    /// <summary>
    /// Registers a candidate. False once <see cref="Close"/> ran, or while a hold or quiet period refuses everyone;
    /// the caller then ends it. Checked again here and not only in <see cref="Refusal"/>: a hold that starts
    /// between the two ends every session it can see, and this one is not a candidate yet, so it would otherwise
    /// be added afterwards and ask its trust question over the owner's security dialog.
    /// </summary>
    public bool AddCandidate(T session, string address)
    {
        lock (gate)
        {
            if (closed || Refusing())
            {
                return false;
            }

            candidates[session] = address;
            return true;
        }
    }

    /// <summary>
    /// The handshake's word that <paramref name="session"/> passed trust and the PIN. True makes it the connected
    /// phone; <paramref name="replaced"/> then holds every session it displaced, each for the caller to end. False when it
    /// is no longer a candidate (ended meanwhile, or Edgepad is quitting), or when its phone was just switched off as
    /// player 2 or itself just taken
    /// over from: checked again here and not only at accept, because a connection the displaced phone opened just
    /// before would otherwise be admitted now and take the laptop back. <paramref name="refusal"/> says which.
    /// <para>
    /// With <see cref="TakesGuest"/> on and another phone connected, or a guest that dropped under 30 s ago, true makes it the guest instead
    /// (<see cref="IsGuest"/>), and <paramref name="replaced"/> holds only an older session of that same guest. A second
    /// guest is refused. The guest takes over from nobody, so no phone is refused for 30 s on its account.
    /// </para>
    /// </summary>
    public bool Admit(T session, out List<T> replaced, out string refusal)
    {
        replaced = [];
        lock (gate)
        {
            if (closed || Refusing() || !candidates.Remove(session, out var address))
            {
                refusal = "it stopped being a candidate: Edgepad is quitting, the owner is changing security settings, or the connection ended meanwhile";
                return false;
            }

            if (Held(address))
            {
                refusal = SwitchedOff;
                return false;
            }

            var marked = PlayerTwoOnly(address);
            if (marked && GuestRefusal(address) is { } why)
            {
                refusal = why;
                return false;
            }

            // A phone just taken over from may still join beside the first one, as player 2.
            var beside = JoinsBeside(address);
            if (HandedOff(address) && !beside && !marked)
            {
                refusal = TookOver;
                return false;
            }

            // The same address is the phone replacing its own stale link after a drop, not a hand-off.
            var another = current is not null && !Same(currentAddress, address);
            var stays = current is null && TakesGuest() && StaysGuest(address);
            if (marked || beside || stays)
            {
                if (guest is not null && !Same(guestAddress, address))
                {
                    refusal = AlreadyPlayerTwo;
                    return false;
                }

                // Its own session from before it was marked: ended, never left as the connected phone's.
                if (current is not null && Same(currentAddress, address))
                {
                    replaced.Add(current);
                }

                if (guest is not null)
                {
                    replaced.Add(guest);
                }

                guest = session;
                guestAddress = address;
                refusal = "";
                return true;
            }

            if (another)
            {
                handedOff[currentAddress!] = now() + (long)QuietAfterHandOff.TotalMilliseconds;
            }

            if (current is not null)
            {
                replaced.Add(current);
            }

            // The guest's phone coming back with no first phone connected, or with the switch off, stops being the
            // guest. Its old session is handed back too, beside the first phone's: a session dropped from here and not
            // ended would stay alive where no HangUp, HoldOff or forget could reach it.
            if (guest is not null && Same(guestAddress, address))
            {
                replaced.Add(guest);
                guest = null;
                guestAddress = null;
            }

            if (Same(lostGuest, address))
            {
                lostGuest = null;
            }

            current = session;
            currentAddress = address;
            refusal = "";
            return true;
        }
    }

    /// <summary>
    /// A session ended, by itself or by the caller. True when it was the connected phone. <paramref name="lost"/> is false
    /// when that phone left on purpose, or this laptop hung up on it; only a lost one has its place kept for 30 s. While it
    /// is kept, a guest that ended under 30 s ago comes back as the guest, however it left.
    /// </summary>
    public bool Ended(T session, bool lost = true)
    {
        lock (gate)
        {
            candidates.Remove(session);
            if (ReferenceEquals(guest, session))
            {
                lostGuest = guestAddress;
                lostGuestUntil = now() + (long)QuietAfterHandOff.TotalMilliseconds;
                guest = null;
                guestAddress = null;
                return false;
            }

            if (!ReferenceEquals(current, session))
            {
                return false;
            }

            keptUntil = lost ? now() + (long)QuietAfterHandOff.TotalMilliseconds : 0;
            current = null;
            currentAddress = null;
            return true;
        }
    }

    /// <summary>Every live session, the connected phone's, the guest's and each candidate's, whose phone is <paramref name="address"/>.</summary>
    public List<T> Sessions(string address)
    {
        lock (gate)
        {
            List<T> found = [.. candidates.Where(c => Same(c.Value, address)).Select(c => c.Key)];
            if (current is not null && Same(currentAddress, address))
            {
                found.Add(current);
            }

            if (guest is not null && Same(guestAddress, address))
            {
                found.Add(guest);
            }

            return found;
        }
    }

    /// <summary>
    /// Refuses every new connection until <see cref="Resume"/>, and hands back the connected phone and every
    /// candidate for the caller to end. A connected phone is a keyboard: it could answer the owner's dialog.
    /// </summary>
    public List<T> HoldOff()
    {
        lock (gate)
        {
            holds++;
            return TakeSessions();
        }
    }

    /// <summary>Ends one <see cref="HoldOff"/>; a quiet period started by <see cref="HangUp"/> runs on.</summary>
    public void Resume()
    {
        lock (gate)
        {
            holds = Math.Max(0, holds - 1);
        }
    }

    /// <summary>
    /// Refuses every new connection for <paramref name="quiet"/> (never shortening one already running) and hands
    /// back everyone live, for the caller to end.
    /// </summary>
    public List<T> HangUp(TimeSpan quiet)
    {
        lock (gate)
        {
            refuseUntil = Math.Max(refuseUntil, now() + (long)quiet.TotalMilliseconds);
            return TakeSessions();
        }
    }

    /// <summary>Stops admitting anyone, for good, and hands back every live session for the caller to end.</summary>
    public List<T> Close()
    {
        lock (gate)
        {
            closed = true;
            return TakeSessions();
        }
    }

    /// <summary>
    /// The connected phone, the guest and every candidate, who stop being candidates, so a trust question answered
    /// after this cannot admit one. Called under the lock.
    /// </summary>
    private List<T> TakeSessions()
    {
        List<T> all = [.. candidates.Keys];
        candidates.Clear();
        if (current is not null)
        {
            all.Add(current);
        }

        if (guest is not null)
        {
            all.Add(guest);
        }

        return all;
    }

    private static bool Same(string? one, string other) => string.Equals(one, other, StringComparison.OrdinalIgnoreCase);

    /// <summary>Whether new connections are being refused, by a hold or a quiet period. Called under the lock.</summary>
    private bool Refusing() => holds > 0 || now() < refuseUntil;

    private const string AlreadyPlayerTwo = "another phone is already player 2";

    /// <summary>Why a phone that may only be player 2 cannot be it now, or null. Called under the lock.</summary>
    private string? GuestRefusal(string address) =>
        !TakesGuest() ? "it may only be player 2, and the second player switch is off"
        : guest is not null && !Same(guestAddress, address) ? AlreadyPlayerTwo
        : null;

    private static string TookOver =>
        $"another phone took over this laptop less than {(int)QuietAfterHandOff.TotalSeconds} seconds ago";

    private const string SwitchedOff = "player 2 was switched off less than 30 seconds ago";

    /// <summary>Whether <paramref name="address"/> would be player 2 beside the phone connected now. Called under the lock.</summary>
    private bool JoinsBeside(string address) => current is not null && !Same(currentAddress, address) && TakesGuest();

    /// <summary>
    /// Whether <paramref name="address"/>, with no phone connected, is still player 2: the first phone's place is kept,
    /// and its session is in the guest's place or it is the guest that ended under 30 s ago. Called under the lock.
    /// </summary>
    private bool StaysGuest(string address) =>
        now() < keptUntil
        && (guest is not null ? Same(guestAddress, address) : Same(lostGuest, address) && now() < lostGuestUntil);

    /// <summary>Whether <paramref name="address"/> was just taken over from. Called under the lock.</summary>
    private bool HandedOff(string address) => Within(handedOff, address);

    /// <summary>Whether <paramref name="address"/> is the guest just switched off. Called under the lock.</summary>
    private bool Held(string address) => Within(held, address);

    private bool Within(Dictionary<string, long> refused, string address)
    {
        var time = now();
        foreach (var (phone, until) in refused.ToList())
        {
            if (time >= until)
            {
                refused.Remove(phone);
            }
        }

        return refused.ContainsKey(address);
    }
}
