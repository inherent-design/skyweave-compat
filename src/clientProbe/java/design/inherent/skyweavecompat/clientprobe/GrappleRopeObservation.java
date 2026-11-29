/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import com.yyon.grapplinghook.client.GrappleModClient;
import com.yyon.grapplinghook.client.ModKeys;
import com.yyon.grapplinghook.client.physics.controller.GrapplingHookPhysicsController;
import com.yyon.grapplinghook.content.entity.grapplinghook.GrapplinghookEntity;
import com.yyon.grapplinghook.util.Vec;
import design.inherent.skyweavecompat.clientprobe.mixin.GrappleRopeControlAccess;
import net.minecraft.client.Minecraft;

/** Observes actual native swing/climb calls. No native operation replay or game-state writes. */
public final class GrappleRopeObservation {
    private static GrappleRopeObservation active;
    private final Minecraft mc=Minecraft.getInstance();
    private final JsonObject report,summary=new JsonObject();
    private final JsonArray events=new JsonArray();
    private JsonObject pendingSwing,pendingClimb;
    private int swingReturns,climbReturns,totalClimbCalls,climbAtRelease,releasedAt;
    private boolean swingStarted,climbStarted,released;

    GrappleRopeObservation(JsonObject report){this.report=report;active=this;report.add("grappleRopeNative",summary);summary.add("events",events);summary.addProperty("scope","Passive original applyPlayerMovement and calculateClimbingMotion entry/return; native movement/rope/result reads only. No controller/rope/motion writes or native-operation replay.");}
    private boolean owns(GrapplingHookPhysicsController controller){return mc.player!=null && controller.holder==mc.player && controller.world==mc.level && GrappleModClient.get().getClientControllerManager().controllers.get(mc.player.getId())==controller;}
    private JsonObject begin(String kind,GrapplingHookPhysicsController controller){
        check(mc.isSameThread() && events.size()<512,"Rope observation thread/bound differs");
        var access=(GrappleRopeControlAccess)controller;var row=new JsonObject();row.addProperty("kind",kind);row.addProperty("actorTick",mc.player.tickCount);row.addProperty("controllerIdentity",System.identityHashCode(controller));row.addProperty("wingFlying",WingsuitState.flying(mc.player));row.addProperty("forward",access.skyweave$ropeForward());row.addProperty("strafe",access.skyweave$ropeStrafe());row.addProperty("climbKey",ModKeys.CLIMB.get().isDown());row.addProperty("leftKey",mc.options.keyLeft.isDown());row.addProperty("forwardKey",mc.options.keyUp.isDown());events.add(row);return row;
    }
    public static void swing(boolean after,Object target){
        var self=active;if(self==null || !(target instanceof GrapplingHookPhysicsController controller) || !self.owns(controller))return;
        try{
            var access=(GrappleRopeControlAccess)controller;
            if(!after){check(self.pendingSwing==null,"Overlapping native swing call");self.pendingSwing=self.begin("swing",controller);self.pendingSwing.add("before",vector(access.skyweave$ropeMotion()));self.pendingSwing.add("movement",vector(access.skyweave$ropeMovement()));return;}
            var row=self.pendingSwing;check(row!=null,"Swing return lacks native entry");row.add("after",vector(access.skyweave$ropeMotion()));
            var before=row.getAsJsonArray("before");var motion=access.skyweave$ropeMotion();double delta=Math.abs(motion.x-before.get(0).getAsDouble())+Math.abs(motion.y-before.get(1).getAsDouble())+Math.abs(motion.z-before.get(2).getAsDouble());row.addProperty("motionDeltaL1",delta);
            if(self.swingStarted && !self.climbStarted && row.get("wingFlying").getAsBoolean() && row.get("leftKey").getAsBoolean() && row.get("strafe").getAsDouble()>0 && delta>1e-12)self.swingReturns++;
            self.pendingSwing=null;
        }catch(Throwable error){self.fail(error);}
    }
    public static void climb(boolean after,Object target,GrapplinghookEntity hook,double distance,double segment,Vec actual){
        var self=active;if(self==null || !(target instanceof GrapplingHookPhysicsController controller) || !self.owns(controller))return;
        try{
            check(hook.level()==self.mc.level && hook.shootingEntity==self.mc.player && controller.ownsHook(hook.getId()),"Climb call has foreign hook identity");
            if(!after){check(self.pendingClimb==null,"Overlapping native climb call");self.pendingClimb=self.begin("climb",controller);self.pendingClimb.addProperty("hookId",hook.getId());self.pendingClimb.addProperty("distance",distance);self.pendingClimb.addProperty("segment",segment);self.pendingClimb.addProperty("ropeBefore",hook.ropeLength);return;}
            var row=self.pendingClimb;check(row!=null && row.get("hookId").getAsInt()==hook.getId(),"Climb return lacks same-hook entry");row.addProperty("ropeAfter",hook.ropeLength);row.add("actualReturn",vector(actual));check(Double.isFinite(hook.ropeLength),"Nonfinite native rope length");self.totalClimbCalls++;
            if(self.climbStarted && !self.released && row.get("wingFlying").getAsBoolean() && row.get("climbKey").getAsBoolean() && row.get("forwardKey").getAsBoolean() && row.get("forward").getAsDouble()>0 && hook.ropeLength<distance+segment-1e-12)self.climbReturns++;
            self.pendingClimb=null;
        }catch(Throwable error){self.fail(error);}
    }
    void swingPressed(){check(!swingStarted,"Duplicate swing input");swingStarted=true;summary.addProperty("swingPressedAt",mc.player.tickCount);}
    void swingReleased(){check(swingStarted && !climbStarted && swingReturns>=2,"Native sideways swing was not observed");summary.addProperty("swingReleasedAt",mc.player.tickCount);}
    void climbPressed(){check(swingStarted && !climbStarted && climbReturns==0,"Climb baseline or order differs");climbStarted=true;summary.addProperty("climbPressedAt",mc.player.tickCount);}
    void climbReleased(){check(climbStarted && !released && climbReturns>=2,"Native input-driven rope shortening missing");released=true;releasedAt=mc.player.tickCount;climbAtRelease=totalClimbCalls;summary.addProperty("climbReleasedAt",releasedAt);summary.addProperty("climbEventsAtRelease",events.size());}
    boolean ready(){check(!report.has("grappleRopeObservationError"),"Rope native observation failed");return released && mc.player.tickCount-releasedAt>=4 && totalClimbCalls==climbAtRelease;}
    void complete(){check(ready() && pendingSwing==null && pendingClimb==null,"Rope operation/release proof incomplete");summary.addProperty("swingPositiveReturns",swingReturns);summary.addProperty("climbShorteningReturns",climbReturns);summary.addProperty("totalClimbCalls",totalClimbCalls);summary.addProperty("climbCallsAtRelease",climbAtRelease);summary.addProperty("passed",true);active=null;}
    private static JsonArray vector(Vec value){check(value!=null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z),"Nonfinite native rope vector");var a=new JsonArray();a.add(value.x);a.add(value.y);a.add(value.z);return a;}
    private void fail(Throwable error){report.addProperty("grappleRopeObservationError",error.toString());}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
