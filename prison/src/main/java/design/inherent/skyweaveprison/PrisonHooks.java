package design.inherent.skyweaveprison;

import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

/** Optional integration owners may install read-only guards; absence never resolves their classes. */
public final class PrisonHooks {
    private PrisonHooks() {}

    /** Only an admitted provider may identify its mark or permit its drawing tool. */
    public interface Marks {
        boolean mark(net.minecraft.world.level.block.state.BlockState state);
        boolean draw(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event);
        boolean place(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event);
    }
    public static Marks marks;
    public static Function<ServerPlayer,String> carriedAttachment = player -> ModList.get().isLoaded("carryon")
            ? "skyweave_prison.travel.carry_guard_unavailable" : null;
    public static java.util.function.BiPredicate<net.minecraft.server.level.ServerLevel,net.minecraft.core.BlockPos> fixedTerrain = (level,pos)->!ModList.get().isLoaded("sable");
    public static Function<net.minecraft.server.level.ServerLevel,String> additionalProfile = level->"";
    public static Function<net.minecraft.server.level.ServerLevel,design.inherent.skyweaveprison.world.MainIslands> mainIslands = level -> null;
    public static Function<net.minecraft.server.level.ServerLevel,String> islandSettings = level -> "";
    public static final java.util.Set<String> protectedProviders=new java.util.HashSet<>();
    public static void requireProtection() {
        for(var provider:java.util.List.of("carryon","create","sable"))
            if(ModList.get().isLoaded(provider)&&!protectedProviders.contains(provider))throw new IllegalStateException("Prison content requires its enabled, supported "+provider+" protection. Restore the guard/version before opening this dimension.");
    }
}
