#!/usr/bin/env python3
"""QA-only continuous unencrypted HLS feed. Never contacts church servers."""
import argparse
import re
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

CHUNK=65536

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--sample",required=True)
    parser.add_argument("--port",type=int,default=8765)
    args=parser.parse_args()
    segment=Path(args.sample).read_bytes()
    assert segment and segment[0]==0x47, "expected MPEG-TS sample"
    started=time.monotonic()
    class Handler(BaseHTTPRequestHandler):
        protocol_version="HTTP/1.1"
        def _write_body(self,body):
            for i in range(0,len(body),CHUNK):
                self.wfile.write(body[i:i+CHUNK])
            self.wfile.flush()
        def send_entity(self,body,kind,playlist=False):
            total=len(body)
            rng=self.headers.get("Range")
            if playlist:
                if rng:
                    self.send_response(416)
                    self.send_header("Content-Type",kind)
                    self.send_header("Content-Range",f"bytes */{total}")
                    self.send_header("Accept-Ranges","none")
                    self.send_header("Cache-Control","no-cache")
                    self.send_header("Connection","close")
                    self.end_headers()
                    return
                self.send_response(200)
                self.send_header("Content-Type",kind)
                self.send_header("Content-Length",str(total))
                self.send_header("Accept-Ranges","none")
                self.send_header("Cache-Control","no-cache")
                self.send_header("Connection","close")
                self.end_headers()
                self._write_body(body)
                return
            if rng:
                m=re.fullmatch(r"bytes=(\d+)-(\d*)",rng.strip())
                if m:
                    start=int(m.group(1))
                    tail=m.group(2)
                    if start>=total:
                        self.send_response(416)
                        self.send_header("Content-Type",kind)
                        self.send_header("Content-Range",f"bytes */{total}")
                        self.send_header("Accept-Ranges","bytes")
                        self.send_header("Connection","close")
                        self.end_headers()
                        return
                    end=int(tail) if tail else total-1
                    end=min(end,total-1)
                    if start<=end:
                        chunk=body[start:end+1]
                        self.send_response(206)
                        self.send_header("Content-Type",kind)
                        self.send_header("Content-Length",str(len(chunk)))
                        self.send_header("Content-Range",f"bytes {start}-{end}/{total}")
                        self.send_header("Accept-Ranges","bytes")
                        self.send_header("Connection","close")
                        self.end_headers()
                        self._write_body(chunk)
                        return
            self.send_response(200)
            self.send_header("Content-Type",kind)
            self.send_header("Content-Length",str(total))
            self.send_header("Accept-Ranges","bytes")
            self.send_header("Cache-Control","no-store")
            self.send_header("Connection","close")
            self.end_headers()
            self._write_body(body)
        def do_GET(self):
            if self.path in ("/live.m3u8","/"):
                seq=max(0,int((time.monotonic()-started)/2))
                first=max(0,seq-3)
                lines=["#EXTM3U","#EXT-X-VERSION:3","#EXT-X-TARGETDURATION:2",
                       "#EXT-X-MEDIA-SEQUENCE:"+str(first)]
                # Only publish closed segments; the live edge stays off the playlist.
                for n in range(first,max(first,seq)):
                    lines.extend(["#EXTINF:2.0,",f"part{n:08d}.ts"])
                body=("\n".join(lines)+"\n").encode()
                kind="application/vnd.apple.mpegurl"
                try:self.send_entity(body,kind,playlist=True)
                except BrokenPipeError:pass
            elif re.fullmatch(r"/part[0-9]+\.ts",self.path):
                body=segment
                kind="video/mp2t"
                try:self.send_entity(body,kind,playlist=False)
                except BrokenPipeError:pass
            else:
                self.send_error(404)
        def log_message(self,fmt,*args):
            return
    ThreadingHTTPServer.allow_reuse_address=True
    server=ThreadingHTTPServer(("0.0.0.0",args.port),Handler)
    print("QA6_STREAM_READY",args.port,len(segment),flush=True)
    server.serve_forever()

if __name__=="__main__":
    main()