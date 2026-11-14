package com.church.recordmod;

import java.lang.management.ManagementFactory;
import java.util.Locale;

/** Large lists should stay ordered and merged without excessive temporary allocations. */
public final class SermonResultsScaleTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        int count=2400;MergedSermons.Entry[] first=new MergedSermons.Entry[count],copies=new MergedSermons.Entry[count/4];
        for(int i=0;i<count;i++){
            String date=String.format(Locale.ROOT,"2020-%02d-%02d",i%12+1,i%28+1);
            first[i]=new MergedSermons.Entry(""+(10000+i),"말씀 "+i,date,"","","https://example.test/page",MergedSermons.YBS);
            if(i%4==0)copies[i/4]=new MergedSermons.Entry(""+(10000+i),"말씀 "+i,date,"","https://example.test/video","",MergedSermons.LOGOS);
        }
        java.lang.management.ThreadMXBean base=ManagementFactory.getThreadMXBean();
        com.sun.management.ThreadMXBean memory=base instanceof com.sun.management.ThreadMXBean?
            (com.sun.management.ThreadMXBean)base:null;
        boolean measured=memory!=null&&memory.isThreadAllocatedMemorySupported();
        if(measured&&!memory.isThreadAllocatedMemoryEnabled())memory.setThreadAllocatedMemoryEnabled(true);
        long thread=Thread.currentThread().getId();long before=measured?memory.getThreadAllocatedBytes(thread):0;
        SermonResults results=new SermonResults();
        for(int j=0;j<count;j++)results.upsert(first[(j*733)%count]);
        for(MergedSermons.Entry copy:copies)results.upsert(copy);
        long allocated=measured?memory.getThreadAllocatedBytes(thread)-before:0;
        check(results.size()==count,"all distinct sermons remain present");
        int merged=0;
        for(int i=0;i<count;i++){
            MergedSermons.Entry e=results.get(i);
            if(i>0)check(MergedSermons.compareNewest(results.get(i-1),e)<=0,"results remain newest first");
            if(e.source==(MergedSermons.LOGOS|MergedSermons.YBS)){
                merged++;check(!e.streamUrl.isEmpty()&&!e.detailUrl.isEmpty(),"both sources survive merging");
            }
        }
        check(merged==copies.length,"all copies merge exactly once");
        check(!measured||allocated<150L*1024*1024,"sorting a large list should not allocate hundreds of megabytes: "+allocated);
        System.out.println("SERMON_RESULTS_SCALE_PASS allocated="+allocated+" entries="+count);
    }
}
