"""CI only: from cuts.json, the music and sound mix of each film, its timing.json and the four pages HyperFrames renders.

Usage: python build.py [--selftest]   (writes out/<film>/{mix.wav,timing.json} and <film>-<shape>.html)
Every time here is a beat of the film's grid times 60 / bpm; none is typed in seconds.
"""
import json
import pathlib
import sys
import wave

import numpy as np

import music
import sfx

HERE = pathlib.Path(__file__).parent
SR = music.SR
SHAPES = {"portrait": (1080, 1920), "landscape": (1920, 1080)}
PEAK = 0.80  # sample ceiling, about -2 dBFS: room for the AAC encoder's overshoot under -1 dBTP
LUFS = -14
LEVEL = {"tick": 0.35, "key": 0.3, "click": 0.5, "pop": 0.5}


def cues_of(scene):
    """(local beat, sound) of a scene: the listed ones, each typed character, each fired macro and each filled cell."""
    out = [(b, n) for b, n in scene.get("cues", [])]
    t = scene.get("type")
    if t:
        out += [(t["start"] + i * t["step"], "key") for i, c in enumerate(t["text"]) if c != " "]
    out += [(b, "tick") for b in scene.get("fill", [])]
    f = scene.get("fire")
    if f:
        out += [(f["start"] + i * f["step"], "click") for i in range(f["count"])]
    return out


def timeline(film):
    """(events as (beat, sound, name), total beats)."""
    start, events = 0, []
    for s in film["scenes"]:
        events += [(start + b, n, f"{s['id']}@{b}") for b, n in cues_of(s)]
        start += s["beats"]
    return sorted(events), start


def shot(name):
    if name == "tick":
        return sfx.hit(1500, 0.1, 0.006, 0.6, 0.3)
    if name == "key":
        return sfx.hit(420, 0.3, 0.008, 1.0, 0.3)
    if name == "click":
        return sfx.hit(900, 0.4, 0.01, 0.8, 0.35)
    if name == "pop":
        return sfx.hit(300, -0.4, 0.03, 0.2, 0.3)
    if name == "shutter":
        a, b = sfx.hit(2000, 0.1, 0.008, 1.0, 0.35), sfx.hit(1300, 0.1, 0.012, 1.0, 0.3)
        return np.concatenate([a, b])
    return sfx.SYNTH[name]()


def arrange(film, total):
    src = music.decode(HERE / film["track"])
    beat = 60 / film["bpm"]
    assert sum(b - a for a, b in film["bars"]) * 4 == total, "the bars do not cover the scenes"
    n = int(round(total * beat * SR))
    mix = np.zeros((n, 2))
    xf = int(0.012 * SR)
    at = 0.0
    for a, b in film["bars"]:
        i, length = int(round((film["first"] + a * 4 * beat) * SR)), int(round((b - a) * 4 * beat * SR))
        j = int(round(at * SR))
        seg = src[i : i + length + xf].copy()
        ramp = np.linspace(0, 1, xf)[:, None]
        if j:
            seg[:xf] *= ramp
        seg[-xf:] *= ramp[::-1]
        end = min(n, j + len(seg))
        mix[j:end] += seg[: end - j]
        at += (b - a) * 4 * beat
    fade = int(film["fade"] * SR)
    mix[-fade:] *= np.linspace(1, 0, fade)[:, None] ** 1.5
    return mix / max(1e-9, np.abs(mix).max())


def save(path, x):
    with wave.open(str(path), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype("<i2").tobytes())


def limit(x):
    knee = 0.55
    over = np.maximum(np.abs(x) - knee, 0)
    return np.sign(x) * (np.minimum(np.abs(x), knee) + (PEAK - knee) * np.tanh(over / (PEAK - knee)))


def build(name, film):
    out = HERE / "out" / name
    out.mkdir(parents=True, exist_ok=True)
    events, total = timeline(film)
    beat = 60 / film["bpm"]
    mix = arrange(film, total) * 0.8
    for b, n, _ in events:
        x = shot(n)
        if x.ndim == 1:
            x = np.stack([x, x], 1)
        # the loudest point of a swell falls on the beat; everything else starts on it
        i = int(round(b * beat * SR)) - (len(x) if n == "riser" else int(0.3 * SR) if n == "whoosh" else 0)
        x, i = x[max(0, -i) :], max(0, i)
        end = min(len(mix), i + len(x))
        mix[i:end] += x[: end - i] * LEVEL.get(n, 0.8)
    gain = 1.0
    for _ in range(4):
        save(out / "mix.wav", limit(mix * gain))
        gain *= 10 ** ((LUFS - music.lufs(out / "mix.wav")) / 20)
    timing = {
        "duration": round(total * beat, 4),
        "grid": {"bpm": film["bpm"], "beat": round(beat, 6), "offset": 0.0},
        "lead": "music",
        "lines": [],
        "poster": round(2 * beat, 3),
        "hits": {label: round(b * beat, 4) for b, _, label in events},
        "sounds": [{"t": round(b * beat, 4), "grid": True} for b, _, _ in events],
    }
    (out / "timing.json").write_text(json.dumps(timing, indent=1), encoding="utf-8")
    (out / "landings.json").write_text(json.dumps([{"name": k, "t": v} for k, v in timing["hits"].items()]), encoding="utf-8")
    for shape, (w, h) in SHAPES.items():
        cut = f"{name}-{shape}"
        page = PAGE.format(id=cut, w=w, h=h, d=timing["duration"], film=json.dumps(film), name=name, shape=shape)
        (HERE / f"{cut}.html").write_text(page, encoding="utf-8")


PAGE = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width={w}, height={h}">
<title>Edgepad: {id}</title>
<script src="https://cdn.jsdelivr.net/npm/gsap@3.14.2/dist/gsap.min.js"></script>
<link rel="stylesheet" href="film.css">
</head>
<body>
<div id="root" data-composition-id="{id}" data-start="0" data-duration="{d}" data-width="{w}" data-height="{h}">
  <canvas id="film-canvas" width="{w}" height="{h}"></canvas>
</div>
<script>window.CUT = {{ id: '{id}', film: '{name}', shape: '{shape}', w: {w}, h: {h}, data: {film} }};</script>
<script src="lib/ui/kit.js"></script>
<script src="lib/ui/icons.js"></script>
<script src="lib/ui/surface.js"></script>
<script src="lib/ui/screens.js"></script>
<script src="lib/ui/screens5a.js"></script>
<script src="lib/ui/screens5b.js"></script>
<script src="lib/ui/game.js"></script>
<script src="lib/ui/laptop.js"></script>
<script src="ui/screens6.js"></script>
<script src="ui/film.js"></script>
<script>window.__filmReady.then((tl) => {{ window.__timelines["{id}"] = tl; window.__hfForceTimelineRebind?.(); }});</script>
</body>
</html>
"""


def selftest():
    for name, film in json.loads((HERE / "cuts.json").read_text(encoding="utf-8")).items():
        events, total = timeline(film)
        assert sum(b - a for a, b in film["bars"]) * 4 == total, (name, total)
        assert all(abs(b * 4 - round(b * 4)) < 1e-9 for b, _, _ in events), name
        print(name, total, "beats", round(total * 60 / film["bpm"], 2), "s", len(events), "cues")


if __name__ == "__main__":
    selftest()
    if "--selftest" not in sys.argv:
        for name, film in json.loads((HERE / "cuts.json").read_text(encoding="utf-8")).items():
            build(name, film)
