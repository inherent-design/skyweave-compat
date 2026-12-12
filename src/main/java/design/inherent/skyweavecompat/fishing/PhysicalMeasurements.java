package design.inherent.skyweavecompat.fishing;

import com.li64.tide.data.item.TideItemData;
import com.pockyl.handson_fishing.angler.Catches;
import com.wdiscute.starcatcher.fish.CatchInfo;
import design.inherent.skyweavecompat.mixin.fishing.StarcatcherMeasurementsAccess;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Future landings use native measurement fields; gameplay weight, grade, and old specimens keep their owners. */
public final class PhysicalMeasurements {
    public static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath("skyweave_compat", "fishing_measurements/default.json");
    private record Policy(PhysicalFishProfiles profiles, String digest) {}
    public record Prepared(PhysicalFishProfile.Estimate estimate, String profile, String digest) {}
    private static volatile Policy policy = new Policy(PhysicalFishProfiles.EMPTY, "absent");
    // Only the item bridges adjacent Tide and Starcatcher native landing calls. No player/world is retained.
    private static final Map<ItemStack, Prepared> pending = Collections.synchronizedMap(new WeakHashMap<>());
    private static final ThreadLocal<ItemStack> landing = new ThreadLocal<>();
    private PhysicalMeasurements() {}
    public static ItemStack beginLanding(ItemStack fish) { var previous = landing.get(); landing.set(fish); return previous; }
    public static void endLanding(ItemStack previous) { if (previous == null) landing.remove(); else landing.set(previous); }
    public static ItemStack landingFish() { return landing.get(); }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new Profiles()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> pending.clear());
        NeoForge.EVENT_BUS.addListener(FishRecords::clonePlayer);
    }

    public static Prepared prepare(ServerPlayer player, ItemStack fish) {
        var previous = pending.get(fish);if (previous != null) return previous;
        var specimen = FishSpecimens.read(fish);
        if (specimen.isPresent()) {
            var value = specimen.get();
            var prepared = new Prepared(new PhysicalFishProfile.Estimate(value.lengthCm(), value.massGrams()), value.species(), value.profileHash());
            pending.put(fish, prepared); return prepared;
        }
        // Unknown future snapshots and historical measured items must not acquire a guessed new body on recapture.
        if (FishSpecimens.hasData(fish)) return null;
        var selected = policy;
        var own = fish.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound("skyweave_compat");
        var key = com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO;
        if (own.contains("physical_measurements") || com.wdiscute.starcatcher.registry.SCDataComponents.has(fish, key)) {
            if (!com.wdiscute.starcatcher.registry.SCDataComponents.has(fish, key)) return null;
            var saved = com.wdiscute.starcatcher.registry.SCDataComponents.get(fish, key);
            var provenance = own.getCompound("physical_measurements");
            var prepared = new Prepared(new PhysicalFishProfile.Estimate(saved.size(), saved.weight()),
                    provenance.getString("profile"), provenance.getString("sha256"));
            pending.put(fish, prepared); return prepared;
        }
        if (!selected.profiles.lengths().isEmpty()) {
            // Native double-hook/bonus outputs have no fight. Their explicit median body is not another random roll.
            if (Catches.again(fish)) return null;
            double challenge = Math.max(0, Catches.weight(fish));
            bind(player, fish, challenge, 0, 0, "hof-secondary-unfought");
            return pending.get(fish);
        }
        String id = BuiltInRegistries.ITEM.getKey(fish.getItem()).toString();
        var entry = selected.profiles.fish().get(id);
        double weight = Catches.weight(fish);
        if (entry == null || !Double.isFinite(weight)
                || weight <= 0 && entry.profile().mode() != PhysicalFishProfile.Mode.MASSLESS) return null;
        var nativeProfile = StarcatcherMeasurementsAccess.skyweave$rolled().get(fish);
        if (nativeProfile == null) nativeProfile = StarcatcherMeasurementsAccess.skyweave$profile(player.level(), fish.getItem());
        if (nativeProfile == null || nativeProfile.catchInfo().fishEntryType() != CatchInfo.FishEntryType.FISH) return null;
        float grade = weight > 0 ? StarcatcherMeasurementsAccess.skyweave$grade(nativeProfile.sizeWeight(), (float) (weight * 453.59237)) : 50;
        double nativeSize = TideItemData.FISH_LENGTH.isPresent(fish) ? TideItemData.FISH_LENGTH.get(fish) : -1;
        // Extend only the native giant's visual factor beyond its ordinary maximum. Never write it back.
        double giant = Math.max(1, Catches.scale(fish) / Catches.LARGEST);
        var estimate = entry.estimate(nativeSize, grade, giant);
        var prepared = new Prepared(estimate, id, selected.digest);
        pending.put(fish, prepared);return prepared;
    }

    /** Called once after native species/gear fit and challenge settle, before any landed reward or record. */
    public static void bind(ServerPlayer player, ItemStack fish, double challengeWeight, double share, int power) {
        bind(player, fish, challengeWeight, share, power, "hof-hook");
    }
    private static void bind(ServerPlayer player, ItemStack fish, double challengeWeight, double share, int power, String origin) {
        var selected = policy;
        String id = BuiltInRegistries.ITEM.getKey(fish.getItem()).toString();
        var lengths = selected.profiles.lengths().get(id);
        var entry = selected.profiles.fish().get(id);
        if (lengths == null || entry == null || FishSpecimens.hasData(fish) || !Double.isFinite(challengeWeight) || challengeWeight < 0) return;
        var old = fish.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound("skyweave_compat");
        if (old.contains("physical_measurements") || com.wdiscute.starcatcher.registry.SCDataComponents.has(fish,
                com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO)) return;
        var profile = StarcatcherMeasurementsAccess.skyweave$rolled().get(fish);
        if (profile == null) profile = StarcatcherMeasurementsAccess.skyweave$profile(player.level(), fish.getItem());
        if (profile == null || profile.catchInfo().fishEntryType() != CatchInfo.FishEntryType.FISH) return;
        double low = Catches.minWeight(fish.getItem()), high = Catches.maxWeight(fish.getItem());
        double rank = challengeWeight > 0 && high > low ? Math.clamp((challengeWeight - low) / (high - low), 0, 1) : .5;
        if (lengths.typicalLowCm() == lengths.typicalHighCm()) rank = .5;
        boolean giant = share > 1;
        double scale = giant ? Math.max(1, Catches.scale(fish.getItem(), challengeWeight) / Catches.LARGEST) : 1;
        var estimate = entry.prospective(lengths, rank, scale);
        double score = FishSizeRank.project(rank, giant, estimate.sizeCm(), lengths.maximumCm(), selected.profiles.giantStartRank());
        var value = new FishSpecimen(java.util.UUID.randomUUID(), id, selected.profiles.model(), selected.digest,
                estimate.sizeCm(), estimate.massGrams(), score, challengeWeight, power,
                FishSizeRank.nativeGrade(score, selected.profiles.giantStartRank()), giant, profile.rarity().name(), false, origin,
                selected.profiles.giantStartRank());
        FishSpecimens.write(fish, value);
        FishModelEpochs.activated(player, selected.digest);
        pending.put(fish, new Prepared(estimate, id, selected.digest));
    }

    /** Native unfought bonus outputs get distinct median specimens; no counter, golden roll, or reward is replayed. */
    public static void secondary(ServerPlayer player, ItemStack fish) {
        if (FishSpecimens.hasData(fish)) return;
        var prepared = prepare(player, fish);
        if (prepared == null) return;
        FishSpecimens.read(fish).ifPresent(value -> {
            var profile = StarcatcherMeasurementsAccess.skyweave$profile(player.level(), fish.getItem());
            if (profile != null && com.wdiscute.starcatcher.SCConfig.SAVE_DATA_TO_ITEMS.get())
                com.wdiscute.starcatcher.registry.SCDataComponents.set(fish,
                        com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO,
                        new com.wdiscute.starcatcher.data.CaughtFishInfo((float) value.lengthCm(), (float) value.massGrams(), value.rewardGrade(), profile.rarity()));
        });
        finish(fish);
    }

    public static Prepared pending(ItemStack fish) { return pending.get(fish); }
    public static void finish(ItemStack fish) { pending.remove(fish); }

    /** Supplemental provenance only: native Tide/Starcatcher components still store the actual measurements. */
    public static void mark(ItemStack fish, Prepared prepared) {
        var provenance = new CompoundTag();provenance.putInt("schema", 1);
        provenance.putString("profile", prepared.profile);provenance.putString("sha256", prepared.digest);
        CustomData.update(DataComponents.CUSTOM_DATA, fish, root -> {
            var own = root.getCompound("skyweave_compat");own.put("physical_measurements", provenance);
            root.put("skyweave_compat", own);
        });
    }

    private static final class Profiles extends SimplePreparableReloadListener<Policy> {
        @Override protected Policy prepare(ResourceManager manager, ProfilerFiller profiler) {
            var resource = manager.getResource(FILE);
            if (resource.isEmpty()) return new Policy(PhysicalFishProfiles.EMPTY, "absent");
            try (var input = resource.get().open()) {
                byte[] bytes = input.readNBytes(4 * 1024 * 1024 + 1);
                if (bytes.length > 4 * 1024 * 1024) throw new IllegalArgumentException("Profile exceeds 4 MiB");
                var parsed = design.inherent.skyweavecompat.configuration.ConfigJson.object(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
                var profiles = PhysicalFishProfiles.parse(parsed);
                for (var row : profiles.fish().entrySet()) {
                    var entry = row.getValue();
                    try {
                        var length = profiles.lengths().get(row.getKey());
                        if (length == null) {
                            entry.estimate(entry.fallbackLowCm(), 100, 1);
                            entry.estimate(entry.fallbackHighCm(), 0, Catches.GIANT_SCALE_MAX / Catches.LARGEST);
                        } else {
                            entry.prospective(length, 0, 1);
                            entry.prospective(length, 1, Catches.GIANT_SCALE_MAX / Catches.LARGEST);
                        }
                    } catch (RuntimeException failure) {
                        throw new IllegalArgumentException("fish." + row.getKey() + ": " + failure.getMessage(), failure);
                    }
                }
                return new Policy(profiles, com.google.common.hash.Hashing.sha256().hashBytes(bytes).toString());
            } catch (java.io.IOException | RuntimeException failure) {
                throw new IllegalArgumentException("Physical fishing profile data/" + FILE.getNamespace() + "/" + FILE.getPath()
                        + " from " + resource.get().sourcePackId() + " rejected: " + failure.getMessage()
                        + ". Correct the profile and reload data, or disable fishing.physical_measurements.", failure);
            }
        }
        @Override protected void apply(Policy next, ResourceManager manager, ProfilerFiller profiler) {
            policy = next;pending.clear();
        }
    }
}
