"""CI only: the music bed of each cut: a bundled library track, or an original synth bed when no track is given.

Usage: python music.py <script-id>... [--track <file> [--align-drop <seconds>]]   (all scripts when no id is given)
       python music.py --analyze <file>...    (print tempo and drop)
       python music.py --selftest

Every library or synth bed writes grid {bpm, beat, offset} into timing.json / timing.js (beat in seconds, offset the
time of the cut's beat 0). A "music" lead script (no narration) gets the bed at -14 LUFS with no ducking.

Under a voice every bed, library or synth, is set so that the voice sits OVER_BED dB above it while it speaks.

Library mode (--track, or sound.json "track"): the track is offset so its drop lands on --align-drop (default: the
start of the script's "turn_line"), trimmed to the cut, faded out, ducked 8 dB under speech and set under the voice.
Long form (sound.json "chapter_tracks"): one track per chapter instead; see chaptered().
Beat times go to out/<id>/beats.json and into timing.json / timing.js. The rest below describes the synth bed.

Reads out/<id>/timing.json (voice.py) and sound.json, and writes out/<id>/music.mp3 at the cut's exact length.
sound.json:
  key     "<note> minor", e.g. "F# minor" (minor only; the progression is i, VI, III, VII, two bars each)
  bpm     tempo (default 120; voice.py snaps chapter starts to its beats)
  motif   four semitone offsets above the tonic: the hook's notes (default [3, 7, 10, 5]: A C# E, then B in F# minor)
  energy  {"<script id>": [0 to 1 per chapter]}; a chapter's "energy" in the script is the fallback (default 0.6)
  seed    random seed (default 11); the same seed gives the same track
Chapters start on the beat, so a riser leads into each one and a low hit lands on it, and the bed dips under every
spoken line. The motif is stated at the start of the second chapter, varied at the start of each later high-energy
chapter, and resolved on the tonic at the last line. Needs numpy and ffmpeg.
"""
import functools
import json
import pathlib
import re
import subprocess
import sys
import wave

import numpy as np

HERE = pathlib.Path(__file__).parent
SR = 44100
SOUND = json.loads((HERE / "sound.json").read_text(encoding="utf-8")) if (HERE / "sound.json").exists() else {}
NOTES = {"c": 0, "d": 2, "e": 4, "f": 5, "g": 7, "a": 9, "b": 11}


def tonic_shift(key):
    """Semitones from F sharp (the reference key the chords below are written in) to this key's tonic, within -6..5."""
    name, _, mode = key.partition(" ")
    if mode.strip().lower() != "minor":
        raise SystemExit(f'sound.json key "{key}": only minor keys are supported, e.g. "F# minor"')
    pc = NOTES[name[0].lower()] + name[1:].count("#") - name[1:].count("b")
    return (pc - 6 + 6) % 12 - 6


SHIFT = tonic_shift(SOUND.get("key", "F# minor"))
# Two bars each: i, VI, III, VII of the key (written in F sharp minor, moved by SHIFT). The first number is the
# sub-bass root; the rest are the pad voicing.
CHORDS = [tuple(n + SHIFT for n in c) for c in
          [(30, 54, 57, 61, 64), (26, 50, 54, 57, 64), (33, 57, 61, 64, 69), (28, 52, 56, 59, 64)]]
ARP = (0, 1, 2, 3, 2, 3, 1, 2)  # which pad note each sixteenth plays
TONIC = 66 + SHIFT  # F sharp 4 in the reference key
MOTIF = SOUND.get("motif", [3, 7, 10, 5])
assert len(MOTIF) == 4, "sound.json motif: four semitone offsets above the tonic"
# The hook as (beat, MIDI note, length in beats): three notes climbing, then a fourth that decides how it feels.
STATE = tuple((b, TONIC + o, d) for (b, d), o in zip(((0, 0.5), (0.5, 0.5), (1, 0.5), (2, 1.5)), MOTIF))
VARIATIONS = (
    tuple((b, n + 12, d) for b, n, d in STATE),  # an octave up
    (*STATE[:3], (2, STATE[3][1] + 3, 1.5)),  # the last note lifted a minor third: still open
    STATE + ((4, STATE[0][1], 0.5), (4.5, STATE[1][1], 0.5), (5, STATE[2][1], 0.5), (6, TONIC + 12, 1.5)),  # stated twice, the second leaning home
)
RESOLVE = (*STATE[:3], (2, TONIC + 12, 6))  # the same three notes, then the tonic: resolved
DUCK = 0.5  # the bed's gain under speech
OVER_BED = 16  # dB the voice sits above the bed in the lines; beds are written at their final level (volume 1)
MUSIC_LUFS = -14  # with no narration the bed is the mix (the two reference reels measure -14.1 LUFS)
KNEE, CEIL = 0.6, 0.84  # peaks above KNEE are rounded off under CEIL (-1.5 dBFS)

rng = np.random.default_rng(SOUND.get("seed", 11))


def hz(midi):
    return 440.0 * 2 ** ((midi - 69) / 12)


def seconds(dur):
    return np.arange(int(dur * SR)) / SR


def lowpass(x, cut):
    spec = np.fft.rfft(x)
    spec /= 1 + (np.fft.rfftfreq(len(x), 1 / SR) / cut) ** 4
    return np.fft.irfft(spec, len(x))


def tone(freq, t, harmonics, decay=1.0):
    return sum(np.sin(2 * np.pi * freq * n * t) * decay**n / n for n in harmonics)


def pad(notes, dur, detune):
    t = seconds(dur)
    x = sum(tone(hz(n) * (1 + d), t, range(1, 7), 0.8) for n in notes for d in (-detune, detune))
    fade = min(int(0.3 * SR), len(t) // 2)
    env = np.ones(len(t))
    env[:fade] = np.linspace(0, 1, fade)
    env[-fade:] = np.linspace(1, 0, fade)
    return lowpass(x, 1800) * env / len(notes)


def pluck(note, dur=0.3):
    t = seconds(dur)
    return tone(hz(note), t, (1, 2, 3, 4), 0.65) * np.exp(-t * 16)


def lead(note, dur):
    """The hook's voice: two slightly detuned bright tones with a soft attack and a plucky decay."""
    t = seconds(dur + 0.15)
    x = tone(hz(note), t, range(1, 7), 0.8) + tone(hz(note) * 1.004, t, range(1, 7), 0.8)
    env = np.minimum(t / 0.008, 1) * (0.5 + 0.5 * np.exp(-t * 7)) * np.clip((dur + 0.15 - t) / 0.15, 0, 1)
    return lowpass(x, 5500) * env * 0.3


def sub(note, dur):
    t = seconds(dur)
    env = np.minimum(t / 0.01, 1) * np.clip((dur - t) / 0.05, 0, 1)
    return (np.sin(2 * np.pi * hz(note) * t) + 0.3 * np.sin(4 * np.pi * hz(note) * t)) * env


def kick():
    """Tight: a short fast drop and a click, no tail."""
    t = seconds(0.2)
    body = np.sin(2 * np.pi * (52 * t + (140 - 52) / 38 * (1 - np.exp(-38 * t)))) * np.exp(-t * 17)
    return body + noise_hit(0.2, 400, 6000, True) * 0.25


def noise_hit(dur, decay, cut, high=False):
    t = seconds(dur)
    x = rng.standard_normal(len(t))
    low = lowpass(x, cut)
    return (x - low if high else low) * np.exp(-t * decay)


def clap():
    c = noise_hit(0.2, 26, 3000, True)
    lag = int(0.011 * SR)
    return c + np.concatenate([np.zeros(lag), c[:-lag]]) * 0.7


def riser(dur):
    """Air and a rising tone that ends near A4, as the chapter lands."""
    t = seconds(dur)
    ramp = (t / dur) ** 2.5
    air = lowpass(rng.standard_normal(len(t)), 6000) * ramp
    return air + np.sin(2 * np.pi * (220 * t + 220 * t**3 / (3 * dur**2))) * ramp * 0.3


def impact():
    t = seconds(1.4)
    return np.sin(2 * np.pi * (36 * t + 9 / 3.4 * (1 - np.exp(-3.4 * t)))) * np.exp(-t * 3.4)


def reverb(x, seconds_long=1.6):
    n = int(seconds_long * SR)
    ir = rng.standard_normal(n) * np.exp(-np.arange(n) / SR * 4.5)
    size = len(x) + n
    wet = np.fft.irfft(np.fft.rfft(x, size) * np.fft.rfft(ir, size), size)[: len(x)]
    return wet / (np.abs(wet).max() + 1e-9) * np.abs(x).max()


def put(buf, sig, at, gain=1.0):
    i = int(at * SR)
    if 0 <= i < len(buf):
        n = min(len(sig), len(buf) - i)
        buf[i : i + n] += sig[:n] * gain


def compose(sid):
    timing = json.loads((HERE / "out" / sid / "timing.json").read_text(encoding="utf-8"))
    script = json.loads((HERE / "scripts" / f"{sid}.json").read_text(encoding="utf-8"))
    solo = script.get("lead") == "music"
    energies = SOUND.get("energy", {}).get(sid) or [c.get("energy", 0.6) for c in script.get("chapters", [{}])]
    starts = [c["start"] for c in timing["chapters"]]
    dur, beat = timing["duration"], 60.0 / timing["bpm"]
    bar = beat * 4
    size = int(dur * SR) + 1
    # Stems: left and right pads, the pumped plucks and sub, the steady top, and the hits that go through the reverb.
    pad_l, pad_r, arp_l, arp_r, low, subs, top, fx = (np.zeros(size) for _ in range(8))
    last = timing["lines"][-1]
    # after the last word the kit stops and the chord rings out; with no narration, one bar before the end
    tail = dur - bar if solo else last["end"]

    # The hook's places. The progression restarts on F sharp minor at the intro and at the resolution.
    intro = starts[1] if len(starts) > 1 else starts[0]
    resolve = np.ceil(last["start"] / beat) * beat
    anchors = sorted({0.0, intro, resolve})
    chord_dur = bar * 2

    def chord_at(at):
        a = max(x for x in anchors if x <= at + 1e-9)
        return CHORDS[int((at - a) // chord_dur) % 4]

    def energy(at):
        i = max(0, int(np.searchsorted(starts, at, side="right")) - 1)
        return 0.0 if at >= tail else energies[i]

    cache = {}
    for k, a in enumerate(anchors):
        end = anchors[k + 1] if k + 1 < len(anchors) else dur
        for c in range(int((end - a) // chord_dur) + 1):
            at = a + c * chord_dur
            if at >= end:
                break
            length = round(min(chord_dur, end - at) + 0.3, 2)
            key = (c % 4, length)
            if key not in cache:
                cache[key] = (pad(CHORDS[c % 4][1:], length, 0.0016), pad(CHORDS[c % 4][1:], length, 0.0023))
            put(pad_l, cache[key][0], at, 0.4)
            put(pad_r, cache[key][1], at, 0.4)

    kick_s, hat_s, clap_s = kick(), noise_hit(0.06, 110, 7000, True), clap()
    plucks = {n: pluck(n + 12) for c in CHORDS for n in c[1:]}
    for b in range(int(dur / beat) + 1):
        at = b * beat
        e = energy(at)
        chord = chord_at(at)
        steps = 4 if e >= 0.7 else 2 if e >= 0.3 else 0
        for s in range(steps):
            t_s = at + s * beat / steps
            side = arp_l if (b * steps + s) % 2 == 0 else arp_r
            put(side, plucks[chord[1 + ARP[(b * steps + s) % 8]]], t_s, 0.15)
        if e >= 0.5 and b % 4 in (0, 2):
            put(subs, sub(chord[0], beat * (1.5 if b % 4 == 0 else 1.0)), at, 0.55)
        if e >= 0.6:
            put(low, kick_s, at, 0.9)
        if e >= 0.5:
            put(top, hat_s, at + beat / 2, 0.15)
        if e >= 0.85:
            put(top, hat_s, at + beat / 4, 0.06)
            put(top, hat_s, at + beat * 3 / 4, 0.06)
        if e >= 0.7 and b % 2 == 1:
            put(top, clap_s, at, 0.28)
    for i, start in enumerate(starts):
        if i:
            lead_in = min(bar, start)
            put(fx, riser(lead_in), start - lead_in, 0.05)
            put(fx, impact(), start, 0.5)

    def state(at, notes, gain=1.0):
        for off, midi, length in notes:
            sig = lead(midi, length * beat)
            put(top, sig, at + off * beat, 0.45 * gain)
            put(fx, sig, at + off * beat, 0.2 * gain)

    state(intro, STATE)
    n = 0
    for i, start in enumerate(starts):
        if 2 <= i < len(starts) - 1 and start < resolve and energies[i] >= 0.75:
            state(start, VARIATIONS[n % len(VARIATIONS)], 0.9)
            n += 1
    state(resolve, RESOLVE)

    # The kit's pump on what sits under it, only where the kick plays.
    t = np.arange(size) / SR
    pump = 1 - 0.55 * np.exp(-((t % beat) / beat) * 6)
    gate = np.array([energy(x) >= 0.6 for x in t[:: SR // 20]], float)
    pump = 1 + (pump - 1) * np.repeat(gate, SR // 20)[:size]
    wet_l = reverb(pad_l + arp_l + fx) * 0.2
    wet_r = reverb(pad_r + arp_r + fx) * 0.2
    left = (pad_l + arp_l + subs) * pump + low + top + fx + wet_l
    right = (pad_r + arp_r + subs) * pump + low + top + fx + wet_r

    # Down under each line, back up in the gaps. No narration, no ducking.
    speech = np.zeros(size)
    for line in [] if solo else timing["lines"]:
        speech[int((line["start"] - 0.1) * SR) : int((line["end"] + 0.15) * SR)] = 1
    win = int(0.15 * SR)
    speech = np.convolve(speech, np.ones(win) / win, "same")
    duck = 1 - (1 - DUCK) * speech
    fade = np.clip((dur - t) / 2.5, 0, 1) ** 2
    mix = np.stack([left, right], 1) * (duck * fade)[:, None]
    mix = np.tanh(mix / np.abs(mix).max() * 1.2) * 0.7
    if solo:
        loud(sid, mix)
    else:
        save(sid, under_voice(mix, voice_stem(sid), timing["lines"]))
    timing["grid"] = grid_of(beat, 0.0)
    write_timing(sid, timing)
    print(f"music {sid}: {dur:.1f}s at {timing['bpm']} bpm, {len(starts)} sections, hook x{n + 2}")


def save(sid, mix):
    out = HERE / "out" / sid
    with wave.open(str(out / "music.wav"), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((mix * 32767).astype("<i2").tobytes())
    subprocess.run(
        ["ffmpeg", "-y", "-loglevel", "error", "-i", str(out / "music.wav"), "-b:a", "192k", str(out / "music.mp3")],
        check=True,
    )
    (out / "music.wav").unlink()


def soft(x):
    """Untouched up to KNEE, then bent so it never passes CEIL."""
    over = np.maximum(np.abs(x) - KNEE, 0)
    return np.sign(x) * (np.minimum(np.abs(x), KNEE) + (CEIL - KNEE) * np.tanh(over / (CEIL - KNEE)))


def loud(sid, mix):
    """Writes the bed at MUSIC_LUFS; three passes, because rounding the peaks takes a little loudness back."""
    gain = 1.0
    for _ in range(3):
        save(sid, soft(mix * gain))
        gain *= 10 ** ((MUSIC_LUFS - lufs(HERE / "out" / sid / "music.mp3")) / 20)


def grid_of(period, first):
    """The cut's beat grid: any one beat time `first` gives beat 0, the first beat at or after the cut's start."""
    offset = float(first % period)
    if period - offset < 1e-6:
        offset = 0.0
    return {"bpm": round(60 / float(period), 3), "beat": round(float(period), 6), "offset": round(offset, 4)}


def write_timing(sid, timing):
    out = HERE / "out" / sid
    data = json.dumps(timing, indent=1)
    (out / "timing.json").write_text(data, encoding="utf-8")
    (out / "timing.js").write_text(f"window.TIMING = {data};\n", encoding="utf-8")


@functools.lru_cache(maxsize=None)
def tempo():
    """The tempo the voice is laid out on, known before there is any voice: the sound.json track's, else its bpm."""
    if SOUND.get("track") and not SOUND.get("chapter_tracks"):
        return analyze(decode(HERE / SOUND["track"]).mean(1))[0]
    return float(SOUND.get("bpm", 120))


# ---- library track ----
HOP, WIN = 512, 1024


def decode(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", "2", "-ar", str(SR), "-"],
                         capture_output=True, check=True).stdout
    return np.frombuffer(raw, "<f4").reshape(-1, 2).astype(float)


def analyze(mono):
    """(bpm, beat times, loudness per frame). Onsets are spectral flux; the tempo and phase are the strongest
    Fourier component of the onsets between 90 and 180 bpm, weighted toward 120.
    ponytail: one constant tempo per track; track beats one by one if a track with tempo changes is ever bundled."""
    frames = np.lib.stride_tricks.sliding_window_view(mono, WIN)[::HOP]
    window = np.hanning(WIN)
    mags = np.concatenate([np.log1p(np.abs(np.fft.rfft(frames[i : i + 2000] * window))) for i in range(0, len(frames), 2000)])
    flux = np.concatenate([[0], np.maximum(np.diff(mags, axis=0), 0).sum(1)])
    flux = np.maximum(flux - np.convolve(flux, np.ones(43) / 43, "same"), 0)
    rms = np.sqrt((frames**2).mean(1))
    fps = SR / HOP
    t = np.arange(len(flux)) / fps
    bpms = np.arange(90, 180.05, 0.05)
    at = lambda b: np.dot(flux, np.exp(-2j * np.pi * b / 60 * t))
    comp = np.array([at(b) for b in bpms])
    # The half-beats count too: without them a syncopated track reads as three quarters of its tempo.
    score = np.abs(comp) + 0.5 * np.abs([at(2 * b) for b in bpms])
    best = int(np.argmax(score * np.exp(-0.5 * (np.log2(bpms / 120) / 0.6) ** 2)))
    bpm = float(bpms[best])
    period = 60 / bpm
    first = (-np.angle(comp[best]) / (2 * np.pi) * period + WIN / 2 / SR) % period
    return bpm, np.arange(first, len(mono) / SR, period), rms


def find_drop(beats, rms, earliest, latest):
    """The beat between earliest and latest where the loudness steps up the most (4 s after against 4 s before)."""
    fps, span = SR / HOP, int(4 * SR / HOP)
    best = None
    for b in beats:
        i = int(b * fps)
        if earliest <= b <= latest and i > 0:
            step = rms[i : i + span].mean() - rms[max(0, i - span) : i].mean()
            if best is None or step > best[0]:
                best = (step, float(b))
    if best is None:
        raise SystemExit(f"music: no beat between {earliest:.1f}s and {latest:.1f}s; use a longer track or an earlier turn")
    return best[1]


def lufs(path):
    log = subprocess.run(["ffmpeg", "-hide_banner", "-i", str(path), "-af", "ebur128", "-f", "null", "-"],
                         capture_output=True, text=True, check=True).stderr
    return float(re.findall(r"I:\s+(-?[\d.]+) LUFS", log)[-1])


def voice_stem(sid):
    """The voice take as one channel at its own level (-ac 2 would take 3 dB off a mono file)."""
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(HERE / "out" / sid / "voice.mp3"), "-af", "pan=mono|c0=c0",
                          "-ar", str(SR), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, "<f4").astype(float)


def under_voice(bed, voice, lines):
    """The stereo bed scaled so that, over the spoken lines, the voice's RMS is OVER_BED dB above its left channel's."""
    talking = np.zeros(len(bed), bool)
    for line in lines:
        talking[int(line["start"] * SR) : int(line["end"] * SR)] = True
    voice = np.pad(voice, (0, len(bed)))[: len(bed)]
    said, under = np.sqrt(np.mean(voice[talking] ** 2)), np.sqrt(np.mean(bed[talking, 0] ** 2))
    return np.clip(bed * (said / max(under, 1e-9)) * 10 ** (-OVER_BED / 20), -0.7, 0.7)


def chaptered(sid, names):
    """Long form (sound.json "chapter_tracks"): one bundled track per chapter, taken in turn, each use starting at a
    later 8-bar phrase, faded in and out at the chapter boundary, so no single loop runs for the whole film."""
    out = HERE / "out" / sid
    timing = json.loads((out / "timing.json").read_text(encoding="utf-8"))
    dur, lines = timing["duration"], timing["lines"]
    starts = [c["start"] for c in timing["chapters"]]
    size = int(dur * SR) + 1
    bed, grid, plan, songs, used = np.zeros((size, 2)), [], [], {}, {}
    for i, (a, b) in enumerate(zip(starts, starts[1:] + [dur])):
        name = names[i % len(names)]
        if name not in songs:
            song = decode(HERE / name)
            songs[name] = (song, *analyze(song.mean(1))[:2])
        song, bpm, beats = songs[name]
        k = used[name] = used.get(name, -1) + 1
        phrases = beats[::32]
        at = float(phrases[k % len(phrases)])  # each reuse of a track starts on its next 8-bar phrase
        i0, i1 = int(a * SR), size if i == len(starts) - 1 else int(b * SR)
        seg = np.roll(song, -int(at * SR), axis=0)  # rolled, so a short track wraps to its own start
        seg = np.tile(seg, ((i1 - i0) // len(seg) + 1, 1))[: i1 - i0]
        save(sid, seg * 0.7 / max(np.abs(seg).max(), 1e-9))
        gain = 10 ** ((-23 - lufs(out / "music.mp3")) / 20) * 0.7 / max(np.abs(seg).max(), 1e-9)
        t = np.arange(i1 - i0) / SR
        fade = np.clip(t / 0.4, 0, 1) * np.clip((t[-1] - t) / 0.8, 0, 1)
        bed[i0:i1] = seg * gain * fade[:, None]
        grid += [round(float(a + x), 3) for x in np.arange(0, b - a, 60 / bpm)]
        plan.append({"chapter": i + 1, "track": pathlib.Path(name).name, "from": round(at, 2), "bpm": round(bpm, 2)})
    # ponytail: each chapter's track has its own tempo, so there is no single grid; `beat` cues and QA's beat checks
    # are skipped for long form. A grid per chapter would be the upgrade.
    print(f"music {sid}: chapter tracks, no beat grid written")
    save(sid, under_voice(bed * duck_env(size, lines, dur)[:, None], voice_stem(sid), lines))
    (out / "beats.json").write_text(json.dumps({"chapters": plan, "beats": grid}), encoding="utf-8")
    timing.update(beats=grid, music=plan)
    write_timing(sid, timing)
    for row in plan:
        print(f"music {sid}: chapter {row['chapter']} {row['track']} from {row['from']}s")


def duck_env(size, lines, dur):
    """8 dB down under every spoken line, a 2 s fade out."""
    speech = np.zeros(size)
    for line in lines:
        speech[int(max(line["start"] - 0.1, 0) * SR) : int((line["end"] + 0.15) * SR)] = 1
    win = int(0.15 * SR)
    speech = np.convolve(speech, np.ones(win) / win, "same")
    t = np.arange(size) / SR
    return 10 ** (-8 * speech / 20) * np.clip((dur - t) / 2.0, 0, 1) * np.clip(t / 0.05, 0, 1)


def library(sid, track, align):
    out = HERE / "out" / sid
    timing = json.loads((out / "timing.json").read_text(encoding="utf-8"))
    script = json.loads((HERE / "scripts" / f"{sid}.json").read_text(encoding="utf-8"))
    dur, lines = timing["duration"], timing["lines"]
    solo = script.get("lead") == "music"
    song = decode(track)
    bpm, beats, rms = analyze(song.mean(1))
    period = 60 / bpm
    if align is None:
        align = lines[script.get("turn_line", len(lines) // 2 + 1) - 1]["start"]
        # The grid runs through the drop's place, so that place must sit on the grid voice.py laid the lines on:
        # an eighth note with a voice, a whole bar (beat 0 at 0 s) with none.
        step = period * (4 if solo else 0.5)
        align = round(align / step) * step
    drop = find_drop(beats, rms, align, len(song) / SR - (dur - align))
    offset = drop - align
    size = int(dur * SR) + 1
    cut = song[int(offset * SR) : int(offset * SR) + size]
    cut = np.pad(cut, ((0, size - len(cut)), (0, 0)))
    peak = max(np.abs(cut).max(), 1e-9)
    if solo:
        loud(sid, cut * 0.7 / peak * duck_env(size, [], dur)[:, None])
    else:
        save(sid, under_voice(cut * 0.7 / peak * duck_env(size, lines, dur)[:, None], voice_stem(sid), lines))

    grid = [round(float(b - offset), 3) for b in beats if 0 <= b - offset <= dur]
    info = {"track": pathlib.Path(track).name, "bpm": round(bpm, 2), "offset": round(float(offset), 3),
            "drop": round(float(align), 3), "beats": grid}
    (out / "beats.json").write_text(json.dumps(info), encoding="utf-8")
    timing.update(beats=grid, drop=info["drop"], grid=grid_of(period, beats[0] - offset))
    write_timing(sid, timing)
    print(f"music {sid}: {info['track']} {info['bpm']} bpm, drop at {drop:.2f}s of the track -> {align:.2f}s of the cut")


def selftest():
    """Clicks at 120 bpm, four times louder from 10 s: the tempo and the drop must come back."""
    x = np.zeros(SR * 20)
    for i in range(40):
        a = int(i * 0.5 * SR)
        x[a : a + 500] = np.random.default_rng(i).standard_normal(500) * (0.8 if i >= 20 else 0.2)
    bpm, beats, rms = analyze(x)
    drop = find_drop(beats, rms, 2, 18)
    assert abs(bpm - 120) < 0.5 and abs(drop - 10) < 0.1, (bpm, drop)
    print(f"music selftest: {bpm:.2f} bpm, drop {drop:.2f}s")
    # Grid times: a beat at 7.3 s with a 0.5 s period puts beat 0 at 0.3 s; a beat before the cut wraps forward.
    g = grid_of(0.5, 7.3)
    assert abs(g["offset"] - 0.3) < 1e-6 and g["bpm"] == 120 and g["beat"] == 0.5, g
    assert abs(grid_of(0.5, -0.1)["offset"] - 0.4) < 1e-6 and grid_of(0.5, 2.0)["offset"] == 0.0
    g = grid_of(60 / bpm, beats[0])
    assert all(abs((b - g["offset"]) / g["beat"] - round((b - g["offset"]) / g["beat"])) < 0.01 for b in beats)
    assert np.abs(soft(np.array([-3.0, 0.5, 3.0]))).max() <= CEIL and soft(np.array([0.5]))[0] == 0.5
    print(f"music selftest: grid beat {g['beat']:.4f}s, offset {g['offset']:.4f}s")
    voice, bed = 0.1 * np.sin(np.arange(SR) * 0.1), 0.3 * np.stack([np.sin(np.arange(SR * 2) * 0.07)] * 2, 1)
    got = under_voice(bed, voice, [{"start": 0.1, "end": 0.9}])
    over = 20 * np.log10(np.std(voice[SR // 10 : SR * 9 // 10]) / np.std(got[SR // 10 : SR * 9 // 10, 0]))
    assert abs(over - OVER_BED) < 0.1, over
    print(f"music selftest: voice {over:.1f} dB over the bed")


def option(args, name):
    if name not in args:
        return None
    i = args.index(name)
    value = args[i + 1]
    del args[i : i + 2]
    return value


def main():
    args = sys.argv[1:]
    if args[:1] == ["--selftest"]:
        return selftest()
    if args[:1] == ["--analyze"]:
        for f in args[1:]:
            bpm, beats, rms = analyze(decode(f).mean(1))
            total = len(rms) * HOP / SR
            drop = find_drop(beats, rms, 8, total - 16)
            print(f"{f}: {total:.1f}s, {bpm:.2f} bpm, drop {drop:.2f}s")
        return
    track, align = option(args, "--track"), option(args, "--align-drop")
    track = track or (str(HERE / SOUND["track"]) if SOUND.get("track") else None)
    for sid in args or sorted(p.stem for p in (HERE / "scripts").glob("*.json") if not p.stem.endswith(".cues")):
        if SOUND.get("chapter_tracks"):
            chaptered(sid, SOUND["chapter_tracks"])
        elif track:
            library(sid, track, None if align is None else float(align))
        else:
            compose(sid)


if __name__ == "__main__":
    main()
