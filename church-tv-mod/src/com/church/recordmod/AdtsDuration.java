package com.church.recordmod;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Duration of a raw ADTS .aac file without {@link android.media.MediaExtractor}. */
final class AdtsDuration {
    private static final int[] SAMPLE_RATES = {96000, 88200, 64000, 48000, 44100, 32000, 24000,
        22050, 16000, 12000, 11025, 8000, 7350};
    private static final long MAX_MEASURE_BYTES = 512L * 1024L * 1024L;

    private AdtsDuration() {}

    static Result measure(File file) throws IOException {
        long size = file.length();
        if (size < 7) throw new IOException("ADTS 파일이 너무 짧습니다");
        if (size > MAX_MEASURE_BYTES) throw new IOException("ADTS 파일이 너무 큽니다");
        byte[] data = new byte[(int) size];
        try (FileInputStream input = new FileInputStream(file)) {
            int offset = 0;
            while (offset < data.length) {
                int read = input.read(data, offset, data.length - offset);
                if (read < 0) throw new IOException("ADTS 파일을 끝까지 읽지 못했습니다");
                offset += read;
            }
        }
        int rate = -1, frames = 0;
        int pos = 0;
        while (pos + 7 <= data.length) {
            if ((data[pos] & 0xFF) != 0xFF || (data[pos + 1] & 0xF6) != 0xF0) {
                pos++;
                continue;
            }
            if (rate < 0) rate = sampleRateFromHeader(data, pos);
            int header = (data[pos + 1] & 1) == 1 ? 7 : 9;
            int frame = ((data[pos + 3] & 3) << 11) | ((data[pos + 4] & 255) << 3)
                | ((data[pos + 5] & 0xE0) >> 5);
            if (frame <= header || pos + frame > data.length) break;
            frames++;
            pos += frame;
        }
        if (rate <= 0 || frames < 1)
            throw new IOException("ADTS 프레임을 읽지 못했습니다 · bytes=" + data.length + " pos=" + pos);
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