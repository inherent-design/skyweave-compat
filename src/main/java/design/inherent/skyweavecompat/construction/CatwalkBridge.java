package design.inherent.skyweavecompat.construction;

import design.inherent.skyweavecompat.SkyweaveCompat;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/** This entry and the recorded-world guard never resolve absent Deco/DnD/Create implementation classes. */
public final class CatwalkBridge {
    private CatwalkBridge() {}
    public static void register(IEventBus bus, boolean active) {
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> {
            try { CatwalkSaveIdentity.prepare(event.getServer().getWorldPath(LevelResource.ROOT), active); }
            catch (java.io.IOException failure) { throw new IllegalStateException("Catwalk bridge save admission refused: " + failure.getMessage(), failure); }
        });
        if (!active) return;
        design.inherent.skyweavecompat.construction.deco.DecoCatwalks.register(bus);
        bus.addListener((AddPackFindersEvent event) -> event.addPackFinders(
                ResourceLocation.fromNamespaceAndPath(SkyweaveCompat.ID, "packs/deco_catwalks"), event.getPackType(),
                Component.literal("DnD materials for Deco catwalks"), PackSource.BUILT_IN, true, Pack.Position.TOP));
    }
}
