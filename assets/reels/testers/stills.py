"""CI only: stills taken from the real timelines with headless Chrome, after sound.py.

Per scene a frame just before the hit, on it and settled; both covers; both post images; one contact sheet per reel; one
settled frame per scene in 3:4 and 16:9. out/cues.json holds the cue table with the measured gap between the frame where
the picture stops and the attack of the sound.
"""
import html
import json
import pathlib
import re
import subprocess

from PIL import Image, ImageDraw

HERE = pathlib.Path(__file__).parent
OUT = HERE / "out"
CHROME = ["google-chrome", "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1",
          "--allow-file-access-from-files", "--virtual-time-budget=20000"]
PAGE = (HERE / "index.html").resolve().as_uri()


def shot(query, path, w=1080, h=1920):
    path = path.resolve()
    subprocess.run([*CHROME, f"--window-size={w},{h + 200}", f"--screenshot={path}", f"{PAGE}?{query}&w={w}&h={h}"],
                   check=True, timeout=90, capture_output=True)
    img = Image.open(path).convert("RGB").crop((0, 0, w, h))
    img.save(path)
    # A frame with nothing but ground means the page failed to draw.
    if len(img.resize((108, 192)).getcolors(30000) or range(30000)) < 20:
        raise SystemExit(f"{path.name}: blank still")
    return img


# First the measurement, which also surfaces any script error before 80 screenshots are taken.
dom = subprocess.run([*CHROME, "--dump-dom", f"{PAGE}?dump=1"], check=True, timeout=240, capture_output=True, text=True).stdout
found = re.search(r'<pre id="dump">(.*?)</pre>', dom, re.S)
if not found:
    raise SystemExit("stills: the page wrote no measurement")
stops = json.loads(html.unescape(found.group(1)))
if "error" in stops:
    raise SystemExit(f"stills: {stops['error']}")

(OUT / "stills").mkdir(parents=True, exist_ok=True)
table = {}
for reel in ("a",):  # reel B is on hold
    report = json.loads((OUT / reel / "report.json").read_text(encoding="utf-8"))
    timing = json.loads((OUT / reel / "timing.json").read_text(encoding="utf-8"))
    lines, hits, dur = timing["lines"], report["hits"], report["seconds"]
    starts = [0 if i == 0 else line["start"] - 0.2 for i, line in enumerate(lines)]
    rows = []
    for c in report["cues"]:
        stop = stops[reel][c["name"]]
        attack = report["attacks"][c["name"]]
        rows.append({"time": hits[c["name"]], "word": c["word"], "what": c["what"], "sound": c["snd"] + (f" after {c['lead']}" if c.get("lead") else ""),
                     "gap_ms": None if stop is None else round((stop - attack) * 1000)})
    scenes = []
    for c in (c for c in report["cues"] if "scene" in c):
        i = c["scene"] - 1
        end = starts[i + 1] if i + 1 < len(starts) else dur
        last = max(hits[x["name"]] for x in report["cues"] if x["line"] == c["line"])
        times = {"before": hits[c["name"]] - 0.25, "hit": hits[c["name"]], "settled": min(last + 0.55, end - 0.05)}
        if c["scene"] == 8 and reel == "a":
            times["settled"] = min(last + 0.55, dur - 0.5)
        imgs = {k: shot(f"reel={reel}&t={t:.3f}", OUT / "stills" / f"reel-{reel}-{c['scene']:02d}-{k}.png") for k, t in times.items()}
        for tag, w, h in (("3x4", 1080, 1440), ("16x9", 1920, 1080)):
            p = OUT / "stills" / f"reel-{reel}-{c['scene']:02d}-{tag}.png"
            shot(f"reel={reel}&t={times['settled']:.3f}", p, w, h).resize((w // 3, h // 3), Image.LANCZOS).save(p)
        scenes.append({"scene": c["scene"], "line": lines[i]["text"], "start": round(starts[i], 3),
                       "times": {k: round(t, 3) for k, t in times.items()}, "moves": c["what"], "tiles": imgs})
    shot(f"reel={reel}&t=cover", OUT / "stills" / f"reel-{reel}-cover.png")
    tw, th, pad = 360, 640, 16
    sheet = Image.new("RGB", (3 * (tw + pad) + pad, len(scenes) * (th + 36 + pad) + pad), (0, 0, 0))
    draw = ImageDraw.Draw(sheet)
    for r, s in enumerate(scenes):
        y = pad + r * (th + 36 + pad)
        for col, k in enumerate(("before", "hit", "settled")):
            x = pad + col * (tw + pad)
            draw.text((x, y + 6), f"reel {reel.upper()} scene {s['scene']}  {k}  {s['times'][k]:.2f}s", fill=(255, 255, 255), font_size=22)
            sheet.paste(s["tiles"][k].resize((tw, th), Image.LANCZOS), (x, y + 36))
        del s["tiles"]
    sheet.save(OUT / f"reel-{reel}-sheet.png")
    table[reel] = {"scenes": scenes, "cues": rows, **{k: report[k] for k in ("seconds", "mix_lufs", "mix_true_peak", "voice_lufs", "music_under_voice_db")}}
    for r in rows:
        print(reel, f"{r['time']:6.2f}  {r['word']:10}  {r['sound']:18}  gap {r['gap_ms']} ms")

for w, h in ((1080, 1350), (1600, 900)):
    shot("t=post", OUT / f"post-{w}x{h}.png", w, h)
(OUT / "cues.json").write_text(json.dumps(table, indent=1), encoding="utf-8")
