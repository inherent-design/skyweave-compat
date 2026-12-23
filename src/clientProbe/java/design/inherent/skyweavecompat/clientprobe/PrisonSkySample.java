/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** A small angular grid from the presented image. No synthetic renderer,
 * extra framebuffer, or claim of aesthetic acceptance. */
final class PrisonSkySample {
    private static final int HALF=128, SIDE=2*HALF+1;
    private static final float STEP=.16f/HALF;
    private final short[] luma=new short[SIDE*SIDE];
    private final Matrix4f clip;
    private final Vec3 eye;
    private final float yaw,pitch;
    private int width,height;
    private final JsonObject pass=new JsonObject();
    private final int u,v;

    PrisonSkySample(RenderLevelStageEvent event,JsonObject earlier,BlockPos sky) {
        var camera=event.getCamera();
        eye=camera.getPosition();
        yaw=camera.getYRot();
        pitch=camera.getXRot();
        clip=new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        var main=Minecraft.getInstance().getMainRenderTarget();
        var point=clip.transform(new Vector4f(0,(float)(sky.getY()-eye.y),0,1));
        u=(int)Math.floor((1+point.x/point.w)*.5*main.viewWidth);
        v=(int)Math.floor((1+point.y/point.w)*.5*main.viewHeight);
        pass.add("afterBlockEntities",earlier);
        pass.addProperty("projectedBackingDepth",.5+.5*point.z/point.w);
        pass.add("before",PrisonSkyPass.zenith(main,u,v));
    }

    void after() {
        pass.add("after",PrisonSkyPass.zenith(Minecraft.getInstance().getMainRenderTarget(),u,v));
    }

    void trace(Minecraft mc,BlockPos expected,BlockPos target,JsonObject row) {
        var hit=mc.level.clip(new ClipContext(eye,new Vec3(eye.x,target.getY()+.5,eye.z),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player));
        row.addProperty("firstOverheadHit",hit.getBlockPos().toShortString());
        row.addProperty("firstOverheadBlock",mc.level.getBlockState(hit.getBlockPos()).toString());
        row.addProperty("overheadDistance",hit.getLocation().distanceTo(eye));
        row.addProperty("fieldOfView",mc.options.fov().get());
        if(!mc.options.getCameraType().isFirstPerson()||hit.getType()!=HitResult.Type.BLOCK
                ||!hit.getBlockPos().equals(expected)||hit.getDirection()!=Direction.DOWN)
            throw new IllegalStateException("Unexpected first-person zenith obstruction, expected "+expected);
    }

    static void backing(Minecraft mc,BlockPos sky,JsonObject row) {
        var state=mc.level.getBlockState(sky);
        var model=mc.getBlockRenderer().getBlockModel(state);
        var faces=model.getQuads(state,Direction.DOWN,RandomSource.create(42),ModelData.EMPTY,RenderType.solid());
        row.addProperty("backingFaces",faces.size());
        if(faces.size()!=1)throw new IllegalStateException("Expected one culled sky underside");
        var face=faces.getFirst();
        var id=face.getSprite().contents().name().toString();
        row.addProperty("backingSprite",id);
        row.addProperty("backingAO",face.hasAmbientOcclusion());
        var vertices=face.getVertices();
        row.addProperty("backingUV2",vertices[IQuadTransformer.UV2]);
        row.addProperty("backingABGR",Integer.toHexString(vertices[IQuadTransformer.COLOR]));
        boolean ok=id.equals("minecraft:environment/end_sky") && !face.hasAmbientOcclusion();
        for(int v=0;v<4;v++) {
            int offset=v*IQuadTransformer.STRIDE;
            ok&=vertices[offset+IQuadTransformer.UV2]==LightTexture.pack(13,0)
                    &&vertices[offset+IQuadTransformer.COLOR]==0xffde9772;
        }
        row.addProperty("backingMatches",ok);
    }

    void observe(NativeImage image,BlockPos sky,int radius,JsonObject row) {
        row.add("levelPass",pass);
        width=image.getWidth();
        height=image.getHeight();
        row.addProperty("nativeWidth",width);
        row.addProperty("nativeHeight",height);
        row.addProperty("eyeX",eye.x);
        row.addProperty("eyeY",eye.y);
        row.addProperty("eyeZ",eye.z);
        row.addProperty("cameraYaw",yaw);
        row.addProperty("cameraPitch",pitch);
        double dy=sky.getY()-eye.y;
        if(dy<=0)throw new IllegalStateException("Camera above sky");
        Arrays.fill(luma,(short)-1);
        int count=0,moon=0,night=0;
        long moonSum=0,nightSum=0;
        int bright=0;
        var projected=new Vector4f();
        for(int z=-HALF;z<=HALF;z++)for(int x=-HALF;x<=HALF;x++) {
            float dx=(float)(x*STEP*dy),dz=(float)(z*STEP*dy);
            // Intersect the finite court and stay clear of its boundary.
            if(Math.abs(eye.x+dx-sky.getX()-.5)>radius-1
                    ||Math.abs(eye.z+dz-sky.getZ()-.5)>radius-1)continue;
            clip.transform(projected.set(dx,(float)dy,dz,1));
            float w=projected.w;
            if(!(w>0) || Math.abs(projected.z)>w)continue;
            int u=(int)Math.floor((1+projected.x/w)*.5*width);
            int v=(int)Math.floor((1-projected.y/w)*.5*height);
            if(u<0||u>=width||v<0||v>=height)continue;
            if(x==0&&z==0) {
                row.addProperty("zenithU",u);
                row.addProperty("zenithV",v);
            }
            // Exclude the crosshair from both fields.
            if(Math.abs(u-width/2)<height*.04&&Math.abs(v-height/2)<height*.04)continue;
            int pixel=image.getPixelRGBA(u,v);
            int value=(54*(pixel&255)+183*((pixel>>>8)&255)+19*((pixel>>>16)&255))>>8;
            luma[(z+HALF)*SIDE+x+HALF]=(short)value;
            count++;
            float slope=Math.max(Math.abs(x),Math.abs(z))*STEP;
            if(slope<.05f) {moon++;moonSum+=value;if(value>110)bright++;}
            if(slope>.08f) {night++;nightSum+=value;}
        }
        row.addProperty("directionSamples",count);
        if(moon==0||night==0||!row.has("zenithU"))throw new IllegalStateException("No usable zenith or outer field");
        row.addProperty("zenithSamples",moon);
        row.addProperty("outerSamples",night);
        row.addProperty("zenithBrightFraction",bright/(double)moon);
        row.addProperty("zenithMean",moonSum/(double)moon);
        row.addProperty("outerMean",nightSum/(double)night);
    }

    // Necessary controls only. A bright center alone cannot prove a star
    // field. A small aligned difference alone also accepts a flat rectangle.
    static String failure(JsonObject row) {
        var before=row.getAsJsonObject("levelPass").getAsJsonObject("before");
        var after=row.getAsJsonObject("levelPass").getAsJsonObject("after");
        if(after==null)return "missing-after-level";
        if(before.has("zenithDepth")&&after.has("zenithDepth")) {
            float depth=before.get("zenithDepth").getAsFloat();
            if(depth!=after.get("zenithDepth").getAsFloat())return "changed-terrain-depth";
            if(!(depth>0 && depth<1))return "missing-terrain-depth";
        }
        if(row.get("zenithSamples").getAsInt()<256||row.get("outerSamples").getAsInt()<1024)
            return "insufficient-sky-samples";
        double center=row.get("zenithMean").getAsDouble();
        double bright=row.get("zenithBrightFraction").getAsDouble();
        if(row.get("occlusionControl").getAsBoolean())
            return center<=80 && bright<=.05 ? null : "moon-through-crossing";
        double outer=row.get("outerMean").getAsDouble();
        if(!(center>=110 && center-outer>=64 && bright>=.65))return "missing-moon-contrast";
        if(row.get("name").getAsString().startsWith("east-sky")) {
            double shifted=row.get("offsetMeanDifference").getAsDouble();
            double aligned=row.get("alignedMeanDifference").getAsDouble();
            if(!(row.get("commonDirections").getAsInt()>=4096 && shifted>=.5 && aligned<=shifted*.5))
                return "indistinct-or-moving-star-field";
        }
        return null;
    }

    // Compare the same world directions with a deliberately shifted control.
    // A flat or obscured field can give a small difference for both.
    void compare(PrisonSkySample west,JsonObject row) {
        double distance=eye.distanceTo(west.eye);
        row.addProperty("eyeDisplacement",distance);
        if(width!=west.width||height!=west.height||Math.abs(distance-10)>.02
                ||Math.abs(eye.y-west.eye.y)>.01||Math.abs(pitch-west.pitch)>.01
                ||Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw-west.yaw))>.01)
            throw new IllegalStateException("Different camera or viewport across translated views");
        int samples=0;
        long aligned=0,shifted=0;
        for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE-8;x++) {
            if(Math.max(Math.abs(x-HALF),Math.abs(z-HALF))*STEP<.09f)continue;
            int i=z*SIDE+x;
            if(luma[i]<0||west.luma[i]<0||luma[i+8]<0)continue;
            aligned+=Math.abs(luma[i]-west.luma[i]);
            shifted+=Math.abs(luma[i+8]-west.luma[i]);
            samples++;
        }
        if(samples==0)throw new IllegalStateException("No common outer directions");
        row.addProperty("commonDirections",samples);
        row.addProperty("alignedMeanDifference",aligned/(double)samples);
        row.addProperty("offsetMeanDifference",shifted/(double)samples);
    }
}
