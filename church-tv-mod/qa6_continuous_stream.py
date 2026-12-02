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
            sent=0
            try:
                for i in range(0,len(body),CHUNK):
                    chunk=body[i:i+CHUNK]
                    self.wfile.write(chunk)
                    sent+=len(chunk)
                self.wfile.flush()
                return sent
            except (BrokenPipeError, ConnectionResetError) as error:
                print(f"QA6_IO_ABORT path={self.path} sent={sent}/{len(body)} reason={error}",
                      flush=True)
                raise
        def send_entity(self,body,kind,playlist=False):
            self.close_connection=True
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
                sent=self._write_body(body)
                print(f"QA6_PLAYLIST_BYTES path={self.path} sent={sent}/{total} close",flush=True)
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
                        sent=self._write_body(chunk)
                        print(f"QA6_RANGE_BYTES path={self.path} sent={sent}/{len(chunk)} close",flush=True)
                        return
            self.send_response(200)
            self.send_header("Content-Type",kind)
            self.send_header("Content-Length",str(total))
            self.send_header("Accept-Ranges","bytes")
            self.send_header("Cache-Control","no-store")
            self.send_header("Connection","close")
            self.end_headers()
            sent=self._write_body(body)
            print(f"QA6_SEGMENT_BYTES path={self.path} sent={sent}/{total} close",flush=True)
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
                except (BrokenPipeError, ConnectionResetError) as error:
                    print(f"QA6_SEGMENT_CLOSE path={self.path} reason={error}",flush=True)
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