package com.church.recordmod;

public final class SelectionHistoryTest {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static void range(SelectionHistory.Range value,long a,long b){
        check(value!=null && value.startMs==a && value.endMs==b,"unexpected selection");
    }
    public static void main(String[] args){
        SelectionHistory h=new SelectionHistory(3);
        h.reset(0,10000);
        check(!h.canUndo()&&!h.canRedo(),"initial history empty");
        h.record(0,10000);check(!h.canUndo(),"no-op not recorded");
        h.record(1000,10000);h.record(1000,8000);
        range(h.undo(),1000,10000);range(h.undo(),0,10000);
        check(!h.canUndo()&&h.canRedo(),"undo boundary");
        range(h.redo(),1000,10000);
        h.record(2000,8000);check(!h.canRedo(),"new edit discards redo branch");
        h.record(3000,8000);h.record(4000,8000);
        range(h.undo(),3000,8000);range(h.undo(),2000,8000);
        check(!h.canUndo(),"history capacity is bounded");
        h.reset(0,5000);check(!h.canUndo()&&!h.canRedo(),"new file clears history");
        System.out.println("SELECTION_HISTORY_PASS");
    }
}
