/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.ItemTags;
import com.pockyl.handson_fishing.compat.LandedCatch;
import java.util.List;

/** Read-only original statistic award/caller trace for the exact disposable actor. */
public final class FishingStatWitness {
    private static final JsonArray AWARDS = new JsonArray();
    private static final JsonArray HANDOFFS = new JsonArray();
    private static final ThreadLocal<JsonObject> TEAM = new ThreadLocal<>();
    private FishingStatWitness() {}

    public static synchronized void observe(Player player, Stat<?> stat, int amount, StatsCounter counter, String boundary) {
        if (player.level().isClientSide || !player.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a")
                || stat.getType() != Stats.CUSTOM || !stat.getValue().equals(Stats.FISH_CAUGHT)) return;
        if (AWARDS.size() >= 64) throw new IllegalStateException("Native fish statistic trace exceeds bounded rows");
        var row = new JsonObject(); row.addProperty("boundary", boundary); row.addProperty("amount", amount);
        row.addProperty("value", counter.getValue(stat)); row.addProperty("gameTime", player.level().getGameTime());
        row.addProperty("thread", Thread.currentThread().getName()); var stack = new JsonArray();
        var trace = Thread.currentThread().getStackTrace();
        for (int i = 2; i < Math.min(trace.length, 18); i++) stack.add(trace[i].toString());
        row.add("callers", stack); AWARDS.add(row);
    }

    public static synchronized JsonArray snapshot() { return AWARDS.deepCopy(); }
    public static synchronized JsonArray handoffs() { return HANDOFFS.deepCopy(); }

    public static synchronized void beginTeam(Player player) {
        if (!(player instanceof ServerPlayer server)) return;
        var row = action(server, "native_FTBTeams_awardToTeam"); TEAM.set(row);
        if (row == null) return;
        row.addProperty("sharingEnabled", com.wdiscute.starcatcher.SCConfig.ENABLE_FTB_TEAM_SHARING.get());
        try {
            var type = Class.forName("dev.ftb.mods.ftbteams.data.TeamManagerImpl");
            Object manager = type.getField("INSTANCE").get(null);
            var team = (java.util.Optional<?>) type.getMethod("getTeamForPlayerID", java.util.UUID.class)
                    .invoke(manager, player.getUUID());
            row.addProperty("nativeTeamPresent", team.isPresent());
            var members = new JsonArray(); row.add("nativeMembers", members);
            if (team.isPresent()) {
                var api = Class.forName("dev.ftb.mods.ftbteams.api.Team");
                var ids = (java.util.Set<?>) api.getMethod("getMembers").invoke(team.get());
                if (ids.size() > 32) throw new IllegalStateException("Fishing team witness exceeds bounded members");
                for (Object value : ids) {
                    var id = (java.util.UUID) value; var member = new JsonObject();
                    member.addProperty("uuid", id.toString()); member.addProperty("sameCatcher", id.equals(player.getUUID()));
                    member.addProperty("online", server.getServer().getPlayerList().getPlayer(id) != null); members.add(member);
                }
            }
        } catch (ReflectiveOperationException unavailable) {
            throw new IllegalStateException("Native team witness unavailable", unavailable);
        }
    }

    public static synchronized void endTeam(Player player) {
        var row = TEAM.get(); TEAM.remove();
        if (row != null && player instanceof ServerPlayer server) {
            row.addProperty("afterFishCaught", fishCaught(server)); row.addProperty("returned", true);
        }
    }

    public static synchronized JsonObject beginHandoff(ServerPlayer player, ItemStack fish) {
        var row = action(player, "native_Starcatcher_landed");
        if (row != null) row.add("fish", item(fish));
        return row;
    }

    public static synchronized void endHandoff(JsonObject row, ServerPlayer player, LandedCatch result, Throwable failure) {
        if (row == null) return;
        row.addProperty("afterFishCaught", fishCaught(player)); row.addProperty("returned", failure == null);
        if (failure != null) row.addProperty("failure", failure.toString());
        if (result != null) {
            row.addProperty("nativeCounted", result.counted()); row.addProperty("nativeGone", result.gone());
            if (result.instead() != null) row.add("nativeReplacement", item(result.instead()));
        }
    }

    public static synchronized JsonObject beginGive(Player player, List<ItemStack> fish, List<ItemStack> counted) {
        if (!(player instanceof ServerPlayer server)) return null;
        var row = action(server, "native_Landing_give");
        if (row == null) return null;
        var items = new JsonArray(); row.add("given", items);
        for (var stack : fish) {
            var entry = item(stack); entry.addProperty("excludedByIdentity", counted.stream().anyMatch(other -> other == stack));
            items.add(entry);
        }
        row.addProperty("nativeCountedListSize", counted.size());
        return row;
    }

    public static synchronized void endGive(JsonObject row, Player player, boolean returned) {
        if (row == null || !(player instanceof ServerPlayer server)) return;
        row.addProperty("afterFishCaught", fishCaught(server)); row.addProperty("returned", returned);
    }

    private static JsonObject action(ServerPlayer player, String boundary) {
        if (!player.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a")) return null;
        if (HANDOFFS.size() >= 32) throw new IllegalStateException("Native fishing handoff trace exceeds bounded rows");
        var row = new JsonObject(); row.addProperty("boundary", boundary);
        row.addProperty("beforeFishCaught", fishCaught(player)); row.addProperty("gameTime", player.level().getGameTime());
        HANDOFFS.add(row); return row;
    }
    private static int fishCaught(ServerPlayer player) { return player.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT)); }
    private static JsonObject item(ItemStack stack) {
        var row = new JsonObject(); row.addProperty("item", stack.getItem().toString());
        row.addProperty("identity", System.identityHashCode(stack)); row.addProperty("count", stack.getCount());
        row.addProperty("nativeFishTag", stack.is(ItemTags.FISHES)); return row;
    }
}
