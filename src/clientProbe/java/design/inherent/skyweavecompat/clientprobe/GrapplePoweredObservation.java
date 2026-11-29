/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import com.yyon.grapplinghook.client.GrappleModClient;
import com.yyon.grapplinghook.client.ModKeys;
import com.yyon.grapplinghook.client.physics.controller.GrapplingHookPhysicsController;
import com.yyon.grapplinghook.util.Vec;
import design.inherent.skyweavecompat.clientprobe.mixin.GrapplePoweredMotionAccess;
import net.minecraft.client.Minecraft;

/** Passive original-operation journal. Never calls the fuel-consuming getRocketFunctioning(). */
public final class GrapplePoweredObservation {
    private static GrapplePoweredObservation active;
    private final Minecraft mc=Minecraft.getInstance();
    private final JsonObject report,summary=new JsonObject();
    private final JsonArray events=new JsonArray();
    private final boolean motor;
    private JsonObject pendingMotor,pendingRocket;
    private int motorCalls,changedMotor,positiveRocket,fuelSpends,zeroRocketAfterRelease,zeroRocketBeforePress;
    private int motorCallsAtRelease,releasedAt;
    private boolean pressed,released;

    GrapplePoweredObservation(JsonObject report,boolean motor) {
        this.report=report;this.motor=motor;active=this;
        report.add("grapplePoweredNative",summary);summary.add("events",events);
        summary.addProperty("scope","Read-only callbacks around original MotorBehavior motion and rocket return/fuel; no mutating getter replay, vector/fuel/controller writes, or original-result replacement.");
    }
    private boolean owns(GrapplingHookPhysicsController controller) {
        return mc.player!=null && controller.holder==mc.player && controller.world==mc.level
                && GrappleModClient.get().getClientControllerManager().controllers.get(mc.player.getId())==controller;
    }
    private JsonObject begin(String kind,GrapplingHookPhysicsController controller) {
        check(mc.isSameThread() && events.size()<512,"Powered native observation thread/bound differs");
        var row=new JsonObject();row.addProperty("kind",kind);row.addProperty("actorTick",mc.player.tickCount);
        row.addProperty("controllerIdentity",System.identityHashCode(controller));row.addProperty("wingFlying",WingsuitState.flying(mc.player));
        row.addProperty("keyDown",(kind.equals("motor")?ModKeys.TOGGLE_MOTOR:ModKeys.ROCKET).get().isDown());
        events.add(row);return row;
    }
    public static void motor(boolean after,GrapplingHookPhysicsController controller) {
        var self=active;if(self==null || !self.owns(controller))return;
        try {
            Vec motion=((GrapplePoweredMotionAccess)controller).skyweave$observedMotion();
            if(!after){check(self.pendingMotor==null,"Overlapping original motor operation");self.pendingMotor=self.begin("motor",controller);self.pendingMotor.add("before",vector(motion));return;}
            var row=self.pendingMotor;check(row!=null,"Original motor return lacks entry");row.add("after",vector(motion));self.motorCalls++;
            var before=row.getAsJsonArray("before");double delta=Math.abs(motion.x-before.get(0).getAsDouble())+Math.abs(motion.y-before.get(1).getAsDouble())+Math.abs(motion.z-before.get(2).getAsDouble());row.addProperty("motionDeltaL1",delta);
            if(delta>1e-12 && row.get("wingFlying").getAsBoolean() && row.get("keyDown").getAsBoolean())self.changedMotor++;
            self.pendingMotor=null;
        }catch(Throwable error){self.fail(error);}
    }
    public static void rocket(boolean after,GrapplingHookPhysicsController controller,Vec actual) {
        var self=active;if(self==null || !self.owns(controller))return;
        try {
            double fuel=GrappleModClient.get().getClientControllerManager().rocketFuel;check(Double.isFinite(fuel),"Nonfinite original rocket fuel");
            if(!after){check(self.pendingRocket==null,"Overlapping original rocket operation");self.pendingRocket=self.begin("rocket",controller);self.pendingRocket.addProperty("fuelBefore",fuel);return;}
            var row=self.pendingRocket;check(row!=null,"Original rocket return lacks entry");row.add("actualReturn",vector(actual));row.addProperty("fuelAfter",fuel);row.addProperty("nativeProgression",controller.getRocketProgression());row.addProperty("nativeRocketKeyDown",controller.isRocketKeyDown());
            double magnitude=Math.abs(actual.x)+Math.abs(actual.y)+Math.abs(actual.z);
            if(row.get("wingFlying").getAsBoolean() && row.get("keyDown").getAsBoolean() && magnitude>1e-12){self.positiveRocket++;if(fuel<row.get("fuelBefore").getAsDouble())self.fuelSpends++;}
            if(!self.pressed && row.get("wingFlying").getAsBoolean() && !row.get("keyDown").getAsBoolean() && magnitude==0)self.zeroRocketBeforePress++;
            if(self.released && !row.get("keyDown").getAsBoolean() && magnitude==0 && !controller.isRocketKeyDown())self.zeroRocketAfterRelease++;
            self.pendingRocket=null;
        }catch(Throwable error){self.fail(error);}
    }
    void pressed(){check(!pressed,"Duplicate powered native input");check(motor?motorCalls==0:zeroRocketBeforePress>=2,"Native powered OFF baseline missing");pressed=true;summary.addProperty("pressedAt",mc.player.tickCount);}
    void released(){check(pressed && !released,"Powered release lacks press");released=true;releasedAt=mc.player.tickCount;motorCallsAtRelease=motorCalls;summary.addProperty("releasedAt",releasedAt);}
    boolean ready() {
        check(!report.has("grapplePoweredObservationError"),"Powered native observation failed");
        return released && mc.player.tickCount-releasedAt>=4 && (motor?changedMotor>=2 && motorCalls==motorCallsAtRelease:positiveRocket>=2 && fuelSpends>=2 && zeroRocketAfterRelease>=2);
    }
    void complete() {
        check(ready() && pendingMotor==null && pendingRocket==null,"Powered native press/operation/release proof incomplete");
        summary.addProperty("zeroRocketBeforePress",zeroRocketBeforePress);summary.addProperty("originalMotorCalls",motorCalls);summary.addProperty("changedMotorDuringWing",changedMotor);summary.addProperty("nonzeroRocketDuringWing",positiveRocket);summary.addProperty("nativeFuelSpendReturns",fuelSpends);summary.addProperty("zeroRocketAfterRelease",zeroRocketAfterRelease);summary.addProperty("passed",true);active=null;
    }
    private static JsonArray vector(Vec value){check(value!=null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z),"Nonfinite original powered vector");var out=new JsonArray();out.add(value.x);out.add(value.y);out.add(value.z);return out;}
    private void fail(Throwable error){report.addProperty("grapplePoweredObservationError",error.toString());}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
