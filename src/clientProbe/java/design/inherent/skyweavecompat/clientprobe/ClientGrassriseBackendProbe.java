/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Actual backend and transformed ABI observation; deliberately has no Iris type dependencies. */
final class ClientGrassriseBackendProbe {
    private boolean done;
    ClientGrassriseBackendProbe(){NeoForge.EVENT_BUS.addListener(this::tick);}
    private void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();if(done || mc.getOverlay()!=null || !(mc.screen instanceof TitleScreen))return;
        done=true;var report=new JsonObject();
        try {
            require(Files.isRegularFile(FMLPaths.GAMEDIR.get().resolve("grassrise-fixture.json")),"Missing fixture marker");
            var integration=Class.forName("dev.grassrise.neoforge.Integration");
            var select=integration.getMethod("select",boolean.class,String.class,String.class);
            String mode=integration.getMethod("mode").invoke(null).toString();
            report.addProperty("nativeBackend",mode);
            report.addProperty("compatRecipeAdapter",design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                design.inherent.skyweavecompat.Feature.GRASSRISE_SHADERS));
            report.addProperty("nativeShaderIntegration",(boolean)integration.getMethod("shaders").invoke(null));
            require(mode.equals(System.getProperty("skyweave_compat.probe.grassrise.expectedBackend")),"Native backend differs from explicit control");
            require(select.invoke(null,true,"1.21.1","0.8.13+mc1.21.1").toString().equals("SODIUM"),"Stable native backend");
            require(select.invoke(null,false,"1.21.1","0.8.14-beta.3+mc1.21.1").toString().equals("DISABLED"),"Server retains native refusal");
            require(select.invoke(null,true,"1.21.2","0.8.14-beta.3+mc1.21.1").toString().equals("DISABLED"),"Wrong Minecraft retains native refusal");
            require(select.invoke(null,true,"1.21.1","future").toString().equals("UNSUPPORTED_SODIUM"),"Future provider retains native refusal");
            var quad=Class.forName("net.caffeinemc.mods.sodium.client.render.frapi.mesh.QuadViewImpl");
            boolean oldY;
            try { quad.getMethod("getY",int.class);oldY=true; }
            catch(NoSuchMethodException missing) { oldY=false; }
            report.addProperty("nativeLegacyQuadY",oldY);
            boolean prefixedY;
            try { quad.getMethod("sodium$getY",int.class);prefixedY=true; }
            catch(NoSuchMethodException missing) { prefixedY=false; }
            report.addProperty("nativePrefixedQuadY",prefixedY);
            boolean expectedPrefixed=Boolean.parseBoolean(System.getProperty("skyweave_compat.probe.grassrise.prefixedQuad","true"));
            require(prefixedY==expectedPrefixed,"Actual native quad API differs from selected control");
            var renderer=Class.forName("net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer");
            boolean context=Class.forName("dev.grassrise.betterlighting.SodiumLightingContext").isAssignableFrom(renderer);
            report.addProperty("nativeSodiumLightingContext",context);
            var exported=FMLPaths.GAMEDIR.get().resolve(".mixin.out/class/net/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer.class");
            int oldCalls=0,newCalls=0;
            if(Files.isRegularFile(exported)) {
                var node=new org.objectweb.asm.tree.ClassNode();
                new org.objectweb.asm.ClassReader(Files.readAllBytes(exported)).accept(node,0);
                for(var method:node.methods) if(method.name.contains("grassriseShaders$mark"))
                    for(var instruction:method.instructions)
                        if(instruction instanceof org.objectweb.asm.tree.MethodInsnNode call
                        && call.owner.equals("net/caffeinemc/mods/sodium/client/render/frapi/mesh/MutableQuadViewImpl") && call.desc.equals("(I)F")) {
                        if(call.name.equals("getY"))oldCalls++;
                        if(call.name.equals("sodium$getY"))newCalls++;
                        }
            }
            report.addProperty("nativeGrassriseLegacyQuadCalls",oldCalls);
            report.addProperty("nativeGrassrisePrefixedQuadCalls",newCalls);
            boolean expectedShaders=Boolean.parseBoolean(System.getProperty("skyweave_compat.probe.grassrise.expectShaders","true"));
            require((boolean)integration.getMethod("shaders").invoke(null)==(mode.equals("SODIUM") && expectedShaders),"Actual native shader admission");
            if(mode.equals("SODIUM")) require(context && oldCalls==(expectedShaders && !expectedPrefixed?1:0)
                && newCalls==(expectedShaders && expectedPrefixed?1:0),"Actual native lighting context and shader ABI calls");
            report.addProperty("configuredBackend",design.inherent.skyweavecompat.OptionalIntegrations.configured(
                design.inherent.skyweavecompat.Feature.GRASSRISE_SODIUM_BACKEND));
            report.addProperty("activeBackend",design.inherent.skyweavecompat.OptionalIntegrations.enabled(
                design.inherent.skyweavecompat.Feature.GRASSRISE_SODIUM_BACKEND));
            report.addProperty("bootstrapModule",design.inherent.skyweavecompat.bootstrap.BootstrapStartup.class.getModule().getName());
            report.addProperty("privateBootstrapRepairTrial",Boolean.getBoolean("skyweave_compat.probe.grassrise.repairTrial"));
            report.addProperty("passed",true);
            report.addProperty("scope","Actual loaded provider backend, native quad API and transformed context/emitter census. No shader transform, blade rendering, canonical bootstrap configuration or migration acceptance claim");
        }catch(Throwable failure){failure.printStackTrace();report.addProperty("passed",false);report.addProperty("error",failure.toString());}
        finally {
            try{Files.writeString(FMLPaths.GAMEDIR.get().resolve("grassrise-proof.json"),report.toString());}
            catch(Exception failure){throw new IllegalStateException(failure);}mc.stop();
        }
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
}
