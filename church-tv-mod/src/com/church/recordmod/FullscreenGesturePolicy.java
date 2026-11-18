package com.church.recordmod;

/** Pure decisions shared by both video players. */
final class FullscreenGesturePolicy {
    static final int SHRINK=4;
    private FullscreenGesturePolicy() {}
    static int drag(float dx,float dy,float startX,int width,int slop,
                    boolean live,boolean canSeek,boolean enabled){
        if(!enabled || width<=0)return 0;
        float x=Math.abs(dx),y=Math.abs(dy);
        if(x<slop && y<slop)return 0;
        if(x>y*1.2f)return !live&&canSeek?3:0;
        if(y>x*1.2f){
            // Leave both sides available for brightness and volume.
            if(dy>0 && startX>=width*.35f && startX<=width*.65f)return SHRINK;
            return startX<width/2f?1:2;
        }
        return 0;
    }
    static int resizeDirection(float dx,float dy,int minimum){
        float distance=Math.abs(dy);
        if(distance<minimum||distance<=Math.abs(dx)*1.2f)return 0;
        return dy<0?-1:1;
    }
    static float dragOffset(float displacement,float resistanceStart){
        float distance=Math.abs(displacement);
        if(distance<=resistanceStart)return displacement;
        float excess=distance-resistanceStart;
        return Math.copySign(resistanceStart+resistanceStart*excess/(resistanceStart+excess),displacement);
    }
    static int seekTarget(int start,int duration,float dx,int width){
        if(duration<=0||width<=0)return start;
        long range=Math.min((long)duration,600000L);
        long target=start+(long)(range*dx/width);
        return (int)Math.max(0,Math.min((long)duration,target));
    }
    static int[] videoRect(int width,int height,int videoWidth,int videoHeight,boolean crop){
        if(width<=0||height<=0)return new int[]{0,0,Math.max(0,width),Math.max(0,height)};
        if(videoWidth<=0||videoHeight<=0){videoWidth=16;videoHeight=9;}
        double sx=(double)width/videoWidth,sy=(double)height/videoHeight;
        double scale=crop?Math.max(sx,sy):Math.min(sx,sy);
        int w=(int)Math.round(videoWidth*scale),h=(int)Math.round(videoHeight*scale);
        return new int[]{(width-w)/2,(height-h)/2,w,h};
    }
}
