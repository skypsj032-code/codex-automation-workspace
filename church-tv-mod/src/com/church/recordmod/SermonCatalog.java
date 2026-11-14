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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Persistent, source-aware index of worship metadata; media files are stored elsewhere. */
final class SermonCatalog {
    private static final int MAGIC=0x53434154,VERSION=1,MAX_SOURCES=256,MAX_ENTRIES=100000;
    static final class Snapshot {
        final List<MergedSermons.Entry> entries;final List<Integer> years;final long revision;
        Snapshot(List<MergedSermons.Entry> entries,List<Integer> years,long revision){
            this.entries=entries;this.years=years;this.revision=revision;
        }
    }
    private static final class SourceData {
        final LinkedHashMap<String,MergedSermons.Entry> entries=new LinkedHashMap<>();
        String head="";
        SourceData copy(){SourceData out=new SourceData();out.entries.putAll(entries);out.head=head;return out;}
    }
    private final File file;
    private final Map<String,SourceData> sources=new HashMap<>();
    private boolean complete;private long fullAt,headAt,revision;
    SermonCatalog(File file){this.file=file;read();}
    private SourceData sourceData(String source){
        SourceData data=sources.get(source);
        if(data==null){data=new SourceData();sources.put(source,data);}
        return data;
    }
    synchronized void ensureSource(String source){if(source!=null&&!source.isEmpty())sourceData(source);}
    synchronized void recordEntries(String source,List<MergedSermons.Entry> entries){
        if(source==null||source.isEmpty()||entries==null)return;
        SourceData data=sourceData(source);boolean changed=false;
        for(MergedSermons.Entry entry:entries){
            if(entry==null||entry.source==0||entry.title.isEmpty()||(entry.streamUrl.isEmpty()&&entry.detailUrl.isEmpty()))continue;
            String identity=entry.identity();MergedSermons.Entry previous=data.entries.get(identity);
            MergedSermons.Entry updated=previous==null?entry:entry.merge(previous);
            if(previous==null||!MergedSermons.sameEntry(previous,updated)){data.entries.put(identity,updated);changed=true;}
        }
        if(changed)revision++;
    }
    synchronized void recordHead(String source,List<MergedSermons.Entry> entries){
        if(source==null||source.isEmpty()||entries==null)return;
        sourceData(source).head=signature(entries);
    }
    Snapshot snapshot(String query,String category,int year){return snapshot(query,category,year,"");}
    Snapshot snapshot(String query,String category,int year,String topic){
        List<MergedSermons.Entry> copy=new ArrayList<>();long captured;
        synchronized(this){for(SourceData source:sources.values())copy.addAll(source.entries.values());captured=revision;}
        Map<String,MergedSermons.Entry> merged=new HashMap<>();
        Map<String,MergedSermons.Entry> topicTitles=new HashMap<>();
        Set<String> queryMatches=new HashSet<>(),categoryMatches=new HashSet<>();
        boolean hasQuery=query!=null&&!query.isEmpty(),hasCategory=category!=null&&!category.isEmpty(),
            hasTopic=topic!=null&&!topic.isEmpty();
        for(MergedSermons.Entry entry:copy){
            String id=entry.identity();MergedSermons.Entry previous=merged.get(id);
            if(hasQuery&&SermonResults.matches(entry,query,""))queryMatches.add(id);
            if(hasCategory&&SermonResults.matches(entry,"",category))categoryMatches.add(id);
            if(hasTopic&&SermonTopics.matches(topic,entry.title)&&!topicTitles.containsKey(id))topicTitles.put(id,entry);
            if(previous==null)merged.put(id,entry);
            else if((entry.source&MergedSermons.LOGOS)!=0&&(previous.source&MergedSermons.LOGOS)==0)
                merged.put(id,entry.merge(previous));
            else merged.put(id,previous.merge(entry));
        }
        List<MergedSermons.Entry> matches=new ArrayList<>();TreeSet<Integer> years=new TreeSet<>(Collections.reverseOrder());
        for(MergedSermons.Entry entry:merged.values()){
            String id=entry.identity();
            if(hasQuery&&!queryMatches.contains(id)&&!SermonResults.matches(entry,query,""))continue;
            if(hasCategory&&!categoryMatches.contains(id)&&!SermonResults.matches(entry,"",category))continue;
            if(hasTopic){
                MergedSermons.Entry titled=topicTitles.get(id);
                if(titled==null)continue;
                if(!SermonTopics.matches(topic,entry.title))entry=new MergedSermons.Entry(entry.id,titled.title,entry.date,
                    entry.thumbnail,entry.streamUrl,entry.detailUrl,entry.source,entry.category);
            }
            int found=MergedSermons.yearOf(entry.date);
            if(found>0)years.add(found);
            if(year==0||year==found)matches.add(entry);
        }
        Collections.sort(matches,MergedSermons::compareNewest);
        return new Snapshot(matches,new ArrayList<>(years),captured);
    }
    private synchronized Map<String,SourceData> copySources(Set<String> keys){
        Map<String,SourceData> copy=new HashMap<>();
        for(String key:keys){SourceData value=sources.get(key);copy.put(key,value==null?new SourceData():value.copy());}
        return copy;
    }
    void replaceSources(SermonCatalog candidate,Set<String> keys,long when,boolean full){
        Map<String,SourceData> replacement=candidate.copySources(keys);
        synchronized(this){
            if(full)sources.keySet().retainAll(keys);
            for(String key:keys)sources.put(key,replacement.get(key));
            if(full){complete=true;fullAt=when;}
            headAt=when;revision++;
        }
    }
    synchronized boolean isComplete(){return complete;}
    synchronized long lastFullAt(){return fullAt;}
    synchronized long lastHeadAt(){return headAt;}
    synchronized long revision(){return revision;}
    synchronized void markHeadChecked(long when){headAt=when;}
    synchronized String headSignature(String source){SourceData data=sources.get(source);return data==null?"":data.head;}
    static String signature(List<MergedSermons.Entry> entries){
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            for(MergedSermons.Entry e:entries)if(e!=null){
                String item=e.identity()+"\n"+e.title+"\n"+e.date+"\n"+e.thumbnail+"\n"+e.streamUrl+"\n"+e.detailUrl+"\n"+e.category+"\n";
                digest.update(item.getBytes(StandardCharsets.UTF_8));
            }
            StringBuilder result=new StringBuilder();
            for(byte b:digest.digest()){int n=b&255;result.append(Character.forDigit(n>>>4,16)).append(Character.forDigit(n&15,16));}
            return result.toString();
        }catch(Exception impossible){throw new IllegalStateException(impossible);}
    }
    boolean save(){
        if(file==null)return false;
        Map<String,SourceData> copy;boolean completeCopy;long fullCopy,headCopy;
        synchronized(this){
            copy=new HashMap<>();for(Map.Entry<String,SourceData> item:sources.entrySet())copy.put(item.getKey(),item.getValue().copy());
            completeCopy=complete;fullCopy=fullAt;headCopy=headAt;
        }
        File temp=null;
        try{
            File parent=file.getParentFile();if(parent==null||(!parent.isDirectory()&&!parent.mkdirs()))return false;
            temp=File.createTempFile("sermon-index-", ".tmp",parent);
            try(FileOutputStream stream=new FileOutputStream(temp);
                DataOutputStream out=new DataOutputStream(new BufferedOutputStream(stream))){
                out.writeInt(MAGIC);out.writeInt(VERSION);out.writeBoolean(completeCopy);out.writeLong(fullCopy);out.writeLong(headCopy);
                out.writeInt(copy.size());
                for(Map.Entry<String,SourceData> item:copy.entrySet()){
                    out.writeUTF(item.getKey());out.writeUTF(item.getValue().head);out.writeInt(item.getValue().entries.size());
                    for(MergedSermons.Entry e:item.getValue().entries.values()){
                        out.writeUTF(e.id);out.writeUTF(e.title);out.writeUTF(e.date);out.writeUTF(e.thumbnail);
                        out.writeUTF(e.streamUrl);out.writeUTF(e.detailUrl);out.writeInt(e.source);out.writeUTF(e.category);
                    }
                }
                out.flush();stream.getFD().sync();
            }
            if(temp.renameTo(file)){temp=null;return true;}
        }catch(Exception ignored){}
        finally{if(temp!=null)temp.delete();}
        return false;
    }
    private void read(){
        if(file==null||!file.isFile()||file.length()>64L*1024*1024)return;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            if(in.readInt()!=MAGIC||in.readInt()!=VERSION)return;
            boolean savedComplete=in.readBoolean();long savedFull=in.readLong(),savedHead=in.readLong();
            int count=in.readInt(),total=0;if(count<0||count>MAX_SOURCES)return;
            Map<String,SourceData> loaded=new HashMap<>();
            for(int i=0;i<count;i++){
                String key=in.readUTF(),head=in.readUTF();int size=in.readInt();
                if(key.isEmpty()||size<0||(total+=size)>MAX_ENTRIES)throw new IllegalStateException("Invalid index");
                SourceData data=new SourceData();data.head=head;
                for(int j=0;j<size;j++){
                    MergedSermons.Entry entry=new MergedSermons.Entry(in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),
                        in.readUTF(),in.readUTF(),in.readInt(),in.readUTF());
                    data.entries.put(entry.identity(),entry);
                }
                loaded.put(key,data);
            }
            synchronized(this){sources.clear();sources.putAll(loaded);complete=savedComplete;fullAt=savedFull;headAt=savedHead;revision++;}
        }catch(Exception ignored){}
    }
}
