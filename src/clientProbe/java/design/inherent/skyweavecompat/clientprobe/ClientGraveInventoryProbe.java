package design.inherent.skyweavecompat.clientprobe;

import com.b1n_ry.yigd.components.ExpComponent;
import com.b1n_ry.yigd.components.GraveComponent;
import com.b1n_ry.yigd.components.InventoryComponent;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.anti_ad.mc.ipnext.config.Debugs;
import org.anti_ad.mc.ipnext.config.LockedSlotsSettings;
import org.anti_ad.mc.ipnext.event.LockedSlotKeeper;
import org.anti_ad.mc.ipnext.event.LockSlotsHandler;

/** Actual YiGD restoration and native IPN multiplayer keeper in an explicitly arranged integrated fixture. */
final class ClientGraveInventoryProbe {
    private final JsonObject report = new JsonObject();
    private boolean opened, finished;
    private int ticks, phase, since;
    private volatile boolean serverReady;
    private volatile GraveComponent grave;
    private volatile String serverRestoredSlot;

    ClientGraveInventoryProbe() {
        report.addProperty("scope", "YiGD applyToPlayer, native menu packets and forced IPN multiplayer branch; not a TCP claim test");
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    @SuppressWarnings("unchecked")
    private void tick(ClientTickEvent.Post ignored) {
        if (finished) return;
        var mc = Minecraft.getInstance();
        try {
            if (++ticks > 1800) throw new IllegalStateException("Grave inventory fixture timed out in phase " + phase);
            if (!opened && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
                opened = true;
                var rules = new net.minecraft.world.level.GameRules();
                rules.getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, null);
                rules.getRule(net.minecraft.world.level.GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, null);
                mc.createWorldOpenFlows().createFreshLevel("grave-inventory-review", new net.minecraft.world.level.LevelSettings(
                        "Grave inventory review", net.minecraft.world.level.GameType.SURVIVAL, false,
                        net.minecraft.world.Difficulty.PEACEFUL, true, rules, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                        new net.minecraft.world.level.levelgen.WorldOptions(42, false, false),
                        registries -> registries.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                                .get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
                return;
            }
            if (mc.player == null || mc.getSingleplayerServer() == null || mc.getOverlay() != null) return;
            if (++since < 20) return;
            if (phase == 0) {
                Debugs.INSTANCE.getFORCE_SERVER_METHOD_FOR_LOCKED_SLOTS().setValue(true);
                LockedSlotsSettings.INSTANCE.getENABLE_LOCK_SLOTS().setValue(true);
                LockedSlotsSettings.INSTANCE.getLOCKED_SLOTS_ALLOW_PICKUP_INTO_EMPTY().setValue(false);
                LockedSlotsSettings.INSTANCE.getLOCKED_SLOTS_EMPTY_HOTBAR_AS_SEMI_LOCKED().setValue(false);
                LockSlotsHandler.INSTANCE.getLockedInvSlotsStoredValue().clear();
                LockSlotsHandler.INSTANCE.getLockedInvSlotsStoredValue().add(9);
                LockSlotsHandler.INSTANCE.getLockedInvSlotsStoredValue().add(10);
                serverReady = false;
                var id = mc.player.getUUID();
                mc.getSingleplayerServer().execute(() -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                    player.getInventory().clearContent();
                    var stack = new ItemStack(Items.DIAMOND_SWORD);
                    stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Restored sword"));
                    stack.setDamageValue(71);
                    player.getInventory().setItem(9, stack);
                    grave = new GraveComponent(new ResolvableProfile(player.getGameProfile()),
                            new InventoryComponent(player), new ExpComponent(player), player.serverLevel(),
                            player.position(), Component.literal("Fixture death"), UUID.randomUUID());
                    player.getInventory().clearContent();
                    player.inventoryMenu.broadcastFullState();
                    serverReady = true;
                });
                phase = 1; since = 0; return;
            }
            if (phase == 1) {
                if (!serverReady || !mc.player.getInventory().isEmpty()) return;
                LockedSlotKeeper.INSTANCE.init();
                report.addProperty("emptyLockedBefore", LockedSlotKeeper.INSTANCE.getEmptyLockedSlots().toString());
                require(LockSlotsHandler.INSTANCE.isSlotLocked(9), "Original native slot is not locked");
                require(LockedSlotKeeper.INSTANCE.isMultiPlayer(), "Native multiplayer keeper branch not active");
                var id = mc.player.getUUID(); serverReady = false;
                mc.getSingleplayerServer().execute(() -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                    grave.applyToPlayer(player, player.serverLevel(), player.position(), true);
                    serverReady = true;
                });
                phase = 2; since = 0; return;
            }
            if (phase == 2) {
                if (!serverReady || since < 40) return;
                var stack = mc.player.getInventory().getItem(9);
                report.addProperty("restoredSlotRetained", stack.is(Items.DIAMOND_SWORD));
                report.addProperty("restoredDamage", stack.getDamageValue());
                report.addProperty("restoredName", stack.getHoverName().getString());
                report.addProperty("emptyLockedAfter", LockedSlotKeeper.INSTANCE.getEmptyLockedSlots().toString());
                var id = mc.player.getUUID(); serverReady = false;
                mc.getSingleplayerServer().execute(() -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                    serverRestoredSlot = player.getInventory().getItem(9).toString();
                    player.getInventory().setItem(10, new ItemStack(Items.EMERALD, 3));
                    player.inventoryMenu.broadcastFullState();
                    serverReady = true;
                });
                phase = 3; since = 0; return;
            }
            if (phase == 3) {
                if (!serverReady || since < 40) return;
                report.addProperty("ordinaryPickupBlocked", mc.player.getInventory().getItem(10).isEmpty());
                report.addProperty("serverRestoredSlot", serverRestoredSlot);
                report.addProperty("pickupPreferenceStillFalse", !LockedSlotsSettings.INSTANCE.getLOCKED_SLOTS_ALLOW_PICKUP_INTO_EMPTY().getBooleanValue());
                report.addProperty("locksUnchanged", LockSlotsHandler.INSTANCE.isSlotLocked(9) && LockSlotsHandler.INSTANCE.isSlotLocked(10));
                report.addProperty("status", "OBSERVED");
                finish();
            }
        } catch (Throwable failure) {
            report.addProperty("status", "FAIL"); report.addProperty("error", failure.toString());
            finish();
            throw new IllegalStateException("Grave inventory native fixture failed", failure);
        }
    }

    private static void require(boolean value, String message) {
        if (!value) throw new IllegalStateException(message);
    }

    private void finish() {
        finished = true;
        try {
            Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("grave-inventory-review.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(report));
        } catch (java.io.IOException failure) { throw new IllegalStateException(failure); }
        Minecraft.getInstance().stop();
    }
}
