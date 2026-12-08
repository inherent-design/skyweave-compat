/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.ParachuteState;
import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.parachutist.CanopySources;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

/** Separate landing diagnostic. After arrangement, observes the original movement/damage owners. */
final class CanopyLandingFixture {
    private final String kind;
    private final JsonArray events = new JsonArray();
    private ServerPlayer actor;
    private String phase = "ready";
    private int tick, attachedTicks, landedAt = -1;
    private GrappleWingFixture observedGrapple;
    private int firstHook, secondHook;
    private boolean bothAtGround;
    private float initialHealth;
    private double fallDamage;
    private boolean retracted, detached, reopened;
    private boolean sourceWithdrawn, sourceClosed;
    private CanopySources.Binding withdrawnBinding;

    CanopyLandingFixture(String kind, JsonObject report) {
        check(Set.of("canopy-first", "hook-first", "retract", "hook-only", "fling-rehook", "canopy-only", "source-loss").contains(kind), "Unknown landing diagnostic");
        this.kind = kind;
        report.addProperty("landingKind", kind);
        report.add("landingEvents", events);
        report.addProperty("scope", "Actual TCP native canopy/ceiling-hook inputs through impact; fixture gear, initial position, ceiling and floor. The source-loss case withdraws actual equipment after joint flight. No canopy-state, motion, fall-distance or damage writes. This is not hardware or arbitrary-latency acceptance.");
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, (LivingFallEvent event) -> {
            if (event.getEntity() != actor) return;
            var row = event("fall-event");
            row.addProperty("distance", event.getDistance());
            row.addProperty("cancelledAtLowestListener", event.isCanceled());
        });
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
            if (event.getEntity() != actor) return;
            var row = event("damage-post");
            row.addProperty("damage", event.getNewDamage());
            row.addProperty("damageType", event.getSource().getMsgId());
            if (event.getSource().getMsgId().equals("fall")) fallDamage += event.getNewDamage();
        });
    }

    void arrange(ServerPlayer player) {
        check(actor == null, "Landing diagnostic may arrange only once");
        actor = player;
        initialHealth = player.getHealth();
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
            player.serverLevel().setBlockAndUpdate(new BlockPos(x, 170, z), Blocks.STONE.defaultBlockState());
        event("arranged");
    }

    String observe(int tick, GrappleWingFixture grapple, int toggles) {
        this.tick = tick;
        observedGrapple = grapple;
        boolean open = ParachuteState.deployed(actor);
        boolean fully = ParachuteState.fullyOpen(actor);
        var hook = grapple.snapshot(actor);
        boolean attached = hook.get("attached").getAsBoolean();
        if (attached) {
            attachedTicks++;
            int id = hook.get("hookId").getAsInt();
            if (firstHook == 0) firstHook = id;
            else if (detached && id != firstHook) secondHook = id;
            check(actor.getY() < 170, "Ceiling hook crossed its anchor");
        }
        var binding = ((CanopySources.Owner) actor).skyweave$canopyBinding();
        var frame = event("server-post-tick");
        frame.add("hook", hook);
        frame.addProperty("bindingPresent", binding != null);
        frame.addProperty("nativeToggles", toggles);
        frame.addProperty("wingsuitFlying", WingsuitState.flying(actor));
        if (phase.equals("ready") && fully) phase = "canopy-ready";
        if (attachedTicks >= 5 && !detached) {
            if (kind.equals("hook-only") || kind.equals("fling-rehook") || fully) phase = "joint-ready";
            if (kind.equals("source-loss") && fully && !sourceWithdrawn) {
                var body = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(actor).orElseThrow()
                        .getStacksHandler("body").orElseThrow().getStacks();
                var removed = body.extractItem(0, 1, false);
                check(!removed.isEmpty() && body.getStackInSlot(0).isEmpty(), "Could not withdraw actual canopy source");
                withdrawnBinding = binding;
                var withdrawal = event("fixture-equipment-withdrawn");
                withdrawal.addProperty("source", removed.save(actor.registryAccess()).toString());
                sourceWithdrawn = true;
            }
            if (kind.equals("source-loss") && sourceWithdrawn && !open) {
                // A closed canopy may advertise another available source. It must
                // not retain or deploy the invalidated source automatically.
                check(binding == null && !CanopySources.valid(actor, withdrawnBinding), "Native source closure retained its binding");
                sourceClosed = true;
                phase = "source-closed-attached";
            }
            if (kind.equals("retract") && toggles == 2 && !open) {
                retracted = true;
                phase = "closed-attached";
            }
        }
        if (attachedTicks >= 5 && !attached && hook.get("hookId").getAsInt() == 0 && !detached) {
            detached = true;
            event("detached");
            check(!kind.equals("retract") || retracted, "Retraction did not precede native detach");
            phase = "detached-ready";
        }
        if (kind.equals("canopy-only") && fully) detached = true;
        if (detached && fully) {
            reopened = true;
            phase = "landing-open";
        }
        boolean physicalFloor = actor.onGround() && Math.abs(actor.getY() - 101) < .0001
                && actor.serverLevel().getBlockState(BlockPos.containing(actor.getX(), 100, actor.getZ())).is(Blocks.STONE);
        frame.addProperty("physicalFixtureFloor", physicalFloor);
        if (detached && actor.onGround() && !physicalFloor) event("ground-flag-away-from-floor");
        if (detached && physicalFloor && landedAt < 0) {
            landedAt = tick;
            event("ground-contact");
        }
        if (!actor.isAlive() && landedAt < 0) {
            landedAt = tick;
            event("death-before-ground-post-tick");
        }
        if (actor.isAlive() && !physicalFloor) landedAt = -1;
        if (landedAt >= 0 && tick - landedAt >= 8) phase = "landed";
        return phase;
    }

    void movement(com.yyon.grapplinghook.network.serverbound.PlayerMovementC2SPayload payload, boolean after) {
        if (actor == null) return;
        var row = event(after ? "movement-packet-return" : "movement-packet-head");
        row.addProperty("payloadOwnerMatches", payload.entityId() == actor.getId());
        row.addProperty("payloadY", payload.pos().y());
        row.addProperty("payloadVelocityY", payload.motion().y());
    }

    void set(boolean value) {
        if (actor == null) return; // Native reset during arrangement precedes the observed flight.
        var row = event("native-set-head");
        row.addProperty("requestedOpen", value);
        row.addProperty("caller", StackWalker.getInstance().walk(s -> s.skip(2).limit(24).map(f -> f.getClassName()+"."+f.getMethodName()).toList()).toString());
    }

    JsonObject result(int toggles) {
        check(phase.equals("landed") && detached && (kind.equals("canopy-only") || attachedTicks >= 5), "Incomplete landing sequence");
        check(!kind.equals("fling-rehook") || secondHook != 0 && bothAtGround, "Second native hook/canopy was not present at physical ground contact");
        check(kind.equals("hook-only") || kind.equals("source-loss") || reopened, "No fully-open post-detach server canopy observed");
        check(!kind.equals("source-loss") || sourceWithdrawn && sourceClosed && !ParachuteState.deployed(actor)
                && fallDamage > 0, "Equipment loss did not restore native closure and damaging landing");
        check(!kind.equals("retract") || retracted, "Missing explicit retraction");
        var result = new JsonObject();
        result.addProperty("kind", kind);
        result.addProperty("initialHealth", initialHealth);
        result.addProperty("finalHealth", actor.getHealth());
        result.addProperty("fallDamage", fallDamage);
        result.addProperty("alive", actor.isAlive());
        result.addProperty("attachedTicks", attachedTicks);
        result.addProperty("secondHook", secondHook);
        result.addProperty("bothAtGround", bothAtGround);
        result.addProperty("landedAt", landedAt);
        result.addProperty("nativeToggles", toggles);
        result.addProperty("sourceWithdrawn", sourceWithdrawn);
        result.addProperty("sourceClosed", sourceClosed);
        result.addProperty("protectedLanding", fallDamage == 0 && actor.isAlive());
        // An observed failure is retained as data; the outer driver validates the expected control.
        result.addProperty("passed", true);
        return result;
    }

    private JsonObject event(String operation) {
        check(events.size() < 12000, "Landing trace bound exceeded");
        var row = new JsonObject();
        row.addProperty("operation", operation);
        row.addProperty("tick", tick);
        row.addProperty("nativeServerTick", actor.server.getTickCount());
        row.addProperty("nativeActorTick", actor.tickCount);
        row.addProperty("phase", phase);
        row.addProperty("y", actor.getY());
        row.addProperty("dy", actor.getDeltaMovement().y);
        row.addProperty("onGround", actor.onGround());
        row.addProperty("verticalCollision", actor.verticalCollision);
        row.addProperty("x", actor.getX());
        row.addProperty("z", actor.getZ());
        row.addProperty("fallDistance", actor.fallDistance);
        row.addProperty("health", actor.getHealth());
        row.addProperty("deployed", ParachuteState.deployed(actor));
        row.addProperty("fullyOpen", ParachuteState.fullyOpen(actor));
        row.addProperty("openingAge", ParachuteState.openingAge(actor));
        row.addProperty("equipped", !ParachuteState.equipped(actor).isEmpty());
        row.addProperty("invalidEnvironment", ParachuteState.invalidEnvironment(actor));
        if (observedGrapple != null && !operation.equals("server-post-tick")) {
            var hook = observedGrapple.snapshot(actor);
            row.add("hook", hook);
            if (Math.abs(actor.getY()-101) < .0001 && actor.onGround() && ParachuteState.fullyOpen(actor)
                    && hook.get("attached").getAsBoolean() && secondHook != 0) bothAtGround = true;
        }
        events.add(row);
        return row;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
