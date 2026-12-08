package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.wdiscute.starcatcher.registry.SCDataComponents;
import com.wdiscute.utils.MaybeStack;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native twenty-tick conversion, without invoking the converter or changing actor ticks. */
final class ClientFishingLegacyProbe {
    private final ServerPlayer player;
    private final JsonObject proof;
    private final Consumer<JsonObject> done;
    private final JsonArray rows = new JsonArray();
    private final List<String> cases = List.of("tide", "tide-overflow", "starcatcher", "starcatcher-overflow");
    private int index, started;
    private ItemStack original;
    private List<ItemStack> tackle;
    private JsonObject row;
    private boolean finished;

    private ClientFishingLegacyProbe(ServerPlayer player, JsonObject proof, Consumer<JsonObject> done) {
        this.player = player;
        this.proof = proof;
        this.done = done;
        proof.add("legacyRods", rows);
        proof.addProperty("legacyScope", "Actual native player ticking converts arranged legacy rods and routes tackle/overflow. No direct converter call, actor tick write, TCP, chest transfer, login, nested-container or saved-world migration claim.");
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        next();
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    static void start(ServerPlayer player, JsonObject proof, Consumer<JsonObject> done) {
        try { new ClientFishingLegacyProbe(player, proof, done); }
        catch (Throwable failure) { fail(proof, done, failure); }
    }

    private void next() {
        var mode = cases.get(index);
        String prefix = mode + " witness ";
        player.getInventory().clearContent();
        if (mode.endsWith("overflow")) for (int i = 1; i < 36; i++)
            player.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        if (mode.startsWith("tide")) {
            var id = com.pockyl.handson_fishing.compat.tide.TideTackle.rods().keySet().stream().sorted().findFirst().orElseThrow();
            original = item(id.toString(), 1, prefix + "rod");
            tackle = List.of(item("tide:fishing_line", 1, prefix + "line"), item("tide:fishing_hook", 1, prefix + "hook"),
                    item("tide:red_bobber", 1, prefix + "bobber"), item("tide:bait", 7, prefix + "bait"),
                    item("tide:lucky_bait", 5, prefix + "extra bait"));
            com.li64.tide.data.rods.CustomRodManager.setLine(original, tackle.get(0).copy());
            com.li64.tide.data.rods.CustomRodManager.setHook(original, tackle.get(1).copy());
            com.li64.tide.data.rods.CustomRodManager.setBobber(original, tackle.get(2).copy());
            com.li64.tide.data.item.TideItemData.BAIT_CONTENTS.set(original,
                    new com.li64.tide.data.rods.BaitContents(List.of(tackle.get(3).copy(), tackle.get(4).copy())));
        } else {
            original = item("starcatcher:starcatcher_rod", 1, prefix + "rod");
            tackle = List.of(item("starcatcher:hook", 1, prefix + "hook"), item("starcatcher:bobber", 1, prefix + "bobber"),
                    item("starcatcher:worm", 7, prefix + "bait"));
            SCDataComponents.set(original, SCDataComponents.HOOK, new MaybeStack(tackle.get(0).copy()));
            SCDataComponents.set(original, SCDataComponents.BOBBER, new MaybeStack(tackle.get(1).copy()));
            SCDataComponents.set(original, SCDataComponents.BAIT, new MaybeStack(tackle.get(2).copy()));
        }
        original.set(DataComponents.REPAIR_COST, 7);
        original.enchant(player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.LUCK_OF_THE_SEA), 2);
        if (original.isDamageableItem()) original.setDamageValue(Math.max(1, original.getMaxDamage() / 3));
        row = new JsonObject();
        row.addProperty("case", mode);
        row.addProperty("before", original.save(player.registryAccess()).toString());
        rows.add(row);
        player.getInventory().setItem(0, original.copy());
        started = player.tickCount;
    }

    private void tick(ServerTickEvent.Post event) {
        if (finished || event.getServer() != player.server) return;
        try {
            int elapsed = player.tickCount - started;
            var converted = player.getInventory().getItem(0);
            require(elapsed <= 40, "Native legacy rod did not convert within forty real actor ticks");
            if (!BuiltInRegistries.ITEM.getKey(converted.getItem()).equals(ResourceLocation.parse("handson_fishing:rod"))) return;
            require(elapsed <= 20, "Native twenty-tick fallback was delayed");
            for (var key : List.of(DataComponents.CUSTOM_NAME, DataComponents.REPAIR_COST, DataComponents.ENCHANTMENTS))
                require(java.util.Objects.equals(original.get(key), converted.get(key)), "Converted rod lost " + key);
            var counts = new JsonArray();
            int drops = 0;
            for (var expected : tackle) {
                int inventory = 0, attached = 0, dropped = 0;
                for (var stack : player.getInventory().items)
                    if (ItemStack.isSameItemSameComponents(stack, expected)) inventory += stack.getCount();
                var slots = RodTackle.slots(converted);
                for (int i = 0; i < slots.getSlots(); i++)
                    if (ItemStack.isSameItemSameComponents(slots.getStackInSlot(i), expected)) attached += slots.getStackInSlot(i).getCount();
                for (var entity : player.serverLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(12)))
                    if (ItemStack.isSameItemSameComponents(entity.getItem(), expected)) dropped += entity.getItem().getCount();
                require(inventory + attached + dropped == expected.getCount(), "Native conversion lost or duplicated " + expected.getHoverName());
                var observed = new JsonObject();
                observed.addProperty("item", expected.save(player.registryAccess()).toString());
                observed.addProperty("inventory", inventory); observed.addProperty("attached", attached); observed.addProperty("drops", dropped);
                counts.add(observed);
                drops += dropped;
            }
            require(!cases.get(index).endsWith("overflow") || drops > 0, "Full inventory did not exercise native overflow drops");
            row.addProperty("elapsedActorTicks", elapsed);
            row.addProperty("after", converted.save(player.registryAccess()).toString());
            row.add("tackleCustody", counts);
            row.addProperty("status", "PASS");
            if (++index == cases.size()) {
                finished = true;
                done.accept(proof);
            } else next();
        } catch (Throwable failure) {
            finished = true;
            fail(proof, done, failure);
        }
    }

    private static ItemStack item(String id, int count, String name) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), count);
        require(!stack.isEmpty(), "Expected legacy item " + id);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private static void fail(JsonObject proof, Consumer<JsonObject> done, Throwable failure) {
        proof.addProperty("status", "FAIL"); proof.addProperty("error", failure.toString()); done.accept(proof);
    }

    private static void require(boolean value, String message) {
        if (!value) throw new IllegalStateException(message);
    }
}
