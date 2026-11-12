package com.church.recordmod;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Locale;

/**
 * Original Android media implementation (no third-party APK code).
 * Reads real PCM for waveform; trims MP3 by frames and AAC/M4A by samples,
 * falling back to lossless uncompressed WAV for other decodable formats.
 */
public final class AudioClipEngine {
    private AudioClipEngine() {}
    public interface Progress { void update(int percent); }
    /** A snapshot contains only decoded peaks, not synthetic audio data. */
    public interface WaveformProgress {
        void update(float[] decodedPeaks,int totalPeaks,long decodedMs,int percent,boolean hasSignal);
    }
    public static final class Info {
        public final long durationMs;
        public final int rate,channels;
        public final String mime;
        public final boolean legacyGrouped;
        Info(long d,int s,int c,String m){
            this(d,s,c,m,false);
        }
        Info(long d,int s,int c,String m,boolean legacy){
            durationMs=d;rate=s;channels=c;mime=m;legacyGrouped=legacy;
        }
    }
    public static final class Scan {
        public final Info info;
        public final float[] peaks;
        public final boolean hasSignal;
        Scan(Info i,float[] p,boolean signal){info=i;peaks=p;hasSignal=signal;}
    }
    public static final class Saved {
        public final Uri uri;
        public final String name,mime;
        Saved(Uri u,String n,String m){uri=u;name=n;mime=m;}
    }
    private interface PcmReceiver {
        void samples(ByteBuffer data,long ptsUs,int rate,int channels,int encoding) throws Exception;
    }

    private static int audioTrack(MediaExtractor extractor) throws Exception {
        for(int i=0;i<extractor.getTrackCount();i++){
            MediaFormat f=extractor.getTrackFormat(i);
            if(f.containsKey(MediaFormat.KEY_MIME) &&
                f.getString(MediaFormat.KEY_MIME).startsWith("audio/"))return i;
        }
        throw new IllegalArgumentException("이 파일에 편집할 오디오 트랙이 없습니다");
    }
    private static Info getInfo(MediaFormat f){
        long us=f.containsKey(MediaFormat.KEY_DURATION)?
            f.getLong(MediaFormat.KEY_DURATION):0;
        int rate=f.containsKey(MediaFormat.KEY_SAMPLE_RATE)?
            f.getInteger(MediaFormat.KEY_SAMPLE_RATE):44100;
        int ch=f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)?
            f.getInteger(MediaFormat.KEY_CHANNEL_COUNT):2;
        return new Info(Math.max(1,(us+999)/1000),Math.max(1,rate),
            Math.max(1,ch),f.getString(MediaFormat.KEY_MIME));
    }
    public static Info probe(Context context,Uri uri) throws Exception {
        MediaExtractor ex=new MediaExtractor();
        Info info;
        try {
            ex.setDataSource(context,uri,null);
            int track=audioTrack(ex);
            info=getInfo(ex.getTrackFormat(track));
            if("audio/mp4a-latm".equals(info.mime)){
                // Older recordings wrote several ADTS frames into one MP4
                // sample; the stored container duration can be too short.
                // Counting compressed frames is much cheaper than decoding
                // every PCM sample and keeps the final audio selectable.
                ex.selectTrack(track);
                ByteBuffer sample=ByteBuffer.allocateDirect(4*1024*1024);
                int size=ex.readSampleData(sample,0);
                if(size>0){
                    sample.position(0);sample.limit(size);
                    if(AdtsFrames.isCompleteSequence(sample,0,size)){
                        AdtsFrames.Timeline times=new AdtsFrames.Timeline(info.rate);
                        long end=0;boolean complete=true;
                        while(size>0){
                            if(Thread.currentThread().isInterrupted())throw new InterruptedException("파일 확인 중단");
                            sample.position(0);sample.limit(size);
                            if(!AdtsFrames.isCompleteSequence(sample,0,size)){complete=false;break;}
                            // Encoder priming may legitimately give the first
                            // packet a negative timestamp. A negative PTS is
                            // not EOF when readSampleData returned bytes.
                            long pts=Math.max(0,ex.getSampleTime());
                            int offset=0,index=0;
                            while(offset<size){
                                int frame=AdtsFrames.frameLength(sample,offset);
                                end=times.adjust(pts+index*times.step())+times.step();
                                offset+=frame;index++;
                            }
                            if(!ex.advance())break;
                            sample.clear();size=ex.readSampleData(sample,0);
                            if(size<0)break;
                        }
                        long resolved=complete?Math.max(info.durationMs,(end+999)/1000):info.durationMs;
                        info=new Info(resolved,info.rate,info.channels,info.mime,true);
                    }
                }
            }
        }finally{ex.release();}
        if(info.durationMs>1)return info;
        // Some providers omit duration on the audio track even though the
        // container has it. Never silently treat an unknown length as 1 ms.
        MediaMetadataRetriever metadata=new MediaMetadataRetriever();
        try{
            metadata.setDataSource(context,uri);
            String value=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long duration=value==null?0:Long.parseLong(value);
            if(duration>1)return new Info(duration,info.rate,info.channels,info.mime,info.legacyGrouped);
        }catch(Exception ignored){}
        finally{try{metadata.release();}catch(Exception ignored){}}
        throw new IllegalArgumentException("파일의 재생 길이를 읽지 못했어요. 기기에 저장된 파일인지 확인해 주세요.");
    }
    static Mp3Tags readMp3Tags(Context context,Uri uri){
        MediaMetadataRetriever metadata=new MediaMetadataRetriever();
        try{
            metadata.setDataSource(context,uri);
            return new Mp3Tags(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR),
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE),
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER),
                metadata.getEmbeddedPicture());
        }catch(Exception ignored){return new Mp3Tags("","","","","","",null);}
        finally{try{metadata.release();}catch(Exception ignored){}}
    }
    private static void progress(Progress callback,long positionUs,long totalUs){
        if(callback!=null && totalUs>0)
            callback.update((int)Math.max(0,Math.min(99,positionUs*100/totalUs)));
    }
    private static int encoding(MediaFormat f){
        if(Build.VERSION.SDK_INT>=24 && f.containsKey(MediaFormat.KEY_PCM_ENCODING))
            return f.getInteger(MediaFormat.KEY_PCM_ENCODING);
        return AudioFormat.ENCODING_PCM_16BIT;
    }
    private static int bytesPerSample(int format){
        if(format==AudioFormat.ENCODING_PCM_FLOAT)return 4;
        if(format==AudioFormat.ENCODING_PCM_8BIT)return 1;
        return 2;
    }
    private static float amplitude(ByteBuffer b,int format){
        if(format==AudioFormat.ENCODING_PCM_FLOAT){
            float v=b.getFloat();return Float.isFinite(v)?Math.min(1,Math.abs(v)):0;
        }
        if(format==AudioFormat.ENCODING_PCM_8BIT)
            return Math.abs((b.get()&255)-128)/128f;
        return Math.abs((float)b.getShort())/32768f;
    }
    private static short signedPcm(ByteBuffer b,int format){
        if(format==AudioFormat.ENCODING_PCM_FLOAT){
            float f=b.getFloat();
            if(!Float.isFinite(f))f=0;
            return (short)Math.round(Math.max(-1,Math.min(1,f))*32767);
        }
        if(format==AudioFormat.ENCODING_PCM_8BIT)
            return (short)(((b.get()&255)-128)<<8);
        return b.getShort();
    }
    /**
     * Decode compressed audio to PCM chunks. Called from a worker thread.
     * The callback sees a detached little-endian slice valid until it returns.
     */
    private static void decode(Context context,Uri uri,long seekUs,long stopUs,
                               PcmReceiver output,Progress callback) throws Exception {
        MediaExtractor extractor=new MediaExtractor();
        MediaCodec decoder=null;
        try{
            extractor.setDataSource(context,uri,null);
            int track=audioTrack(extractor);
            MediaFormat input=extractor.getTrackFormat(track);
            Info info=getInfo(input);
            extractor.selectTrack(track);
            boolean legacyAac=false;
            if(seekUs>0&&"audio/mp4a-latm".equals(info.mime)){
                ByteBuffer probe=ByteBuffer.allocateDirect(4*1024*1024);
                int probeSize=extractor.readSampleData(probe,0);
                if(probeSize>0){probe.limit(probeSize);legacyAac=AdtsFrames.isCompleteSequence(probe,0,probeSize);}
            }
            if(seekUs>0&&!legacyAac)extractor.seekTo(Math.max(0,seekUs-250000),
                MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            String mime=info.mime;
            int channels=info.channels,rate=info.rate,pcmEncoding=encoding(input);
            long durationUs=Math.max(1,info.durationMs*1000);
            if("audio/raw".equals(mime)){
                ByteBuffer buffer=ByteBuffer.allocateDirect(131072).order(ByteOrder.LITTLE_ENDIAN);
                while(!Thread.currentThread().isInterrupted()){
                    buffer.clear();
                    int count=extractor.readSampleData(buffer,0);
                    if(count<0)break;
                    long pts=Math.max(0,extractor.getSampleTime());
                    if(pts>stopUs+250000)break;
                    buffer.position(0);buffer.limit(count);
                    output.samples(buffer.slice().order(ByteOrder.LITTLE_ENDIAN),
                        pts,rate,channels,pcmEncoding);
                    progress(callback,pts,durationUs);
                    extractor.advance();
                }
                return;
            }
            decoder=MediaCodec.createDecoderByType(mime);
            decoder.configure(input,null,null,0);
            decoder.start();
            MediaCodec.BufferInfo result=new MediaCodec.BufferInfo();
            boolean inputDone=false,outputDone=false;
            ByteBuffer compressed=ByteBuffer.allocateDirect(4*1024*1024);
            boolean aac="audio/mp4a-latm".equals(mime);
            int adtsMode=-1,groupOffset=0,groupEnd=0,groupIndex=0;
            long groupPts=0;
            AdtsFrames.Timeline adtsTimes=new AdtsFrames.Timeline(info.rate);
            int timeouts=0;
            while(!outputDone&&!Thread.currentThread().isInterrupted()){
                if(!inputDone){
                    int slot=decoder.dequeueInputBuffer(15000);
                    if(slot>=0){
                        ByteBuffer data=decoder.getInputBuffer(slot);
                        if(data==null)throw new IllegalStateException("디코더 입력 버퍼 오류");
                        data.clear();
                        if(groupOffset>=groupEnd){
                            compressed.clear();
                            int n=extractor.readSampleData(compressed,0);
                            long pts=extractor.getSampleTime();
                            if(n<0||pts>stopUs+250000){
                                decoder.queueInputBuffer(slot,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone=true;
                            }else{
                                compressed.position(0);compressed.limit(n);
                                if(adtsMode<0)adtsMode=aac&&AdtsFrames.isCompleteSequence(compressed,0,n)?1:0;
                                if(adtsMode==1&&!AdtsFrames.isCompleteSequence(compressed,0,n))
                                    throw new IllegalArgumentException("AAC 프레임이 손상되어 읽지 못했습니다");
                                groupOffset=0;groupEnd=n;groupPts=pts;groupIndex=0;
                                extractor.advance();
                            }
                        }
                        if(!inputDone){
                            int offset=groupOffset, length=groupEnd-groupOffset;
                            long pts=groupPts;
                            if(adtsMode==1){
                                int header=AdtsFrames.headerLength(compressed,offset);
                                int frame=AdtsFrames.frameLength(compressed,offset);
                                offset+=header;length=frame-header;
                                pts=adtsTimes.adjust(groupPts+groupIndex*adtsTimes.step());
                                groupOffset+=frame;groupIndex++;
                            }else groupOffset=groupEnd;
                            if(length>data.remaining())throw new IllegalStateException("오디오 프레임이 디코더 버퍼보다 큽니다");
                            compressed.position(offset);compressed.limit(offset+length);
                            data.put(compressed);
                            compressed.limit(groupEnd);compressed.position(0);
                            decoder.queueInputBuffer(slot,0,length,Math.max(0,pts),0);
                        }
                    }
                }
                int slot=decoder.dequeueOutputBuffer(result,15000);
                if(slot==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat f=decoder.getOutputFormat();
                    if(f.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                        rate=Math.max(1,f.getInteger(MediaFormat.KEY_SAMPLE_RATE));
                    if(f.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                        channels=Math.max(1,f.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                    pcmEncoding=encoding(f);
                }else if(slot>=0){
                    ByteBuffer data=decoder.getOutputBuffer(slot);
                    if(data!=null && result.size>0){
                        data.position(result.offset);
                        data.limit(result.offset+result.size);
                        output.samples(data.slice().order(ByteOrder.LITTLE_ENDIAN),
                            Math.max(0,result.presentationTimeUs),rate,channels,pcmEncoding);
                        progress(callback,result.presentationTimeUs,durationUs);
                    }
                    outputDone=(result.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                    decoder.releaseOutputBuffer(slot,false);
                    timeouts=0;
                }else if(++timeouts>600)throw new IllegalStateException("오디오 디코더 응답 시간 초과");
            }
            if(Thread.currentThread().isInterrupted())throw new InterruptedException("편집이 중단되었습니다");
        }finally{
            if(decoder!=null){
                try{decoder.stop();}catch(Exception ignored){}
                decoder.release();
            }
            extractor.release();
        }
    }

    /** Compute real amplitude peaks; memory is bounded for long recordings. */
    public static Scan scan(Context context,Uri uri,Progress callback) throws Exception {
        return scanInternal(context,uri,probe(context,uri),callback,null);
    }
    public static Scan scanProgressively(Context context,Uri uri,Info info,
                                         WaveformProgress callback)throws Exception{
        return scanInternal(context,uri,info==null?probe(context,uri):info,null,callback);
    }
    private static Scan scanInternal(Context context,Uri uri,Info info,Progress callback,
                                     WaveformProgress waveform)throws Exception{
        final long totalUs=Math.max(1,info.durationMs*1000);
        final int length=(int)Math.max(240,Math.min(900000,totalUs/5000));
        final float[] peaks=new float[length];
        final int[] highest={-1};
        final float[] maxPeak={0};
        final long[] decodedFrames={0},latestUs={0},lastUpdateNs={0};
        decode(context,uri,0,Long.MAX_VALUE-1000000,(buf,ptsUs,rate,channels,fmt)->{
            int bytes=bytesPerSample(fmt),frameBytes=channels*bytes;
            if(bytes<=0||frameBytes<=0)return;
            int frames=buf.remaining()/frameBytes;
            if(frames<=0)return;
            // The old implementation divided and multiplied for EVERY PCM
            // frame. Advance the peak position incrementally instead.
            double position=(double)ptsUs*length/totalUs;
            double perFrame=(1000000.0*length)/(Math.max(1,rate)*(double)totalUs);
            for(int f=0;f<frames;f++){
                float max=0;
                for(int c=0;c<channels;c++)max=Math.max(max,amplitude(buf,fmt));
                if(max>maxPeak[0])maxPeak[0]=max;
                int ix=(int)Math.max(0,Math.min(length-1,position));
                if(max>peaks[ix])peaks[ix]=max;
                if(ix>highest[0])highest[0]=ix;
                position+=perFrame;
            }
            decodedFrames[0]+=frames;
            latestUs[0]=Math.max(latestUs[0],Math.min(totalUs,
                ptsUs+(long)frames*1000000L/Math.max(1,rate)));
            if(waveform!=null){
                long now=System.nanoTime();
                if(lastUpdateNs[0]==0 || now-lastUpdateNs[0]>=750000000L){
                    lastUpdateNs[0]=now;
                    int count=Math.min(length,Math.max(1,highest[0]+1));
                    int percent=(int)Math.max(0,Math.min(99,(double)latestUs[0]*100/totalUs));
                    waveform.update(Arrays.copyOf(peaks,count),length,latestUs[0]/1000L,percent,maxPeak[0]>.0005f);
                }
            }
        },callback);
        if(decodedFrames[0]==0)throw new IllegalArgumentException("오디오 파형 데이터를 읽지 못했습니다");
        if(callback!=null)callback.update(100);
        if(waveform!=null)waveform.update(peaks,length,info.durationMs,100,maxPeak[0]>.0005f);
        return new Scan(info,peaks,maxPeak[0]>.0005f);
    }
    private static File makeTemp(Context c,String extension)throws Exception{
        return File.createTempFile("logos_trim_",extension,c.getCacheDir());
    }
    private static File frameCopy(Context c,Uri uri,long startUs,long endUs,
                                  boolean mpeg,Progress callback)throws Exception{
        File output=makeTemp(c,mpeg?".mp3":".m4a");
        MediaExtractor ex=new MediaExtractor();
        MediaMuxer mux=null;
        boolean muxStarted=false;
        try{
            ex.setDataSource(c,uri,null);
            int track=audioTrack(ex);
            ex.selectTrack(track);
            Info audioInfo=getInfo(ex.getTrackFormat(track));
            int outTrack=0;
            if(!mpeg){
                mux=new MediaMuxer(output.getAbsolutePath(),
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                outTrack=mux.addTrack(ex.getTrackFormat(track));
                mux.start();muxStarted=true;
            }
            ByteBuffer sample=ByteBuffer.allocateDirect(4*1024*1024);
            MediaCodec.BufferInfo bufferInfo=new MediaCodec.BufferInfo();
            long first=-1;
            boolean wrote=false;
            int adtsMode=-1;
            // Legacy M4A files can bundle many ADTS frames in one packet.
            // Their timestamps need repair from the beginning: seeking first
            // would lose the accumulated adjustment and select the wrong time.
            if(!mpeg){
                sample.clear();
                int firstSize=ex.readSampleData(sample,0);
                if(firstSize>0){
                    sample.position(0);sample.limit(firstSize);
                    adtsMode=AdtsFrames.isCompleteSequence(sample,0,firstSize)?1:0;
                }
            }
            if(adtsMode!=1)ex.seekTo(startUs,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            AdtsFrames.Timeline adtsTimes=new AdtsFrames.Timeline(audioInfo.rate);
            try(FileOutputStream mp3=mpeg?new FileOutputStream(output):null){
                while(!Thread.currentThread().isInterrupted()){
                    sample.clear();
                    long timestamp=ex.getSampleTime();
                    if(timestamp>=endUs)break;
                    int n=ex.readSampleData(sample,0);
                    if(n<0)break;
                    timestamp=Math.max(0,timestamp);
                    sample.position(0);sample.limit(n);
                    if(adtsMode<0)adtsMode=!mpeg&&AdtsFrames.isCompleteSequence(sample,0,n)?1:0;
                    if(adtsMode==1){
                        if(!AdtsFrames.isCompleteSequence(sample,0,n))
                            throw new IllegalArgumentException("AAC 프레임이 손상되었습니다");
                        int offset=0,index=0;
                        while(offset<n){
                            int header=AdtsFrames.headerLength(sample,offset);
                            int frame=AdtsFrames.frameLength(sample,offset);
                            long framePts=adtsTimes.adjust(timestamp+index*adtsTimes.step());
                            if(framePts>=startUs&&framePts<endUs){
                                if(first<0)first=framePts;
                                sample.position(0);sample.limit(n);
                                bufferInfo.set(offset+header,frame-header,Math.max(0,framePts-first),ex.getSampleFlags());
                                mux.writeSampleData(outTrack,sample,bufferInfo);
                                wrote=true;
                            }
                            offset+=frame;index++;
                        }
                    }else if(timestamp>=startUs){
                        if(first<0)first=timestamp;
                        if(mpeg){
                            byte[] bytes=new byte[n];
                            sample.position(0);sample.get(bytes);
                            mp3.write(bytes);
                        }else{
                            sample.position(0);sample.limit(n);
                            bufferInfo.set(0,n,Math.max(0,timestamp-first),ex.getSampleFlags());
                            mux.writeSampleData(outTrack,sample,bufferInfo);
                        }
                        wrote=true;
                    }
                    progress(callback,timestamp-startUs,Math.max(1,endUs-startUs));
                    if(!ex.advance())break;
                }
            }
            if(Thread.currentThread().isInterrupted())throw new InterruptedException("오디오 준비가 중단되었습니다");
            if(!wrote)throw new IllegalArgumentException("선택한 구간에 저장할 오디오가 없습니다");
            if(muxStarted){mux.stop();muxStarted=false;}
            return output;
        }catch(Exception e){
            output.delete();
            throw e;
        }finally{
            if(mux!=null){
                if(muxStarted)try{mux.stop();}catch(Exception ignored){}
                mux.release();
            }
            ex.release();
        }
    }
    /** Create a temporary playable copy only for older grouped-ADTS files. */
    static File makeLegacyPreview(Context context,Uri uri,Info info,Progress callback)throws Exception{
        if(info==null||!info.legacyGrouped)return null;
        return frameCopy(context,uri,0,info.durationMs*1000L,false,callback);
    }
    private static void le16(RandomAccessFile out,int v)throws Exception{
        out.write(v&255);out.write((v>>>8)&255);
    }
    private static void le32(RandomAccessFile out,long v)throws Exception{
        out.write((int)v&255);out.write((int)(v>>>8)&255);
        out.write((int)(v>>>16)&255);out.write((int)(v>>>24)&255);
    }
    private static void waveHeader(RandomAccessFile out,long audioBytes,int rate,int channels)throws Exception{
        if(audioBytes>0xFFFFFF00L)throw new IllegalArgumentException("WAV 파일이 4GB를 넘습니다. 더 짧은 구간을 선택해 주세요.");
        out.seek(0);
        out.writeBytes("RIFF");le32(out,36+audioBytes);out.writeBytes("WAVE");
        out.writeBytes("fmt ");le32(out,16);le16(out,1);
        le16(out,channels);le32(out,rate);
        le32(out,rate*channels*2L);le16(out,channels*2);
        le16(out,16);out.writeBytes("data");le32(out,audioBytes);
    }
    private static File decodeWave(Context context,Uri uri,long startUs,long endUs,
                                   Progress callback)throws Exception{
        File target=makeTemp(context,".wav");
        int[] format={44100,2};
        long[] bytes={0};
        try(RandomAccessFile out=new RandomAccessFile(target,"rw")){
            out.setLength(0);out.seek(44);
            decode(context,uri,startUs,endUs,(buffer,ptsUs,rate,channels,enc)->{
                format[0]=rate;format[1]=channels;
                int sampleBytes=bytesPerSample(enc);
                int frameBytes=channels*sampleBytes;
                int frames=frameBytes==0?0:buffer.remaining()/frameBytes;
                for(int i=0;i<frames;i++){
                    long position=ptsUs+(long)i*1000000/rate;
                    if(position<startUs||position>=endUs){
                        buffer.position(buffer.position()+frameBytes);
                        continue;
                    }
                    for(int c=0;c<channels;c++){
                        short sample=signedPcm(buffer,enc);
                        out.write(sample&255);
                        out.write((sample>>>8)&255);
                    }
                    bytes[0]+=channels*2L;
                }
            },callback);
            if(bytes[0]<=0)throw new IllegalArgumentException("선택한 구간에 저장할 음성이 없습니다");
            waveHeader(out,bytes[0],format[0],format[1]);
            return target;
        }catch(Exception e){target.delete();throw e;}
    }
    public static Saved trim(Context context,Uri uri,String original,long startMs,
                             long endMs,boolean exactWav,Progress callback) throws Exception{
        return trim(context,uri,original,startMs,endMs,exactWav,null,callback);
    }
    public static Saved trim(Context context,Uri uri,String original,long startMs,
                             long endMs,boolean exactWav,Mp3Tags tags,Progress callback) throws Exception{
        Info info=probe(context,uri);
        long s=Math.max(0,startMs)*1000L;
        long e=Math.min(info.durationMs,endMs)*1000L;
        if(e-s<100000L)throw new IllegalArgumentException("100ms 이상 구간을 선택해 주세요");
        boolean aac="audio/mp4a-latm".equals(info.mime);
        boolean mp3="audio/mpeg".equals(info.mime);
        File tmp=null;
        String extension;
        String type;
        try{
            if(exactWav)tmp=decodeWave(context,uri,s,e,callback);
            else if(aac||mp3){
                try{tmp=frameCopy(context,uri,s,e,mp3,callback);}
                catch(Exception directError){
                    if(mp3&&tags!=null)throw new IllegalStateException("MP3로 저장할 수 없어 태그를 적용하지 못했어요",directError);
                    tmp=decodeWave(context,uri,s,e,callback);
                }
            }else tmp=decodeWave(context,uri,s,e,callback);
            if(mp3&&!exactWav&&tags!=null){
                File tagged=makeTemp(context,".mp3");
                try{Mp3Tags.write(tmp,tagged,tags);}
                catch(Exception error){tagged.delete();throw error;}
                tmp.delete();tmp=tagged;
            }
            String path=tmp.getName().toLowerCase(Locale.US);
            extension=path.endsWith(".mp3")?".mp3":path.endsWith(".m4a")?".m4a":".wav";
            type=".mp3".equals(extension)?"audio/mpeg":
                 ".m4a".equals(extension)?"audio/mp4":"audio/wav";
            String stem=original==null?"녹음 편집":original.replaceAll("\\.[^.]+$","");
            stem=stem.replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]","_").trim();
            if(stem.length()>45)stem=stem.substring(0,45);
            if(stem.isEmpty())stem="녹음 편집";
            String name=stem+"_편집_"+System.currentTimeMillis()%10000000+extension;
            if(Build.VERSION.SDK_INT<29)
                throw new UnsupportedOperationException("저장 기능은 Android 10 이상에서 지원합니다");
            ContentResolver resolver=context.getContentResolver();
            ContentValues values=new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
            values.put(MediaStore.MediaColumns.MIME_TYPE,type);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_MUSIC+"/로고스박스 편집");
            values.put(MediaStore.MediaColumns.IS_PENDING,1);
            Uri saved=resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,values);
            if(saved==null)throw new IllegalStateException("음악 보관함을 만들지 못했습니다");
            try{
                try(InputStream input=new java.io.FileInputStream(tmp);
                    OutputStream output=resolver.openOutputStream(saved,"w")){
                    if(output==null)throw new IllegalStateException("저장소에 쓸 수 없습니다");
                    byte[] chunk=new byte[65536];int n;
                    while((n=input.read(chunk))!=-1){
                        if(Thread.currentThread().isInterrupted())
                            throw new InterruptedException("저장 작업이 중단되었습니다");
                        output.write(chunk,0,n);
                    }
                }
                ContentValues done=new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING,0);
                resolver.update(saved,done,null,null);
            }catch(Exception ex){
                try{resolver.delete(saved,null,null);}catch(Exception ignored){}
                throw ex;
            }
            if(callback!=null)callback.update(100);
            return new Saved(saved,name,type);
        }finally{if(tmp!=null)tmp.delete();}
    }
}
