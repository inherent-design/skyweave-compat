package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge;
import com.pockyl.handson_fishing.compat.tide.TideBridge;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import com.wdiscute.starcatcher.data.attachments.FishingGuideAttachment;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Opt-in observer: native cast and fight/landing, with one eligible rolled catch arranged to arrive. */
final class ClientFishingLandingProbe {
    private boolean opened, requested, finished;
    private volatile JsonObject result;
    private volatile UUID playerId;
    private final JsonObject proof = new JsonObject();
    private final JsonArray cases = new JsonArray();
    private final List<String> targets = List.of("tide:bluegill", "starcatcher:bluegigi");
    private int clientTicks, stage, age, index, cooldown, approachReturns, stableStopTicks;
    private TackleEntity tackle;
    private ItemStack rod, specimen;
    private JsonObject row;
    private JsonArray states;
    private String lastState = "";
    private int fishStat, catches, bait, guideCount, speciesCount, tideCount;

    ClientFishingLandingProbe() {
        NeoForge.EVENT_BUS.addListener(this::clientTick);
        NeoForge.EVENT_BUS.addListener(this::serverTick);
    }

    private void clientTick(ClientTickEvent.Post ignored) {
        if (finished) return;
        var mc = Minecraft.getInstance();
        if (++clientTicks > 6000) throw new IllegalStateException("Fishing landing fixture timed out");
        if (!opened && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
            opened = true;
            if (Boolean.getBoolean("skyweave_compat.probe.fishingLanding.reopen")) {
                require(Files.isRegularFile(mc.gameDirectory.toPath().resolve("fishing-state-expected.json"))
                                && Files.isRegularFile(mc.gameDirectory.toPath().resolve("saves/fishing-landing-review/level.dat")),
                        "Expected a closed owned fishing snapshot and exact expected state");
                mc.createWorldOpenFlows().openWorld("fishing-landing-review",
                        () -> fail(new IllegalStateException("Owned fishing reopen was cancelled")));
                return;
            }
            var rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, null);
            mc.createWorldOpenFlows().createFreshLevel("fishing-landing-review", new net.minecraft.world.level.LevelSettings(
                    "Fishing landing review", net.minecraft.world.level.GameType.SURVIVAL, false,
                    net.minecraft.world.Difficulty.PEACEFUL, true, rules, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                    new net.minecraft.world.level.levelgen.WorldOptions(42, false, false),
                    registries -> registries.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                            .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
        }
        if (!requested && mc.player != null && mc.getSingleplayerServer() != null && mc.getOverlay() == null) {
            requested = true;
            var id = mc.player.getUUID();
            mc.getSingleplayerServer().execute(() -> {
                try {
                    if (Boolean.getBoolean("skyweave_compat.probe.fishingLanding.reopen")) {
                        stage = 5;
                        playerId = id;
                        return;
                    }
                    setup(mc.getSingleplayerServer().getPlayerList().getPlayer(id));
                    playerId = id;
                } catch (Throwable failure) { fail(failure); }
            });
        }
        if (result != null) {
            finished = true;
            try { Files.writeString(mc.gameDirectory.toPath().resolve("fishing-landing-review.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(result)); }
            catch (java.io.IOException failure) { throw new IllegalStateException(failure); }
            mc.stop();
        }
    }

    private void setup(ServerPlayer player) {
        var level = player.serverLevel();
        int x = (player.blockPosition().getX() >> 4) * 16 + 8;
        int z = (player.blockPosition().getZ() >> 4) * 16 + 8;
        for (int dx = -12; dx <= 12; dx++) for (int dz = -8; dz <= 24; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, 99, z + dz), Blocks.STONE.defaultBlockState());
            for (int y = 100; y <= 102; y++) level.setBlockAndUpdate(new BlockPos(x + dx, y, z + dz),
                    (dz < 0 ? Blocks.STONE : Blocks.WATER).defaultBlockState());
        }
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withPermission(4),
                "fillbiome " + (x - 12) + " 96 " + (z - 8) + " " + (x + 12) + " 108 " + (z + 24) + " minecraft:river");
        level.setDayTime(6000);
        level.setWeatherParameters(6000, 0, false, false);
        player.getInventory().clearContent();
        rod = item("handson_fishing:rod");
        RodData.setReel(rod, item("handson_fishing:wooden_reel"));
        var slots = RodTackle.slots(rod);
        slots.setStackInSlot(RodTackle.HOOK, item("handson_fishing:iron_hook"));
        slots.setStackInSlot(RodTackle.LINE, new ItemStack(Items.STRING));
        slots.setStackInSlot(RodTackle.BOBBER, item("handson_fishing:cork_float"));
        slots.setStackInSlot(RodTackle.BAIT, new ItemStack(Items.BREAD, 32));
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        player.teleportTo(x + .5, 103, z - 2.5);
        player.setYRot(0);
        player.setXRot(25);
        proof.addProperty("scope", "Original server rod use, native cast/flight and ticking bite/fight/lift/landing; one unchanged eligible roll arranged to arrive. Integrated server, not TCP, hardware input, natural bite timing, balance or saved-state acceptance.");
        proof.add("cases", cases);
        if (Boolean.getBoolean("skyweave_compat.probe.fishingLanding.packPolicy")) {
            var policy = new JsonObject();
            policy.addProperty("starcatcherMinigame", com.wdiscute.starcatcher.SCConfig.ENABLE_MINIGAME.get());
            policy.addProperty("starcatcherGuideGrant", com.wdiscute.starcatcher.SCConfig.GIVE_GUIDE.get());
            policy.addProperty("starcatcherRodGrant", com.wdiscute.starcatcher.SCConfig.GIVE_ROD.get());
            policy.addProperty("tideRodOverride", com.li64.tide.Tide.SERVER_CONFIG.general.overrideVanillaRod);
            policy.addProperty("tideMinigame", com.li64.tide.Tide.SERVER_CONFIG.minigame.doMinigame);
            policy.addProperty("tideForeignMinigames", com.li64.tide.Tide.SERVER_CONFIG.minigame.useThirdPartyMinigames);
            policy.addProperty("tideJournalGrant", com.li64.tide.Tide.SERVER_CONFIG.journal.giveJournal);
            policy.addProperty("tideDiscoveryToasts", com.li64.tide.Tide.SERVER_CONFIG.journal.showToasts);
            proof.add("loadedPackPolicy", policy);
            require(policy.entrySet().stream().noneMatch(entry -> entry.getValue().getAsBoolean()),
                    "Authored native fishing policy was not loaded: " + policy);
            require(com.pockyl.handson_fishing.Config.trophyWeights() && com.pockyl.handson_fishing.Config.loseFish()
                            && com.pockyl.handson_fishing.Config.fishLife(), "Native HOF gameplay was weakened");
            require(com.wdiscute.starcatcher.SCConfig.ALLOW_GUIDE_KEYBIND.get()
                            && com.wdiscute.starcatcher.SCConfig.SAVE_DATA_TO_ITEMS.get()
                            && com.wdiscute.starcatcher.SCConfig.ENABLE_FTB_TEAM_SHARING.get(),
                    "Native collection access/components/sharing were disabled");
        }
    }

    private void serverTick(ServerTickEvent.Post event) {
        if (playerId == null || result != null) return;
        var player = event.getServer().getPlayerList().getPlayer(playerId);
        try {
            require(player != null, "Fixture player left");
            if (stage == 5) {
                if (++age < 30) return;
                require(age < 1200, "Fresh reader never reached native chunk-save readiness");
                var readiness = stopReadiness(event.getServer());
                if (age % 20 == 0) {
                    if (!proof.has("stopReadiness")) proof.add("stopReadiness", new JsonArray());
                    proof.getAsJsonArray("stopReadiness").add(readiness);
                }
                if (readiness.get("notReady").getAsInt() != 0) { stableStopTicks = 0; return; }
                if (++stableStopTicks < 20) return;
                var observed = savedState(player);
                var expected = com.google.gson.JsonParser.parseString(Files.readString(
                        Minecraft.getInstance().gameDirectory.toPath().resolve("fishing-state-expected.json")));
                proof.add("expected", expected);
                proof.add("observed", observed);
                proof.addProperty("scope", "Original saved world/player reopened in a fresh JVM; thirty server ticks, exact fish/rod inventory components, native HOF/Starcatcher/Tide records and vanilla fish statistic. No replayed landing or migrated component values.");
                require(expected.equals(observed), "Fresh native fishing state differs from closed writer state");
                proof.addProperty("status", "PASS");
                result = proof;
                return;
            }
            if (cooldown > 0) { cooldown--; return; }
            if (stage == 0) start(player);
            age++;
            require(age < 1800, "Native catch did not land within 1800 ticks: " + row);
            if (tackle != null && !tackle.isRemoved()) {
                String state = tackle.state().name();
                if (!lastState.equals(state)) {
                    states.add(state + "@" + age);
                    lastState = state;
                }
            }
            if (stage == 1) {
                if (age == 8) player.releaseUsingItem();
                if (tackle.state() == TackleState.WAIT && tackle.onWater()) approach(player);
                else require(!tackle.isRemoved(), "Native cast ended before reaching water");
            } else if (stage == 2) {
                if (tackle.state() == TackleState.WAIT) {
                    // A shy pre-hook departure is not a landing or a new roll of
                    // this specimen. Arrange another approach through the same
                    // public provider entry, retaining every native gate.
                    row.addProperty("preHookReturns", ++approachReturns);
                    require(approachReturns <= 3, "Selected specimen declined three approaches");
                    tackle.onLine().somethingComes(List.of(specimen), false);
                    return;
                }
                if (tackle.state().biting()) {
                    rod.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
                    if (tackle.state() == TackleState.FIGHT) {
                        stage = 3;
                        row.addProperty("hookWeightPounds", tackle.fishWeight());
                        row.addProperty("hookScale", tackle.fishScale());
                    }
                }
            } else if (stage == 3) {
                if (tackle.isRemoved()) finishCatch(player);
                else {
                    require(tackle.state() == TackleState.FIGHT || tackle.state() == TackleState.LIFT,
                            "Native fish escaped or returned to wait: " + tackle.state());
                    if (tackle.state() == TackleState.FIGHT) {
                        // Follow the native pumping/sweep controls rather than grinding
                        // against the slipping drag. No fight or tackle fields are set.
                        if (age % 4 == 0 && !tackle.locked())
                            rod.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
                        player.setYRot(player.getYRot() - tackle.sidePull() * 4);
                        if (age % 100 == 0) {
                            var sample = new JsonObject();
                            var fight = tackle.onLine().fight();
                            sample.addProperty("age", age);
                            sample.addProperty("tackle", tackle.position().toString());
                            sample.addProperty("fish", tackle.onLine().catchAt().toString());
                            sample.addProperty("player", player.position().toString());
                            sample.addProperty("reeling", tackle.reeling());
                            sample.addProperty("locked", tackle.locked());
                            sample.addProperty("stamina", fight.stamina());
                            sample.addProperty("tension", tackle.tension());
                            row.getAsJsonArray("fightSamples").add(sample);
                        }
                    }
                }
            } else if (stage == 4 && age >= 30) {
                var after = snapshot(player);
                require(after.toString().equals(row.getAsJsonObject("afterLanding").toString()),
                        "Native ledgers/custody changed after original landing without another action");
                row.addProperty("settledThirtyTicks", true);
                index++;
                if (index == targets.size()) {
                    if (Boolean.getBoolean("skyweave_compat.probe.fishingLanding.capture")) {
                        var state = savedState(player);
                        proof.add("stateBeforeNormalStop", state);
                        Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("fishing-state-expected.json"),
                                new GsonBuilder().setPrettyPrinting().create().toJson(state));
                    }
                    proof.addProperty("status", "PASS");
                    result = proof;
                } else { stage = 0; cooldown = 10; }
            }
        } catch (Throwable failure) { fail(failure); }
    }

    private void start(ServerPlayer player) {
        age = 0;
        approachReturns = 0;
        lastState = "";
        states = new JsonArray();
        row = new JsonObject();
        row.addProperty("target", targets.get(index));
        row.add("states", states);
        row.add("fightSamples", new JsonArray());
        cases.add(row);
        row.add("beforeCast", snapshot(player));
        player.setYRot(0);
        player.setXRot(25);
        rod.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
        tackle = AnglerLink.of(player);
        require(tackle != null && tackle.state() == TackleState.WIND_UP, "Original rod use did not begin native cast");
        stage = 1;
    }

    private void approach(ServerPlayer player) {
        List<ItemStack> roll = List.of();
        var counts = new java.util.TreeMap<String, Integer>();
        int draws;
        for (draws = 1; draws <= 4096; draws++) {
            roll = CatchRoll.roll(tackle);
            if (!roll.isEmpty()) counts.merge(BuiltInRegistries.ITEM.getKey(roll.get(0).getItem()).toString(), 1, Integer::sum);
            if (!roll.isEmpty() && BuiltInRegistries.ITEM.getKey(roll.get(0).getItem()).toString().equals(targets.get(index))) break;
        }
        row.add("eligibleDrawCounts", new com.google.gson.Gson().toJsonTree(counts));
        row.addProperty("tackleAtDraw", tackle.position().toString());
        row.addProperty("biomeAtDraw", player.serverLevel().getBiome(tackle.blockPosition()).unwrapKey().orElseThrow().location().toString());
        require(draws <= 4096, "Target absent from original eligible catch draws");
        specimen = roll.get(0);
        require(roll.size() == 1 && specimen.getCount() == 1, "Unexpected native sample quantity");
        specimen.set(DataComponents.CUSTOM_NAME, Component.literal("Landing witness " + targets.get(index)));
        row.addProperty("eligibleDraws", draws);
        row.addProperty("factorySpecimen", specimen.save(player.registryAccess()).toString());
        var before = snapshot(player);
        fishStat = before.get("vanillaFishCaught").getAsInt();
        catches = before.get("hofCatches").getAsInt();
        bait = before.get("bait").getAsInt();
        guideCount = before.get("starcatcherTotal").getAsInt();
        speciesCount = before.get("hofSpeciesCount").getAsInt();
        tideCount = before.get("tideSpeciesCount").getAsInt();
        row.add("beforeApproach", before);
        tackle.onLine().somethingComes(roll, false);
        stage = 2;
    }

    private void finishCatch(ServerPlayer player) {
        var after = snapshot(player);
        row.add("afterLanding", after);
        require(after.get("bait").getAsInt() == bait - 1, "Bait not consumed exactly once");
        require(after.get("hofCatches").getAsInt() == catches + 1, "HOF catch not recorded exactly once");
        require(after.get("hofSpeciesCount").getAsInt() == speciesCount + 1, "HOF species not recorded exactly once");
        require(after.get("vanillaFishCaught").getAsInt() == fishStat + 1, "Vanilla fish statistic not awarded exactly once");
        require(after.get("starcatcherTotal").getAsInt() == guideCount + 1, "Starcatcher catch not recorded exactly once");
        var kind = specimen.getItem();
        ItemStack landed = ItemStack.EMPTY;
        int count = 0;
        for (var stack : player.getInventory().items) if (stack.is(kind)) { landed = stack; count += stack.getCount(); }
        require(count == 1, "Native landed specimen missing or duplicated");
        require(landed.getHoverName().equals(specimen.getHoverName()), "Specimen witness component lost");
        require(Catches.weight(landed) > 0 && StarcatcherBridge.hasCaughtInfo(landed), "Native weight/collection components missing");
        require(StarcatcherBridge.inGuide(player, kind), "Native Starcatcher guide omitted catch");
        if (targets.get(index).startsWith("tide:")) {
            require(TideBridge.inJournal(player, kind), "Native Tide journal omitted catch");
            require(after.get("tideSpeciesCount").getAsInt() == tideCount + 1, "Tide catch not recorded exactly once");
        }
        row.addProperty("landedSpecimen", landed.save(player.registryAccess()).toString());
        row.addProperty("landedWeightPounds", Catches.weight(landed));
        row.addProperty("landedStarcatcherGrams", StarcatcherBridge.gramsOn(landed));
        row.addProperty("landedTideCentimetres", TideBridge.lengthOn(landed));
        row.addProperty("status", "PASS");
        stage = 4;
        age = 0;
    }

    private JsonObject snapshot(ServerPlayer player) {
        var data = new JsonObject();
        var progress = AnglerProgress.of(player);
        data.addProperty("bait", RodTackle.bait(rod).getCount());
        data.addProperty("vanillaFishCaught", player.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT)));
        data.addProperty("hofCatches", progress.catches());
        var kind = BuiltInRegistries.ITEM.get(ResourceLocation.parse(targets.get(index)));
        var record = progress.record(kind);
        data.addProperty("hofSpeciesCount", record == null ? 0 : record.count());
        data.addProperty("tideSpeciesCount", tideCount(player, kind));
        data.addProperty("hofXp", progress.xp());
        data.addProperty("starcatcherTotal", FishingGuideAttachment.getFishesCaught(player).values().stream().mapToInt(entry -> entry.count()).sum());
        return data;
    }

    private static JsonObject savedState(ServerPlayer player) {
        var state = new JsonObject();
        state.addProperty("playerUuid", player.getUUID().toString());
        var inventory = new JsonObject();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            if (!stack.isEmpty()) inventory.addProperty(Integer.toString(slot), stack.save(player.registryAccess()).toString());
        }
        state.add("inventory", inventory);
        state.addProperty("cursor", player.containerMenu.getCarried().isEmpty()
                ? "empty" : player.containerMenu.getCarried().save(player.registryAccess()).toString());
        state.addProperty("hofRecord", AnglerProgress.of(player).data().toString());
        var collection = new java.util.TreeMap<String, String>();
        FishingGuideAttachment.getFishesCaught(player).forEach((id, counter) -> collection.put(id.toString(), counter.toString()));
        state.add("starcatcherRecords", new com.google.gson.Gson().toJsonTree(collection));
        state.addProperty("tideRecord", com.li64.tide.data.player.TidePlayerData.getOrCreate(player).getAsTag().toString());
        state.addProperty("tideBluegillCount", tideCount(player, BuiltInRegistries.ITEM.get(ResourceLocation.parse("tide:bluegill"))));
        state.addProperty("vanillaFishCaught", player.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT)));
        return state;
    }

    private static int tideCount(ServerPlayer player, net.minecraft.world.item.Item kind) {
        return com.li64.tide.data.player.TidePlayerData.getOrCreate(player).getDataFor(kind)
                .flatMap(entry -> entry.stats).map(com.li64.tide.data.player.FishStats::getAmountCaught).orElse(0);
    }

    /** Read-only native state; never cancel generation, alter tickets, or change a save future. */
    private static JsonObject stopReadiness(net.minecraft.server.MinecraftServer server) throws ReflectiveOperationException {
        int holders = 0, notReady = 0, generations = 0;
        for (var level : server.getAllLevels()) {
            var map = level.getChunkSource().chunkMap;
            var unique = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<net.minecraft.server.level.ChunkHolder, Boolean>());
            for (String name : List.of("updatingChunkMap", "pendingUnloads")) {
                var field = net.minecraft.server.level.ChunkMap.class.getDeclaredField(name);
                field.setAccessible(true);
                for (Object holder : ((java.util.Map<?, ?>) field.get(map)).values())
                    unique.add((net.minecraft.server.level.ChunkHolder) holder);
            }
            for (var holder : unique) {
                holders++;
                generations += holder.getGenerationRefCount();
                if (!holder.isReadyForSaving()) notReady++;
            }
        }
        var result = new JsonObject();
        result.addProperty("holders", holders);
        result.addProperty("notReady", notReady);
        result.addProperty("generationReferences", generations);
        return result;
    }

    private void fail(Throwable failure) {
        proof.addProperty("status", "FAIL");
        proof.addProperty("error", failure.toString());
        if (tackle != null) proof.addProperty("lastState", tackle.state().name());
        result = proof;
    }

    private static ItemStack item(String id) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        require(!stack.isEmpty(), "Missing native item: " + id);
        return stack;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
