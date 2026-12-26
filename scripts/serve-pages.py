"""Serves desktop/ui under the content policy of the app (tauri.conf.json), for the pictures of the pages in CI."""

import functools
import http.server
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent / "desktop"
CSP = json.loads((ROOT / "app" / "tauri.conf.json").read_text(encoding="utf-8"))["app"]["security"]["csp"]


class Pages(http.server.SimpleHTTPRequestHandler):
    def end_headers(self):
        self.send_header("Content-Security-Policy", CSP)
        super().end_headers()


http.server.ThreadingHTTPServer(("127.0.0.1", 8765), functools.partial(Pages, directory=str(ROOT / "ui"))).serve_forever()
