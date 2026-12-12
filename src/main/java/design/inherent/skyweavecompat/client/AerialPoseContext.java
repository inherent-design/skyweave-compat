/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client;

import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.lang.reflect.Method;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import punchymoves.api.client.AnimationIntent;
import punchymoves.client.compat.BetterCombatCompat;
import punchymoves.client.render.FirstPersonHandRender;

/** Fresh native suspension queries. Provider readers resolve only after their independent admission. */
public final class AerialPoseContext {
    private AerialPoseContext() {}

    public static boolean suspended(AbstractClientPlayer player) {
        if (!eligible(player) || player.swinging || BetterCombatCompat.isAttacking(player)
                || AnimationIntent.query(player) == AnimationIntent.Kind.SPECIAL_ACTION) return false;
        if (canopy(player)) return true;
        if (player.isFallFlying()) return false;
        return OptionalIntegrations.enabled(Feature.MOVES_UMBRELLA_GLIDE_POSE) && Umbrella.active(player)
                || OptionalIntegrations.enabled(Feature.MOVES_GRAPPLE_POSE) && Grapple.active(player)
                && (!player.onGround() || player.getY() - player.yo > .01);
    }

    public static boolean canopy(AbstractClientPlayer player) {
        return eligible(player) && OptionalIntegrations.enabled(Feature.MOVES_CANOPY_POSE) && Canopy.active(player);
    }

    private static boolean eligible(AbstractClientPlayer player) {
        return !FirstPersonHandRender.active() && player.isAlive() && !player.isSleeping()
                && !player.isSpectator() && !player.isPassenger()
                && !player.isInWaterOrBubble() && !player.isInLava() && !player.getAbilities().flying;
    }

    private static final class Canopy {
        static final Method DEPLOYED = method("com.diggydwarff.parachutist.ParachuteState", "deployed", net.minecraft.world.entity.player.Player.class);
        static final Method INVALID = method("com.diggydwarff.parachutist.ParachuteState", "invalidEnvironment", net.minecraft.world.entity.player.Player.class);
        static final Method EQUIPPED = method("com.diggydwarff.parachutist.ParachuteState", "equipped", net.minecraft.world.entity.player.Player.class);
        static boolean active(AbstractClientPlayer player) {
            return Boolean.TRUE.equals(call(DEPLOYED, null, player)) && !Boolean.TRUE.equals(call(INVALID, null, player))
                    && !((net.minecraft.world.item.ItemStack) call(EQUIPPED, null, player)).isEmpty();
        }
    }

    private static final class Umbrella {
        static final Method GLIDE = method("artifacts.item.UmbrellaItem", "shouldGlide", LivingEntity.class);
        static boolean active(AbstractClientPlayer player) { return Boolean.TRUE.equals(call(GLIDE, null, player)); }
    }

    private static final class Grapple {
        static final Method CLIENT = method("com.yyon.grapplinghook.client.GrappleModClient", "get");
        static final Method TRACKER = method("com.yyon.grapplinghook.client.GrappleModClient", "getClientControllerManager");
        static final Method CONTROLLER = method("com.yyon.grapplinghook.client.physics.ClientPhysicsControllerTracker", "getController", int.class);
        static final Class<?> TYPE = type("com.yyon.grapplinghook.client.physics.controller.GrapplingHookPhysicsController");
        static final Method ACTIVE = method(TYPE, "isControllerActive");
        static final Method KIND = method(TYPE, "getType");
        static final Object HOOK = constant("com.yyon.grapplinghook.content.physics.PhysicsControllers", "GRAPPLING_HOOK");
        static boolean active(AbstractClientPlayer player) {
            var client = call(CLIENT, null);
            if (client == null) return false;
            var tracker = call(TRACKER, client);
            if (tracker == null) return false;
            var controller = call(CONTROLLER, tracker, player.getId());
            if (controller == null || !TYPE.isInstance(controller)) return false;
            try {
                return TYPE.getField("holder").get(controller) == player && TYPE.getField("world").get(controller) == player.level()
                        && Boolean.TRUE.equals(call(ACTIVE, controller)) && HOOK.equals(call(KIND, controller));
            } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Admitted grapple owner contract changed", failure); }
        }
    }

    private static Class<?> type(String name) {
        try { return Class.forName(name); }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException("Admitted aerial provider missing " + name, failure); }
    }
    private static Method method(String owner, String name, Class<?>... parameters) { return method(type(owner), name, parameters); }
    private static Method method(Class<?> owner, String name, Class<?>... parameters) {
        try { return owner.getMethod(name, parameters); }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException("Admitted aerial API changed: " + owner.getName() + "." + name, failure); }
    }
    private static Object constant(String owner, String name) {
        try { return type(owner).getField(name).get(null); }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException("Admitted aerial constant changed: " + owner + "." + name, failure); }
    }
    private static Object call(Method method, Object owner, Object... arguments) {
        try { return method.invoke(owner, arguments); }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException("Admitted aerial query failed: " + method, failure); }
    }
}
