package com.church.recordmod;

public final class RecordingLimitPolicyTest {
    public static void main(String[] args){
        if(RecordingLimitPolicy.resolveMinutes(false,false,0,false,0,120)!=120)
            throw new AssertionError("video should use global widget minutes");
        if(RecordingLimitPolicy.resolveMinutes(false,false,0,true,90,120)!=90)
            throw new AssertionError("audio prefers audio duration");
        if(RecordingLimitPolicy.resolveMinutes(false,true,30,true,90,120)!=30)
            throw new AssertionError("widget intent wins");
        if(RecordingLimitPolicy.resolveMinutes(true,false,0,true,88,0)!=0)
            throw new AssertionError("a scheduled recording uses its calendar deadline");
        if(RecordingLimitPolicy.deadlineElapsed(1_000L,0)!=0||
            new FakeClock().remaining(0,0)!=Long.MAX_VALUE)
            throw new AssertionError("0 minutes means manual stop");
        checkDeadline(1,60_000L);
        checkDeadline(88,5_280_000L);
        checkDeadline(120,7_200_000L);
        checkDeadline(210,12_600_000L);
        checkDeadline(1_440,86_400_000L);
        checkDeadline(Integer.MAX_VALUE,128_849_018_820_000L);
        FakeClock clock=new FakeClock();
        long scheduledEnd=clock.wall+60_000L;
        clock.wall=scheduledEnd-1;
        if(clock.remaining(0,scheduledEnd)!=1)
            throw new AssertionError("scheduled recording should still be active");
        clock.wall=scheduledEnd;
        if(clock.remaining(0,scheduledEnd)!=0)
            throw new AssertionError("scheduled recording uses the wall clock");
        System.out.println("RECORDING_LIMIT_POLICY_PASS");
        System.out.println("RECORDING_LIMIT_DEADLINES_PASS minutes=0,1,88,120,210,1440,intMax");
    }

    private static void checkDeadline(int minutes,long duration){
        FakeClock clock=new FakeClock();
        long deadline=RecordingLimitPolicy.deadlineElapsed(clock.elapsed,minutes);
        if(deadline!=clock.elapsed+duration)
            throw new AssertionError("deadline at "+minutes+" minutes");
        long oldWallDeadline=clock.wall+duration;
        clock.elapsed=deadline-1;
        clock.wall=oldWallDeadline+3_600_000L;
        if(clock.remaining(deadline,oldWallDeadline)!=1)
            throw new AssertionError("a wall-clock jump must not stop early at "+minutes+" minutes");
        clock.elapsed++;
        clock.wall=oldWallDeadline-3_600_000L;
        if(clock.remaining(deadline,oldWallDeadline)!=0)
            throw new AssertionError("elapsed deadline must stop despite a wall-clock rollback");
    }

    private static final class FakeClock {
        long elapsed=1_000L;
        long wall=1_800_000_000_000L;

        long remaining(long elapsedDeadline,long wallDeadline){
            return RecordingLimitPolicy.remainingMillis(elapsedDeadline,elapsed,wallDeadline,wall);
        }
    }
}
