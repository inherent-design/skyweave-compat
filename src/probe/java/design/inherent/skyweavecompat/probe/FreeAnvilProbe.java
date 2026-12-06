package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import fuzs.easyanvils.world.inventory.ModAnvilMenu;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native dedicated-server menu/results/pickup; arranged FakePlayer, no remote/client claim. */
final class FreeAnvilProbe {
    private MinecraftServer pending;
    private final JsonArray rows = new JsonArray();
    private FakePlayer player;
    private boolean repaired;
    FreeAnvilProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> pending = e.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (pending == null) return; var server = pending; pending = null; run(server);
        });
    }
    private void run(MinecraftServer server) {
        var report = new JsonObject();
        try {
            repaired = System.getProperty("neighbors.probe.freeAnvil").equals("repaired");
            check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.EASY_ANVILS_FREE_REPAIRS) == repaired, "Feature selection differs from control");
            player = FakePlayerFactory.get(server.overworld(), new GameProfile(UUID.fromString("759344b2-e98d-4a50-86a7-1ef4f52ee935"), "AnvilFixture"));
            player.setGameMode(GameType.SURVIVAL);
            Object holder = Class.forName("fuzs.easyanvils.EasyAnvils").getField("CONFIG").get(null);
            var type = Class.forName("fuzs.easyanvils.config.ServerConfig");
            Object config = Class.forName("fuzs.puzzleslib.api.config.v3.ConfigHolder").getMethod("get", Class.class).invoke(holder, type);
            Object costs = type.getField("costs").get(config);
            check(costs.getClass().getField("repairWithMaterialUnitCost").getInt(costs) == 0, "Fixture material fee not zero");
            check(costs.getClass().getField("repairWithOtherItemCost").getInt(costs) == 0, "Fixture donor fee not zero");
            report.addProperty("nativeConfigRead", true);
            var material = menu(damaged(60), new ItemStack(Items.IRON_INGOT, 3));
            check(material.getCost() == 0, "Material cost changed");
            check(!material.getSlot(2).hasItem() == !repaired, "Zero material result did not match control");
            if (repaired) {
                check(material.getSlot(2).getItem().getDamageValue() == 0, "Material repair value changed");
                take(material, 0); check(material.getSlot(0).getItem().isEmpty(), "Repair input not consumed");
                check(material.getSlot(1).getItem().getCount() == 2, "Material use not exactly one");
                check(material.getCarried().getCount() == 1 && material.getCarried().get(DataComponents.CUSTOM_NAME).getString().equals("Retained name"), "Native result name/count lost");
            }
            mark("zero-xp-material-repair");
            var donor = menu(damaged(180), damaged(210));
            check(donor.getCost() == 0 && donor.getSlot(2).hasItem() == repaired, "Matching-item zero result changed");
            if (repaired) { check(donor.getSlot(2).getItem().getDamageValue() < 180, "No durability improvement"); take(donor, 0); check(donor.getSlot(1).getItem().isEmpty(), "Donor not consumed"); }
            mark("zero-xp-matching-item-repair");
            for (String name : new String[]{"material", "matching"}) {
                var renamed = menu(damaged(60), name.equals("material") ? new ItemStack(Items.IRON_INGOT, 3) : damaged(210));
                renamed.setItemName("Explicit rename");
                check(renamed.getSlot(2).hasItem() && renamed.getCost() == 0, "Existing free rename/repair regressed");
                take(renamed, 0); check(renamed.getCarried().getHoverName().getString().equals("Explicit rename"), "Rename result lost");
                mark("native-rename-" + name);
            }
            var rename = menu(new ItemStack(Items.STONE), ItemStack.EMPTY); rename.setItemName("Stone name");
            check(rename.getSlot(2).hasItem() && rename.getCost() == 0, "Free non-tool rename changed"); take(rename, 0); mark("native-free-rename");
            for (String invalid : new String[]{"wrong-material", "empty-donor", "undamaged-material", "undamaged-matching", "non-tool"}) {
                ItemStack input = invalid.startsWith("undamaged") ? new ItemStack(Items.IRON_PICKAXE) : invalid.equals("non-tool") ? new ItemStack(Items.IRON_INGOT) : damaged(60);
                ItemStack second = switch (invalid) { case "wrong-material" -> new ItemStack(Items.DIAMOND); case "empty-donor" -> ItemStack.EMPTY; case "undamaged-matching" -> new ItemStack(Items.IRON_PICKAXE); default -> new ItemStack(Items.IRON_INGOT, 3); };
                var rejected = menu(input, second); check(!rejected.getSlot(2).hasItem(), "Invalid/no-op result exposed: " + invalid);
                check(ItemStack.matches(input, rejected.getSlot(0).getItem()) && ItemStack.matches(second, rejected.getSlot(1).getItem()), "Refusal consumed input"); mark(invalid);
            }
            var enchantedDonor = damaged(200); enchantedDonor.enchant(server.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.UNBREAKING), 3);
            var enchanted = menu(damaged(180), enchantedDonor); int cost = enchanted.getCost();
            check(enchanted.getSlot(2).hasItem() && cost > 0, "Enchantment charge removed");
            check(!enchanted.getSlot(2).mayPickup(player), "Zero XP bypasses server enchantment charge");
            enchanted.clicked(2, 0, ClickType.PICKUP, player); check(enchanted.getCarried().isEmpty(), "Unpaid enchanted result taken");
            take(enchanted, cost + 10); check(player.experienceLevel == 10, "Native enchantment charge changed");
            check(!enchanted.getCarried().getEnchantments().isEmpty(), "Transferred enchantment lost");
            check(enchanted.getSlot(0).getItem().isEmpty() && enchanted.getSlot(1).getItem().isEmpty(), "Enchanted input/donor not consumed"); mark("mixed-repair-enchant-charge-and-authority");
            // Compare prior-work output with the native rename branch, which already admits zero cost.
            var priorInput = damaged(60); priorInput.set(DataComponents.REPAIR_COST, 3);
            var prior = menu(priorInput, new ItemStack(Items.IRON_INGOT));
            var nativeReference = menu(priorInput.copy(), new ItemStack(Items.IRON_INGOT)); nativeReference.setItemName("Native reference");
            check(nativeReference.getSlot(2).hasItem(), "Native prior-work rename control missing");
            if (repaired) check(prior.getSlot(2).getItem().getOrDefault(DataComponents.REPAIR_COST, 0).equals(nativeReference.getSlot(2).getItem().getOrDefault(DataComponents.REPAIR_COST, 0)), "Prior-work component changed");
            mark("native-prior-work-policy");
            report.addProperty("status", "PASS");
        } catch (Throwable failure) {
            report.addProperty("status", "FAIL"); report.addProperty("error", failure.toString()); failure.printStackTrace();
        } finally {
            report.add("cases", rows); report.addProperty("repaired", repaired);
            report.addProperty("scope", "Actual dedicated-server ModAnvilMenu, native output-slot clicks/consumption/XP with arranged survival FakePlayer; not remote TCP or client visuals");
            try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("free-anvil-proof.json"), report.toString()); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
            server.halt(false);
        }
    }
    private ModAnvilMenu menu(ItemStack input, ItemStack donor) {
        player.getInventory().clearContent(); player.experienceLevel = 0;
        var menu = new ModAnvilMenu(91, player.getInventory()); player.containerMenu = menu;
        menu.getSlot(0).set(input.copy()); menu.getSlot(1).set(donor.copy());
        menu.setItemName(input.isEmpty() ? "" : input.getHoverName().getString()); menu.createResult();
        return menu;
    }
    private void take(ModAnvilMenu menu, int levels) {
        player.experienceLevel = levels; check(menu.getSlot(2).mayPickup(player), "Native output refuses valid payment");
        menu.clicked(2, 0, ClickType.PICKUP, player); check(!menu.getCarried().isEmpty(), "Native click did not take result");
        check(menu.getSlot(2).getItem().isEmpty(), "Output duplicated after taking");
        if (levels == 0) check(player.experienceLevel == 0, "Free repair changed experience");
    }
    private static ItemStack damaged(int damage) {
        var stack = new ItemStack(Items.IRON_PICKAXE); stack.setDamageValue(damage); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Retained name")); return stack;
    }
    private void mark(String name) { rows.add(name); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
