package design.inherent.skyweavecompat.client;

import design.inherent.skyweavecompat.SkyweaveCompat;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.questlog.client.JournalPreferences;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = SkyweaveCompat.ID, dist = Dist.CLIENT)
public final class ClientConfiguration {
    public ClientConfiguration(ModContainer container, IEventBus modBus) {
        if (OptionalIntegrations.enabled(Feature.BETTER_COMBAT_MINING_USE))
            design.inherent.skyweavecompat.client.input.BetterCombatMiningUse.register(modBus);
        if (OptionalIntegrations.enabled(Feature.PARACHUTIST_EQUIPMENT)) CanopySourceClient.register();
        if (OptionalIntegrations.enabled(Feature.GRAVE_INVENTORY_SYNC)
                && net.neoforged.fml.ModList.get().isLoaded("inventoryprofilesnext"))
            design.inherent.skyweavecompat.client.input.GraveInventoryClient.register();
        if (OptionalIntegrations.enabled(Feature.IPN_TEXT_INPUT))
            design.inherent.skyweavecompat.client.input.IpnTextInput.register(modBus);
        if (OptionalIntegrations.enabled(Feature.EFFORTLESS_KEY_MODIFIERS))
            design.inherent.skyweavecompat.client.input.EffortlessRadialInput.register();
        if (OptionalIntegrations.enabled(Feature.POWER_GRID_KEY_MODIFIERS))
            design.inherent.skyweavecompat.client.input.PowerGridInput.register();
        if (OptionalIntegrations.enabled(Feature.WAYFINDER)) {
            WayfinderClient.register(modBus);
            container.registerConfig(ModConfig.Type.CLIENT,WayfinderPreferences.SPEC,
                    design.inherent.skyweavecompat.configuration.ConfigLocations.registeredName(WayfinderPreferences.FILE));
        }
        if (RenderingPreferences.admitted()) container.registerConfig(ModConfig.Type.CLIENT, RenderingPreferences.SPEC,
                design.inherent.skyweavecompat.configuration.ConfigLocations.registeredName(RenderingPreferences.FILE));
        if (OptionalIntegrations.enabled(Feature.HOOFPRINT_ZOOM))
            HoofprintPreferences.register(modBus, container);
        if (OptionalIntegrations.enabled(Feature.FLASHBACK_RECORDING_ACTIONS))
            design.inherent.skyweavecompat.client.flashback.RecordingFailures.register();
        if (OptionalIntegrations.enabled(Feature.CLIMATE)) ClimateClient.register();
        if (OptionalIntegrations.enabled(Feature.FISHING_MEASUREMENTS)) FishCollectionScreen.register();
        modBus.addListener(ClientResourceRevision::register);
        if (OptionalIntegrations.enabled(Feature.FWA_CAULDRONS))
            design.inherent.skyweavecompat.client.fwa.CauldronTransitions.register(modBus);
        if (OptionalIntegrations.enabled(Feature.FWA_JUKEBOXES))
            design.inherent.skyweavecompat.client.fwa.JukeboxTransitions.register();
        if (OptionalIntegrations.enabled(Feature.LANTERN_GRIP)) modBus.addListener(LanternResources::register);
        if (OptionalIntegrations.enabled(Feature.CREATE_PACKAGE_GESTURES)) {
            modBus.addListener(PackageGestures::registerPack);
            modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) ->
                    event.enqueueWork(PackageGestures::registerRole));
        }
        if (OptionalIntegrations.enabled(Feature.COOKERY_DOUGH_GESTURES)) {
            modBus.addListener(DoughGestures::registerPack);
            modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) ->
                    event.enqueueWork(DoughGestures::registerDrivers));
        }
        if (OptionalIntegrations.enabled(Feature.HELD_MATERIALS)) HandMaterials.register(modBus);
        if (OptionalIntegrations.enabled(Feature.ITEM_DEFINITIONS))
            design.inherent.skyweavecompat.client.model.ItemDefinitions.register();
        if (OptionalIntegrations.enabled(Feature.ISLAND_CLOUDS)) modBus.addListener(IslandSky::register);
        if (OptionalIntegrations.enabled(Feature.CONSTRUCT_OCCLUSION))
            modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) ->
                    event.enqueueWork(ConstructOcclusion::register));
        var glassFeatures = PlainGlassModels.FEATURES.stream().filter(OptionalIntegrations::enabled)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        if (!glassFeatures.isEmpty())
            modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                    (net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) ->
                            PlainGlassModels.wrap(event, id -> !GlassBackfaces.vanillaPane(id)
                                    && TransparencyProfiles.current().wraps(id)));
        var terrainProfiles = new TerrainProfileForms(modBus, container);
        var startupSettings = new StartupFeatureForm(modBus, container);
        var nativePreferences = new NativePreferences(modBus, container);
        var settings = new ClientSettingsMenus(modBus, container, terrainProfiles, startupSettings, nativePreferences);
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (owner, parent) -> settings.screen(parent));
        if (OptionalIntegrations.enabled(Feature.LINEAR_PONDER))
            design.inherent.skyweavecompat.linear.client.LinearPonder.register();
        if (OptionalIntegrations.enabled(Feature.QUESTLOG_INTERFACE)
                || OptionalIntegrations.enabled(Feature.QUESTLOG_NOTIFICATIONS)) {
            container.registerConfig(ModConfig.Type.CLIENT, JournalPreferences.SPEC,
                    design.inherent.skyweavecompat.configuration.ConfigLocations.registeredName(JournalPreferences.FILE));
        }
    }
}
