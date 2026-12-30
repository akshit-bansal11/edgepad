"""CI only: the reel's mix, written in code.

    python sound.py    audio/a2-mix.mp3: the Kokoro take, a slow soft bed under it and five quiet effects

The voice is voice.py's take of scripts/a.json. Its word times are checked against audio/a-timing.js; if any differs by more
than 40 ms the new times are written there, so the picture follows this take. Effect times are audio/a2-cues.js, which the
picture draws from too. The mix and a short report are copied into out/frames/ with the stills. Needs numpy and ffmpeg.
"""
import json
import pathlib
import shutil
import subprocess
import wave

import numpy as np

import voice

HERE = pathlib.Path(__file__).parent
SR = 44100
BPM = 70
BEAT = 60 / BPM
rng = np.random.default_rng(11)


def data(path):
    """The object a `window.X = {...};` file assigns."""
    text = path.read_text(encoding="utf-8")
    return json.loads(text[text.index("= {") + 2 : text.rindex("}") + 1])


def t_(d):
    return np.arange(int(d * SR)) / SR


def hz(midi):
    return 440 * 2 ** ((midi - 69) / 12)


def put(buf, x, at, gain=1.0):
    i = int(at * SR)
    if i < 0:
        x, i = x[-i:], 0
    n = min(len(x), len(buf) - i)
    if n > 0:
        buf[i : i + n] += x[:n] * gain


def felt(midi, d=3.2):
    """A felt piano note: soft hammer, a few partials, the high ones dying first."""
    t = t_(d)
    f = hz(midi)
    x = sum(a * np.sin(2 * np.pi * f * k * (1 + 0.0004 * k * k) * t) * np.exp(-t * (1.1 + 0.9 * k)) for k, a in ((1, 1.0), (2, 0.32), (3, 0.1), (4, 0.04)))
    return x * np.clip(t / 0.018, 0, 1) * np.clip((d - t) / 0.3, 0, 1)


def pad(notes, d):
    t = t_(d)
    x = sum(np.sin(2 * np.pi * hz(m) * r * t) for m in notes for r in (0.997, 1.0, 1.003))
    return x / (3 * len(notes)) * np.clip(t / 1.4, 0, 1) * np.clip((d - t) / 1.4, 0, 1)


def reverb(x, d=1.6):
    ir = rng.standard_normal(int(d * SR)) * np.exp(-t_(d) * 4.2)
    spec = np.fft.rfft(ir)
    spec[np.fft.rfftfreq(len(ir), 1 / SR) > 3500] = 0
    ir = np.fft.irfft(spec, len(ir))
    ir /= np.sqrt(np.sum(ir**2))
    n = len(x) + len(ir)
    wet = np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(ir, n), n)[: len(x)]
    return x + 0.35 * wet


def bed(dur):
    """F lydian, two bars of four beats to a chord at most: a held pad and one melody note on most beats. No drums, no bass."""
    n = int(dur * SR)
    left, right = np.zeros(n), np.zeros(n)
    # (pad notes, the four melody notes; 0 is a rest)
    bars = [((53, 57, 60, 64), (72, 0, 76, 71)), ((55, 59, 62, 64), (74, 0, 71, 0)), ((57, 60, 64, 67), (76, 0, 72, 74)),
            ((52, 55, 59, 62), (71, 0, 67, 0))]
    for bar in range(int(dur / (4 * BEAT)) + 1):
        chord, tune = bars[bar % len(bars)]
        at = bar * 4 * BEAT
        p = pad(chord, 4 * BEAT + 1.4)
        put(left, p, at, 0.55)
        put(right, p, at + 0.012, 0.55)
        for i, m in enumerate(tune):
            if m:
                note = felt(m)
                pan = 0.5 + 0.18 * (1 if i % 2 else -1)
                put(left, note, at + i * BEAT, 0.5 * (1 - pan) * 2)
                put(right, note, at + i * BEAT, 0.5 * pan * 2)
    x = np.stack([reverb(left), reverb(right)], 1)
    t = np.arange(n) / SR
    return x * (np.clip(t / 1.2, 0, 1) * np.clip((dur - t) / 2.0, 0, 1))[:, None]


def click(freq, d, decay, soft=0.004):
    t = t_(d)
    return np.sin(2 * np.pi * freq * t) * np.exp(-t * decay) * np.clip(t / soft, 0, 1)


def effects(n, cues):
    """Five, all very soft, each tied to something on screen: the dial's ticks, three taps, the typing."""
    x = np.zeros(n)
    a, b = cues["volume"]
    for i in range(1, 6):
        put(x, click(2100, 0.03, 190), a + (b - a) * i / 6, 0.6)
    for at in (cues["play"], cues["controls"], cues["tile"]):
        put(x, click(520, 0.09, 55) + 0.3 * click(1500, 0.09, 140), at)
    start, step = cues["type"]
    for i in range(4):
        put(x, click(1250 + 90 * i, 0.05, 110) + 0.4 * click(310, 0.05, 80), start + i * step, 0.8)
    return np.stack([x, x], 1) * 10 ** (-27 / 20)


def read(path):
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(path), "-f", "f32le", "-ac", "2", "-ar", str(SR), "-"],
                         check=True, capture_output=True).stdout
    return np.frombuffer(raw, "<f4").reshape(-1, 2).astype(float)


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


def main():
    voice.take("a")
    take = HERE / "out" / "a"
    new = json.loads((take / "timing.json").read_text(encoding="utf-8"))
    path = HERE / "audio" / "a-timing.js"
    old = data(path)
    pairs = [(a, b) for x, y in zip(old["lines"], new["lines"]) for a, b in zip(x["words"], y["words"])]
    assert len(pairs) == sum(len(x["words"]) for x in new["lines"]), "sound: the take has different words"
    drift = max(max(abs(a[1] - b[1]), abs(a[2] - b[2])) for a, b in pairs)
    out = HERE / "out" / "frames"
    out.mkdir(parents=True, exist_ok=True)
    timing = old
    if drift > 0.04 or abs(old["duration"] - new["duration"]) > 0.04:
        timing = {**old, "duration": new["duration"], "lines": new["lines"]}
        path.write_text("// The voice take's word times.\nwindow.TIMING = " + json.dumps(timing) + ";\n", encoding="utf-8")
        shutil.copyfile(path, out / "a-timing.js")
    dur = timing["duration"]
    n = int(round(dur * SR))

    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(take / "voice.mp3"), "-af", "loudnorm=I=-16:TP=-1.5:LRA=11",
                    "-ar", str(SR), str(take / "v.wav")], check=True)
    v = read(take / "v.wav")
    v = np.pad(v, ((0, max(0, n - len(v))), (0, 0)))[:n]
    speech = np.zeros(n)
    for line in timing["lines"]:
        for _, a, b in line["words"]:
            speech[max(0, int((a - 0.05) * SR)) : int((b + 0.1) * SR)] = 1
    win = int(0.35 * SR)
    speech = np.convolve(speech, np.ones(win) / win, "same")
    spoken = speech > 0.9

    music = bed(dur)
    # 16 dB under the voice before the duck, and 1.5 dB more while she speaks.
    music *= rms(v, spoken) * 10 ** (-16 / 20) / rms(music, spoken)
    music *= (10 ** (-1.5 * speech / 20))[:, None]
    mix = v + music + effects(n, data(HERE / "audio" / "a2-cues.js"))

    # To -14.5 LUFS with a soft ceiling: a few passes, since the ceiling takes a little off.
    gain, ceiling, final = 1.0, 10 ** (-2.2 / 20), HERE / "audio" / "a2-mix.mp3"
    for _ in range(4):
        write(final, ceiling * np.tanh(mix * gain / ceiling))
        lufs, peak = loudness(final)
        gain *= 10 ** ((-14.5 - lufs) / 20)
    report = (f"mix: {lufs} LUFS, true peak {peak} dBTP, {dur:.2f} s\n"
              f"bed under voice while she speaks: {20 * np.log10(rms(v, spoken) / rms(music, spoken)):.1f} dB\n"
              f"voice words against audio/a-timing.js: {len(pairs)} words, largest difference {drift * 1000:.0f} ms\n")
    (out / "a2-sound.txt").write_text(report, encoding="utf-8")
    shutil.copyfile(final, out / "a2-mix.mp3")
    print(report)


if __name__ == "__main__":
    main()
