/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Actual native item/effect/event/tab/data control; no real connection, UI, or flight claim. */
public final class ParachutistContentProbe {
    private MinecraftServer pending;
    public ParachutistContentProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> {
            if (pending != event.getServer()) return;
            var server = pending; pending = null;
            if (System.getProperty("neighbors.probe.parachutistWingsuit", "").equals("entity-reload")) {
                new CuriosEntityReloadProbe(server); return;
            }
            run(server);
        });
    }
    private static void run(MinecraftServer server) {
        var report = new JsonObject();
        boolean repaired = System.getProperty("neighbors.probe.parachutistContent").equals("repaired");
        report.addProperty("expectedPolicy", repaired);
        try {
            if (!System.getProperty("neighbors.probe.canopyCreateAutomation", "").isEmpty()) {
                report.add("nativeCreateAutomation", CanopyCreateAutomationProbe.run(server));
                report.addProperty("passed", true); return;
            }
            if (!OptionalIntegrations.enabled(Feature.PARACHUTIST_BACKPACK)) {
                var moduleItem = design.inherent.skyweavecompat.parachutist.CanopyModule.item();
                check(moduleItem.getClass() == net.minecraft.world.item.Item.class, "Inactive module loaded native upgrade implementation");
                check(server.getRecipeManager().byKey(ResourceLocation.parse("skyweave_compat:canopy_upgrade")).isEmpty()
                        && server.getRecipeManager().byKey(ResourceLocation.parse("skyweave_compat:canopy_upgrade_dismantle")).isEmpty(), "Inactive module exposed recipes");
                var blankItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse("travelersbackpack:blank_upgrade"));
                var canopyItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachute"));
                if (blankItem != Items.AIR && canopyItem != Items.AIR) {
                    var canopy = new ItemStack(canopyItem); canopy.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Passive saved canopy"));
                    var blank = new ItemStack(blankItem); blank.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Passive saved blank"));
                    var module = design.inherent.skyweavecompat.parachutist.CanopyModule.create(canopy, blank);
                    var restored = ItemStack.parse(server.registryAccess(), module.save(server.registryAccess())).orElseThrow();
                    check(ItemStack.matches(module, restored), "Passive module native codec changed saved payload");
                    report.addProperty("inactiveModuleNativeSaveCodecCustody", true);
                }
                report.addProperty("inactiveModulePassiveIdentityNoRecipes", true);
            }
            if (System.getProperty("neighbors.probe.parachutistWingsuit", "").equals("recipe-viewer")) {
                CanopyRecipeProbe.run(server, report); report.addProperty("passed", true); return;
            }
            if (java.util.Set.of("assembly", "environment").contains(System.getProperty("neighbors.probe.parachutistWingsuit", ""))) {
                report.add("canopyAssembly", CanopyAssemblyProbe.run(server));
                if (Boolean.getBoolean("neighbors.probe.backpackPlacement"))
                    BackpackPlacementProbe.run(server, report);
                if (System.getProperty("neighbors.probe.parachutistWingsuit").equals("environment")) {
                    var environment = CanopyEnvironmentProbe.run(server); report.add("canopyEnvironment", environment);
                    check(environment.get("passed").getAsBoolean(), "Open canopy did not stow for native climbing/ride ownership");
                }
                report.addProperty("passed", true);
                report.addProperty("scope", "Separate Canopy Assembly native kernel; old retirement assertions are not run");
                return;
            }
            if (System.getProperty("neighbors.probe.parachutistWingsuit", "").equals("crafting")) {
                report.add("nativeCanopyCrafting", CanopyCraftingProbe.run(server));
                report.addProperty("passed", true);
                report.addProperty("scope", "Separate native crafting-menu debit/remainder kernel; no flight or connected-screen claim");
                return;
            }
            if (System.getProperty("neighbors.probe.parachutistWingsuit", "").equals("release")) {
                var release = CanopyChargedReleaseProbe.run(server); report.add("nativeChargedRelease", release);
                check(release.get("passed").getAsBoolean(), "Charged wing release before next actor tick produced ordinary effects");
                report.addProperty("passed", true);
                report.addProperty("scope", "Separate native actor charged-release boundary; no client packet scheduling claim");
                return;
            }
            if (!System.getProperty("neighbors.probe.parachutistEquipmentDisk", "").isEmpty()) {
                report.add("nativeEquipmentDisk", ParachutistEquipmentDiskProbe.run(server));
                report.addProperty("scope", "Separate native player-data disk kernel; unrelated content/use/recipe kernels are not run");
                report.addProperty("passed", true);
                return;
            }
            if (!System.getProperty("neighbors.probe.parachutistData", "").isEmpty())
                report.add("dataPolicy", ParachutistDataProbe.run(server));
            check(OptionalIntegrations.enabled(Feature.PARACHUTIST_RED_BULL) == repaired, "Actual policy selection differs");
            var id = ResourceLocation.parse("parachutist:red_bull");
            var item = BuiltInRegistries.ITEM.get(id);
            check(item != Items.AIR, "Native item registration missing");
            var player = FakePlayerFactory.getMinecraft(server.overworld());
            player.getAbilities().instabuild = false;
            player.removeAllEffects();
            var stack = item.getDefaultInstance();
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STONE, 3));
            var event = new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
            NeoForge.EVENT_BUS.post(event);
            check(event.isCanceled() == repaired, "Native right-click event policy differs");
            // Direct original Item.use also reaches native Start, independently of the right-click event.
            stack.use(server.overworld(), player, InteractionHand.MAIN_HAND);
            boolean began = player.isUsingItem();
            check(began != repaired, "Original native use start differs");
            if (began) {
                var complete = LivingEntity.class.getDeclaredMethod("completeUsingItem");
                complete.setAccessible(true); complete.invoke(player);
            }
            check(player.hasEffect(MobEffects.MOVEMENT_SPEED) != repaired, "Original drink effect policy differs");
            check(repaired ? player.getMainHandItem().is(item) && player.getMainHandItem().getCount() == 1
                    : player.getMainHandItem().is(Items.GLASS_BOTTLE), "Native drink custody differs");
            check(player.getOffhandItem().is(Items.STONE) && player.getOffhandItem().getCount() == 3, "Foreign hand changed");
            report.addProperty("nativeDrinkBegan", began);
            report.addProperty("nativeDrinkSpeedEffect", player.hasEffect(MobEffects.MOVEMENT_SPEED));
            report.addProperty("nativeDrinkCustody", true);

            player.removeAllEffects();
            var ordinary = new ItemStack(Items.POTION);
            ordinary.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.SWIFTNESS));
            player.setItemInHand(InteractionHand.MAIN_HAND, ordinary);
            ordinary.use(server.overworld(), player, InteractionHand.MAIN_HAND);
            check(player.isUsingItem(), "Ordinary potion start changed");
            var complete = LivingEntity.class.getDeclaredMethod("completeUsingItem");
            complete.setAccessible(true); complete.invoke(player);
            check(player.hasEffect(MobEffects.MOVEMENT_SPEED) && player.getMainHandItem().is(Items.GLASS_BOTTLE), "Ordinary potion changed");
            report.addProperty("ordinaryPotionEffectAndRemainder", true);

            CreativeModeTabs.tryRebuildTabContents(FeatureFlags.REGISTRY.allFlags(), true, server.registryAccess());
            var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.parse("parachutist:parachutes"));
            check(tab != null, "Native creative tab missing");
            long parent = tab.getDisplayItems().stream().filter(s -> s.is(item)).count();
            long search = tab.getSearchTabDisplayItems().stream().filter(s -> s.is(item)).count();
            check(parent == (repaired ? 0 : 1) && search == (repaired ? 0 : 1), "Native creative/search retirement differs");
            check(tab.getDisplayItems().stream().anyMatch(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).equals(ResourceLocation.parse("parachutist:handheld_altimeter"))), "Altimeter tab entry changed");
            report.addProperty("creativeParentEntries", parent); report.addProperty("creativeSearchEntries", search);
            check(server.getRecipeManager().byKey(id).isPresent() != repaired, "Native recipe retirement differs");
            check((server.getAdvancements().get(ResourceLocation.parse("parachutist:recipes/tools/red_bull")) != null) != repaired, "Native discovery retirement differs");
            check(server.getRecipeManager().byKey(ResourceLocation.parse("parachutist:parachute")).isPresent()
                    != "repaired".equals(System.getProperty("neighbors.probe.parachutistWingsuit")), "Canopy recipe policy differs");
            boolean hidden = item.getDefaultInstance().is(TagKey.create(Registries.ITEM, ResourceLocation.parse("c:hidden_from_recipe_viewers")));
            check(hidden == repaired, "Loaded recipe-viewer tag differs");
            report.addProperty("recipeDiscoveryAndTag", true);
            report.addProperty("registryPreserved", true);
            if (System.getProperty("neighbors.probe.parachutistWingsuit") != null)
                canopy(server, report, System.getProperty("neighbors.probe.parachutistWingsuit").equals("repaired"));
            if (Boolean.getBoolean("neighbors.probe.parachutistFlight"))
                report.add("nativeFlightBaseline", ParachutistFlightProbe.run(server));
            if (!System.getProperty("neighbors.probe.parachutistClimbing", "").isEmpty())
                report.add("nativeClimbing", ParachutistClimbingProbe.run(server));
            if (Boolean.getBoolean("neighbors.probe.parachutistEquipment")) {
                var equipment = new JsonObject();
                report.add("nativeEquipment", equipment);
                ParachutistEquipmentProbe.run(server, equipment);
            }
            if (!System.getProperty("neighbors.probe.parachutistEquipmentUse", "").isEmpty()) {
                var equipmentUse = new JsonObject(); report.add("nativeEquipmentUse", equipmentUse);
                ParachutistEquipmentUseProbe.run(server, equipmentUse);
            }
            if (!System.getProperty("neighbors.probe.parachutistCurioContext", "").isEmpty())
                report.add("nativeCurioContext", ParachutistCurioContextProbe.run(server,
                        System.getProperty("neighbors.probe.parachutistCurioContext").equals("repaired")));
            report.addProperty("scope", "Original native Item.use/controlled completeUsingItem, real event bus, creative builder, recipes/advancements/tags and fake server player; no timed/real-network/client/flight acceptance");
            report.addProperty("passed", true);
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("error", failure.toString()); }
        finally {
            try { Files.writeString(Path.of("parachutist-content-proof.json"), report.toString()); }
            catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
            server.halt(false);
        }
    }
    private static void canopy(MinecraftServer server, JsonObject report, boolean repaired) {
        check(OptionalIntegrations.enabled(Feature.PARACHUTIST_EQUIPMENT) == repaired, "Actual wingsuit policy selection differs");
        var player = FakePlayerFactory.getMinecraft(server.overworld());
        player.stopUsingItem();
        player.stopFallFlying();
        player.getAbilities().flying = false;
        player.getAbilities().instabuild = false;
        player.setOnGround(false);
        player.fallDistance = 10;
        var wing = BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit"));
        var chute = BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachute"));
        check(wing != Items.AIR && chute != Items.AIR, "Native equipment registry missing");
        var suit = wing.getDefaultInstance();
        suit.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("preserved suit"));
        suit.setDamageValue(37);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, suit);
        var held = chute.getDefaultInstance();
        held.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("preserved canopy"));
        var heldBefore = held.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var result = held.use(server.overworld(), player, InteractionHand.MAIN_HAND);
        check(com.diggydwarff.parachutist.WingsuitRig.loaded(suit) != repaired, "Direct native attachment policy differs");
        check(repaired ? ItemStack.matches(held, heldBefore) : held.isEmpty(), "Attachment debit/custody differs");
        check(suit.getDamageValue() == 37 && suit.getHoverName().getString().equals("preserved suit"), "Suit components changed");
        check(!repaired || result.getResult() == net.minecraft.world.InteractionResult.FAIL, "Retired native use must fail");
        report.addProperty("nativeDirectAttachment", !repaired);

        // Materialize an existing saved rig through the original public data-component type.
        var saved = wing.getDefaultInstance();
        saved.setDamageValue(83);
        saved.set(com.diggydwarff.parachutist.WingsuitRig.ATTACHED.get(),
                net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(heldBefore)));
        var savedBefore = saved.copy();
        var recipe = new com.diggydwarff.parachutist.WingsuitRigRecipe(net.minecraft.world.item.crafting.CraftingBookCategory.EQUIPMENT);
        var input = net.minecraft.world.item.crafting.CraftingInput.of(1, 1, java.util.List.of(saved));
        check(recipe.matches(input, server.overworld()), "Existing rig recovery must remain available");
        var detached = recipe.assemble(input, server.registryAccess());
        check(!com.diggydwarff.parachutist.WingsuitRig.loaded(detached) && detached.getDamageValue() == 83,
                "Recovery output must preserve suit wear");
        check(ItemStack.matches(recipe.getRemainingItems(input).get(0), heldBefore), "Recovery must return original canopy components");
        check(ItemStack.matches(saved, savedBefore), "Recipe preview changed saved input");
        var attachmentInput = net.minecraft.world.item.crafting.CraftingInput.of(2, 1,
                java.util.List.of(wing.getDefaultInstance(), heldBefore.copy()));
        check(recipe.matches(attachmentInput, server.overworld()) != repaired, "New rig recipe attachment policy differs");
        report.addProperty("nativeRigRecoveryComponents", true);

        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, heldBefore.copy());
        check(com.diggydwarff.parachutist.ParachuteState.equipped(player).isEmpty() == repaired, "Native canopy eligibility differs");
        player.getPersistentData().remove("parachutist.last_toggle");
        player.getPersistentData().putBoolean("parachutist.open", false);
        com.diggydwarff.parachutist.ParachuteState.toggle(player);
        check(com.diggydwarff.parachutist.ParachuteState.deployed(player) != repaired, "Native toggle authority differs");
        player.getPersistentData().putBoolean("parachutist.open", true);
        check(com.diggydwarff.parachutist.ParachuteState.deployed(player) != repaired, "Saved canopy state must not revive gameplay");
        player.getPersistentData().remove("parachutist.open");
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
        report.addProperty("nativeCanopyStateRetired", repaired);

        // Flag isolation only: a delayed canopy message must not rewrite this separate native flag.
        player.startFallFlying();
        check(player.isFallFlying(), "Native wing-flag positive missing before state control");
        com.diggydwarff.parachutist.ParachuteState.applyClientState(player, true, 1);
        check(player.isFallFlying() == repaired, "Canopy state must not stop wingsuit flight under retirement");
        player.stopFallFlying();
        player.getPersistentData().remove("parachutist.open");
        report.addProperty("nativeCanopyMessageFlightIsolation", true);

        // Explicitly exercise the source class even in the no-accessory/content-only boundary.
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, suit);
        report.addProperty("nativeChestWingsuitSource", com.diggydwarff.parachutist.WingsuitState.equipped(player) == suit);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);

        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.parse("parachutist:parachutes"));
        int variants = 0;
        for (var registered : BuiltInRegistries.ITEM) {
            if (!(registered instanceof com.diggydwarff.parachutist.ParachuteItem)) continue;
            variants++;
            check(tab.getDisplayItems().stream().anyMatch(s -> s.is(registered)) != repaired,
                    "Canopy parent creative policy differs");
            check(tab.getSearchTabDisplayItems().stream().anyMatch(s -> s.is(registered)) != repaired,
                    "Canopy search creative policy differs");
            check(registered.getDefaultInstance().is(TagKey.create(Registries.ITEM,
                    ResourceLocation.parse("c:hidden_from_recipe_viewers"))) == repaired, "Canopy viewer policy differs");
            var registeredId = BuiltInRegistries.ITEM.getKey(registered);
            check(server.getRecipeManager().byKey(registeredId).isPresent() != repaired, "Canopy acquisition recipe differs");
            check((server.getAdvancements().get(ResourceLocation.parse("parachutist:recipes/tools/" + registeredId.getPath())) != null)
                    != repaired, "Canopy recipe discovery differs");
        }
        check(variants == 17, "Pinned canopy family differs");
        for (var retained : java.util.List.of("wingsuit", "wingsuit_rig", "handheld_altimeter", "parachutist_goggles"))
            check(server.getRecipeManager().byKey(ResourceLocation.parse("parachutist:" + retained)).isPresent(),
                    "Retained wingsuit/instrument/recovery recipe missing: " + retained);
        report.addProperty("nativeCanopyVariants", variants);
        report.addProperty("nativeWingsuitInstrumentAndRecoveryRecipes", true);
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
