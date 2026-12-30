"""CI only: write render.html, the HyperFrames composition for one reel at one shape, from index.html.

    python compose.py <reel> <width> <height>     (after voice.py take <reel>)
"""
import json
import pathlib
import shutil
import sys

HERE = pathlib.Path(__file__).parent
reel, w, h = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
out = f"out/{reel}"
dur = json.loads((HERE / out / "timing.json").read_text(encoding="utf-8"))["duration"]
page = (HERE / "index.html").read_text(encoding="utf-8")
# The renderer serves this folder only, so the shared UI and font are copied in for the run (not committed).
for part in ("ui", "brand"):
    shutil.copytree(HERE / "../../video" / part, HERE / "shared" / part, dirs_exist_ok=True)
page = page.replace("../../video/", "shared/")
page = page.replace(
    "<!--HEAD-->",
    '<script src="https://cdn.jsdelivr.net/npm/gsap@3.14.2/dist/gsap.min.js"></script>\n'
    f"<script>window.CUT = {{ reel: '{reel}', w: {w}, h: {h} }};</script>\n<script src=\"{out}/timing.js\"></script>",
)
page = page.replace("<!--ROOT-->", f'<div id="root" data-composition-id="reel" data-start="0" data-duration="{dur}" data-width="{w}" data-height="{h}">')
page = page.replace(
    "<!--AUDIO-->",
    f'<audio id="voice" src="{out}/voice.mp3" data-start="0" data-track-index="0"></audio>\n'
    f'<audio id="music" src="{out}/music.mp3" data-start="0" data-track-index="1" data-volume="0.2"></audio>',
)
page = page.replace("<!--/ROOT-->", "</div>")
(HERE / "render.html").write_text(page, encoding="utf-8")
