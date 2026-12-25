/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import design.inherent.skyweaveprison.world.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Isolated, disposable writer only. Sample after Lootr's normal tick queue runs. */
final class PrisonSupplyProbe {
    private final ServerLevel level;
    private final JsonObject observed=new JsonObject();
    private final Map<String,BlockPos> targets=new TreeMap<>();
    private final Set<Long> tickets=new HashSet<>();
    private int ticks;
    private final boolean personal;
    private final Set<Integer> tiers=new HashSet<>();

    PrisonSupplyProbe(ServerLevel level,SpatialPrisonGenerator generator,JsonObject report) {
        this.level=level;
        personal=generator.profile.construction().orElseThrow().version()>=17;
        report.add("supplies",observed);
        outer: for(int z:new int[]{2,3,1,0,-1,-2}) for(int x:new int[]{0,1,-1,2,-2}) {
            for(var e:generator.structure(x,z).fittings().entrySet()) {
                var f=e.getValue();
                if(!f.fixture().cache()) continue;
                if(!f.table().startsWith(personal?"provisions/":"reserves/")) throw new IllegalStateException(f.table());
                int tier=Integer.parseInt(f.table().substring(f.table().length()-1));
                var p=e.getKey();
                String form=f.shulker()?"lootr_shulker":f.pot()?"decorated_pot":f.chest()?"lootr_chest":"lootr_barrel";
                if(personal && !switch(tier) {
                    case 0 -> f.chest()||f.pot();
                    case 1 -> !f.shulker();
                    case 2 -> !f.pot()&&!f.shulker();
                    case 3 -> f.shulker();
                    default -> false;
                }) throw new IllegalStateException("Wrong planned form "+f);
                tiers.add(tier);
                targets.putIfAbsent(personal?tier+"/"+form:Integer.toString(tier),new BlockPos(x*256+p.x(),p.y()+generator.profile.verticalOffset(),z*256+p.z()));
            }
            if(tiers.size()==4 && (!personal || targets.size()==8)) break outer;
        }
        if(tiers.size()!=4)throw new IllegalStateException("Missing tier "+targets);
        for(var pos:targets.values()) {
            int x=pos.getX()>>4,z=pos.getZ()>>4;
            if(level.setChunkForced(x,z,true))tickets.add(net.minecraft.world.level.ChunkPos.asLong(x,z));
            level.getChunk(x,z);
        }
    }

    boolean complete() {
        if(++ticks<60)return false;
        try {
            boolean all=true;
            for(var entry:targets.entrySet()) {
                var pos=entry.getValue();
                var state=level.getBlockState(pos);
                observed.addProperty("tier"+entry.getKey(),pos.toShortString()+" "+BuiltInRegistries.BLOCK.getKey(state.getBlock()));
                all &= GeneratedActions.owns(level,pos,state);
                if(personal) all &= !GeneratedActions.awaitingConversion(
                        (SpatialPrisonGenerator)level.getChunkSource().getGenerator(),state);
                if(personal) {
                    all &= BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("lootr:"+entry.getKey().split("/")[1]);
                    if(GeneratedActions.convertedShulker(state)||GeneratedActions.convertedChest(state))
                        all &= level.getBlockState(pos.above()).isAir();
                } else all &= switch(Integer.parseInt(entry.getKey())) {
                    case 0,1 -> state.is(Blocks.BARREL)||state.is(Blocks.CHEST);
                    case 2 -> GeneratedActions.convertedPot(state);
                    case 3 -> GeneratedActions.convertedBarrel(state)||GeneratedActions.convertedChest(state);
                    default -> false;
                };
            }
            if(!all)throw new IllegalStateException("Wrong supply form or missing claim "+observed);
            return true;
        } finally {
            for(long key:tickets)level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(key),net.minecraft.world.level.ChunkPos.getZ(key),false);
        }
    }
}
