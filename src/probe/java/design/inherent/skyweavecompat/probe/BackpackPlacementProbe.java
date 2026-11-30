/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.tiviacz.travelersbackpack.blockentity.BackpackBlockEntity;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import design.inherent.skyweavecompat.parachutist.backpack.BackpackCanopies;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Real block placement/Use and server menus on constructed actors, without client or TCP claims. */
final class BackpackPlacementProbe {
    static JsonObject run(MinecraftServer server, JsonObject parent) {
        var report = new JsonObject(); report.addProperty("passed", false); parent.add("backpackPlacement", report);
        var level = server.overworld();
        var actors = new ArrayList<ServerPlayer>(); var channels = new ArrayList<EmbeddedChannel>();
        try {
            for (String name : List.of("BackpackOwner", "BackpackVisitor")) {
                var profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name);
                var actor = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
                var connection = new Connection(PacketFlow.SERVERBOUND); channels.add(new EmbeddedChannel(connection));
                net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
                new ServerGamePacketListenerImpl(server, connection, actor, CommonListenerCookie.createInitial(profile, false));
                actor.setPos(47.5, 81, 0.5); actor.getAbilities().instabuild = false; actors.add(actor);
            }
            var owner = actors.getFirst(); var visitor = actors.getLast(); var pos = new BlockPos(48, 80, 0);
            check(level.getBlockState(pos).isAir(), "Preserve existing placed-backpack fixture block");
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            var canopy = item("parachutist:blue_parachute"); canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Placed canopy"));
            var blank = item("travelersbackpack:blank_upgrade"); blank.set(DataComponents.CUSTOM_NAME, Component.literal("Placed blank"));
            var module = CanopyModule.create(canopy, blank); var backpack = item("travelersbackpack:standard");
            backpack.set(DataComponents.CUSTOM_NAME, Component.literal("Placed backpack"));
            var input = BackpackWrapper.fromStack(backpack);
            input.getUpgrades().setStackInSlot(0, module.copy()); input.getStorage().setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));
            report.addProperty("stage", "placement");
            owner.setItemInHand(InteractionHand.MAIN_HAND, backpack.copy()); owner.setShiftKeyDown(true);
            var floor = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
            var placed = owner.gameMode.useItemOn(owner, level, owner.getMainHandItem(), InteractionHand.MAIN_HAND, floor);
            report.addProperty("placementResult", placed.name()); report.addProperty("placementRemaining", owner.getMainHandItem().getCount());
            check(placed.consumesAction() && owner.getMainHandItem().isEmpty(), "Native placement failed or retained input");
            check(level.getBlockEntity(pos) instanceof BackpackBlockEntity, "Native backpack block entity missing");
            var block = (BackpackBlockEntity) level.getBlockEntity(pos); custody(block.getWrapper(), module);
            check(BackpackCanopies.choose(owner) == null, "Placed backpack became a worn canopy source");
            owner.setShiftKeyDown(false);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.WEST, pos, false);
            for (var actor : actors) {
                report.addProperty("stage", "open-close-" + actor.getName().getString());
                var action = actor.gameMode.useItemOn(actor, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
                check(action.consumesAction() && actor.containerMenu != actor.inventoryMenu, "Original block Use did not open menu for " + actor.getName().getString());
                check(block.getWrapper().getPlayersUsing().contains(actor), "Native menu did not retain its actual user");
                custody(block.getWrapper(), module);
                actor.closeContainer();
                check(!block.getWrapper().getPlayersUsing().contains(actor), "Closed native menu retained user");
                custody(block.getWrapper(), module);
            }
            var drops = new ArrayList<ItemStack>();
            Consumer<EntityJoinLevelEvent> observe = event -> {
                if (event.getLevel() == level && event.getEntity() instanceof ItemEntity entity
                        && entity.position().distanceToSqr(Vec3.atCenterOf(pos)) < 9) {
                    drops.add(entity.getItem().copy()); event.setCanceled(true);
                }
            };
            NeoForge.EVENT_BUS.addListener(observe);
            report.addProperty("stage", "break");
            try { check(owner.gameMode.destroyBlock(pos), "Native backpack break refused"); }
            finally { NeoForge.EVENT_BUS.unregister(observe); }
            check(level.getBlockState(pos).isAir() && drops.size() == 1, "Native break did not request exactly one backpack drop");
            var recovered = drops.getFirst(); check(recovered.getItem() == backpack.getItem() && recovered.getCount() == 1
                    && recovered.getHoverName().equals(backpack.getHoverName()), "Native break changed backpack identity/name/count");
            custody(BackpackWrapper.fromStack(recovered), module);
            report.addProperty("nativePlacementDebit", true); report.addProperty("nativeOpenCloseDistinctActors", 2);
            report.addProperty("nativeBreakDropRequests", drops.size()); report.addProperty("moduleAndCargoPreserved", true);
            report.addProperty("placedNotWornSource", true); report.addProperty("passed", true);
            report.addProperty("stage", "complete");
            report.addProperty("scope", "Actual ServerPlayerGameMode placement, block Use/menu open-close for two constructed actors, native destroy/drop request and portable reload. Mock outbound connections; captured/cancelled spawn requests, not client/TCP menus or actual pickup.");
            return report;
        } finally {
            for (var actor : actors) if (actor.containerMenu != actor.inventoryMenu) actor.closeContainer();
            for (var channel : channels) channel.finishAndReleaseAll();
        }
    }
    private static void custody(BackpackWrapper wrapper, ItemStack module) {
        check(wrapper != BackpackWrapper.DUMMY && ItemStack.matches(wrapper.getUpgrades().getStackInSlot(0), module), "Native placement/menu/break changed module payload");
        var cargo = wrapper.getStorage().getStackInSlot(0);
        check(cargo.is(Items.DIAMOND) && cargo.getCount() == 7, "Native placement/menu/break changed cargo");
    }
    private static ItemStack item(String id) { var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Missing placement input " + id); return new ItemStack(item); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
