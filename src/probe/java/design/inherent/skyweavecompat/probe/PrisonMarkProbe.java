/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.prison.PrisonChalk;
import design.inherent.skyweaveprison.MarkAccess;
import design.inherent.skyweaveprison.state.PrisonData;
import io.github.mortuusars.chalk.world.block.MarkBlock;
import java.nio.file.Files;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Extra reader-only observations, after the independent cold break trials.
 * Never write a mark block or invoke a guessed erasure packet. */
final class PrisonMarkProbe {
    private final ServerLevel level;
    private final JourneyPlayer actor;
    private final PrisonBreakProbe inventory;
    private final JsonObject report;
    private final JsonObject face = new JsonObject();
    private final JsonArray interactions = new JsonArray();
    private static final String ERASE = "io.github.mortuusars.chalk.network.packet.serverbound.DestroyMarkServerboundPacket";

    PrisonMarkProbe(ServerLevel level, JourneyPlayer actor, PrisonBreakProbe inventory, JsonObject report) {
        this.level = level;
        this.actor = actor;
        this.inventory = inventory;
        this.report = report;
        report.add("markFaces", face);
        face.add("interactions", interactions);
    }

    private void require(boolean ok, String label) {
        if (!ok) throw new IllegalStateException(label);
        report.getAsJsonArray("checks").add(label);
    }

    static CompoundTag progress(ServerLevel level) {
        return PrisonData.get(level.getServer()).save(new CompoundTag(), level.registryAccess());
    }

    private String data(BlockPos pos) {
        var state = level.getBlockState(pos);
        var entity = level.getBlockEntity(pos);
        if (state.isAir() && entity == null) return "air";
        if (!(state.getBlock() instanceof MarkBlock) || entity == null)
            throw new IllegalStateException("Unexpected mark cell " + pos + " " + state);
        return entity.saveWithoutMetadata(level.registryAccess()).toString();
    }

    private JsonArray faces(BlockPos pos) {
        var names = new JsonArray();
        var entity = level.getBlockEntity(pos);
        if (entity != null) entity.saveWithoutMetadata(level.registryAccess()).getCompound("Marks")
                .getAllKeys().stream().sorted().forEach(names::add);
        return names;
    }

    void observe(BlockPos at, BlockPos wall, BlockPos far, Consumer<BlockPos> move,
                 BiPredicate<BlockPos, Direction> draw) {
        var floor = at.below();
        var floorState = level.getBlockState(floor);
        var wallState = level.getBlockState(wall);
        var side = Direction.fromDelta(at.getX() - wall.getX(), 0, at.getZ() - wall.getZ());
        var paid = actor.getMainHandItem().copy();
        var before = progress(level);
        face.addProperty("actor", actor.getScoreboardName());
        face.addProperty("target", at.toShortString());
        face.addProperty("support", wall.toShortString());
        face.addProperty("damageBefore", paid.getDamageValue());
        require(MarkAccess.current(actor, level) && !MarkAccess.current(actor, level.getServer().overworld())
                && actor.getInventory().selected == 5 && actor.getOffhandItem().isEmpty()
                && actor.getInventory().countItem(paid.getItem()) == 1 && !paid.isEmpty()
                && side != null && !wallState.isAir() && !floorState.isAir() && data(at).equals("air"),
                "fresh-reader-mark-site");
        var near = actor.blockPosition();
        require(draw.test(at, Direction.UP), "reader-floor-draw");
        var single = data(at);
        face.addProperty("single", single);
        paid.setDamageValue(paid.getDamageValue() + 1);
        require(!single.equals("air") && ItemStack.matches(paid, actor.getMainHandItem()), "reader-first-debit");
        require(draw.test(at, side), "reader-wall-draw");
        var both = data(at);
        face.addProperty("both", both);
        paid.setDamageValue(paid.getDamageValue() + 1);
        face.addProperty("damageAfter", actor.getMainHandItem().getDamageValue());
        require(!both.equals("air") && !both.equals(single) && ItemStack.matches(paid, actor.getMainHandItem()),
                "reader-second-debit");

        int empty = report.getAsJsonObject("markHand").get("selected").getAsInt();
        actor.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(empty));
        require(actor.getInventory().selected == empty && actor.getMainHandItem().isEmpty(), "face-empty-hand");
        var retained = inventory.contents(actor);
        face.add("inventory", retained);
        var hit = aim(wall);
        face.addProperty("aimedAt", hit.getBlockPos().toShortString());
        face.addProperty("hitFace", hit.getDirection().getName());
        // An actual outline may send a click through to the substrate.
        // Test distance against the mark itself even in that case.
        move.accept(far);
        var remote = new BlockHitResult(Vec3.atCenterOf(at), side, at, false);
        require(!actor.canInteractWithBlock(at, 1), "outside-mark-reach");
        use(remote, false);
        require(data(at).equals(both) && retained.equals(inventory.contents(actor)), "remote-mark-unchanged");
        move.accept(near);
        require(hit.getType() == HitResult.Type.BLOCK && (hit.getBlockPos().equals(at) || hit.getBlockPos().equals(wall))
                && MarkAccess.nearby(actor, level, at), "local-mark-outline");
        use(hit, hit.getBlockPos().equals(at));
        var result = data(at);
        face.addProperty("afterWall", result);
        require(result.equals(single) || result.equals(both), "floor-face-retained");
        if (result.equals(single)) {
            var last = aim(floor);
            require(last.getType() == HitResult.Type.BLOCK && last.getBlockPos().equals(at), "remaining-floor-outline");
            use(last, true);
            require(data(at).equals("air"), "final-face-removed");
        }
        face.addProperty("after", data(at));
        face.addProperty("outcome", result.equals(single) ? "two-then-one-then-air" : "unchanged");
        // Keep the empty-hand block result above as an independent control.
        // The selected provider has a second, face-specific handler.
        if (result.equals(both)) {
            var trials = new JsonArray();
            face.add("removalPackets", trials);
            move.accept(far);
            remove(trials, "distant", at, at, side, both, both, false);
            move.accept(near);
            remove(trials, "support", at, wall, side, both, both, false);
            remove(trials, "wall", at, at, side, both, single, true);
            remove(trials, "floor", at, at, Direction.UP, single, "air", true);
            remove(trials, "stale", at, at, Direction.UP, "air", "air", false);
        }
        face.add("remaining", inventory.contents(actor));
        face.addProperty("supportsIntact", level.getBlockState(floor) == floorState && level.getBlockState(wall) == wallState);
        face.addProperty("ledgerIntact", before.equals(progress(level)));
        require(face.get("remaining").equals(retained) && actor.getInventory().selected == empty
                && actor.getMainHandItem().isEmpty() && ItemStack.matches(paid, actor.getInventory().getItem(5))
                && face.get("supportsIntact").getAsBoolean() && face.get("ledgerIntact").getAsBoolean(),
                "mark-support-inventory-and-ledger-preserved");
    }

    private void remove(JsonArray trials, String name, BlockPos mark, BlockPos target, Direction direction,
                        String before, String after, boolean allowed) {
        var row = new JsonObject();
        trials.add(row);
        row.addProperty("name", name);
        row.addProperty("feet", actor.blockPosition().toShortString());
        row.addProperty("target", target.toShortString());
        row.addProperty("face", direction.getName());
        row.addProperty("before", data(mark));
        row.add("facesBefore", faces(mark));
        row.addProperty("reach", actor.canInteractWithBlock(target, 1));
        require(row.get("before").getAsString().equals(before) && MarkAccess.current(actor, level)
                && actor.getMainHandItem().isEmpty() && actor.getOffhandItem().isEmpty()
                && row.get("reach").getAsBoolean() != name.equals("distant"), "erase-input-" + name);
        if (allowed) {
            var hit = aim(mark.relative(direction.getOpposite()));
            row.addProperty("outline", hit.getBlockPos().toShortString());
            row.addProperty("hitFace", hit.getDirection().getName());
            require(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(mark)
                    && hit.getDirection() == direction, "erase-outline-" + name);
        }
        var retained = inventory.contents(actor);
        var ledger = progress(level);
        var support = mark.relative(direction.getOpposite());
        var state = level.getBlockState(support);
        try {
            // Mortaar is a runtime dependency. Use the exact public entry
            // point recorded from Chalk 2.0.6, as for the drawing trial.
            var type = Class.forName(ERASE);
            var packet = type.getConstructor(BlockPos.class, Direction.class).newInstance(target, direction);
            row.addProperty("permitted", PrisonChalk.allowErasure(packet, PacketFlow.SERVERBOUND, actor));
            row.addProperty("reverseFlow", PrisonChalk.allowErasure(packet, PacketFlow.CLIENTBOUND, actor));
            require(row.get("permitted").getAsBoolean() == allowed && !row.get("reverseFlow").getAsBoolean(),
                    "erase-permission-" + name);
            var handled = (boolean)type.getMethod("handle", PacketFlow.class, Player.class)
                    .invoke(packet, PacketFlow.SERVERBOUND, actor);
            row.addProperty("handled", handled);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Native Chalk face removal contract unavailable", failure);
        }
        row.addProperty("after", data(mark));
        row.add("facesAfter", faces(mark));
        row.addProperty("supportIntact", !state.isAir() && state == level.getBlockState(support));
        row.addProperty("inventoryIntact", retained.equals(inventory.contents(actor)));
        row.addProperty("ledgerIntact", ledger.equals(progress(level)));
        require(row.get("handled").getAsBoolean() == allowed && row.get("after").getAsString().equals(after)
                && row.get("supportIntact").getAsBoolean() && row.get("inventoryIntact").getAsBoolean()
                && row.get("ledgerIntact").getAsBoolean(),
                "erase-result-" + name);
    }

    private BlockHitResult aim(BlockPos support) {
        return level.clip(new ClipContext(actor.getEyePosition(), Vec3.atCenterOf(support),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, actor));
    }

    private void use(BlockHitResult hit, boolean allow) {
        var trial = new JsonObject();
        interactions.add(trial);
        var at = hit.getBlockPos();
        trial.addProperty("target", at.toShortString());
        trial.addProperty("feet", actor.blockPosition().toShortString());
        trial.addProperty("reach", actor.canInteractWithBlock(at, 1));
        var events = new JsonArray();
        trial.add("events", events);
        Consumer<PlayerInteractEvent.RightClickBlock> witness = event -> {
            if (event.getEntity() != actor || !at.equals(event.getPos()) || event.getLevel() != level) return;
            events.add(event.isCanceled());
            trial.addProperty("block", event.getUseBlock().name());
            trial.addProperty("item", event.getUseItem().name());
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, witness);
        try {
            trial.addProperty("result", actor.gameMode.useItemOn(actor, level, actor.getMainHandItem(),
                    InteractionHand.MAIN_HAND, hit).toString());
        } finally {
            NeoForge.EVENT_BUS.unregister(witness);
        }
        require(events.size() == 1 && events.get(0).getAsBoolean() != allow
                && (!allow || (trial.get("item").getAsString().equals(TriState.FALSE.name())
                && !trial.get("block").getAsString().equals(TriState.FALSE.name()))), "face-use-" + interactions.size());
    }

    // Only class names and method descriptors from this provider. Never load
    // client classes on the server or choose a handler from its name.
    static void describePackets(JsonObject report) throws Exception {
        var info = net.neoforged.fml.loading.LoadingModList.get().getModFileById("chalk");
        var directory = info.getFile().findResource("io/github/mortuusars/chalk/network/packet/serverbound");
        var packets = new JsonObject();
        report.add("chalkPackets", packets);
        try (var files = Files.list(directory)) {
            for (var file : files.filter(f -> f.toString().endsWith(".class")).sorted().limit(32).toList()) {
                if (Files.size(file) > 262144) throw new IllegalStateException("Unexpected Chalk packet size");
                var node = new ClassNode();
                new ClassReader(Files.readAllBytes(file)).accept(node,
                        ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES | ClassReader.SKIP_CODE);
                var methods = new JsonArray();
                for (var method : node.methods)
                    if (method.name.equals("<init>") || method.name.equals("handle")) methods.add(method.name + method.desc);
                packets.add(file.getFileName().toString(), methods);
            }
        }
        if (!packets.has("DrawMarkServerboundPacket.class") || !packets.has("DestroyMarkServerboundPacket.class"))
            throw new IllegalStateException("Missing Chalk mark packet");
        describeRemovalCallers(report, info.getFile().findResource("io/github/mortuusars/chalk"));
    }

    // Record direct constructor references without defining any client type.
    // This identifies code to review, not a physical input or a delivered packet.
    private static void describeRemovalCallers(JsonObject report, java.nio.file.Path root) throws java.io.IOException {
        var references = new JsonArray();
        report.add("chalkRemovalCallers", references);
        int count = 0;
        long bytes = 0;
        try (var files = Files.walk(root, 12)) {
            var classes = files.filter(f -> f.toString().endsWith(".class")).iterator();
            while (classes.hasNext()) {
                var file = classes.next();
                long size = Files.size(file);
                if (++count > 512 || size > 262144 || (bytes += size) > 8388608) {
                    report.addProperty("chalkCallerScanTruncated", true);
                    return;
                }
                var node = new ClassNode();
                new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
                for (var method : node.methods) for (var step : method.instructions) {
                    if (step instanceof MethodInsnNode call && call.name.equals("<init>")
                            && call.owner.equals(ERASE.replace('.', '/'))) {
                        references.add(node.name + "." + method.name + method.desc);
                        break;
                    }
                }
            }
        }
        report.addProperty("chalkCallerScanTruncated", false);
    }
}
