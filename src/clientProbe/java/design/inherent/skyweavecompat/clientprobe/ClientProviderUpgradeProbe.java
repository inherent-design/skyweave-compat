/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.client.fwa.CauldronAnimation;
import fr.madu59.fwa.FancyWorldAnimationsClient;
import fr.madu59.fwa.config.SettingsManager;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Finite native action, static-model, opt-out, and resource-lifetime checks in the owned update world. */
final class ClientProviderUpgradeProbe {
    private final JsonObject report = new JsonObject();
    private BlockPos pos;
    private int phase, ticks, inventoryFrames;
    private CompletableFuture<Void> setup, reload;
    private CauldronAnimation observed;
    private boolean originalToggle, originalCauldron;

    ClientProviderUpgradeProbe() {
        var mc = Minecraft.getInstance();
        if (!Files.isRegularFile(mc.gameDirectory.toPath().resolve("provider-upgrade-fixture.json")))
            throw new IllegalStateException("Owned provider-upgrade fixture marker required");
        for (var entry : java.util.Map.of("fwa", "1.3.17", "amendments", "1.21-2.3.7", "moonlight", "1.21.1-3.9.6").entrySet())
            check(net.neoforged.fml.ModList.get().getModContainerById(entry.getKey()).orElseThrow().getModInfo().getVersion().toString().equals(entry.getValue()), "Provider differs: " + entry);
        check(OptionalIntegrations.enabled(Feature.FWA_CAULDRONS), "Cauldron adaptation must be active");
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
            if (phase == 4 && (Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
                    || Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen)) inventoryFrames++;
        });
        originalToggle = SettingsManager.MOD_TOGGLE.getValue(); originalCauldron = SettingsManager.CAULDRON_STATE.getValue();
        SettingsManager.MOD_TOGGLE.setValue(true); SettingsManager.CAULDRON_STATE.setValue(true);
    }
    JsonObject tick() {
        var mc = Minecraft.getInstance();
        try {
            check(++ticks < 1800, "Provider action/reload deadline");
            var server = mc.getSingleplayerServer();
            check(server != null && mc.player != null && mc.level != null, "Owned integrated world required");
            if (phase == 4) {
                report.addProperty("observedInventoryScreen", mc.screen == null ? "none" : mc.screen.getClass().getName());
                report.addProperty("observedInventoryFrames", inventoryFrames);
                if (inventoryFrames < 5) return null;
                report.addProperty("nativeInventoryFrames", inventoryFrames);
                report.addProperty("inventoryScreen", mc.screen.getClass().getName());
                report.addProperty("passed", true);
                mc.setScreen(null); restore(); return report;
            }
            if (phase == 0) {
                pos = mc.player.blockPosition().offset(0, 0, 2); var actor = mc.player.getUUID();
                setup = server.submit(() -> {
                    var level = server.overworld(); var player = server.getPlayerList().getPlayer(actor);
                    level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
                    player.getInventory().selected = 0; player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
                    player.containerMenu.broadcastChanges();
                }); phase = 1; return null;
            }
            if (phase == 1) {
                if (!setup.isDone() || !mc.level.getBlockState(pos).is(Blocks.CAULDRON) || !mc.player.getMainHandItem().is(Items.WATER_BUCKET)) return null;
                setup.join();
                var result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
                check(result.consumesAction(), "Original client bucket action refused");
                report.addProperty("nativeUse", result.toString()); phase = 2; return null;
            }
            if (phase == 2) {
                var animation = FancyWorldAnimationsClient.animations.getAt(pos);
                if (!(animation instanceof CauldronAnimation owned)) return null;
                observed = owned; check(observed.valid(), "Current transition snapshot invalid");
                var model = mc.getBlockRenderer().getBlockModel(mc.level.getBlockState(pos));
                var mask = observed.getStaticModel(model);
                check(mask != model, "Current FWA static-model handoff must mask the original vessel");
                int quads = 0;
                var faces = new java.util.ArrayList<Direction>(); faces.add(null); faces.addAll(java.util.List.of(Direction.values()));
                for (var face : faces) {
                    var original = model.getQuads(mc.level.getBlockState(pos), face, net.minecraft.util.RandomSource.create(0));
                    var masked = mask.getQuads(mc.level.getBlockState(pos), face, net.minecraft.util.RandomSource.create(0));
                    check(original.size() == masked.size(), "Native mask must retain quad topology");
                    for (int q = 0; q < original.size(); q++) {
                        int[] before = original.get(q).getVertices(), after = masked.get(q).getVertices();
                        check(before.length == 32 && after.length == before.length, "Reviewed native vertex format required");
                        for (int v = 0; v < before.length; v++) {
                            if (v % 8 < 3) {
                                float source = Float.intBitsToFloat(before[v]), actual = Float.intBitsToFloat(after[v]);
                                float expected = .5f + (source - .5f) * .0002f;
                                check(Float.isFinite(source) && Float.isFinite(actual) && Math.abs(actual - expected) < 1e-7f,
                                        "Native FWA mask must scale every original position into its tiny center bound");
                            } else check(before[v] == after[v], "Mask changed native color/UV/light attributes");
                        }
                        quads++;
                    }
                }
                check(quads > 0, "A nonempty original vessel is required for the mask control");
                SettingsManager.MOD_TOGGLE.setValue(false);
                check(observed.getStaticModel(model) == model, "Native animation Off must restore the original model");
                SettingsManager.MOD_TOGGLE.setValue(true);
                report.addProperty("animationClass", animation.getClass().getName());
                report.addProperty("nativeMaskedQuads", quads); report.addProperty("nativeMaskCoordinateScale", .0002); report.addProperty("nativeOffRestoresOriginal", true);
                check(server.submit(() -> server.overworld().getBlockState(pos).is(Blocks.WATER_CAULDRON)).join(), "Real server bucket action did not fill the cauldron");
                reload = mc.reloadResourcePacks(); phase = 3; return null;
            }
            if (!reload.isDone() || mc.getOverlay() != null) return null;
            reload.join(); check(!observed.valid(), "Resource reload must invalidate the old presentation snapshot");
            var model = mc.getBlockRenderer().getBlockModel(mc.level.getBlockState(pos));
            check(observed.getStaticModel(model) == model, "Retired resource snapshot must restore original model");
            check(mc.level.getBlockState(pos).is(Blocks.WATER_CAULDRON), "Reload changed gameplay state");
            report.addProperty("reloadRetiresSnapshot", true);
            report.addProperty("scope", "Real client bucket use and server state; native FWA animation instance/static-model coordinate masking, Off, actual reload invalidation, and five rendered inventory frames. No paid survival, mesh draw count, Sable motion, final fitting, multiplayer or performance claim.");
            phase = 4; mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); return null;
        } catch (Throwable failure) {
            failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); restore(); return report;
        }
    }
    private void restore() { SettingsManager.MOD_TOGGLE.setValue(originalToggle); SettingsManager.CAULDRON_STATE.setValue(originalCauldron); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
