/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.world.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.chunk.LevelChunk;

/** Isolated C10 world only. Reuse the spatial probe's complete body and cold-save comparisons. */
final class PrisonRoomSample {
    private int chests,barrels,pots,shulkers;
    private final Map<String,String> caches=new TreeMap<>();
    private final Set<BlockPos> ovens=new LinkedHashSet<>();
    private final Map<String,Integer> entities=new TreeMap<>(),tickers=new TreeMap<>();

    void select(SpatialPrisonGenerator generator,Set<ChunkPos> positions) {
        for (int z=2;z<=3;z++) for (var entry:generator.structure(0,z).fittings().entrySet()) {
            var point=entry.getKey();
            var pos=new BlockPos(point.x(),point.y()+32,256*z+point.z());
            if (Math.abs(pos.getX()-213)>100 || Math.abs(pos.getZ()-726)>110) continue;
            var home=new ChunkPos(pos);
            positions.add(home);
            // Lighting the forge can update neighbors across a chunk boundary. Persist and
            // compare their full bodies too, before exercising either furnace on reopen.
            if (entry.getValue().fixture()==PrisonSpatialPlan.Fixture.FURNACE)
                for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++)
                    positions.add(new ChunkPos(home.x+dx,home.z+dz));
        }
        if (positions.isEmpty() || positions.size()>80) throw new IllegalStateException("Unrepresentative fitting window");
    }

    void count(ServerLevel level,BlockPos pos,PrisonSpatialPlan.Fitting fitting,BlockEntity entity) {
        var role=fitting.fixture().name();
        if(fitting.fixture().cache()) {
            if(fitting.shulker()) shulkers++; else if(fitting.pot()) pots++; else if(fitting.chest()) chests++; else barrels++;
            var block=entity.getBlockState();
            var id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.getBlock());
            caches.put(pos.toShortString(),fitting.table()+" "+id);
            int version=((SpatialPrisonGenerator)level.getChunkSource().getGenerator()).profile.construction().orElseThrow().version();
            if(version>=16
                    && !fitting.table().startsWith(version>=17?"provisions/":"reserves/")) throw new IllegalStateException("Legacy table "+caches);
        }
        entities.merge(role,1,Integer::sum);
        if (entity.getBlockState().getTicker(level,entity.getType())!=null) tickers.merge(role,1,Integer::sum);
        if (entity instanceof FurnaceBlockEntity) ovens.add(pos);
    }

    void verify(ServerLevel level,JsonObject report,boolean read) {
        var gson=new com.google.gson.Gson();
        report.add("roomEntities",gson.toJsonTree(entities));
        report.add("roomTickerProviders",gson.toJsonTree(tickers));
        if (ovens.isEmpty() || ovens.size()>16) throw new IllegalStateException("Missing or excessive cooking positions");
        int version=((SpatialPrisonGenerator)level.getChunkSource().getGenerator()).profile.construction().orElseThrow().version();
        if (version>=11) {
            int bundles=0;
            var special=new TreeSet<String>();
            report.add("caches",gson.toJsonTree(caches));
            report.addProperty("pots",pots);
            report.addProperty("shulkers",shulkers);
            report.addProperty("chests",chests);
            report.addProperty("barrels",barrels);
            int loaded=0;
            for (var pool:List.of("scrap","personal","tools","records","food","supplies","cloth","medical")) {
                for(int tier=pool.equals("scrap")?0:1;tier<=(pool.equals("scrap")?0:3);tier++) {
                    var id=net.minecraft.resources.ResourceLocation.parse("skyweave_prison:"+(version>=17?"provisions/":version>=16?"reserves/":"stores/")+pool+"_"+tier);
                    var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,id);
                    var table=level.getServer().reloadableRegistries().getLootTable(key);
                    if(table==net.minecraft.world.level.storage.loot.LootTable.EMPTY)
                        throw new IllegalStateException("Missing "+id);
                    var params=new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                            .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                                    net.minecraft.world.phys.Vec3.atCenterOf(ovens.iterator().next()))
                            .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
                    for(int i=1;i<=(version>=12?512:16);i++) {
                        long seed=i<=16?i:i*0x9e3779b97f4a7c15L;
                        var items=table.getRandomItems(params,seed);
                        for(var stack:items) {
                            var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
                            if(item.getNamespace().equals("kaleidoscope_cookery") || item.getNamespace().equals("chalk")) {
                                if(item.getNamespace().equals("kaleidoscope_cookery") && tier<2)
                                    throw new IllegalStateException("Cookery in low tier");
                                special.add(item.toString());
                            }
                        }
                        if(items.size()>1) bundles++;
                        if(version>=16 ? items.size()<(tier==3?3:1) || items.size()>(tier==3?4:tier==1?2:1)
                                : items.size()>(version>=12?3:1) || tier>0 && items.isEmpty())
                            throw new IllegalStateException("Unexpected store count at "+id);
                    }
                    loaded++;
                }
            }
            if(version>=12 && bundles==0) throw new IllegalStateException("No contextual bundle");
            report.add("special",gson.toJsonTree(special));
            if(version>=12 && !special.containsAll(List.of("chalk:chalk","kaleidoscope_cookery:oil",
                    "kaleidoscope_cookery:flour","kaleidoscope_cookery:tomato")))
                throw new IllegalStateException("Missing rare selections "+special);
            report.addProperty("bundles",bundles);
            report.addProperty("storePools",loaded);
        }
        if (!read) return;
        var furnaces=new ArrayList<FurnaceBlockEntity>();
        for (var pos:ovens) {
            var chunk=Objects.requireNonNull(level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4));
            var oven=(FurnaceBlockEntity)Objects.requireNonNull(chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK));
            if (!oven.isEmpty()) throw new IllegalStateException("Expected empty fixture oven");
            furnaces.add(oven);
        }
        report.addProperty("idle220DirectNanos",exercise(level,furnaces));
        for (var oven:furnaces) {
            oven.setItem(0,Items.POTATO.getDefaultInstance());
            oven.setItem(1,Items.COAL.getDefaultInstance());
        }
        report.addProperty("active220DirectNanos",exercise(level,furnaces));
        for (var oven:furnaces) if (!oven.getItem(0).isEmpty() || !oven.getItem(1).isEmpty()
                || !oven.getItem(2).is(Items.BAKED_POTATO) || oven.getItem(2).getCount()!=1)
            throw new IllegalStateException("Unexpected native cooking outcome at "+oven.getBlockPos());
        report.addProperty("nativeCookingOutputs",furnaces.size());
    }

    // Direct native ticker calls after the readback. No claim about server tick rate or player input.
    private long exercise(ServerLevel level,List<FurnaceBlockEntity> furnaces) {
        long start=System.nanoTime();
        for (int i=0;i<220;i++) for (var oven:furnaces) {
            var state=oven.getBlockState();
            var ticker=Objects.requireNonNull(state.getTicker(level,BlockEntityType.FURNACE));
            ticker.tick(level,oven.getBlockPos(),state,oven);
        }
        return System.nanoTime()-start;
    }
}
