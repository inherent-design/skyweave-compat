/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;

/** Controlled native damage on a genuinely connected owner; never shipped. */
final class CuriosBreakSessionProbe {
    private final Path root;
    private final JsonObject report = new JsonObject();
    private final JsonArray cases = new JsonArray();
    private final boolean repaired;
    private ServerPlayer player;
    private MinecraftServer server;
    private int sequence, ticks, callbacks;
    private boolean finished;
    private String phase = "await-join";

    CuriosBreakSessionProbe() {
        try {
            root = Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath();
            var marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session") && marker.has("equipmentBreak"), "Owned break fixture required");
            repaired = marker.get("equipmentBreak").getAsString().equals("repaired");
            check(repaired == design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.ACCESSORIES_CURIO_BREAK), "Loaded break selection differs");
            report.add("marker", marker); report.add("cases", cases);
            report.addProperty("scope", "Actual connected survival owner and native ItemStack.hurtAndBreak with Curios break callback, self packet and equipment replication. Explicit fixture damage/setup only; no natural combat wear, tracked peer, OS input, disk or full playing cohort claim.");
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked Curios break fixture", e); }
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer actor) || !actor.getGameProfile().getName().equals("E0WingProbe")) return;
            try {
                check(player == null && actor.server.isDedicatedServer(), "One dedicated connected break owner required");
                var marker = report.getAsJsonObject("marker");
                check(actor.server.getPort() == marker.get("tcpPort").getAsInt(), "Break server port differs");
                var owned = JsonParser.parseString(Files.readString(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("owned-startup-fixture.json"))).getAsJsonObject();
                check(owned.get("owner").getAsString().equals("startup_probe.py") && owned.get("artifactSha256").equals(marker.get("productSha256")), "Dedicated break runtime differs");
                var handshake = Class.forName("io.wispforest.owo.network.OwoHandshake").getDeclaredField("ENABLED"); handshake.setAccessible(true);
                check(handshake.getBoolean(null), "Native dedicated handshake must remain enabled");
                report.addProperty("dedicatedOwoHandshakeEnabled", true);
                player = actor; server = actor.server;
                report.addProperty("uuid", player.getStringUUID()); report.addProperty("entityId", player.getId());
            } catch (Throwable failure) { fail(failure); }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (server != event.getServer() || finished) return;
            try {
                check(++ticks < 1200 && server.getPlayerCount() == 1, "Break owner/tick bound differs");
                if (phase.equals("await-join")) { setup(); phase = "ready"; write(); }
                var path = root.resolve("curios-break-command.json");
                if (!Files.isRegularFile(path)) return;
                check(Files.size(path) < 1024, "Break command exceeds bound");
                var command = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                int next = command.get("sequence").getAsInt(); if (next <= sequence) return;
                check(next == sequence + 1 && next <= 3 && command.get("uuid").getAsString().equals(player.getStringUUID()), "Break command owner/order differs");
                sequence = next; damage(next); write();
            } catch (Throwable failure) { fail(failure); }
        });
    }

    private void setup() {
        var level = server.overworld();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, 80, z), Blocks.STONE.defaultBlockState());
        player.setGameMode(GameType.SURVIVAL); player.teleportTo(.5, 81, .5); player.getInventory().clearContent();
        player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 7));
        var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
        var backpack = named("travelersbackpack:standard"); com.tiviacz.travelersbackpack.inventory.BackpackWrapper.fromStack(backpack);
        check(inventory.getStacksHandler("back").orElseThrow().getStacks().insertItem(0, backpack, false).isEmpty(), "Native Back refused fixture backpack");
        check(inventory.getStacksHandler("body").orElseThrow().getStacks().insertItem(0, named("parachutist:wingsuit"), false).isEmpty(), "Native Body refused fixture suit");
        check(inventory.getStacksHandler("head").orElseThrow().getStacks().insertItem(0, named("parachutist:parachutist_goggles"), false).isEmpty(), "Native Head refused fixture goggles");
        // Control the stack damage API independently of the provider's nonbreaking flight wear.
        report.addProperty("controlledItem", BuiltInRegistries.ITEM.getKey(target().getItem()).toString());
        report.addProperty("nativeMaxDamage", target().getMaxDamage()); report.addProperty("nativeDamageable", target().isDamageableItem());
        check(target().isDamageableItem() && target().getMaxDamage() > 2, "Native Body wingsuit needs actual durability");
        report.add("unrelatedBefore", gear(player));
    }

    private ItemStack target() { return CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks().getStackInSlot(0); }

    private void damage(int step) {
        var row = new JsonObject(); cases.add(row); row.addProperty("step", step);
        if (step == 3) {
            var protectedItem = named("parachutist:wingsuit"); protectedItem.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("body").orElseThrow().getStacks().setStackInSlot(0, protectedItem);
        }
        var stack = target(); if (step == 2) stack.setDamageValue(stack.getMaxDamage() - 1);
        int before = callbacks; Throwable caught = null;
        try {
            stack.hurtAndBreak(1, server.overworld(), player, item -> {
                callbacks++;
                var context = new SlotContext("body", player, 0, false, true);
                report.addProperty("nativeAccessorySlot", io.wispforest.accessories_compat.curios.wrapper.CuriosConversionUtils.convertToA(context).slotName());
                CuriosApi.broadcastCurioBreakEvent(context);
            });
        } catch (Throwable failure) { caught = failure; row.addProperty("error", failure.toString()); failure.printStackTrace(); }
        row.addProperty("callbackDelta", callbacks - before); row.addProperty("returnedNormally", caught == null);
        if (step == 2) {
            check(callbacks - before == 1 && target().isEmpty(), "Native break callback/debit differs");
            check(repaired ? caught == null : caught instanceof org.spongepowered.asm.mixin.injection.callback.CancellationException, "Native original/repaired break boundary differs");
        } else {
            check(caught == null && callbacks == before && target().getCount() == 1 && target().getDamageValue() == (step == 1 ? 1 : 0), "Normal/protected durability boundary differs");
        }
        var beforeGear = report.getAsJsonObject("unrelatedBefore").deepCopy(); beforeGear.remove("body");
        var after = gear(player); var unrelatedAfter = after.deepCopy(); unrelatedAfter.remove("body");
        check(beforeGear.equals(unrelatedAfter), "Break changed unrelated gear/cargo/components");
        row.add("gear", after); row.addProperty("passed", true);
        if (step == 3) { finished = true; phase = "complete"; report.addProperty("passed", true); }
    }

    static JsonObject gear(ServerPlayer actor) {
        var out = new JsonObject(); var inventory = CuriosApi.getCuriosInventory(actor).orElseThrow();
        var ops = RegistryOps.create(JsonOps.INSTANCE, actor.registryAccess());
        for (String name : List.of("head", "body", "back")) out.add(name, ItemStack.OPTIONAL_CODEC.encodeStart(ops, inventory.getStacksHandler(name).orElseThrow().getStacks().getStackInSlot(0)).getOrThrow());
        var cargo = new JsonArray(); for (int i = 0; i < actor.getInventory().items.size(); i++) cargo.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, actor.getInventory().getItem(i)).getOrThrow());
        out.add("inventory", cargo); return out;
    }
    private static ItemStack named(String id) { var stack = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)).getDefaultInstance(); check(!stack.isEmpty(), "Missing break fixture item"); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Break control " + id)); return stack; }
    private void fail(Throwable failure) { failure.printStackTrace(); finished = true; phase = "failed"; report.addProperty("passed", false); report.addProperty("error", failure.toString()); write(); }
    private void write() {
        try {
            report.addProperty("phase", phase); report.addProperty("sequence", sequence); report.addProperty("serverTicks", ticks);
            if (player != null) report.add("gear", gear(player));
            var target = root.resolve("wingsuit-server-trace.json"); var temporary = target.resolveSibling("wingsuit-server-trace.pending");
            Files.writeString(temporary, report.toString()); Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception failure) { throw new IllegalStateException("Cannot retain break control", failure); }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
