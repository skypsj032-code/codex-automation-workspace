package com.church.recordmod;

public final class OfflineQueueTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static OfflineQueue.Job job(String id){
        return new OfflineQueue.Job(id,"https://example.test/"+id,"예배 "+id,"2026-01-01","");
    }
    public static void main(String[] args){
        OfflineQueue queue=new OfflineQueue();
        check(queue.add(job("a")),"first job added");
        check(!queue.add(job("a")),"duplicate is not queued twice");
        check(queue.add(job("b")),"second job waits");
        check(queue.claim().id.equals("a"),"first job starts first");
        check(queue.claim()==null,"only one job may run at a time");
        queue.failed("a","연결 끊김");
        check(queue.claim().id.equals("b"),"failure does not block the queue");
        queue.completed("b");
        check(queue.retry("a"),"failed download can be retried");
        check(queue.claim().id.equals("a"),"retry returns to the queue");
        check(queue.recoverInterrupted(),"interrupted running download becomes retryable");
        check("failed".equals(queue.find("a").state),"interrupted job is not shown as complete");
        check(queue.remove("a")&&queue.list().isEmpty(),"failed job can be removed");
        System.out.println("OFFLINE_QUEUE_PASS");
    }
}
