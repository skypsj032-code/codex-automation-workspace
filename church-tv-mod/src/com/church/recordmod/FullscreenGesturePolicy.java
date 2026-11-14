package com.church.recordmod;

/** Pure decisions shared by both video players. */
final class FullscreenGesturePolicy {
    private FullscreenGesturePolicy() {}
    static int drag(float dx,float dy,float startX,int width,int slop,
                    boolean live,boolean canSeek,boolean enabled){
        if(!enabled || width<=0)return 0;
        float x=Math.abs(dx),y=Math.abs(dy);
        if(x<slop && y<slop)return 0;
        if(x>y*1.2f)return !live&&canSeek?3:0;
        if(y>x*1.2f)return startX<width/2f?1:2;
        return 0;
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
