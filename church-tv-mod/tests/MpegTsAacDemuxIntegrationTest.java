package com.church.recordmod;

import java.io.File;
import java.nio.file.Files;

/** Optional ffmpeg-backed demux duration check (skipped when ffmpeg is unavailable). */
public final class MpegTsAacDemuxIntegrationTest {
  private static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }

  public static void main(String[] args) throws Exception {
    if (!ffmpegAvailable()) {
      System.out.println("MPEG_TS_AAC_DEMUX_INTEGRATION_SKIP");
      return;
    }
    File ts = Files.createTempFile("demux-ts-", ".ts").toFile();
    File aac = Files.createTempFile("demux-out-", ".aac").toFile();
  try {
    Process build =
        new ProcessBuilder(
            "ffmpeg",
            "-hide_banner",
            "-loglevel",
            "error",
            "-y",
            "-f",
            "lavfi",
            "-i",
            "sine=frequency=880:duration=3:sample_rate=48000",
            "-ac",
            "1",
            "-c:a",
            "aac",
            "-b:a",
            "128k",
            "-f",
            "mpegts",
            ts.getAbsolutePath())
          .redirectErrorStream(true)
          .start();
    if (build.waitFor() != 0 || ts.length() < 188)
      throw new AssertionError("ffmpeg did not build a TS fixture");
    MpegTsAacDemux.extractAdts(ts, aac);
    AdtsDuration.Result measured = AdtsDuration.measure(aac);
        check(measured.sampleRateHz == 48000, "sample rate 48000");
        check(measured.frames > 100, "enough frames");
    long expectMs = measured.frames * 1024L * 1000L / measured.sampleRateHz;
    check(Math.abs(measured.durationMs - expectMs) < 50, "duration formula");
    check(measured.durationMs > 2500 && measured.durationMs < 3500, "about 3s of audio");
    System.out.println(
        "MPEG_TS_AAC_DEMUX_INTEGRATION_PASS frames="
            + measured.frames
            + " ms="
            + measured.durationMs);
  } finally {
    ts.delete();
    aac.delete();
  }
  }

  private static boolean ffmpegAvailable() {
    try {
      Process probe =
          new ProcessBuilder("ffmpeg", "-version").redirectErrorStream(true).start();
      return probe.waitFor() == 0;
    } catch (Exception ignored) {
      return false;
    }
  }
}