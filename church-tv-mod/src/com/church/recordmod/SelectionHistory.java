package com.church.recordmod;

import java.util.ArrayList;

/** Bounded, non-destructive history of completed selection gestures. */
final class SelectionHistory {
    static final class Range {
        final long startMs,endMs;
        Range(long start,long end){startMs=start;endMs=end;}
    }
    private final int capacity;
    private final ArrayList<Range> states=new ArrayList<>();
    private int cursor=-1;
    SelectionHistory(int limit){capacity=Math.max(2,limit);}
    void reset(long start,long end){states.clear();states.add(new Range(start,end));cursor=0;}
    void record(long start,long end){
        if(cursor<0){reset(start,end);return;}
        Range current=states.get(cursor);
        if(current.startMs==start&&current.endMs==end)return;
        while(states.size()>cursor+1)states.remove(states.size()-1);
        states.add(new Range(start,end));cursor++;
        if(states.size()>capacity){states.remove(0);cursor--;}
    }
    boolean canUndo(){return cursor>0;}
    boolean canRedo(){return cursor>=0&&cursor+1<states.size();}
    Range undo(){return canUndo()?states.get(--cursor):null;}
    Range redo(){return canRedo()?states.get(++cursor):null;}
}
