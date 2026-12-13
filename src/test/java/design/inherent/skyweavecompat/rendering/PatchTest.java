// SPDX-License-Identifier: LGPL-3.0-only
package design.inherent.skyweavecompat.rendering;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import static org.junit.jupiter.api.Assertions.*;

public final class PatchTest {
    private static final String TARGET = "foundry.veil.impl.client.render.shader.program.ShaderProgramImpl$Wrapper";
    @Test void wrapsReleasedVeilIncludingItsOriginalIrisInjections() throws Exception {
        MixinBootstrap.init();
        var service = (TestMixinService) MixinService.getService();
        var transformer = service.transformer();
        MixinEnvironment.getCurrentEnvironment().setActiveTransformer(transformer);
        MixinExtrasBootstrap.init();
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        // Load the original shipped mixin directly, without the game's full Veil plugin.
        Mixins.addConfiguration("veil-original-test.mixins.json");
        Mixins.addConfiguration("framebuffer-test.mixins.json");
        Mixins.addConfiguration("sdl-original-test.mixins.json");
        Mixins.addConfiguration("iris-nametag-test.mixins.json");
        Mixins.addConfiguration("iris-outline-original-test.mixins.json");
        Mixins.addConfiguration("rendering-test.mixins.json");
        Mixins.addConfiguration("direct-source-rendering-test.mixins.json");
        Mixins.addConfiguration("dh-projection-test.mixins.json");
        Mixins.addConfiguration("veil-input-test.mixins.json");
        Mixins.addConfiguration("easy-anvils-test.mixins.json");
        Mixins.addConfiguration("coverage-test.mixins.json");
        if (!Boolean.getBoolean("skyweave.test.dhFullStorage")) Mixins.addConfiguration("coverage-cropped-test.mixins.json");
        Mixins.addConfiguration("dh-completion-test.mixins.json");
        Mixins.addConfiguration("dh-resources-test.mixins.json");
        byte[] original;
        try (var in = service.getResourceAsStream(TARGET.replace('.', '/') + ".class")) {
            original = in.readAllBytes();
        }
        byte[] transformed = transformer.transformClassBytes(TARGET, TARGET, original);
        var node = new ClassNode();
        new ClassReader(transformed).accept(node, 0);
        var apply = method(node, "apply");
        var clear = method(node, "clear");
        assertTrue(calls(apply, "veilIrisFix$apply") > 0, "outer apply must invoke our wrapper");
        assertTrue(calls(clear, "veilIrisFix$clear") > 0, "outer clear must invoke our wrapper");
        assertTrue(node.methods.stream().anyMatch(m -> calls(m, "veil$bindSimpleFramebuffer") > 0),
                "released Veil injection must be present inside the wrapped method");
        assertTrue(node.methods.stream().anyMatch(m -> calls(m, "bindDefault") > 0));
        assertEquals(2, calls(method(node, "veilIrisFix$restore"), "_glBindFramebuffer"));
        assertFalse(method(node, "veilIrisFix$clear").tryCatchBlocks.isEmpty(), "restoration must run on clear failure");
        FramebufferProbe.verify(transformed);
        VeilInputProbe.verify(service, transformer);
        var anvil = transformed(service, transformer, "fuzs.easyanvils.world.inventory.ModAnvilMenu");
        var recipe = anvil.methods.stream().filter(m -> m.name.equals("createResult") && m.desc.startsWith("(Lnet/minecraft/world/item/ItemStack;")).findFirst().orElseThrow();
        assertEquals(1, calls(recipe, "skyweave$validFreeRepair"), "guard exactly the native zero-cost validity read");
        assertEquals(1, anvil.methods.stream().filter(m -> m.name.equals("mayPickup")).count(), "retain the native zero-cost pickup implementation");
        var completion = transformed(service, transformer, "com.seibel.distanthorizons.core.util.threading.PriorityTaskPicker");
        assertEquals(1, calls(method(completion, "shutdownNow"), "skyweave$await"));
        var clientWorld = transformed(service, transformer, "com.seibel.distanthorizons.core.world.DhClientWorld");
        assertEquals(1, calls(method(clientWorld, "close"), "skyweave$join"), "wrap the original level-close join once");
        var display = transformed(service, transformer, "net.minecraft.client.renderer.entity.DisplayRenderer$TextDisplayRenderer");
        assertEquals(1, display.methods.stream().filter(m -> m.name.equals("renderInner"))
                .mapToLong(m -> calls(m, "skyweave$skipTextDisplayShadow")).sum(), "inject the concrete overload once, not its bridge");
        ShadowPassProbe.verify(display, "skyweave$skipTextDisplayShadow");
        assertEquals(1, display.methods.stream().filter(m -> m.name.equals("renderInner"))
                .mapToLong(m -> calls(m, "skyweave$textDisplayLighting")).sum());
        var entity = transformed(service, transformer, "net.minecraft.client.renderer.entity.EntityRenderer");
        assertEquals(1, calls(method(entity, "renderNameTag"), "skyweave$skipNametagShadow"));
        assertEquals(0, calls(method(entity, "render"), "skyweave$skipNametagShadow"));
        var nameInstructions = Arrays.asList(method(entity, "renderNameTag").instructions.toArray());
        int guard = -1, material = -1;
        for (int i = 0; i < nameInstructions.size(); i++) {
            if (nameInstructions.get(i) instanceof MethodInsnNode call) {
                if (call.name.endsWith("skyweave$skipNametagShadow")) guard = i;
                if (call.name.endsWith("setNameTagId")) material = i;
            }
        }
        assertTrue(guard >= 0 && material > guard, "cancel before Iris installs nametag material state");
        ShadowPassProbe.verify(entity, "skyweave$skipNametagShadow");
        assertEquals(1, calls(method(entity, "renderNameTag"), "skyweave$nametagLighting"));
        assertEquals(0, calls(method(entity, "render"), "skyweave$nametagLighting"));
        var constructDispatcher = transformed(service, transformer,
                "dev.ryanhcode.sable.sublevel.render.dispatcher.VanillaSubLevelRenderDispatcher");
        assertEquals(1, calls(method(constructDispatcher, "renderSectionLayer"), "skyweave$chunked"));
        assertEquals(1, calls(method(constructDispatcher, "renderAfterSections"), "skyweave$single"));
        for (String pass : java.util.List.of("renderSectionLayer", "renderAfterSections", "renderBlockEntities"))
            assertEquals(1, calls(method(constructDispatcher, pass), "skyweave$coverage"));
        var coverageSection = transformed(service, transformer, "com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection");
        assertEquals(1, coverageSection.methods.stream().mapToLong(m -> calls(m, "skyweave$loans")).sum());
        assertEquals(1, coverageSection.methods.stream().mapToLong(m -> calls(m, "skyweave$upload")).sum());
        var nativeBufferPool = transformed(service, transformer, "com.seibel.distanthorizons.core.util.objects.pooling.PhantomArrayList.PhantomArrayListPool");
        assertEquals(1, calls(method(nativeBufferPool, "checkoutByteBuffers"), "skyweave$borrow"));
        assertEquals(1, nativeBufferPool.methods.stream().mapToLong(m -> calls(m, "skyweave$return")).sum());
        assertEquals(1, coverageSection.methods.stream().mapToLong(m -> calls(m, "skyweave$bindBuilder")).sum());
        assertEquals(1, calls(method(coverageSection, "getAndBuildRenderData"), "skyweave$retain"));
        assertEquals(1, calls(method(coverageSection, "uploadToGpuAsync"), "skyweave$bindUpload"));
        for (String target : java.util.List.of("com.seibel.distanthorizons.core.dataObjects.render.ColumnRenderSource",
                "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodQuadBuilder",
                "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodBufferContainer")) {
            var carrier = transformed(service, transformer, target);
            if (target.endsWith("LodBufferContainer")) {
                assertEquals(1, calls(method(carrier, "tryMakeAndUploadBuffersAsync"), "skyweave$returnOwner"));
                assertEquals(1, calls(method(carrier, "tryMakeAndUploadBuffersAsync"), "skyweave$submitted"));
            }
            assertTrue(carrier.interfaces.contains("design/inherent/skyweavecompat/rendering/CoverageCarrier"));
            if (target.endsWith("LodQuadBuilder")) assertEquals(1, calls(method(carrier, "close"), "skyweave$releaseSourceOwner"));
        }
        var generic = transformed(service, transformer, "com.seibel.distanthorizons.common.render.openGl.generic.GlGenericObjectRenderer");
        assertEquals(1, calls(method(generic, "preRender"), "skyweave$unsupportedSetup"));
        assertEquals(1, calls(method(generic, "postRender"), "skyweave$unsupportedCleanup"));
        var projection = transformed(service, transformer, "com.seibel.distanthorizons.core.util.RenderUtil");
        assertEquals(1, calls(method(projection, "setDhProjectionMatrix"), "skyweave$projection"));
        var nativeFar = transformed(service, transformer, "net.ranold.ssrd.client.ShaderFar");
        assertEquals(1, calls(method(nativeFar, "lift"), "skyweave$nativeFarOwner"));
        for (String target : java.util.List.of("MoldRenderer", "GlowHalo")) {
            var outline = transformed(service, transformer, "net.hmioutline.render." + target);
            assertEquals(1, calls(method(outline, "beginHand"), "skyweave$nativeHandOwner"));
            assertEquals(1, calls(method(outline, "endHand"), "skyweave$nativeHandOwner"));
        }
        transformed(service, transformer, "net.hmioutline.render.OutlineLayers");
        var definitionOwner = transformed(service, transformer, "com.seibel.distanthorizons.core.render.RenderBufferHandler");
        assertTrue(definitionOwner.interfaces.contains("design/inherent/skyweavecompat/mixin/dh/CoverageRenderDefinitionAccess"));
        var conversion = transformed(service, transformer, "com.seibel.distanthorizons.core.dataObjects.transformers.FullDataToRenderDataTransformer");
        assertTrue(calls(method(conversion, "transformFullDataToRenderSource"), "skyweave$observe") > 0);
        CoverageObservationProbe.verify(conversion);
        var worldRenderer = transformed(service, transformer, "net.minecraft.client.renderer.LevelRenderer");
        assertEquals(1, calls(method(worldRenderer, "renderLevel"), "skyweave$frame"));
        for (String event : java.util.List.of("allChanged", "setLevel", "close"))
            assertEquals(1, calls(method(worldRenderer, event), "skyweave$invalidate"));
        for (String path : java.util.List.of("VanillaCoreTransformer", "VanillaTransformer")) {
            var ast = transformed(service, transformer, "net.irisshaders.iris.pipeline.transform.transformer." + path);
            assertEquals(1, calls(method(ast, "transform"), "skyweave$depth"));
        }
        var constructBuffer = transformed(service, transformer, "com.mojang.blaze3d.vertex.VertexBuffer");
        assertEquals(1, calls(method(constructBuffer, "_drawWithShader"), "skyweave$singleDraw"));
        var constructProgram = transformed(service, transformer, "net.irisshaders.iris.pipeline.programs.ExtendedShader");
        assertEquals(1, calls(method(constructProgram, "<init>"), "skyweave$opaqueSampler"));
        var textMap = transformed(service, transformer, "net.irisshaders.iris.pipeline.programs.ShaderMap");
        assertEquals(1, calls(method(textMap, "getShader"), "skyweave$textShader"));
        var textPipeline = transformed(service, transformer, "net.irisshaders.iris.pipeline.IrisRenderingPipeline");
        assertEquals(1, calls(method(textPipeline, "destroy"), "skyweave$releaseTextReferences"));
        assertTrue(textPipeline.interfaces.contains("design/inherent/skyweavecompat/client/WorldTextLighting$Pipeline"));
        assertEquals(1, calls(method(textPipeline, "beginLevelRendering"), "skyweave$beginEffects"));
        assertEquals(1, calls(method(textPipeline, "finalizeLevelRendering"), "skyweave$finishEffects"));
        var irisHands = transformed(service, transformer, "net.irisshaders.iris.pathways.HandRenderer");
        for (String pass : java.util.List.of("renderSolid", "renderTranslucent")) {
            assertEquals(1, calls(method(irisHands, pass), "skyweave$handPass"));
        }
        assertEquals(2, irisHands.methods.stream().mapToLong(m -> calls(m, "skyweave$eligibleHand")).sum());
        var coreShader = transformed(service, transformer, "net.minecraft.client.renderer.ShaderInstance");
        assertEquals(1, calls(method(coreShader, "iris$shouldSkipThis"), "skyweave$admitEffect"));
        assertEquals(1, calls(method(coreShader, "isKnownShader"), "skyweave$keepEffectTarget"));
        assertEquals(1, calls(method(coreShader, "apply"), "skyweave$effectApply"));
        for (String type : java.util.List.of("BlockDisplayRenderer", "ItemDisplayRenderer")) {
            var control = transformed(service, transformer, "net.minecraft.client.renderer.entity.DisplayRenderer$" + type);
            assertTrue(control.methods.stream().noneMatch(m -> m.name.contains("skipTextDisplayShadow")));
        }
        var emission = transformed(service, transformer, "net.minecraft.world.level.lighting.BlockLightEngine");
        assertEquals(1, calls(method(emission, "getEmission"), "skyweave$clientEmission"));
        var dynamic = transformed(service, transformer, "net.minecraft.world.level.lighting.LightEngine");
        assertEquals(1, calls(method(dynamic, "getLightValue"), "skyweave$clientLight"));
        assertFalse(method(emission, "skyweave$clientEmission").tryCatchBlocks.isEmpty());
        assertFalse(method(dynamic, "skyweave$clientLight").tryCatchBlocks.isEmpty());
        var virtual = transformed(service, transformer, "fr0nick.sabledynlights.virtual.VirtualLightManager");
        assertEquals(1, calls(method(virtual, "getVirtualEmission"), "skyweave$excludeClientLight"));
        var lamb = transformed(service, transformer, "fr0nick.sabledynlights.lamb.LambDynLightsDelegate");
        assertEquals(1, calls(method(lamb, "getDynamicLightLevel"), "skyweave$excludeClientLight"));
        var view = transformed(service, transformer, "fr0nick.sabledynlights.util.WorldPosResolver");
        assertEquals(1, calls(method(view, "getCombinedWorldLight"), "skyweave$serverLight"));
        var sources = transformed(service, transformer, "fr0nick.sabledynlights.lamb.create.ContraptionEntityEventHandler");
        assertEquals(1, Arrays.stream(sources.methods.stream().filter(m -> m.name.startsWith("skyweave$trackedContraptions_"))
                .findFirst().orElseThrow().instructions.toArray())
                .filter(i -> i instanceof FieldInsnNode f && f.name.equals("contraptionEntities")).count());
        var sableState = transformed(service, transformer, "fr0nick.sabledynlights.lamb.sable.SableSubLevelEventHandler");
        assertEquals(2, sableState.methods.stream().filter(m -> m.name.startsWith("skyweave$last")).count());
        var lifecycle = transformed(service, transformer, "fr0nick.sabledynlights.LambModEventHandler");
        assertEquals(1, calls(method(lifecycle, "onLevelUnload"), "skyweave$unload"));
        assertEquals(1, calls(method(lifecycle, "onLoggingOut"), "skyweave$disconnect"));
        assertEquals(1, calls(method(lifecycle, "skyweave$clearSources"), "onContraptionEntityLeave"));
        assertEquals(1, calls(method(lifecycle, "skyweave$clearSources"), "clear"));
        var sodium = transformed(service, transformer,
                "net.caffeinemc.mods.sodium.client.model.light.data.LightDataAccess");
        assertEquals(1, calls(method(sodium, "compute"), "skyweave$dynamicLight"));
        assertEquals(0, calls(method(sodium, "getLightmap"), "skyweave$dynamicLight"),
                "the static decoder has no world position");
        assertEquals(1, calls(method(sodium, "skyweave$dynamicLight"), "getCombinedWorldLight"));
        assertEquals(2, Arrays.stream(method(sodium, "skyweave$dynamicLight").instructions.toArray())
                .filter(i -> i instanceof MethodInsnNode m && m.name.equals("packBL")).count());
        SodiumPackingProbe.verify(sodium);
        var model = transformed(service, transformer, "net.minecraft.client.renderer.block.ModelBlockRenderer");
        assertEquals(2, model.methods.stream().filter(m -> calls(m, "skyweave$material") > 0).count(),
                "both AO and flat NeoForge methods must be wrapped");
        var chunks = transformed(service, transformer, "dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData");
        assertEquals(1, calls(method(chunks, "rebuild"), "skyweave$invalidateMaterials"));
        var invalidation = method(chunks, "skyweave$invalidateMaterials");
        assertEquals(1, calls(invalidation, "isReloadRequired"));
        assertEquals(1, calls(invalidation, "skyweave$resetMaterial"));
        var section = transformed(service, transformer, "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection");
        assertEquals(1, calls(method(section, "skyweave$resetMaterial"), "reset"));
        assertEquals(1, calls(method(section, "reset"), "cancelTasks"));
        assertEquals(0, calls(method(section, "skyweave$resetMaterial"), "releaseBuffers"));
        var colorwheel = transformed(service, transformer, "dev.djefrey.colorwheel.compile.ClrwlProgram");
        assertEquals(1, calls(method(colorwheel, "postLink"), "skyweave$availableSamplers"));
        assertEquals(9, calls(method(colorwheel, "postLink"), "skyweave$unusedOitSampler"));
        var materials = transformed(service, transformer, "design.inherent.skyweavecompat.client.BlockMaterialScope");
        assertEquals(1, calls(method(materials, "render"), "skyweave$colorwheelMaterial"));
        assertEquals(1, calls(method(materials, "skyweave$colorwheelMaterial"), "renderWith"));
        var single = transformed(service, transformer, "dev.ryanhcode.sable.neoforge.platform.SableSubLevelRenderPlatformImpl");
        assertEquals(1, calls(method(single, "getRenderLayers"), "skyweave$matchingModelData"));
        var dispatcher = transformed(service, transformer, "dev.ryanhcode.sable.sublevel.render.dispatcher.VanillaSubLevelRenderDispatcher");
        assertEquals(1, calls(method(dispatcher, "renderSectionLayer"), "skyweave$flushCurrentPass"));
        assertEquals(1, calls(method(dispatcher, "skyweave$flushCurrentPass"), "isShaderPackInUse"));
        assertEquals(1, calls(method(dispatcher, "skyweave$flushCurrentPass"), "renderAfterSections"));
        assertEquals(1, calls(method(dispatcher, "renderAfterSections"), "skyweave$singleCameraView"));
        assertEquals(1, calls(method(dispatcher, "skyweave$singleCameraView"), "isShaderPackInUse"));
        var originalSingle = new ClassNode();
        try (var in = service.getResourceAsStream("dev/ryanhcode/sable/sublevel/render/vanilla/VanillaSingleSubLevelRenderData.class")) {
            new ClassReader(in.readAllBytes()).accept(originalSingle, 0);
        }
        var singleGeometry = method(originalSingle, "renderSingleBlock");
        // The incoming view is consumed only as the right-hand operand of a matrix multiply.
        // Reusing our private identity must not hand it to a native mutator or a retained field.
        var incomingViewReads = Arrays.stream(singleGeometry.instructions.toArray())
                .filter(i -> i instanceof VarInsnNode v && v.getOpcode() == Opcodes.ALOAD && v.var == 3).toList();
        assertEquals(1, incomingViewReads.size());
        assertTrue(incomingViewReads.getFirst().getNext() instanceof MethodInsnNode call
                && call.owner.equals("org/joml/Matrix4f") && call.name.equals("mul")
                && call.desc.equals("(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;"));
        var overlay = transformed(service, transformer, "punchymoves.client.animation.ItemAnimationBindings");
        assertEquals(1, calls(method(overlay, "parseOverlays"), "skyweave$boneName"));
        assertEquals(0, calls(method(overlay, "parseOverlays"), "normalize"));
        assertTrue(overlay.methods.stream().filter(m -> !m.name.equals("parseOverlays"))
                .anyMatch(m -> calls(m, "normalize") > 0), "action/group normalization retains its native owner");
        var attack = transformed(service, transformer, "net.bettercombat.client.animation.AttackAnimationSubStack");
        assertEquals(1, calls(method(attack, "<init>"), "skyweave$attackPitch"));
        var modifier = transformed(service, transformer, "dev.kosmx.playerAnim.api.layered.modifier.AdjustmentModifier");
        assertEquals(2, modifier.methods.stream().filter(m -> m.name.equals("skyweave$source")).count());
        var applier = transformed(service, transformer, "dev.kosmx.playerAnim.impl.animation.AnimationApplier");
        assertEquals(1, calls(method(applier, "updatePart"), "skyweave$attackArm"));
        assertEquals(2, calls(method(applier, "updatePart"), "get3DTransform"),
                "native position and scale queries remain unchanged");
        Files.createDirectories(Path.of("build/verification"));
        Files.write(Path.of("build/verification/Wrapper-patched.class"), transformed);
    }
    private static ClassNode transformed(TestMixinService service,
            org.spongepowered.asm.mixin.transformer.IMixinTransformer transformer, String name) throws Exception {
        try (var input = service.getResourceAsStream(name.replace('.', '/') + ".class")) {
            assertNotNull(input, "Released target missing: " + name);
            byte[] transformed = transformer.transformClassBytes(name, name, input.readAllBytes());
            var node = new ClassNode();
            new ClassReader(transformed).accept(node, 0);
            Files.createDirectories(Path.of("build/verification"));
            Files.write(Path.of("build/verification/" + name.substring(name.lastIndexOf('.') + 1) + "-patched.class"), transformed);
            return node;
        }
    }
    private static MethodNode method(ClassNode node, String name) {
        return node.methods.stream().filter(m -> m.name.equals(name) || m.name.endsWith("$" + name))
            .findFirst().orElseThrow(() -> new AssertionError("Missing " + name + ": " + node.methods.stream().map(m -> m.name).toList()));
    }
    private static long calls(MethodNode method, String suffix) {
        return Arrays.stream(method.instructions.toArray()).filter(i -> i instanceof MethodInsnNode m && m.name.endsWith(suffix)).count();
    }
}
