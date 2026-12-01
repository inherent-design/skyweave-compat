package design.inherent.skyweavecompat.client.cape;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.rendering.TestMixinService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;
import static org.junit.jupiter.api.Assertions.*;

/** Real native classes and production mixins; controlled frame and render linkage, no GPU/world. */
public final class CapeNativeProbe {
    public static void main(String[] args) throws Exception {
        boolean repaired = List.of(args).contains("repaired");
        var resource = CapeNativeProbe.class.getResource("/strm/touchnmotion/cape/CapeAndElytra.class");
        var jar = (java.net.JarURLConnection) resource.openConnection();
        var path = java.nio.file.Path.of(jar.getJarFileURL().toURI());
        assertEquals("c17d3b7827e4c1f581d890c42dcef73901a17994006ce946908abe27ba3313b9",
                java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(path))));
        MixinBootstrap.init();
        var service = (TestMixinService) MixinService.getService(); var transformer = service.transformer();
        MixinEnvironment.getCurrentEnvironment().setActiveTransformer(transformer);
        MixinExtrasBootstrap.init(); MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        Mixins.addConfiguration("cape-clock-test.mixins.json");
        Mixins.addConfiguration("cape-pal-test.mixins.json");
        org.spongepowered.asm.mixin.injection.selectors.TargetSelector.register(PlayerAnimatorCapeSelector.class, "skyweave");
        if (repaired) Mixins.addConfiguration("cape-ownership-test.mixins.json");
        var loader = new ClassLoader(CapeNativeProbe.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                boolean owned = name.startsWith("strm.touchnmotion.cape.CapeAndElytra")
                        || name.equals("punchymoves.client.render.LegacyTorsoAttachments")
                        || name.startsWith("design.inherent.skyweavecompat.client.cape.CapeTorsoOwnership")
                        || name.equals("design.inherent.skyweavecompat.client.cape.TouchCapeSnapshot")
                        || name.startsWith("design.inherent.skyweavecompat.mixin.client.cape.");
                if (!owned) return super.loadClass(name, resolve);
                synchronized (getClassLoadingLock(name)) {
                    var loaded = findLoadedClass(name);
                    if (loaded == null) try (var in = service.getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (in == null) throw new ClassNotFoundException(name);
                        byte[] bytes = transformer.transformClassBytes(name, name, in.readAllBytes());
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    } catch (java.io.IOException failure) { throw new ClassNotFoundException(name, failure); }
                    if (resolve) resolveClass(loaded);
                    return loaded;
                }
            }
        };
        if (repaired) {
            String cape = "net.minecraft.client.renderer.entity.layers.CapeLayer";
            try (var in = service.getResourceAsStream(cape.replace('.', '/') + ".class")) {
                byte[] transformed = transformer.transformClassBytes(cape, cape, in.readAllBytes());
                assertNotNull(transformed);
                var node = new org.objectweb.asm.tree.ClassNode();
                new org.objectweb.asm.ClassReader(transformed).accept(node, 0);
                long guards = 0, bends = 0;
                for (var method : node.methods) for (var instruction : method.instructions) {
                    if (instruction instanceof org.objectweb.asm.tree.MethodInsnNode call) {
                        if (call.owner.equals("design/inherent/skyweavecompat/client/cape/CapeTorsoOwnership") && call.name.equals("carries")) guards++;
                        if (call.owner.equals("dev/kosmx/playerAnim/impl/animation/IBendHelper") && call.name.equals("rotateMatrixStack")) bends++;
                    }
                }
                assertEquals(2, guards, "Only the two PAL body operations receive ownership guards");
                assertEquals(1, bends, "The original PAL cape bend remains intact");
            }
        }
        var touch = Class.forName("strm.touchnmotion.cape.CapeAndElytra", true, loader);
        var keep = touch.getDeclaredMethod("keep", UUID.class, Matrix4f.class, ModelPart.class); keep.setAccessible(true);
        var begin = touch.getMethod("beginLayer", PoseStack.class, UUID.class);
        var end = touch.getMethod("endLayer", PoseStack.class, boolean.class);
        var cacheField = touch.getDeclaredField("CARRIED"); cacheField.setAccessible(true);
        var cache = (Map<?, ?>) cacheField.get(null);
        var moves = Class.forName("punchymoves.client.render.LegacyTorsoAttachments", true, loader);
        var cape = moves.getMethod("cape", PoseStack.class, ModelPart.class, ModelPart.class, boolean.class, boolean.class, Runnable.class);
        var owner = Class.forName("design.inherent.skyweavecompat.client.cape.CapeTorsoOwnership", true, loader);
        var render = owner.getMethod("render", UUID.class, ModelPart.class, PoseStack.class, Runnable.class);
        var actor = UUID.fromString("c69b8e2c-c0d3-4d44-a260-273911401a12");
        var body = new ModelPart(List.of(), Map.of()); var cloak = new ModelPart(List.of(), Map.of());
        body.xRot = .65f; body.yRot = -.23f; body.x = 1.5f;
        var before = new Matrix4f(); CapeFrameClock.frame = 71;
        keep.invoke(null, actor, new Matrix4f(before), body);
        assertEquals(1, cache.size());
        if (repaired) assertTrue(Class.forName("design.inherent.skyweavecompat.client.cape.TouchCapeSnapshot", false, loader).isInstance(cache.get(actor)));
        var stack = new PoseStack(); var once = new PoseStack(); body.translateAndRotate(once);
        var observed = new Matrix4f[1]; var pushed = new boolean[1];
        Runnable draw = () -> {
            try {
                render.invoke(null, actor, body, stack, (Runnable) () -> {
                    try {
                        pushed[0] = (boolean) begin.invoke(null, stack, actor);
                        observed[0] = new Matrix4f(stack.last().pose());
                        end.invoke(null, stack, pushed[0]);
                    } catch (ReflectiveOperationException failure) { throw new RuntimeException(failure); }
                });
            } catch (ReflectiveOperationException failure) { throw new RuntimeException(failure); }
        };
        cape.invoke(null, stack, body, cloak, false, false, draw);
        assertEquals(!repaired, pushed[0]);
        if (repaired) assertEquals(once.last().pose(), observed[0]); else assertFalse(once.last().pose().equals(observed[0], 1e-3f));
        assertEquals(new Matrix4f(), stack.last().pose());
        // A restored parent is not the recorded after-pose: retain the original Touch carry.
        body.xRot = .1f; cape.invoke(null, stack, body, cloak, false, false, draw);
        assertTrue(pushed[0]); assertEquals(new Matrix4f(), stack.last().pose());
        // Let the original cache expire, rather than retaining a second adaptation-owned pose map.
        CapeFrameClock.frame = 72; cape.invoke(null, stack, body, cloak, false, false, draw);
        assertFalse(pushed[0]); assertTrue(cache.isEmpty());
        System.out.println("PASS native cape " + (repaired ? "repaired" : "original") + ": original body/cache, single/double carry, restored fallback, native frame expiry; controlled clock/no GPU");
    }
}
