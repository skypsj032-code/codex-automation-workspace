package com.church.recordmod;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class MergedSermonsTest {
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);}
    private static MergedSermons.Entry item(String id,String date,int source){
        return new MergedSermons.Entry(id,"말씀 "+id,date,"",
            source==MergedSermons.LOGOS?"https://example.com/"+id+".mp4":"",
            source==MergedSermons.YBS?"https://www.ybstv.com/page/subp.html?cd=BS101&mo=_view&seq="+id:"",
            source);
    }
    public static void main(String[] args)throws Exception{
        MergedSermons.Source logos=(page)->page==1?
            Arrays.asList(item("3","2026-08-01",1),item("2","2025-10-01",1)):Collections.emptyList();
        MergedSermons.Source ybs=(page)->page==1?
            Arrays.asList(item("4","2026-09-01",2),item("3","2026-08-01",2),item("1","2024-03-01",2)):
            Collections.emptyList();
        MergedSermons engine=new MergedSermons(Arrays.asList(logos,ybs),0);
        MergedSermons.Batch first=engine.next(2,null,()->false);
        check(first.entries.size()==2,"first page size");
        check(first.entries.get(0).id.equals("4")&&first.entries.get(1).id.equals("3"),"merged chronological order");
        check(first.entries.get(1).source==(MergedSermons.LOGOS|MergedSermons.YBS),"matching item combines both sources");
        check(first.entries.get(1).streamUrl.contains("example.com"),"native direct stream retained");
        MergedSermons.Batch second=engine.next(3,null,()->false);
        check(second.entries.size()==2&&second.entries.get(0).id.equals("2")&&
            second.entries.get(1).id.equals("1"),"pagination has no duplicates");
        MergedSermons filtered=new MergedSermons(Arrays.asList(logos,ybs),2025);
        MergedSermons.Batch year=filtered.next(20,null,()->false);
        check(year.entries.size()==1&&year.entries.get(0).id.equals("2"),"year filter searches both sources");
        check(MergedSermons.yearOf("2024.03.01")==2024&&
            MergedSermons.yearOf("2024-03-01")==2024&&
            MergedSermons.yearOf("날짜 없음")==0,"date parsing");
        MergedSermons.Source bad=page->{throw new java.io.IOException("offline");};
        MergedSermons partial=new MergedSermons(Arrays.asList(logos,bad),0);
        MergedSermons.Batch batch=partial.next(10,null,()->false);
        check(!batch.entries.isEmpty()&&batch.failures==1,"one failed source does not hide others");
        MergedSermons.Source longHistory=page->page<=8?
            Collections.singletonList(item(String.valueOf(100+page),page==8?"2020-01-01":"2026-01-01",1)):
            Collections.emptyList();
        MergedSermons historic=new MergedSermons(Collections.singletonList(longHistory),2020);
        MergedSermons.Batch progress=historic.next(10,null,()->false);
        check(progress.entries.isEmpty()&&progress.searching&&progress.more,"long year search is resumable");
        boolean laterFound=false;
        for(int round=0;round<12&&!laterFound;round++){
            MergedSermons.Batch found=historic.next(10,null,()->false);
            for(MergedSermons.Entry entry:found.entries)if(entry.id.equals("108"))laterFound=true;
        }
        check(laterFound,"later pages remain searchable in incremental rounds");
        System.out.println("MERGED_SERMONS_PASS");
    }
}
