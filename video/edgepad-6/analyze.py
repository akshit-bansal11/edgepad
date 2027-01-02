"""CI only: how tuneful is each track, and where are its sections. python analyze.py music/*  ->  out/analyze/."""
import json
import pathlib
import subprocess
import sys

import numpy as np

import music

out = pathlib.Path("out/analyze")
out.mkdir(parents=True, exist_ok=True)
NAMES = "C C# D D# E F F# G G# A A# B".split()

for path in sys.argv[1:]:
    mono = music.decode(path).mean(1)
    bpm, beats, _ = music.analyze(mono)
    sr, n, hop = music.SR, 8192, 2048
    frames = np.lib.stride_tricks.sliding_window_view(mono, n)[::hop] * np.hanning(n)
    mag = np.concatenate([np.abs(np.fft.rfft(frames[i : i + 512])) for i in range(0, len(frames), 512)])
    f = np.fft.rfftfreq(n, 1 / sr)
    t = (np.arange(len(mag)) * hop + n / 2) / sr
    band = (f >= 260) & (f <= 2100)  # where a lead line sits
    top = f[band][mag[:, band].argmax(1)]
    # salience: how far the strongest partial stands above the band's median. A clear tune stands out.
    sal = mag[:, band].max(1) / (np.median(mag[:, band], 1) + 1e-9)
    note = np.round(12 * np.log2(top / 440) + 69).astype(int)
    low, mid, high = (mag[:, (f >= a) & (f < b)].sum(1) for a, b in ((30, 150), (260, 2100), (5000, 12000)))
    rms = np.sqrt((np.lib.stride_tricks.sliding_window_view(mono, n)[::hop] ** 2).mean(1))
    bar = 240 / bpm
    first = float(beats[0])
    rows = []
    for i in range(int((len(mono) / sr - first) / bar)):
        m = (t >= first + i * bar) & (t < first + (i + 1) * bar)
        if not m.any():
            continue
        # the bar's tune: the salient note on each eighth
        tune = []
        for e in range(8):
            w = (t >= first + i * bar + e * bar / 8) & (t < first + i * bar + (e + 1) * bar / 8)
            k = np.flatnonzero(w)
            if not len(k):
                continue
            j = k[sal[k].argmax()]
            tune.append(NAMES[note[j] % 12] if sal[j] > 12 else "-")
        rows.append({"bar": i, "at": round(first + i * bar, 2), "rms": round(float(rms[m].mean()), 3),
                     "low": round(float(low[m].mean())), "mid": round(float(mid[m].mean())), "high": round(float(high[m].mean())),
                     "salience": round(float(np.median(sal[m])), 1), "tune": " ".join(tune)})
    # a hook repeats: the share of 4-bar tunes that come back later
    phrases = [" ".join(r["tune"] for r in rows[i : i + 4]).split() for i in range(0, len(rows) - 3, 4)]
    def same(a, b):
        return sum(x == y and x != "-" for x, y in zip(a, b)) / max(len(a), 1)
    repeat = [round(max((same(p, q) for j, q in enumerate(phrases) if j != i), default=0), 2) for i, p in enumerate(phrases)]
    name = pathlib.Path(path).stem
    info = {"track": name, "bpm": round(bpm, 2), "first_beat": round(first, 3), "seconds": round(len(mono) / sr, 1),
            "salience": round(float(np.median(sal)), 1),
            "tuneful_share": round(float(np.mean([sum(x != "-" for x in r["tune"].split()) / 8 for r in rows])), 2),
            "hook_repeat_by_4bars": repeat, "bars": rows}
    (out / f"{name}.json").write_text(json.dumps(info, indent=0), encoding="utf-8")
    print(json.dumps({k: v for k, v in info.items() if k != "bars"}))
    for r in rows:
        print("{bar:3d} {at:7.2f}s rms {rms:5.3f} low {low:7d} mid {mid:7d} high {high:7d} sal {salience:5.1f} | {tune}".format(**r))
    for kind, vf in (("spec", "showspectrumpic=s=1800x512:legend=1:fscale=log:start=60:stop=6000"), ("wave", "showwavespic=s=1800x200")):
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", path, "-lavfi", vf, "-frames:v", "1", str(out / f"{name}-{kind}.png")], check=True)
