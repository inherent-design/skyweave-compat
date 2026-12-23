/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
/** Bounded timings of the unchanged native landing checks. No decision replacement. */
public final class PrisonLandingCosts {
    private static final JsonArray ROWS=new JsonArray();
    public static synchronized void record(String operation,long began,int x,int z) {
        if(ROWS.size()>=1024) return;
        var row=new JsonObject();
        long ended=System.nanoTime();
        row.addProperty("operation",operation);row.addProperty("nanos",ended-began);
        row.addProperty("startedNanos",began);row.addProperty("finishedNanos",ended);
        row.addProperty("thread",Thread.currentThread().getName());row.addProperty("x",x);row.addProperty("z",z);
        ROWS.add(row);
    }
    public static synchronized JsonArray snapshot() { return ROWS.deepCopy(); }
    private static final java.util.concurrent.ScheduledExecutorService SAMPLER=
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(
                    Thread.ofPlatform().daemon().name("prison-space-sample").factory());
    public static AutoCloseableScope scope(net.minecraft.server.level.ServerLevel level,net.minecraft.core.BlockPos at) {
        if(!level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return ()->{};
        var target=Thread.currentThread();
        long began=System.nanoTime();
        var count=new java.util.concurrent.atomic.AtomicInteger();
        var future=SAMPLER.scheduleAtFixedRate(()->{
            if(count.incrementAndGet()>32)return;
            var stack=target.getStackTrace();
            synchronized(PrisonLandingCosts.class) {
                if(ROWS.size()>=1024)return;
                var row=new JsonObject();row.addProperty("operation","spaceStack");
                row.addProperty("nanos",System.nanoTime()-began);
                row.addProperty("x",at.getX());row.addProperty("z",at.getZ());
                var frames=new JsonArray();
                for(int i=0;i<Math.min(40,stack.length);i++)frames.add(stack[i].toString());
                row.add("stack",frames);ROWS.add(row);
            }
        },50,50,java.util.concurrent.TimeUnit.MILLISECONDS);
        return ()->future.cancel(false);
    }
    public interface AutoCloseableScope extends AutoCloseable { @Override void close(); }
    public static synchronized void neighbors(net.minecraft.server.level.ServerLevel level,net.minecraft.core.BlockPos at) {
        if(!level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD) || ROWS.size()>=1024)return;
        var cache=level.getChunkSource();var chunks=new JsonArray();
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
            int x=(at.getX()>>4)+dx,z=(at.getZ()>>4)+dz;
            var row=new JsonObject();row.addProperty("x",x);row.addProperty("z",z);
            row.addProperty("visible",cache.getChunkNow(x,z)!=null);
            var holder=((design.inherent.skyweavecompat.probe.mixin.spatial.JourneyChunkView)cache)
                    .skyweave$journeyHolder(net.minecraft.world.level.ChunkPos.asLong(x,z));
            row.addProperty("status",holder==null?"absent":String.valueOf(holder.getLatestStatus()));
            chunks.add(row);
        }
        var row=new JsonObject();row.addProperty("operation","before-noCollision");row.addProperty("nanos",0);
        row.addProperty("x",at.getX());row.addProperty("z",at.getZ());row.add("neighbors",chunks);ROWS.add(row);
    }

}
