package design.inherent.skyweavecompat;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/** Inactive integrations expose no data, including registry entries and tags. */
final class IntegrationPacks {
    private IntegrationPacks() {}

    static void register(AddPackFindersEvent event) {
        add(event, Feature.TERRAIN, "terrain", "Skyweave island preset");
        if (OptionalIntegrations.enabled(Feature.TERRAIN))
            add(event, Feature.ORE_PLACEMENT, "ores", "Skyweave relative feature placement");
        if (event.getPackType() == PackType.SERVER_DATA && OptionalIntegrations.enabled(Feature.ORE_PLACEMENT))
            islandOres(event);
        add(event, Feature.PRESSURE, "pressure", "Skyweave island pressure");
        add(event, Feature.LINEAR_BOOTSTRAP, "linear", "Linear Bearing block drops");
        add(event, Feature.FISHING_POPULATIONS, "fishing", "Skyweave fishing populations");
    }

    private static void islandOres(AddPackFindersEvent event) {
        var source = net.neoforged.fml.ModList.get().getModContainerById("skyweave_resource_patches")
                .map(mod -> mod.getModInfo().getOwningFile().getFile().findResource("packs", "island-ores")).orElse(null);
        if (source == null || !java.nio.file.Files.exists(source)) return;
        try {
            if (!design.inherent.skyweavecompat.parachutist.ResourcePackDigest.sha256(source)
                    .equals("db5728292547a9b923617eeded2431bca8d67c62aaa03ec3f776f120575675ac"))
                throw new IllegalStateException("Island ore data changed. Restore matching Resource Patches.");
        } catch (java.io.IOException invalid) {
            throw new IllegalStateException("Cannot verify island ore data", invalid);
        }
        event.addPackFinders(ResourceLocation.parse("skyweave_resource_patches:packs/island-ores"),
                PackType.SERVER_DATA, Component.literal("Skyweave island ore distribution"),
                PackSource.BUILT_IN, true, Pack.Position.BOTTOM);
    }

    private static void add(AddPackFindersEvent event, Feature feature, String path, String title) {
        if (!OptionalIntegrations.enabled(feature)) return;
        event.addPackFinders(ResourceLocation.fromNamespaceAndPath(SkyweaveCompat.ID, "packs/" + path),
                PackType.SERVER_DATA, Component.literal(title), PackSource.BUILT_IN, true, Pack.Position.BOTTOM);
    }
}
