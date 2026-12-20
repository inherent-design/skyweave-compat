package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.construction.CatwalkSaveIdentity;
import java.nio.file.Files;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native registry/state/shape control; gameplay, optical output and disk reopen remain separate. */
final class CatwalkBridgeProbe {
    private MinecraftServer pending;
    CatwalkBridgeProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (pending == null) return;
            var server = pending; pending = null; run(server);
        });
    }

    private void run(MinecraftServer server) {
        var report = new JsonObject(); var rows = new JsonArray();
        String mode = System.getProperty("neighbors.probe.catwalkBridge");
        boolean active = mode.equals("active") || mode.equals("gameplay") || mode.startsWith("world-");
        try {
            require(OptionalIntegrations.enabled(Feature.DND_DECO_CATWALKS) == active, "Unexpected bridge admission");
            boolean configured = OptionalIntegrations.configured(Feature.DND_DECO_CATWALKS);
            require(configured == !mode.equals("inactive"), "Bridge request changed during startup");
            report.addProperty("configured", configured);
            if (!active) report.addProperty("inactiveKind", OptionalIntegrations.selection().reasons().get(Feature.DND_DECO_CATWALKS).kind().name());
            require(Files.exists(server.getWorldPath(LevelResource.ROOT).resolve(CatwalkSaveIdentity.FILE)) == active,
                    "Recorded-world boundary disagrees with actual admission");
            var level = server.overworld(); var pos = new BlockPos(1, 80, 1);
            for (var id : CatwalkSaveIdentity.BLOCKS) {
                var key = ResourceLocation.parse(id);
                if (!active) { require(!BuiltInRegistries.BLOCK.containsKey(key), "Inactive bridge registered content"); continue; }
                require(BuiltInRegistries.BLOCK.containsKey(key), "Missing bridge block " + id);
                var block = BuiltInRegistries.BLOCK.get(key);
                var form = key.getPath().substring(key.getPath().indexOf('_') + 1);
                var reference = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("createdeco:brass_" + form));
                require(reference != Blocks.AIR && block.getClass() == reference.getClass(), "Bridge did not use native Deco class for " + id);
                require(block.getStateDefinition().getPossibleStates().size() == reference.getStateDefinition().getPossibleStates().size(), "Changed state domain");
                int states = 0;
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    var nativeState = reference.defaultBlockState();
                    for (var property : state.getProperties()) nativeState = copy(nativeState, state, property);
                    require(!Shapes.joinIsNotEmpty(state.getShape(level, pos), nativeState.getShape(level, pos), BooleanOp.NOT_SAME), "Outline differs at " + state);
                    require(!Shapes.joinIsNotEmpty(state.getCollisionShape(level, pos), nativeState.getCollisionShape(level, pos), BooleanOp.NOT_SAME), "Collision differs at " + state);
                    var restored = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), NbtUtils.writeBlockState(state));
                    require(restored.equals(state), "Native state codec lost identity or properties"); states++;
                }
                var row = new JsonObject(); row.addProperty("id", id); row.addProperty("nativeClass", block.getClass().getName());
                row.addProperty("comparedStates", states); row.addProperty("codecRoundtrip", true); rows.add(row);
            }
            if (active) {
                var map = (Map<?, ?>) Class.forName("com.github.talrey.createdeco.BlockRegistry").getField("CATWALK_RAILINGS").get(null);
                for (String material : new String[]{"Gold", "Netherite"}) {
                    var entry = (Supplier<?>) map.get(material);
                    require(entry != null && entry.get() == BuiltInRegistries.BLOCK.get(ResourceLocation.parse("skyweave_compat:" + material.toLowerCase(java.util.Locale.ROOT) + "_catwalk_railing")),
                            "Native installed-railing refund resolves another item");
                }
                var brass = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("createdeco:brass_catwalk_railing"));
                require(map.values().stream().anyMatch(entry -> ((Supplier<?>) entry).get() == brass), "Native material lookup was lost");
            }
            if (mode.equals("gameplay")) CatwalkGameplayProbe.run(server, report);
            if (mode.startsWith("world-")) CatwalkWorldProbe.run(server, mode.equals("world-write"), report);
            report.addProperty("passed", true);
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); }
        finally {
            report.addProperty("active", active); report.add("catalogue", rows);
            report.addProperty("scope", "Native registration, Deco class identity, complete outline/collision domains, state NBT codec and railing-map lookup; not paid actions, disk reopen, client pixels or owner acceptance");
            try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("catwalk-bridge-proof.json"), report.toString()); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
            server.halt(false);
        }
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState target, BlockState source, Property<T> property) {
        var other = target.getBlock().getStateDefinition().getProperty(property.getName());
        require(other != null && other.getPossibleValues().equals(property.getPossibleValues()), "Native state property domain changed");
        @SuppressWarnings("unchecked") var typed = (Property<T>) other;
        return target.setValue(typed, source.getValue(property));
    }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
