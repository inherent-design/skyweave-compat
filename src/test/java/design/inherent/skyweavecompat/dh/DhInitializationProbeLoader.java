package design.inherent.skyweavecompat.dh;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import design.inherent.skyweavecompat.rendering.TestMixinService;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;

/** Keep native DH interfaces, registries, and constructor consumers in one loader identity. */
final class DhInitializationProbeLoader extends ClassLoader {
    private final TestMixinService service;
    private final org.spongepowered.asm.mixin.transformer.IMixinTransformer transformer;
    DhInitializationProbeLoader() {
        super(DhInitializationProbeLoader.class.getClassLoader());
        MixinBootstrap.init(); service = (TestMixinService) MixinService.getService();
        transformer = service.transformer();
        MixinEnvironment.getCurrentEnvironment().setActiveTransformer(transformer);
        MixinExtrasBootstrap.init();
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        Mixins.addConfiguration("dh-initialization-test.mixins.json");
    }
    @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!name.startsWith("com.seibel.distanthorizons.")
                && !name.equals("design.inherent.skyweavecompat.dh.DhClientConstructionProbe$HeadlessDebugRegistry"))
            return super.loadClass(name, resolve);
        synchronized (getClassLoadingLock(name)) {
            var loaded = findLoadedClass(name);
            if (loaded == null) try (var input = service.getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (input == null) throw new ClassNotFoundException(name);
                byte[] bytes = transformer.transformClassBytes(name, name, input.readAllBytes());
                loaded = defineClass(name, bytes, 0, bytes.length);
            } catch (java.io.IOException failure) { throw new ClassNotFoundException(name, failure); }
            if (resolve) resolveClass(loaded);
            return loaded;
        }
    }
}
