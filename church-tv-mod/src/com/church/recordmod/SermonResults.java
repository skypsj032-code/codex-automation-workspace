package com.church.recordmod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** A later source can reveal a newer sermon after earlier batches are shown. */
final class SermonResults {
    static final class Change {
        final int oldIndex,index;final MergedSermons.Entry entry;final boolean changed;
        Change(int oldIndex,int index,MergedSermons.Entry entry,boolean changed){
            this.oldIndex=oldIndex;this.index=index;this.entry=entry;this.changed=changed;
        }
    }
    private final List<MergedSermons.Entry> entries=new ArrayList<>();
    private final Map<String,MergedSermons.Entry> byIdentity=new HashMap<>();
    int add(MergedSermons.Entry entry){return upsert(entry).index;}
    Change upsert(MergedSermons.Entry entry){
        String identity=entry.identity();
        MergedSermons.Entry old=byIdentity.get(identity);
        int oldIndex=-1;
        if(old!=null){
            oldIndex=entries.indexOf(old);
            MergedSermons.Entry merged=old.merge(entry);
            if(MergedSermons.sameEntry(old,merged))return new Change(oldIndex,oldIndex,old,false);
            entries.remove(oldIndex);entry=merged;
        }
        int low=0,high=entries.size();
        while(low<high){
            int middle=(low+high)>>>1;
            if(MergedSermons.compareNewest(entries.get(middle),entry)<=0)low=middle+1;
            else high=middle;
        }
        entries.add(low,entry);byIdentity.put(identity,entry);
        return new Change(oldIndex,low,entry,true);
    }
    MergedSermons.Entry get(int index){return entries.get(index);}
    int size(){return entries.size();}
    static List<MergedSermons.Entry> keepVisiblePrefix(List<MergedSermons.Entry> current,int visible,List<MergedSermons.Entry> updated){
        int count=Math.min(Math.max(visible,0),current.size());
        List<MergedSermons.Entry> result=new ArrayList<>(count+updated.size());
        Set<String> shown=new HashSet<>();
        for(int i=0;i<count;i++){
            MergedSermons.Entry entry=current.get(i);
            result.add(entry);shown.add(entry.identity());
        }
        for(MergedSermons.Entry entry:updated)if(shown.add(entry.identity()))result.add(entry);
        return result;
    }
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
