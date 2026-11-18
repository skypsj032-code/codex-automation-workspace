package com.church.recordmod;

public final class OfflineIdentityTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        String first=OfflineIdentity.key("seq:123","기존 말씀","2024-01-01","https://example.test/a");
        String alternate=OfflineIdentity.key("seq:123","다른 제목","2024-01-01","https://example.test/b");
        check(first.equals(alternate),"the same sermon keeps one download identity when its displayed title changes");
        check(!first.equals(OfflineIdentity.key("seq:124","기존 말씀","2024-01-01","https://example.test/a")),
            "different sermon IDs are not conflated even with identical title and date");
        check(OfflineIdentity.legacyKey("기존 말씀","2024-01-01","https://example.test/a")
            .equals("c1187a280bedcff15a6fe12501549ac70b7dba7990b550e23457d5ca9a8058df"),
            "old download identities remain compatible");
        String legacy=OfflineIdentity.legacyKey("다른 제목","2024-01-01","");
        check(OfflineIdentity.matches(legacy,"다른 제목","2024-01-01","seq:123","기존 말씀","다른 제목","2024-01-01",""),
            "an existing download is found through an alternate source title");
        check(!OfflineIdentity.matches(OfflineIdentity.key("seq:124","기존 말씀","2024-01-01",""),"기존 말씀","2024-01-01",
            "seq:123","기존 말씀","","2024-01-01",""),"another stable sermon identity does not match by title alone");
        check(OfflineIdentity.matches("","기존 말씀","2024-01-01","seq:123","기존 말씀","","2024-01-01",""),
            "very old downloads without identity are found by exact title and date");
        String audio=OfflineIdentity.key("seq:123","기존 말씀","2024-01-01","",true);
        check(!audio.equals(first),"a sermon can have both a video and an audio download");
        check(OfflineIdentity.matches(audio,"기존 말씀","2024-01-01","seq:123","다른 제목","","2024-01-01","",true),
            "a renamed audio download keeps its identity");
        check(!OfflineIdentity.matches(audio,"기존 말씀","2024-01-01","seq:123","기존 말씀","","2024-01-01",""),
            "audio downloads do not appear as saved video");
        check(!OfflineIdentity.matches("","기존 말씀","2024-01-01","seq:123","기존 말씀","","2024-01-01","",true),
            "old records without an identity cannot satisfy a new audio request");
        OfflineQueue queue=new OfflineQueue();
        check(queue.add(new OfflineQueue.Job(first,"https://example.test/a","기존 말씀","2024-01-01",""))&&
              queue.add(new OfflineQueue.Job(audio,"https://example.test/a","기존 말씀","2024-01-01","")),
              "the same source can queue both formats independently");
        check(!queue.claim().audioOnly(),"the video request stays a video request");
        queue.completed(first);
        check(queue.claim().audioOnly(),"the audio request stays audio when it starts");
        check(queue.recoverInterrupted()&&queue.retry(audio)&&queue.claim().audioOnly(),
            "audio mode survives interruption and retry");
        System.out.println("OFFLINE_IDENTITY_PASS");
    }
}
