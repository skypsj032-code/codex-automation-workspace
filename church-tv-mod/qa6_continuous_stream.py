#!/usr/bin/env python3
"""QA-only continuous unencrypted HLS feed. Never contacts church servers."""
import argparse
import re
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--sample",required=True)
    parser.add_argument("--port",type=int,default=8765)
    args=parser.parse_args()
    segment=Path(args.sample).read_bytes()
    assert segment and segment[0]==0x47, "expected MPEG-TS sample"
    started=time.monotonic()
    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            if self.path in ("/live.m3u8","/"):
                seq=max(0,int((time.monotonic()-started)/2))
                first=max(0,seq-3)
                lines=["#EXTM3U","#EXT-X-VERSION:3","#EXT-X-TARGETDURATION:2",
                       "#EXT-X-MEDIA-SEQUENCE:"+str(first)]
                for n in range(first,seq+1):
                    lines.extend(["#EXTINF:2.0,",f"part{n:08d}.ts"])
                body=("\n".join(lines)+"\n").encode()
                kind="application/vnd.apple.mpegurl"
            elif re.fullmatch(r"/part[0-9]+\.ts",self.path):
                body=segment
                kind="video/mp2t"
            else:
                self.send_error(404);return
            self.send_response(200)
            self.send_header("Content-Type",kind)
            self.send_header("Content-Length",str(len(body)))
            self.send_header("Cache-Control","no-store")
            self.end_headers()
            try:self.wfile.write(body)
            except BrokenPipeError:pass
        def log_message(self,fmt,*args):
            return
    server=ThreadingHTTPServer(("0.0.0.0",args.port),Handler)
    print("QA6_STREAM_READY",args.port,len(segment),flush=True)
    server.serve_forever()

if __name__=="__main__":
    main()
