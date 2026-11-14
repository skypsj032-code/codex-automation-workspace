package com.church.recordmod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A later source can reveal a newer sermon after earlier batches are shown. */
final class SermonResults {
    private final List<MergedSermons.Entry> entries=new ArrayList<>();
    int add(MergedSermons.Entry entry){
        int index=0;
        while(index<entries.size()&&MergedSermons.compareNewest(entries.get(index),entry)<=0)index++;
        entries.add(index,entry);
        return index;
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
