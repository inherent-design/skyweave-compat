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
    record RecaptureSeed(net.minecraft.world.entity.animal.AbstractFish entity,
            design.inherent.skyweavecompat.fishing.FishSpecimen specimen) {}
    static RecaptureSeed seedRecapture(ServerPlayer player, JsonObject proof) {
        var held = player.getMainHandItem(); boolean shifted = player.isShiftKeyDown();
        var position = player.position(); float yaw = player.getYRot(), pitch = player.getXRot();
        var source = eSpecimen(player, "starcatcher:mistback_chub", false);
        var body = design.inherent.skyweavecompat.fishing.FishSpecimens.read(source).orElseThrow();
        com.wdiscute.starcatcher.registry.SCDataComponents.set(source, com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO,
                new com.wdiscute.starcatcher.data.CaughtFishInfo((float) body.lengthCm(), (float) body.massGrams(), body.rewardGrade(),
                        com.wdiscute.starcatcher.fish.Rarity.valueOf(body.baseRarity())));
        var bounds = player.getBoundingBox().inflate(16);
        var before = player.serverLevel().getEntitiesOfClass(com.wdiscute.starcatcher.fishentity.FishEntity.class, bounds).stream()
                .map(net.minecraft.world.entity.Entity::getUUID).collect(java.util.stream.Collectors.toSet());
        try {
            // This is a separate arranged release action at the already-qualified water point.
            // Restore the original shore pose before the cast observer continues native seek/fight ticks.
            player.setPos(1032.5, 103, 1035.5); player.setYRot(0); player.setXRot(80);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, source); player.setShiftKeyDown(true);
            var eye = player.getEyePosition();
            var hit = player.level().clip(new net.minecraft.world.level.ClipContext(eye, eye.add(player.getLookAngle().scale(4)),
                    net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY, player));
            proof.addProperty("releaseRayHit", hit.getBlockPos().toShortString());
            proof.addProperty("releaseRayWater", player.level().getFluidState(hit.getBlockPos()).is(net.minecraft.tags.FluidTags.WATER));
            require(hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && player.level().getFluidState(hit.getBlockPos()).is(net.minecraft.tags.FluidTags.WATER), "Recapture release setup did not acknowledge native source water");
            require(releaseEvent(player).isCanceled() && source.isEmpty(), "Native recapture fixture release refused its actual water ray");
            var entity = player.serverLevel().getEntitiesOfClass(com.wdiscute.starcatcher.fishentity.FishEntity.class, bounds).stream()
                    .filter(value -> !before.contains(value.getUUID())).findFirst().orElseThrow();
            proof.addProperty("releasedEntity", entity.getUUID().toString());
            proof.addProperty("releasedSpecimen", design.inherent.skyweavecompat.fishing.FishSpecimens.encode(body).toString());
            proof.addProperty("setupScope", "One arranged prospective fixture item, original native Release.onUse and water ray; subsequent seek/hook/fight/landing remain original native operations.");
            return new RecaptureSeed(entity, body);
        } finally {
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held); player.setShiftKeyDown(shifted);
            player.setPos(position.x, position.y, position.z); player.setYRot(yaw); player.setXRot(pitch);
            proof.addProperty("shorePoseRestored", player.position().equals(position) && player.getYRot() == yaw && player.getXRot() == pitch);
        }
    }
    /** Finite Phase E native-service controls. They do not pretend to be additional casts or inventory deliveries. */
    static JsonObject phaseE(ServerPlayer player, ItemStack rod, JsonObject proof) throws ReflectiveOperationException {
        var rows = new JsonArray(); proof.add("cases", rows);
        var hook = RodTackle.hookStack(rod).copy(); var bait = RodTackle.bait(rod).copy();
        var slots = RodTackle.slots(rod);
        try {
            var plain = hook.copy(); Modifier.addModifierToItem(plain, new CancelGoldenModifier(""));
            slots.setStackInSlot(RodTackle.HOOK, plain); slots.setStackInSlot(RodTackle.BAIT, ItemStack.EMPTY);
            ItemStack whole = ItemStack.EMPTY;
            for (String id : java.util.List.of("tide:bluegill", "tide:bedrock_bug", "tide:manta_ray", "starcatcher:cloudfin")) {
                var fish = eSpecimen(player, id, false);
                var before = design.inherent.skyweavecompat.fishing.FishSpecimens.read(fish).orElseThrow();
                int count = total(player);
                com.pockyl.handson_fishing.compat.tide.TideBridge.landed(player, fish);
                var landed = StarcatcherBridge.landed(player, rod, fish, player.position(), 120, false, false);
                require(landed.counted() && !landed.gone() && total(player) == count + 1, "Native E exceptional ledger not once: " + id);
                var after = design.inherent.skyweavecompat.fishing.FishSpecimens.read(fish).orElseThrow();
                var info = com.wdiscute.starcatcher.registry.SCDataComponents.get(fish, com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO);
                require(before.equals(after) && info != null && info.size() == (float) before.lengthCm()
                        && info.weight() == (float) before.massGrams() && info.percentile() == before.rewardGrade(), "Exceptional native projection disagrees: " + id);
                require(Catches.weight(fish) == before.challengeWeight(), "Exceptional body changed challenge: " + id);
                if (id.equals("starcatcher:cloudfin")) require(before.massGrams() == 0 && before.lengthCm() > 0, "Massless fantasy body lost");
                if (id.equals("tide:bedrock_bug")) require(before.lengthCm() < 10 && before.massGrams() > 0, "Tiny physical correction lost");
                var row = new JsonObject(); row.addProperty("item", id); row.addProperty("specimen", design.inherent.skyweavecompat.fishing.FishSpecimens.encode(before).toString()); row.addProperty("status", "PASS"); rows.add(row);
                if (id.equals("tide:bluegill")) whole = fish;
            }
            var giant = eSpecimen(player, "tide:bluegill", true);
            var giantBody = design.inherent.skyweavecompat.fishing.FishSpecimens.read(giant).orElseThrow();
            require(giantBody.giant() && giantBody.referenceRank() >= giantBody.giantStartRank() && giantBody.referenceRank() < 1,
                    "Native Giant did not enter the declared upper size band");
            StarcatcherBridge.landed(player, rod, giant, player.position(), 120, false, false);
            require(design.inherent.skyweavecompat.fishing.FishSpecimens.read(giant).orElseThrow().equals(giantBody), "Giant body changed at native landing");
            pass(rows, "native Giant scale maps to upper band without a second giant roll");

            var goldenProfile = com.wdiscute.starcatcher.fish.FishApi.getAllFPs(player.level()).stream()
                    .filter(value -> value.hasGuideEntry() && value.catchInfo().fishEntryType() == com.wdiscute.starcatcher.fish.CatchInfo.FishEntryType.FISH
                            && Catches.maxWeight(value.catchInfo().fish().toItem()) > 0 && com.wdiscute.starcatcher.data.FishCaughtCounter.canCatchGolden(value, player))
                    .findFirst().orElseThrow(() -> new IllegalStateException("No remaining native golden-eligible fixture species; preserve records and choose another acknowledged cohort"));
            var goldHook = hook.copy(); Modifier.addModifierToItem(goldHook, new ExtraGoldenChanceModifier(1, false, ""));
            slots.setStackInSlot(RodTackle.HOOK, goldHook);
            var golden = eSpecimen(player, BuiltInRegistries.ITEM.getKey(goldenProfile.catchInfo().fish().toItem()).toString(), false);
            var originalBody = design.inherent.skyweavecompat.fishing.FishSpecimens.read(golden).orElseThrow();
            int count = total(player);
            var goldenLanding = StarcatcherBridge.landed(player, rod, golden, player.position(), 120, true, true);
            var goldenBody = design.inherent.skyweavecompat.fishing.FishSpecimens.read(golden).orElseThrow();
            require(goldenLanding.counted() && total(player) == count + 1 && goldenBody.equals(originalBody.golden(true)) && StarcatcherBridge.goldenOn(golden), "Native Golden decision/body not retained");
            count = total(player); StarcatcherBridge.landed(player, rod, golden, player.position(), 120, false, false);
            require(total(player) == count + 1 && design.inherent.skyweavecompat.fishing.FishSpecimens.read(golden).orElseThrow().equals(goldenBody)
                    && StarcatcherBridge.goldenOn(golden), "Known Golden lost its trait on original first=false route");
            Catches.markAgain(golden); count = total(player);
            StarcatcherBridge.landed(player, rod, golden, player.position(), 120, false, true);
            require(total(player) == count + 1 && design.inherent.skyweavecompat.fishing.FishSpecimens.read(golden).orElseThrow().equals(goldenBody)
                    && StarcatcherBridge.goldenOn(golden), "Known Golden lost its trait on the original primary-recapture route");
            var goldRow = new JsonObject(); goldRow.addProperty("case", "original Golden decision then known-Golden secondary and primary recapture");
            goldRow.addProperty("species", goldenBody.species()); goldRow.addProperty("status", "PASS"); rows.add(goldRow);
            var noRerollProfile = com.wdiscute.starcatcher.fish.FishApi.getAllFPs(player.level()).stream()
                    .filter(value -> value.hasGuideEntry() && value.catchInfo().fishEntryType() == com.wdiscute.starcatcher.fish.CatchInfo.FishEntryType.FISH
                            && Catches.maxWeight(value.catchInfo().fish().toItem()) > 0 && com.wdiscute.starcatcher.data.FishCaughtCounter.canCatchGolden(value, player))
                    .findFirst().orElseThrow();
            var noReroll = eSpecimen(player, BuiltInRegistries.ITEM.getKey(noRerollProfile.catchInfo().fish().toItem()).toString(), false);
            Catches.markAgain(noReroll); count = total(player);
            StarcatcherBridge.landed(player, rod, noReroll, player.position(), 120, false, true);
            require(total(player) == count + 1 && !StarcatcherBridge.goldenOn(noReroll)
                    && !design.inherent.skyweavecompat.fishing.FishSpecimens.read(noReroll).orElseThrow().golden()
                    && !com.wdiscute.starcatcher.data.FishCaughtCounter.get(player, com.wdiscute.starcatcher.fish.FishApi.getKey(player.level(), noRerollProfile)).caughtGolden(),
                    "Known recapture replayed an otherwise guaranteed native Golden award");
            pass(rows, "primary recapture refuses a fresh Golden roll despite native eligibility and guaranteed modifier");

            slots.setStackInSlot(RodTackle.HOOK, plain); slots.setStackInSlot(RodTackle.BAIT, new ItemStack(Items.BUCKET));
            var bucketFish = eSpecimen(player, "starcatcher:bluegigi", false);
            var bucketBody = design.inherent.skyweavecompat.fishing.FishSpecimens.read(bucketFish).orElseThrow();
            var bucketResult = StarcatcherBridge.landed(player, rod, bucketFish, player.position(), 120, false, true);
            require(bucketResult.instead() != null && !bucketResult.instead().isEmpty(), "Native bucket result absent");
            var stored = StarcatcherBridge.bucketedFish(bucketResult.instead());
            require(ItemStack.matches(bucketFish, stored) && design.inherent.skyweavecompat.fishing.FishSpecimens.read(bucketResult.instead()).orElseThrow().equals(bucketBody), "Bucket custody lost canonical body");
            pass(rows, "native SC bucket result carries exact inner item and outer canonical specimen");

            var restMethod = com.pockyl.handson_fishing.angler.Fillets.class.getDeclaredMethod("rest", ItemStack.class, int.class, int.class);
            restMethod.setAccessible(true); var rest = (ItemStack) restMethod.invoke(null, whole, 2, 4);
            var wholeBody = design.inherent.skyweavecompat.fishing.FishSpecimens.read(whole).orElseThrow();
            var restBody = design.inherent.skyweavecompat.fishing.FishSpecimens.read(rest).orElseThrow();
            require(restBody.origin().equals("processed-remainder") && !restBody.id().equals(wholeBody.id())
                    && restBody.massGrams() == wholeBody.massGrams() / 2 && restBody.lengthCm() == wholeBody.lengthCm(), "Native remainder mass/lineage not preserved");
            var parent = rest.getOrDefault(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag()
                    .getCompound("skyweave_compat").getCompound(design.inherent.skyweavecompat.fishing.FishSpecimens.KEY);
            require(parent.getUUID("parent").equals(wholeBody.id()), "Remainder lost parent identity");
            pass(rows, "original native remainder service carries proportional mass and parent without new whole-fish identity");

            var oldFish = new ItemStack(whole.getItem());
            com.wdiscute.starcatcher.registry.SCDataComponents.set(oldFish, com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO,
                    new com.wdiscute.starcatcher.data.CaughtFishInfo(12.25f, 99.5f, 42.5f, com.wdiscute.starcatcher.fish.Rarity.GOLDEN));
            Catches.write(oldFish, 1, .5, false); var oldInfo = com.wdiscute.starcatcher.registry.SCDataComponents.get(oldFish, com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO);
            design.inherent.skyweavecompat.fishing.PhysicalMeasurements.bind(player, oldFish, 1, .5, 1);
            require(!design.inherent.skyweavecompat.fishing.FishSpecimens.hasData(oldFish), "Old native measured fish was assigned a new body");
            StarcatcherBridge.landed(player, rod, oldFish, player.position(), 120, false, false);
            require(oldInfo.equals(com.wdiscute.starcatcher.registry.SCDataComponents.get(oldFish, com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO)), "Legacy native measurements/rarity changed");
            pass(rows, "unmarked native measured legacy item retains size mass grade and Golden rarity");
            proof.addProperty("status", "PASS");
            proof.addProperty("scope", "Original native Tide/SC landing, Giant scale input, Golden modifier/first=false, bucket and remainder services. Arranged prospective inputs; not extra real casts, original recipe UI, natural odds, inventory delivery, release, TCP, or balance acceptance. All affected native counters are real and preserved in the owned fixture.");
            return proof;
        } finally { slots.setStackInSlot(RodTackle.HOOK, hook); slots.setStackInSlot(RodTackle.BAIT, bait); }
    }

    private static ItemStack eSpecimen(ServerPlayer player, String id, boolean giant) {
        var item = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        double min = Catches.minWeight(item.getItem()), max = Catches.maxWeight(item.getItem());
        double weight = max <= 0 ? 0 : giant ? Catches.weightAt(item.getItem(), Catches.GIANT_SCALE_MAX) : (min + max) / 2;
        double share = max > 0 ? weight / max : 0;
        Catches.write(item, weight, share, giant);
        // The native item writer rounds handling pounds. This service fixture binds that settled value,
        // unlike a real hook, whose original unrounded Catch.weight is available before item writing.
        weight = Catches.weight(item); share = max > 0 ? weight / max : 0;
        design.inherent.skyweavecompat.fishing.PhysicalMeasurements.bind(player, item, weight, share,
                com.pockyl.handson_fishing.tackle.CatchRoll.power(item.getItem(), weight));
        require(design.inherent.skyweavecompat.fishing.FishSpecimens.read(item).isPresent(), "No prospective profile for " + id);
        return item;
    }

    static void phaseERelease(ServerPlayer player, JsonObject proof) throws ReflectiveOperationException {
        var original = player.getMainHandItem().copy(); var position = player.position();
        float yaw = player.getYRot(), pitch = player.getXRot(); boolean shift = player.isShiftKeyDown();
        var mode = player.gameMode.getGameModeForPlayer();
        com.wdiscute.starcatcher.fishentity.FishEntity spawned = null;
        try {
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.connection.teleport(1032.5, 103, 1035.5, 0, 80); player.setShiftKeyDown(true);
            var source = eSpecimen(player, "starcatcher:mistback_chub", true);
            var value = design.inherent.skyweavecompat.fishing.FishSpecimens.read(source).orElseThrow().golden(true);
            design.inherent.skyweavecompat.fishing.FishSpecimens.write(source, value);
            com.wdiscute.starcatcher.registry.SCDataComponents.set(source, com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO,
                    new com.wdiscute.starcatcher.data.CaughtFishInfo((float) value.lengthCm(), (float) value.massGrams(), value.rewardGrade(), com.wdiscute.starcatcher.fish.Rarity.GOLDEN));
            var expected = source.copy();
            var nearby = player.getBoundingBox().inflate(8);
            var before = player.serverLevel().getEntitiesOfClass(com.wdiscute.starcatcher.fishentity.FishEntity.class, nearby).stream().map(net.minecraft.world.entity.Entity::getUUID).collect(java.util.stream.Collectors.toSet());
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, source);
            var event = releaseEvent(player);
            require(event.isCanceled() && source.isEmpty(), "Original native release did not consume exactly one arranged specimen");
            spawned = player.serverLevel().getEntitiesOfClass(com.wdiscute.starcatcher.fishentity.FishEntity.class, nearby).stream()
                    .filter(entity -> !before.contains(entity.getUUID())).findFirst().orElseThrow(() -> new IllegalStateException("Native SC4 release spawn absent"));
            proof.addProperty("entity", spawned.getUUID().toString());
            proof.addProperty("expected", expected.save(player.registryAccess()).toString());
            proof.addProperty("actualBody", spawned.getFish().save(player.registryAccess()).toString());
            require(com.pockyl.handson_fishing.tackle.LiveFish.letGoBefore(spawned), "Native released marker absent");
            require(design.inherent.skyweavecompat.fishing.FishSpecimens.read(spawned.getPersistentData().getCompound(design.inherent.skyweavecompat.fishing.FishSpecimens.ENTITY_KEY)).orElseThrow().equals(value), "Released canonical entity body lost");
            require(ItemStack.isSameItemSameComponents(expected, spawned.getFish()), "Release lost SC4 native BODY components/Golden projection");
            var read = com.pockyl.handson_fishing.tackle.LiveFish.itemOf(spawned);
            require(design.inherent.skyweavecompat.fishing.FishSpecimens.read(read).orElseThrow().equals(value)
                    && StarcatcherBridge.goldenOn(read) && Catches.again(read), "Released entity readback lost body/Golden/anti-repeat state");
            var saved = spawned.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            var restored = (com.wdiscute.starcatcher.fishentity.FishEntity) spawned.getType().create(player.level());
            require(restored != null, "Native entity NBT reader unavailable"); restored.load(saved);
            require(ItemStack.isSameItemSameComponents(spawned.getFish(), restored.getFish())
                    && design.inherent.skyweavecompat.fishing.FishSpecimens.read(restored.getPersistentData().getCompound(design.inherent.skyweavecompat.fishing.FishSpecimens.ENTITY_KEY)).orElseThrow().equals(value), "Native entity NBT round trip lost body");
            var bucket = spawned.getBucketItemStack(); spawned.saveToBucketTag(bucket);
            var tag = bucket.getOrDefault(DataComponents.BUCKET_ENTITY_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
            require(design.inherent.skyweavecompat.fishing.FishSpecimens.read(tag.getCompound(design.inherent.skyweavecompat.fishing.FishSpecimens.ENTITY_KEY)).orElseThrow().equals(value), "Native bucket save lost canonical body");
            var bucketReader = (net.minecraft.world.entity.animal.AbstractFish) spawned.getType().create(player.level());
            require(bucketReader != null, "Native bucket reader unavailable"); bucketReader.loadFromBucketTag(tag);
            require(design.inherent.skyweavecompat.fishing.FishSpecimens.read(bucketReader.getPersistentData().getCompound(design.inherent.skyweavecompat.fishing.FishSpecimens.ENTITY_KEY)).orElseThrow().equals(value)
                    && com.pockyl.handson_fishing.tackle.LiveFish.letGoBefore(bucketReader), "Native bucket reload lost body or released marker");
            var future = new net.minecraft.nbt.CompoundTag(); future.putInt("schema", 99); future.putString("keeper", "opaque-future-entity");
            restored.getPersistentData().put(design.inherent.skyweavecompat.fishing.FishSpecimens.ENTITY_KEY, future.copy());
            var opaque = com.pockyl.handson_fishing.tackle.LiveFish.itemOf(restored);
            var raw = opaque.getOrDefault(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag()
                    .getCompound("skyweave_compat").get(design.inherent.skyweavecompat.fishing.FishSpecimens.KEY);
            require(future.equals(raw) && design.inherent.skyweavecompat.fishing.FishSpecimens.read(opaque).isEmpty(), "Future entity specimen was discarded or guessed in item readback");
            var futureBucket = restored.getBucketItemStack(); restored.saveToBucketTag(futureBucket);
            require(future.equals(futureBucket.getOrDefault(DataComponents.BUCKET_ENTITY_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag()
                    .get(design.inherent.skyweavecompat.fishing.FishSpecimens.ENTITY_KEY)), "Future specimen lost at native bucket boundary");
            proof.addProperty("opaqueFutureEntityItemAndBucketDataPreserved", true);
            var guards = new JsonArray(); proof.add("releaseRefusals", guards);
            var restMethod = com.pockyl.handson_fishing.angler.Fillets.class.getDeclaredMethod("rest", ItemStack.class, int.class, int.class);
            restMethod.setAccessible(true); var portion = (ItemStack) restMethod.invoke(null, expected, 2, 4);
            for (var refused : java.util.List.of(opaque, portion)) {
                var beforeItem = refused.copy(); player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, refused);
                int entities = player.serverLevel().getEntitiesOfClass(com.wdiscute.starcatcher.fishentity.FishEntity.class, nearby).size();
                var refusal = releaseEvent(player);
                require(refusal.isCanceled() && refusal.getCancellationResult() == net.minecraft.world.InteractionResult.FAIL
                        && ItemStack.matches(beforeItem, refused)
                        && player.serverLevel().getEntitiesOfClass(com.wdiscute.starcatcher.fishentity.FishEntity.class, nearby).size() == entities,
                        "Unknown or processed item was consumed/spawned instead of a safe native refusal");
                var row = new JsonObject(); row.addProperty("kind", design.inherent.skyweavecompat.fishing.FishSpecimens.read(refused).isEmpty() ? "opaque-future" : "processed-remainder");
                row.addProperty("status", "PASS"); row.addProperty("unchangedItemAndNoSpawn", true); guards.add(row);
            }
            proof.addProperty("status", "PASS");
            proof.addProperty("scope", "Original Release.onUse with actual water ray, exact native spawn, BODY/readback and entity NBT/bucket save-load services. Arranged Golden/Giant source; no Golden award, natural occurrence, actual hook recapture, bucket-use placement, TCP, or fresh-process entity claim.");
        } finally {
            if (spawned != null) { spawned.discard(); proof.addProperty("ownedSpawnRemoved", spawned.isRemoved()); }
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, original); player.setShiftKeyDown(shift);
            player.connection.teleport(position.x, position.y, position.z, yaw, pitch); player.setGameMode(mode);
        }
    }

    static void phaseEOff(ServerPlayer player, ItemStack rod, JsonObject proof) {
        require(!design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.FISHING_MEASUREMENTS),
                "Physical-measurement opt-out was not selected at startup");
        require(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.FISHING_SPECIES),
                "Independent species/model adaptation unexpectedly disabled");
        var fish = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("tide:bluegill")));
        Catches.write(fish, .74, .5, false); double weight = Catches.weight(fish); int count = total(player);
        com.pockyl.handson_fishing.compat.tide.TideBridge.landed(player, fish);
        var result = StarcatcherBridge.landed(player, rod, fish, player.position(), 120, false, false);
        require(result.counted() && total(player) == count + 1, "Original opt-out native ledger not once");
        require(!design.inherent.skyweavecompat.fishing.FishSpecimens.hasData(fish)
                && !fish.getOrDefault(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY).copyTag()
                        .getCompound("skyweave_compat").contains("physical_measurements"), "Disabled integration wrote canonical/provenance data");
        var info = com.wdiscute.starcatcher.registry.SCDataComponents.get(fish, com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO);
        require(info != null && Math.abs(info.weight() - weight * 453.59237) < .001, "Original handling-derived native mass not restored by opt-out");
        proof.addProperty("nativeMassGrams", info.weight()); proof.addProperty("nativeHandlingPounds", weight);
        proof.addProperty("noCanonicalOrProvenanceWrite", true); proof.addProperty("independentSpeciesFeatureEnabled", true); proof.addProperty("status", "PASS");
        proof.addProperty("scope", "Actual startup Off, original Tide/SC secondary landing and native ledger/component writer; saved prospective inventory was independently compared before action. No original saved item mutated; no cast or full gameplay claim.");
    }
    static JsonObject bindingReview(ServerPlayer player) throws ReflectiveOperationException {
        var data = new JsonObject();
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("starcatcher:mistback_chub"));
        var type = com.pockyl.handson_fishing.tackle.LiveFish.typeOf(item);
        data.addProperty("nativeType", type.map(value -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(value).toString()).orElse("absent"));
        var live = com.pockyl.handson_fishing.tackle.LiveFish.atHook(player.serverLevel(), new net.minecraft.world.phys.Vec3(1032.5, 101.5, 1036.5), item);
        require(live != null, "Mistback Chub has no native live-fish stand-in");
        var entity = live.entity();
        try {
            data.addProperty("entity", entity.getUUID().toString());
            data.addProperty("chestItem", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getItem()).toString());
            data.addProperty("bodyItem", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY).getItem()).toString());
            var nativeFish = ((com.wdiscute.starcatcher.fishentity.FishEntity) entity).getFish();
            data.addProperty("scGetFishItem", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(nativeFish.getItem()).toString());
            data.addProperty("bodyBindingCorrect", nativeFish.is(item));
            if (Boolean.getBoolean("skyweave_compat.probe.fishingE.bindingRequire")) {
                require(nativeFish.is(item) && com.pockyl.handson_fishing.tackle.LiveFish.itemOf(entity).is(item), "SC4 native body-slot binding or HOF readback is wrong");
                var saved = new ItemStack(item);
                saved.set(DataComponents.CUSTOM_NAME, Component.literal("Binding preservation witness"));
                com.wdiscute.starcatcher.registry.SCDataComponents.set(saved,
                        com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO,
                        new com.wdiscute.starcatcher.data.CaughtFishInfo(31.25f, 227.5f, 42.5f,
                                com.wdiscute.starcatcher.fish.Rarity.GOLDEN));
                entity.setItemSlot(net.minecraft.world.entity.EquipmentSlot.BODY, saved);
                var read = com.pockyl.handson_fishing.tackle.LiveFish.itemOf(entity);
                require(ItemStack.isSameItemSameComponents(saved, read) && read != saved, "Native BODY readback lost components or shares mutable stack ownership");
                entity.setItemSlot(net.minecraft.world.entity.EquipmentSlot.BODY, ItemStack.EMPTY);
                entity.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, saved);
                require(ItemStack.isSameItemSameComponents(saved, com.pockyl.handson_fishing.tackle.LiveFish.itemOf(entity)), "Legacy CHEST components lost");
                require(entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY).isEmpty(), "Legacy read unexpectedly migrated equipment");
                data.addProperty("bodyComponentsPreserved", true); data.addProperty("legacyChestReadOnly", true);
            }
        } finally {
            entity.discard(); data.addProperty("ownedSpawnRemoved", entity.isRemoved());
        }
        data.addProperty("scope", "Original LiveFish.atHook stand-in spawn and actual native equipment/getFish readers; own spawn removed in the same server action. No rendered-pixel or natural spawning claim.");
        return data;
    }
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
