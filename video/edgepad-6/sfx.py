"""CI only: the sound effects of each cut, made by earshot and laid at the voice's word times.

Usage: python sfx.py <script-id>...   (every scripts/*.cues.json when none are given)

Step 1 renders every request in the CUES table once (`earshot make ... --seed 0`, cached in out/sfx/<id>.wav); the
whoosh (a glide from A3 up to A4, 440 Hz, not retuned to sound.json's key), record scratch, glitch, thump, thud, boom,
low-pulse, mallet, ding, inhale, riser, fall, chirp, pings, glitter and swish are synthesised here. Step 2 reads
out/<id>/timing.json (voice.py) and scripts/<id>.cues.json and lays each cue into one stereo 44.1 kHz buffer, written
to out/<id>/sfx.mp3 at the cut's exact length. Needs numpy, ffmpeg and the `earshot` CLI on PATH.

scripts/<id>.cues.json is the one list of hits for picture and sound, one per line, in film order:
  {"id": "row-tick", "line": 7, "word": "port", "n": 1, "off": 0.0, "snap": 0.5, "gain": 0.0, "repeat": 1, "every": 0.0}
  {"id": "land", "name": "title", "beat": 12.5}      {"name": "answer", "beat": 14, "silent": true}
  id      a cue id from CUES or SYNTH below (not needed when silent)
  name    a unique key; the composition reads the time as TIMING.hits[name]
  beat    beats from the cut's first beat (.5 an eighth, .25 a sixteenth), on timing.json's grid; or else
  line    1-based line of the script; word  the nth (n, default 1) spoken word starting with these letters (letters and
          digits only, lowercased); no word means the line's start
  off     seconds added to that time; snap  move it to the nearest multiple of this many beats
  silent  keep the hit for the picture, make no sound
  gain    dB added to the cue; repeat/every  that many copies, `every` seconds apart (at most 12 per second)
  semi    semitones added to the sound (resampled: up is higher and shorter)

Each take is placed so that its loudest attack, not its file start, falls on the hit. The hit times go into
timing.json / timing.js as hits {name: seconds} and sounds [{t, grid}].

Rules (motion-sound/SKILL.md): the finished stem never peaks above -6 dBFS (soft limit); a cue with neither `beat` nor
`snap` does not land within 80 ms of a word's start (it is moved later, at most 250 ms), except keys; every effect ducks
6 dB while the voice speaks, again except keys. Nothing here is random: the same seed gives the same takes.

       python sfx.py --selftest
       python sfx.py --preview <file.wav>   (every synthesised sound, one every 1.5 s; no earshot or ffmpeg)
"""
import json
import pathlib
import re
import subprocess
import sys
import wave

import numpy as np

HERE = pathlib.Path(__file__).parent
SR = 44100
PIN = "7a7f7c5c70d4a763a1eca4b3666af7c77e313f97"  # the earshot commit the job installs (motion-sound/SKILL.md)

# The cue table: id -> (request, earshot options).
CUES = {
    "key-type": ("typing on a mechanical keyboard, single keystroke", ["--n", "6", "--lufs", "-30"]),
    "row-tick": ("a tiny dry click", ["--lufs", "-30", "--events", "1"]),
    "land": ("a soft thump when a card settles, small", ["--lufs", "-28"]),
    "shutter": ("a camera shutter", ["--sound", "camera/shutter", "--lufs", "-22"]),
    "sweep": ("a light whoosh through the air", ["--sound", "whoosh/sweep", "--lufs", "-24"]),
    "switch-on": ("a toggle switching on", ["--sound", "toggle/key_down", "--lufs", "-24"]),
    "pop-open": ("a drawer opening softly", ["--lufs", "-24"]),
}
EXEMPT = {"key-type"}  # not ducked under the voice, not moved off a word
DUCK_DB, CLEAR, MOVE_MAX = -6.0, 0.08, 0.25
SNAP_WARN = 0.15
CEILING = 10 ** (-6 / 20)  # -6 dBFS


def say(msg):
    print(msg, flush=True)


def letters(s):
    return re.sub(r"[^a-z0-9]", "", s.lower())


def load(path):
    """A wav as float stereo at SR (ffmpeg converts rate and channels)."""
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", "2", "-ar", str(SR), "-"],
                         capture_output=True, check=True).stdout
    x = np.frombuffer(raw, "<f4").reshape(-1, 2).astype(float)
    return x if len(x) > 1 else silence()


def silence(dur=0.1):
    return np.zeros((int(dur * SR), 2))


def norm(x, peak):
    """Mono x at that peak, as stereo."""
    x = x / np.abs(x).max() * peak
    return np.stack([x, x], 1)


def air(n, lo, hi, seed):
    """Seeded noise between lo and hi Hz, peak 1."""
    spec = np.fft.rfft(np.random.default_rng(seed).standard_normal(n))
    freq = np.fft.rfftfreq(n, 1 / SR)
    x = np.fft.irfft(spec / (1 + (freq / hi) ** 4) / (1 + (lo / np.maximum(freq, 1)) ** 4), n)
    return x / np.abs(x).max()


def shift(x, semi):
    """A stereo take resampled by `semi` semitones: up is higher and shorter."""
    f = 2 ** (semi / 12)
    at = np.arange(int(round(len(x) / f))) * f
    return np.stack([np.interp(at, np.arange(len(x)), x[:, c]) for c in (0, 1)], 1)


def times(dur):
    return np.arange(int(dur * SR)) / SR


def hit(f, drop, dec, click, peak, rise=0.001):
    """A contact: a tone whose pitch drops into place, plus a click. The second harmonic carries it on phone speakers."""
    t = times(6 * dec)
    phase = 2 * np.pi * np.cumsum(f * (1 + drop * np.exp(-t / 0.018))) / SR
    x = (np.sin(phase) + 0.4 * np.sin(2 * phase)) * np.exp(-t / dec)
    x += click * air(len(t), 1500, 6000, 3) * np.exp(-t / 0.002)
    return norm(x * np.minimum(t / rise, 1), peak)


def ring(f, partials, dec, peak):
    """A struck bar or bell: each partial (ratio, amplitude) dies faster the higher it is."""
    t = times(6 * dec)
    return norm(sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-t * r / dec) for r, a in partials), peak)


def swell(x, power, peak):
    """x growing to its end, with an 8 ms fade there, so that its end is the loudest."""
    i = np.arange(len(x))
    end = np.clip((len(x) - i) / (0.008 * SR), 0, 1)
    return norm(x * (i / len(x)) ** power * end, peak)


def lead(dur, lo, hi, peak):
    """Air that swells into the hit."""
    return swell(air(len(times(dur)), lo, hi, 0), 3, peak)


def run(notes, gap, peak):
    """One short bell note per entry, `gap` s apart; the first is the loudest and is what falls on the hit."""
    bell = ring(880, [(1, 1), (2.76, 0.3)], 0.06, 1)
    takes = [shift(bell, note)[:, 0] for note in notes]
    step = int(gap * SR)
    x = np.zeros(max(i * step + len(take) for i, take in enumerate(takes)))
    for i, take in enumerate(takes):
        x[i * step : i * step + len(take)] += take * (0.45 * 0.97**i if i else 1)
    return norm(x, peak)


def fall():
    """A tone gliding from 1400 down to 500 Hz with air, growing until it lands."""
    t = times(0.35)
    phase = 2 * np.pi * np.cumsum(1400 * (500 / 1400) ** (t / 0.35)) / SR
    return swell(np.sin(phase) + 0.2 * air(len(t), 1000, 5000, 4), 2, 0.12)


def chirp():
    """A spring: a tone whose pitch wobbles into place."""
    t = times(0.3)
    freq = 1200 * (1 - 0.6 * np.exp(-t / 0.02) * np.cos(2 * np.pi * 18 * t))
    return norm(np.sin(2 * np.pi * np.cumsum(freq) / SR) * np.exp(-t / 0.05), 0.16)


def swish():
    """A short high brush of air."""
    t = times(0.16)
    return norm(air(len(t), 2500, 9000, 5) * np.sin(np.pi * t / 0.16) ** 2, 0.1)


def whoosh():
    """The whoosh: air and a tone gliding from A3 up to A4 (440 Hz), the hook's first note, which then rings out."""
    glide, dur = 0.3, 0.7
    t = np.arange(int(dur * SR)) / SR
    up = np.minimum(t, glide)
    phase = 220 * up + 220 * up**2 / (2 * glide) + 440 * np.maximum(t - glide, 0)
    env = np.where(t < glide, (t / glide) ** 2, np.exp(-(t - glide) * 9))
    x = (np.sin(2 * np.pi * phase) * 0.5 + air(len(t), 400, 3500, 0) * 0.35) * env
    return norm(x, 0.35)


def scratch():
    """A record scratch: a buzzy tone whose pitch is dragged down, up and down again, with noise."""
    t = np.arange(int(0.45 * SR)) / SR
    freq = np.interp(t, [0, 0.12, 0.2, 0.45], [900, 180, 700, 90])
    phase = 2 * np.pi * np.cumsum(freq) / SR
    x = np.sign(np.sin(phase)) * 0.5 + np.random.default_rng(1).standard_normal(len(t)) * 0.25 * np.abs(np.sin(phase / 2))
    x *= np.minimum(t / 0.005, 1) * np.clip((0.45 - t) / 0.1, 0, 1) * 0.3
    return np.stack([x, x], 1)


def glitch():
    """A digital glitch: short gated bursts of stepped square tones."""
    rng = np.random.default_rng(2)
    n, step = int(0.35 * SR), int(0.025 * SR)
    x = np.zeros(n)
    for a in range(0, n - step, step):
        if rng.random() < 0.7:
            x[a : a + step] = np.sign(np.sin(2 * np.pi * rng.uniform(200, 3000) * np.arange(step) / SR)) * rng.uniform(0.1, 0.25)
    return np.stack([x, x], 1)


# Pitched ones are in A minor pentatonic, like the whoosh's A.
SYNTH = {
    "whoosh": whoosh,
    "scratch": scratch,
    "glitch": glitch,
    "thump": lambda: hit(80, 0.8, 0.035, 0.5, 0.35),
    "thud": lambda: hit(58, 1.0, 0.06, 0.7, 0.42),
    "boom": lambda: hit(45, 1.2, 0.22, 0.4, 0.48),
    "low-pulse": lambda: hit(55, 0.3, 0.12, 0, 0.22, rise=0.03),
    "mallet": lambda: ring(880, [(1, 1), (3.9, 0.3)], 0.035, 0.15),
    "ding": lambda: ring(1760, [(1, 1), (2.76, 0.5), (5.4, 0.25)], 0.25, 0.16),
    "inhale": lambda: lead(0.18, 800, 5000, 0.12),
    "riser": lambda: lead(0.6, 300, 4000, 0.28),
    "fall": fall,
    "chirp": chirp,
    "pings": lambda: run([12, 19, 15, 24, 10, 22, 17, 12, 27, 15, 19, 24], 0.035, 0.14),
    "glitter": lambda: run([0, 3, 5, 7, 10, 12, 15, 17, 19, 22, 24], 0.045, 0.14),
    "swish": swish,
}
LEADS = {"inhale", "riser", "fall"}  # loudest at their end, so attack() makes them end on the hit


def render(cid, sfx):
    """The takes of one cue, from cache or earshot. A request earshot cannot answer becomes silence, with a warning."""
    request, opts = CUES[cid]
    found = lambda: [sfx / f"{cid}.wav"] if (sfx / f"{cid}.wav").exists() else sorted(sfx.glob(f"{cid}_*.wav"))
    if found():
        return [load(p) for p in found()]

    def run(extra):
        for p in found():
            p.unlink()
        try:
            res = subprocess.run(["earshot", "make", request, *extra, "--seed", "0", "-o", str(sfx / f"{cid}.wav")],
                                 capture_output=True, text=True)
        except OSError as err:
            return f"earshot did not start: {err}"
        return res.stdout + res.stderr

    out = run(opts)
    say(f"sfx {cid}: {out.strip().splitlines()[0] if out.strip() else '(no output)'}")
    if "makes no" in out or "not followed" in out or not found():
        also = next((ln for ln in out.splitlines() if ln.startswith("also")), "")
        rest = also.split(":", 1)[1] if also.startswith("also:") else also.split("): ", 1)[-1]
        alt = re.search(r"[a-z0-9]+/[a-z0-9_]+", rest)
        out = ""
        if alt:
            dropped = [o for i, o in enumerate(opts) if o != "--sound" and (i == 0 or opts[i - 1] != "--sound")]
            out = run([*dropped, "--sound", alt.group(0)])
            say(f"sfx {cid} (also {alt.group(0)}): {out.strip().splitlines()[0] if out.strip() else '(no output)'}")
        if not found() or "makes no" in out or "not followed" in out:
            say(f"::warning::sfx {cid}: earshot has no fitting sound, silence used")
            for p in found():
                p.unlink()
            return [silence()]
    return [load(p) for p in found()]


def put(buf, x, t, db=0.0):
    a = int(round(t * SR))
    lo, hi = max(a, 0), min(a + len(x), len(buf))
    if hi > lo:
        buf[lo:hi] += x[lo - a : hi - a] * 10 ** (db / 20)


def on_grid(t, grid, step):
    """The nearest multiple of `step` beats to t."""
    s = step * grid["beat"]
    return grid["offset"] + round((t - grid["offset"]) / s) * s


def attack(x):
    """Seconds into the take where it is loudest over 5 ms: its main attack."""
    win = int(0.005 * SR)
    return int(np.argmax(np.convolve((x**2).sum(1), np.ones(win) / win, "same"))) / SR


def plan(sid, cues, timing):
    """Every cue's hit time: [(cue, seconds, placed on the grid)]."""
    lines, grid = timing["lines"], timing.get("grid")
    starts = np.array([w[1] for ln in lines for w in ln["words"]])

    def when(line, word=None, k=1):
        if not 1 <= line <= len(lines):
            say(f"::warning::sfx {sid}: no line {line}")
            return None
        ln = lines[line - 1]
        if word:
            found = [w for w in ln["words"] if letters(w[0]).startswith(letters(word))]
            if len(found) >= k:
                return found[k - 1][1]
            say(f"::warning::sfx {sid}: line {line} has no word {k} of '{word}'")
        return ln["start"]

    def clear(t):
        moved = t
        while moved - t < MOVE_MAX and np.any(np.abs(starts - moved) < CLEAR):
            moved = starts[np.abs(starts - moved) < CLEAR].max() + CLEAR + 1e-6
        return moved

    out, names = [], set()
    for cue in cues:
        name = cue.get("name")
        if name is not None:
            if name in names:
                raise SystemExit(f"sfx {sid}: two cues are named '{name}'")
            names.add(name)
        if ("beat" in cue or "snap" in cue) and not grid:
            say(f"::warning::sfx {sid}: no beat grid, cue skipped: {json.dumps(cue)}")
            continue
        if "beat" in cue:
            t = grid["offset"] + cue["beat"] * grid["beat"]
        else:
            t = when(cue["line"], cue.get("word"), cue.get("n", 1))
            if t is None:
                continue
        t += cue.get("off", 0.0)
        snapped = "beat" in cue or "snap" in cue
        if "snap" in cue:
            to = on_grid(t, grid, cue["snap"])
            if abs(to - t) > SNAP_WARN:
                say(f"::warning::sfx {sid}: snap moved a cue {to - t:+.2f}s: {json.dumps(cue)}")
            t = to
        if not snapped and not cue.get("silent") and cue.get("id") not in EXEMPT:
            t = clear(t)
        out.append((cue, float(t), snapped))
    return out


def lay(sid, events, takes, n):
    """The two buffers (ducked under the voice, and not), and how many cues made a sound."""
    main, free = np.zeros((n, 2)), np.zeros((n, 2))
    used, count = {}, 0
    for cue, t, _ in events:
        if cue.get("silent"):
            continue
        cid = cue.get("id")
        if cid not in takes:
            say(f"::warning::sfx {sid}: unknown cue {cid}")
            continue
        for r in range(int(cue.get("repeat", 1))):
            at = t + r * max(cue.get("every", 0.0), 1 / 12 if cue.get("repeat", 1) > 1 else 0.0)
            take = takes[cid][used.get(cid, 0) % len(takes[cid])]
            used[cid] = used.get(cid, 0) + 1
            if "semi" in cue:
                take = shift(take, cue["semi"])
            put(free if cid in EXEMPT else main, take, at - attack(take), cue.get("gain", 0.0))
        count += 1
    return main, free, count


def write_wav(path, x):
    """A stereo float buffer as a 16-bit wav."""
    with wave.open(str(path), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((x * 32767).astype("<i2").tobytes())


def preview(path):
    """Every synthesised sound in one wav, one every 1.5 s."""
    step = int(1.5 * SR)
    buf = np.zeros((step * len(SYNTH), 2))
    for i, (cid, make) in enumerate(SYNTH.items()):
        put(buf, make(), i * step / SR)
        say(f"sfx preview: {i * step / SR:5.1f}s {cid}")
    write_wav(path, buf)


def build(sid, takes):
    path = HERE / "out" / sid / "timing.json"
    timing = json.loads(path.read_text(encoding="utf-8"))
    cues = json.loads((HERE / "scripts" / f"{sid}.cues.json").read_text(encoding="utf-8"))
    lines, dur = timing["lines"], timing["duration"]
    n = int(round(dur * SR))
    events = plan(sid, cues, timing)
    main, free, count = lay(sid, events, takes, n)
    timing["hits"] = {cue["name"]: round(t, 3) for cue, t, _ in events if "name" in cue}
    timing["sounds"] = [{"t": round(t, 3), "grid": snapped} for _, t, snapped in events]
    data = json.dumps(timing, indent=1)
    path.write_text(data, encoding="utf-8")
    path.with_suffix(".js").write_text(f"window.TIMING = {data};\n", encoding="utf-8")

    # Every effect but keys sits 6 dB down while the voice speaks, with 80 ms ramps.
    ctl = np.zeros(int(dur * 1000) + 2)
    for ln in [] if timing.get("lead") == "music" else lines:
        ctl[int(max(ln["start"] - 0.05, 0) * 1000) : int((ln["end"] + 0.1) * 1000)] = 1
    ctl = np.convolve(ctl, np.ones(80) / 80, "same")
    duck = np.interp(np.arange(n) / SR, np.arange(len(ctl)) / 1000, 10 ** (DUCK_DB * ctl / 20))
    mix = main * duck[:, None] + free
    mix = CEILING * np.tanh(mix / CEILING)  # a soft ceiling at -6 dBFS
    out = HERE / "out" / sid
    write_wav(out / "sfx.wav", mix)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(out / "sfx.wav"), "-b:a", "192k", str(out / "sfx.mp3")],
                   check=True)
    (out / "sfx.wav").unlink()
    say(f"sfx {sid}: {dur:.1f}s, {count} cues, peak {20 * np.log10(max(np.abs(mix).max(), 1e-9)):.1f} dBFS")


def selftest():
    grid = {"bpm": 120, "beat": 0.5, "offset": 0.1}
    assert abs(on_grid(1.3, grid, 1) - 1.1) < 1e-9 and abs(on_grid(1.3, grid, 0.5) - 1.35) < 1e-9
    timing = {"grid": grid, "lines": [{"start": 1.0, "words": [["Ship", 1.0, 1.3], ["it.", 1.34, 1.5]]}]}
    events = plan("t", [
        {"id": "land", "name": "a", "beat": 2.5},
        {"id": "land", "name": "b", "line": 1, "word": "it", "snap": 0.5},
        {"id": "land", "name": "c", "line": 1},
        {"id": "land", "name": "d", "beat": 1.8},
        {"name": "e", "line": 1, "silent": True},
    ], timing)
    got = {c["name"]: (round(t, 3), g) for c, t, g in events}
    # a beat cue and a snapped cue stay on the grid even on a word; an old-style cue is still moved 80 ms off it
    assert got["a"] == (1.35, True) and got["b"] == (1.35, True) and got["d"] == (1.0, True), got
    assert got["c"] == (1.08, False) and got["e"] == (1.0, False), got
    fake = np.zeros((int(0.3 * SR), 2))
    fake[int(0.08 * SR) : int(0.08 * SR) + 20] = 0.9
    assert abs(attack(fake) - 0.08) < 0.005, attack(fake)
    main, _, count = lay("t", [({"id": "x"}, 1.0, True), ({"name": "s", "silent": True}, 0.5, True)], {"x": [fake]}, SR * 2)
    peak = int(np.argmax(np.abs(main[:, 0]))) / SR
    assert count == 1 and abs(peak - 1.0) < 0.005 and not main[: SR // 2 + 100].any(), (count, peak)
    say(f"sfx selftest: hits {got}")
    say(f"sfx selftest: take attack {attack(fake) * 1000:.0f} ms in, its peak laid at {peak:.3f}s for a hit at 1.000s")
    for cid, make in SYNTH.items():
        x = make()
        at, dur = attack(x), len(x) / SR
        top = np.abs(x).max()
        say(f"sfx selftest: {cid}: {dur:.2f}s, peak {top:.3f}, attack {at * 1000:.0f} ms")
        assert np.isfinite(x).all() and top <= 0.5 + 1e-9, (cid, top)
        assert np.array_equal(x, make()), cid
        if cid in LEADS:
            assert at >= 0.7 * dur, (cid, at, dur)
        elif cid not in ("whoosh", "scratch", "glitch"):
            assert at <= 0.12, (cid, at)
        assert abs(len(shift(x, 12)) - len(x) / 2) <= 1, cid
    main, _, _ = lay("t", [({"id": "x", "semi": 12}, 1.0, True)], {"x": [fake]}, SR * 2)
    peak = int(np.argmax(np.abs(main[:, 0]))) / SR
    assert abs(peak - 1.0) < 0.005, peak
    say(f"sfx selftest: semi 12, peak laid at {peak:.3f}s for a hit at 1.000s")


def main():
    if sys.argv[1:] == ["--selftest"]:
        return selftest()
    if sys.argv[1:2] == ["--preview"] and len(sys.argv) == 3:
        return preview(sys.argv[2])
    ids = sys.argv[1:] or sorted(p.name[: -len(".cues.json")] for p in (HERE / "scripts").glob("*.cues.json"))
    sfx = HERE / "out" / "sfx"
    sfx.mkdir(parents=True, exist_ok=True)
    say(f"earshot pinned at {PIN}")
    takes = {cid: render(cid, sfx) for cid in CUES}
    takes.update({cid: [make()] for cid, make in SYNTH.items()})
    for sid in ids:
        build(sid, takes)


if __name__ == "__main__":
    main()
