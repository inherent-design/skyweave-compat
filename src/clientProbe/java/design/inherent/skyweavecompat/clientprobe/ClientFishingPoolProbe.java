package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import java.nio.file.Files;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Original native eligibility and catch factories, sampled at a real water tackle; no fabricated pool entries. */
final class ClientFishingPoolProbe {
    private boolean opened, requested, finished;
    private int ticks;
    private volatile JsonObject result;

    ClientFishingPoolProbe() { NeoForge.EVENT_BUS.addListener(this::tick); }

    private void tick(ClientTickEvent.Post ignored) {
        if (finished) return;
        var mc = Minecraft.getInstance();
        if (++ticks > 1800) throw new IllegalStateException("Fishing pool fixture timed out");
        if (!opened && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
            opened = true;
            var rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, null);
            mc.createWorldOpenFlows().createFreshLevel("fishing-pool-review", new net.minecraft.world.level.LevelSettings(
                    "Fishing pool review", net.minecraft.world.level.GameType.CREATIVE, false,
                    net.minecraft.world.Difficulty.PEACEFUL, true, rules, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                    new net.minecraft.world.level.levelgen.WorldOptions(42, false, false),
                    registries -> registries.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                            .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
        }
        if (!requested && mc.player != null && mc.getSingleplayerServer() != null && mc.getOverlay() == null) {
            requested = true;
            var id = mc.player.getUUID();
            mc.getSingleplayerServer().execute(() -> {
                var proof = new JsonObject();
                try {
                    var server = mc.getSingleplayerServer();
                    var player = server.getPlayerList().getPlayer(id);
                    var level = player.serverLevel();
                    int x = (player.blockPosition().getX() >> 4) * 16 + 8;
                    int z = (player.blockPosition().getZ() >> 4) * 16 + 8;
                    for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                        level.setBlockAndUpdate(new BlockPos(x + dx, 99, z + dz), Blocks.STONE.defaultBlockState());
                        for (int y = 100; y <= 102; y++)
                            level.setBlockAndUpdate(new BlockPos(x + dx, y, z + dz), Blocks.WATER.defaultBlockState());
                    }
                    String command = "fillbiome " + (x - 4) + " 96 " + (z - 4) + " " + (x + 4) + " 108 " + (z + 4) + " minecraft:river";
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4), command);
                    if (!level.getBiome(new BlockPos(x, 102, z)).is(net.minecraft.world.level.biome.Biomes.RIVER))
                        throw new IllegalStateException("Native river fixture biome was not applied");
                    level.setDayTime(6000);
                    level.setWeatherParameters(6000, 0, false, false);
                    var rod = item("handson_fishing:rod");
                    RodData.setReel(rod, item("handson_fishing:wooden_reel"));
                    var slots = RodTackle.slots(rod);
                    slots.setStackInSlot(RodTackle.HOOK, item("handson_fishing:iron_hook"));
                    slots.setStackInSlot(RodTackle.LINE, new ItemStack(Items.STRING));
                    slots.setStackInSlot(RodTackle.BOBBER, item("handson_fishing:cork_float"));
                    slots.setStackInSlot(RodTackle.BAIT, new ItemStack(Items.BREAD, 32));
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, rod);
                    player.teleportTo(x + 0.5, 104, z - 2.5);
                    var tackle = TackleEntity.placed(player, rod, new Vec3(x + 0.5, 102.85, z + 0.5), TackleState.WAIT);
                    var counts = new TreeMap<String, Integer>();
                    int unified = 0;
                    for (int i = 0; i < 512; i++) {
                        var loot = CatchRoll.roll(tackle);
                        if (loot instanceof design.inherent.skyweavecompat.fishing.FishingPopulations.UnifiedLoot) unified++;
                        for (var catchItem : loot) {
                            var key = BuiltInRegistries.ITEM.getKey(catchItem.getItem()).toString();
                            counts.merge(key, catchItem.getCount(), Integer::sum);
                        }
                    }
                    proof.addProperty("scope", "512 native CatchRoll rolls at an arranged river-water tackle; eligibility/factories only, not actual landings, balance, or rod input");
                    proof.addProperty("biome", level.getBiome(tackle.blockPosition()).unwrapKey().orElseThrow().location().toString());
                    proof.addProperty("medium", "water");
                    proof.addProperty("baitCountAfterUnlandedRolls", RodTackle.bait(tackle.rod()).getCount());
                    proof.addProperty("unifiedRolls", unified);
                    var nonstandard = new com.google.gson.JsonArray();
                    var unrecognized = new com.google.gson.JsonArray();
                    var approachStates = new com.google.gson.JsonArray();
                    var journal = com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge.journal();
                    for (var fish : com.wdiscute.starcatcher.fish.FishApi.getFishes(level)) {
                        var kind = fish.catchInfo().fish().toItem();
                        if (kind == null || fish.rarity() == com.wdiscute.starcatcher.fish.Rarity.TRASH
                                || fish.catchInfo().fishEntryType() != com.wdiscute.starcatcher.fish.CatchInfo.FishEntryType.FISH
                                || fish.catchInfo().alwaysSpawnEntity()) continue;
                        var stack = new ItemStack(kind);
                        if (!stack.is(net.minecraft.tags.ItemTags.FISHES)) {
                            var target = design.inherent.skyweavecompat.fishing.FishingPopulations.waterBudget(java.util.List.of(stack))
                                    ? nonstandard : unrecognized;
                            target.add(BuiltInRegistries.ITEM.getKey(kind).toString());
                            // The provider's public arrangement entry point selects a declared
                            // species; original classification/state handling still runs.
                            var trial = TackleEntity.placed(player, rod, new Vec3(x + .5, 102.85, z + .5), TackleState.WAIT);
                            trial.onLine().somethingComes(java.util.List.of(stack), false);
                            var row = new JsonObject();
                            row.addProperty("item", BuiltInRegistries.ITEM.getKey(kind).toString());
                            row.addProperty("nativeKnownFish", com.pockyl.handson_fishing.angler.Catches.isFish(kind));
                            row.addProperty("nativeApproachState", trial.state().name());
                            row.addProperty("nativeJournalContains", journal.stream().anyMatch(entry -> entry.kind() == kind));
                            approachStates.add(row);
                            trial.discard();
                        }
                    }
                    proof.add("declaredSpeciesApproachAndJournal", approachStates);
                    proof.addProperty("speciesControlScope", "Public native somethingComes(forced species, no nearby replacement); original classification and journal. Not eligibility, a natural bite, fight, landing or ledger qualification");
                    proof.add("recognizedOutsideMinecraftFishTag", nonstandard);
                    proof.add("unrecognizedNativeSpecies", unrecognized);
                    proof.add("counts", new com.google.gson.Gson().toJsonTree(counts));
                    proof.addProperty("status", "OBSERVED");
                    if (Boolean.getBoolean("skyweave_compat.probe.fishingMedia"))
                        ClientFishingMediaProbe.sample(player, tackle, rod, proof);
                    if (Boolean.getBoolean("skyweave_compat.probe.fishingExceptional"))
                        ClientFishingExceptionalProbe.sample(player, rod, proof);
                    if (Boolean.getBoolean("skyweave_compat.probe.fishingPhysical"))
                        ClientFishingPhysicalProbe.sample(player, rod, proof);
                    if (Boolean.getBoolean("skyweave_compat.probe.fishingPhysicalReload")) {
                        ClientPhysicalReloadProbe.start(player, tackle, proof, observed -> result = observed);
                        return;
                    }
                    if (Boolean.getBoolean("skyweave_compat.probe.fishingCulinary")) {
                        tackle.discard();
                        ClientFishingCulinaryProbe.start(player, proof, observed -> result = observed);
                        return;
                    }
                    if (Boolean.getBoolean("skyweave_compat.probe.fishingLegacyRods")) {
                        tackle.discard();
                        ClientFishingLegacyProbe.start(player, proof, observed -> result = observed);
                        return;
                    }
                    if (Boolean.getBoolean("skyweave_compat.probe.fishingReload")) {
                        ClientFishingReloadProbe.start(player, tackle, proof, observed -> result = observed);
                        return;
                    }
                    tackle.discard();
                } catch (Throwable failure) {
                    proof.addProperty("status", "FAIL"); proof.addProperty("error", failure.toString());
                }
                result = proof;
            });
        }
        if (result != null) {
            finished = true;
            if (Boolean.getBoolean("skyweave_compat.probe.fishingPhysicalTooltips") && result.get("status").getAsString().equals("OBSERVED")) {
                try { ClientFishingPhysicalProbe.tooltips(mc, result); }
                catch (Throwable failure) { result.addProperty("status", "FAIL");result.addProperty("tooltipError", failure.toString()); }
            }
            try { Files.writeString(mc.gameDirectory.toPath().resolve("fishing-pool-review.json"), new GsonBuilder().setPrettyPrinting().create().toJson(result)); }
            catch (java.io.IOException failure) { throw new IllegalStateException(failure); }
            mc.stop();
        }
    }

    private static ItemStack item(String id) {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        if (stack.isEmpty()) throw new IllegalArgumentException("Missing native fishing item: " + id);
        return stack;
    }
}
