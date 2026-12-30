"""CI only: a still of every beat and both covers with headless Chrome, and one contact sheet per reel."""
import json
import pathlib
import subprocess

from PIL import Image, ImageDraw

HERE = pathlib.Path(__file__).parent
OUT = HERE / "out"
W, H = 1080, 1920


def shot(reel, beat, path, w=W, h=H):
    subprocess.run(
        ["google-chrome", "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1",
         "--allow-file-access-from-files", f"--window-size={w},{h + 200}", "--virtual-time-budget=5000",
         f"--screenshot={path}", f"{(HERE / 'index.html').resolve().as_uri()}?reel={reel}&beat={beat}&w={w}&h={h}"],
        check=True, timeout=60, capture_output=True,
    )
    Image.open(path).convert("RGB").crop((0, 0, w, h)).save(path)


(OUT / "stills").mkdir(parents=True, exist_ok=True)
for reel in ("a", "b"):
    script = json.loads((HERE / "scripts" / f"{reel}.json").read_text(encoding="utf-8"))
    count = sum(len(c["lines"]) for c in script["chapters"])
    paths = []
    for beat in range(count + 1):
        name = "cover" if beat == 0 else f"{beat:02d}"
        paths.append((name, OUT / "stills" / f"reel-{reel}-{name}.png"))
        shot(reel, beat, paths[-1][1].resolve())
    # A frame with nothing but ground means the page failed to draw: fail the job rather than ship blank stills.
    for name, p in paths:
        if len(Image.open(p).resize((108, 192)).getcolors(20000) or range(20000)) < 40:
            raise SystemExit(f"{p.name}: blank still")
    cols, tw, th, pad = 4, 360, 640, 20
    rows = -(-len(paths) // cols)
    sheet = Image.new("RGB", (cols * (tw + pad) + pad, rows * (th + 40 + pad) + pad), (0, 0, 0))
    draw = ImageDraw.Draw(sheet)
    for i, (name, p) in enumerate(paths):
        x, y = pad + (i % cols) * (tw + pad), pad + (i // cols) * (th + 40 + pad)
        draw.text((x, y + 8), f"reel {reel.upper()}  {name}", fill=(255, 255, 255), font_size=24)
        sheet.paste(Image.open(p).resize((tw, th), Image.LANCZOS), (x, y + 40))
    sheet.save(OUT / f"reel-{reel}-sheet.png")

# The post image, finished files at full size.
for w, h in ((1080, 1350), (1600, 900)):
    shot("a", "post", (OUT / f"post-{w}x{h}.png").resolve(), w, h)

# The other two shapes the render makes, as one sheet each, to see that their layouts hold.
for reel in ("a", "b"):
    count = len(list((OUT / "stills").glob(f"reel-{reel}-[0-9]*.png")))
    for tag, w, h in (("3x4", 1080, 1440), ("16x9", 1920, 1080)):
        tiles = []
        for beat in range(1, count + 1):
            p = (OUT / "shape.png").resolve()
            shot(reel, beat, p, w, h)
            tiles.append(Image.open(p).resize((w // 3, h // 3), Image.LANCZOS))
        cols = 4 if w < h else 3
        sheet = Image.new("RGB", (cols * (w // 3 + 10), -(-count // cols) * (h // 3 + 10)), (0, 0, 0))
        for i, t in enumerate(tiles):
            sheet.paste(t, ((i % cols) * (w // 3 + 10), (i // cols) * (h // 3 + 10)))
        sheet.save(OUT / f"shape-{reel}-{tag}.png")
(OUT / "shape.png").unlink()
