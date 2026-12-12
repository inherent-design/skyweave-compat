/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import punchy.api.PunchyApi;

/** Pack-owned presentation; the original native controller retains charge/release and item authority. */
public final class PackageGestures {
    public static final String PACK_ID = "skyweave_compat/package-gestures";
    public static final String SHA256 = "77198019fcfa40e8c0222029ea520128e750476c78318e37e65e64ea5aa4b6bf";
    private static final Set<String> ITEMS = Set.of("create:cardboard_package_10x8", "create:cardboard_package_10x12",
            "create:cardboard_package_12x10", "create:cardboard_package_12x12");
    private static final List<ResourceLocation> RESOURCES = List.of(
            ResourceLocation.parse("skyweave_compat:animation/package_gestures.json"),
            ResourceLocation.parse("minecraft:punchy/compat/zzz_skyweave_package_gestures.json"),
            ResourceLocation.parse("minecraft:punchy/animations/skyweave_package_gestures.animation.json"),
            ResourceLocation.parse("punchy_moves:compat/zzz_skyweave_package_gestures.json"),
            ResourceLocation.parse("punchy_moves:animations/skyweave_package_gestures.json"));

    private PackageGestures() {}

    public static void registerRole() {
        PunchyApi.itemRole("skyweave_compat:create_packages", (candidate, role) ->
                "thrown_charge".equals(role) && candidate instanceof ItemStack stack && owns(stack) ? Boolean.TRUE : null);
    }

    public static void registerPack(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        event.addRepositorySource(consumer -> {
            Path path = FMLPaths.CONFIGDIR.get().resolve("skyweave/animation-packs/package-gestures.zip");
            if (!Files.isRegularFile(path)) return;
            try {
                if (!matches(path)) {
                    LogUtils.getLogger().error("Package gestures were not loaded: {} does not match this Compat version. Restore matching modpack files or disable punchy.create_package_gestures and restart.", path);
                    return;
                }
                var pack = Pack.readMetaAndCreate(new PackLocationInfo(PACK_ID, Component.literal("Skyweave package gestures"),
                        PackSource.BUILT_IN, Optional.empty()), new FilePackResources.FileResourcesSupplier(path),
                        PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, false));
                if (pack != null) consumer.accept(pack);
            } catch (IOException failure) {
                LogUtils.getLogger().error("Could not read package gestures at {}. Restore matching modpack files or disable punchy.create_package_gestures and restart.", path, failure);
            }
        });
    }

    static boolean matches(Path path) throws IOException {
        try { return SHA256.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    private static boolean owns(ItemStack stack) {
        if (stack.isEmpty() || !ITEMS.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) return false;
        var resources = Minecraft.getInstance().getResourceManager();
        return RESOURCES.stream().allMatch(id -> resources.getResource(id).filter(r -> r.sourcePackId().equals(PACK_ID)).isPresent());
    }
}
