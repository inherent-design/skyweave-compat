package design.inherent.skyweaveprison.state;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Unknown/corrupt schemas retain their original NBT and refuse all mutations. */
public final class PrisonData extends SavedData {
    private static final Factory<PrisonData> FACTORY = new Factory<>(PrisonData::new,PrisonData::load);
    private NodeLedger ledger = new NodeLedger(UUID.randomUUID());
    private CompoundTag refused;
    private String problem;
    private String generationProfile;
    public static PrisonData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY,"skyweave_prison_nodes");
    }
    public NodeLedger ledger() {
        if(refused!=null)throw new IllegalStateException("Prison saved data is unsupported: "+problem+". Restore a compatible content version; the original data has been retained.");
        return ledger;
    }
    public void changed() { ledger(); setDirty(); }
    public void verifyProfile(String profile) {
        ledger();
        if(profile==null||!profile.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid prison generation identity");
        if(generationProfile==null) {
            if(!ledger.nodes().isEmpty())throw new IllegalStateException("Prison node data has no recorded generation profile; restore its original content version");
            generationProfile=profile;setDirty();
        } else if(!generationProfile.equals(profile))throw new IllegalStateException("Prison generation profile changed. Restore the saved profile; occupied regions cannot be regenerated automatically.");
    }
    public static PrisonData load(CompoundTag tag,HolderLookup.Provider registries) {
        var data=new PrisonData();
        try {
            if(tag.getInt("schema")!=1)throw new IllegalArgumentException("schema "+tag.getInt("schema"));
            var ledger=new NodeLedger(tag.getUUID("world"));
            if(!tag.contains("nodes",Tag.TAG_LIST)||!tag.contains("players",Tag.TAG_LIST))throw new IllegalArgumentException("missing node/player lists");
            var nodes=list(tag,"nodes",Tag.TAG_COMPOUND);
            if(nodes.size()>128)throw new IllegalArgumentException("too many nodes");
            for(var value:nodes) {
                var n=(CompoundTag)value;var id=n.getString("id");
                ledger.place(id,position(n.getCompound("position")));
                if(n.contains("destination")&&!n.contains("destination",Tag.TAG_COMPOUND))throw new IllegalArgumentException("invalid destination record");
                if(n.contains("destination",Tag.TAG_COMPOUND)) {
                    var d=n.getCompound("destination");
                    if(!d.contains("island",Tag.TAG_STRING)||!d.contains("satellite",Tag.TAG_BYTE)||(d.getByte("satellite")!=0&&d.getByte("satellite")!=1))throw new IllegalArgumentException("invalid destination kind");
                    ledger.bind(id,new NodeLedger.Destination(d.getString("world"),d.getString("dimension"),d.getString("provider"),d.getString("profile"),d.getString("cluster"),d.getString("island"),d.getBoolean("satellite"),position(d.getCompound("landing"))),false);
                }
            }
            var people=list(tag,"players",Tag.TAG_COMPOUND);
            if(people.size()>65536)throw new IllegalArgumentException("too many player records");
            var seen=new HashSet<UUID>();
            for(var value:people) {
                var p=(CompoundTag)value;var player=p.getUUID("id");if(!seen.add(player))throw new IllegalArgumentException("duplicate player");
                var states=new HashMap<String,NodeLedger.Personal>();
                for(var entry:list(p,"nodes",Tag.TAG_COMPOUND)) {
                    var n=(CompoundTag)entry;
                    for(var key:List.of("discovered","stabilized","awakened"))if(!n.contains(key,Tag.TAG_BYTE)||(n.getByte(key)!=0&&n.getByte(key)!=1))throw new IllegalArgumentException("invalid personal flag: "+key);
                    var old=states.put(n.getString("id"),new NodeLedger.Personal(n.getBoolean("discovered"),n.getBoolean("stabilized"),n.getBoolean("awakened")));
                    if(old!=null)throw new IllegalArgumentException("duplicate personal node");
                }
                var visits=new HashSet<String>();for(var visit:list(p,"visits",Tag.TAG_STRING))visits.add(visit.getAsString());
                ledger.restorePersonal(player,states,visits);
            }
            data.ledger=ledger;
            if(tag.contains("generation_profile")) {
                data.generationProfile=tag.getString("generation_profile");
                if(!data.generationProfile.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("invalid generation profile identity");
            }
        } catch(RuntimeException error) { data.refused=tag.copy();data.problem=error.getMessage(); }
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {
        if(refused!=null)return refused.copy();
        tag.putInt("schema",1);tag.putUUID("world",ledger.world());
        if(generationProfile!=null)tag.putString("generation_profile",generationProfile);
        var nodes=new ListTag();
        for(var node:ledger.nodes().values()) {
            var n=new CompoundTag();n.putString("id",node.id());n.put("position",position(node.position()));
            if(node.destination()!=null) {
                var d=node.destination();var dest=new CompoundTag();
                dest.putString("world",d.world());dest.putString("dimension",d.dimension());dest.putString("provider",d.provider());dest.putString("profile",d.profile());dest.putString("cluster",d.cluster());dest.putString("island",d.island());dest.putBoolean("satellite",d.satellite());dest.put("landing",position(d.landing()));n.put("destination",dest);
            }
            nodes.add(n);
        }
        tag.put("nodes",nodes);var personal=ledger.personal();var history=ledger.visits();
        var players=new ListTag();var ids=new HashSet<>(personal.keySet());ids.addAll(history.keySet());
        for(var id:ids) {
            var p=new CompoundTag();p.putUUID("id",id);var states=new ListTag();
            personal.getOrDefault(id,Map.of()).forEach((key,value)->{
                var n=new CompoundTag();n.putString("id",key);n.putBoolean("discovered",value.discovered());n.putBoolean("stabilized",value.stabilized());n.putBoolean("awakened",value.awakened());states.add(n);
            });
            p.put("nodes",states);var visits=new ListTag();history.getOrDefault(id,Set.of()).forEach(v->visits.add(StringTag.valueOf(v)));p.put("visits",visits);players.add(p);
        }
        tag.put("players",players);return tag;
    }
    private static NodeLedger.Position position(CompoundTag t) {
        for(var axis:List.of("x","y","z"))if(!t.contains(axis,Tag.TAG_INT))throw new IllegalArgumentException("Missing position "+axis);
        return new NodeLedger.Position(t.getInt("x"),t.getInt("y"),t.getInt("z"));
    }
    private static ListTag list(CompoundTag tag,String key,int element) {
        if(!(tag.get(key) instanceof ListTag values)||(!values.isEmpty()&&values.getElementType()!=element))
            throw new IllegalArgumentException("Invalid "+key+" list");
        return values;
    }
    private static CompoundTag position(NodeLedger.Position p) {
        var t=new CompoundTag();t.putInt("x",p.x());t.putInt("y",p.y());t.putInt("z",p.z());return t;
    }
}
