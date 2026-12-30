"""CI only: the style frames of reel A, taken with headless Chrome. No voice, music or mix.  -> out/frames/*.png"""
import pathlib
import subprocess

from PIL import Image

HERE = pathlib.Path(__file__).parent
OUT = HERE / "out" / "frames"
CHROME = ["google-chrome", "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1",
          "--allow-file-access-from-files", "--virtual-time-budget=20000"]

OUT.mkdir(parents=True, exist_ok=True)
page = (HERE / "frames.html").resolve().as_uri()
for name, f, w, h in (("frame-1", "1", 1080, 1920), ("frame-2", "2", 1080, 1920), ("frame-6", "6", 1080, 1920), ("surface-1600x720", "ui", 1600, 720)):
    path = (OUT / f"{name}.png").resolve()
    subprocess.run([*CHROME, f"--window-size={w},{h + 200}", f"--screenshot={path}", f"{page}?f={f}"], check=True, timeout=60, capture_output=True)
    # Headless Chrome's window is a little taller than its page, so the shot is taken tall and cut to size.
    Image.open(path).convert("RGB").crop((0, 0, w, h)).save(path)
    print(f"frames: {name} {path.stat().st_size} bytes")
