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
import java.util.function.Function;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import punchy.api.PunchyApi;

/** Presentation only; Cookery owns native use, release timing, and whole-stack conversion. */
public final class DoughGestures {
    public static final String PACK_ID = "skyweave_compat/dough-gestures";
    // Existing independently authored v5 bytes; resource naming remains stable until pack handoff.
    public static final String SHA256 = "9a4d53b7de404c9d5d37ae5a8db25e794bb812c954a3f669e825c2d3402a5cab";
    private static final String API = "skyweave_compat:cookery_dough/";
    private static final String ITEM = "kaleidoscope_cookery:raw_dough";
    static final List<ResourceLocation> RESOURCES = List.of(
            ResourceLocation.parse("skyweave_compat:animation/dough_trial.json"),
            ResourceLocation.parse("minecraft:punchy/compat/zzz_skyweave_dough_trial.json"),
            ResourceLocation.parse("minecraft:punchy/animations/skyweave_dough_trial.animation.json"),
            ResourceLocation.parse("punchy_moves:compat/zzz_skyweave_dough_trial.json"),
            ResourceLocation.parse("punchy_moves:animations/skyweave_dough_trial.json"));

    private DoughGestures() {}

    public static void registerPack(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        event.addRepositorySource(consumer -> {
            Path path = FMLPaths.CONFIGDIR.get().resolve("skyweave/animation-packs/dough-gestures.zip");
            if (!Files.isRegularFile(path)) return;
            try {
                if (!matches(path)) {
                    LogUtils.getLogger().error("Dough gestures were not loaded: {} does not match this Compat version. Restore matching modpack files or disable punchy.cookery_dough_gestures and restart.", path);
                    return;
                }
                var pack = Pack.readMetaAndCreate(new PackLocationInfo(PACK_ID, Component.literal("Skyweave dough gestures"),
                        PackSource.BUILT_IN, Optional.empty()), new FilePackResources.FileResourcesSupplier(path),
                        PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.TOP, false));
                if (pack != null) consumer.accept(pack);
            } catch (IOException failure) {
                LogUtils.getLogger().error("Could not read dough gestures at {}. Restore matching modpack files or disable punchy.cookery_dough_gestures and restart.", path, failure);
            }
        });
    }

    static boolean matches(Path path) throws IOException {
        try { return SHA256.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    public static void registerDrivers() {
        // Named public callbacks replace by identity; no retained player, stack, release, or clip state.
        PunchyApi.driveClip(API + "main", player -> drive(player, true));
        PunchyApi.driveClip(API + "off", player -> drive(player, false));
        PunchyApi.offArmVisibility(API + "support", player -> {
            Use use = currentUse();
            return supportVisibility(player, use, ownsResources());
        });
    }

    private static PunchyApi.ClipRequest drive(Object player, boolean mainHand) {
        return request(player, currentUse(), mainHand, ownsResources());
    }

    private static boolean ownsResources() {
        var resources = Minecraft.getInstance().getResourceManager();
        return ownsResources(id -> resources.getResource(id).map(resource -> resource.sourcePackId()).orElse(null));
    }

    static boolean ownsResources(Function<ResourceLocation, String> source) {
        return RESOURCES.stream().allMatch(id -> PACK_ID.equals(source.apply(id)));
    }

    /** One callback's native observations, never cached across frames or world/player changes. */
    record Use(Object player, Object world, Object playerWorld, boolean screenOpen, boolean firstPerson,
               boolean using, String item, boolean sameStack, boolean mainHand, boolean supportEmpty,
               int ticks, float partialTick) {}

    private static Use currentUse() {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return null;
        var hand = player.getUsedItemHand();
        var stack = player.getUseItem();
        var held = player.getItemInHand(hand);
        return new Use(player, mc.level, player.level(), mc.screen != null, mc.options.getCameraType().isFirstPerson(),
                player.isUsingItem(), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                !stack.isEmpty() && stack.getCount() == held.getCount() && ItemStack.isSameItemSameComponents(stack, held),
                hand == InteractionHand.MAIN_HAND,
                player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty(),
                player.getTicksUsingItem(), mc.getTimer().getGameTimeDeltaPartialTick(false));
    }

    static boolean active(Object player, Use use, boolean resourcesOwned) {
        return use != null && player != null && player == use.player()
                && use.world() != null && use.world() == use.playerWorld()
                && !use.screenOpen() && use.firstPerson() && use.using()
                && ITEM.equals(use.item()) && use.sameStack() && resourcesOwned;
    }

    static Boolean supportVisibility(Object player, Use use, boolean resourcesOwned) {
        return active(player, use, resourcesOwned) && use.mainHand() && use.supportEmpty() ? Boolean.TRUE : null;
    }

    static PunchyApi.ClipRequest request(Object player, Use use, boolean mainHand, boolean resourcesOwned) {
        if (!active(player, use, resourcesOwned) || use.mainHand() != mainHand) return null;
        float progress = Math.min(1, (use.ticks() + use.partialTick()) / 30f);
        var request = PunchyApi.ClipRequest.named("skyweave_dough_fp_charge" + (use.supportEmpty() ? "" : "_one"))
                // Native main/off selection preserves the player's physical dominant-arm preference.
                .hand(mainHand).priority(use.supportEmpty() ? PunchyApi.CLIP_TWO_HANDED : PunchyApi.CLIP_USE)
                .blendIn(.12f).blendOut(.12f).followProgress(progress).holdLastFrame();
        if (use.supportEmpty()) request.bothArms();
        return request;
    }
}
