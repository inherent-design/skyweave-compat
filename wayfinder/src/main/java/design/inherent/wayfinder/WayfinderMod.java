package design.inherent.wayfinder;

import design.inherent.wayfinder.client.WayfinderClient;
import design.inherent.wayfinder.client.WayfinderPreferences;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

/** Compat supplies the pack command group and reloadable policy, even when disabled. */
@Mod("wayfinder")
public final class WayfinderMod {
    public WayfinderMod(IEventBus bus, ModContainer container, Dist side) {
        if (ModList.get().isLoaded("skyweave_compat")) return;
        Wayfinder.register(bus, server -> () -> TravelPolicy.DEFAULT,
                event -> event.getDispatcher().getRoot().getChild("wayfinder") == null,
                source -> {
                    source.sendSuccess(() -> Component.literal("/wayfinder warp · /wayfinder cancel"), false);
                    return 1;
                }, false, level -> null);
        if (side == Dist.CLIENT) {
            WayfinderClient.register(bus, ModList.get().getModContainerById("distanthorizons")
                    .map(mod -> mod.getModInfo().getVersion().toString())
                    .filter(version -> version.equals("3.5.0") || version.equals("3.4.1")).isPresent());
            container.registerConfig(ModConfig.Type.CLIENT, WayfinderPreferences.SPEC);
        }
    }
}
