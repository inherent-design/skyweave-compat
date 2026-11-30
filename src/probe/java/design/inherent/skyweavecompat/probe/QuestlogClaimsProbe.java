/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.infernalstudios.questlog.core.ServerPlayerManager;
import org.infernalstudios.questlog.core.quests.Quest;
import org.infernalstudios.questlog.core.quests.rewards.ChoiceReward;
import org.infernalstudios.questlog.core.quests.rewards.ItemReward;
import org.infernalstudios.questlog.network.IPacketContext;
import org.infernalstudios.questlog.network.packet.QuestRewardCollectPacket;

/** Executes the native handler and codec on the dedicated server thread with one owned actor. */
final class QuestlogClaimsProbe {
    private MinecraftServer pending;
    QuestlogClaimsProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> {
            if (pending != event.getServer()) return;
            var server = pending; pending = null; run(server);
        });
    }
    private static void run(MinecraftServer server) {
        var report = new JsonObject(); var cases = new JsonArray(); report.add("refusals", cases);
        report.addProperty("passed", false);
        var profile = new GameProfile(UUID.nameUUIDFromBytes("portfolio8-questlog".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "QuestlogProbe");
        var player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND); var channel = new EmbeddedChannel(connection);
        var drops = new ArrayList<ItemStack>();
        Consumer<EntityJoinLevelEvent> observe = event -> {
            if (event.getLevel() == server.overworld() && event.getEntity() instanceof ItemEntity entity
                    && entity.position().distanceToSqr(player.position()) < 64) {
                drops.add(entity.getItem().copy()); event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(observe);
        try {
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
            player.getAbilities().instabuild = false;
            boolean repaired = System.getProperty("neighbors.probe.questlogClaims").equals("repaired");
            check(OptionalIntegrations.enabled(Feature.QUESTLOG_REWARD_VALIDATION) == repaired, "Actual claim feature differs");
            var manager = ServerPlayerManager.INSTANCE.getManagerByPlayer(player);
            manager.createAllQuests(); ServerPlayerManager.INSTANCE.load(manager);
            check(manager.isLoaded(), "Native constructed-player quest load did not finish");
            report.addProperty("nativeManagerLoaded", true);
            var id = ResourceLocation.parse("questlog:portfolio8/claims");
            var quest = manager.getQuest(id); check(quest != null, "Authored native claim fixture missing");
            var untriggered = manager.getQuest(ResourceLocation.parse("questlog:portfolio8/untriggered"));
            check(untriggered != null, "Authored untriggered fixture missing");
            var reward = (ItemReward) quest.rewards.getFirst();
            var expected = reward.getStack().copy(); check(expected.is(Items.BREAD) && expected.getCount() == 2, "Native item reward identity/count differs");
            report.addProperty("observedRewardStack", expected.save(server.registryAccess()).toString());
            var canonical = new ItemStack(Items.BREAD, 2);
            canonical.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Journal component reward"));
            var marker = new CompoundTag(); marker.putInt("portfolio8", 7);
            canonical.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(marker));
            var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, server.registryAccess());
            report.add("canonicalItemJson", ItemStack.CODEC.encodeStart(ops, canonical).getOrThrow());
            var data = expected.get(DataComponents.CUSTOM_DATA);
            boolean components = expected.getHoverName().getString().equals("Journal component reward") && data != null && data.copyTag().getInt("portfolio8") == 7;
            report.addProperty("nativeTopLevelComponentsPreserved", components);
            report.addProperty("questlogVersion", net.neoforged.fml.ModList.get().getModContainerById("questlog").orElseThrow().getModInfo().getVersion().toString());
            if (report.get("questlogVersion").getAsString().equals("3.5.5")) check(components, "Native 3.5.5 Components fix failed");
            var context = context(player);
            int violations = 0;
            record Attack(String name, int index, List<Integer> choices, boolean complete) {}
            for (var attack : List.of(new Attack("incomplete", 0, List.of(), false),
                    new Attack("negative-index", -1, List.of(), true), new Attack("large-index", 999, List.of(), true),
                    new Attack("simple-extra-selection", 0, List.of(0), true),
                    new Attack("duplicate-choice", 1, List.of(0, 0), true), new Attack("negative-choice", 1, List.of(-1), true),
                    new Attack("large-choice", 1, List.of(2), true), new Attack("missing-choice", 1, List.of(), true),
                    new Attack("too-many-choices", 1, List.of(0, 1), true))) {
                reset(player, quest, attack.complete());
                ((ChoiceReward) quest.rewards.get(1)).setSelectedIndices(List.of(1));
                var packet = roundtrip(server, new QuestRewardCollectPacket(id, attack.index(), attack.choices()));
                if (!refuse(player, quest, packet, context, drops, cases, attack.name(), false)) violations++;
            }
            reset(player, untriggered, true); check(!untriggered.isTriggered() && untriggered.isCompleted(), "Untriggered fixture does not isolate trigger eligibility");
            if (!refuse(player, untriggered, roundtrip(server, new QuestRewardCollectPacket(untriggered.getId(), 0, List.of())), context, drops, cases, "untriggered", false)) violations++;
            reset(player, quest, true);
            if (!refuse(player, quest, new QuestRewardCollectPacket(id, 1, null), context, drops, cases, "null-list", true)) violations++;
            var nullChoice = new ArrayList<Integer>(); nullChoice.add(null);
            reset(player, quest, true);
            if (!refuse(player, quest, new QuestRewardCollectPacket(id, 1, nullChoice), context, drops, cases, "null-entry", true)) violations++;
            reset(player, quest, true);
            if (!refuse(player, quest, new QuestRewardCollectPacket(id, 0, List.of()), context(null), drops, cases, "no-sender", true)) violations++;
            reset(player, quest, true);
            if (!refuse(player, quest, roundtrip(server, new QuestRewardCollectPacket(ResourceLocation.parse("questlog:portfolio8/missing"), 0, List.of())), context, drops, cases, "unknown-quest", false)) violations++;
            report.addProperty("originalContractViolations", violations);
            check(repaired ? violations == 0 : violations > 0, "Original/repaired refusal contract discriminator differs");
            reset(player, quest, true);
            var valid = roundtrip(server, new QuestRewardCollectPacket(id, 0, List.of()));
            QuestRewardCollectPacket.handle(valid, context);
            check(quest.rewards.getFirst().hasRewarded() && count(player, expected) == 2, "Native valid component grant failed");
            var after = snapshot(player, quest); QuestRewardCollectPacket.handle(valid, context);
            check(after.equals(snapshot(player, quest)), "Replay duplicated or changed native reward");
            QuestRewardCollectPacket.handle(roundtrip(server, new QuestRewardCollectPacket(id, 1, List.of(1))), context);
            check(quest.rewards.get(1).hasRewarded() && player.getInventory().countItem(Items.CARROT) == 1, "Native valid choice grant failed");
            report.addProperty("validComponentAndChoiceGrants", true); report.addProperty("replayedGrantUnchanged", true);
            var reloaded = new org.infernalstudios.questlog.core.QuestManager(player); reloaded.createAllQuests();
            ServerPlayerManager.INSTANCE.load(reloaded);
            check(quest.serialize().equals(reloaded.getQuest(id).serialize()), "Native saved reward state did not reload exactly");
            check(ItemStack.matches(((ItemReward) reloaded.getQuest(id).rewards.getFirst()).getStack(), expected), "Native reward definition changed on manager reload");
            report.addProperty("nativeManagerSavedStateReload", true);
            var saved = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(profile.getId() + ".questlog.dat");
            check(saved.toRealPath().startsWith(Path.of("").toRealPath()) && Files.size(saved) > 0 && Files.size(saved) <= 1_048_576,
                    "Native owned saved quest data missing or unbounded");
            Files.copy(saved, Path.of("questlog-claims-player.dat"));
            report.addProperty("nativeSavedQuestDataSha256", java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(saved))));
            reset(player, quest, true);
            for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
            drops.clear(); QuestRewardCollectPacket.handle(valid, context);
            check(quest.rewards.getFirst().hasRewarded() && drops.size() == 1 && ItemStack.matches(drops.getFirst(), expected), "Native full-inventory overflow lost components");
            report.addProperty("nativeOverflowDropRequests", drops.size()); report.addProperty("passed", true);
            report.addProperty("scope", "Original native definitions/manager, reachable malformed packet codec roundtrips, server handler/claim-state and inventory comparisons, valid grants/save and captured native overflow. Constructed actor/mock outbound only; null API cases are marked direct-only. No authenticated TCP, physical client, fresh-JVM state or actual dropped-item pickup claim.");
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("error", failure.toString()); }
        finally {
            NeoForge.EVENT_BUS.unregister(observe); channel.finishAndReleaseAll();
            try { Files.writeString(Path.of("questlog-claims-proof.json"), report.toString()); }
            catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
            server.halt(false);
        }
    }
    private static boolean refuse(ServerPlayer player, Quest quest, QuestRewardCollectPacket packet, IPacketContext context,
                                  List<ItemStack> drops, JsonArray cases, String name, boolean directOnly) {
        drops.clear(); var before = snapshot(player, quest); String error = null;
        try { QuestRewardCollectPacket.handle(packet, context); }
        catch (RuntimeException failure) { error = failure.toString(); }
        boolean atomic = error == null && before.equals(snapshot(player, quest)) && drops.isEmpty();
        var row = new JsonObject(); row.addProperty("case", name); row.addProperty("directOnly", directOnly);
        row.addProperty("unchangedWithoutException", atomic); if (error != null) row.addProperty("exception", error);
        cases.add(row); return atomic;
    }
    private static CompoundTag snapshot(ServerPlayer player, Quest quest) {
        var result = new CompoundTag(); result.put("quest", quest.serialize().copy());
        result.put("inventory", player.getInventory().save(new ListTag()));
        if (quest.rewards.size() > 1 && quest.rewards.get(1) instanceof ChoiceReward choice)
            result.putIntArray("retainedSelections", choice.getSelectedIndicesList());
        return result;
    }
    private static void reset(ServerPlayer player, Quest quest, boolean complete) {
        player.getInventory().clearContent(); quest.resetProgress();
        if (complete) quest.objectives.forEach(objective -> objective.forceSetUnits(1));
    }
    private static int count(ServerPlayer player, ItemStack wanted) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, wanted)) count += stack.getCount();
        }
        return count;
    }
    private static QuestRewardCollectPacket roundtrip(MinecraftServer server, QuestRewardCollectPacket packet) {
        var buffer = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), server.registryAccess());
        try { QuestRewardCollectPacket.STREAM_CODEC.encode(buffer, packet); return QuestRewardCollectPacket.STREAM_CODEC.decode(buffer); }
        finally { buffer.release(); }
    }
    private static IPacketContext context(ServerPlayer sender) {
        return new IPacketContext() {
            @Override public net.minecraft.world.entity.player.Player getSender() { return sender; }
            @Override public Direction getDirection() { return Direction.CLIENT_TO_SERVER; }
        };
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
