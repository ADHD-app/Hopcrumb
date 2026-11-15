#!/usr/bin/env python3
"""Local stand-in for the model bucket (plan §6.8), for device tests of the helper download.

Serves <root>/<path> with what the app relies on from R2: Range (206), If-Range against a strong ETag, 416 past the
end, Content-Length. Python's http.server has no Range support, hence this file.

    scripts/fetch-models.sh primary                 # puts the verified file in build/models/v1/
    scripts/serve-models.py --rate 8                # 8 MB/s, so pause / resume / kill can be watched
    adb -s <serial> reverse tcp:8765 tcp:8765
    ./gradlew :androidApp:installDebug -Phopcrumb.modelBaseUrl=http://127.0.0.1:8765/v1/

Debug builds allow cleartext to 127.0.0.1 only (androidApp/src/debug/res/xml/network_security_config.xml).
Options: --drop-after MB closes the first transfer after that many MB (tests resume after a dropped connection).
"""
import argparse
import hashlib
import os
import re
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

CHUNK = 64 * 1024


def make_handler(root, rate_bytes, drop_after):
    state = {"dropped": False}

    class Handler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def handle(self):
            # A paused, cancelled or killed app drops the socket mid-transfer; that's expected, not an error.
            try:
                super().handle()
            except ConnectionError:
                self.log_message("client went away")

        def do_HEAD(self):
            self.serve(head=True)

        def do_GET(self):
            self.serve(head=False)

        def serve(self, head):
            rel = os.path.normpath(self.path.split("?", 1)[0]).lstrip("/")
            path = os.path.join(root, rel)
            if rel.startswith("..") or not os.path.isfile(path):
                return self.reply(404)
            size = os.path.getsize(path)
            st = os.stat(path)
            etag = '"%s"' % hashlib.sha1(f"{rel}:{size}:{st.st_mtime_ns}".encode()).hexdigest()[:16]
            start, end, status = 0, size - 1, 200
            rng = self.headers.get("Range")
            if_range = self.headers.get("If-Range")
            if rng and (if_range is None or if_range == etag):
                m = re.fullmatch(r"bytes=(\d+)-(\d*)", rng.strip())
                if not m:
                    return self.reply(416, {"Content-Range": f"bytes */{size}"})
                start = int(m.group(1))
                if m.group(2):
                    end = min(int(m.group(2)), size - 1)
                if start >= size:
                    return self.reply(416, {"Content-Range": f"bytes */{size}"})
                status = 206
            length = end - start + 1
            headers = {
                "Content-Type": "application/octet-stream",
                "Content-Length": str(length),
                "Accept-Ranges": "bytes",
                "ETag": etag,
                "Cache-Control": "public, max-age=31536000, immutable",
            }
            if status == 206:
                headers["Content-Range"] = f"bytes {start}-{end}/{size}"
            self.send_response(status)
            for k, v in headers.items():
                self.send_header(k, v)
            self.end_headers()
            if head:
                return
            sent = 0
            began = time.monotonic()
            limit = drop_after if (drop_after and not state["dropped"]) else None
            with open(path, "rb") as f:
                f.seek(start)
                while sent < length:
                    data = f.read(min(CHUNK, length - sent))
                    if not data:
                        break
                    try:
                        self.wfile.write(data)
                    except (BrokenPipeError, ConnectionResetError):
                        self.log_message("client went away after %d bytes", sent)
                        return
                    sent += len(data)
                    if limit and sent >= limit:
                        state["dropped"] = True
                        self.log_message("dropping the connection after %d bytes (--drop-after)", sent)
                        self.close_connection = True
                        return
                    if rate_bytes:
                        ahead = sent / rate_bytes - (time.monotonic() - began)
                        if ahead > 0:
                            time.sleep(ahead)

        def reply(self, code, extra=None):
            self.send_response(code)
            for k, v in (extra or {}).items():
                self.send_header(k, v)
            self.send_header("Content-Length", "0")
            self.end_headers()

        def log_message(self, fmt, *args):
            sys.stderr.write("%s %s\n" % (time.strftime("%H:%M:%S"), fmt % args))

    return Handler


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--root", default=os.path.join(here, "..", "build", "models"))
    p.add_argument("--port", type=int, default=8765)
    p.add_argument("--rate", type=float, default=0, help="MB/s limit per transfer (0 = unlimited)")
    p.add_argument("--drop-after", type=float, default=0, help="MB after which the first transfer is cut")
    a = p.parse_args()
    root = os.path.abspath(a.root)
    handler = make_handler(root, int(a.rate * 1_000_000), int(a.drop_after * 1_000_000))
    print(f"Serving {root} on http://127.0.0.1:{a.port}/ (rate {a.rate or 'unlimited'} MB/s)", flush=True)
    ThreadingHTTPServer(("127.0.0.1", a.port), handler).serve_forever()


if __name__ == "__main__":
    main()
