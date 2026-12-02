package com.church.recordmod;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

public final class MpegTsAacDemuxTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        byte[] frame = adtsFrame(240);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int[] result = drainAdtsForTest(frame, frame.length, out);
        check(result[0] == 1, "one complete ADTS frame");
        check(out.size() == frame.length, "frame bytes preserved");
        check(result[1] == 0, "no carry");

        System.out.println("MPEG_TS_AAC_DEMUX_PASS");
    }

    private static int[] drainAdtsForTest(byte[] data, int length, ByteArrayOutputStream output) throws Exception {
        java.lang.reflect.Method method = MpegTsAacDemux.class.getDeclaredMethod(
            "drainAdts", byte[].class, int.class, java.io.FileOutputStream.class);
        method.setAccessible(true);
        java.io.File tmp = java.io.File.createTempFile("demux", ".aac");
        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp)) {
            int[] drained = (int[]) method.invoke(null, data, length, fos);
            fos.getFD().sync();
            byte[] written = java.nio.file.Files.readAllBytes(tmp.toPath());
            output.write(written);
            return drained;
        } finally {
            tmp.delete();
        }
    }

    private static byte[] adtsFrame(int payload) {
        int frame = payload + 7;
        byte[] data = new byte[frame];
        data[0] = (byte) 0xff;
        data[1] = (byte) 0xf1;
        data[2] = (byte) ((1 << 6) | (4 << 2) | (2 >> 2));
        data[3] = (byte) (((2 & 3) << 6) | ((frame >> 11) & 3));
        data[4] = (byte) ((frame >> 3) & 0xff);
        data[5] = (byte) (((frame & 7) << 5) | 0x1f);
        data[6] = (byte) 0xfc;
        for (int i = 7; i < frame; i++) data[i] = (byte) (i & 0xff);
        check(AdtsFrames.frameLength(ByteBuffer.wrap(data), 0) == frame, "fixture frame length");
        return data;
    }
}