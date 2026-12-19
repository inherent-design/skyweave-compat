/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native paid interactions and refusal controls in the existing bounded standalone runner. */
final class CommonAnimationActionProbe {
    private MinecraftServer pending;
    private FireChargeActionReview fire;
    private JsonObject pendingReport;
    CommonAnimationActionProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (pending != null) { var server = pending; pending = null; run(server); return; }
            if (fire != null) {
                var proof = fire.tick();
                if (proof != null) { pendingReport.add("fireCharges", proof); pendingReport.addProperty("passed", pendingReport.get("passed").getAsBoolean() && proof.get("passed").getAsBoolean()); fire = null; finish(event.getServer(), pendingReport); }
            }
        });
    }
    private void run(MinecraftServer server) {
        var report = new JsonObject(); var rows = new JsonArray(); report.add("cases", rows);
        var pos = new BlockPos(8, 80, 8); ServerPlayer actor = null;
        boolean repaired = System.getProperty("neighbors.probe.commonAnimation").equals("repaired");
        report.addProperty("expectedHeatRepair", repaired);
        try {
            check(server.isSameThread(), "Native actions left the server thread");
            check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.AMENDMENTS_DYE_HEAT) == repaired, "Actual heat selection differs");
            check(net.neoforged.fml.ModList.get().getModContainerById("amendments").orElseThrow().getModInfo().getVersion().toString().equals("1.21-2.3.7"), "Unreviewed Amendments action input");
            actor = ProbePlayers.stationary(server, "CommonAction", pos.offset(0, 0, 2));
            for (var hand : InteractionHand.values()) for (boolean hot : new boolean[]{false, true}) {
                actor.setGameMode(GameType.SURVIVAL); actor.getInventory().clearContent();
                server.overworld().setBlockAndUpdate(pos.below(), (hot ? Blocks.MAGMA_BLOCK : Blocks.STONE).defaultBlockState());
                server.overworld().setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
                actor.setItemInHand(hand, new ItemStack(Items.WATER_BUCKET));
                var fill = use(actor, pos, hand);
                check(fill.consumesAction() && server.overworld().getBlockState(pos).is(Blocks.WATER_CAULDRON), "Paid native water fill refused");
                check(actor.getItemInHand(hand).is(Items.BUCKET) && actor.getItemInHand(hand).getCount() == 1, "Water bucket remainder changed");
                check(server.overworld().getBlockState(pos).getValue(net.mehvahdjukaar.amendments.common.block.ModCauldronBlock.BOILING) == hot, "Native water heat changed");
                actor.setItemInHand(hand, new ItemStack(Items.RED_DYE));
                var dye = use(actor, pos, hand); var state = server.overworld().getBlockState(pos);
                check(dye.consumesAction() && state.getBlock().getClass() == net.mehvahdjukaar.amendments.common.block.DyeCauldronBlock.class, "Native dye conversion refused");
                check(actor.getItemInHand(hand).isEmpty(), "Survival dye was not consumed exactly once");
                var tile = (net.mehvahdjukaar.amendments.common.tile.LiquidCauldronBlockTile) server.overworld().getBlockEntity(pos);
                var fluid = tile.getSoftFluidTank().getFluid();
                check(fluid.getCount() == state.getValue(net.mehvahdjukaar.amendments.common.block.DyeCauldronBlock.LEVEL), "Native dye fluid count changed");
                boolean nativePolicy = net.mehvahdjukaar.amendments.common.block.CommonCauldronCode.shouldBoil(server.overworld().getBlockState(pos.below()), fluid, server.overworld(), pos.below());
                boolean actual = state.getValue(net.mehvahdjukaar.amendments.common.block.ModCauldronBlock.BOILING);
                check(nativePolicy == hot && actual == (hot && repaired), "Native policy/selected heat outcome differs");
                var row = new JsonObject(); row.addProperty("hand", hand.name()); row.addProperty("hot", hot);
                row.addProperty("nativeHeatPolicy", nativePolicy); row.addProperty("actualBoiling", actual);
                row.addProperty("fluidCount", fluid.getCount()); row.addProperty("nativeTileNbt", tile.saveWithoutMetadata(server.registryAccess()).toString()); row.addProperty("paidWaterBucketAndDye", true);
                // The native server mode must reject another mutation without consuming its held item.
                actor.setGameMode(GameType.SPECTATOR); actor.setItemInHand(hand, new ItemStack(Items.BLUE_DYE));
                var before = tile.saveWithoutMetadata(server.registryAccess()).copy(); var held = actor.getItemInHand(hand).copy();
                use(actor, pos, hand);
                check(ItemStack.matches(held, actor.getItemInHand(hand)) && before.equals(tile.saveWithoutMetadata(server.registryAccess()))
                        && server.overworld().getBlockState(pos) == state, "Spectator refusal changed custody or state");
                row.addProperty("spectatorRefusalUnchanged", true); row.addProperty("passed", true);
                actor.getInventory().clearContent(); server.overworld().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                server.overworld().setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
                check(server.overworld().getBlockEntity(pos) == null && actor.getInventory().isEmpty(), "Owned action reset incomplete");
                row.addProperty("resetClean", true); rows.add(row);
            }
            report.addProperty("passed", true);
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); }
        finally {
            server.overworld().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            server.overworld().setBlockAndUpdate(pos.below(), Blocks.AIR.defaultBlockState());
            if (actor != null) {
                actor.getInventory().clearContent(); server.getPlayerList().remove(actor);
                ((io.netty.channel.embedded.EmbeddedChannel) actor.connection.getConnection().channel()).finishAndReleaseAll();
            }
        }
        report.addProperty("scope", "Actual dedicated native game-mode useItemOn, paid Survival bucket/dye conversion, native heat predicate and spectator refusal, both hands. Arranged registered mock-connection actor; no remote TCP, client animation, sound, or final fitting claim.");
        if (report.get("passed").getAsBoolean()) { pendingReport = report; fire = new FireChargeActionReview(server); return; }
        finish(server, report);
    }
    private static void finish(MinecraftServer server, JsonObject report) {
        try { Files.writeString(Path.of("common-animation-proof.json"), report.toString()); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
        server.halt(false);
    }
    private static net.minecraft.world.InteractionResult use(ServerPlayer actor, BlockPos pos, InteractionHand hand) {
        return actor.gameMode.useItemOn(actor, actor.serverLevel(), actor.getItemInHand(hand), hand,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
