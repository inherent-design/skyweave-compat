package design.inherent.skyweavecompat;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import design.inherent.skyweavecompat.placement.DeliveryChunks;
import net.neoforged.bus.api.IEventBus;

@Mod(SkyweaveCompat.ID)
public final class SkyweaveCompat {
    public static final String ID = "skyweave_compat";

    public SkyweaveCompat(ModContainer container, IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(SkyweaveCommands::register);
        AtlasExport.register();
        var selection = OptionalIntegrations.selection();
        design.inherent.skyweavecompat.construction.CatwalkBridge.register(modBus,
                selection.enabled(Feature.DND_DECO_CATWALKS));
        if (selection.enabled(Feature.EXPOSURE_SERVER_LIFECYCLE))
            design.inherent.skyweavecompat.exposure.ExposureLifecycle.register();
        if (selection.enabled(Feature.REFURBISHED_CONTENT_POLICY) || selection.enabled(Feature.DND_DECO_CATWALKS))
            design.inherent.skyweavecompat.inventory.RefurbishedContentPolicy.register(modBus);
        if (selection.enabled(Feature.RECHISELED_CONSTRUCTION_UNITS))
            design.inherent.skyweavecompat.construction.RechiseledConstructionUnits.install();
        design.inherent.skyweavecompat.parachutist.CanopyModule.register(modBus,
                selection.enabled(Feature.PARACHUTIST_BACKPACK));
        if (selection.enabled(Feature.PARACHUTIST_EQUIPMENT)) {
            design.inherent.skyweavecompat.parachutist.CanopySources.register(modBus);
            design.inherent.skyweavecompat.parachutist.WingsuitActions.register();
            if (selection.enabled(Feature.PARACHUTIST_RESPONSIVE_DEPLOYMENT))
                design.inherent.skyweavecompat.parachutist.ResponsiveDeployment.register();
            // Physical clients install a dual client/integrated-server dispatcher.
            // Do not overwrite it if mod constructors run in a different order.
            if (selection.enabled(Feature.SKYBOUND_SHARED_USE) && net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer())
                design.inherent.skyweavecompat.parachutist.WingsuitActions.hookAttempt = design.inherent.skyweavecompat.interaction.SkyboundUseServer::ownsAttempt;
        }
        if (selection.enabled(Feature.PARACHUTIST_RED_BULL) || selection.enabled(Feature.PARACHUTIST_EQUIPMENT))
            design.inherent.skyweavecompat.parachutist.ParachutistContent.register(modBus,
                    selection.enabled(Feature.PARACHUTIST_RED_BULL), selection.enabled(Feature.PARACHUTIST_EQUIPMENT));
        if (selection.enabled(Feature.SKYBOUND_SHARED_USE))
            design.inherent.skyweavecompat.interaction.SkyboundUseServer.register(modBus);
        if(selection.enabled(Feature.PATROL_CHANCE)||selection.enabled(Feature.VARIANT_SPAWNERS))
            design.inherent.skyweavecompat.encounters.EncounterConfiguration.load(
                    design.inherent.skyweavecompat.configuration.ConfigLocations.ownedDirectory(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get()));
        if (selection.enabled(Feature.ACCESSORIES_CURIOS_BINDINGS))
            design.inherent.skyweavecompat.accessories.CuriosEntityBindings.register();
        if(selection.enabled(Feature.VARIANT_SPAWNERS))
            NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event)->design.inherent.skyweavecompat.encounters.VariantsPolicy.verify());
        // Pack data can retain this processor when its optional runtime adaptation is disabled.
        design.inherent.skyweavecompat.terrain.structure.NaturalSoilProcessor.register(modBus);
        if (OptionalIntegrations.loaded("skyweave")) {
            design.inherent.skyweavecompat.climate.RegionalWeather.register(modBus, selection);
            design.inherent.skyweavecompat.terrain.IslandAccess.register(modBus);
            modBus.addListener((net.neoforged.fml.event.lifecycle.InterModEnqueueEvent event) ->
                    net.neoforged.fml.InterModComms.sendTo("skyweave", "skyweave_compat:ore_inputs_v1",
                            () -> (java.util.function.Supplier<java.util.Map<String,java.util.Map<String,Object>>>)
                                    design.inherent.skyweavecompat.terrain.ResourceProviders::capture));
            design.inherent.skyweavecompat.terrain.RegionalLocator.register();
            if (selection.enabled(Feature.STRUCTURE_LOCATION))
                design.inherent.skyweavecompat.terrain.structure.StructureLocator.register();
        }
        // Resolve the provider flags once the world has loaded its validated configs.
        modBus.addListener((net.neoforged.fml.event.lifecycle.InterModEnqueueEvent event) ->
                net.neoforged.fml.InterModComms.sendTo("skyweave", "skyweave_compat:structure_replacements_v2",
                        () -> (java.util.function.Supplier<java.util.Map<String,java.util.Map<String,Object>>>)
                                design.inherent.skyweavecompat.terrain.structure.YungReplacements::declarations));
        if (selection.enabled(Feature.WAYFINDER)) design.inherent.skyweavecompat.wayfinder.WayfinderPolicies.register(modBus);
        if (design.inherent.skyweavecompat.prison.PrisonReadiness.marks(selection)) design.inherent.skyweavecompat.prison.PrisonChalk.register();
        if (selection.enabled(Feature.PRISON_CARRYON_TRAVELLERS)) design.inherent.skyweavecompat.prison.PrisonCarryOn.register();
        if (selection.enabled(Feature.PRISON_CREATE_PROTECTION)) design.inherent.skyweavecompat.prison.PrisonMachinery.create();
        if (selection.enabled(Feature.PRISON_SABLE_PROTECTION)) design.inherent.skyweavecompat.prison.PrisonMachinery.sable();
        if ((selection.enabled(Feature.TERRAIN) || OptionalIntegrations.loaded("skyweave")) && OptionalIntegrations.loaded("skyweave_prison")) {
            if (design.inherent.skyweavecompat.prison.PrisonReadiness.content(selection)) {
                if (selection.enabled(Feature.TERRAIN))
                    design.inherent.skyweavecompat.prison.PrisonTerrainProfiles.register();
                if (OptionalIntegrations.loaded("skyweave"))
                    design.inherent.skyweavecompat.prison.RegionalPrison.register();
                if ("3.4.1".equals(selection.installed().get("distanthorizons")) || "3.5.0".equals(selection.installed().get("distanthorizons")))
                    design.inherent.skyweavecompat.prison.PrisonDistance.register();
            }
            else if (selection.enabled(Feature.TERRAIN)) design.inherent.skyweavecompat.prison.LegacyPrisonTerrainProfiles.register();
        }
        com.mojang.logging.LogUtils.getLogger().info("Skyweave: Compatibility Patches active adaptations: {}", selection.active());
        com.mojang.logging.LogUtils.getLogger().debug("Skyweave: Compatibility Patches inactive adaptations: {}", selection.inactive());
        if (selection.enabled(Feature.FTB_ITEM_FILTERS))
            modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) ->
                    event.enqueueWork(design.inherent.skyweavecompat.quests.QuestItemFilters::register));
        if (selection.enabled(Feature.FISHING_POPULATIONS))
            design.inherent.skyweavecompat.fishing.FishingPopulations.register();
        if (selection.enabled(Feature.FISHING_MEASUREMENTS)) {
            design.inherent.skyweavecompat.fishing.PhysicalMeasurements.register();
            modBus.addListener(design.inherent.skyweavecompat.fishing.FishCollectionNetwork::register);
        }
        if (selection.enabled(Feature.GRAVE_INVENTORY_SYNC))
            modBus.addListener(design.inherent.skyweavecompat.recovery.GraveInventorySync::register);
        if (selection.enabled(Feature.SABLE_GRAVES))
            design.inherent.skyweavecompat.recovery.ShipGraves.register();
        if (OptionalIntegrations.skyVillages()) {
            container.registerConfig(ModConfig.Type.COMMON, NeighborConfig.SPEC,
                    design.inherent.skyweavecompat.configuration.ConfigLocations.registeredName("skyweave_compat-common.toml"));
            NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> NeighborConfig.beginServer());
        }
        if (selection.enabled(Feature.TERRAIN)) {
            if (selection.enabled(Feature.GROUND_SUPPORT)) {
                design.inherent.skyweavecompat.terrain.structure.VillageComposition.register();
                design.inherent.skyweavecompat.terrain.structure.NaturalStructureInputs.register(modBus);
                design.inherent.skyweavecompat.terrain.structure.GroundSupportProofs.register(modBus);
            }
            design.inherent.skyweavecompat.terrain.TerrainIntegration.register();
            if (selection.enabled(Feature.CLIMATE)) design.inherent.skyweavecompat.climate.ClimateRuntime.register(modBus);
        } else {
            // This checks Compat's own save marker without loading or modifying any optional mod.
            NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> {
                var root = event.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
                if (java.nio.file.Files.exists(root.resolve(design.inherent.skyweavecompat.terrain.GenerationIdentity.FILE)))
                    throw new IllegalStateException("This save requires Skyweave: Compatibility Patches terrain.preset and Sky Archipelago 1.4. "
                            + "Restore its recorded configuration; automatic world conversion is unsupported.");
            });
        }
        if (selection.enabled(Feature.TERRAIN) || selection.enabled(Feature.ORE_PLACEMENT) || selection.enabled(Feature.PRESSURE)
                || selection.enabled(Feature.LINEAR_BOOTSTRAP) || selection.enabled(Feature.SKYBOUND_SHARED_USE)
                || selection.enabled(Feature.FISHING_POPULATIONS))
            modBus.addListener(IntegrationPacks::register);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer() && OptionalIntegrations.blueMap()) {
            design.inherent.skyweavecompat.bluemap.BlueMapIntegration.register();
        }
        if (selection.enabled(Feature.DELIVERY_CHUNKS))
            NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> DeliveryChunks.stop(event.getServer()));
        if (selection.enabled(Feature.DELIVERY_STRUCTURE_SEARCH))
            design.inherent.skyweavecompat.placement.DeliverySearch.register();
    }
}
