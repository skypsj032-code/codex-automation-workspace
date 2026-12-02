package com.church.recordmod;

public final class RecordingLimitPolicyTest {
    public static void main(String[] args){
        if(RecordingLimitPolicy.resolveMinutes(false,false,0,false,0,120)!=120)
            throw new AssertionError("video should use global widget minutes");
        if(RecordingLimitPolicy.resolveMinutes(false,false,0,true,90,120)!=90)
            throw new AssertionError("audio prefers audio duration");
        if(RecordingLimitPolicy.resolveMinutes(false,true,30,true,90,120)!=30)
            throw new AssertionError("widget intent wins");
        long start=1_000L;
        long limit=RecordingLimitPolicy.deadlineElapsed(start,1);
        if(limit!=start+60_000L)throw new AssertionError("1 minute deadline");
        if(!RecordingLimitPolicy.reached(limit,limit,0,0))
            throw new AssertionError("elapsed deadline should stop");
        if(RecordingLimitPolicy.reached(limit,limit-1,0,0))
            throw new AssertionError("before elapsed deadline");
        long wallDeadline=5_000_000L;
        if(!RecordingLimitPolicy.reached(0,0,wallDeadline,wallDeadline))
            throw new AssertionError("wall deadline should stop");
        System.out.println("RECORDING_LIMIT_POLICY_PASS");
    }
}