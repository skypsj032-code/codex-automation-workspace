package com.church.recordmod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A later source can reveal a newer sermon after earlier batches are shown. */
final class SermonResults {
    static final class Change {
        final int oldIndex,index;final MergedSermons.Entry entry;final boolean changed;
        Change(int oldIndex,int index,MergedSermons.Entry entry,boolean changed){
            this.oldIndex=oldIndex;this.index=index;this.entry=entry;this.changed=changed;
        }
    }
    private final List<MergedSermons.Entry> entries=new ArrayList<>();
    int add(MergedSermons.Entry entry){return upsert(entry).index;}
    Change upsert(MergedSermons.Entry entry){
        int oldIndex=-1;
        for(int i=0;i<entries.size();i++)if(entries.get(i).identity().equals(entry.identity())){
            oldIndex=i;break;
        }
        if(oldIndex>=0){
            MergedSermons.Entry old=entries.get(oldIndex);
            MergedSermons.Entry merged=old.merge(entry);
            if(MergedSermons.sameEntry(old,merged))return new Change(oldIndex,oldIndex,old,false);
            entries.remove(oldIndex);entry=merged;
        }
        int index=0;
        while(index<entries.size()&&MergedSermons.compareNewest(entries.get(index),entry)<=0)index++;
        entries.add(index,entry);
        return new Change(oldIndex,index,entry,true);
    }
    MergedSermons.Entry get(int index){return entries.get(index);}
    int size(){return entries.size();}
    static boolean matches(MergedSermons.Entry item,String query,String category){
        String title=normalize(item.title);
        String q=normalize(query);
        if(!q.isEmpty()&&!title.contains(q))return false;
        String c=normalize(category);
        if(c.isEmpty())return true;
        String known=normalize(item.category);
        return !known.isEmpty()?known.equals(c):title.contains(c);
    }
    private static String normalize(String value){
        return value==null?"":value.toLowerCase(Locale.ROOT).replaceAll("\\s+","");
    }
}
