"""CI only: one reel's sound, and the hit times the picture uses.

    python sound.py <reel>    out/<reel>/voice.mp3 (voice alone), mix.mp3 (voice, music, effects), timing.js, report.json

The voice is voice.py's take. Cue times come from scripts/<reel>.cues.json and the voice's word times, and go into
timing.js, so picture and sound share one list. The music's instruments are assets/video/music.py's and the mixing helpers
assets/video/sfx.py's; the effects are synthesised here, so that each one's attack is known. Needs numpy and ffmpeg.
"""
import json
import pathlib
import re
import shutil
import subprocess
import sys
import wave

import numpy as np

import voice

HERE = pathlib.Path(__file__).parent
VIDEO = HERE / "../../video"
SR = 44100


def borrow(name, stop):
    """The functions of a script that runs on import: everything above the line that starts its run."""
    src = (VIDEO / f"{name}.py").read_text(encoding="utf-8")
    ns = {"__name__": name, "__file__": str(VIDEO / f"{name}.py")}
    exec(compile(src[: src.rindex(stop)], name, "exec"), ns)
    return ns


M = borrow("music", "\nfor sid in sys.argv[1:]")
X = borrow("sfx", "\nmain()")
rng = np.random.default_rng(11)


def t_(d):
    return np.arange(int(d * SR)) / SR


def band(x, lo, hi):
    spec = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / SR)
    spec[(f < lo) | (f > hi)] = 0
    return np.fft.irfft(spec, len(x))


def noise(d, lo, hi):
    return band(rng.standard_normal(int(d * SR)), lo, hi)


def norm(x, peak):
    return x / (np.abs(x).max() + 1e-9) * peak


def click(freq=3200, d=0.03, decay=220):
    t = t_(d)
    return (np.sin(2 * np.pi * freq * t) * 0.6 + noise(d, 2000, 9000) * 0.3) * np.exp(-t * decay)


def rise(d, lo, hi, power=3.0):
    """Noise that swells to its end; the end is the attack."""
    x = norm(noise(d, lo, hi), 1) * (t_(d) / d) ** power
    x[-int(0.008 * SR):] *= np.linspace(1, 0, int(0.008 * SR))
    return x


def body(f0, f1, d, decay):
    t = t_(d)
    return np.sin(2 * np.pi * (f1 * t + (f0 - f1) / 30 * (1 - np.exp(-30 * t)))) * np.exp(-t * decay)


def bell(midi, d, decay):
    t = t_(d)
    f = M["hz"](midi)
    return (np.sin(2 * np.pi * f * t) + 0.4 * np.sin(2 * np.pi * f * 3.9 * t) * np.exp(-t * 14)) * np.exp(-t * decay)


def run(times, make, total):
    out = np.zeros(int(total * SR))
    for i, at in enumerate(times):
        M["put"](out, make(i), at)
    return out


def effect(name, semi=0):
    """(samples, seconds from the file's start to its attack, peak)."""
    if name == "thud":
        return body(160, 55, 0.4, 11) + np.pad(click(900, 0.02, 300), (0, int(0.4 * SR) - int(0.02 * SR))), 0.0, 0.5
    if name == "thump":
        return body(130, 48, 0.35, 13), 0.0, 0.45
    if name == "boom":
        x = M["impact"]()
        x[: int(0.3 * SR)] += body(150, 45, 0.3, 9) * 0.8
        return x, 0.0, 0.5
    if name == "whoosh":
        return np.concatenate([rise(0.55, 250, 3500, 2.2), norm(noise(0.18, 250, 2500), 0.8) * np.exp(-t_(0.18) * 26)]), 0.55, 0.32
    if name == "swish":
        return np.concatenate([rise(0.22, 900, 7000, 2.0), norm(noise(0.1, 900, 6000), 0.8) * np.exp(-t_(0.1) * 40)]), 0.22, 0.28
    if name == "stretch":
        t = t_(0.5)
        return np.concatenate([rise(0.5, 150, 1200, 1.6) + np.sin(2 * np.pi * (220 * t - 120 * t**2)) * (t / 0.5) * 0.4]), 0.49, 0.3
    if name == "knock":
        return body(230, 190, 0.25, 22) + body(331, 270, 0.25, 26) * 0.8, 0.0, 0.42
    if name == "mallet":
        return bell(66 + semi, 0.5, 9), 0.0, 0.34
    if name == "ding":
        return bell(85, 1.1, 4) + bell(73, 1.1, 5) * 0.4, 0.0, 0.34
    if name == "snap":
        return click(2400, 0.09, 90) + norm(noise(0.09, 1500, 8000), 0.7) * np.exp(-t_(0.09) * 70), 0.0, 0.45
    if name == "tick":
        return click(), 0.0, 0.3
    if name == "key":
        return click(1500, 0.05, 130) + np.pad(body(300, 180, 0.04, 90), (0, int(0.05 * SR) - int(0.04 * SR))) * 0.5, 0.0, 0.25
    if name == "keys":
        return run([0, 0.09, 0.17, 0.27], lambda i: click(1400 + i * 120, 0.04, 140), 0.32), 0.0, 0.25
    if name == "dialticks":  # ticks while the dial turns, the last one on the hit
        return run([0, 0.16, 0.30, 0.43, 0.55, 0.66, 0.74, 0.8], lambda i: click(2800, 0.02, 260) * (0.6 if i < 7 else 1), 0.83), 0.8, 0.22
    if name == "ticks":  # before a hit: dry ticks speeding up
        at = [0, 0.17, 0.31, 0.43, 0.53, 0.61, 0.68, 0.74]
        return run(at, lambda i: click(2600 + i * 90, 0.02, 280), 0.77), 0.80, 0.22
    if name == "run":  # mallet run rising to the ding
        return run([i * 0.14 for i in range(8)], lambda i: bell(61 + 2 * i, 0.2, 18), 1.16), 1.14, 0.2
    if name == "riser":  # ends 120 ms before the boom: a short silence first
        return rise(0.9, 300, 6000, 2.6), 1.02, 0.24
    if name == "inhale":
        return rise(0.5, 400, 3000, 1.5), 0.6, 0.18
    if name == "slide":
        return np.concatenate([rise(0.35, 1200, 5000, 1.4), norm(noise(0.1, 1200, 5000), 0.9) * np.exp(-t_(0.1) * 45)]), 0.35, 0.2
    if name == "pen":  # the stroke that draws, ending as the outline closes
        x = norm(noise(1.1, 2500, 6500), 1) * (0.65 + 0.35 * np.sin(2 * np.pi * 9 * t_(1.1)))
        x *= np.clip(t_(1.1) / 0.1, 0, 1) * np.clip((1.1 - t_(1.1)) / 0.05, 0, 1)
        return x, 1.12, 0.12
    if name == "pulse":
        return body(90, 52, 0.9, 4), 0.0, 0.4
    raise SystemExit(f"sound: no effect {name}")


def cue_times(timing, cues):
    hits = {}
    for c in cues:
        words = timing["lines"][c["line"] - 1]["words"]
        found = [w for w in words if voice.letters(w[0]).startswith(voice.letters(c["word"]))]
        if len(found) < c.get("n", 1):
            raise SystemExit(f"sound: line {c['line']} has no word {c.get('n', 1)} '{c['word']}': {[w[0] for w in words]}")
        w = found[c.get("n", 1) - 1]
        hits[c["name"]] = round(w[1] + c.get("off", 0.0), 3)
    return hits


def stereo(x):
    return np.stack([x, x], 1) if x.ndim == 1 else x


def write(path, x):
    wav = path.with_suffix(".wav")
    with wave.open(str(wav), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-b:a", "192k", str(path)], check=True)
    wav.unlink()


def loudness(path):
    out = subprocess.run(["ffmpeg", "-hide_banner", "-i", str(path), "-af", "loudnorm=print_format=json", "-f", "null", "-"],
                         capture_output=True, text=True, check=True).stderr
    j = json.JSONDecoder().raw_decode(out, out.rindex("{"))[0]
    return float(j["input_i"]), float(j["input_tp"])


def rms(x, mask):
    return float(np.sqrt(np.mean(x[mask] ** 2)) + 1e-12)


def bed(timing, bpm, root, drop, drums_before, dur):
    """An arp and pad before the drop, kick, hats and bass from it. The beat grid is anchored on the drop."""
    beat, n = 60 / bpm, int(dur * SR)
    left, right = np.zeros(n), np.zeros(n)
    chords = [[c + root for c in ch] for ch in M["CHORDS"]]
    first = -int(drop / beat) - 1
    pads = [M["pad"](ch[1:], beat * 8 + 0.35, 0.002) for ch in chords]
    for b in range(first, int((dur - drop) / beat) + 1):
        at = drop + b * beat
        if at < 0:
            continue
        ch = chords[(b // 8) % 4]
        after = b >= 0
        if (b - first) % 8 == 0 or b == 0:
            for buf in (left, right):
                M["put"](buf, pads[(b // 8) % 4], at, 0.35)
        for e in (0, 1):
            if after or e == 0 and b % 2 == 0:
                note = ch[1 + M["ARP"][(b * 2 + e) % 8]]
                M["put"](left if (b + e) % 2 else right, M["pluck"](note + 12), at + e * beat / 2, 0.2)
        if after:
            M["put"](left, M["kick"](), at, 0.8)
            M["put"](right, M["kick"](), at, 0.8)
            tone = np.sin(2 * np.pi * M["hz"](ch[0] + 12) * t_(beat / 2)) * np.hanning(int(beat / 2 * SR))
            for buf in (left, right):
                M["put"](buf, tone, at + beat / 2, 0.45)
                M["put"](buf, M["noise_hit"](0.06, 90, 7000, True), at + beat / 2, 0.12)
        elif drums_before and b % 2 == 0:
            for buf in (left, right):
                M["put"](buf, M["noise_hit"](0.05, 110, 7000, True), at, 0.08)
    return np.stack([left, right], 1)


# reel -> (bpm, semitones from music.py's A minor, the cue the drop falls on, soft hats before it)
MUSIC = {"a": (120, -3, "testers", True), "b": (92, 5, "need1", False)}


def main(reel):
    voice.take(reel)
    out = HERE / "out" / reel
    timing = json.loads((out / "timing.json").read_text(encoding="utf-8"))
    cues = json.loads((HERE / "scripts" / f"{reel}.cues.json").read_text(encoding="utf-8"))
    hits = timing["hits"] = cue_times(timing, cues)
    dur = timing["duration"]
    n = int(round(dur * SR))
    data = json.dumps(timing, indent=1)
    (out / "timing.json").write_text(data, encoding="utf-8")
    (out / "timing.js").write_text(f"window.TIMING = window.TIMING_{reel} = {data};\n", encoding="utf-8")

    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(out / "voice.mp3"), "-af",
                    "loudnorm=I=-16:TP=-1.5:LRA=11", "-ar", str(SR), "-ac", "2", str(out / "v.wav")], check=True)
    v = X["load"](out / "v.wav")
    (out / "v.wav").unlink()
    v = np.pad(v, ((0, max(0, n - len(v))), (0, 0)))[:n]

    speech = np.zeros(n)
    for line in timing["lines"]:
        for _, a, b in line["words"]:
            speech[max(0, int((a - 0.05) * SR)): int((b + 0.1) * SR)] = 1
    win = int(0.12 * SR)
    speech = np.convolve(speech, np.ones(win) / win, "same")
    spoken = speech > 0.9

    bpm, root, on, hats = MUSIC[reel]
    music = bed(timing, bpm, root, hits[on], hats, dur)
    # 16 dB under the voice, and a further 3 dB down while she speaks.
    music *= rms(v, spoken) * 10 ** (-16 / 20) / rms(music, spoken)
    music *= (10 ** (-3 * speech / 20))[:, None]

    stem = np.zeros((n, 2))
    attacks = {}
    for c in cues:
        t = hits[c["name"]]
        for name in [c["snd"], c.get("lead")]:
            if not name:
                continue
            x, attack, peak = effect(name, c.get("semi", 0))
            X["put"](stem, stereo(norm(x, peak)), t - attack)
        x, attack, peak = effect(c["snd"], c.get("semi", 0))
        alone = np.zeros((n, 2))
        X["put"](alone, stereo(norm(x, peak)), t - attack)
        # The attack, found in the laid sound: the loudest 10 ms within 50 ms of the hit. A level threshold would report the
        # start of the window for the sounds that swell into their hit (whoosh, swish, stretch, slide).
        lo, hi = max(0, int((t - 0.05) * SR)), min(n, int((t + 0.05) * SR))
        power = np.convolve(alone[:, 0] ** 2, np.ones(int(0.01 * SR)) / int(0.01 * SR), "same")[lo:hi]
        attacks[c["name"]] = round((lo + int(np.argmax(power))) / SR, 3)
    stem *= (10 ** (-6 * speech / 20))[:, None]

    # A short silence before the one boom.
    gap = np.ones(n)
    gap[int((hits[on] - 0.12) * SR): int(hits[on] * SR)] = 0.08
    fade = np.clip((dur - np.arange(n) / SR) / 1.2, 0, 1)
    mix = v + (music * gap[:, None] + stem) * fade[:, None]

    # To -14.5 LUFS with a soft ceiling: two passes, since the ceiling takes a little off.
    gain = 1.0
    ceiling = 10 ** (-1.8 / 20)
    # An approved soundtrack is used as it is: this run's mix is not made, only its cue times and attacks are read.
    approved = HERE / "audio" / f"{reel}-mix.mp3"
    if approved.exists():
        length = float(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(approved)],
                                      capture_output=True, text=True, check=True).stdout)
        if abs(length - dur) > 0.1:
            raise SystemExit(f"sound: the approved mix is {length:.2f}s, this take is {dur:.2f}s: the voice is not the same take")
        shutil.copyfile(approved, out / "mix.mp3")
        lufs, peak = loudness(out / "mix.mp3")
    for _ in range(0 if approved.exists() else 3):
        y = ceiling * np.tanh(mix * gain / ceiling)
        write(out / "mix.mp3", y)
        lufs, peak = loudness(out / "mix.mp3")
        gain *= 10 ** ((-14.5 - lufs) / 20)
    write(out / "voice.mp3", v)
    report = {"seconds": round(dur, 2), "mix_lufs": lufs, "mix_true_peak": peak,
              "voice_lufs": loudness(out / "voice.mp3")[0],
              "music_under_voice_db": round(20 * np.log10(rms(v, spoken) / rms(music, spoken)), 1),
              "attacks": attacks, "cues": cues, "hits": hits}
    (out / "report.json").write_text(json.dumps(report, indent=1), encoding="utf-8")
    print(f"sound {reel}: {dur:.1f}s, {lufs} LUFS, true peak {peak} dBTP")


if __name__ == "__main__":
    main(sys.argv[1])
