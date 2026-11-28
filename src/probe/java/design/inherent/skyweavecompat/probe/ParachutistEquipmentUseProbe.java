/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.WingsuitRig;
import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.function.Consumer;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import top.theillusivec4.curios.api.CuriosApi;

/** Native game-mode Use/event owner, not a connected-client, GUI, or disk-persistence control. */
final class ParachutistEquipmentUseProbe {
    private ParachutistEquipmentUseProbe() {}

    static void run(MinecraftServer server, JsonObject result) {
        var cases = new JsonArray(); result.add("cases", cases);
        String expectation = System.getProperty("neighbors.probe.parachutistEquipmentUse");
        check(java.util.Set.of("original", "repaired").contains(expectation), "Explicit equipment policy expectation required");
        boolean repaired = expectation.equals("repaired"); result.addProperty("expectation", expectation);
        boolean canopiesRetired = design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                design.inherent.skyweavecompat.Feature.PARACHUTIST_WINGSUIT_ONLY);
        result.addProperty("canopiesRetired", canopiesRetired);
        result.addProperty("connection", "NeoForge GameTest embedded endpoint; no real transport or handshake proof");
        result.addProperty("scope", "One original ServerPlayerGameMode.useItem call per case on owned real ServerPlayers; native right-click event/Curios/Accessories owner, explicit hand and Sneak arrangement; no authenticated packets, client keys, GUI, tracking, or disk claim");
        for (var hand : InteractionHand.values()) for (boolean sneak : new boolean[]{false, true})
            for (String mode : java.util.List.of("empty-body", "occupied-body", "retired-canopy", "ordinary-potion")) {
                var profile = new GameProfile(UUID.randomUUID(), "WingUseKernel");
                var player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
                var connection = new Connection(PacketFlow.SERVERBOUND);
                var channel = new EmbeddedChannel(connection);
                // Native GameTest connection setup admits outbound capability publication only.
                // This is not transport, handshake, or remote-cohort evidence.
                net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
                new ServerGamePacketListenerImpl(server, connection, player,
                        CommonListenerCookie.createInitial(profile, false));
                try {
                    player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(sneak);
                    player.setPos(server.overworld().getSharedSpawnPos().getX() + .5, 120,
                            server.overworld().getSharedSpawnPos().getZ() + .5);
                    var row = new JsonObject(); row.addProperty("mode", mode); row.addProperty("hand", hand.name());
                    row.addProperty("sneak", sneak); cases.add(row);
                    var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
                    var body = inventory.getStacksHandler("body").orElseThrow().getStacks();
                    var back = inventory.getStacksHandler("back").orElseThrow().getStacks();
                    var equipControl = io.wispforest.accessories.api.AccessoriesCapability.get(player).getHolder().equipControl();
                    boolean bodyFromUse = equipControl == io.wispforest.accessories.impl.PlayerEquipControl.MUST_CROUCH && sneak
                            || equipControl == io.wispforest.accessories.impl.PlayerEquipControl.MUST_NOT_CROUCH && !sneak;
                    row.addProperty("nativeEquipControl", equipControl.name());
                    row.addProperty("bodyFromUseSelected", bodyFromUse);
                    check(body.getSlots() == 1 && back.getSlots() == 1 && body.getStackInSlot(0).isEmpty(), "Fresh Body/Back arrangement differs");
                    var backpack = named("travelersbackpack:standard", "Use control backpack");
                    check(back.insertItem(0, backpack, false).isEmpty(), "Native Back admission failed");
                    var backpackBefore = back.getStackInSlot(0).copy();
                    var armor = new ItemStack(Items.IRON_CHESTPLATE); armor.setDamageValue(17);
                    player.setItemSlot(EquipmentSlot.CHEST, armor); var armorBefore = armor.copy();
                    var previous = named("parachutist:red_wingsuit", "Previous Body source"); previous.setDamageValue(29);
                    if (!mode.equals("empty-body")) check(body.insertItem(0, previous, false).isEmpty(), "Native initial Body admission failed");
                    var previousBefore = body.getStackInSlot(0).copy();
                    var held = named(mode.equals("retired-canopy") ? "parachutist:blue_parachute"
                            : mode.equals("ordinary-potion") ? "minecraft:potion" : "parachutist:wingsuit", "Preserved use input");
                    if (mode.equals("empty-body") || mode.equals("occupied-body")) {
                        held.setDamageValue(43);
                        held.set(WingsuitRig.ATTACHED.get(), ItemContainerContents.fromItems(
                                java.util.List.of(named("parachutist:parachute", "Inactive saved canopy"))));
                        boolean nullAllowed = false, nullThrew = false;
                        try { nullAllowed = CuriosApi.getCurio(held).orElseThrow().canEquipFromUse(null); }
                        catch (NullPointerException originalFailure) { nullThrew = true; }
                        boolean convertedAllowed = io.wispforest.accessories.api.AccessoriesAPI.getOrDefaultAccessory(held).canEquipFromUse(held);
                        row.addProperty("ownNullContextAllowed", nullAllowed); row.addProperty("ownNullContextThrew", nullThrew);
                        row.addProperty("nativeConvertedUseAllowed", convertedAllowed);
                        check(nullAllowed == repaired && nullThrew != repaired && convertedAllowed == repaired,
                                "Native own callback/bridge result differs");
                        boolean armorAllows = player.inventoryMenu.getSlot(6).mayPlace(held);
                        row.addProperty("nativeChestSlotAllows", armorAllows);
                        check(armorAllows != repaired && player.inventoryMenu.getSlot(6).mayPlace(armorBefore), "Native armor admission differs");
                    }
                    var heldBefore = held.copy();
                    InteractionHand foreignHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                    player.setItemInHand(foreignHand, new ItemStack(Items.STONE, 3));
                    var foreignBefore = player.getItemInHand(foreignHand).copy();
                    player.setItemInHand(hand, held);
                    int[] events = {0};
                    Consumer<PlayerInteractEvent.RightClickItem> observer = event -> {
                        if (event.getEntity() == player) {
                            check(event.getHand() == hand, "Foreign hand event was replayed"); events[0]++;
                        }
                    };
                    NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, observer);
                    try {
                        var outcome = player.gameMode.useItem(player, player.serverLevel(), held, hand);
                        row.addProperty("nativeResult", outcome.name()); row.addProperty("rightClickEvents", events[0]);
                        row.addProperty("bodyItem", BuiltInRegistries.ITEM.getKey(body.getStackInSlot(0).getItem()).toString());
                        row.addProperty("heldItem", BuiltInRegistries.ITEM.getKey(player.getItemInHand(hand).getItem()).toString());
                        row.addProperty("chestItem", BuiltInRegistries.ITEM.getKey(player.getItemBySlot(EquipmentSlot.CHEST).getItem()).toString());
                        row.addProperty("heldCount", player.getItemInHand(hand).getCount());
                        check(events[0] == 1, "Native Use event missing or duplicated");
                        check(io.wispforest.accessories.api.AccessoriesCapability.get(player).getHolder().equipControl() == equipControl,
                                "Native equipment preference changed");
                        check(ItemStack.matches(back.getStackInSlot(0), backpackBefore), "Use changed the Back backpack");
                        check(ItemStack.matches(player.getItemInHand(foreignHand), foreignBefore), "Use changed the other hand");
                        if (mode.equals("retired-canopy")) {
                            if (canopiesRetired) {
                                check(outcome == net.minecraft.world.InteractionResult.FAIL, "Retired canopy Use was not refused");
                                check(ItemStack.matches(player.getItemInHand(hand), heldBefore)
                                        && ItemStack.matches(body.getStackInSlot(0), previousBefore), "Refused canopy Use changed saved custody");
                            } else {
                                var expectedRig = previousBefore.copy();
                                expectedRig.set(WingsuitRig.ATTACHED.get(), ItemContainerContents.fromItems(java.util.List.of(heldBefore)));
                                check(outcome.consumesAction() && player.getItemInHand(hand).isEmpty()
                                        && ItemStack.matches(body.getStackInSlot(0), expectedRig), "Original canopy attachment/debit differs");
                            }
                            check(ItemStack.matches(player.getItemBySlot(EquipmentSlot.CHEST), armorBefore), "Canopy Use changed armor");
                        } else if (mode.equals("ordinary-potion")) {
                            check(outcome.consumesAction() && player.isUsingItem() && player.getUsedItemHand() == hand,
                                    "Ordinary native item use was intercepted or used another hand");
                            check(ItemStack.matches(player.getItemInHand(hand), heldBefore)
                                    && ItemStack.matches(body.getStackInSlot(0), previousBefore)
                                    && ItemStack.matches(player.getItemBySlot(EquipmentSlot.CHEST), armorBefore), "Ordinary potion start changed equipment/custody");
                            row.addProperty("ordinaryNativeUseStarted", true);
                        } else if (bodyFromUse && repaired) {
                            check(outcome.consumesAction(), "Native equipment Use did not consume its action");
                            check(ItemStack.matches(body.getStackInSlot(0), heldBefore), "Native Use did not preserve incoming Body components");
                            check(ItemStack.matches(player.getItemInHand(hand), previousBefore), "Native Use swap custody differs");
                            check(WingsuitState.equipped(player) == body.getStackInSlot(0), "Original Body lookup differs after Use");
                            check(ItemStack.matches(player.getItemBySlot(EquipmentSlot.CHEST), armorBefore), "Native Body Use changed armor");
                        } else if (!repaired) {
                            check(outcome.consumesAction(), "Native chest fallback did not consume its action");
                            check(ItemStack.matches(player.getItemBySlot(EquipmentSlot.CHEST), heldBefore)
                                    && ItemStack.matches(player.getItemInHand(hand), armorBefore)
                                    && ItemStack.matches(body.getStackInSlot(0), previousBefore), "Native chest swap custody differs");
                            check(WingsuitState.equipped(player) == player.getItemBySlot(EquipmentSlot.CHEST), "Native chest precedence differs after Use");
                        } else {
                            check(outcome == net.minecraft.world.InteractionResult.PASS, "Unselected native Body shortcut did not pass");
                            check(ItemStack.matches(player.getItemBySlot(EquipmentSlot.CHEST), armorBefore)
                                    && ItemStack.matches(player.getItemInHand(hand), heldBefore)
                                    && ItemStack.matches(body.getStackInSlot(0), previousBefore), "Body-only refusal changed custody");
                        }
                        row.addProperty("custodyAndForeignEquipmentPreserved", true);
                    } finally { NeoForge.EVENT_BUS.unregister(observer); }
                } finally { player.getTextFilter().leave(); channel.finishAndReleaseAll(); }
            }
        check(cases.size() == 16, "Incomplete equipment Use cases");
        inventoryControls(server, result, repaired);
        result.addProperty("passed", true);
    }

    private static void inventoryControls(MinecraftServer server, JsonObject result, boolean repaired) {
        var profile = new GameProfile(UUID.randomUUID(), "WingInventoryKernel");
        var player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND); var channel = new EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
        var row = new JsonObject(); result.add("inventoryControls", row);
        try {
            player.setGameMode(GameType.SURVIVAL); player.setPos(.5, 150, .5); player.setOnGround(false);
            var wing = named("parachutist:wingsuit", "Inventory routing wing"); wing.setDamageValue(31);
            var routingExpected = wing.copy();
            player.getInventory().setItem(9, wing);
            row.addProperty("nativeVanillaRoutingSlot", player.getEquipmentSlotForItem(wing).name());
            var routed = player.inventoryMenu.quickMoveStack(player, 9);
            row.addProperty("quickMoveReturnedEmpty", routed.isEmpty());
            row.addProperty("sourceInventoryEmpty", player.getInventory().getItem(9).isEmpty());
            row.addProperty("chestAfterQuickMove", BuiltInRegistries.ITEM.getKey(player.getItemBySlot(EquipmentSlot.CHEST).getItem()).toString());
            boolean toHotbar = java.util.stream.IntStream.range(0, 9).anyMatch(i -> ItemStack.matches(player.getInventory().getItem(i), routingExpected));
            row.addProperty("nativeMovedToHotbar", toHotbar);
            boolean routingCorrect = !routed.isEmpty() && player.getInventory().getItem(9).isEmpty()
                    && (repaired ? toHotbar && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                                 : ItemStack.matches(player.getItemBySlot(EquipmentSlot.CHEST), routingExpected));

            player.getInventory().clearContent(); player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
            var back = inventory.getStacksHandler("back").orElseThrow().getStacks();
            var backpack = named("travelersbackpack:standard", "Legacy control backpack");
            check(back.insertItem(0, backpack, false).isEmpty(), "Legacy control backpack admission failed");
            var backpackBefore = back.getStackInSlot(0).copy();
            var legacy = named("parachutist:blue_wingsuit", "Retained legacy chest suit"); legacy.setDamageValue(57);
            legacy.set(WingsuitRig.ATTACHED.get(), ItemContainerContents.fromItems(
                    java.util.List.of(named("parachutist:blue_parachute", "Retained legacy canopy"))));
            player.setItemSlot(EquipmentSlot.CHEST, legacy); var legacyBefore = legacy.copy();
            check(player.inventoryMenu.getSlot(6).mayPickup(player), "Legacy unbound chest stack is not recoverable");
            var snapshot = new net.minecraft.nbt.CompoundTag(); player.saveWithoutId(snapshot);
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY); player.load(snapshot.copy());
            var restored = player.getItemBySlot(EquipmentSlot.CHEST);
            check(ItemStack.matches(restored, legacyBefore), "Native inventory serialization changed legacy chest components");
            check(ItemStack.matches(CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow()
                    .getStacks().getStackInSlot(0), backpackBefore), "Native inventory serialization changed backpack");
            row.addProperty("nativeLegacyChestSerializationPreserved", true);
            player.stopFallFlying(); player.setOnGround(false); player.setDeltaMovement(0, -.2, 0);
            row.addProperty("legacyChestEffective", WingsuitState.equipped(player) == restored);
            boolean start = player.tryToStartFallFlying(); row.addProperty("legacyChestNativeStart", start);
            check(start != repaired && (WingsuitState.equipped(player) == restored) != repaired,
                    "Legacy chest-only flight eligibility differs");
            check(ItemStack.matches(restored, legacyBefore), "Legacy eligibility check changed stored chest stack");
            player.stopFallFlying();
            var body = CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks();
            var bodySuit = named("parachutist:wingsuit", "Active Body source"); bodySuit.setDamageValue(43);
            check(body.insertItem(0, bodySuit, false).isEmpty(), "Native Body source admission failed");
            var actualBody = body.getStackInSlot(0);
            check(WingsuitState.equipped(player) == (repaired ? actualBody : restored), "Native source selection differs");
            WingsuitState.wear(player, 20);
            row.addProperty("bodyWearAfterNative20", actualBody.getDamageValue());
            row.addProperty("legacyChestWearAfterNative20", restored.getDamageValue());
            check(actualBody.getDamageValue() == (repaired ? 44 : 43) && restored.getDamageValue() == (repaired ? 57 : 58),
                    "Native wear damaged wrong source or both sources");
            check(routingCorrect, "Native quick-move routing did not reach its proper inventory destination");
            row.addProperty("passed", true);
            row.addProperty("scope", "Native vanilla menu quick-move, accessible legacy chest stack, in-memory original player NBT save/clear/load and source/wear controls; no disk stop/reopen or GUI/transport claim");
        } finally { player.getTextFilter().leave(); channel.finishAndReleaseAll(); }
    }

    private static ItemStack named(String id, String name) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        check(item != Items.AIR, "Missing native item: " + id);
        var stack = item.getDefaultInstance(); stack.set(DataComponents.CUSTOM_NAME, Component.literal(name)); return stack;
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
