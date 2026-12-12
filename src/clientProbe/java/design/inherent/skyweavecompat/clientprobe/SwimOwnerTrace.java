/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;

/** Read-only original tread -> Moves -> actual body-consumer journal. */
public final class SwimOwnerTrace {
    private static SwimOwnerTrace active;
    private final Minecraft mc;
    private final Path output;
    private final CameraType priorCamera;
    private final JsonArray rows = new JsonArray();
    private final IdentityHashMap<HumanoidModel<?>, Integer> models = new IdentityHashMap<>();
    private int phase, age, render, sequence, sampledTick = Integer.MIN_VALUE;
    private boolean sample;
    final JsonObject report = new JsonObject();

    SwimOwnerTrace(Minecraft mc, Path output) throws Exception {
        require(active == null && Boolean.getBoolean("skyweave_compat.probe.swimOwner"), "Explicit sole swim observer required");
        for (var entry : Map.of("punchy_moves", "1.1", "amendments", "1.21-2.3.6").entrySet())
            require(net.neoforged.fml.ModList.get().getModContainerById(entry.getKey())
                .map(m -> m.getModInfo().getVersion().toString().equals(entry.getValue())).orElse(false), "Swim observer provider differs");
        var configs = Class.forName("net.mehvahdjukaar.amendments.configs.ClientConfigs");
        require(Boolean.TRUE.equals(((java.util.function.Supplier<?>) configs.getField("SURFACE_SWIM_ANIMATION").get(null)).get()), "Native tread client policy must be ON");
        this.mc=mc; this.output=output; priorCamera=mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        report.addProperty("scope", "Read-only local native tread apply HEAD/RETURN, Moves base/finish and original body render consumer. Existing native auto-float/Sneak dive/Jump return and dry reset. No forward swim-stroke, first-person, remote, shader, cost or fitting acceptance.");
        report.add("poses", rows); active=this;
    }
    void context(int phase, int age) { this.phase=phase; this.age=age; }
    public static void beginRender(LivingEntity actor) {
        var s=active; if(s==null || actor!=s.mc.player) return;
        s.render++; s.sample=actor.tickCount!=s.sampledTick;
        if(s.sample) s.sampledTick=actor.tickCount;
    }
    public static void nativePose(String stage, LivingEntity actor, HumanoidModel<?> model, float amount) {
        pose(stage,actor,model);
        var s=active; if(s!=null && s.accept(actor,model) && s.sample) {
            require(Float.isFinite(amount), "Nonfinite native tread amount");
            s.rows.get(s.rows.size()-1).getAsJsonObject().addProperty("nativeAmount",amount);
        }
    }
    public static void pose(String stage, LivingEntity actor, HumanoidModel<?> model) {
        var s=active; if(s==null || !s.accept(actor,model) || !s.sample) return;
        require(s.rows.size()<3600,"Swim pose journal bound"); var r=new JsonObject();
        r.addProperty("stage",stage); r.addProperty("render",s.render); r.addProperty("sequence",++s.sequence);
        r.addProperty("model",s.models.computeIfAbsent(model,ignored->s.models.size()+1));
        r.addProperty("phase",s.phase); r.addProperty("age",s.age); r.addProperty("tick",actor.tickCount);
        r.addProperty("inWater",actor.isInWater()); r.addProperty("visuallySwimming",actor.isVisuallySwimming());
        r.addProperty("onGround",actor.onGround()); r.addProperty("using",actor.isUsingItem());
        for(var entry : Map.of("head",model.head,"body",model.body,"rightArm",model.rightArm,"leftArm",model.leftArm,"rightLeg",model.rightLeg,"leftLeg",model.leftLeg).entrySet()) r.add(entry.getKey(),components(entry.getValue()));
        var p=(PlayerModel<?>)model; r.add("rightSleeve",components(p.rightSleeve)); r.add("leftSleeve",components(p.leftSleeve));
        s.rows.add(r);
    }
    private boolean accept(LivingEntity actor,HumanoidModel<?> model) { return actor==mc.player && model instanceof PlayerModel<?> && phase>=2 && phase<=7; }
    private static JsonArray components(ModelPart p) { var a=new JsonArray(); for(float v:new float[]{p.x,p.y,p.z,p.xRot,p.yRot,p.zRot}) {require(Float.isFinite(v),"Nonfinite swim pose");a.add(v);} return a; }
    void finish() {
        var summary=new JsonArray();
        for(int context:new int[]{2,3,4,5,7}) {
            var groups=new LinkedHashMap<String,Map<String,JsonObject>>();
            for(var value:rows) {var r=value.getAsJsonObject();if(r.get("phase").getAsInt()==context && r.get("age").getAsInt()>=10) groups.computeIfAbsent(r.get("render")+":"+r.get("model"),ignored->new HashMap<>()).put(r.get("stage").getAsString(),r);}
            int complete=0,changed=0,lost=0,dry=0;double error=0;
            for(var g:groups.values()) {
                if(g.keySet().containsAll(Set.of("moves-before","moves-after","body-final")) && !g.get("body-final").get("inWater").getAsBoolean()) dry++;
                if(!g.keySet().containsAll(Set.of("tread-before","tread-after","moves-before","moves-after","body-final"))) continue;
                complete++;
                for(String part:List.of("head","body","rightArm","leftArm","rightLeg","leftLeg")) for(int axis=0;axis<6;axis++) {
                    double before=g.get("tread-before").getAsJsonArray(part).get(axis).getAsDouble();
                    double after=g.get("tread-after").getAsJsonArray(part).get(axis).getAsDouble();
                    if(Math.abs(before-after)<1e-5)continue; changed++;
                    double delta=after-g.get("body-final").getAsJsonArray(part).get(axis).getAsDouble();
                    double e=axis<3?Math.abs(delta):Math.abs(Math.atan2(Math.sin(delta),Math.cos(delta)));
                    error=Math.max(error,e);if(e>1e-5)lost++;
                }
            }
            var r=new JsonObject();r.addProperty("phase",context);r.addProperty("completeTreadMovesBodyGroups",complete);r.addProperty("dryMovesBodyGroups",dry);r.addProperty("nativeChangedChannels",changed);r.addProperty("changedChannelsDifferentAtFinal",lost);r.addProperty("maxNativeToFinalDifference",error);summary.add(r);
            if(context==2||context==5) require(complete>=20 && changed>0,"Native tread/Moves/body producer coverage absent for settled float");
            if(context==7) require(dry>=10,"Dry Moves/body return coverage absent");
        }
        report.add("summary",summary);report.addProperty("status","observed_original_producers_and_final_consumer_not_a_pose_preservation_verdict");
    }
    void capture(String context) throws Exception {
        try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"Swim image bounds");
            var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}
            var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Swim image size");
            java.nio.file.Files.write(output.resolve("swim-"+context+".jpg"),bytes.toByteArray(),java.nio.file.StandardOpenOption.CREATE_NEW);
        }
    }
    void close() { if(active==this)active=null;mc.options.setCameraType(priorCamera); }
    private static void require(boolean ok,String message) {if(!ok)throw new IllegalStateException(message);}
}
