package design.inherent.skyweavecompat.prison;

import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.objects.data.*;
import design.inherent.skyweaveprison.world.PrisonSpatialPlan;
import design.inherent.skyweaveprison.world.PrisonSpatialPlan.*;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrisonDistanceTest {
    private static IDhApiBlockStateWrapper block() {
        return (IDhApiBlockStateWrapper)Proxy.newProxyInstance(PrisonDistanceTest.class.getClassLoader(),
                new Class<?>[]{IDhApiBlockStateWrapper.class},(p,m,a)->{throw new AssertionError(m);});
    }
    private final IDhApiBlockStateWrapper air=block(),floor=block(),wall=block();
    private final AtomicInteger sent=new AtomicInteger();
    private final PrisonSpatialPlan plan=new PrisonSpatialPlan(new Box(0,0,0,256,256,256),List.of(
            new Volume("shell",new Box(255,0,255,256,180,256),Material.WALL,2),
            new Volume("passage",new Box(255,1,255,256,179,256),Material.AIR,3)));
    private PrisonDistance owner(PrisonDistance.Plans plans) {
        return new PrisonDistance(plans,32,null,air,floor,Map.of(Material.WALL,new PrisonDistance.Surface(wall,0)));
    }
    private static final class Target implements IDhApiFullDataSource {
        int count;
        List<DhApiTerrainDataPoint> last;
        public int getWidthInDataColumns(){return 64;}
        public List<DhApiTerrainDataPoint> setApiDataPointColumn(int x,int z,EDhApiWorldGenerationStep step,List<DhApiTerrainDataPoint> points) {
            assertEquals(EDhApiWorldGenerationStep.FEATURES,step);
            assertEquals(count++,x*64+z);
            if(x==63 && z==63) last=List.copyOf(points);
            return points;
        }
        public List<DhApiTerrainDataPoint> getApiDataPointColumn(int x,int z){throw new AssertionError();}
    }
    private CompletableFuture<Void> request(PrisonDistance owner,ExecutorService pool,Target t) {
        return owner.generateLod(-4,-4,-1,-1,(byte)0,t,null,pool,data->{assertSame(t,data);sent.incrementAndGet();});
    }
    @Test void negativeDistrictKeepsItsPassage() {
        var owner=owner((x,z)->{assertEquals(-1,x);assertEquals(-1,z);return plan;});
        var target=new Target();
        try(var pool=Executors.newSingleThreadExecutor()) { request(owner,pool,target).join(); }
        assertEquals(4096,target.count);
        assertEquals(1,sent.get());
        int[] edges={512,212,211,33,32,1,0};
        var expected=List.of(air,wall,air,wall,air,floor);
        assertEquals(expected.size(),target.last.size());
        for(int i=0;i<expected.size();i++){
            var p=target.last.get(i);
            assertSame(expected.get(i),p.blockStateWrapper);
            assertEquals(edges[i],p.topYBlockPos);assertEquals(edges[i+1],p.bottomYBlockPos);
        }
    }
    @Test void retiredQueueDoesNotPublishAndAReplacementCanProceed() throws Exception {
        var started=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var owner=owner((x,z)->{
            started.countDown();
            try { if(!release.await(3,TimeUnit.SECONDS)) throw new AssertionError(); }
            catch(InterruptedException e) {throw new AssertionError(e);}
            return plan;
        });
        try(var pool=Executors.newSingleThreadExecutor()) {
            var first=new Target();
            var stale=request(owner,pool,first);
            assertTrue(started.await(3,TimeUnit.SECONDS));
            owner.close();
            release.countDown();
            assertThrows(CompletionException.class,stale::join);
            assertEquals(0,first.count);
            request(owner,pool,new Target()).join();
            owner.unload();
            assertThrows(CompletionException.class,()->request(owner,pool,new Target()).join());
            assertEquals(1,sent.get());
        }
    }
    @Test void rejectsWrongSectionAndExecutorAndRecoversFromPlanFailure() {
        var calls=new AtomicInteger();
        var owner=owner((x,z)->{if(calls.incrementAndGet()==1) throw new IllegalStateException();return plan;});
        var pool=Executors.newSingleThreadExecutor();
        try(pool) {
            assertTrue(owner.generateLod(-3,-4,-1,-1,(byte)0,new Target(),null,pool,p->fail()).isCompletedExceptionally());
            assertThrows(CompletionException.class,()->request(owner,pool,new Target()).join());
            request(owner,pool,new Target()).join();
        }
        assertTrue(request(owner,pool,new Target()).isCompletedExceptionally());
        assertEquals(1,sent.get());assertEquals(2,calls.get());
    }
}
