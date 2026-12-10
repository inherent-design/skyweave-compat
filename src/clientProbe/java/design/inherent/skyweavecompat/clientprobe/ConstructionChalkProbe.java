package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Calls the selected native server handler on the real owned actor. No wire-authentication claim. */
final class ConstructionChalkProbe {
    private static final BlockPos AT = new BlockPos(6, 83, 0);
    private static final BlockPos PAD = new BlockPos(6, 82, 2);
    private static final String BASE = "io.github.mortuusars.chalk.";

    static void run(ServerPlayer actor, JsonObject result) throws Exception {
        var level = actor.serverLevel();
        if (!actor.getInventory().isEmpty() || actor.containerMenu != actor.inventoryMenu || !actor.containerMenu.getCarried().isEmpty()
                || actor.isUsingItem() || actor.gameMode.getGameModeForPlayer() != GameType.SURVIVAL)
            throw new IllegalStateException("Chalk authority fixture actor is not empty");
        for (var pos : List.of(AT, AT.below(), PAD)) {
            var cell = dev.tazer.offgrid.world.Cells.get(level, pos);
            if (!level.getBlockState(pos).isAir() || level.getBlockEntity(pos) != null || cell != null && !cell.isEmpty())
                throw new IllegalStateException("Chalk authority station contains foreign state");
        }
        if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)).isEmpty()) throw new IllegalStateException("Unknown Chalk station drops");
        var item = BuiltInRegistries.ITEM.stream().filter(x -> x.getClass().getName().equals(BASE + "world.item.ChalkItem")).findFirst().orElseThrow();
        var contextType = Class.forName(BASE + "world.chalk.MarkDrawingContext");
        var drawableType = Class.forName(BASE + "world.item.MarkDrawable");
        var symbolType = Class.forName(BASE + "world.chalk.symbol.MarkSymbol");
        var packetType = Class.forName(BASE + "network.packet.serverbound.DrawMarkServerboundPacket");
        var symbol = symbolType.getMethod("getOrThrow", RegistryAccess.class, ResourceKey.class)
                .invoke(null, level.registryAccess(), symbolType.getField("DOT").get(null));
        var observations = new JsonArray(); result.add("nativeHandlerCases", observations);
        result.addProperty("featureActive", design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.CHALK_SYMBOL_COMMIT));
        result.addProperty("toolId", BuiltInRegistries.ITEM.getKey(item).toString());
        level.setBlockAndUpdate(PAD, Blocks.SMOOTH_STONE.defaultBlockState());
        for (String mode : List.of("ordinary", "distant", "adventure", "occupied", "unsupported")) {
            actor.setGameMode(mode.equals("adventure") ? GameType.ADVENTURE : GameType.SURVIVAL);
            actor.teleportTo(mode.equals("distant") ? .5 : 6.5, 83, 2.5);
            var tool = new ItemStack(item); actor.setItemInHand(InteractionHand.MAIN_HAND, tool);
            level.setBlockAndUpdate(AT.below(), mode.equals("unsupported") ? Blocks.AIR.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState());
            level.setBlockAndUpdate(AT, mode.equals("occupied") ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            var context = contextType.getConstructor(InteractionHand.class, Vec3.class, BlockPos.class, Direction.class)
                    .newInstance(InteractionHand.MAIN_HAND, new Vec3(6.5, 83, .5), AT, Direction.UP);
            boolean nativeSurface = (boolean) drawableType.getMethod("canDrawMark", Player.class, contextType).invoke(item, actor, context);
            boolean available = (boolean) drawableType.getMethod("isSymbolAvailable", ServerPlayer.class, contextType, Holder.class).invoke(item, actor, context, symbol);
            if (!available) throw new IllegalStateException("Native dot symbol is not admitted; cannot test handler boundary");
            var before = level.getBlockState(AT); var beforeData = tool.getComponentsPatch().toString();
            var row = new JsonObject(); row.addProperty("mode", mode); row.addProperty("phase", "before-handler"); observations.add(row);
            var packet = packetType.getConstructor(Holder.class, contextType).newInstance(symbol, context);
            boolean returned = (boolean) packetType.getMethod("handle", PacketFlow.class, Player.class).invoke(packet, PacketFlow.SERVERBOUND, actor);
            var after = level.getBlockState(AT); boolean mark = after.getBlock().getClass().getName().equals(BASE + "world.block.MarkBlock");
            row.addProperty("phase", "handler-returned"); row.addProperty("nativeSurfaceEligible", nativeSurface);
            row.addProperty("handlerReturned", returned); row.addProperty("markPlaced", mark); row.addProperty("before", before.toString()); row.addProperty("after", after.toString());
            row.addProperty("toolDamage", tool.getDamageValue()); row.addProperty("toolComponentsBefore", beforeData); row.addProperty("toolComponentsAfter", tool.getComponentsPatch().toString());
            row.addProperty("interactionAllowed", actor.canInteractWithBlock(AT, 1));
            if (!mark && !after.equals(before)) throw new IllegalStateException("Unknown native Chalk result; refusing fixture cleanup");
            // Only exact task-seeded surfaces/targets or this invocation's mark are retired.
            if (level.getBlockEntity(AT) != null && !mark) throw new IllegalStateException("Foreign block data after Chalk handler");
            level.removeBlock(AT, false); level.removeBlock(AT.below(), false);
            actor.getInventory().clearContent();
            row.addProperty("phase", "exact-fixture-retired");
        }
        actor.setGameMode(GameType.SURVIVAL); actor.teleportTo(.5, 82, 2.5); actor.inventoryMenu.sendAllDataToRemote();
        var padCell = dev.tazer.offgrid.world.Cells.get(level, PAD);
        if (!level.getBlockState(PAD).is(Blocks.SMOOTH_STONE) || level.getBlockEntity(PAD) != null || padCell != null && !padCell.isEmpty())
            throw new IllegalStateException("Owned Chalk standing support changed; refusing cleanup");
        level.removeBlock(PAD, false); result.addProperty("actorReturnedBeforeSettling", true);
        result.addProperty("scope", "Direct selected native server handler on actual owned ServerPlayer; arranged contexts, not wire or physical symbol-menu acceptance. Exact setup-only cleanup, no item refunds.");
    }

    private ConstructionChalkProbe() {}

    static JsonObject checks(JsonObject result, boolean guarded) {
        var cases = result.getAsJsonArray("nativeHandlerCases");
        boolean ordinary = false, unsafe = true;
        for (var entry : cases) {
            var row = entry.getAsJsonObject(); boolean accepted = row.get("handlerReturned").getAsBoolean();
            boolean placed = row.get("markPlaced").getAsBoolean(); int damage = row.get("toolDamage").getAsInt();
            if (row.get("mode").getAsString().equals("ordinary")) ordinary = accepted && placed && damage == 1;
            else if (guarded) unsafe &= !accepted && !placed && damage == 0 && row.get("before").equals(row.get("after"));
            else unsafe &= accepted && damage == 1 && (placed != row.get("mode").getAsString().equals("unsupported"));
        }
        var checks = new JsonObject(); checks.addProperty("native_contexts_observed", cases.size() == 5);
        checks.addProperty("feature_admission_matches", result.get("featureActive").getAsBoolean() == guarded);
        checks.addProperty("ordinary_drawing_preserved", ordinary); checks.addProperty("unsafe_context_contract", unsafe); return checks;
    }

    static JsonObject resetObservation(net.minecraft.client.Minecraft mc) throws Exception {
        var result = new JsonObject(); result.add("particles", ConstructionParticles.snapshot(mc, AT));
        var manager = mc.getSoundManager(); var field = manager.getClass().getDeclaredField("soundEngine"); field.setAccessible(true); var engine = field.get(manager);
        var channels = engine.getClass().getDeclaredField("instanceToChannel"); channels.setAccessible(true);
        var sounds = (java.util.Map<?, ?>) channels.get(engine); if (sounds.size() > 4096) throw new IllegalStateException("Sound observation budget exceeded");
        var active = new JsonArray();
        for (var key : sounds.keySet()) if (key instanceof net.minecraft.client.resources.sounds.SoundInstance sound
                && sound.getLocation().getNamespace().equals("chalk") && manager.isActive(sound)) active.add(sound.getLocation().toString());
        result.add("activeChalkSounds", active); return result;
    }
}
