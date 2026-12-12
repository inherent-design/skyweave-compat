package design.inherent.skyweavecompat.fishing;

import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Versioned value carried by the real item/bucket/entity copy. Unknown or malformed data is retained, never guessed. */
public final class FishSpecimens {
    public static final String KEY = "fish_specimen";
    public static final String ENTITY_KEY = "skyweave_compat_fish_specimen";
    private FishSpecimens() {}

    public static boolean hasData(ItemStack fish) { return own(fish).contains(KEY); }
    private static CompoundTag own(ItemStack fish) {
        return fish.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound("skyweave_compat");
    }
    public static Optional<FishSpecimen> read(ItemStack fish) {
        return read(own(fish).getCompound(KEY));
    }
    public static Optional<FishSpecimen> read(CompoundTag tag) {
        if (!tag.contains("schema", Tag.TAG_INT) || tag.getInt("schema") != FishSpecimen.SCHEMA || !tag.hasUUID("id")
                || !tag.contains("challengePower", Tag.TAG_INT) || !tag.contains("giant", Tag.TAG_BYTE)
                || !tag.contains("golden", Tag.TAG_BYTE)) return Optional.empty();
        try {
            for (String key : new String[]{"lengthCm", "massGrams", "referenceRank", "challengeWeight", "challengePower", "rewardGrade"})
                if (!tag.contains(key, Tag.TAG_ANY_NUMERIC)) return Optional.empty();
            if (tag.contains("giantStartRank") && !tag.contains("giantStartRank", Tag.TAG_DOUBLE)) return Optional.empty();
            return Optional.of(new FishSpecimen(tag.getUUID("id"), tag.getString("species"), tag.getString("model"),
                    tag.getString("profileHash"), tag.getDouble("lengthCm"), tag.getDouble("massGrams"),
                    tag.getDouble("referenceRank"), tag.getDouble("challengeWeight"), tag.getInt("challengePower"),
                    tag.getFloat("rewardGrade"), tag.getBoolean("giant"), tag.getString("baseRarity"),
                    tag.getBoolean("golden"), tag.getString("origin"), tag.contains("giantStartRank") ? tag.getDouble("giantStartRank") : 1));
        } catch (IllegalArgumentException invalid) { return Optional.empty(); }
    }
    public static CompoundTag encode(FishSpecimen fish) {
        var tag = new CompoundTag();
        tag.putInt("schema", FishSpecimen.SCHEMA); tag.putUUID("id", fish.id());
        tag.putString("species", fish.species()); tag.putString("model", fish.model()); tag.putString("profileHash", fish.profileHash());
        tag.putDouble("lengthCm", fish.lengthCm()); tag.putDouble("massGrams", fish.massGrams());
        tag.putDouble("referenceRank", fish.referenceRank()); tag.putDouble("challengeWeight", fish.challengeWeight());
        tag.putInt("challengePower", fish.challengePower()); tag.putFloat("rewardGrade", fish.rewardGrade());
        tag.putBoolean("giant", fish.giant()); tag.putString("baseRarity", fish.baseRarity());
        tag.putBoolean("golden", fish.golden()); tag.putString("origin", fish.origin());
        if (fish.giantStartRank() < 1) tag.putDouble("giantStartRank", fish.giantStartRank());
        return tag;
    }
    public static void write(ItemStack stack, FishSpecimen specimen) {
        if (hasData(stack) && read(stack).isEmpty()) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
            var own = root.getCompound("skyweave_compat");
            var previous = own.getCompound(KEY);
            var encoded = encode(specimen);
            if (previous.hasUUID("id") && previous.getUUID("id").equals(specimen.id())) {
                previous.merge(encoded); own.put(KEY, previous);
            } else own.put(KEY, encoded);
            root.put("skyweave_compat", own);
        });
    }
}
