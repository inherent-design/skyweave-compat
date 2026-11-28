/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.CuriosCompat;
import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.JsonObject;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import top.theillusivec4.curios.api.CuriosApi;

/** Native capability/data and source-identity kernel, not GUI, TCP, tracked rendering, or disk persistence. */
public final class ParachutistEquipmentProbe {
    private ParachutistEquipmentProbe() {}

    static void run(MinecraftServer server, JsonObject result) {
        boolean bodyOnly = design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                design.inherent.skyweavecompat.Feature.PARACHUTIST_WINGSUIT_ONLY);
        result.addProperty("bodyOnly", bodyOnly);
        var player = FakePlayerFactory.getMinecraft(server.overworld());
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        player.getAbilities().instabuild = false;
        var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
        var roster = new JsonObject();
        inventory.getCurios().forEach((key, value) -> roster.addProperty(key, value.getStacks().getSlots()));
        result.add("nativeSlots", roster);
        var bodyOwner = inventory.getStacksHandler("body").orElseThrow();
        var body = bodyOwner.getStacks();
        var back = inventory.getStacksHandler("back").orElseThrow().getStacks();
        var head = inventory.getStacksHandler("head").orElseThrow().getStacks();
        check(body.getSlots() == 1 && back.getSlots() == 1 && head.getSlots() == 1, "Unexpected merged equipment capacity");
        check(inventory.getStacksHandler("glider").isEmpty(), "Retired dedicated slot remains in candidate inputs");
        var suit = item("parachutist:wingsuit");
        suit.setDamageValue(37);
        suit.set(DataComponents.CUSTOM_NAME, Component.literal("Native Body suit"));
        var backpack = item("travelersbackpack:standard");
        backpack.set(DataComponents.CUSTOM_NAME, Component.literal("Native Back backpack"));
        var goggles = item("parachutist:parachutist_goggles");
        check(body.insertItem(0, suit, false).isEmpty(), "Native Body rejected wingsuit");
        check(back.insertItem(0, backpack, false).isEmpty(), "Native Back rejected backpack");
        check(head.insertItem(0, goggles, false).isEmpty(), "Native Head rejected goggles");
        var source = body.getStackInSlot(0);
        check(WingsuitState.equipped(player) == source, "Native Body source identity differs");
        check(CuriosCompat.goggles(player) == head.getStackInSlot(0), "Native Head goggles lookup differs");
        var backBefore = back.getStackInSlot(0).copy();
        WingsuitState.wear(player, 19);
        check(source.getDamageValue() == 37, "Native non-wear tick changed suit");
        WingsuitState.wear(player, 20);
        check(source.getDamageValue() == 38 && WingsuitState.equipped(player) == source,
                "Native Body wear replaced source or damaged wrong equipment");
        check(ItemStack.matches(backBefore, back.getStackInSlot(0)), "Suit wear changed backpack");
        if (!System.getProperty("neighbors.probe.parachutistData", "").isEmpty())
            canopyBackAdmission(server, player, result);

        var chest = item("parachutist:wingsuit");
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        check(WingsuitState.equipped(player) == (bodyOnly ? source : chest), "Native selected source policy differs");
        WingsuitState.wear(player, 20);
        check(chest.getDamageValue() == (bodyOnly ? 0 : 1) && source.getDamageValue() == (bodyOnly ? 39 : 38),
                "Native wear damaged the wrong equipment source or two sources");
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);

        // The native codec must retain data; this is an in-memory capability roundtrip only.
        var snapshot = inventory.saveInventory(false);
        result.addProperty("curiosSnapshotEntries", snapshot.size());
        var savedSuit = source.copy();
        var removedBody = body.extractItem(0, 1, false);
        var removedBack = back.extractItem(0, 1, false);
        var removedHead = head.extractItem(0, 1, false);
        check(!removedBody.isEmpty() && !removedBack.isEmpty() && !removedHead.isEmpty(), "Native snapshot extraction missing");
        check(WingsuitState.equipped(player).isEmpty(), "Native source not removed before restoration control");
        inventory.loadInventory(snapshot.copy());
        bodyOwner = inventory.getStacksHandler("body").orElseThrow();
        body = bodyOwner.getStacks();
        var restored = body.getStackInSlot(0);
        result.addProperty("restoredBodyCount", restored.getCount());
        check(ItemStack.matches(restored, savedSuit) && WingsuitState.equipped(player) == restored,
                "Native capability roundtrip lost suit data/lookup");
        check(ItemStack.matches(inventory.getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0), backBefore),
                "Native capability roundtrip changed backpack");
        result.addProperty("roundtripReplacedStackIdentity", restored != source);

        var removed = body.extractItem(0, 1, false);
        check(!removed.isEmpty() && removed.getCount() == 1 && body.getStackInSlot(0).isEmpty(),
                "Native Body extraction custody differs");
        var cosmetic = bodyOwner.getCosmeticStacks();
        check(cosmetic.insertItem(0, removed, false).isEmpty(), "Native cosmetic Body rejected suit");
        check(cosmetic.getStackInSlot(0).is(removed.getItem()) && !cosmetic.getStackInSlot(0).isEmpty(),
                "Native cosmetic positive missing");
        check(WingsuitState.equipped(player).isEmpty(), "Cosmetic Body granted gameplay equipment");
        var returned = cosmetic.extractItem(0, 1, false);
        check(!returned.isEmpty() && returned.getCount() == 1 && cosmetic.getStackInSlot(0).isEmpty(),
                "Native cosmetic extraction custody differs");
        check(body.insertItem(0, returned, false).isEmpty(), "Native Body restoration rejected suit");
        restored = body.getStackInSlot(0);
        check(WingsuitState.equipped(player) == restored && !restored.isEmpty(), "Restored native gameplay source missing");
        restored.setDamageValue(restored.getMaxDamage() - 2);
        WingsuitState.wear(player, 20);
        check(!restored.isEmpty() && restored.getDamageValue() == restored.getMaxDamage() - 1 && !WingsuitState.usable(player),
                "Native Body exhaustion/custody differs");
        result.addProperty("bodyBackHeadCoexist", true);
        result.addProperty("nativeWearAndChestPrecedence", !bodyOnly);
        result.addProperty("nativeWearAndSelectedSourcePolicy", true);
        result.addProperty("cosmeticExclusion", true);
        result.addProperty("nativeCapabilityRoundtrip", true);
        result.addProperty("scope", "Native slot handlers, original provider source lookup/wear and in-memory capability save/load on fake server player; no GUI/from-Use/TCP/disk/render or real timed wear acceptance");
        result.addProperty("passed", true);
    }

    private static void canopyBackAdmission(MinecraftServer server, net.minecraft.server.level.ServerPlayer player, JsonObject result) {
        boolean retired = server.getPackRepository().getSelectedIds().contains("skyweave_compat/parachutist-wingsuit-only");
        var back = CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow().getStacks();
        var backpack = back.extractItem(0, 1, false); var preservedBackpack = backpack.copy();
        var source = WingsuitState.equipped(player);
        var rows = new com.google.gson.JsonArray(); result.add("nativeCanopyBackAdmission", rows);
        var curiosView = new top.theillusivec4.curios.common.inventory.CurioSlot(player, back, 0, "back", 0, 0,
                net.minecraft.core.NonNullList.withSize(1, true), false);
        boolean bridge = net.neoforged.fml.ModList.get().isLoaded("accessories_compat_layer");
        net.minecraft.world.inventory.Slot slot = bridge ? BridgeBack.slot(player) : curiosView;
        var names = new java.util.ArrayList<String>(); names.add("parachute");
        for (var color : net.minecraft.world.item.DyeColor.values()) names.add(color.getName() + "_parachute");
        try {
            check(!backpack.isEmpty() && back.getStackInSlot(0).isEmpty(), "Back control did not free its owned slot");
            for (String name : names) {
                var canopy = item("parachutist:" + name);
                canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Retained canopy data " + name));
                var before = canopy.copy(); boolean handlerAllows = back.isItemValid(0, canopy);
                boolean menuAllows = slot.mayPlace(canopy);
                var row = new JsonObject(); rows.add(row); row.addProperty("id", "parachutist:" + name);
                row.addProperty("handler", back.getClass().getName()); row.addProperty("handlerAllows", handlerAllows);
                row.addProperty("curiosViewSlotAllows", curiosView.mayPlace(canopy));
                row.addProperty("nativeMenuClass", slot.getClass().getName());
                row.addProperty("nativeMenuAllows", menuAllows); row.addProperty("retiredData", retired);
                check(menuAllows != retired && (bridge || handlerAllows != retired),
                        "Actual native Back menu eligibility did not follow canopy policy data");
                var simulated = back.insertItem(0, canopy, true);
                row.addProperty("rawSimulationWouldInsert", simulated.isEmpty());
                check(back.getStackInSlot(0).isEmpty() && (bridge || (retired ? ItemStack.matches(simulated, before) : simulated.isEmpty())),
                        "Simulated storage insertion changed custody or native Curios eligibility");
                // The bridge exposes storage through InvWrapper. Its actual menu validates with
                // AccessoriesAPI.canInsertIntoSlot; native Slot.safeInsert must own this attempt.
                var remaining = slot.safeInsert(canopy);
                if (retired) check(ItemStack.matches(remaining, before) && back.getStackInSlot(0).isEmpty(),
                        "Refused canopy insertion lost components or occupied Back");
                else check(remaining.isEmpty() && ItemStack.matches(slot.safeTake(1, 1, player), before),
                        "Native canopy insertion/extraction lost components");
                check(WingsuitState.equipped(player) == source, "Back control changed the Body source");
                row.addProperty("componentsAndBodySourcePreserved", true);
            }
            check(rows.size() == 17, "Incomplete registered canopy admission controls");
        } finally {
            check(back.getStackInSlot(0).isEmpty() && slot.safeInsert(backpack).isEmpty()
                    && ItemStack.matches(back.getStackInSlot(0), preservedBackpack), "Back control failed to restore its backpack");
        }
    }

    /** The real menu owner when the Curios API is backed by Accessories; absent installs never load this class. */
    private static final class BridgeBack {
        static net.minecraft.world.inventory.Slot slot(net.minecraft.server.level.ServerPlayer player) {
            var container = io.wispforest.accessories.api.AccessoriesCapability.get(player).getContainers().get("back");
            check(container != null, "Actual Accessories Back container is missing");
            return new io.wispforest.accessories.api.menu.AccessoriesBasedSlot(container, container.getAccessories(), 0, 0, 0);
        }
    }

    private static ItemStack item(String id) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        check(item != Items.AIR, "Missing native registry item: " + id);
        return item.getDefaultInstance();
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
