package com.church.recordmod;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Converts unprotected H264/H265 + AAC MPEG-TS recordings to MP4, or extracts
 * their audio to M4A, without re-encoding or using shell commands/FFmpeg.
 * Unsupported codecs are reported to the caller; no DRM/key bypass.
 */
public final class StreamFinalizer {
    private StreamFinalizer() { }

    public static void remux(File source, File destination, boolean audioOnly)
            throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean started = false;
        try {
            extractor.setDataSource(source.getAbsolutePath());
            int count = extractor.getTrackCount();
            if (count == 0) throw new IOException("영상/음성 트랙이 없습니다");
            int[] mapped = new int[count];
            Arrays.fill(mapped, -1);
            int audioCount = 0;
            int videoCount = 0;
            muxer = new MediaMuxer(destination.getAbsolutePath(),
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            for (int i = 0; i < count; i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                boolean audio = mime.startsWith("audio/");
                boolean video = mime.startsWith("video/");
                if (audio && "audio/mp4a-latm".equals(mime)) {
                    mapped[i] = muxer.addTrack(format);
                    extractor.selectTrack(i);
                    audioCount++;
                } else if (!audioOnly && video
                        && ("video/avc".equals(mime) || "video/hevc".equals(mime)
                        || "video/mp4v-es".equals(mime))) {
                    mapped[i] = muxer.addTrack(format);
                    extractor.selectTrack(i);
                    videoCount++;
                }
            }
            if (audioOnly && audioCount == 0) throw new IOException("AAC 음성 트랙이 없습니다");
            if (!audioOnly && videoCount == 0) throw new IOException("MP4 호환 영상 트랙이 없습니다");
            muxer.start();
            started = true;
            ByteBuffer buffer = ByteBuffer.allocateDirect(4 * 1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long[] previousPts = new long[count];
            Arrays.fill(previousPts, -1L);
            int samples = 0;
            while (true) {
                int originalTrack = extractor.getSampleTrackIndex();
                if (originalTrack < 0) break;
                if (originalTrack >= mapped.length || mapped[originalTrack] < 0) {
                    if (!extractor.advance()) break;
                    continue;
                }
                buffer.clear();
                int size = extractor.readSampleData(buffer, 0);
                if (size < 0) break;
                if (size == 0) {
                    if (!extractor.advance()) break;
                    continue;
                }
                long pts = extractor.getSampleTime();
                if (pts < 0) break;
                // Discontinuous live transport streams can restart timestamps;
                // keep each output track monotonically increasing.
                if (previousPts[originalTrack] >= 0 && pts <= previousPts[originalTrack])
                    pts = previousPts[originalTrack] + 1;
                previousPts[originalTrack] = pts;
                info.set(0, size, pts, extractor.getSampleFlags() & 1);
                muxer.writeSampleData(mapped[originalTrack], buffer, info);
                samples++;
                if (!extractor.advance()) break;
            }
            if (samples == 0) throw new IOException("변환할 샘플이 없습니다");
        } catch (RuntimeException error) {
            throw new IOException("MP4/M4A 컨테이너 변환 실패: " + error.getMessage(), error);
        } finally {
            extractor.release();
            if (muxer != null) {
                try { if (started) muxer.stop(); }
                catch (Exception ex) { /* Caller verifies destination length. */ }
                try { muxer.release(); } catch (Exception ignored) { }
            }
        }
        if (!destination.isFile() || destination.length() < 512)
            throw new IOException("MP4/M4A 출력 파일이 비어 있습니다");
    }
}
