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
        IOException stopError=null;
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
                catch (Exception ex) {
                    // Previously ignored: could leave a non-playable M4A that
                    // passed the old "larger than 512 bytes" check.
                    stopError=new IOException("M4A/MP4 파일 종료 처리 실패",ex);
                }
                try { muxer.release(); } catch (Exception ignored) { }
            }
        }
        if(stopError!=null)throw stopError;
        if (!destination.isFile() || destination.length() < 512)
            throw new IOException("MP4/M4A 출력 파일이 비어 있습니다");
        verifyPlayable(destination,audioOnly);
    }

    /** Verify that the completed container has readable encoded samples.
     * This catches M4A files with an MP4 header but no playable audio track.
     */
    public static void verifyPlayable(File file,boolean audioOnly) throws IOException {
        MediaExtractor check=new MediaExtractor();
        boolean foundAudio=false,foundVideo=false;
        try{
            check.setDataSource(file.getAbsolutePath());
            int count=check.getTrackCount();
            for(int i=0;i<count;i++){
                MediaFormat format=check.getTrackFormat(i);
                String mime=format.getString(MediaFormat.KEY_MIME);
                if(mime==null)continue;
                boolean wanted=audioOnly?mime.startsWith("audio/"):
                    mime.startsWith("video/");
                if(!wanted)continue;
                check.selectTrack(i);
                ByteBuffer buf=ByteBuffer.allocateDirect(1024*64);
                if(check.readSampleData(buf,0)<=0)
                    throw new IOException("미디어 트랙은 있으나 재생할 샘플이 없습니다");
                if(mime.startsWith("audio/"))foundAudio=true;
                if(mime.startsWith("video/"))foundVideo=true;
                check.unselectTrack(i);
            }
            if(audioOnly&&!foundAudio)
                throw new IOException("M4A 파일에 재생 가능한 음성 트랙이 없습니다");
            if(!audioOnly&&!foundVideo)
                throw new IOException("MP4 파일에 재생 가능한 영상 트랙이 없습니다");
        }catch(IOException ex){throw ex;}
        catch(Exception ex){
            throw new IOException("저장된 MP4/M4A를 다시 열어 검증하지 못했습니다",ex);
        }finally{
            try{check.release();}catch(Exception ignored){}
        }
    }
}
