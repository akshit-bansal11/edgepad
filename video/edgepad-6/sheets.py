"""CI only: review frames for the critic, with ffmpeg.

Usage: python sheets.py <video.mp4> <landings.json> <timing.json> <out-dir>

Writes <cut>-ends.jpg (first and last frame) and, per landing group, <cut>-beat-<n>-<time>s.jpg: four frames, just before
the group's first landing, on it, on its last and just after. Landings no more than a beat apart are one group.
"""
import json
import pathlib
import subprocess
import sys
import tempfile


def groups(times, beat):
    out = []
    for t in sorted(set(times)):
        if out and t - out[-1][1] <= 1.05 * beat:
            out[-1][1] = t
        else:
            out.append([t, t])
    return out


def sheet(video, times, end, path):
    with tempfile.TemporaryDirectory() as d:
        for i, t in enumerate(times):
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", f"{min(max(t, 0), end):.3f}", "-i", video,
                            "-frames:v", "1", "-vf", "scale=360:-2", f"{d}/{i}.png"], check=True)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", f"{d}/%d.png", "-vf", f"tile={len(times)}x1:padding=8:color=gray",
                        "-frames:v", "1", "-q:v", "3", str(path)], check=True)


def main():
    video, landings, timing, out = sys.argv[1:]
    timing = json.loads(pathlib.Path(timing).read_text(encoding="utf-8"))
    beat = timing.get("grid", {}).get("beat", 0.5)
    end = timing["duration"] - 0.05  # the last frame
    out, name = pathlib.Path(out), pathlib.Path(video).stem
    sheet(video, [0, end], end, out / f"{name}-ends.jpg")
    found = groups([x["t"] for x in json.loads(pathlib.Path(landings).read_text(encoding="utf-8"))], beat)
    for n, (first, last) in enumerate(found, 1):
        last = max(last, first + 0.1)
        sheet(video, [first - 0.18, first, last, last + 0.25], end, out / f"{name}-beat-{n:02d}-{first:.2f}s.jpg")
    print(f"sheets {name}: {len(found)} landing groups")


if __name__ == "__main__":
    main()
