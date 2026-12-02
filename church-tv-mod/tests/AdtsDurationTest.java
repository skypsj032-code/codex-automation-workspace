package com.church.recordmod;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;

public final class AdtsDurationTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        byte[] frame = adtsFrame(48000, 240);
        File file = File.createTempFile("adts-duration", ".aac");
        try (FileOutputStream out = new FileOutputStream(file)) {
            for (int i = 0; i < 10; i++) out.write(frame);
        }
        AdtsDuration.Result result = AdtsDuration.measure(file);
        check(result.frames == 10, "ten frames");
        check(result.sampleRateHz == 48000, "sample rate");
        check(result.durationMs == 10L * 1024 * 1000 / 48000, "duration from frame count");
        file.delete();
        System.out.println("ADTS_DURATION_PASS");
    }

    private static byte[] adtsFrame(int sampleRate, int payload) {
        int[] rates = {96000, 88200, 64000, 48000, 44100, 32000, 24000,
            22050, 16000, 12000, 11025, 8000, 7350};
        int rateIndex = 0;
        for (int i = 0; i < rates.length; i++) {
            if (rates[i] == sampleRate) {
                rateIndex = i;
                break;
            }
        }
        int frame = payload + 7;
        byte[] data = new byte[frame];
        data[0] = (byte) 0xff;
        data[1] = (byte) 0xf1;
        data[2] = (byte) ((1 << 6) | (rateIndex << 2) | (2 >> 2));
        data[3] = (byte) (((2 & 3) << 6) | ((frame >> 11) & 3));
        data[4] = (byte) ((frame >> 3) & 0xff);
        data[5] = (byte) (((frame & 7) << 5) | 0x1f);
        data[6] = (byte) 0xfc;
        check(AdtsFrames.frameLength(ByteBuffer.wrap(data), 0) == frame, "fixture");
        return data;
    }
}