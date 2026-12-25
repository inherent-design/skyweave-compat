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
    private final String probeClass;
    DhInitializationProbeLoader() {
        this("dh-initialization-test.mixins.json",null);
    }
    DhInitializationProbeLoader(String configuration,String probeClass) {
        super(DhInitializationProbeLoader.class.getClassLoader());
        this.probeClass=probeClass;
        MixinBootstrap.init(); service = (TestMixinService) MixinService.getService();
        transformer = service.transformer();
        MixinEnvironment.getCurrentEnvironment().setActiveTransformer(transformer);
        MixinExtrasBootstrap.init();
        MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.CLIENT);
        Mixins.addConfiguration(configuration);
    }
    @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!name.startsWith("com.seibel.distanthorizons.")
                && !name.equals(probeClass)
                && !name.equals("design.inherent.skyweavecompat.dh.DhClientConstructionProbe$HeadlessDebugRegistry"))
            return super.loadClass(name, resolve);
        synchronized (getClassLoadingLock(name)) {
            var loaded = findLoadedClass(name);
            if (loaded == null) try (var input = service.getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (input == null) throw new ClassNotFoundException(name);
                byte[] bytes=input.readAllBytes();
                if("design.inherent.skyweavecompat.dh.DhParentMaterialProbe".equals(probeClass)
                        && name.equals("com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2")) {
                    var node=new org.objectweb.asm.tree.ClassNode();new org.objectweb.asm.ClassReader(bytes).accept(node,0);
                    ParentMaterialContract.verify(node);
                }
                bytes = transformer.transformClassBytes(name, name, bytes);
                loaded = defineClass(name, bytes, 0, bytes.length);
            } catch (java.io.IOException failure) { throw new ClassNotFoundException(name, failure); }
            if (resolve) resolveClass(loaded);
            return loaded;
        }
    }
}
