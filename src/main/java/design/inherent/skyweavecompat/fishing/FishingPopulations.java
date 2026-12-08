package design.inherent.skyweavecompat.fishing;

import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import design.inherent.skyweavecompat.mixin.fishing.CatchPoolAccess;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Native eligibility and lazy construction stay upstream; this owns only the common population draw. */
public final class FishingPopulations {
    public static final TagKey<Item> JUNK = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("skyweave_compat", "fishing_junk"));
    private static volatile LocalCatchResolver.Policy policy = LocalCatchResolver.Policy.DEFAULT;
    private static boolean warnedUnidentified;
    private FishingPopulations() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new Profiles()));
    }

    /** Marker travels only between the adjacent two native reroll calls; no thread-local or cross-cast state. */
    public static final class UnifiedLoot extends ArrayList<ItemStack> {
        private UnifiedLoot(List<ItemStack> items) { super(items); }
    }

    public static boolean waterBudget(List<ItemStack> nativeLoot) {
        return !nativeLoot.isEmpty() && (fish(nativeLoot.getFirst()) || nativeLoot.getFirst().is(JUNK));
    }

    private static boolean fish(ItemStack stack) {
        // Starcatcher deliberately excludes eels, crabs, and shrimp from Minecraft's
        // fish tag. The rod owner's explicit species recognition remains authoritative.
        return stack.is(ItemTags.FISHES) || com.pockyl.handson_fishing.angler.FishTraits.known(stack.getItem());
    }

    public static List<ItemStack> water(TackleEntity tackle, List<ItemStack> nativeLoot,
            CatchPool tide, CatchPool starcatcher, RandomSource random) {
        if (nativeLoot.isEmpty()) return new UnifiedLoot(nativeLoot);
        var first = nativeLoot.getFirst();
        LocalCatchResolver.Budget budget;
        if (first.is(JUNK)) budget = LocalCatchResolver.Budget.JUNK;
        else if (fish(first)) budget = LocalCatchResolver.Budget.FISH;
        else return null; // Native treasure, events, and unclassified foreign loot retain their owner.
        var candidates = candidates(tide, starcatcher);
        if (candidates == null) return null;
        candidates.add(new LocalCatchResolver.Candidate<>(BuiltInRegistries.ITEM.getKey(first.getItem()).toString(),
                BuiltInRegistries.ITEM.getKey(first.getItem()).getNamespace(), budget, 1, () -> first));
        var chosen = pick(tackle, candidates, budget, LocalCatchResolver.Medium.WATER, random);
        var result = new ArrayList<>(nativeLoot);
        if (chosen.isEmpty()) result.removeFirst();
        else result.set(0, chosen);
        return new UnifiedLoot(result);
    }

    public static ItemStack air(TackleEntity tackle, CatchPool tide, CatchPool starcatcher, RandomSource random) {
        var candidates = candidates(tide, starcatcher);
        if (candidates == null) return null;
        // These labels describe the tackle location; native sky/void conditions have
        // already admitted each row and are not replaced by this locality boundary.
        var medium = tackle.getY() < tackle.level().getMinBuildHeight()
                ? LocalCatchResolver.Medium.VOID : LocalCatchResolver.Medium.SKY;
        return pick(tackle, candidates, LocalCatchResolver.Budget.FISH, medium, random);
    }

    public static List<ItemStack> lava(TackleEntity tackle, List<ItemStack> nativeFish,
            CatchPool tide, CatchPool starcatcher, RandomSource random) {
        var candidates = candidates(tide, starcatcher);
        if (candidates == null) return null;
        if (!nativeFish.isEmpty()) {
            var first = nativeFish.getFirst();
            var id = BuiltInRegistries.ITEM.getKey(first.getItem());
            candidates.add(new LocalCatchResolver.Candidate<>(id.toString(), id.getNamespace(),
                    LocalCatchResolver.Budget.FISH, 1, () -> first));
        }
        var chosen = pick(tackle, candidates, LocalCatchResolver.Budget.FISH, LocalCatchResolver.Medium.LAVA, random);
        if (chosen.isEmpty()) return List.of();
        var result = new ArrayList<>(nativeFish);
        if (result.isEmpty()) result.add(chosen); else result.set(0, chosen);
        return result;
    }

    private static ItemStack pick(TackleEntity tackle, List<LocalCatchResolver.Candidate<ItemStack>> candidates,
            LocalCatchResolver.Budget budget, LocalCatchResolver.Medium medium, RandomSource random) {
        if (!(tackle.level() instanceof ServerLevel level) || !level.hasChunkAt(tackle.blockPosition())) return ItemStack.EMPTY;
        var biome = level.getBiome(tackle.blockPosition()).unwrapKey().map(key -> key.location().toString()).orElse("unknown");
        var place = new LocalCatchResolver.Place(level.getSeed(), level.dimension().location().toString(),
                biome, medium, tackle.blockPosition().getX(), tackle.blockPosition().getZ());
        return LocalCatchResolver.choose(candidates, budget, place, policy, random.nextDouble())
                .map(candidate -> candidate.create().get()).orElse(ItemStack.EMPTY);
    }

    private static List<LocalCatchResolver.Candidate<ItemStack>> candidates(CatchPool... pools) {
        var result = new ArrayList<LocalCatchResolver.Candidate<ItemStack>>();
        for (var pool : pools) {
            var view = (CatchPoolAccess)(Object)pool;
            var factories = view.skyweave$results();
            var weights = view.skyweave$weights();
            for (int i = 0; i < factories.size(); i++) {
                if (!(factories.get(i) instanceof NativeCatch named)) {
                    if (!warnedUnidentified) {
                        warnedUnidentified = true;
                        com.mojang.logging.LogUtils.getLogger().warn("Fishing population adapter retained the native roll: an eligible catch has no captured identity. Review the installed fishing integrations or disable fishing.local_populations.");
                    }
                    return null; // Preserve an unrecognized integration rather than dropping its factory.
                }
                result.add(new LocalCatchResolver.Candidate<>(named.item(), named.provider(), named.budget(),
                        weights.get(i), named));
            }
        }
        return result;
    }

    private static final class Profiles extends SimplePreparableReloadListener<LocalCatchResolver.Policy> {
        private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(
                "skyweave_compat", "fishing_populations/default.json");

        @Override protected LocalCatchResolver.Policy prepare(ResourceManager manager, ProfilerFiller profiler) {
            var resource = manager.getResource(FILE);
            if (resource.isEmpty()) return LocalCatchResolver.Policy.DEFAULT;
            // The generic JSON-directory loader logs and skips malformed files.
            // Read our winning profile directly: broken is distinct from absent.
            try (var reader = resource.get().openAsReader()) {
                var value = net.minecraft.util.GsonHelper.parse(reader);
                if (value == null) throw new IllegalArgumentException("Expected a JSON object");
                if (!value.keySet().equals(java.util.Set.of("schema", "regionWidth", "residentFraction", "visitorWeight"))
                        || value.get("schema").getAsBigDecimal().intValueExact() != 1)
                    throw new IllegalArgumentException("Expected schema 1 and exactly regionWidth, residentFraction, and visitorWeight");
                return new LocalCatchResolver.Policy(value.get("regionWidth").getAsBigDecimal().intValueExact(),
                        value.get("residentFraction").getAsDouble(), value.get("visitorWeight").getAsDouble());
            } catch (java.io.IOException | RuntimeException failure) {
                throw new IllegalArgumentException("Fishing population profile data/" + FILE.getNamespace() + "/" + FILE.getPath()
                        + " from " + resource.get().sourcePackId() + " rejected: " + failure.getMessage()
                        + ". Correct the profile and reload data.", failure);
            }
        }

        @Override protected void apply(LocalCatchResolver.Policy next, ResourceManager manager, ProfilerFiller profiler) {
            policy = next; // Publish only after the complete profile passes validation.
        }
    }
}
