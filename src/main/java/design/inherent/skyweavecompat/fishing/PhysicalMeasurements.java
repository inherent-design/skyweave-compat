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
    private PhysicalMeasurements() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new Profiles()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> pending.clear());
    }

    public static Prepared prepare(ServerPlayer player, ItemStack fish) {
        var previous = pending.get(fish);if (previous != null) return previous;
        var selected = policy;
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
                var parsed = net.minecraft.util.GsonHelper.parse(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
                var profiles = PhysicalFishProfiles.parse(parsed);
                for (var row : profiles.fish().entrySet()) {
                    var entry = row.getValue();
                    try {
                        entry.estimate(entry.fallbackLowCm(), 100, 1);
                        entry.estimate(entry.fallbackHighCm(), 0, Catches.GIANT_SCALE_MAX / Catches.LARGEST);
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
