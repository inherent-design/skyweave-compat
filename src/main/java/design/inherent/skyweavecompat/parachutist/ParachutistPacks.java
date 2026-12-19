/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import com.mojang.logging.LogUtils;
import design.inherent.skyweavecompat.Feature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/** Admit separately authored policy data only while its immutable gameplay selection is active. */
final class ParachutistPacks {
    private record Policy(String name, String title, Feature feature, long bytes, String sha256, String treeSha256) {}
    private static final Policy EQUIPMENT = new Policy("parachutist-equipment", "Skyweave Canopy Assembly equipment",
            Feature.PARACHUTIST_EQUIPMENT, 10937,
            "899ebae03ca03509c53ed104f5f00c7dd657bda8534a22ef5f313699d0843eda",
            "3d07aee08a9e47705fbeace5d9a84e4dabee115e1dd1925232737365d7026b16");
    private static final Policy DRINK = new Policy("parachutist-red-bull-removal", "Skyweave Red Bull removal",
            Feature.PARACHUTIST_RED_BULL, 5214,
            "0937d43af99a7e28e3770e3550379e98e59f0955024c0ee9ded5d96890c4c069",
            "8b9ae131519614f8ee6868cf8ad1282310eb55bee9abb0ccaf29184582598e41");

    private static final Policy ICONS = new Policy("canopy-assembly-icons", "Skyweave Canopy Assembly icons",
            Feature.PARACHUTIST_EQUIPMENT, 14880,
            "4841e17e68d50c9f50f89c28be0f8ddaf9578c31a9b24c595765bd4ea69dad95",
            "b8cc6b23ecdc278a58771d7e0cc6f434dfa6ebdab27d29fb2e4e051e710cac0c");

    private ParachutistPacks() {}

    static void register(AddPackFindersEvent event, boolean drink, boolean equipment) {
        if (event.getPackType() == PackType.CLIENT_RESOURCES) {
            if (equipment) add(event, ICONS);
        } else if (event.getPackType() == PackType.SERVER_DATA) {
            if (equipment) add(event, EQUIPMENT);
            if (drink) add(event, DRINK);
        }
    }

    private static void add(AddPackFindersEvent event, Policy policy) {
        event.addRepositorySource(consumer -> {
            Path path = FMLPaths.CONFIGDIR.get().resolve("skyweave/data-packs/" + policy.name + ".zip");
            try {
                Path embedded = ModList.get().getModContainerById("skyweave_resource_patches")
                        .map(mod -> mod.getModInfo().getOwningFile().getFile().findResource("packs", policy.name)).orElse(null);
                Pack.ResourcesSupplier resources;
                if (embedded != null && Files.exists(embedded, LinkOption.NOFOLLOW_LINKS)) {
                    if (!ResourcePackDigest.sha256(embedded).equals(policy.treeSha256)) {
                        LogUtils.getLogger().error("{} pack was not loaded: bundled resources do not match this Compat version. Restore matching Resource Patches or disable {} and restart.",
                                policy.title, policy.feature.key);
                        return;
                    }
                    resources = new PathPackResources.PathResourcesSupplier(embedded);
                } else {
                    // Keep public consumers and older pack exports interoperable during migration.
                    if (!Files.isRegularFile(path) || Files.size(path) != policy.bytes || !matches(path, policy.sha256)) {
                        LogUtils.getLogger().error("{} pack was not loaded: {} is missing or does not match this Compat version. Restore matching modpack files or disable {} and restart.",
                                policy.title, path, policy.feature.key);
                        return;
                    }
                    resources = new FilePackResources.FileResourcesSupplier(path);
                }
                var pack = Pack.readMetaAndCreate(new PackLocationInfo("skyweave_compat/" + policy.name,
                                Component.literal(policy.title), PackSource.BUILT_IN, Optional.empty()),
                        resources, event.getPackType(),
                        new PackSelectionConfig(true, Pack.Position.TOP, false));
                if (pack != null) consumer.accept(pack);
            } catch (IOException failure) {
                LogUtils.getLogger().error("Could not read {} pack at {}. Restore matching modpack files or disable {} and restart.",
                        policy.title, path, policy.feature.key, failure);
            }
        });
    }

    private static boolean matches(Path path, String expected) throws IOException {
        try { return expected.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
