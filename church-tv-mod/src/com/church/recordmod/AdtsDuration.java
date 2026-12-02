package com.church.recordmod;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Duration of a raw ADTS .aac file without {@link android.media.MediaExtractor}. */
final class AdtsDuration {
    private static final int[] SAMPLE_RATES = {96000, 88200, 64000, 48000, 44100, 32000, 24000,
        22050, 16000, 12000, 11025, 8000, 7350};

    private AdtsDuration() {}

    static Result measure(File file) throws IOException {
        byte[] buffer = new byte[65536];
        int rate = -1, frames = 0;
        int leftover = 0;
        try (FileInputStream input = new FileInputStream(file)) {
            int read;
            while ((read = input.read(buffer, leftover, buffer.length - leftover)) > 0) {
                int length = leftover + read;
                int pos = 0;
                while (pos + 7 <= length) {
                    if ((buffer[pos] & 0xFF) != 0xFF || (buffer[pos + 1] & 0xF6) != 0xF0) {
                        pos++;
                        continue;
                    }
                    if (rate < 0) rate = sampleRateFromHeader(buffer, pos);
                    ByteBuffer view = ByteBuffer.wrap(buffer, pos, length - pos);
                    int frame = AdtsFrames.frameLength(view, 0);
                    int header = AdtsFrames.headerLength(view, 0);
                    if (frame <= header || pos + frame > length) break;
                    frames++;
                    pos += frame;
                }
                leftover = length - pos;
                if (leftover > 0) System.arraycopy(buffer, pos, buffer, 0, leftover);
            }
        }
        if (rate <= 0 || frames < 1) throw new IOException("ADTS 프레임을 읽지 못했습니다");
        long ms = frames * 1024L * 1000L / rate;
        return new Result(frames, rate, ms);
    }

    private static int sampleRateFromHeader(byte[] data, int offset) throws IOException {
        int index = (data[offset + 2] >> 2) & 0x0F;
        if (index < 0 || index >= SAMPLE_RATES.length)
            throw new IOException("ADTS 샘플레이트 인덱스가 올바르지 않습니다");
        return SAMPLE_RATES[index];
    }

    static final class Result {
        final int frames;
        final int sampleRateHz;
        final long durationMs;

        Result(int frames, int sampleRateHz, long durationMs) {
            this.frames = frames;
            this.sampleRateHz = sampleRateHz;
            this.durationMs = durationMs;
        }
    }
}