"""Measure a rendered cut. Stdlib only; needs ffmpeg and ffprobe on PATH.

Usage: python qa.py <video.mp4> --timing <timing.json> [--vertical] [--vtt <file.vtt>] [--expect WxH] [--out DIR]

Measures: width, height, frame rate (ffprobe); frozen frames (freezedetect, noise 0.003, 1.5 s); integrated loudness
and true peak (ebur128, reported; a peak above -1 dBTP is flagged, not failed); for a vertical cut, safe-area overlay
PNGs at 0, 25, 50, 75 % and the last frame (the drawbox command of house-rules CONTENT-SPEC section 6); caption
coverage, the share of voiced time (word times in timing.json) that VTT cues cover.
Beat checks (motion-rules/sync.md), when timing.json has a grid: every hit within one frame of a sixteenth (all hits
with "lead": "music"; else at least 80 % of the `beat`/`snap` ones, old-style ones only counted); every landing in
--landings (window.__landings, from ui/beat.js) within two frames of its hit; and, reported only, whether the picture
moved in the 0.5 s before each named hit and calmed after it.
Writes qa.json and qa.md into DIR (default: next to the video). Exits 1 on a wrong size (when --expect is given), any
freeze longer than 1.5 s, a failed beat check, or no captions (no VTT cues, or coverage under 90 %) on a vertical cut
with a voice. A voice cut also fails when the voice is less than 15 dB over the bed in the spoken lines, measured on
the stems voice.mp3 and music.mp3 next to timing.json.

       python qa.py --landings-from <dumped-dom.html> <landings.json>
       python qa.py --selftest
"""
import argparse
import array
import html
import json
import math
import pathlib
import re
import subprocess
import sys

FREEZE_S = 1.5
PEAK_LIMIT = -1.0
MIN_COVERAGE = 0.9
MIN_OVER_BED = 15  # dB; music.py aims at 16
RATE = 44100
HIT_FRAMES, LAND_FRAMES = 1, 2  # one frame for hits: two would reach past half a sixteenth at 120 bpm, so nothing could fail
MIN_ON_GRID = 0.8  # with a voice
SMALL = (90, 160)  # the greyscale copy the motion report compares
BLOCK = 10  # its side of one block; a frame difference is that of the block that changed most
MOVED, CALM = 2.0, 0.6  # mean grey-level change of a block per frame; after the hit, under this share of the peak before it
BOX = (
    "drawbox=x=0:y=0:w=iw:h=214:color=red@0.45:t=fill,drawbox=x=0:y=1600:w=iw:h=320:color=red@0.45:t=fill,"
    "drawbox=x=0:y=0:w=152:h=ih:color=red@0.45:t=fill,drawbox=x=928:y=0:w=152:h=ih:color=red@0.45:t=fill,"
    "drawbox=x=0:y=640:w=iw:h=4:color=lime@0.8:t=fill"
)


def run(cmd):
    return subprocess.run(cmd, capture_output=True, text=True, check=False)


def probe(video):
    r = run(["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries",
             "stream=width,height,r_frame_rate:format=duration", "-of", "json", str(video)])
    data = json.loads(r.stdout)
    s = data["streams"][0]
    num, den = s["r_frame_rate"].split("/")
    return {"width": s["width"], "height": s["height"], "fps": round(int(num) / int(den), 3),
            "duration": float(data["format"]["duration"])}


def freezes(video, duration):
    r = run(["ffmpeg", "-hide_banner", "-i", str(video), "-vf", f"freezedetect=n=0.003:d={FREEZE_S}", "-an", "-f", "null", "-"])
    starts = [float(x) for x in re.findall(r"freeze_start: ([\d.]+)", r.stderr)]
    durs = [float(x) for x in re.findall(r"freeze_duration: ([\d.]+)", r.stderr)]
    out = [{"start": s, "duration": d} for s, d in zip(starts, durs)]
    if len(starts) > len(durs):  # a freeze that runs to the end has no freeze_end line
        out.append({"start": starts[-1], "duration": round(duration - starts[-1], 3)})
    return out


def loudness(video):
    r = run(["ffmpeg", "-hide_banner", "-i", str(video), "-vn", "-af", "ebur128=peak=true", "-f", "null", "-"])
    tail = r.stderr[r.stderr.rfind("Summary:"):]
    i = re.search(r"\n\s+I:\s+(-?[\d.]+) LUFS", tail)
    p = re.search(r"\n\s+Peak:\s+(-?[\d.]+) dBFS", tail)
    return {"integrated_lufs": float(i.group(1)) if i else None, "true_peak_dbtp": float(p.group(1)) if p else None}


def seconds(stamp):
    h, m, s = stamp.split(":")
    return int(h) * 3600 + int(m) * 60 + float(s)


def vtt_cues(path):
    if not path or not path.exists():
        return []
    return [(seconds(a), seconds(b)) for a, b in re.findall(r"([\d:.]+) --> ([\d:.]+)", path.read_text(encoding="utf-8"))]


def coverage(timing, cues):
    voiced = covered = 0.0
    for line in timing["lines"]:
        for _, a, b in line["words"]:
            voiced += b - a
            covered += sum(max(0.0, min(b, ce) - max(a, cs)) for cs, ce in cues)
    return round(min(covered / voiced, 1.0), 3) if voiced else 0.0


def stem(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-af", "pan=mono|c0=c0", "-ar", str(RATE), "-f", "f32le", "-"],
                         capture_output=True, check=True).stdout
    return array.array("f", raw)


def over_bed(voice, bed, lines, rate=RATE):
    """dB the voice's RMS sits above the bed's, over the spoken lines."""
    def power(x):
        return sum(v * v for line in lines for v in x[int(line["start"] * rate) : int(line["end"] * rate)])

    return 10 * math.log10(max(power(voice), 1e-12) / max(power(bed), 1e-12))


def bed_check(timing, folder):
    """(report lines, failures); nothing for a cut with no narration or no bed."""
    voice, bed = folder / "voice.mp3", folder / "music.mp3"
    if timing.get("lead") == "music" or not (timing.get("lines") and voice.exists() and bed.exists()):
        return [], []
    over = over_bed(stem(voice), stem(bed), timing["lines"])
    fails = [f"voice only {over:.1f} dB over the bed, need {MIN_OVER_BED}"] if over < MIN_OVER_BED else []
    return [f"voice over the bed in the spoken lines: {over:.1f} dB"], fails


def overlays(video, duration, out):
    out.mkdir(parents=True, exist_ok=True)
    names = []
    for label, t in (("0", 0.0), ("25", duration * 0.25), ("50", duration * 0.5), ("75", duration * 0.75), ("last", max(duration - 0.1, 0.0))):
        name = f"safe-{label}.png"
        run(["ffmpeg", "-v", "error", "-y", "-ss", f"{t:.3f}", "-i", str(video), "-frames:v", "1", "-vf", BOX, str(out / name)])
        names.append(name)
    return names


def landings_from(dom):
    """window.__landings as ui/beat.js mirrors it onto <html data-landings>, from a --dump-dom page."""
    m = re.search(r'<html[^>]*\sdata-landings="([^"]*)"', dom)
    return json.loads(html.unescape(m.group(1))) if m else []


def beat_checks(timing, landings, fps):
    """(report lines, failures)."""
    grid = timing.get("grid")
    if not grid:
        return ["beat checks skipped: no grid in timing.json"], []
    step = grid["beat"] / 4

    def off(t):
        d = (t - grid["offset"]) % step
        return min(d, step - d)

    tol = lambda frames: frames / fps + 0.001  # times are written to the millisecond
    every = timing.get("lead") == "music"
    sounds = timing.get("sounds", [])
    judged = [s for s in sounds if every or s["grid"]]
    late = [s["t"] for s in judged if off(s["t"]) > tol(HIT_FRAMES)]
    on = len(judged) - len(late)
    report, fails = [f"hits on the sixteenth grid: {on} of {len(judged)}"], []
    if not every:
        loose = [s for s in sounds if not s["grid"]]
        report.append(f"word cues with no beat or snap: {len(loose)}, {sum(off(s['t']) <= tol(HIT_FRAMES) for s in loose)} of them on the grid")
    if judged and on / len(judged) < (1.0 if every else MIN_ON_GRID):
        fails.append(f"{len(late)} hit(s) off the grid, first at {late[0]} s")
    if landings is None:
        report.append("landings not checked: none given")
        return report, fails
    hits, bad = timing.get("hits", {}), []
    for x in landings:
        name, t = x.get("name"), x["t"]
        if name is not None and name not in hits:
            bad.append(f"'{name}' is no hit")
        elif (abs(t - hits[name]) if name is not None else off(t)) > tol(LAND_FRAMES):
            bad.append(f"{name or 'unnamed'} lands at {t} s")
    report.append(f"landings on their hit: {len(landings) - len(bad)} of {len(landings)}")
    if bad:
        fails.append("landing(s) off the hit: " + "; ".join(bad[:3]))
    return report, fails


def moved_then_calmed(before, after):
    """From the frame differences up to a hit and after it: did it move, did it then settle."""
    peak = max(before, default=0.0)
    moved = peak > MOVED
    return moved, moved and bool(after) and sum(after) / len(after) < peak * CALM


def block_difference(x, y, w, h):
    """Mean grey-level change of the block that changed most: over the whole frame, a small moving object is lost."""
    worst = 0.0
    for top in range(0, h, BLOCK):
        for left in range(0, w, BLOCK):
            rows = [(r * w + left, r * w + min(left + BLOCK, w)) for r in range(top, min(top + BLOCK, h))]
            total = sum(abs(a - b) for i, j in rows for a, b in zip(x[i:j], y[i:j]))
            worst = max(worst, total / sum(j - i for i, j in rows))
    return worst


def differences(video, start, seconds_long, fps):
    w, h = SMALL
    r = subprocess.run(["ffmpeg", "-v", "error", "-ss", f"{max(start, 0):.3f}", "-t", f"{seconds_long:.3f}", "-i", str(video),
                        "-vf", f"fps={fps},scale={w}:{h},format=gray", "-f", "rawvideo", "-"], capture_output=True, check=False)
    frames = [r.stdout[i : i + w * h] for i in range(0, len(r.stdout) - w * h + 1, w * h)]
    return [block_difference(x, y, w, h) for x, y in zip(frames, frames[1:])]


def motion_report(video, hits, fps):
    out = []
    for name, t in sorted(hits.items(), key=lambda x: x[1]):
        d = differences(video, t - 0.5, 0.85, fps)
        k = int(round((t - max(t - 0.5, 0)) * fps))
        moved, calmed = moved_then_calmed(d[:k], d[k + 2 :])  # two frames of recovery
        out.append(f"motion at '{name}' ({t} s): " + ("moved, " + ("calmed" if calmed else "did not calm") if moved else "no movement"))
    return out


def selftest():
    timing = {"grid": {"beat": 0.5, "offset": 0.0}, "lead": "voice", "hits": {"a": 1.0},
              "sounds": [{"t": 1.0, "grid": True}, {"t": 1.56, "grid": False}]}
    report, fails = beat_checks(timing, [{"name": "a", "t": 1.033}], 30)
    assert not fails, fails
    report, fails = beat_checks(timing, [{"name": "a", "t": 1.1}], 30)
    assert fails and "landing" in fails[0], fails
    print(f"qa selftest: landing 100 ms late fails: {fails[0]}")
    off = {**timing, "lead": "music"}
    _, fails = beat_checks(off, [], 30)
    assert fails and "off the grid" in fails[0], fails
    print(f"qa selftest: music lead counts every hit: {fails[0]}")
    assert beat_checks({}, None, 30) == (["beat checks skipped: no grid in timing.json"], [])
    dom = '<html lang="en" data-landings="[{&quot;name&quot;:&quot;a&quot;,&quot;t&quot;:1}]"><body></body></html>'
    assert landings_from(dom) == [{"name": "a", "t": 1}] and landings_from("<html></html>") == []
    # a 4 px square that moves: under 0.5 grey levels over the whole 90 x 160 frame, plain in its own block
    w, h = SMALL
    a, b = bytearray(w * h), bytearray(w * h)
    for r in range(4):
        a[r * w : r * w + 4] = b[r * w + 4 : r * w + 8] = bytes([200]) * 4
    assert sum(abs(p - n) for p, n in zip(a, b)) / (w * h) < 0.5 and block_difference(a, b, w, h) > MOVED
    assert block_difference(a, a, w, h) == 0.0
    print(f"qa selftest: a small moving square reads {block_difference(a, b, w, h):.1f} in its block")
    assert moved_then_calmed([0.1, 6.0], [0.2]) == (True, True) and moved_then_calmed([0.1], [0.1]) == (False, False)
    assert moved_then_calmed([6.0], [5.0]) == (True, False)
    lines = [{"start": 0.0, "end": 1.0}]
    loud, bed = [0.5] * 100, [0.05] * 100
    assert abs(over_bed(loud, bed, lines, 100) - 20) < 0.01 and over_bed(loud, [0.125] * 100, lines, 100) < MIN_OVER_BED
    print("qa selftest: a bed 12 dB under the voice fails")
    print("qa selftest: pass")


def main():
    if sys.argv[1:] == ["--selftest"]:
        return selftest()
    if sys.argv[1:2] == ["--landings-from"]:
        found = landings_from(pathlib.Path(sys.argv[2]).read_text(encoding="utf-8"))
        pathlib.Path(sys.argv[3]).write_text(json.dumps(found), encoding="utf-8")
        print(f"landings: {len(found)}")
        return 0
    ap = argparse.ArgumentParser()
    ap.add_argument("video", type=pathlib.Path)
    ap.add_argument("--timing", type=pathlib.Path, required=True)
    ap.add_argument("--vertical", action="store_true")
    ap.add_argument("--vtt", type=pathlib.Path)
    ap.add_argument("--expect", help="WIDTHxHEIGHT the video must be")
    ap.add_argument("--out", type=pathlib.Path)
    ap.add_argument("--landings", type=pathlib.Path)
    a = ap.parse_args()
    out = a.out or a.video.parent
    out.mkdir(parents=True, exist_ok=True)
    timing = json.loads(a.timing.read_text(encoding="utf-8"))
    vtt = a.vtt or next(iter(sorted(a.timing.parent.glob("*.en.vtt"))), None)

    info = probe(a.video)
    result = {"video": a.video.name, **info, "freezes": freezes(a.video, info["duration"]), **loudness(a.video)}
    result["peak_flag"] = result["true_peak_dbtp"] is not None and result["true_peak_dbtp"] > PEAK_LIMIT
    result["caption_coverage"] = coverage(timing, vtt_cues(vtt))
    if a.vertical:
        result["overlays"] = overlays(a.video, info["duration"], out / f"{a.video.stem}-safe")

    fails = []
    if a.expect and f"{info['width']}x{info['height']}" != a.expect:
        fails.append(f"size {info['width']}x{info['height']}, expected {a.expect}")
    voiced = timing.get("lead") != "music"
    landings = json.loads(a.landings.read_text(encoding="utf-8")) if a.landings else None
    sync, sync_fails = beat_checks(timing, landings, info["fps"])
    if timing.get("grid"):
        sync += motion_report(a.video, timing.get("hits", {}), info["fps"])
    mixed, mix_fails = bed_check(timing, a.timing.parent)
    sync += mixed
    fails += mix_fails
    result["sync"] = sync
    fails += sync_fails
    long = [f for f in result["freezes"] if f["duration"] > FREEZE_S]
    if long:
        fails.append(f"{len(long)} freeze(s) over {FREEZE_S} s, first at {long[0]['start']} s")
    if a.vertical and voiced and result["caption_coverage"] < MIN_COVERAGE:
        fails.append(f"captions cover {result['caption_coverage']:.0%} of voiced time, need {MIN_COVERAGE:.0%}")
    result["fails"] = fails
    (out / "qa.json").write_text(json.dumps(result, indent=1), encoding="utf-8")
    md = [f"# QA: {a.video.name}", "",
          f"- size {info['width']}x{info['height']} at {info['fps']} fps, {info['duration']:.1f} s",
          f"- loudness {result['integrated_lufs']} LUFS integrated, true peak {result['true_peak_dbtp']} dBTP"
          + (" (FLAG: above -1 dBTP)" if result["peak_flag"] else ""),
          f"- freezes over {FREEZE_S} s: {len(long)}",
          f"- caption coverage {result['caption_coverage']:.0%}" if voiced else "- caption coverage: skipped, no narration",
          *[f"- {x}" for x in sync]]
    if a.vertical:
        md.append("- safe-area overlays: " + ", ".join(result["overlays"]))
    md += ["", "Result: " + ("FAIL: " + "; ".join(fails) if fails else "pass")]
    (out / "qa.md").write_text("\n".join(md) + "\n", encoding="utf-8")
    print("\n".join(md))
    return 1 if fails else 0


if __name__ == "__main__":
    sys.exit(main())
