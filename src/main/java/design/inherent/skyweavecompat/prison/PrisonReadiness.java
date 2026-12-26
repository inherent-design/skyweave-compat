package design.inherent.skyweavecompat.prison;

import design.inherent.skyweavecompat.*;
import java.util.*;
import java.nio.file.Files;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.ClassNode;

/** Check only the three selected prison boundaries, without defining foreign classes. */
public final class PrisonReadiness {
    private PrisonReadiness() {}

    public static boolean content(FeatureSelection selection) {
        return "0.2.2-prison-dev.26".equals(selection.installed().get("skyweave_prison"))
                && selection.installed().containsKey("skyweave_resource_patches");
    }

    /** The older general symbol guard remains independent of this content bridge. */
    public static boolean marks(FeatureSelection selection) {
        return selection.enabled(Feature.CHALK_SYMBOL_COMMIT)
                && "2.0.6".equals(selection.installed().get("chalk"))
                && content(selection)
                && selection.installed().containsKey("skyweave_resource_patches");
    }
    public record Target(String owner,String name,String descriptor,boolean isStatic,boolean field) {
        public Target(String owner,String name,String descriptor,boolean isStatic) { this(owner,name,descriptor,isStatic,false); }
    }
    private static final Map<Feature,List<Target>> TARGETS=Map.of(
            Feature.PRISON_CARRYON_TRAVELLERS,List.of(
                    new Target("tschipp/carryon/common/carry/PickupHandler","canCarryGeneral","(Lnet/minecraft/server/level/ServerPlayer;)Z",true),
                    new Target("tschipp/carryon/common/carry/CarryOnDataManager","getCarryData","(Lnet/minecraft/world/entity/player/Player;)Ltschipp/carryon/common/carry/CarryOnData;",true),
                    new Target("tschipp/carryon/common/carry/CarryOnData","isCarrying","()Z",false)),
            Feature.PRISON_CREATE_PROTECTION,List.of(new Target("com/simibubi/create/api/contraption/BlockMovementChecks","isMovementAllowed",
                    "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z",true)),
            Feature.PRISON_SABLE_PROTECTION,List.of(new Target("dev/ryanhcode/sable/api/SubLevelAssemblyHelper","gatherConnectedBlocks",
                    "(Lnet/minecraft/core/BlockPos;Lnet/minecraft/server/level/ServerLevel;ILdev/ryanhcode/sable/api/SubLevelAssemblyHelper$FrontierPredicate;)Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper$GatherResult;",true),
                    new Target("dev/ryanhcode/sable/api/SubLevelAssemblyHelper$GatherResult","<init>","(Ljava/util/Set;ILdev/ryanhcode/sable/companion/math/BoundingBox3i;Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper$GatherResult$State;)V",false),
                    new Target("dev/ryanhcode/sable/companion/math/BoundingBox3i","<init>","(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V",false),
                    new Target("dev/ryanhcode/sable/api/SubLevelAssemblyHelper$GatherResult$State","NO_BLOCKS","Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper$GatherResult$State;",true,true)));
    @FunctionalInterface public interface Bytes { byte[] read(String provider,String owner) throws java.io.IOException; }
    public static FeatureSelection prepare(FeatureSelection selection) {
        return prepare(selection,(provider,owner)->{
            var info=net.neoforged.fml.loading.LoadingModList.get().getModFileById(provider);
            if(info==null)throw new java.io.IOException("Provider file is unavailable");
            var path=info.getFile().findResource(owner+".class");
            if(!Files.isRegularFile(path)||Files.size(path)>262144)throw new java.io.IOException("Target bytecode is unavailable or exceeds the guard limit");
            return Files.readAllBytes(path);
        });
    }
    public static FeatureSelection prepare(FeatureSelection selection,Bytes source) {
        var active=EnumSet.noneOf(Feature.class);active.addAll(selection.active());
        var inactive=new EnumMap<Feature,String>(Feature.class);inactive.putAll(selection.inactive());
        var reasons=new EnumMap<Feature,FeatureSelection.Reason>(Feature.class);reasons.putAll(selection.reasons());
        for(var entry:TARGETS.entrySet()) {
            var feature=entry.getKey();if(!active.contains(feature))continue;
            String provider=feature==Feature.PRISON_CARRYON_TRAVELLERS?"carryon":feature==Feature.PRISON_CREATE_PROTECTION?"create":"sable";
            try {
                for(var target:entry.getValue())if(!matches(source.read(target.owner.startsWith("dev/ryanhcode/sable/companion/")?"sablecompanion":provider,target.owner),target))
                    throw new java.io.IOException("Required method is unavailable: "+target.owner+"."+target.name+target.descriptor);
            }catch(java.io.IOException|RuntimeException unavailable) {
                active.remove(feature);
                var reason="Prison protection unavailable before target loading: "+unavailable.getMessage()+"; restore a supported provider before opening prison content";
                inactive.put(feature,reason);reasons.put(feature,new FeatureSelection.Reason(FeatureSelection.InactiveKind.INCOMPATIBLE,List.of(reason)));
            }
        }
        return new FeatureSelection(Set.copyOf(active),Map.copyOf(inactive),Map.copyOf(reasons),selection.installed());
    }
    public static boolean matches(byte[] bytes,Target target) {
        if(bytes==null||bytes.length>262144)return false;
        var node=new ClassNode();new ClassReader(bytes).accept(node,ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
        if(!node.name.equals(target.owner))return false;
        if(target.field)return node.fields.stream().anyMatch(f->f.name.equals(target.name)&&f.desc.equals(target.descriptor)
                &&(f.access&Opcodes.ACC_PUBLIC)!=0&&((f.access&Opcodes.ACC_STATIC)!=0)==target.isStatic);
        return node.methods.stream().anyMatch(m->m.name.equals(target.name)&&m.desc.equals(target.descriptor)
                &&(m.access&Opcodes.ACC_PUBLIC)!=0&&((m.access&Opcodes.ACC_STATIC)!=0)==target.isStatic);
    }
}
