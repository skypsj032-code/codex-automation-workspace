package com.church.recordmod;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

public final class SermonCatalogTest {
    private static void check(boolean pass,String message){if(!pass)throw new AssertionError(message);}
    private static MergedSermons.Entry entry(String id,String title,String date,int source,String category){
        return new MergedSermons.Entry(id,title,date,"thumb",source==MergedSermons.LOGOS?"https://example.test/stream":"",
            source==MergedSermons.YBS?"https://example.test/"+id:"",source,category);
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("sermon-catalog").toFile();File file=new File(dir,"index.bin");
        File old=new File(dir,"v1.bin");
        try(java.io.DataOutputStream out=new java.io.DataOutputStream(new java.io.FileOutputStream(old))){
            out.writeInt(0x53434154);out.writeInt(1);out.writeBoolean(true);out.writeLong(100);out.writeLong(200);
            out.writeInt(1);out.writeUTF("logos");out.writeUTF("");out.writeInt(1);
            out.writeUTF("33");out.writeUTF("예전 목록");out.writeUTF("2015-01-01");out.writeUTF("");
            out.writeUTF("https://example.test/video");out.writeUTF("");out.writeInt(MergedSermons.LOGOS);out.writeUTF("");
        }
        SermonCatalog migrated=new SermonCatalog(old);
        check(migrated.isComplete()&&migrated.snapshot("","",2015).entries.size()==1,
            "v1 catalog is still readable after adding alternate titles");
        check(migrated.save()&&new SermonCatalog(old).snapshot("","",2015).entries.size()==1,
            "v1 catalog migrates safely to v2");
        SermonCatalog catalog=new SermonCatalog(file);
        check(catalog.snapshot("","",0).years.isEmpty(),"an empty catalog must not invent selectable years");
        MergedSermons.Entry a=entry("10","말씀 A","2010-01-01",MergedSermons.LOGOS,"");
        MergedSermons.Entry b=entry("20","말씀 B","2020-01-01",MergedSermons.LOGOS,"");
        MergedSermons.Entry a2=entry("10","말씀 A","2010-01-01",MergedSermons.YBS,"금요철야예배");
        MergedSermons.Entry c=entry("30","말씀 C","2025-01-01",MergedSermons.YBS,"주일 2부 예배");
        catalog.recordEntries("logos",Arrays.asList(a,b));catalog.recordEntries("ybs",Arrays.asList(a2,c));
        SermonCatalog.Snapshot snapshot=catalog.snapshot("","",0);
        check(snapshot.years.equals(Arrays.asList(2025,2020,2010)),"years come only from indexed videos");
        check(snapshot.entries.size()==3&&snapshot.entries.get(2).source==(MergedSermons.LOGOS|MergedSermons.YBS),
            "both providers are combined without losing playback information");
        check(catalog.snapshot("","금요철야예배",0).years.equals(Collections.singletonList(2010)),"years follow the selected worship type");
        check(catalog.snapshot("말씀 C","",0).years.equals(Collections.singletonList(2025)),"years follow the keyword filter");
        SermonCatalog shared=new SermonCatalog(null);
        shared.recordEntries("sunday",Collections.singletonList(entry("77","같은 말씀","2011-01-01",MergedSermons.YBS,"주일 2부 예배")));
        shared.recordEntries("special",Collections.singletonList(entry("77","같은 말씀","2011-01-01",MergedSermons.YBS,"특별예배 · 새벽예배")));
        check(shared.snapshot("","주일 2부 예배",0).years.equals(Collections.singletonList(2011))&&
              shared.snapshot("","특별예배 · 새벽예배",0).years.equals(Collections.singletonList(2011)),
            "a video listed in two worship types remains discoverable in each type");
        check(catalog.snapshot("","",1990).entries.isEmpty(),"a missing year produces no matches");
        catalog.recordHead("logos",Arrays.asList(a,b));catalog.recordHead("ybs",Arrays.asList(a2,c));
        SermonCatalog complete=new SermonCatalog(null);complete.recordEntries("logos",Arrays.asList(a,b));
        complete.recordEntries("ybs",Arrays.asList(a2,c));complete.recordHead("logos",Arrays.asList(a,b));complete.recordHead("ybs",Arrays.asList(a2,c));
        catalog.replaceSources(complete,new HashSet<>(Arrays.asList("logos","ybs")),12345,true);
        check(catalog.isComplete()&&catalog.lastFullAt()==12345&&catalog.save(),"a completed index is safely saved");
        SermonCatalog restored=new SermonCatalog(file);
        check(restored.isComplete()&&restored.snapshot("","",0).years.equals(snapshot.years),"years and items survive restart");
        check(restored.headSignature("ybs").equals(SermonCatalog.signature(Arrays.asList(a2,c))),"head fingerprint survives restart");
        SermonCatalog changed=new SermonCatalog(null);
        changed.recordEntries("ybs",Collections.singletonList(entry("30","새 말씀","2026-02-01",MergedSermons.YBS,"주일 2부 예배")));
        changed.recordHead("ybs",Collections.singletonList(entry("30","새 말씀","2026-02-01",MergedSermons.YBS,"주일 2부 예배")));
        restored.replaceSources(changed,Collections.singleton("ybs"),23456,false);
        check(restored.snapshot("","",0).years.equals(Arrays.asList(2026,2020,2010)),
            "refresh removes years only when their last item was removed across all sources");
        check(restored.snapshot("","",2026).entries.get(0).title.equals("새 말씀"),"refreshed metadata wins");
        check(restored.lastFullAt()==12345,"a partial refresh does not pretend to be a full refresh");
        check(restored.save(),"updated index saved");
        Files.write(file.toPath(),new byte[]{1,2,3});
        check(new SermonCatalog(file).snapshot("","",0).years.isEmpty(),"corrupt disposable index is handled safely");
        System.out.println("SERMON_CATALOG_PASS");
    }
}
