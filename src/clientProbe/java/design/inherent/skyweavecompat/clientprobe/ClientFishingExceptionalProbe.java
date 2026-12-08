package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.wdiscute.starcatcher.data.attachments.FishingGuideAttachment;
import com.wdiscute.starcatcher.modifiers.Modifier;
import com.wdiscute.starcatcher.modifiers.catchmodifiers.CancelGoldenModifier;
import com.wdiscute.starcatcher.modifiers.catchmodifiers.ExtraGoldenChanceModifier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Arranged native landing inputs; tests the existing bridge's bucket and golden custody, not a cast. */
final class ClientFishingExceptionalProbe {
    static void sample(ServerPlayer player, ItemStack rod, JsonObject proof) {
        var rows = new JsonArray();
        proof.add("exceptionalLandings", rows);
        proof.addProperty("exceptionalScope", "Direct original StarcatcherBridge.landed calls with native profiles, arranged weight and golden modifiers; Release.onUse with an actual water ray and spawned entity, plus an arranged previously-released marker. Not a fight, bait consumption, inventory delivery, bucket release, actual recapture, natural chance, TCP or hardware input.");
        var slots = RodTackle.slots(rod);
        var originalHook = RodTackle.hookStack(rod).copy();
        var originalBait = RodTackle.bait(rod).copy();
        try {
            require(com.wdiscute.starcatcher.SCConfig.SAVE_DATA_TO_ITEMS.get(), "Native component storage disabled");
            require(com.wdiscute.starcatcher.SCConfig.SINGLE_GOLDEN_CATCH.get(), "Expected native single-golden rule");
            var hook = originalHook.copy();
            Modifier.addModifierToItem(hook, new CancelGoldenModifier(""));
            slots.setStackInSlot(RodTackle.HOOK, hook);
            slots.setStackInSlot(RodTackle.BAIT, new ItemStack(Items.BUCKET));
            var fish = specimen("starcatcher:bluegigi");
            int before = total(player);
            var landed = StarcatcherBridge.landed(player, rod, fish, player.position(), 120, true, true);
            require(landed.counted() && !landed.gone() && landed.instead() != null && !landed.instead().isEmpty(), "First ordinary fish did not produce a bucket");
            var stored = StarcatcherBridge.bucketedFish(landed.instead());
            require(ItemStack.matches(fish, stored), "Bucket lost or changed landed fish components");
            require(StarcatcherBridge.hasCaughtInfo(stored) && !StarcatcherBridge.goldenOn(stored), "Ordinary bucket lost native caught data or became golden");
            require(total(player) == before + 1, "Bucketed catch ledger was not advanced once");
            require(RodTackle.bait(rod).is(Items.BUCKET) && RodTackle.bait(rod).getCount() == 1, "Bridge consumed bait owned by outer landing");
            var row = new JsonObject();
            row.addProperty("case", "ordinary first catch retains full specimen inside native bucket");
            row.addProperty("bucket", landed.instead().save(player.registryAccess()).toString());
            row.addProperty("fish", fish.save(player.registryAccess()).toString());
            row.addProperty("status", "PASS");
            rows.add(row);

            var extra = specimen("starcatcher:bluegigi");
            before = total(player);
            var extraResult = StarcatcherBridge.landed(player, rod, extra, player.position(), 120, true, false);
            require(extraResult.counted() && extraResult.instead() == null && !StarcatcherBridge.goldenOn(extra), "Secondary catch was bucketed or golden");
            require(total(player) == before + 1, "Secondary native catch ledger was not advanced once");
            pass(rows, "secondary catch is recorded once without a bucket");

            hook = originalHook.copy();
            Modifier.addModifierToItem(hook, new ExtraGoldenChanceModifier(1.0F, false, ""));
            slots.setStackInSlot(RodTackle.HOOK, hook);
            var golden = specimen("starcatcher:bluegigi");
            before = total(player);
            var goldenResult = StarcatcherBridge.landed(player, rod, golden, player.position(), 120, true, true);
            require(goldenResult.counted() && goldenResult.instead() == null && StarcatcherBridge.goldenOn(golden), "Native guaranteed golden catch was lost or bucketed");
            require(total(player) == before + 1, "Golden catch ledger was not advanced once");
            pass(rows, "native guaranteed golden catch stays an item and is recorded once");

            var repeated = specimen("starcatcher:bluegigi");
            before = total(player);
            var repeatResult = StarcatcherBridge.landed(player, rod, repeated, player.position(), 120, true, true);
            require(repeatResult.counted() && !StarcatcherBridge.goldenOn(repeated), "Native single-golden rule was bypassed");
            require(total(player) == before + 1, "Repeated ordinary catch ledger was not advanced once");
            pass(rows, "already-collected golden species obeys native single-golden rule");
            releaseControls(player, rows);
        } finally {
            slots.setStackInSlot(RodTackle.HOOK, originalHook);
            slots.setStackInSlot(RodTackle.BAIT, originalBait);
        }
    }

    private static void releaseControls(ServerPlayer player, JsonArray rows) {
        var originalHand = player.getMainHandItem().copy();
        var mode = player.gameMode.getGameModeForPlayer();
        float yaw = player.getYRot(), pitch = player.getXRot();
        boolean shifted = player.isShiftKeyDown();
        try {
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.setYRot(0);
            player.setXRot(80);
            var progress = com.pockyl.handson_fishing.angler.AnglerProgress.of(player);
            int xp = progress.xp(), released = progress.released();
            var fish = specimen("minecraft:cod");
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, fish);
            player.setShiftKeyDown(false);
            var plain = releaseEvent(player);
            require(!plain.isCanceled() && fish.getCount() == 1 && progress.xp() == xp, "Ordinary use released the fish or paid XP");
            player.setShiftKeyDown(true);
            var bounds = player.getBoundingBox().inflate(8);
            int entities = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Cod.class, bounds).size();
            var first = releaseEvent(player);
            require(first.isCanceled() && fish.isEmpty(), "Native release did not consume exactly one fish");
            require(progress.released() == released + 1 && progress.xp() > xp, "Native first release did not award its own progression");
            var spawned = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Cod.class, bounds);
            require(spawned.size() == entities + 1 && spawned.stream().anyMatch(
                    com.pockyl.handson_fishing.tackle.LiveFish::letGoBefore), "Released entity missing or native recapture marker absent");
            pass(rows, "native secondary use consumes one fish, creates its marked entity, and awards first release");
            xp = progress.xp();
            released = progress.released();
            var again = specimen("minecraft:cod");
            Catches.markAgain(again);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, again);
            require(releaseEvent(player).isCanceled() && again.isEmpty(), "Previously released fish could not be released again");
            require(progress.xp() == xp && progress.released() == released, "Already-released fish paid duplicate progression");
            pass(rows, "native already-released marker suppresses repeat release rewards");
        } finally {
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, originalHand);
            player.setShiftKeyDown(shifted);
            player.setYRot(yaw);
            player.setXRot(pitch);
            player.setGameMode(mode);
        }
    }

    private static net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem releaseEvent(ServerPlayer player) {
        var event = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(
                player, net.minecraft.world.InteractionHand.MAIN_HAND);
        com.pockyl.handson_fishing.angler.Release.onUse(event);
        return event;
    }

    private static ItemStack specimen(String id) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        require(!stack.isEmpty() && Catches.maxWeight(stack.getItem()) > 0, "Expected native fish weights: " + id);
        Catches.write(stack, Catches.maxWeight(stack.getItem()) * .9, .9, false);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Exceptional specimen witness"));
        return stack;
    }

    private static int total(ServerPlayer player) {
        return FishingGuideAttachment.getFishesCaught(player).values().stream().mapToInt(entry -> entry.count()).sum();
    }

    private static void pass(JsonArray rows, String name) {
        var row = new JsonObject();
        row.addProperty("case", name);
        row.addProperty("status", "PASS");
        rows.add(row);
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }
}
