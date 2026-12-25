package design.inherent.reflection.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BounceScheduleTest {
    @Test void progressivelyBuildsTheEntireChainAndClearsIt() {
        var schedule=new BounceSchedule();
        for(int count=1; count<=16; count++) {
            schedule.invalidate();
            assertEquals(0,schedule.completed(0));
            for(int grant=0; grant<=count; grant++) {
                int secondary=schedule.next(count);
                if(secondary>0) {
                    assertTrue(secondary<count);
                    schedule.record(secondary,secondary+1<count && schedule.completed(secondary+1)>0);
                }
                schedule.record(0,count>1 && schedule.completed(1)>0);
                assertTrue(schedule.completed(0)<=count);
                if(grant==0)assertEquals(Math.min(2,count),schedule.completed(0));
            }
            assertEquals(count,schedule.completed(0));
            if(count>1) {
                int previous=0;
                var seen=new java.util.HashSet<Integer>();
                for(int i=0;i<2*count;i++) {
                    int level=schedule.next(count);
                    if(previous>1) assertEquals(1,level);
                    seen.add(level);
                    previous=level;
                }
                assertEquals(count-1,seen.size());
            }
        }
    }

    @Test void resolutionHalvesUntilItReachesTheMinimum() {
        for(int quality=0;quality<3;quality++) {
            int width=192+96*quality;
            for(int i=0;i<16;i++) {
                assertEquals(width,BounceSchedule.width(quality,i));
                width=Math.max(24,width/2);
            }
        }
    }
}
