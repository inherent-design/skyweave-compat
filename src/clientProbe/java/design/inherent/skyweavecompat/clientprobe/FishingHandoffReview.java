/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Original native rod/fight/landing, with an eligible native roll arranged to approach. */
final class FishingHandoffReview {
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final int floor;
    private final JsonObject recovery;
    private final FishingMotionTrace motionTrace;
    private final JsonArray journeys = new JsonArray();
    private final JsonArray statisticFailures = new JsonArray();
    private CompletableFuture<Void> pending;
    private Vec3 priorPosition;
    private float priorYaw, priorPitch, health, turnInput;
    private CameraType priorCamera;
    private GameType priorMode;
    private int phase, age, ticks, index, returns, nativeTackleId, captureCount;
    private ItemStack rod, specimen, landed;
    private TackleEntity tackle;
    private JsonObject row, beforeLanding;
    private JsonArray clientSamples, nativeStates, frames;
    private String lastState = "";
    private int lastVisualBin = -1;
    private boolean liftSeen, hungEntitySeen, done;
    private boolean recoveryApplied;
    private final java.util.Set<java.util.UUID> fishIds = new java.util.HashSet<>();
    private final AABB area;

    FishingHandoffReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output, JsonObject recovery, boolean priorityReward, boolean motionWitness) {
        this.mc = mc; this.floor = floor; this.access = access; this.output = output; this.recovery = recovery;
        index = priorityReward ? -1 : 0;
        report.addProperty("declaredNativePriorityReward", priorityReward);
        if (!net.neoforged.fml.ModList.get().getModContainerById("handson_fishing")
                .map(m -> m.getModInfo().getVersion().toString().equals("1.1.3")).orElse(false))
            throw new IllegalStateException("Fishing handoff diagnostic requires selected native 1.1.3");
        motionTrace = motionWitness ? new FishingMotionTrace() : null;
        report.addProperty("actualHangingMotionWitness", motionWitness);
        area = new AABB(18, floor, -5, 27, floor + 12, 23);
        report.addProperty("scope", "Original client cast/use/release, server native snag/fight/lift/landing; native one-catch amethyst-hook reward before first eligible Tide then Starcatcher draw arranged to approach. Real native animation clocks, original handoff renderer/cache read-only. Not natural bite timing/distribution, OS input, third-person, remote or shader acceptance. No fish clock/scale/pose/velocity or provider-field writes.");
        report.addProperty("fixture", "Guarded unpaid pool/platform and rod+tackle+bread inputs; native caught outputs validated then retired by exact full item/components. Native catch records remain, not reset.");
        report.add("journeys", journeys);
        report.add("statisticFailures", statisticFailures);
    }

    boolean tick() throws Exception {
        if (done) return true;
        access.check();
        if (++ticks > 5000) throw new IllegalStateException("Fishing handoff exceeded bounded client ticks; preserve fixture");
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join(); pending = null;
        }
        report.add("nativeStatisticAwards", FishingStatWitness.snapshot());
        report.add("nativeCountedHandoffs", FishingStatWitness.handoffs());
        if (recovery != null && !recoveryApplied) {
            recoveryApplied = true; pending = server(this::recover93); phase = -1; age = 0; return false;
        }
        if (phase == -1) {
            require(++age < 120, "Fishing recovered fixture did not reach neutral client baseline");
            if (mc.gameMode.getPlayerMode() != GameType.CREATIVE || !mc.player.getInventory().isEmpty()
                    || mc.player.position().distanceToSqr(new Vec3(.5, floor + 1, 8.65)) > .1) return false;
            if (recovery.has("only") && recovery.get("only").getAsBoolean()) {
                report.addProperty("recoveryOnly", true); done = true; return true;
            }
            phase = 0; return false;
        }
        if (phase == 0) {
            if (mc.options.keyUse.isDown() || mc.options.keyAttack.isDown() || mc.options.keyUp.isDown()
                    || mc.options.keyJump.isDown() || mc.options.keyShift.isDown())
                throw new IllegalStateException("Fishing diagnostic refuses held inputs");
            priorPosition = mc.player.position(); priorYaw = mc.player.getYRot(); priorPitch = mc.player.getXRot();
            priorMode = mc.gameMode.getPlayerMode(); priorCamera = mc.options.getCameraType();
            pending = server(() -> {
                emptyActor(); quiet(); var w = actor().serverLevel(); health = actor().getHealth();
                for (int x = 19; x <= 25; x++) for (int z = -4; z <= 20; z++) {
                    var b = new BlockPos(x, floor, z);
                    require(w.getBlockState(b).is(Blocks.STONE) && w.getBlockEntity(b) == null, "Fishing pool requires owned floor " + b);
                    for (int y = 1; y <= 5; y++) require(w.getBlockState(b.above(y)).isAir()
                            && w.getBlockEntity(b.above(y)) == null, "Fishing pool refuses occupied cell " + b.above(y));
                }
                for (int x = 19; x <= 25; x++) for (int z = -4; z <= 20; z++) for (int y = 1; y <= 3; y++)
                    w.setBlock(new BlockPos(x, floor + y, z), expected(x, z), 2);
                actor().setGameMode(GameType.SURVIVAL);
                actor().connection.teleport(22.5, floor + 4, -2.5, 0, 25);
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON); phase = 1; age = 0; return false;
        }
        if (phase >= 2 && phase <= 6 && row != null) observeClient();
        if (turnInput != 0) { mc.player.turn(turnInput / 0.15, 0); turnInput = 0; }
        if (phase == 1) {
            if (index == 2) {
                releaseInputs(); pending = server(() -> {
                    emptyActor(); quiet(); verifyPool(); require(actor().getHealth() == health, "Fishing changed health");
                    actor().connection.teleport(priorPosition.x, priorPosition.y, priorPosition.z, priorYaw, priorPitch);
                    actor().setGameMode(priorMode);
                });
                mc.options.setCameraType(priorCamera); phase = 7; age = 0; return false;
            }
            row = new JsonObject(); row.addProperty("ordinal", index); row.addProperty("requestedProvider", index == 0 ? "tide" : "starcatcher");
            row.addProperty("journeyType", index < 0 ? "native_priority_quest_reward" : "native_fish");
            nativeStates = new JsonArray(); clientSamples = new JsonArray(); frames = new JsonArray();
            row.add("nativeStates", nativeStates); row.add("clientSamples", clientSamples); row.add("frames", frames); journeys.add(row);
            captureCount = 0; lastVisualBin = Integer.MIN_VALUE; liftSeen = false; hungEntitySeen = false; lastState = ""; fishIds.clear();
            pending = server(() -> {
                emptyActor(); quiet(); verifyPool(); rod = item("handson_fishing:rod");
                RodData.setReel(rod, item("handson_fishing:wooden_reel")); var slots = RodTackle.slots(rod);
                slots.setStackInSlot(RodTackle.HOOK, item("handson_fishing:iron_hook"));
                slots.setStackInSlot(RodTackle.LINE, new ItemStack(Items.STRING));
                slots.setStackInSlot(RodTackle.BOBBER, item("handson_fishing:cork_float"));
                slots.setStackInSlot(RodTackle.BAIT, new ItemStack(Items.BREAD, 32));
                actor().getInventory().selected = 0; actor().getInventory().setItem(0, rod); actor().inventoryMenu.broadcastChanges();
                actor().connection.teleport(22.5, floor + 4, -2.5, 0, 25);
                row.addProperty("issuedRod", rod.save(actor().registryAccess()).toString());
            });
            mc.player.getInventory().selected = 0;
            mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(0));
            phase = 2; age = 0; return false;
        }
        if (phase == 2) {
            require(++age < 160, "Fishing rod equip readiness timed out");
            if (!mc.player.getMainHandItem().is(item("handson_fishing:rod").getItem())
                    || mc.gameMode.getPlayerMode() != GameType.SURVIVAL || age < 50) return false;
            var api = Class.forName("punchy.api.PunchyApi");
            row.addProperty("nativePunchyOwnerTrue", String.valueOf(api.getMethod("handOwner", boolean.class).invoke(null, true)));
            row.addProperty("nativePunchyOwnerFalse", String.valueOf(api.getMethod("handOwner", boolean.class).invoke(null, false)));
            var resource = mc.getResourceManager().getResource(net.minecraft.resources.ResourceLocation.parse("handson_fishing:punchy_rules/rod.json"));
            row.addProperty("rodRuleResource", resource.map(net.minecraft.server.packs.resources.Resource::sourcePackId).orElse("absent"));
            mc.options.keyUse.setDown(true);
            var use = Minecraft.class.getDeclaredMethod("startUseItem"); use.setAccessible(true); use.invoke(mc);
            phase = 3; age = 0; return false;
        }
        if (phase == 3) {
            if (++age == 8) { releaseInputs(); mc.gameMode.releaseUsingItem(mc.player); }
            pending = server(() -> {
                tackle = AnglerLink.of(actor());
                if (tackle == null) { require(age < 80, "Native client cast did not produce tackle"); return; }
                state();
                require(!tackle.isRemoved(), "Native cast ended before reaching water");
                if (tackle.state() == TackleState.WAIT && tackle.onWater()) { selectApproach(); phase = 4; age = 0; }
                else require(age < 200, "Native cast failed to reach pool");
            });
            return false;
        }
        if (phase == 4 || phase == 5) {
            pending = server(() -> {
                require(++age < 1800, "Native fishing fight/landing timed out"); state();
                if (tackle.isRemoved()) {
                    landed = validateLanding(); row.addProperty("landedSpecimen", landed.save(actor().registryAccess()).toString());
                    row.add("afterLanding", ledger()); phase = 6; age = 0;
                } else if (phase == 4) {
                    require(!tackle.isRemoved(), "Native approach ended before fight");
                    if (tackle.state() == TackleState.WAIT) {
                        require(++returns <= 3, "Native specimen declined three approaches");
                        tackle.onLine().somethingComes(List.of(specimen), false);
                    } else if (tackle.state().biting()) {
                        rod.getItem().use(actor().level(), actor(), InteractionHand.MAIN_HAND);
                        if (tackle.state() == TackleState.FIGHT || tackle.state() == TackleState.LIFT) { phase = 5; age = 0; }
                    }
                } else {
                    require(tackle.state() == TackleState.FIGHT || tackle.state() == TackleState.LIFT,
                            "Native fight escaped or returned to wait: " + tackle.state());
                    var fish = tackle.onLine().liveFish(); if (fish != null) fishIds.add(fish.entity().getUUID());
                    if (tackle.state() == TackleState.FIGHT) {
                        if (age % 4 == 0 && !tackle.locked()) rod.getItem().use(actor().level(), actor(), InteractionHand.MAIN_HAND);
                        turnInput = -tackle.sidePull() * 4;
                    }
                }
            });
            return false;
        }
        if (phase == 6) {
            age++;
            if ((age == 2 || age == 10) && captureCount < (motionTrace == null ? 8 : 12)) capture("landed-" + age);
            if (age < 40) return false;
            pending = server(() -> {
                require(row.getAsJsonObject("afterLanding").equals(ledger()), "Fishing records changed after landing without action");
                if (index >= 0) require(liftSeen && hungEntitySeen, "Native hanging entity renderer was not observed during own lift");
                if (index >= 0 && motionTrace != null) motionTrace.requireObserved(row);
                quiet();
                require(actor().serverLevel().getEntity(tackle.getUUID()) == null && AnglerLink.of(actor()) == null,
                        "Native tackle/link remained after landing");
                for (var id : fishIds) require(actor().serverLevel().getEntity(id) == null, "Native caught fish entity remained " + id);
                int rods = 0, fish = 0, journals = 0;
                for (int i = 0; i < actor().getInventory().getContainerSize(); i++) {
                    var stack = actor().getInventory().getItem(i); if (stack.isEmpty()) continue;
                    if (ItemStack.isSameItemSameComponents(stack, rod) && stack.getCount() == 1) rods++;
                    else if (ItemStack.isSameItemSameComponents(stack, landed) && stack.getCount() == 1) fish++;
                    else if (ItemStack.matches(stack, item("handson_fishing:angler_journal"))) journals++;
                    else throw new IllegalStateException("Unexpected item before typed fishing retirement " + stack);
                }
                require(rods == 1 && fish == 1 && journals <= 1 && actor().containerMenu.getCarried().isEmpty(), "Fishing output/rod custody differs");
                for (int i = 0; i < actor().getInventory().getContainerSize(); i++)
                    if (!actor().getInventory().getItem(i).isEmpty()) actor().getInventory().setItem(i, ItemStack.EMPTY);
                actor().inventoryMenu.broadcastChanges(); row.addProperty("typedFixtureRetirement", "one exact native rod, one exact full-component landed specimen, and at most one exact native journal grant; native records retained");
                row.addProperty("nativeJournalGrants", journals);
                row.addProperty("status", "pass_native_landing_visual_review_required");
                index++;
            });
            phase = 1; age = 0; return false;
        }
        if (phase == 7) {
            if (++age < 10 || mc.gameMode.getPlayerMode() != priorMode || mc.player.position().distanceToSqr(priorPosition) > 0.1) return false;
            pending = server(() -> {
                emptyActor(); quiet(); verifyPool(); var w = actor().serverLevel();
                for (int x = 20; x <= 24; x++) for (int z = 0; z <= 19; z++) for (int y = 1; y <= 3; y++)
                    w.setBlock(new BlockPos(x, floor + y, z), Blocks.AIR.defaultBlockState(), 2);
                for (int x = 19; x <= 25; x++) for (int z = -4; z <= 20; z++) for (int y = 1; y <= 3; y++)
                    w.setBlock(new BlockPos(x, floor + y, z), Blocks.AIR.defaultBlockState(), 2);
            });
            phase = 8; age = 0; return false;
        }
        if (phase == 8) {
            if (++age < 20) return false;
            pending = server(() -> {
                emptyActor(); quiet(); var w = actor().serverLevel();
                for (int x = 19; x <= 25; x++) for (int z = -4; z <= 20; z++) for (int y = 1; y <= 5; y++) {
                    var p = new BlockPos(x, floor + y, z); require(w.getBlockState(p).isAir() && w.getBlockEntity(p) == null, "Fishing fixture remains " + p);
                }
                require(actor().getHealth() == health, "Fishing reset changed health");
                report.addProperty("nativeReset", "875 admitted cells AIR/BE0, scoped items/tackle0, inventory/cursor0, original position/mode/camera, released use; native fishing records intentionally retained");
            });
            phase = 9; return false;
        }
        if (phase == 9) {
            if (!statisticFailures.isEmpty()) {
                report.addProperty("status", "native_custody_and_reset_pass_statistic_check_failed");
                throw new IllegalStateException("Native vanilla fishing statistic check failed; both journeys and typed reset retained separately");
            }
            report.addProperty("status", "pass_native_cast_fight_lift_landing_needs_visual_review");
            if (motionTrace != null) motionTrace.close(); done = true; return true;
        }
        throw new IllegalStateException("Unknown fishing phase");
    }

    private void selectApproach() throws Exception {
        var counts = new java.util.TreeMap<String, Integer>(); var fits = com.pockyl.handson_fishing.tackle.Catch.class
                .getDeclaredMethod("fits", net.minecraft.world.item.Item.class, net.minecraft.world.entity.player.Player.class); fits.setAccessible(true);
        var rejected = new java.util.TreeMap<String, Integer>(); var examples = new JsonObject();
        row.addProperty("nativeAnglerLevel", AnglerProgress.of(actor()).level());
        row.addProperty("selectionGameTime", actor().serverLevel().getGameTime());
        row.addProperty("selectionDayTime", actor().serverLevel().getDayTime());
        row.addProperty("selectionRaining", actor().serverLevel().isRaining());
        String provider = index == 0 ? "tide" : "starcatcher"; List<ItemStack> roll = List.of(); int draws;
        for (draws = 1; draws <= 4096; draws++) {
            roll = CatchRoll.roll(tackle);
            if (roll.size() != 1 || roll.get(0).getCount() != 1) {
                rejected.merge("nativeDrawNotOneUnit", 1, Integer::sum); continue;
            }
            var stack = roll.get(0); var id = BuiltInRegistries.ITEM.getKey(stack.getItem()); counts.merge(id.toString(), 1, Integer::sum);
            if (index < 0 && id.toString().equals("starcatcher:amethyst_hook")) {
                require(!Catches.isFish(stack.getItem()), "Priority reward must remain a native non-fish");
                break;
            }
            if (index < 0) { rejected.merge("notDeclaredPriorityReward", 1, Integer::sum); continue; }
            if (!id.getNamespace().equals(provider)) { rejected.merge("otherProvider", 1, Integer::sum); continue; }
            boolean fish = Catches.isFish(stack.getItem()), rendered = LiveFish.typeOf(stack.getItem()).isPresent();
            boolean eligible = fish && rendered && Boolean.TRUE.equals(fits.invoke(null, stack.getItem(), actor()));
            if (examples.size() < 32 && !examples.has(id.toString())) {
                var example = new JsonObject(); example.addProperty("nativeFish", fish);
                example.addProperty("nativeLiveType", rendered); example.addProperty("nativeFits", eligible);
                if (fish) {
                    example.addProperty("nativeMinWeight", Catches.minWeight(stack.getItem()));
                    example.addProperty("nativeMaxWeight", Catches.maxWeight(stack.getItem()));
                    example.addProperty("nativeComes", CatchRoll.comes(stack.getItem(), actor()));
                    example.addProperty("nativeTooSmall", CatchRoll.tooSmall(stack.getItem(), actor()));
                }
                examples.add(id.toString(), example);
            }
            if (eligible) break;
            rejected.merge(!fish ? "notNativeFish" : !rendered ? "missingNativeLiveType" : "nativeProgressionRefused", 1, Integer::sum);
        }
        row.addProperty("attemptedDraws", Math.min(draws, 4096));
        row.add("observedEligibleDrawCounts", new com.google.gson.Gson().toJsonTree(counts));
        row.add("nativeSelectionRejections", new com.google.gson.Gson().toJsonTree(rejected));
        row.add("nativeEligibilityExamples", examples);
        require(draws <= 4096, "No eligible native " + provider + " fish in current pool; no biome/level override");
        specimen = roll.get(0);
        if (index >= 0) specimen.set(DataComponents.CUSTOM_NAME, Component.literal("Native handoff witness " + index));
        row.addProperty("eligibleDraws", draws); row.add("observedEligibleDrawCounts", new com.google.gson.Gson().toJsonTree(counts));
        row.addProperty("specimen", specimen.save(actor().registryAccess()).toString()); row.addProperty("kind", BuiltInRegistries.ITEM.getKey(specimen.getItem()).toString());
        row.addProperty("biome", actor().serverLevel().getBiome(tackle.blockPosition()).unwrapKey().orElseThrow().location().toString());
        beforeLanding = ledger(); row.add("beforeApproach", beforeLanding); returns = 0; nativeTackleId = tackle.getId();
        if (motionTrace != null && index >= 0) motionTrace.journey(nativeTackleId, row);
        row.addProperty("nativeFishTag", specimen.is(net.minecraft.tags.ItemTags.FISHES));
        tackle.onLine().somethingComes(roll, false);
    }
    private ItemStack validateLanding() {
        var after = ledger();
        row.add("afterLanding", after);
        var inventory = new JsonArray();
        for (int i = 0; i < actor().getInventory().getContainerSize(); i++) {
            var stack = actor().getInventory().getItem(i); if (stack.isEmpty()) continue;
            var entry = new JsonObject(); entry.addProperty("slot", i); entry.addProperty("stack", stack.save(actor().registryAccess()).toString()); inventory.add(entry);
        }
        row.add("inventoryAfterLanding", inventory);
        require(after.get("bait").getAsInt() == beforeLanding.get("bait").getAsInt() - 1, "Fishing bait not consumed once");
        int vanillaDelta = specimen.is(net.minecraft.tags.ItemTags.FISHES) ? 1 : 0;
        row.addProperty("expectedNativeVanillaFishStatDelta", vanillaDelta);
        var check = new JsonObject(); check.addProperty("expectedDelta", vanillaDelta);
        int actualDelta = after.get("vanillaFishCaught").getAsInt() - beforeLanding.get("vanillaFishCaught").getAsInt();
        check.addProperty("actualDelta", actualDelta); check.addProperty("status", actualDelta == vanillaDelta ? "pass" : "fail");
        row.add("nativeVanillaStatisticCheck", check); report.add("nativeStatisticAwards", FishingStatWitness.snapshot());
        if (actualDelta != vanillaDelta) { var failure = check.deepCopy(); failure.addProperty("ordinal", index); statisticFailures.add(failure); }
        if (design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.FISHING_TEAM_CATCHES)) {
            var shares = FishingStatWitness.handoffs().asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .filter(r -> r.get("boundary").getAsString().equals("native_FTBTeams_awardToTeam")).toList();
            require(!shares.isEmpty(), "No original team-sharing boundary observed");
            var share = shares.getLast();
            require(share.get("sharingEnabled").getAsBoolean() && share.get("nativeTeamPresent").getAsBoolean()
                    && share.get("returned").getAsBoolean(), "Native sharing control was not active");
            require(share.getAsJsonArray("nativeMembers").asList().stream().map(com.google.gson.JsonElement::getAsJsonObject)
                    .anyMatch(member -> member.get("sameCatcher").getAsBoolean() && member.get("online").getAsBoolean()),
                    "Original team must contain the online catcher for the self-exclusion control");
            require(share.get("beforeFishCaught").getAsInt() == share.get("afterFishCaught").getAsInt(),
                    "Original team-sharing helper awarded the catcher again");
            row.add("nativeTeamSelfExclusionControl", share.deepCopy());
        }
        for (String key : List.of("hofCatches", "hofSpeciesCount", "starcatcherTotal")) {
            int delta = index < 0 && !key.equals("starcatcherTotal") ? 0 : 1;
            require(after.get(key).getAsInt() == beforeLanding.get(key).getAsInt() + delta, "Fishing ledger delta differs: " + key);
        }
        ItemStack found = ItemStack.EMPTY; int count = 0;
        for (var stack : actor().getInventory().items) if (stack.is(specimen.getItem())) { count += stack.getCount(); found = stack; }
        require(count == 1 && found.getHoverName().equals(specimen.getHoverName()), "Fishing specimen lost/duplicated/name changed");
        if (index >= 0) require(Catches.weight(found) > 0 && StarcatcherBridge.hasCaughtInfo(found), "Fishing native weight/collection missing");
        else require(ItemStack.isSameItemSameComponents(found, specimen), "Native quest reward components changed");
        return found.copy();
    }
    private JsonObject ledger() {
        var a = actor(); var row = new JsonObject(); var p = AnglerProgress.of(a);
        row.addProperty("bait", RodTackle.bait(rod).getCount()); row.addProperty("vanillaFishCaught", a.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT)));
        row.addProperty("hofCatches", p.catches()); var record = p.record(specimen.getItem());
        row.addProperty("hofSpeciesCount", record == null ? 0 : record.count()); row.addProperty("hofXp", p.xp());
        row.addProperty("starcatcherTotal", com.wdiscute.starcatcher.data.attachments.FishingGuideAttachment.getFishesCaught(a).values().stream().mapToInt(e -> e.count()).sum());
        return row;
    }
    private void state() {
        String state = tackle.state().name();
        if (!state.equals(lastState)) { var r = new JsonObject(); r.addProperty("state", state); r.addProperty("tick", tackle.tickCount); nativeStates.add(r); lastState = state; }
    }
    private void observeClient() throws Exception {
        var t = AnglerLink.of(mc.player); if (t == null || t.state() != TackleState.LIFT) return;
        require(clientSamples.size() < 160, "Fishing lift observation exceeds bound"); liftSeen = true;
        var u = Class.forName("com.pockyl.handson_fishing.client.rod.Unhook"); var h = Class.forName("com.pockyl.handson_fishing.client.rod.HungFish");
        var r = new JsonObject(); r.addProperty("clientTick", mc.level.getGameTime()); r.addProperty("tackleId", t.getId()); r.addProperty("tackleTick", t.tickCount);
        float progress = (Float) u.getMethod("progress", TackleEntity.class, float.class).invoke(null, t, 0f);
        r.addProperty("unhookProgress", progress); r.addProperty("nativeTackleMatches", t.getId() == nativeTackleId);
        for (String key : List.of("fishX", "fishY", "fishSeen", "gripX", "gripY", "gripSeen", "held", "tookAt")) {
            var f = u.getDeclaredField(key); f.setAccessible(true); r.addProperty(key, String.valueOf(f.get(null)));
        }
        var f = h.getDeclaredField("FISH"); f.setAccessible(true); var fish = ((Map<?, ?>) f.get(null)).get(t.getId());
        if (fish instanceof net.minecraft.world.entity.Entity e) {
            hungEntitySeen = true; r.addProperty("nativeHungEntity", BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
            r.addProperty("nativeHungTick", e.tickCount); r.addProperty("nativeHungYaw", e.getYRot()); r.addProperty("nativeHungPitch", e.getXRot());
            r.addProperty("renderer", mc.getEntityRenderDispatcher().getRenderer(e).getClass().getName());
        }
        require(Float.isFinite(progress), "Nonfinite native unhook progress");
        clientSamples.add(r); int bin = progress < 0 ? 0 : 1 + Math.min(3, (int) (progress * 4));
        if (motionTrace != null && progress < 0) {
            int liftAge = com.pockyl.handson_fishing.client.tackle.TackleView.of(t).liftAge();
            bin = -1 - Math.min(4, liftAge / 10);
        }
        if (motionTrace != null) {
            String trigger = motionTrace.pollCapture();
            if (trigger != null && captureCount < 10) capture("motion-" + trigger);
        }
        if (bin != lastVisualBin && captureCount < (motionTrace == null ? 8 : 10)) { capture("lift-" + captureCount); lastVisualBin = bin; }
    }
    private void capture(String name) throws Exception {
        try (var image = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = image.getWidth(), h = image.getHeight(); require(w > 0 && h > 0 && w <= 4096 && h <= 4096, "Fishing frame bound");
            var small = new java.awt.image.BufferedImage(640, Math.max(1, h * 640 / w), java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < small.getHeight(); y++) for (int x = 0; x < 640; x++) {
                int c = image.getPixelRGBA(x * w / 640, y * h / small.getHeight()); small.setRGB(x, y, (c & 0xff00ff00) | ((c & 255) << 16) | ((c >>> 16) & 255));
            }
            var bytes = new java.io.ByteArrayOutputStream(); require(javax.imageio.ImageIO.write(small, "jpg", bytes) && bytes.size() < 128 * 1024, "Fishing compact image bound");
            String file = "fishing-" + index + "-" + name + ".jpg";
            java.nio.file.Files.write(output.resolve(file), bytes.toByteArray(), java.nio.file.StandardOpenOption.CREATE_NEW);
            var r = new JsonObject(); r.addProperty("file", file); r.addProperty("clientTick", mc.level.getGameTime());
            r.addProperty("captureBoundary", "Client Post tick reads prior completed framebuffer; discovery only, no same-frame transform equality"); frames.add(r); captureCount++;
        }
    }
    void releaseInputs() { mc.options.keyUse.setDown(false); }
    void closeObserver() { releaseInputs(); if (motionTrace != null) motionTrace.close(); }
    private void recover93() throws Exception {
        int ordinal = recovery.get("sourceOrdinal").getAsInt();
        String sourceId = switch (ordinal) {
            case 85 -> "1f8f57b71045925bab311c3742442a01";
            case 86 -> "311e23f5e6cc4dfb3fb7dd258e12e752";
            case 94 -> "2695bad757712578ee21f17330df65c0";
            case 95 -> "fce49aed4da4cc453d25f1635496fdba";
            default -> throw new IllegalStateException("Unqualified fishing recovery source ordinal");
        };
        require(recovery.get("sessionId").getAsString().equals(sourceId), "Wrong fishing recovery source session");
        var source = output.getParent().resolve(String.format(java.util.Locale.ROOT, "%04d", ordinal));
        for (String name : List.of("animation-review-result.json", "native-result.json", "run-result.json")) {
            var file = source.resolve(name);
            require(java.nio.file.Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS), "Missing original fishing recovery evidence");
            var sha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(file)));
            require(sha.equals(recovery.getAsJsonObject("sourceHashes").get(name).getAsString()), "Fishing recovery source hash differs " + name);
        }
        if (ordinal == 94 || ordinal == 95) {
            var original = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(source.resolve("animation-review-result.json"))).getAsJsonObject();
            var fishing = original.getAsJsonObject("fishingHandoff");
            require(original.get("status").getAsString().equals("FAIL")
                    && original.get("failure").getAsString().contains("No eligible native tide fish in current pool; no biome/level override")
                    && fishing.getAsJsonArray("journeys").size() == 1
                    && !fishing.getAsJsonArray("journeys").get(0).getAsJsonObject().has("specimen")
                    && fishing.getAsJsonArray("nativeStatisticAwards").isEmpty()
                    && fishing.getAsJsonArray("nativeCountedHandoffs").isEmpty(),
                    "Original102 is not the declared pre-landing eligibility refusal");
        }
        var p = actor();
        require(p.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a") && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL,
                "Fishing recovery actor/mode differs");
        require(p.position().distanceToSqr(new Vec3(22.5, floor + 4, -2.5)) < .01 && p.getHealth() == 20 && p.getFoodData().getFoodLevel() == 20
                && p.getInventory().selected == 0 && p.containerMenu == p.inventoryMenu && p.containerMenu.getCarried().isEmpty(), "Fishing recovery actor baseline differs");
        var expected = net.minecraft.nbt.TagParser.parseTag("{Inventory:" + recovery.get("inventorySnbt").getAsString() + "}").getList("Inventory", 10);
        require(expected.equals(p.getInventory().save(new net.minecraft.nbt.ListTag())), "Fishing recovery full typed inventory differs");
        require(net.minecraft.nbt.TagParser.parseTag(recovery.get("hofDataSnbt").getAsString()).equals(AnglerProgress.of(p).data()), "Fishing recovery native record differs");
        verifyPool(); quiet(); require(AnglerLink.of(p) == null, "Fishing recovery has active native tackle link");
        var w = p.serverLevel(); var pad = new BlockPos(0, floor, 8);
        require(w.getBlockState(pad).is(Blocks.STONE) && w.getBlockState(pad.above()).isAir() && w.getBlockState(pad.above(2)).isAir(), "Fishing neutral recovery pad unavailable");
        // All guards complete before retiring only the exact observed fixture inventory.
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (!p.getInventory().getItem(i).isEmpty()) p.getInventory().setItem(i, ItemStack.EMPTY);
        p.inventoryMenu.broadcastChanges(); p.connection.teleport(.5, floor + 1, 8.65, 0, 0); p.setGameMode(GameType.CREATIVE);
        for (int x = 20; x <= 24; x++) for (int z = 0; z <= 19; z++) for (int y = 1; y <= 3; y++)
            w.setBlock(new BlockPos(x, floor + y, z), Blocks.AIR.defaultBlockState(), 2);
        for (int x = 19; x <= 25; x++) for (int z = -4; z <= 20; z++) for (int y = 1; y <= 3; y++)
            w.setBlock(new BlockPos(x, floor + y, z), Blocks.AIR.defaultBlockState(), 2);
        var result = new JsonObject(); result.addProperty("status", "exact_failed_fixture_retired"); result.addProperty("sourceOrdinal", ordinal);
        result.addProperty("scope", "Full typed inventory/health/food/position/mode/native records, original session/hashes and all pool cells guarded before any mutation; native records retained. Declared neutral Creative floor baseline, not unmeasured prior camera restoration or gameplay recovery.");
        report.add("recovery93", result);
    }
    private BlockState expected(int x, int z) { return (z < 0 || z == 20 || x == 19 || x == 25 ? Blocks.STONE : Blocks.WATER).defaultBlockState(); }
    private void verifyPool() {
        var w = actor().serverLevel();
        for (int x = 19; x <= 25; x++) for (int z = -4; z <= 20; z++) {
            var base = new BlockPos(x, floor, z);
            require(w.getBlockState(base).is(Blocks.STONE) && w.getBlockEntity(base) == null, "Fishing floor changed " + base);
            for (int y = 1; y <= 5; y++) {
                var p = base.above(y); var expected = y <= 3 ? expected(x, z) : Blocks.AIR.defaultBlockState();
                require(w.getBlockState(p).equals(expected) && w.getBlockEntity(p) == null, "Fishing fixture changed " + p);
            }
        }
    }
    private ServerPlayer actor() { var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); require(p != null && p.isAlive(), "Missing living fishing actor"); return p; }
    private void emptyActor() {
        var p = actor(); require(p.containerMenu == p.inventoryMenu && p.containerMenu.getCarried().isEmpty(), "Fishing cursor/menu custody");
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) require(p.getInventory().getItem(i).isEmpty(), "Fishing requires empty inventory");
    }
    private void quiet() {
        var w = actor().serverLevel(); require(w.getEntitiesOfClass(ItemEntity.class, area).isEmpty()
                && w.getEntitiesOfClass(TackleEntity.class, area).isEmpty(), "Fishing corridor contains items/tackle");
    }
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task) {
        return CompletableFuture.runAsync(() -> { try { access.check(); task.check(); } catch (Exception e) { throw new IllegalStateException(e); } }, mc.getSingleplayerServer());
    }
    private static ItemStack item(String id) { var s = new ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id))); require(!s.isEmpty(), "Missing native item " + id); return s; }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
