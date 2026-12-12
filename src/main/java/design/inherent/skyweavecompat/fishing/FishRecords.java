package design.inherent.skyweavecompat.fishing;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Supplemental exact records, partitioned by model and profile epoch. Native ledgers and rewards remain native. */
public final class FishRecords {
    public static final String KEY = "skyweave_compat_fish_records";
    public static final int MAX_RECORDS = 1024;
    private FishRecords() {}

    public static void clonePlayer(PlayerEvent.Clone event) {
        var old = event.getOriginal().getPersistentData();
        if (old.contains(KEY, Tag.TAG_COMPOUND)) event.getEntity().getPersistentData().put(KEY, old.getCompound(KEY).copy());
    }

    /** Called after the original native give returned; it never retries a give or any award. */
    public static void landed(ServerPlayer player, ItemStack stack, UUID landing) {
        var value = FishSpecimens.read(stack);
        if (value.isEmpty()) return;
        var specimen = value.get();
        var root = player.getPersistentData().getCompound(KEY);
        if (root.contains("schema") && root.getInt("schema") != 1) return;
        var rows = root.getList("records", Tag.TAG_COMPOUND);
        CompoundTag row = null;
        for (int i = 0; i < rows.size(); i++) {
            var candidate = rows.getCompound(i);
            if (candidate.getString("species").equals(specimen.species())
                    && candidate.getString("model").equals(specimen.model())
                    && candidate.getString("profileHash").equals(specimen.profileHash())) { row = candidate; break; }
        }
        if (row == null) {
            if (rows.size() >= MAX_RECORDS) {
                com.mojang.logging.LogUtils.getLogger().warn("Exact fishing record capacity reached for {}; item {} retains its specimen. Archive/review record epochs before adding more.", player.getUUID(), specimen.id());
                return;
            }
            row = new CompoundTag(); row.putString("species", specimen.species()); row.putString("model", specimen.model());
            row.putString("profileHash", specimen.profileHash()); rows.add(row);
        }
        if (row.contains("longest") && FishSpecimens.read(row.getCompound("longest")).isEmpty()
                || row.contains("heaviest") && FishSpecimens.read(row.getCompound("heaviest")).isEmpty()) {
            com.mojang.logging.LogUtils.getLogger().warn("Exact fishing record {} has unsupported saved data; retaining it unchanged. New specimen {} remains on its delivered item.", specimen.species(), specimen.id());
            return;
        }
        if (row.hasUUID("lastLanding") && row.getUUID("lastLanding").equals(landing)) return;
        row.putUUID("lastLanding", landing);
        row.putLong("count", Math.min(Long.MAX_VALUE - 1, row.getLong("count")) + 1);
        var length = FishSpecimens.read(row.getCompound("longest"));
        var mass = FishSpecimens.read(row.getCompound("heaviest"));
        if (length.isEmpty() || specimen.lengthCm() > length.get().lengthCm()) {
            row.put("longest", FishSpecimens.encode(specimen)); row.putLong("longestAt", player.level().getGameTime());
        }
        if (mass.isEmpty() || specimen.massGrams() > mass.get().massGrams()) {
            row.put("heaviest", FishSpecimens.encode(specimen)); row.putLong("heaviestAt", player.level().getGameTime());
        }
        root.putInt("schema", 1); root.put("records", rows); player.getPersistentData().put(KEY, root);
    }

    /** An immutable page of this player's own records; no query can mutate a ledger or award anything. */
    public static CompoundTag page(ServerPlayer player, int offset) {
        var result = new CompoundTag(); result.putInt("schema", 1); result.putUUID("owner", player.getUUID());
        var progress = com.pockyl.handson_fishing.angler.AnglerProgress.of(player);
        var angler = new CompoundTag(); angler.putInt("level", progress.level()); angler.putInt("xp", progress.xp());
        angler.putInt("catches", progress.catches()); angler.putInt("giants", progress.giants()); angler.putInt("kinds", progress.kinds());
        result.put("angler", angler);
        var root = player.getPersistentData().getCompound(KEY);
        var rows = root.getList("records", Tag.TAG_COMPOUND);
        result.putBoolean("unknownSchema", root.contains("schema") && root.getInt("schema") != 1);
        result.putInt("total", Math.min(rows.size(), MAX_RECORDS)); result.putInt("offset", offset);
        var page = new ListTag();
        if (!root.contains("schema") || root.getInt("schema") == 1)
            for (int i = offset; i < Math.min(Math.min(rows.size(), MAX_RECORDS), offset + 20); i++) {
                var row = rows.getCompound(i);
                var longest = FishSpecimens.read(row.getCompound("longest"));
                var heaviest = FishSpecimens.read(row.getCompound("heaviest"));
                if (longest.isEmpty() || heaviest.isEmpty()) continue;
                var projected = new CompoundTag();
                projected.putString("species", longest.get().species()); projected.putString("model", longest.get().model());
                projected.putString("profileHash", longest.get().profileHash()); projected.putLong("count", row.getLong("count"));
                projected.put("longest", FishSpecimens.encode(longest.get())); projected.put("heaviest", FishSpecimens.encode(heaviest.get()));
                projected.putLong("longestAt", row.getLong("longestAt")); projected.putLong("heaviestAt", row.getLong("heaviestAt"));
                page.add(projected);
            }
        result.put("records", page); return result;
    }
}
