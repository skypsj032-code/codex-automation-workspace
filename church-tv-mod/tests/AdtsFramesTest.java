package com.church.recordmod;
import java.nio.ByteBuffer;
import java.util.Arrays;

public final class AdtsFramesTest {
    private static byte[] frame(int payload, boolean crc){
        int header=crc?9:7, len=payload+header;
        byte[] b=new byte[len];
        b[0]=(byte)0xff; b[1]=(byte)(crc?0xf0:0xf1);
        b[2]=(byte)0x50; b[3]=(byte)(0x80|((len>>11)&3));
        b[4]=(byte)(len>>3); b[5]=(byte)(((len&7)<<5)|0x1f);
        b[6]=(byte)0xfc;
        Arrays.fill(b,header,len,(byte)0x35);
        return b;
    }
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        byte[] a=frame(17,false), b=frame(23,true), all=new byte[a.length+b.length];
        System.arraycopy(a,0,all,0,a.length);System.arraycopy(b,0,all,a.length,b.length);
        ByteBuffer buf=ByteBuffer.wrap(all);
        check(AdtsFrames.isCompleteSequence(buf,0,all.length),"multiple ADTS access units");
        check(AdtsFrames.headerLength(buf,0)==7 && AdtsFrames.frameLength(buf,0)==a.length,"first header");
        check(AdtsFrames.headerLength(buf,a.length)==9 && AdtsFrames.frameLength(buf,a.length)==b.length,"CRC header");
        check(!AdtsFrames.isCompleteSequence(buf,0,all.length-1),"truncated last frame");
        byte[] damaged=all.clone();damaged[a.length]=0;
        check(!AdtsFrames.isCompleteSequence(ByteBuffer.wrap(damaged),0,damaged.length),"invalid second frame");
        check(!AdtsFrames.isCompleteSequence(ByteBuffer.wrap(all),-1,all.length),"invalid bounds");
        check(!AdtsFrames.isCompleteSequence(ByteBuffer.wrap(new byte[]{1,2,3,4,5,6,7,8}),0,8),"raw AAC");
        byte[] multiblock=a.clone();multiblock[6]=(byte)0xfd;
        check(!AdtsFrames.isCompleteSequence(ByteBuffer.wrap(multiblock),0,multiblock.length),"multi-block frame rejected");
        buf.position(3);check(AdtsFrames.isCompleteSequence(buf,0,all.length) && buf.position()==3,"no position side effects");
        AdtsFrames.Timeline time=new AdtsFrames.Timeline(44100);
        long step=time.step();
        check(time.adjust(0)==0,"timeline start");
        check(time.adjust(step)==step,"normal next frame");
        check(time.adjust(step)==2*step,"overlapping group advances a frame");
        check(time.adjust(step*2)==3*step,"group correction persists");
        check(time.adjust(step*20)==step*21,"larger gaps are preserved");
        System.out.println("ADTS_REGRESSION_PASS");
    }
}
