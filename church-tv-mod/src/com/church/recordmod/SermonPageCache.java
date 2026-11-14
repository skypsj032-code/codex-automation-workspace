package com.church.recordmod;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/** Disposable, bounded page metadata cache; downloaded media lives elsewhere. */
final class SermonPageCache {
    interface Clock {long now();}
    private static final int MAGIC=0x53455232,MAX_ENTRIES=1000,MAX_PAGES=600;
    private static final long FIRST_PAGE_TTL=5L*60*1000,OLDER_PAGE_TTL=60L*60*1000;
    private static final ConcurrentHashMap<String,ReentrantLock> LOCKS=new ConcurrentHashMap<>();
    private static final AtomicInteger WRITES=new AtomicInteger();
    private final File directory;private final Clock clock;
    SermonPageCache(File cacheRoot){this(cacheRoot,System::currentTimeMillis);}
    SermonPageCache(File cacheRoot,Clock clock){directory=new File(cacheRoot,"sermon_pages_v1");this.clock=clock;}
    List<MergedSermons.Entry> load(String sourceKey,int page,MergedSermons.Source source)throws Exception{
        if(page<1||sourceKey==null||sourceKey.isEmpty())return source.load(page);
        String hash=hash(sourceKey+"\n"+page);
        String sourceHash=hash(sourceKey);
        File anchorFile=new File(directory,sourceHash+".anchor");
        File boundFile=new File(directory,sourceHash+".bound");
        String lockKey=directory.getAbsolutePath()+"/"+hash;
        ReentrantLock newLock=new ReentrantLock();ReentrantLock existing=LOCKS.putIfAbsent(lockKey,newLock);
        ReentrantLock lock=existing==null?newLock:existing;
        // A stalled earlier request should not trap every later retry behind its cache lock.
        if(!lock.tryLock(1,TimeUnit.SECONDS))return source.load(page);
        try{
            File target=new File(directory,hash+".page");
            String anchor=readAnchor(anchorFile);
            List<MergedSermons.Entry> cached=read(target,page,anchor);
            MergedSermons.BoundedSource bounded=page==1&&source instanceof MergedSermons.BoundedSource?
                (MergedSermons.BoundedSource)source:null;
            if(cached!=null){
                if(bounded==null)return cached;
                int bound=readBound(boundFile,anchor);
                if(bound>0){bounded.restoreLastPage(bound);return cached;}
            }
            List<MergedSermons.Entry> result;
            try{result=source.load(page);}
            catch(Exception error){
                if(cached!=null&&!(error instanceof InterruptedException)&&!Thread.currentThread().isInterrupted()){
                    if(bounded!=null)bounded.restoreLastPage(0);
                    return cached;
                }
                throw error;
            }
            if(cached!=null&&(result==null||result.isEmpty())){
                if(bounded!=null)bounded.restoreLastPage(0);
                return cached;
            }
            // A parser failure can look like an empty page, so do not persist it.
            if(result!=null&&!result.isEmpty()&&result.size()<=MAX_ENTRIES){
                if(page==1){
                    anchor=signature(result);
                    if(writeAnchor(anchorFile,anchor)){
                        write(target,result,anchor);
                        if(bounded!=null&&bounded.lastPage()>0&&bounded.lastPage()<=10000)
                            writeBound(boundFile,anchor,bounded.lastPage());
                    }
                }else if(!anchor.isEmpty()&&anchor.equals(readAnchor(anchorFile)))write(target,result,anchor);
            }
            return result;
        }finally{lock.unlock();}
    }
    private List<MergedSermons.Entry> read(File file,int page,String anchor){
        if(anchor.isEmpty()||!file.isFile()||file.length()>2L*1024*1024)return null;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            if(in.readInt()!=MAGIC)return null;
            long age=clock.now()-in.readLong(),ttl=page==1?FIRST_PAGE_TTL:OLDER_PAGE_TTL;
            if(age<0||age>ttl)return null;
            if(!anchor.equals(in.readUTF()))return null;
            int count=in.readInt();if(count<1||count>MAX_ENTRIES)return null;
            List<MergedSermons.Entry> entries=new ArrayList<>();
            for(int i=0;i<count;i++)entries.add(new MergedSermons.Entry(
                in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),in.readInt(),in.readUTF()));
            return entries;
        }catch(Exception ignored){return null;}
    }
    private void write(File target,List<MergedSermons.Entry> entries,String anchor){
        File temp=null;
        try{
            if(!directory.isDirectory()&&!directory.mkdirs())return;
            temp=File.createTempFile("sermon-", ".tmp",directory);
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){
                out.writeInt(MAGIC);out.writeLong(clock.now());out.writeUTF(anchor);out.writeInt(entries.size());
                for(MergedSermons.Entry e:entries){
                    out.writeUTF(e.id);out.writeUTF(e.title);out.writeUTF(e.date);out.writeUTF(e.thumbnail);
                    out.writeUTF(e.streamUrl);out.writeUTF(e.detailUrl);out.writeInt(e.source);out.writeUTF(e.category);
                }
            }
            if(temp.renameTo(target))temp=null;
            if(WRITES.incrementAndGet()%20==0)prune();
        }catch(Exception ignored){}
        finally{if(temp!=null)temp.delete();}
    }
    private String readAnchor(File file){
        if(!file.isFile()||file.length()>512)return "";
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            return in.readUTF();
        }catch(Exception ignored){return "";}
    }
    private int readBound(File file,String anchor){
        if(anchor.isEmpty()||!file.isFile()||file.length()>512)return 0;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            if(!anchor.equals(in.readUTF()))return 0;
            int bound=in.readInt();return bound>0&&bound<=10000?bound:0;
        }catch(Exception ignored){return 0;}
    }
    private void writeBound(File target,String anchor,int page){
        File temp=null;
        try{
            if(!directory.isDirectory()&&!directory.mkdirs())return;
            temp=File.createTempFile("bound-", ".tmp",directory);
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){
                out.writeUTF(anchor);out.writeInt(page);
            }
            if(temp.renameTo(target))temp=null;
        }catch(Exception ignored){}
        finally{if(temp!=null)temp.delete();}
    }
    private boolean writeAnchor(File target,String value){
        File temp=null;
        try{
            if(!directory.isDirectory()&&!directory.mkdirs())return false;
            temp=File.createTempFile("anchor-", ".tmp",directory);
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){out.writeUTF(value);}
            if(temp.renameTo(target)){temp=null;return true;}
        }catch(Exception ignored){}
        finally{if(temp!=null)temp.delete();}
        return false;
    }
    private static String signature(List<MergedSermons.Entry> entries)throws Exception{
        StringBuilder value=new StringBuilder();
        for(MergedSermons.Entry e:entries)value.append(e.identity()).append('|').append(e.date).append('\n');
        return hash(value.toString());
    }
    private void prune(){
        File[] pages=directory.listFiles((dir,name)->name.endsWith(".page"));
        if(pages==null||pages.length<=MAX_PAGES)return;
        Arrays.sort(pages,(a,b)->Long.compare(a.lastModified(),b.lastModified()));
        for(int i=0;i<pages.length-MAX_PAGES;i++)pages[i].delete();
    }
    private static String hash(String value)throws Exception{
        byte[] data=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder out=new StringBuilder();
        for(byte b:data){int n=b&255;out.append(Character.forDigit(n>>>4,16)).append(Character.forDigit(n&15,16));}
        return out.toString();
    }
}
