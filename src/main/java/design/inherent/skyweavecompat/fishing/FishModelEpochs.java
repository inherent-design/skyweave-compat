package design.inherent.skyweavecompat.fishing;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Freeze tournaments already running at a model's first prospective catch onto their native scoring basis. */
public final class FishModelEpochs extends SavedData {
    private static final Factory<FishModelEpochs> FACTORY = new Factory<>(FishModelEpochs::new, FishModelEpochs::load);
    private final Map<String, Long> activated = new HashMap<>();
    private CompoundTag unknown;
    public static long activated(ServerPlayer player, String hash) {
        var data = player.server.overworld().getDataStorage().computeIfAbsent(FACTORY, "skyweave_compat_fishing_models");
        if (data.unknown != null) return Long.MAX_VALUE;
        if (!data.activated.containsKey(hash)) {
            if (data.activated.size() >= 64) return Long.MAX_VALUE;
            data.activated.put(hash, System.currentTimeMillis()); data.setDirty();
        }
        return data.activated.get(hash);
    }
    private static FishModelEpochs load(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new FishModelEpochs();
        if (tag.getInt("schema") != 1) { result.unknown = tag.copy(); return result; }
        var epochs = tag.getCompound("epochs");
        if (epochs.size() > 64) { result.unknown = tag.copy(); return result; }
        for (var key : epochs.getAllKeys()) {
            if (!key.matches("[a-f0-9]{64}") || epochs.getLong(key) < 0) { result.unknown = tag.copy(); result.activated.clear(); return result; }
            result.activated.put(key, epochs.getLong(key));
        }
        return result;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (unknown != null) return unknown.copy();
        tag.putInt("schema", 1); var epochs = new CompoundTag(); activated.forEach(epochs::putLong); tag.put("epochs", epochs); return tag;
    }
}
