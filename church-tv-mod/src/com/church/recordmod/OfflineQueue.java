package com.church.recordmod;

import java.util.ArrayList;
import java.util.List;

/** Pure queue policy; callers persist changes and execute one job at a time. */
final class OfflineQueue {
    static final class Job {
        final String id,url,title,date,thumbnail;
        String state="waiting",message="";
        Job(String id,String url,String title,String date,String thumbnail){
            this.id=id;this.url=url;this.title=title;this.date=date;this.thumbnail=thumbnail;
        }
        Job copy(){Job j=new Job(id,url,title,date,thumbnail);j.state=state;j.message=message;return j;}
        boolean audioOnly(){return OfflineIdentity.isAudio(id);}
        String displayTitle(){return title+(audioOnly()?" · 음성":" · 영상");}
    }
    private final List<Job> jobs=new ArrayList<>();
    boolean add(Job job){if(find(job.id)!=null)return false;jobs.add(job);return true;}
    void restore(Job job){if(find(job.id)==null)jobs.add(job);}
    Job find(String id){for(Job j:jobs)if(j.id.equals(id))return j;return null;}
    List<Job> list(){List<Job> out=new ArrayList<>();for(Job j:jobs)out.add(j.copy());return out;}
    Job claim(){
        for(Job j:jobs)if("downloading".equals(j.state))return null;
        for(Job j:jobs)if("waiting".equals(j.state)){j.state="downloading";j.message="";return j.copy();}
        return null;
    }
    void completed(String id){remove(id);}
    void failed(String id,String message){Job j=find(id);if(j!=null){j.state="failed";j.message=message==null?"":message;}}
    boolean retry(String id){Job j=find(id);if(j==null||!"failed".equals(j.state))return false;j.state="waiting";j.message="";return true;}
    boolean remove(String id){Job j=find(id);return j!=null&&jobs.remove(j);}
    boolean recoverInterrupted(){
        boolean changed=false;
        for(Job j:jobs)if("downloading".equals(j.state)){
            j.state="failed";j.message="다운로드가 중단됐어요. 다시 시도해 주세요.";changed=true;
        }
        return changed;
    }
}
