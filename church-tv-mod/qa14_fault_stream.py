#!/usr/bin/env python3
"""Synthetic HLS source; a local marker simulates a transient HTTP outage."""
import re
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

segment = Path('hls/sample.ts').read_bytes()
started = time.monotonic()
marker = Path('qa14-offline')

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if marker.exists():
            self.send_error(503)
            return
        if self.path in ('/', '/live.m3u8'):
            seq = max(0, int((time.monotonic() - started) / 2))
            first = max(0, seq - 3)
            rows = ['#EXTM3U', '#EXT-X-VERSION:3', '#EXT-X-TARGETDURATION:2',
                    '#EXT-X-MEDIA-SEQUENCE:' + str(first)]
            for n in range(first, seq + 1):
                rows += ['#EXTINF:2.0,', 'part%08d.ts' % n]
            body = ('\n'.join(rows) + '\n').encode()
            mime = 'application/vnd.apple.mpegurl'
        elif re.fullmatch(r'/part[0-9]+\.ts', self.path):
            body, mime = segment, 'video/mp2t'
        else:
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header('Content-Type', mime)
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        try:
            self.wfile.write(body)
        except BrokenPipeError:
            pass
    def log_message(self, *args):
        pass

ThreadingHTTPServer(('0.0.0.0', 8765), Handler).serve_forever()
