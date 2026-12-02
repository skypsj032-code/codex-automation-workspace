package com.church.recordmod;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Losslessly pull ADTS AAC from MPEG-TS without {@link android.media.MediaExtractor}. */
final class MpegTsAacDemux {
    private static final int PACKET = 188;
    private static final int CARRY_CAP = 4 * 1024 * 1024;

    private MpegTsAacDemux() {}

    static void extractAdts(File transport, File destination) throws IOException {
        try (FileInputStream input = new FileInputStream(transport)) {
            int audioPid = discoverAudioPid(input);
            if (audioPid < 0) throw new IOException("MPEG-TS에서 AAC 오디오 PID를 찾지 못했습니다");
            input.getChannel().position(0L);
            int frames = writeAudioPid(input, audioPid, destination);
            if (frames < 2) throw new IOException("추출한 AAC 프레임이 부족합니다");
        }
    }

    private static int discoverAudioPid(FileInputStream input) throws IOException {
        byte[] packet = new byte[PACKET];
        int pmtPid = -1;
        while (readPacket(input, packet)) {
            if ((packet[0] & 0xFF) != 0x47) continue;
            int pid = pid(packet);
            int start = payloadStart(packet);
            if (start < 0) continue;
            int payloadLen = PACKET - start;
            if (pid == 0 && pusi(packet)) {
                pmtPid = parsePatPmtPid(packet, start, payloadLen);
            } else if (pmtPid >= 0 && pid == pmtPid && pusi(packet)) {
                int audioPid = parsePmtAudioPid(packet, start, payloadLen);
                if (audioPid >= 0) return audioPid;
            }
        }
        input.getChannel().position(0L);
        return fallbackAdtsPid(input);
    }

    private static int parsePatPmtPid(byte[] packet, int start, int length) {
        int offset = start;
        if (offset + 8 > start + length) return -1;
        if ((packet[offset] & 0xFF) != 0x00) return -1;
        int sectionEnd = offset + 3 + sectionLength(packet, offset);
        offset += 8;
        while (offset + 4 <= sectionEnd && offset + 4 <= start + length) {
            int program = ((packet[offset] & 0xFF) << 8) | (packet[offset + 1] & 0xFF);
            int pmt = ((packet[offset + 2] & 0x1F) << 8) | (packet[offset + 3] & 0xFF);
            if (program != 0) return pmt;
            offset += 4;
        }
        return -1;
    }

    private static int parsePmtAudioPid(byte[] packet, int start, int length) {
        int offset = start;
        if (offset + 12 > start + length) return -1;
        if ((packet[offset] & 0xFF) != 0x02) return -1;
        int sectionEnd = offset + 3 + sectionLength(packet, offset);
        int programInfo = ((packet[offset + 10] & 0x0F) << 8) | (packet[offset + 11] & 0xFF);
        offset += 12 + programInfo;
        int fallback = -1;
        while (offset + 5 <= sectionEnd && offset + 5 <= start + length) {
            int type = packet[offset] & 0xFF;
            int elementary = ((packet[offset + 1] & 0x1F) << 8) | (packet[offset + 2] & 0xFF);
            int info = ((packet[offset + 3] & 0x0F) << 8) | (packet[offset + 4] & 0xFF);
            if (type == 0x0F || type == 0x11) return elementary;
            if (type == 0x03 || type == 0x04 || type == 0x0F || type == 0x11) fallback = elementary;
            offset += 5 + info;
        }
        return fallback;
    }

    private static int sectionLength(byte[] data, int offset) {
        return ((data[offset + 1] & 0x0F) << 8) | (data[offset + 2] & 0xFF);
    }

    private static int fallbackAdtsPid(FileInputStream input) throws IOException {
        byte[] packet = new byte[PACKET];
        int[] scores = new int[0x2000];
        while (readPacket(input, packet)) {
            if ((packet[0] & 0xFF) != 0x47) continue;
            int pid = pid(packet);
            int start = payloadStart(packet);
            if (start < 0) continue;
            int payload = scanPayloadForAdts(packet, start, PACKET - start);
            if (payload > 0) scores[pid] += payload;
        }
        int best = -1, bestScore = 0;
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] > bestScore) {
                bestScore = scores[i];
                best = i;
            }
        }
        return bestScore > 0 ? best : -1;
    }

    private static int writeAudioPid(FileInputStream input, int audioPid, File destination) throws IOException {
        byte[] packet = new byte[PACKET];
        byte[] carry = new byte[CARRY_CAP];
        int carryLen = 0;
        int frames = 0;
        try (FileOutputStream output = new FileOutputStream(destination)) {
            while (readPacket(input, packet)) {
                if ((packet[0] & 0xFF) != 0x47) continue;
                if (pid(packet) != audioPid) continue;
                int start = payloadStart(packet);
                if (start < 0) continue;
                if (pusi(packet)) start = skipPesHeader(packet, start, PACKET);
                int len = PACKET - start;
                if (len > 0) {
                    if (carryLen + len > carry.length) {
                        int[] drained = drainAdts(carry, carryLen, output);
                        frames += drained[0];
                        carryLen = drained[1];
                    }
                    if (carryLen + len > carry.length)
                        throw new IOException("AAC PES 버퍼가 가득 찼습니다");
                    System.arraycopy(packet, start, carry, carryLen, len);
                    carryLen += len;
                    int[] drained = drainAdts(carry, carryLen, output);
                    frames += drained[0];
                    carryLen = drained[1];
                }
            }
            if (carryLen > 0) {
                int[] drained = drainAdts(carry, carryLen, output);
                frames += drained[0];
            }
        }
        return frames;
    }

    private static int scanPayloadForAdts(byte[] data, int start, int length) {
        int from = skipPesHeader(data, start, start + length);
        for (int i = from; i + 7 < start + length; i++) {
            if ((data[i] & 0xFF) == 0xFF && (data[i + 1] & 0xF6) == 0xF0) return 1;
        }
        return 0;
    }

    private static int skipPesHeader(byte[] data, int pos, int end) {
        if (pos + 14 >= end) return pos;
        if (data[pos] != 0x00 || data[pos + 1] != 0x00 || data[pos + 2] != 0x01) return pos;
        int pesHeader = data[pos + 8] & 0xFF;
        int next = pos + 9 + pesHeader;
        return next <= end ? next : pos;
    }

    /** @return int[]{framesWritten, remainingCarryLength} */
    private static int[] drainAdts(byte[] data, int length, FileOutputStream output) throws IOException {
        int pos = 0;
        int frames = 0;
        while (pos + 7 <= length) {
            if ((data[pos] & 0xFF) != 0xFF || (data[pos + 1] & 0xF6) != 0xF0) {
                pos++;
                continue;
            }
            int header = (data[pos + 1] & 1) == 1 ? 7 : 9;
            int frame = ((data[pos + 3] & 3) << 11) | ((data[pos + 4] & 255) << 3)
                | ((data[pos + 5] & 0xE0) >> 5);
            if (frame <= header || pos + frame > length) break;
            output.write(data, pos, frame);
            frames++;
            pos += frame;
        }
        int remain = length - pos;
        if (remain > 0 && pos > 0) System.arraycopy(data, pos, data, 0, remain);
        return new int[] {frames, remain};
    }

    private static boolean readPacket(FileInputStream input, byte[] packet) throws IOException {
        int read = 0;
        while (read < PACKET) {
            int n = input.read(packet, read, PACKET - read);
            if (n < 0) return read > 0;
            read += n;
        }
        return read == PACKET;
    }

    private static int pid(byte[] packet) {
        return ((packet[1] & 0x1F) << 8) | (packet[2] & 0xFF);
    }

    private static boolean pusi(byte[] packet) {
        return (packet[1] & 0x40) != 0;
    }

    private static int payloadStart(byte[] packet) {
        int adapt = (packet[3] >> 4) & 3;
        if (adapt == 2) return -1;
        int offset = 4;
        if (adapt == 3) {
            int adaptLen = packet[4] & 0xFF;
            offset += 1 + adaptLen;
        }
        if (offset >= PACKET) return -1;
        if (pusi(packet)) offset += (packet[offset] & 0xFF) + 1;
        return offset >= PACKET ? -1 : offset;
    }
}