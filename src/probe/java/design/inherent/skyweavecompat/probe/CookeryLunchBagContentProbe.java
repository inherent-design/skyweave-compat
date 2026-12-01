/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.item.TransmutationLunchBagItem;
import com.google.gson.JsonObject;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Native use/finisher calls, capacity transactions and bounded copy work; no altered recipes. */
final class CookeryLunchBagContentProbe {
    private CookeryLunchBagContentProbe() { }
    static void run(Item item, ServerPlayer player, boolean repaired, JsonObject report) {
        var savedOffhand = player.getOffhandItem(); int hunger = player.getFoodData().getFoodLevel();
        float saturation = player.getFoodData().getSaturationLevel();
        try {
            player.getInventory().clearContent();
            var source = bag(item, Items.APPLE, 3); var meal = source.copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, meal); player.getFoodData().setFoodLevel(12); player.getFoodData().setSaturation(0);
            check(item.use(player.level(), player, InteractionHand.MAIN_HAND).getObject() == meal && player.isUsingItem(), "Native bag Use did not start on the held bag");
            check(meal.finishUsingItem(player.level(), player) == meal, "Native finisher replaced the bag identity"); player.stopUsingItem();
            check(player.getFoodData().getFoodLevel() == 20 && count(meal) == 1 && count(source) == (repaired ? 3 : 1), "Native food count/hunger or copied-source custody changed");
            var food = new JsonObject();food.addProperty("hungerBefore", 12);food.addProperty("hungerAfter", player.getFoodData().getFoodLevel());food.addProperty("remainingMeal", count(meal));food.addProperty("retainedSource", count(source));report.add("nativeFood", food);

            player.getInventory().clearContent(); var soup = bag(item, Items.MUSHROOM_STEW, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, soup); player.getFoodData().setFoodLevel(14);
            soup.finishUsingItem(player.level(), player);
            check(count(soup) == 0 && !TransmutationLunchBagItem.hasItems(soup) && inventoryCount(player, Items.BOWL) == 1 && player.getFoodData().getFoodLevel() == 20, "Native soup serving/bowl return changed");
            player.getInventory().clearContent(); var drink = new ItemStack(item); var drinks = new ItemStackHandler(24);
            for (int i = 0; i < 2; i++) { var potion = new ItemStack(Items.POTION); potion.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER)); drinks.setStackInSlot(i, potion); }
            TransmutationLunchBagItem.setItems(drink, drinks);player.setItemInHand(InteractionHand.MAIN_HAND, drink);
            drink.finishUsingItem(player.level(), player);
            check(count(drink) == 0 && !TransmutationLunchBagItem.hasItems(drink) && inventoryCount(player, Items.GLASS_BOTTLE) == 2, "Native potion depletion/bottle custody changed");
            report.addProperty("nativeSoupBowls", 1);report.addProperty("nativePotionBottles", 2);

            player.getInventory().clearContent(); var full = new ItemStack(item);var container = new SimpleContainer(1);container.setItem(0, full);var slot = new Slot(container, 0, 0, 0);
            for (int i = 0; i < 24; i++) {
                var cursor = new ItemStack(Items.APPLE, 64);cursor.set(DataComponents.CUSTOM_NAME, Component.literal("Capacity slot " + i));
                check(full.overrideOtherStackedOnMe(cursor, slot, ClickAction.SECONDARY, player, net.minecraft.world.entity.SlotAccess.NULL) && cursor.isEmpty(), "Native capacity insertion refused slot " + i);
            }
            check(count(full) == 1536 && TransmutationLunchBagItem.getItems(full).getSlots() == 24, "Native full capacity changed");
            var overflow = new ItemStack(Items.APPLE, 64);overflow.set(DataComponents.CUSTOM_NAME, Component.literal("Unmerged overflow"));
            full.overrideOtherStackedOnMe(overflow, slot, ClickAction.SECONDARY, player, net.minecraft.world.entity.SlotAccess.NULL);
            check(overflow.getCount() == 64 && count(full) == 1536, "Native full-bag refusal lost or admitted overflow");
            var decoded = ItemStack.parse(player.registryAccess(), full.save(player.registryAccess())).orElseThrow();
            check(count(decoded) == 1536 && (ItemStack.matches(decoded, full) == repaired), "Full native codec/value contract changed");
            for (int i = 0; i < 100; i++) check(count(full.copy()) == 1536, "Warm native copy changed quantity");
            long start = System.nanoTime(); int copied = 0;
            for (int i = 0; i < 2048; i++) { var copy = full.copy(); copied += count(copy); }
            long elapsed = System.nanoTime() - start;
            check(copied == 2048 * 1536 && count(full) == 1536 && overflow.getCount() == 64, "Bounded full copies changed source/overflow");
            report.addProperty("nativeCapacitySlots", 24);report.addProperty("nativeCapacityFood", 1536);report.addProperty("overflowRetained", 64);
            var cost = new JsonObject();cost.addProperty("warmupCopies", 100);cost.addProperty("measuredCopies", 2048);cost.addProperty("slotsPerCopy", 24);cost.addProperty("elapsedNanoseconds", elapsed);cost.addProperty("copiedFoodTotal", copied);report.add("fullCopyWork", cost);
            report.addProperty("contentScope", "Arranged native item Use and direct finisher, hunger-limited apples, vanilla soup/bowl and water-potion/bottle returns; actual cursor callbacks fill/refuse 24x64 distinct named food, in-memory codec and 2048 bounded full copies. Not elapsed use ticks, all foods/effects, Creative policy, actual menu packets/TCP, disk reopen, rendering or whole Cookery.");
        } finally {
            player.stopUsingItem();player.getInventory().clearContent();player.setItemInHand(InteractionHand.OFF_HAND, savedOffhand);player.getFoodData().setFoodLevel(hunger);player.getFoodData().setSaturation(saturation);
        }
    }
    private static ItemStack bag(Item item, Item food, int count) { var bag = new ItemStack(item);var contents = new ItemStackHandler(24);contents.setStackInSlot(0, new ItemStack(food, count));TransmutationLunchBagItem.setItems(bag, contents);return bag; }
    private static int inventoryCount(ServerPlayer player, Item item) { int count = 0;for (int i=0;i<player.getInventory().getContainerSize();i++) { var stack=player.getInventory().getItem(i);if(stack.is(item))count+=stack.getCount(); }return count; }
    private static int count(ItemStack bag) { var contents=TransmutationLunchBagItem.getItems(bag);int count=0;for(int i=0;i<contents.getSlots();i++)count+=contents.getStackInSlot(i).getCount();return count; }
    private static void check(boolean value, String message) { if(!value)throw new AssertionError(message); }
}
