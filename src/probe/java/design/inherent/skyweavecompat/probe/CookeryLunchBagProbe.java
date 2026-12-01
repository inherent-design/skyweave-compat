/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.github.ysbbbbbb.kaleidoscopecookery.item.TransmutationLunchBagItem;
import com.github.ysbbbbbb.kaleidoscopecookery.init.ModDataComponents;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Original item inventory callbacks and native component codecs, not a replacement bag. */
final class CookeryLunchBagProbe {
    private CookeryLunchBagProbe() { }
    static void run(MinecraftServer server, JsonObject report) {
        String mode = System.getProperty("neighbors.probe.cookery");
        check(List.of("lunchbag-original", "lunchbag-repaired").contains(mode), "Explicit lunch-bag custody expectation required");
        boolean repaired = mode.equals("lunchbag-repaired");
        var level = server.overworld(); var player = FakePlayerFactory.getMinecraft(level);
        var previous = player.gameMode.getGameModeForPlayer();
        try {
            player.setGameMode(GameType.SURVIVAL); player.getInventory().clearContent();
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, named(Items.DIAMOND, 7));
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:transmutation_lunch_bag"));
            check(item instanceof TransmutationLunchBagItem, "Actual lunch-bag item missing");
            var original = named(item, 1);
            check(!TransmutationLunchBagItem.hasItems(original) && TransmutationLunchBagItem.getItems(original).getSlots() == 24,
                    "Native empty bag capacity/absence changed");
            var source = new ItemStackHandler(24); source.setStackInSlot(0, named(Items.APPLE, 3));
            TransmutationLunchBagItem.setItems(original, source);
            source.getStackInSlot(0).setCount(1);
            check(count(original) == 3, "Native setItems did not snapshot the caller's handler");
            var nativeSaved = original.save(level.registryAccess());
            copyFamilies(item, server, repaired, report);
            callbackTiming(item, player, repaired, report);
            CookeryLunchBagContentProbe.run(item, player, repaired, report);
            player.getInventory().setItem(5, original);
            var copy = original.copy(); var before = contents(original);
            check(ItemStack.matches(original, copy) && count(copy) == 3, "Native ItemStack copy changed initial bag contents");
            boolean sharedHandler = TransmutationLunchBagItem.getItems(original) == TransmutationLunchBagItem.getItems(copy);
            var destination = new SimpleContainer(1); var slot = new Slot(destination, 0, 0, 0);
            check(copy.overrideStackedOnOther(slot, ClickAction.SECONDARY, player), "Original right-click extraction was not handled");
            check(count(copy) == 0 && ItemStack.matches(destination.getItem(0), named(Items.APPLE, 3)), "Native copied-bag extraction quantity/components");
            check(!TransmutationLunchBagItem.hasItems(copy), "Native emptied copied bag retained contents component");
            check(copy.get(DataComponents.CUSTOM_NAME).equals(original.get(DataComponents.CUSTOM_NAME)), "Bag name changed during extraction");
            var after = contents(original); boolean originalChanged = !before.equals(after);
            check(originalChanged != repaired, "Copied-bag custody expectation differs: originalChanged=" + originalChanged);
            if (!repaired) check(sharedHandler && count(original) == 0, "Original shared-handler gap was not reproduced");
            else check(count(original) == 3, "Editing a copied bag changed the retained bag");
            report.addProperty("mode", mode); report.addProperty("nativeCopySharesHandler", sharedHandler);
            report.addProperty("untouchedBagChanged", originalChanged); report.add("originalBefore", before); report.add("originalAfterCopyExtraction", after);
            report.addProperty("copyExtractedCount", destination.getItem(0).getCount());
            check(player.getInventory().getItem(5) == original, "Retained inventory bag identity changed");

            // An independently decoded component is a native positive control for copy ownership.
            var decoded = ItemStack.parse(level.registryAccess(), nativeSaved).orElseThrow();
            var retained = new ItemStackHandler(24); retained.setStackInSlot(0, named(Items.APPLE, 2));
            TransmutationLunchBagItem.setItems(original, retained); var retainedBefore = contents(original);
            check(count(decoded) == 3 && count(original) == 2, "Native codec did not restore an independent component snapshot");
            var decodedTarget = new SimpleContainer(1);
            check(decoded.overrideStackedOnOther(new Slot(decodedTarget, 0, 0, 0), ClickAction.SECONDARY, player), "Decoded bag extraction unhandled");
            check(ItemStack.matches(decodedTarget.getItem(0), named(Items.APPLE, 3)) && count(decoded) == 0
                    && retainedBefore.equals(contents(original)), "Decoded bag action changed another bag or returned wrong food");
            var rejected = new SimpleContainer(1); rejected.setItem(0, named(Items.STONE, 2));
            var refusedBefore = contents(original);
            original.overrideStackedOnOther(new Slot(rejected, 0, 0, 0), ClickAction.SECONDARY, player);
            check(refusedBefore.equals(contents(original)) && ItemStack.matches(rejected.getItem(0), named(Items.STONE, 2)), "Native non-food refusal changed caller or bag");
            check(ItemStack.matches(player.getOffhandItem(), named(Items.DIAMOND, 7)), "Unrelated offhand cargo changed");
            report.addProperty("decodedActionIndependent", true); report.addProperty("nonFoodRefusedWithoutMutation", true);
            report.addProperty("nativeCapacity", TransmutationLunchBagItem.getItems(original).getSlots());
            report.addProperty("scope", "Arranged native copy families, finite nested/nonstandard-slot components, value equality/hash, real item right-click callbacks including destination failure and same-bag reentrancy, survival FakePlayer and native in-memory codec. Additional food/capacity/copy-work scope is reported separately. No survival duplication, mouse/menu, TCP, disk, renderer or whole-Cookery acceptance.");
        } finally { player.getInventory().clearContent(); player.setGameMode(previous); }
    }
    private static void copyFamilies(Item item, MinecraftServer server, boolean repaired, JsonObject report) {
        var rows = new JsonArray();
        for (String operation : List.of("copy", "copyWithCount", "transmute", "split", "copyAndClear")) {
            var source = bag(item, 3);
            var held = TransmutationLunchBagItem.getItems(source);
            var before = source.save(server.registryAccess());
            var copy = switch (operation) {
                case "copy" -> source.copy();
                case "copyWithCount" -> source.copyWithCount(1);
                case "transmute" -> source.transmuteCopy(item, 1);
                case "split" -> source.split(1);
                case "copyAndClear" -> source.copyAndClear();
                default -> throw new AssertionError(operation);
            };
            var expected = ItemStack.parse(server.registryAccess(), before).orElseThrow();
            var copied = TransmutationLunchBagItem.getItems(copy);
            check(copied.getSlots() == 24 && copied.getStackInSlot(0).getCount() == 3, operation + " changed contents");
            check(copy.getCount() == 1 && copy.get(DataComponents.CUSTOM_NAME).equals(expected.get(DataComponents.CUSTOM_NAME)), operation + " changed count/name");
            boolean equalCodec = ItemStack.matches(expected, copy);
            check(equalCodec == repaired, operation + " codec value equality expectation");
            if (repaired) check(ItemStack.hashItemAndComponents(expected) == ItemStack.hashItemAndComponents(copy), operation + " equal values have different hashes");
            check((copied == held) != repaired, operation + " handler ownership");
            check(copied == TransmutationLunchBagItem.getItems(copy), operation + " native getter no longer exposes committed handler");
            copied.getStackInSlot(0).shrink(1);
            check(held.getStackInSlot(0).getCount() == (repaired ? 3 : 2), operation + " mutable food ownership");
            if (repaired) check(!ItemStack.matches(expected, copy), operation + " inequality ignored changed quantity");
            var row = new JsonObject(); row.addProperty("operation", operation); row.addProperty("independent", copied != held);
            row.addProperty("codecEqual", equalCodec); row.addProperty("retainedCount", held.getStackInSlot(0).getCount()); rows.add(row);
        }
        // Nonstandard finite component contents must survive copying, not be clipped by native of().
        var wide = named(item, 1); var handler = new ItemStackHandler(25);
        handler.setStackInSlot(24, named(Items.APPLE, 4));
        wide.set(ModDataComponents.TRANSMUTATION_LUNCH_BAG_ITEMS.get(), new TransmutationLunchBagItem.ItemContainer(handler));
        var wideCopy = wide.copy();
        check(TransmutationLunchBagItem.getItems(wideCopy).getSlots() == 25
                && TransmutationLunchBagItem.getItems(wideCopy).getStackInSlot(24).getCount() == 4, "Copy truncated existing slots");
        var nested = named(item, 1); var inner = bag(item, 2); var nest = new ItemStackHandler(24); nest.setStackInSlot(0, inner);
        nested.set(ModDataComponents.TRANSMUTATION_LUNCH_BAG_ITEMS.get(), new TransmutationLunchBagItem.ItemContainer(nest));
        var innerCopy = TransmutationLunchBagItem.getItems(nested.copy()).getStackInSlot(0);
        TransmutationLunchBagItem.getItems(innerCopy).getStackInSlot(0).shrink(1);
        check(count(inner) == (repaired ? 2 : 1), "Finite nested contents ownership changed");
        var foreign = named(Items.STONE, 2);
        var component = new TransmutationLunchBagItem.ItemContainer(handler);
        foreign.set(ModDataComponents.TRANSMUTATION_LUNCH_BAG_ITEMS.get(), component);
        check(foreign.copy().get(ModDataComponents.TRANSMUTATION_LUNCH_BAG_ITEMS.get()) == component, "Foreign item was adapted");
        var emptyBag = named(item, 1);
        check(!TransmutationLunchBagItem.hasItems(emptyBag.copy()) && ItemStack.EMPTY.copy().isEmpty(), "Empty copy behavior changed");
        report.add("copyFamilies", rows); report.addProperty("wideSlotsPreserved", 25);
        report.addProperty("finiteNestedOwnership", repaired); report.addProperty("foreignAndEmptyNative", true);
    }
    private static void callbackTiming(Item item, net.minecraft.server.level.ServerPlayer player, boolean repaired, JsonObject report) {
        var source = bag(item, 3); var copy = source.copy();
        var container = new SimpleContainer(1); var slot = new Slot(container, 0, 0, 0);
        var offers = new int[1];
        var failure = new IllegalStateException("owned fixture destination failure");
        try {
            copy.overrideOtherStackedOnMe(ItemStack.EMPTY, slot, ClickAction.SECONDARY, player, new net.minecraft.world.entity.SlotAccess() {
                public ItemStack get() { return ItemStack.EMPTY; }
                public boolean set(ItemStack stack) {
                    offers[0]++; check(ItemStack.matches(stack, named(Items.APPLE, 3)) && count(copy) == 0, "Native extraction commit order changed");
                    throw failure;
                }
            });
            throw new AssertionError("Destination failure was swallowed");
        } catch (IllegalStateException actual) { check(actual == failure, "Callback failure identity changed"); }
        check(offers[0] == 1 && count(copy) == 0 && count(source) == (repaired ? 3 : 0), "Exception rolled back or shared the native debit");
        var nested = bag(item, 3); var received = new int[1];
        var access = new net.minecraft.world.entity.SlotAccess() {
            public ItemStack get() { return ItemStack.EMPTY; }
            public boolean set(ItemStack stack) {
                received[0] += stack.getCount();
                nested.overrideOtherStackedOnMe(ItemStack.EMPTY, slot, ClickAction.SECONDARY, player, this);
                return true;
            }
        };
        nested.overrideOtherStackedOnMe(ItemStack.EMPTY, slot, ClickAction.SECONDARY, player, access);
        check(received[0] == 3 && count(nested) == 0, "Same-bag reentrant callback changed native committed state");
        report.addProperty("exceptionCommitOrderNative", true); report.addProperty("sameBagReentrantReceived", received[0]);
    }
    private static ItemStack bag(Item item, int count) {
        var result = named(item, 1); var contents = new ItemStackHandler(24); contents.setStackInSlot(0, named(Items.APPLE, count));
        TransmutationLunchBagItem.setItems(result, contents); return result;
    }
    private static int count(ItemStack bag) {
        var handler = TransmutationLunchBagItem.getItems(bag); int count = 0;
        for (int i = 0; i < handler.getSlots(); i++) count += handler.getStackInSlot(i).getCount();
        return count;
    }
    private static JsonArray contents(ItemStack bag) {
        var rows = new JsonArray(); var handler = TransmutationLunchBagItem.getItems(bag);
        for (int i = 0; i < handler.getSlots(); i++) {
            var stack = handler.getStackInSlot(i); var row = new JsonObject();
            row.addProperty("slot", i); row.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            row.addProperty("count", stack.getCount()); row.addProperty("components", stack.getComponentsPatch().toString()); rows.add(row);
        }
        return rows;
    }
    private static ItemStack named(Item item, int count) { var stack = new ItemStack(item, count); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Native lunch-bag custody")); return stack; }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
