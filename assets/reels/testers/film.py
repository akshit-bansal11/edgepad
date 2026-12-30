"""CI only: reel A from film.js in headless Chrome. No dependencies beyond Chrome and ffmpeg.

    python film.py frames    out/frames/*.png: the reviewed seconds, each move's middle, the cover and both post images
    python film.py render    out/render/: the 9:16 film with audio/a2-mix.mp3, a small copy, sheet, cover, posts, report.txt

The page is served from the repo, draws each picture and posts it back here; video frames go straight into ffmpeg.
"""
import functools
import http.server
import json
import pathlib
import subprocess
import sys
import threading
import time

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[2]
MIX = HERE / "audio" / "a2-mix.mp3"
FPS = 30
# The reviewed seconds, then the middle of each move of the phone.
TIMES = [0.0, 1.2, 3.0, 4.6, 5.4, 6.6, 8.6, 11.6, 12.8, 13.3, 13.9, 15.2, 17.2, 19.5, 20.6, 21.3, 23.5, 24.5]
MIDS = [2.7, 3.5, 6.15, 7.05, 12.33, 14.63, 20.28, 22.02, 23.15]
COVER = 1.2
POSTS = [("post-1080x1350", "post45"), ("post-1600x900", "post169")]


def shoot(query, out, video=None, limit=420):
    """Opens the film with `query` and saves what it posts: stills into `out`, frames into the `video` process."""
    done, errors, frames = threading.Event(), [], [0]

    class Handler(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *a):
            pass

        def do_POST(self):
            body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
            if self.path.startswith("/still/"):
                (out / f"{pathlib.Path(self.path).name}.png").write_bytes(body)
            elif self.path == "/frame":
                video.stdin.write(body)
                frames[0] += 1
            elif self.path == "/error":
                errors.append(body.decode(errors="replace"))
                done.set()
            else:
                done.set()
            self.send_response(200)
            self.send_header("Content-Length", "0")
            self.end_headers()

    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Handler, directory=str(ROOT)))
    threading.Thread(target=server.serve_forever, daemon=True).start()
    url = f"http://127.0.0.1:{server.server_port}/{HERE.relative_to(ROOT).as_posix()}/film.html?{query}"
    chrome = subprocess.Popen(["google-chrome", "--headless=new", "--disable-gpu", "--hide-scrollbars", "--no-first-run",
                               "--user-data-dir=/tmp/reel-chrome", url], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    ok = done.wait(limit)
    chrome.terminate()
    chrome.wait(30)
    server.shutdown()
    if errors or not ok:
        raise SystemExit(f"film: {errors[0] if errors else f'no answer from the page in {limit} s'}")
    return frames[0]


def ff(*args):
    return subprocess.run(["ffmpeg", "-y", "-hide_banner", *args], check=True, capture_output=True, text=True).stderr


def stills(out, items, limit=120):
    out.mkdir(parents=True, exist_ok=True)
    shoot("stills=" + ",".join(f"{n}:{w}" for n, w in items), out, limit=limit)
    for name, _ in items:
        print(f"film: {name} {(out / f'{name}.png').stat().st_size} bytes")


def frames_mode():
    out = HERE / "out" / "frames"
    stills(out, sorted((f"t{t:05.2f}", t) for t in TIMES) + [(f"move-{t:05.2f}", t) for t in MIDS] + [("cover", COVER), *POSTS])


def render_mode():
    out = HERE / "out" / "render"
    out.mkdir(parents=True, exist_ok=True)
    film, small = out / "edgepad-testers-9x16.mp4", out / "edgepad-testers-9x16-small.mp4"
    started = time.time()
    video = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "image2pipe", "-framerate", str(FPS), "-i", "-", "-i", str(MIX),
                              "-map", "0:v", "-map", "1:a", "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p",
                              "-c:a", "aac", "-b:a", "256k", "-movflags", "+faststart", str(film)], stdin=subprocess.PIPE)
    count = shoot(f"video={FPS}", out, video=video, limit=420)
    video.stdin.close()
    if video.wait(120):
        raise SystemExit("film: ffmpeg failed")
    took = time.time() - started
    stills(out, [("cover", COVER), *POSTS], limit=60)
    ff("-i", str(film), "-vf", "scale=540:960", "-c:v", "libx264", "-crf", "26", "-c:a", "aac", "-b:a", "128k", "-movflags", "+faststart", str(small))
    ff("-i", str(film), "-vf", "fps=1,scale=270:480,tile=7x4:padding=6", "-frames:v", "1", str(out / "contact-sheet.png"))
    probe = json.loads(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration,size:stream=codec_name,width,height,r_frame_rate",
                                       "-of", "json", str(film)], check=True, capture_output=True, text=True).stdout)
    log = ff("-i", str(film), "-af", "loudnorm=print_format=json", "-vn", "-f", "null", "-")
    loud = json.JSONDecoder().raw_decode(log, log.rindex("{"))[0]
    frozen = [line.split("] ", 1)[1] for line in ff("-i", str(film), "-vf", "freezedetect=n=-60dB:d=1.5", "-an", "-f", "null", "-").splitlines()
              if "lavfi.freezedetect" in line]
    report = [f"frames drawn: {count} in {took:.0f} s", f"format: {json.dumps(probe['format'])}", f"streams: {json.dumps(probe['streams'])}",
              f"loudness: {loud['input_i']} LUFS", f"true peak: {loud['input_tp']} dBTP", f"small copy: {small.stat().st_size} bytes",
              f"frozen over 1.5 s: {frozen or 'none'}"]
    (out / "report.txt").write_text("\n".join(report) + "\n", encoding="utf-8")
    print("\n".join(report))


if __name__ == "__main__":
    render_mode() if sys.argv[1] == "render" else frames_mode()
