/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.input;

import design.inherent.skyweavecompat.input.MiningUseEligibility;
import net.bettercombat.api.CombatFlags;
import net.bettercombat.api.MinecraftClient_BetterCombat;
import net.bettercombat.api.client.BetterCombatClientEvents;
import net.bettercombat.client.BetterCombatClientMod;
import net.bettercombat.logic.PlayerAttackHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

/** Observe mining provenance; the actual attack meter and native hand dispatch remain untouched. */
public final class BetterCombatMiningUse {
    private static final MiningUseEligibility POLICY = new MiningUseEligibility();
    private static int miningDepth;
    private static long resetEpoch;
    private BetterCombatMiningUse() {}
    public static void register(IEventBus bus) {
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() ->
                BetterCombatClientEvents.ATTACK_START.register((player, hand) -> clear())));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> observeSource());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) -> clear());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.GameShuttingDownEvent event) -> clear());
    }
    private static void clear() { POLICY.clear(); resetEpoch++; }
    /** Validate even when the original guard returns before reading the charge. */
    public static void observeSource() { POLICY.observe(context(Minecraft.getInstance().player)); }
    private static MiningUseEligibility.Context context(LocalPlayer player) {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread() || player == null || player != mc.player || mc.level == null
                || !player.isAlive() || player.isSpectator() || !BetterCombatClientMod.ENABLED
                || CombatFlags.isAttackDisabled(player)) return null;
        var api = (MinecraftClient_BetterCombat) mc;
        var hand = PlayerAttackHelper.getCurrentAttack(player, api.getComboCount());
        if (hand == null || player.getMainHandItem().isEmpty()) return null;
        return new MiningUseEligibility.Context(player, mc.level, player.getMainHandItem().getItem(),
                player.getInventory().selected, hand.attributes(), player.getCurrentItemAttackStrengthDelay(), hand.upswingRate());
    }
    private static boolean noWindup() { return ((MinecraftClient_BetterCombat) Minecraft.getInstance()).getUpswingTicks() <= 0; }
    public static void miningReset(LocalPlayer player, Runnable original) {
        var before = context(player);
        boolean windupClear = noWindup();
        boolean eligible = before != null && player.getAttackStrengthScale(0) >= 1 - before.upswingRate();
        long epoch = resetEpoch;
        boolean completed = false;
        miningDepth++;
        try { original.run(); completed = true; }
        finally {
            miningDepth--;
            if (!completed || epoch != resetEpoch) POLICY.clear();
            else POLICY.miningReset(before, eligible, windupClear);
        }
    }
    /** Other resets include real attacks, feints, and item-type changes. Observe without changing them. */
    public static void nativeReset(Player player) {
        var mc = Minecraft.getInstance();
        if (mc.isSameThread() && player == mc.player && miningDepth == 0) clear();
    }
    /** Called only from the single admitted Better Combat item-use guard. */
    public static float itemUseCharge(LocalPlayer player, float partialTick) {
        float nativeCharge = player.getAttackStrengthScale(partialTick);
        var current = context(player);
        if (current == null || !noWindup()) { POLICY.clear(); return nativeCharge; }
        return POLICY.override(current, nativeCharge >= 1 - current.upswingRate()) ? 1.0F : nativeCharge;
    }
}
