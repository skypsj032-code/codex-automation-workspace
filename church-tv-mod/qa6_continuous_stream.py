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
        protocol_version="HTTP/1.0"
        def send_entity(self,body,kind,status=200,extra=()):
            rng=self.headers.get("Range")
            if rng:
                m=re.fullmatch(r"bytes=(\d+)-(\d*)",rng.strip())
                if m:
                    start=int(m.group(1))
                    end=int(m.group(2)) if m.group(2) else len(body)-1
                    end=min(end,len(body)-1)
                    if start<=end and start<len(body):
                        chunk=body[start:end+1]
                        self.send_response(206)
                        self.send_header("Content-Type",kind)
                        self.send_header("Content-Length",str(len(chunk)))
                        self.send_header("Content-Range",f"bytes {start}-{end}/{len(body)}")
                        self.send_header("Accept-Ranges","bytes")
                        self.send_header("Connection","close")
                        for k,v in extra:self.send_header(k,v)
                        self.end_headers()
                        self.wfile.write(chunk)
                        self.wfile.flush()
                        return
            self.send_response(status)
            self.send_header("Content-Type",kind)
            self.send_header("Content-Length",str(len(body)))
            self.send_header("Accept-Ranges","bytes")
            self.send_header("Cache-Control","no-store")
            self.send_header("Connection","close")
            for k,v in extra:self.send_header(k,v)
            self.end_headers()
            self.wfile.write(body)
            self.wfile.flush()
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
            try:self.send_entity(body,kind)
            except BrokenPipeError:pass
        def log_message(self,fmt,*args):
            return
    server=ThreadingHTTPServer(("0.0.0.0",args.port),Handler)
    print("QA6_STREAM_READY",args.port,len(segment),flush=True)
    server.serve_forever()

if __name__=="__main__":
    main()