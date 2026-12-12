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
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import design.inherent.skyweavecompat.fishing.FishRecords;
import design.inherent.skyweavecompat.fishing.FishSpecimen;
import java.nio.file.Path;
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
    private List<String> targets = List.of("tide:bluegill", "starcatcher:bluegigi");
    private final boolean phaseE = Boolean.getBoolean("skyweave_compat.probe.fishingE");
    private JsonObject packet;
    private Path controlRoot;
    private String specimenAtHook;
    private FishSpecimen boundAtHook;
    private int itemCountBefore;
    private FishingCollectionReview collectionReview;
    private boolean finalStateRequested;
    private volatile boolean finalStateReady;
    private net.minecraft.world.level.GameType originalGameMode;
    private volatile float clientYaw = Float.NaN, clientPitch = Float.NaN;
    private int clientTicks, stage, age, index, cooldown, approachReturns, stableStopTicks;
    private TackleEntity tackle;
    private ItemStack rod, specimen;
    private JsonObject row;
    private JsonArray states;
    private String lastState = "";
    private int fishStat, catches, bait, guideCount, speciesCount, tideCount;
    private volatile int liveCaptureId = -1;
    private boolean liveCaptureRequested, liveCaptureStarted;
    private volatile JsonObject liveCapture;
    private net.minecraft.world.entity.animal.AbstractFish modelReviewFish;
    private volatile int modelReviewId = -1;
    private volatile boolean modelReviewCaptured;
    private int modelReviewTicks;
    private volatile JsonObject modelReview;
    private ClientFishingExceptionalProbe.RecaptureSeed recaptureSeed;

    ClientFishingLandingProbe() {
        if (phaseE) {
            try {
                controlRoot = Path.of(System.getProperty("skyweave_compat.probe.fishingE.controlRoot"));
                packet = AnimationPacketIO.read(controlRoot, System.getenv("SKYWEAVE_FISHING_PACKET_REQUEST"));
                require(packet != null, "Phase E requires an admitted bounded packet plan");
                var plan = packet.getAsJsonObject("plan").getAsJsonArray("cases");
                require(!plan.isEmpty() && plan.size() <= 12, "Phase E case budget exceeded");
                var selected = new java.util.ArrayList<String>();
                for (var value : plan) {
                    var row = value.getAsJsonObject();
                    require(List.of("landing", "recapture", "dirty-refusal", "fresh-read", "state-capture", "lifecycle", "release-custody", "reload", "opt-out").contains(row.get("action").getAsString()), "Unknown Phase E action");
                    selected.add(row.get("target").getAsString());
                }
                targets = List.copyOf(selected);
            } catch (Exception failure) { throw new IllegalStateException("Phase E plan admission failed", failure); }
        }
        NeoForge.EVENT_BUS.addListener(this::clientTick);
        NeoForge.EVENT_BUS.addListener(this::serverTick);
    }

    private void clientTick(ClientTickEvent.Post ignored) {
        if (finished) return;
        var mc = Minecraft.getInstance();
        if (modelReviewId >= 0 && !modelReviewCaptured && mc.level != null && ++modelReviewTicks > 15) {
            var entity = mc.level.getEntity(modelReviewId);
            if (entity instanceof com.wdiscute.starcatcher.fishentity.FishEntity fish) {
                var renderer = (com.wdiscute.starcatcher.fishentity.FishRenderer) mc.getEntityRenderDispatcher().getRenderer(fish);
                var visual = new JsonObject();
                visual.addProperty("model", renderer.getModel().getClass().getName());
                var texture = com.wdiscute.starcatcher.shaders.GoldRenderer.getTextureLoc(renderer.getTextureLocation(fish));
                visual.addProperty("texture", texture.toString());
                require(visual.get("model").getAsString().endsWith("MistbackChub") && mc.getResourceManager().getResource(texture).isPresent(),
                        "Actual native SC4 model or resolved texture unavailable: " + visual);
                modelReviewId = -1;
                net.minecraft.client.Screenshot.grab(Path.of(packet.get("sessionDirectory").getAsString()).toFile(),
                        "mistback-native-model.png", mc.getMainRenderTarget(), ignoredMessage -> mc.execute(() -> {
                            visual.addProperty("screenshot", "screenshots/mistback-native-model.png"); modelReview = visual; modelReviewCaptured = true;
                        }));
            }
        }
        if (phaseE && liveCaptureId >= 0 && !liveCaptureStarted && mc.level != null && mc.screen == null) {
            var entity = mc.level.getEntity(liveCaptureId);
            if (entity instanceof com.wdiscute.starcatcher.fishentity.FishEntity fish) {
                require(fish.getFish().is(item("starcatcher:mistback_chub").getItem()), "Client SC renderer has no Mistback Chub BODY item");
                liveCaptureStarted = true;
                var visual = new JsonObject();
                visual.addProperty("entity", entity.getUUID().toString());
                visual.addProperty("body", fish.getFish().save(mc.level.registryAccess()).toString());
                var renderer = mc.getEntityRenderDispatcher().getRenderer(fish);
                visual.addProperty("renderer", renderer.getClass().getName());
                visual.addProperty("texture", renderer.getTextureLocation(fish).toString());
                net.minecraft.client.Screenshot.grab(Path.of(packet.get("sessionDirectory").getAsString()).toFile(),
                        "mistback-live.png", mc.getMainRenderTarget(), ignoredMessage -> mc.execute(() -> {
                            visual.addProperty("screenshot", "screenshots/mistback-live.png"); liveCapture = visual;
                        }));
            }
        }
        if (phaseE && mc.player != null) { clientYaw = mc.player.getYRot(); clientPitch = mc.player.getXRot(); }
        if (++clientTicks > 6000) throw new IllegalStateException("Fishing landing fixture timed out");
        if (!opened && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
            opened = true;
            if (phaseE || Boolean.getBoolean("skyweave_compat.probe.fishingLanding.reopen")) {
                String world = phaseE ? "main-update-review" : "fishing-landing-review";
                if (phaseE && !Boolean.getBoolean("skyweave_compat.probe.fishingLanding.reopen")) {
                    require(Files.isRegularFile(mc.gameDirectory.toPath().resolve("saves/" + world + "/level.dat")), "Shared owned world is missing");
                    mc.createWorldOpenFlows().openWorld(world, () -> fail(new IllegalStateException("Owned E world open cancelled")));
                    return;
                }
                require(Files.isRegularFile(expectedStatePath())
                                && Files.isRegularFile(mc.gameDirectory.toPath().resolve("saves/" + world + "/level.dat")),
                        "Expected a closed owned fishing snapshot and exact expected state");
                mc.createWorldOpenFlows().openWorld(world,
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
            if (phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingE.offReview")
                    && result.get("status").getAsString().equals("PASS")) {
                require(mc.getConnection() != null
                        && !mc.getConnection().hasChannel(design.inherent.skyweavecompat.fishing.FishCatchNotice.TYPE)
                        && !mc.getConnection().hasChannel(design.inherent.skyweavecompat.fishing.FishCollectionPacket.TYPE),
                        "Disabled physical integration still registered catch/collection capabilities");
                result.addProperty("disabledCatchAndCollectionChannelsAbsent", true);
            }
            if (liveCapture != null) result.add("liveMistback", liveCapture.deepCopy());
            if (phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingE.tooltipReview")
                    && result.get("status").getAsString().equals("PASS") && !result.has("tooltipReview")) {
                try { result.add("tooltipReview", FishingTooltipReview.inspect()); }
                catch (Throwable failure) { fail(failure); }
            }
            if (phaseE && result.get("status").getAsString().equals("PASS")
                    && !Boolean.getBoolean("skyweave_compat.probe.fishingLanding.reopen")) {
                try {
                    if (collectionReview == null) {
                        var ui = new JsonObject(); result.add("collectionUi", ui);
                        var last = result.getAsJsonArray("cases").get(result.getAsJsonArray("cases").size() - 1).getAsJsonObject();
                        collectionReview = new FishingCollectionReview(Path.of(packet.get("sessionDirectory").getAsString()), ui,
                                last.get("exactRecords").getAsString(), last.get("canonicalSnapshot").getAsString());
                    }
                    if (!finalStateRequested) {
                        if (!collectionReview.tick()) return;
                        finalStateRequested = true;
                        mc.getSingleplayerServer().execute(() -> {
                            try {
                                var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(playerId);
                                restoreMode(actor);
                                var last = result.getAsJsonArray("cases").get(result.getAsJsonArray("cases").size() - 1).getAsJsonObject();
                                require(actor.getPersistentData().getCompound(FishRecords.KEY).toString().equals(last.get("exactRecords").getAsString()),
                                        "Read-only collection route mutated exact record state");
                                var post = packet.getAsJsonObject("plan").getAsJsonArray("postLandingChecks");
                                if (post != null) {
                                    require(post.size() <= 2, "Post-landing native control budget exceeded");
                                    for (var check : post) switch (check.getAsString()) {
                                        case "lifecycle" -> {
                                            var detail = new JsonObject(); result.add("postLandingLifecycle", detail);
                                            ClientFishingExceptionalProbe.phaseE(actor, rod, detail);
                                        }
                                        case "release-custody" -> {
                                            var detail = new JsonObject(); result.add("postLandingRelease", detail);
                                            ClientFishingExceptionalProbe.phaseERelease(actor, detail);
                                        }
                                        default -> throw new IllegalStateException("Unknown post-landing native control");
                                    }
                                    require(actor.getPersistentData().getCompound(FishRecords.KEY).toString().equals(last.get("exactRecords").getAsString()),
                                            "Arranged native service controls fabricated exact delivered-fish records");
                                }
                                var state = savedState(actor);
                                Files.writeString(expectedStatePath(), new GsonBuilder().setPrettyPrinting().create().toJson(state), java.nio.file.StandardOpenOption.CREATE_NEW);
                                result.add("stateBeforeNormalStop", state); finalStateReady = true;
                            } catch (Throwable failure) { fail(failure); finalStateReady = true; }
                        });
                        return;
                    }
                    if (!finalStateReady) return;
                } catch (Throwable failure) { if (collectionReview != null) collectionReview.restore(); fail(failure); }
            }
            finished = true;
            try {
                if (phaseE) {
                    var planned = packet.getAsJsonObject("plan").getAsJsonArray("cases");
                    var published = result.has("cases") ? result.getAsJsonArray("cases") : cases.deepCopy();
                    result.add("cases", published);
                    for (int i = 0; i < published.size(); i++) if (!published.get(i).getAsJsonObject().has("status"))
                        published.get(i).getAsJsonObject().addProperty("status", "FAIL");
                    for (int i = published.size(); i < planned.size(); i++) {
                        var pending = new JsonObject(); pending.add("id", planned.get(i).getAsJsonObject().get("id"));
                        pending.addProperty("ordinal", i); pending.addProperty("status", "not_run"); pending.addProperty("actionStarted", false); published.add(pending);
                    }
                    AnimationPacketIO.write(controlRoot, Path.of(packet.get("sessionDirectory").getAsString()), packet, published,
                            result.get("status").getAsString().equals("PASS") ? null : new IllegalStateException(result.toString()));
                }
                Files.writeString(mc.gameDirectory.toPath().resolve("fishing-landing-review.json"),
                        new GsonBuilder().setPrettyPrinting().create().toJson(result));
            }
            catch (Exception failure) { throw new IllegalStateException(failure); }
            mc.stop();
        }
    }

    private void setup(ServerPlayer player) {
        var level = player.serverLevel();
        if (phaseE) {
            originalGameMode = player.gameMode.getGameModeForPlayer();
            proof.addProperty("originalFixtureGameMode", originalGameMode.getName());
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            require(!player.getAbilities().instabuild, "Survival actor setup was not applied");
        }
        int x = phaseE ? 1032 : (player.blockPosition().getX() >> 4) * 16 + 8;
        int z = phaseE ? 1032 : (player.blockPosition().getZ() >> 4) * 16 + 8;
        for (int dx = -12; dx <= 12; dx++) for (int dz = -8; dz <= 24; dz++) {
            level.setBlockAndUpdate(new BlockPos(x + dx, 99, z + dz), Blocks.STONE.defaultBlockState());
            for (int y = 100; y <= 102; y++) level.setBlockAndUpdate(new BlockPos(x + dx, y, z + dz),
                    (dz < 0 ? Blocks.STONE : Blocks.WATER).defaultBlockState());
        }
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withPermission(4),
                "fillbiome " + (x - 12) + " 96 " + (z - 8) + " " + (x + 12) + " 108 " + (z + 24) + " minecraft:river");
        level.setDayTime(6000);
        level.setWeatherParameters(6000, 0, false, false);
        if (!phaseE) player.getInventory().clearContent();
        rod = item("handson_fishing:rod");
        RodData.setReel(rod, item("handson_fishing:wooden_reel"));
        var slots = RodTackle.slots(rod);
        slots.setStackInSlot(RodTackle.HOOK, item("handson_fishing:iron_hook"));
        slots.setStackInSlot(RodTackle.LINE, new ItemStack(Items.STRING));
        slots.setStackInSlot(RodTackle.BOBBER, item("handson_fishing:cork_float"));
        slots.setStackInSlot(RodTackle.BAIT, new ItemStack(Items.BREAD, 32));
        if (phaseE && !player.getMainHandItem().isEmpty()) {
            require(player.getInventory().getFreeSlot() >= 0, "No safe inventory room before moving prior owned fixture item");
            var previous = player.getMainHandItem().copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            require(player.getInventory().add(previous), "No safe inventory room for prior owned fixture item");
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        if (phaseE) {
            player.connection.teleport(x + .5, 103, z - 2.5, 0, 25);
            cooldown = 30; // Native position/rotation acknowledgement and client world readiness precede the cast.
        } else {
            player.teleportTo(x + .5, 103, z - 2.5);
            player.setYRot(0); player.setXRot(25);
        }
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
            if (stage == 8) return;
            if (stage == 6) {
                require(++age < 200, "Native model display did not acknowledge its rendered capture");
                if (!modelReviewCaptured) return;
                modelReviewFish.discard(); modelReview.addProperty("ownedSpawnRemoved", modelReviewFish.isRemoved());
                modelReview.addProperty("scope", "Original HOF spawn and SC4 world renderer; finite close display at owned shore with fixture no-gravity, then discard. No new model/texture, natural spawning, animation fitting, or shader claim.");
                proof.add("nativeModelReview", modelReview); proof.addProperty("status", "PASS"); result = proof.deepCopy(); return;
            }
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
                if (phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingE.bindingReview") && !proof.has("bindingReview"))
                    proof.add("bindingReview", ClientFishingExceptionalProbe.bindingReview(player));
                var observed = savedState(player);
                var expected = com.google.gson.JsonParser.parseString(Files.readString(
                        expectedStatePath()));
                proof.add("expected", expected);
                proof.add("observed", observed);
                proof.addProperty("scope", "Original saved world/player reopened in a fresh JVM; thirty server ticks, exact fish/rod inventory components, native HOF/Starcatcher/Tide records and vanilla fish statistic. No replayed landing or migrated component values.");
                boolean captureCurrent = phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingE.captureCurrent");
                if (captureCurrent) {
                    require(packet.getAsJsonObject("plan").getAsJsonArray("cases").get(0).getAsJsonObject()
                            .get("action").getAsString().equals("state-capture"), "State capture requires its explicit manifest action");
                    proof.addProperty("scope", "Read-only current-state capture after the retained partial native15 service action. Historical expected state is included for diagnosis, not an equivalence assertion. The original exact fresh-read assertion remains unchanged in fresh-read cases.");
                    Files.writeString(expectedStatePath().resolveSibling("captured-current-state.json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(observed), java.nio.file.StandardOpenOption.CREATE_NEW);
                } else {
                    require(sameSavedState(expected.getAsJsonObject(), observed), "Fresh native fishing state differs from closed writer state");
                    proof.addProperty("stateComparison", "All fields exact; Tide's native fish_data map entries compared by species, with every entry/root field retained and duplicate identities refused.");
                }
                if (phaseE) {
                    var checked = new JsonObject(); checked.addProperty("id", captureCurrent ? "state-capture" : "fresh-read"); checked.addProperty("status", "PASS");
                    checked.addProperty("actionStarted", true); checked.addProperty("readOnly", true); cases.add(checked);
                }
                if (phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingE.lifecycleReview")) {
                    var checked = new JsonObject(); checked.addProperty("id", "lifecycle"); checked.addProperty("status", "FAIL");
                    checked.addProperty("actionStarted", true); checked.addProperty("readOnly", false); cases.add(checked);
                    var lifecycle = new JsonObject(); proof.add("lifecycleReview", lifecycle);
                    ClientFishingExceptionalProbe.phaseE(player, player.getMainHandItem(), lifecycle);
                    checked.addProperty("status", "PASS");
                    var state = savedState(player); proof.add("stateAfterLifecycle", state);
                    Files.writeString(expectedStatePath().resolveSibling("after-lifecycle-state.json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(state), java.nio.file.StandardOpenOption.CREATE_NEW);
                }
                if (phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingE.releaseReview")) {
                    var checked = new JsonObject(); checked.addProperty("id", "release-custody"); checked.addProperty("status", "FAIL");
                    checked.addProperty("actionStarted", true); checked.addProperty("readOnly", false); cases.add(checked);
                    var release = new JsonObject(); proof.add("releaseReview", release);
                    ClientFishingExceptionalProbe.phaseERelease(player, release); checked.addProperty("status", "PASS");
                    var state = savedState(player); proof.add("stateAfterRelease", state);
                    Files.writeString(expectedStatePath().resolveSibling("after-release-state.json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(state), java.nio.file.StandardOpenOption.CREATE_NEW);
                }
                if (phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingE.offReview")) {
                    var checked = new JsonObject(); checked.addProperty("id", "opt-out"); checked.addProperty("status", "FAIL");
                    checked.addProperty("actionStarted", true); checked.addProperty("readOnly", false); cases.add(checked);
                    var off = new JsonObject(); proof.add("offReview", off);
                    ClientFishingExceptionalProbe.phaseEOff(player, player.getMainHandItem(), off); checked.addProperty("status", "PASS");
                    Files.writeString(expectedStatePath().resolveSibling("after-off-state.json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(savedState(player)), java.nio.file.StandardOpenOption.CREATE_NEW);
                }
                if (phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingE.reloadReview")) {
                    var checked = new JsonObject(); checked.addProperty("id", "reload"); checked.addProperty("status", "FAIL");
                    checked.addProperty("actionStarted", true); checked.addProperty("readOnly", false); cases.add(checked);
                    var reload = new JsonObject(); proof.add("reloadReview", reload); stage = 8;
                    ClientFishingReloadProbe.measurements(player, Path.of(packet.get("sessionDirectory").getAsString()), reload, completed -> {
                        String status = completed.get("status").getAsString(); checked.addProperty("status", status);
                        proof.addProperty("status", status); result = proof.deepCopy();
                    });
                    return;
                }
                if (phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingE.modelReview")) {
                    var live = com.pockyl.handson_fishing.tackle.LiveFish.atHook(player.serverLevel(),
                            new net.minecraft.world.phys.Vec3(1032.5, 103.4, 1033), item("starcatcher:mistback_chub").getItem());
                    require(live != null, "Native Mistback display spawn refused"); modelReviewFish = live.entity();
                    modelReviewFish.setNoGravity(true);
                    modelReviewId = modelReviewFish.getId(); stage = 6; age = 0; return;
                }
                proof.addProperty("status", "PASS");
                result = proof.deepCopy();
                return;
            }
            if (cooldown > 0) { cooldown--; return; }
            if (stage == 0) { start(player); if (stage == 0 || result != null) return; }
            age++;
            require(age < 1800, "Native catch did not land within 1800 ticks: " + row);
            if (tackle != null && !tackle.isRemoved()) {
                String state = tackle.state().name();
                if (!lastState.equals(state)) {
                    states.add(state + "@" + age);
                    lastState = state;
                }
                if (phaseE && targets.get(index).equals("starcatcher:mistback_chub") && !liveCaptureRequested
                        && tackle.state() == TackleState.LIFT) {
                    var field = com.pockyl.handson_fishing.tackle.Catch.class.getDeclaredField("fish"); field.setAccessible(true);
                    var live = (com.pockyl.handson_fishing.tackle.LiveFish) field.get(tackle.onLine());
                    if (live != null) { liveCaptureRequested = true; liveCaptureId = live.id(); }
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
                        if (phaseE) {
                            var hooked = com.pockyl.handson_fishing.tackle.Catch.class.getDeclaredField("hooked"); hooked.setAccessible(true);
                            specimen = ((java.util.List<ItemStack>) hooked.get(tackle.onLine())).getFirst();
                            var bound = FishSpecimens.read(specimen).orElseThrow(() -> new IllegalStateException("No prospective body at original native hook"));
                            if (recaptureSeed != null) require(bound.equals(recaptureSeed.specimen()), "Native recapture replaced the released specimen identity/body");
                            boundAtHook = bound;
                            specimenAtHook = FishSpecimens.encode(bound).toString();
                            row.addProperty("prospectiveSpecimen", specimenAtHook);
                            require(bound.origin().equals("hof-hook"), "Primary catch classified as an unfought secondary");
                        }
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
                if (phaseE) {
                    require(clean(player), "Native case reset barrier is dirty");
                    row.addProperty("resetAcknowledged", true);
                    caseCheckpoint();
                }
                index++;
                if (index == targets.size()) {
                    if (!phaseE && Boolean.getBoolean("skyweave_compat.probe.fishingLanding.capture")) {
                        var state = savedState(player);
                        proof.add("stateBeforeNormalStop", state);
                        Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("fishing-state-expected.json"),
                                new GsonBuilder().setPrettyPrinting().create().toJson(state));
                    }
                    proof.addProperty("status", "PASS");
                    result = proof.deepCopy();
                } else {
                    stage = 0; cooldown = phaseE ? 20 : 10;
                    if (phaseE) player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 25);
                }
            }
        } catch (Throwable failure) { fail(failure); }
    }

    private void start(ServerPlayer player) throws java.io.IOException {
        if (recaptureSeed != null && recaptureSeed.entity().isRemoved()) recaptureSeed = null;
        age = 0;
        approachReturns = 0;
        lastState = "";
        states = new JsonArray();
        row = new JsonObject();
        row.addProperty("target", targets.get(index));
        if (phaseE) {
            var planned = packet.getAsJsonObject("plan").getAsJsonArray("cases").get(index).getAsJsonObject();
            row.add("id", planned.get("id")); row.addProperty("ordinal", index);
            require(clean(player), "Dirty state refused before native action");
            row.addProperty("setupAcknowledged", true);
            if (planned.get("action").getAsString().equals("dirty-refusal")) {
                player.containerMenu.setCarried(new ItemStack(Items.STONE));
                require(!clean(player), "Dirty-state sentinel was incorrectly admitted");
                row.addProperty("actionStarted", false); row.addProperty("refusedDirtyState", true);
                player.containerMenu.setCarried(ItemStack.EMPTY);
                require(clean(player), "Dirty-state sentinel failed native teardown");
                row.addProperty("resetAcknowledged", true); row.addProperty("status", "PASS"); cases.add(row);
                caseCheckpoint();
                index++; cooldown = 20;
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), 0, 25);
                require(index < targets.size(), "Dirty refusal must be followed by an actual clean A return");
                return;
            }
            row.addProperty("actionStarted", true);
        }
        row.add("states", states);
        row.add("fightSamples", new JsonArray());
        cases.add(row);
        row.add("beforeCast", snapshot(player));
        if (!phaseE) { player.setYRot(0); player.setXRot(25); }
        row.addProperty("serverYaw", player.getYRot()); row.addProperty("serverPitch", player.getXRot());
        row.addProperty("serverPosition", player.position().toString());
        if (phaseE) require(Math.abs(player.getYRot()) < .01 && Math.abs(player.getXRot() - 25) < .01,
                "Client/server aim not acknowledged before native cast");
        if (phaseE) require(Math.abs(clientYaw) < .01 && Math.abs(clientPitch - 25) < .01,
                "Original client aim did not acknowledge the case setup");
        if (phaseE) require(!player.getAbilities().instabuild && player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SURVIVAL,
                "Native fishing action requires an acknowledged Survival actor");
        itemCountBefore = 0;
        var kind = BuiltInRegistries.ITEM.get(ResourceLocation.parse(targets.get(index)));
        for (var item : player.getInventory().items) if (item.is(kind)) itemCountBefore += item.getCount();
        rod.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
        tackle = AnglerLink.of(player);
        require(tackle != null && tackle.state() == TackleState.WIND_UP, "Original rod use did not begin native cast");
        stage = 1;
    }

    private void approach(ServerPlayer player) {
        if (phaseE && packet.getAsJsonObject("plan").getAsJsonArray("cases").get(index).getAsJsonObject()
                .get("action").getAsString().equals("recapture") && recaptureSeed == null) {
            recaptureSeed = ClientFishingExceptionalProbe.seedRecapture(player, row);
            cooldown = 8; // Original entity fluid/AI ticks must acknowledge the separate release before seek.
            return;
        }
        if (recaptureSeed != null) {
            var entity = recaptureSeed.entity();
            var nativeGate = new JsonObject();
            nativeGate.addProperty("alive", entity.isAlive()); nativeGate.addProperty("noAi", entity.isNoAi());
            nativeGate.addProperty("fromBucket", entity.fromBucket()); nativeGate.addProperty("inWater", entity.isInWater());
            nativeGate.addProperty("held", com.pockyl.handson_fishing.tackle.LiveFish.held(entity));
            nativeGate.addProperty("waterBetween", com.pockyl.handson_fishing.tackle.LiveFish.waterBetween(player.level(),
                    entity.position().add(0, entity.getBbHeight() * .5, 0), tackle.position()));
            row.add("nativeSeekGateBeforeAction", nativeGate);
            require(entity.isAlive() && entity.isInWater(), "Released entity did not acknowledge original native fluid ticks");
        }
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
        if (!phaseE) specimen.set(DataComponents.CUSTOM_NAME, Component.literal("Landing witness " + index + " " + targets.get(index)));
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
        if (recaptureSeed != null) {
            try {
                var field = com.pockyl.handson_fishing.tackle.Catch.class.getDeclaredField("fish"); field.setAccessible(true);
                var selected = (com.pockyl.handson_fishing.tackle.LiveFish) field.get(tackle.onLine());
                require(selected != null && selected.entity() == recaptureSeed.entity(), "Original native seek did not select the released specimen");
                row.addProperty("nativeSeekReusedReleasedEntity", true);
            } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        }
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
        if (phaseE) {
            for (var stack : player.getInventory().items) if (stack.is(kind)
                    && FishSpecimens.read(stack).filter(value -> value.id().equals(boundAtHook.id())).isPresent()) landed = stack;
        }
        require(count == itemCountBefore + 1, "Native landed specimen missing or duplicated");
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
        if (phaseE) {
            var value = FishSpecimens.read(landed).orElseThrow(() -> new IllegalStateException("Delivered body snapshot missing"));
            var encoded = FishSpecimens.encode(value); var before = boundAtHook;
            require(value.id().equals(before.id()) && value.lengthCm() == before.lengthCm() && value.massGrams() == before.massGrams(), "Hook-to-delivery body rerolled");
            require(Math.abs(StarcatcherBridge.gramsOn(landed) - value.massGrams()) <= Math.ulp((float) value.massGrams()), "SC mass differs from canonical body");
            require(value.challengeWeight() != value.pounds(), "Selected witness failed to discriminate independent challenge and physical mass");
            row.addProperty("canonicalSnapshot", encoded.toString());
            row.addProperty("exactRecords", player.getPersistentData().getCompound(FishRecords.KEY).toString());
        }
        row.addProperty("status", "PASS");
        stage = 4;
        age = 0;
    }

    private JsonObject snapshot(ServerPlayer player) {
        var data = new JsonObject();
        var progress = AnglerProgress.of(player);
        data.addProperty("bait", RodTackle.bait(rod).getCount());
        data.addProperty("instabuild", player.getAbilities().instabuild);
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
        state.addProperty("exactSpecimenRecords", player.getPersistentData().getCompound(FishRecords.KEY).toString());
        return state;
    }

    private static boolean sameSavedState(JsonObject expected, JsonObject observed) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var a = expected.deepCopy(); var b = observed.deepCopy();
        for (var value : List.of(a, b)) {
            var tag = net.minecraft.nbt.TagParser.parseTag(value.get("tideRecord").getAsString());
            require(!tag.contains("fish_data") || tag.contains("fish_data", net.minecraft.nbt.Tag.TAG_LIST), "Tide record map has an unexpected type");
            var fish = tag.getList("fish_data", net.minecraft.nbt.Tag.TAG_COMPOUND);
            var keyed = new java.util.TreeMap<String, net.minecraft.nbt.CompoundTag>();
            for (var entry : fish) {
                var row = (net.minecraft.nbt.CompoundTag) entry; String id = row.getString("fish");
                require(!id.isEmpty() && keyed.putIfAbsent(id, row) == null, "Tide record has absent or duplicated species identity");
            }
            var ordered = new net.minecraft.nbt.ListTag(); keyed.values().forEach(ordered::add);
            if (tag.contains("fish_data")) tag.put("fish_data", ordered);
            value.addProperty("tideRecord", tag.toString());
        }
        return a.equals(b);
    }

    private static boolean clean(ServerPlayer player) {
        var active = AnglerLink.of(player);
        return (active == null || active.isRemoved()) && !player.isUsingItem() && player.containerMenu.getCarried().isEmpty()
                && player.containerMenu == player.inventoryMenu;
    }

    private Path expectedStatePath() {
        return phaseE ? Path.of(System.getProperty("skyweave_compat.probe.fishingE.expected"))
                : Minecraft.getInstance().gameDirectory.toPath().resolve("fishing-state-expected.json");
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
        if (modelReviewFish != null && !modelReviewFish.isRemoved()) {
            var owned = modelReviewFish;
            var server = owned.getServer();
            if (server != null) server.execute(owned::discard);
        }
        com.mojang.logging.LogUtils.getLogger().error("Fishing observer failure before outcome publication", failure);
        var failed = result == null ? proof.deepCopy() : result.deepCopy();
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server != null && server.isSameThread() && playerId != null) {
            try {
                var player = server.getPlayerList().getPlayer(playerId);
                if (player != null && recaptureSeed != null && !recaptureSeed.entity().isRemoved()) {
                    var recovery = new JsonObject(); failed.add("ownedRecaptureFixtureRecovery", recovery);
                    var item = com.pockyl.handson_fishing.tackle.LiveFish.itemOf(recaptureSeed.entity());
                    recovery.addProperty("entity", recaptureSeed.entity().getUUID().toString());
                    recovery.addProperty("item", item.save(player.registryAccess()).toString());
                    if (!item.isEmpty() && player.getInventory().getFreeSlot() >= 0 && player.getInventory().add(item.copy())) {
                        recaptureSeed.entity().discard(); recovery.addProperty("returnedToOwnedInventoryWithoutAward", true);
                    } else recovery.addProperty("liveEntityKeptForRecovery", true);
                }
                if (player != null) failed.add("stateAtFailure", savedState(player));
            } catch (Throwable stateFailure) { failed.addProperty("stateReadFailure", stateFailure.toString()); }
        }
        failed.addProperty("status", "FAIL");
        failed.addProperty("error", failure.toString());
        if (tackle != null) failed.addProperty("lastState", tackle.state().name());
        if (tackle != null) {
            failed.addProperty("tacklePositionAtFailure", tackle.position().toString());
            failed.addProperty("tackleVelocityAtFailure", tackle.getDeltaMovement().toString());
            var angler = tackle.angler();
            if (angler != null) { failed.addProperty("anglerPositionAtFailure", angler.position().toString());
                failed.addProperty("anglerPitchAtFailure", angler.getXRot()); failed.addProperty("anglerYawAtFailure", angler.getYRot()); }
        }
        result = failed;
        if (phaseE && originalGameMode != null) {
            if (server != null) server.execute(() -> restoreMode(server.getPlayerList().getPlayer(playerId)));
        }
    }

    private void caseCheckpoint() throws java.io.IOException {
        Files.writeString(Path.of(packet.get("sessionDirectory").getAsString()).resolve("case-" + index + ".json"),
                new GsonBuilder().setPrettyPrinting().create().toJson(row), java.nio.file.StandardOpenOption.CREATE_NEW);
    }

    private void restoreMode(ServerPlayer player) {
        if (player != null && originalGameMode != null) {
            player.setGameMode(originalGameMode); proof.addProperty("fixtureGameModeRestored", originalGameMode.getName());
        }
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
