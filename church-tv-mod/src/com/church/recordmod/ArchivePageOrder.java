package com.church.recordmod;

import java.util.List;
import java.util.Collections;

/** Visits an archive's pages, keeping the source responsible for discovering its bound. */
final class ArchivePageOrder implements MergedSermons.Source {
    private final MergedSermons.BoundedSource source;
    private volatile boolean checkedOldest;
    ArchivePageOrder(MergedSermons.BoundedSource source){this.source=source;}
    boolean oldestChecked(){return checkedOldest;}
    boolean singlePage(){return source.lastPage()==1;}
    public List<MergedSermons.Entry> load(int page)throws Exception{
        if(page<=1){
            List<MergedSermons.Entry> entries=source.load(page);
            if(page==1&&source.lastPage()==1&&entries!=null&&!entries.isEmpty())checkedOldest=true;
            return entries;
        }
        int last=source.lastPage();
        if(last<1||last>10000)return source.load(page);
        int actual=last-page+2;
        if(actual<2)return Collections.emptyList();
        List<MergedSermons.Entry> entries=source.load(actual);
        if(page==2&&(entries==null||entries.isEmpty())){
            // A stale last-page link or an unexpected empty response must not
            // turn an incomplete search into a false "no sermons" result.
            source.restoreLastPage(0);
            throw new java.io.IOException("오래된 목록을 다시 확인해야 합니다");
        }
        if(page==2&&entries!=null&&!entries.isEmpty())checkedOldest=true;
        return entries;
    }
}
