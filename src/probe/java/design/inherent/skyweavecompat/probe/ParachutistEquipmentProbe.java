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

    private static ItemStack item(String id) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        check(item != Items.AIR, "Missing native registry item: " + id);
        return item.getDefaultInstance();
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
