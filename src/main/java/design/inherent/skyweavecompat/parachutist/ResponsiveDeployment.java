/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import com.diggydwarff.parachutist.ParachuteState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Ephemeral deployment intent, attached to the actual player rather than a global UUID queue. */
public final class ResponsiveDeployment {
    public static final int BUFFER_TICKS = 3;
    private static final String LAST_TOGGLE = "parachutist.last_toggle";
    private static final ThreadLocal<Player> GROUND_QUERY = new ThreadLocal<>();
    public record Request(ServerLevel level, int requestedTick, CanopySources.Binding source) {}
    private ResponsiveDeployment() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (event.getEntity() instanceof ServerPlayer player) tick(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> clear(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> clear(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> { clear(event.getOriginal()); clear(event.getEntity()); });
    }
    public static void clear(Player player) { ((CanopySources.Owner) player).skyweave$deploymentRequest(null); }
    public static boolean queryingGround(Player player) { return GROUND_QUERY.get() == player; }

    /** Only the environment predicate ignores ground during this read-only scoped query. */
    private static boolean invalidExceptGround(ServerPlayer player) {
        Player previous = GROUND_QUERY.get(); GROUND_QUERY.set(player);
        try { return ParachuteState.invalidEnvironment(player); }
        finally { if (previous == null) GROUND_QUERY.remove(); else GROUND_QUERY.set(previous); }
    }

    public static void toggle(ServerPlayer player, Operation<Void> original) {
        boolean before = ParachuteState.deployed(player);
        var data = player.getPersistentData();
        Tag previous = data.get(LAST_TOGGLE);
        if (previous != null) previous = previous.copy();
        try { original.call(player); }
        catch (RuntimeException | Error failure) {
            if (before == ParachuteState.deployed(player)) restore(player, previous);
            clear(player); throw failure;
        }
        if (before != ParachuteState.deployed(player)) { clear(player); return; }
        // Native toggle writes this before checking eligibility. Failed attempts spend no debounce.
        restore(player, previous);
        if (before || !player.onGround() || invalidExceptGround(player) || ParachuteState.equipped(player).isEmpty()) {
            clear(player); return;
        }
        var owner = (CanopySources.Owner) player;
        var existing = owner.skyweave$deploymentRequest();
        // Repeated taps cannot extend the grace period or enqueue a later close.
        if (existing != null && valid(player, existing)) return;
        var source = CanopySources.choose(player);
        owner.skyweave$deploymentRequest(source == null ? null : new Request(player.serverLevel(), player.tickCount, source));
    }

    private static void restore(ServerPlayer player, Tag previous) {
        if (previous == null) player.getPersistentData().remove(LAST_TOGGLE);
        else player.getPersistentData().put(LAST_TOGGLE, previous);
    }
    private static boolean valid(ServerPlayer player, Request request) {
        int age = player.tickCount - request.requestedTick;
        if (age < 0 || age > BUFFER_TICKS || player.serverLevel() != request.level
                || !CanopySources.valid(player, request.source) || invalidExceptGround(player)) return false;
        var current = CanopySources.choose(player);
        return current != null && current.backpack() == request.source.backpack()
                && current.host() == request.source.host() && current.slot() == request.source.slot()
                && ItemStack.matches(current.module(), request.source.module())
                && ItemStack.matches(current.canopy(), request.source.canopy())
                && !ParachuteState.equipped(player).isEmpty();
    }
    public static void tick(ServerPlayer player) {
        var owner = (CanopySources.Owner) player;
        var request = owner.skyweave$deploymentRequest();
        if (request == null) return;
        if (ParachuteState.deployed(player) || !valid(player, request)) { clear(player); return; }
        if (player.onGround()) return;
        clear(player);
        // The original toggle rechecks environment, source and successful-toggle debounce now.
        ParachuteState.toggle(player);
    }
}
