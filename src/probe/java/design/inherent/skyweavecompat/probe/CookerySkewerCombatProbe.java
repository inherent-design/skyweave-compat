/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Native real ServerPlayer equipment ticks and attack, using only a constructed mock connection. */
final class CookerySkewerCombatProbe {
    private CookerySkewerCombatProbe() { }

    static void run(MinecraftServer server, JsonObject report) {
        var rows = new JsonArray(); report.add("skewerCombatCases", rows);
        report.addProperty("scope", "Constructed real ServerPlayer with EmbeddedChannel/mock configuration, native doTick equipment/cooldown handling and Player.attack against fresh committed static cows. Explicit manual actor ticks inside an entity-ready fixture; no physical input, TCP login, elapsed real-time combat, moving hosts, full playing cohort, food consumption, attraction, or render claim. No manually installed attribute modifiers or direct hurtEnemy calls.");
        var fixture = new Fixture(server);
        try {
            fixture.attack(rows, "baseline-stick", null, "clear");
            for (String name : List.of("candied_glow_berry_skewer", "candied_sweet_berry_skewer", "candied_chorus_fruit_skewer", "candied_apple_skewer", "candied_caterpillar_skewer")) {
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("kaleidoscope_cookery", name));
                check(item != Items.AIR, "Native candied combat item missing");
                fixture.attack(rows, name, item, "main");
                fixture.attack(rows, name, item, "off");
                fixture.attack(rows, name, item, "clear");
            }
            check(rows.size() == 16, "Native combat case roster differs");
            report.addProperty("nativeControlsCompleted", true);
        } finally {
            report.addProperty("attackModifierAtRetirement", fixture.player.getAttributeValue(Attributes.ATTACK_KNOCKBACK));
            fixture.close();
            report.addProperty("combatActorsRetired", fixture.player.isRemoved() && fixture.channel.isOpen() == false
                    && fixture.targets.stream().allMatch(cow -> cow.isRemoved() && server.overworld().getEntity(cow.getUUID()) == null));
            report.addProperty("explicitNativeActorTicks", fixture.actorTicks);
        }
    }

    private static final class Fixture {
        final MinecraftServer server;
        final ServerPlayer player;
        final EmbeddedChannel channel;
        final List<Cow> targets = new ArrayList<>();
        int actorTicks;
        ItemStack retained;

        Fixture(MinecraftServer server) {
            this.server = server;
            var profile = new GameProfile(UUID.nameUUIDFromBytes("cookery-skewer-combat".getBytes(StandardCharsets.UTF_8)), "SkewerCombat");
            player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
            var connection = new Connection(PacketFlow.SERVERBOUND); channel = new EmbeddedChannel(connection);
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
            player.setGameMode(GameType.SURVIVAL);
            check(!server.getPlayerList().getPlayers().contains(player), "Constructed actor unexpectedly logged in");
            for (int x = 677; x <= 683; x++) for (int z = 677; z <= 683; z++)
                server.overworld().setBlockAndUpdate(new BlockPos(x, 89, z), Blocks.STONE.defaultBlockState());
            resetPose();
            var cargo = new ItemStack(Items.STONE, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated skewer combat cargo"));
            player.getInventory().setItem(8, cargo);
        }

        void attack(JsonArray rows, String name, Item item, String hand) {
            var row = new JsonObject(); rows.add(row); row.addProperty("case", name); row.addProperty("hand", hand); row.addProperty("status", "RUNNING");
            if (hand.equals("main")) {
                retained = new ItemStack(item, 2);
                retained.set(DataComponents.CUSTOM_NAME, Component.literal("Native combat skewer"));
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); player.setItemInHand(InteractionHand.MAIN_HAND, retained);
            } else if (hand.equals("off")) {
                check(retained != null && retained.is(item), "No retained main-hand item for handoff");
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); player.setItemInHand(InteractionHand.OFF_HAND, retained);
            } else {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK)); player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            }
            var main = player.getMainHandItem(); var off = player.getOffhandItem();
            var mainBefore = main.copy(); var offBefore = off.copy();
            player.removeAllEffects(); player.getFoodData().setFoodLevel(14); player.getFoodData().setSaturation(0);
            for (int i = 0; i < 20; i++) { player.doTick(); actorTicks++; }
            resetPose();
            double knockback = player.getAttributeValue(Attributes.ATTACK_KNOCKBACK);
            check(Math.abs(knockback - (hand.equals("main") ? 3.0 : 0.0)) < 1.0e-9, "Native main/off/cleared equipment modifier differs");
            check(player.getAttackStrengthScale(0.5F) >= 0.999F, "Native actor cooldown not charged");
            var cow = EntityType.COW.create(server.overworld()); check(cow != null, "Native target construction failed"); targets.add(cow);
            cow.setNoAi(true); cow.setPos(680.5, 90, 682.5); cow.setOnGround(true); cow.setDeltaMovement(Vec3.ZERO);
            check(server.overworld().addFreshEntity(cow) && server.overworld().getEntity(cow.getUUID()) == cow, "Native target did not commit");
            check(cow.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) == 0 && cow.getActiveEffects().isEmpty(), "Unexpected target baseline");
            float healthBefore = cow.getHealth(); player.attack(cow);
            var velocity = cow.getDeltaMovement();
            row.addProperty("nativeMainHandKnockback", knockback); row.addProperty("healthBefore", healthBefore); row.addProperty("healthAfter", cow.getHealth());
            row.addProperty("vx", velocity.x); row.addProperty("vy", velocity.y); row.addProperty("vz", velocity.z);
            row.addProperty("targetUUID", cow.getUUID().toString()); row.addProperty("targetCommitted", server.overworld().getEntity(cow.getUUID()) == cow);
            check(cow.isAlive() && healthBefore - cow.getHealth() > 0.5F, "Native player attack did not damage living target");
            // Vanilla hurt contributes 0.4; the weapon's additional 1.5 impulse halves that existing horizontal velocity first.
            check(Math.abs(velocity.x) < 1.0e-6 && Math.abs(velocity.y - 0.4) < 1.0e-6
                    && Math.abs(velocity.z - (hand.equals("main") ? 1.7 : 0.4)) < 1.0e-6, "Native attack knockback differs from vanilla composition");
            var effects = new JsonArray(); row.add("targetEffects", effects);
            for (var effect : cow.getActiveEffects()) {
                var entry = new JsonObject(); entry.addProperty("id", BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value()).toString());
                entry.addProperty("ticks", effect.getDuration()); entry.addProperty("amplifier", effect.getAmplifier()); effects.add(entry);
            }
            boolean glowing = hand.equals("main") && name.equals("candied_glow_berry_skewer");
            boolean nausea = hand.equals("main") && name.equals("candied_caterpillar_skewer");
            check(cow.getActiveEffects().size() == (glowing || nausea ? 1 : 0), "Unexpected native attack effect count");
            if (glowing) check(cow.hasEffect(MobEffects.GLOWING) && cow.getEffect(MobEffects.GLOWING).getDuration() == 100
                    && cow.getEffect(MobEffects.GLOWING).getAmplifier() == 0, "Native glow attack effect differs");
            if (nausea) check(cow.hasEffect(MobEffects.CONFUSION) && cow.getEffect(MobEffects.CONFUSION).getDuration() == 300
                    && cow.getEffect(MobEffects.CONFUSION).getAmplifier() == 0, "Native nausea attack effect differs");
            check(player.getMainHandItem() == main && ItemStack.matches(main, mainBefore)
                    && player.getOffhandItem() == off && ItemStack.matches(off, offBefore), "Attack/equipment ticks consumed or changed held item components");
            var cargo = new ItemStack(Items.STONE, 7); cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Unrelated skewer combat cargo"));
            check(ItemStack.matches(player.getInventory().getItem(8), cargo), "Attack changed unrelated cargo");
            cow.discard(); check(server.overworld().getEntity(cow.getUUID()) == null, "Native target did not retire");
            row.addProperty("nativeActorTicksBeforeAttack", 20); row.addProperty("heldIdentityAndComponentsExact", true);
            row.addProperty("unrelatedCargoExact", true); row.addProperty("status", "PASS");
        }

        void resetPose() {
            player.setPos(680.5, 90, 680.5); player.setDeltaMovement(Vec3.ZERO); player.setYRot(0); player.setXRot(0);
            player.setOnGround(true); player.setSprinting(false); player.fallDistance = 0;
        }
        void close() {
            try {
                for (var cow : targets) cow.discard();
                player.getInventory().clearContent(); player.discard();
            } finally { channel.finishAndReleaseAll(); }
        }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
