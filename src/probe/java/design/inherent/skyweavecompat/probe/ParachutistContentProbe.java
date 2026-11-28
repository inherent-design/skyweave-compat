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
            var server = pending; pending = null; run(server);
        });
    }
    private static void run(MinecraftServer server) {
        var report = new JsonObject();
        boolean repaired = System.getProperty("neighbors.probe.parachutistContent").equals("repaired");
        report.addProperty("expectedPolicy", repaired);
        try {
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
            check(server.getRecipeManager().byKey(ResourceLocation.parse("parachutist:parachute")).isPresent(), "Parachute recipe changed");
            boolean hidden = item.getDefaultInstance().is(TagKey.create(Registries.ITEM, ResourceLocation.parse("c:hidden_from_recipe_viewers")));
            check(hidden == repaired, "Loaded recipe-viewer tag differs");
            report.addProperty("recipeDiscoveryAndTag", true);
            report.addProperty("registryPreserved", true);
            report.addProperty("scope", "Original native Item.use/controlled completeUsingItem, real event bus, creative builder, recipes/advancements/tags and fake server player; no timed/real-network/client/flight acceptance");
            report.addProperty("passed", true);
        } catch (Throwable failure) { failure.printStackTrace(); report.addProperty("error", failure.toString()); }
        finally {
            try { Files.writeString(Path.of("parachutist-content-proof.json"), report.toString()); }
            catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
            server.halt(false);
        }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
