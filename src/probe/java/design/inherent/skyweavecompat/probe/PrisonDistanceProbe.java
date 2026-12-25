package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper_neoforge;
import com.seibel.distanthorizons.core.api.internal.SharedApi;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.file.fullDatafile.GeneratedFullDataSourceProvider;
import com.seibel.distanthorizons.core.generation.queues.WorldGenerationQueue;
import com.seibel.distanthorizons.core.generation.tasks.DataSourceRetrievalResult;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import com.seibel.distanthorizons.coreapi.DependencyInjection.WorldGeneratorInjector;
import design.inherent.skyweavecompat.prison.PrisonDistance;
import design.inherent.skyweaveprison.PrisonContent;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;

/** Submit to the already installed queue before requesting any Prison chunks. */
final class PrisonDistanceProbe {
    private int ticks,initial;
    private long start;
    private final ArrayList<CompletableFuture<DataSourceRetrievalResult>> sections=new ArrayList<>();
    private static final int[][] SITES={{3,11},{4,11},{-12,5},{-1,-1}};
    boolean ready(MinecraftServer server,JsonObject report,int noise) {
        if (++ticks>600) throw new AssertionError("DH Prison queue deadline");
        var level=server.getLevel(PrisonContent.DIMENSION);
        var wrapper=ServerLevelWrapper_neoforge.getWrapper(level);
        if (sections.isEmpty()) {
            var provider=(GeneratedFullDataSourceProvider)SharedApi.getAbstractDhWorld().getLevel(wrapper).getFullDataProvider();
            if (!(provider.worldGenQueueRef.get() instanceof WorldGenerationQueue queue)) return false;
            if (!(WorldGeneratorInjector.INSTANCE.get(wrapper) instanceof PrisonDistance)) throw new AssertionError("Missing Prison override");
            if (WorldGeneratorInjector.INSTANCE.get(ServerLevelWrapper_neoforge.getWrapper(server.overworld())) instanceof PrisonDistance)
                throw new AssertionError("Overworld override");
            initial=noise;
            start=System.nanoTime();
            for (var site:SITES) sections.add(queue.submitRetrievalTask(DhSectionPos.encode((byte)6,site[0],site[1]),(byte)0));
            queue.startAndSetTargetPos(new DhBlockPos2D(213,726));
            return false;
        }
        if (sections.stream().anyMatch(f->!f.isDone())) return false;
        report.addProperty("lodNanos",System.nanoTime()-start);
        report.addProperty("lodNoiseDelta",noise-initial);
        if (noise!=initial) throw new AssertionError("Prediction generated native chunks");
        int columns=0;
        for(int index=0;index<sections.size();index++) try(var source=sections.get(index).join().dataSource) {
            if(source==null || source.getPos()!=DhSectionPos.encode((byte)6,SITES[index][0],SITES[index][1]))
                throw new AssertionError("Wrong section");
            for (int x=0;x<64;x++) for(int z=0;z<64;z++) {
                var spans=source.getApiDataPointColumn(x,z);
                int top=512;
                boolean sky=false,open=false;
                for(var point:spans) {
                    if (point.topYBlockPos!=top || point.bottomYBlockPos>=top || point.skyLightLevel!=0)
                        throw new AssertionError("Noncontiguous Prison column "+spans);
                    top=point.bottomYBlockPos;
                    if(top==495 && point.blockStateWrapper.getSerialString().contains("night_ceiling")) sky=true;
                    if(top<=320 && point.topYBlockPos>320 && point.blockStateWrapper.isAir()) open=true;
                }
                if(top!=0 || index==0 && x==21 && z==35 && (!sky || !open)) throw new AssertionError("Lost opening or ceiling "+spans);
                columns++;
            }
            if(index==0) try(var edited=FullDataSourceV2.createEmpty(source.getPos())) {
                var at=source.getApiDataPointColumn(21,35);
                var floor=at.getLast();
                var replacement=new ArrayList<>(at);
                replacement.set(0,com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint.create(
                        (byte)0,0,0,at.getFirst().bottomYBlockPos,512,floor.blockStateWrapper,floor.biomeWrapper));
                edited.setApiDataPointColumn(21,35,EDhApiWorldGenerationStep.LIGHT,replacement);
                edited.updateFromDataSource(source);
                if(!edited.getApiDataPointColumn(21,35).getFirst().blockStateWrapper.getSerialString().contains("bedrock"))
                    throw new AssertionError("Native edit lost to late prediction");
                report.addProperty("lodNativePriority",true);
            }
        }
        report.addProperty("lodColumns",columns);
        return true;
    }
}
