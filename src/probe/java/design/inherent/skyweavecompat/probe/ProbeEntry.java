package design.inherent.skyweavecompat.probe;

import java.nio.file.Path;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Minimum fixtures must bootstrap without resolving optional terrain method signatures. */
@Mod("skyweave_compat_probe")
public final class ProbeEntry {
    private MinecraftServer pending;
    public ProbeEntry() {
        SideLoadingProbe.install();
        if (!System.getProperty("neighbors.probe.prisonLifecycle", "").isEmpty()) { new PrisonLifecycleProbe(); return; }
        if (!System.getProperty("neighbors.probe.prisonCold", "").isEmpty()) { new PrisonColdProbe(); return; }
        if (!System.getProperty("neighbors.probe.catwalkBridge", "").isEmpty()) { new CatwalkBridgeProbe(); return; }
        if (!System.getProperty("neighbors.probe.placementContext", "").isEmpty()) { new BatchPlacementProbe(); return; }
        if (!System.getProperty("neighbors.probe.prisonActions", "").isEmpty()) { new PrisonJourneyProbe(true); return; }
        if (!System.getProperty("neighbors.probe.prisonJourney", "").isEmpty()
                || !System.getProperty("neighbors.probe.prisonDiscovery", "").isEmpty()) {
            new PrisonJourneyProbe(false);
            return;
        }
        if (!System.getProperty("neighbors.probe.prisonSpatial", "").isEmpty()) { if(Boolean.getBoolean("neighbors.probe.prisonStores")) new PrisonStoresProbe(); else new PrisonSpatialProbe(); return; }
        if (!System.getProperty("neighbors.probe.carryonStack", "").isEmpty()) { new CarryOnStackProbe(); return; }
        if (!System.getProperty("neighbors.probe.commonAnimation", "").isEmpty()) { new CommonAnimationActionProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.sideLoadingOnly")) return;
        if (!System.getProperty("neighbors.probe.constructionTcpRoot", "").isEmpty()) {
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()) new ConstructionTcpSessionProbe();
            return;
        }
        if (System.getenv("SKYWEAVE_PACKET_REQUEST") != null) {
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()) new ConstructionPacketProbe();
            return;
        }
        if (!System.getProperty("neighbors.probe.graveRoot", "").isEmpty()) {
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()) new GraveRecoverySessionProbe();
            return;
        }
        if (!System.getProperty("neighbors.probe.freeAnvil", "").isEmpty()) { new FreeAnvilProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.connectedInventory")) { ConnectedInventoryProbe.install(); return; }
        if (Boolean.getBoolean("neighbors.probe.canopyPowered")) { CanopyPoweredMixerProbe.install(); return; }
        if (!System.getProperty("neighbors.probe.optionalLoot", "").isEmpty()) { new OptionalLootProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.curiosBreak")) { new CuriosBreakSessionProbe(); return; }
        if (!System.getProperty("neighbors.probe.packRecipes", "").isEmpty()) { new PackRecipeGraphProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.canopySession")) {
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()) new CanopySessionProbe();
            return;
        }
        if (Boolean.getBoolean("neighbors.probe.wingsuitProgression")) return;
        if (Boolean.getBoolean("neighbors.probe.ropeSession")) { new RopeSessionProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.instrumentGeometry")) return;
        if (Boolean.getBoolean("neighbors.probe.instruments")) { new InstrumentSessionProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.wingsuitClientPolicy")) return;
        if (Boolean.getBoolean("neighbors.probe.wingsuitEquipment")) { new WingsuitEquipmentSessionProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.wingsuitSession")) { new WingsuitSessionProbe(); return; }
        if (!System.getProperty("neighbors.probe.parachutistContent", "").isEmpty()) { new ParachutistContentProbe(); return; }
        if (!System.getProperty("neighbors.probe.parachutistData", "").isEmpty()) { new ParachutistDataProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.dhData")) { new DhUsefulDataProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.adqCargo")) { new AdqCargoProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.adqSearch")) { new AdqSearchProbe(); return; }
        if (!System.getProperty("neighbors.probe.connector", "").isEmpty()) { new RopeConnectorRangeProbe(); return; }
        if (!System.getProperty("neighbors.probe.cookeryBagRoot", "").isEmpty()) { new CookeryBagSessionProbe(); return; }
        boolean rch = !System.getProperty("neighbors.probe.rch", "").isEmpty();
        boolean deployment = !System.getProperty("neighbors.probe.deployment", "").isEmpty();
        if (rch || deployment) {
            if (rch) new RchHarvestProbe();
            if (deployment) new DeploymentProbe();
            return;
        }
        if (!System.getProperty("neighbors.probe.cookery", "").isEmpty()) { new CookeryInventoryProbe(); return; }
        if (!System.getProperty("neighbors.probe.questlogClaims", "").isEmpty()) { new QuestlogClaimsProbe(); return; }
        if (!System.getProperty("neighbors.probe.worldScope", "").isEmpty()) { new WorldScopeProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.encounters")) { new EncounterProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.settingsPolicy")) { new SettingsPolicyProbe(); return; }
        if (Boolean.getBoolean("neighbors.probe.inspectSableDiscovery"))
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent event)->SideLoadingProbe.inspectPhysics(event.getServer()));
        if (!Boolean.getBoolean("neighbors.probe.wayfinder")) { new PlacementProbe(); return; }
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (pending != null) {
                var server = pending; pending = null;
                try { WayfinderProbe.start(server,Path.of(System.getProperty("neighbors.probe.output"))); }
                catch (Throwable failure) {
                    var report = new com.google.gson.JsonObject(); report.addProperty("complete",false);
                    report.addProperty("error","Wayfinder fixture bootstrap: "+failure);
                    try { java.nio.file.Files.writeString(Path.of(System.getProperty("neighbors.probe.output")),report.toString()); }
                    catch (java.io.IOException saveFailure) { throw new java.io.UncheckedIOException(saveFailure); }
                    failure.printStackTrace(); server.halt(false);
                }
            } else {
                WayfinderProbe.tick(event.getServer());
                if (Boolean.getBoolean("neighbors.probe.wayfinderDh")) WayfinderDhProbe.tick(event.getServer());
            }
        });
    }
}
