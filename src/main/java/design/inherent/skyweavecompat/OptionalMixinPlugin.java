package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.shader.ShaderEngine;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import java.util.List;
import java.util.Set;

/** Select optional mixins before Mixin resolves their target classes. */
public final class OptionalMixinPlugin implements IMixinConfigPlugin {
    @Override public List<String> getMixins() {
        var selection = OptionalIntegrations.selection();
        boolean client = net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
        DependencyDiagnostics.prepare(selection, client);
        var selected = new java.util.ArrayList<>(selection.mixins(client));
        if (OptionalIntegrations.enabled(Feature.SHADER_PATCHES)) {
            var mod = net.neoforged.fml.loading.LoadingModList.get().getMods().stream()
                .filter(m -> m.getModId().equals("euphoria_patcher")).findFirst();
            if (mod.isPresent() && ShaderEngine.euphoriaVersion(mod.get().getVersion().toString())) {
                try {
                    boolean eligible = design.inherent.skyweavecompat.shader.ShaderWorkspace.recipes(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get()).stream()
                        .anyMatch(r -> r.enabled() && r.json().getAsJsonArray("steps").asList().stream()
                            .anyMatch(step -> ShaderEngine.euphoriaStep(step.getAsJsonObject().get("type").getAsString())));
                    if (eligible) selected.addAll(List.of("client.EuphoriaAssemblyMixin", "client.EuphoriaOwnedOutputMixin", "client.EuphoriaDetectorMixin"));
                } catch (java.io.IOException | RuntimeException failure) {
                    com.mojang.logging.LogUtils.getLogger().error("Cannot qualify Euphoria shader recipe. {}", DependencyDiagnostics.forMixin("design.inherent.skyweavecompat.mixin.client.EuphoriaAssemblyMixin"), failure);
                }
            } else if (mod.isPresent()) {
                com.mojang.logging.LogUtils.getLogger().warn("Euphoria assembly hooks unavailable. {}. Install an accepted version before assembling Euphoria recipes.",
                        DependencyVersions.exact(ShaderEngine.EUPHORIA_VERSION, "1.11.7-r5.10.1-neoforge", "1.11.6-r5.10.1-neoforge").describe("euphoria_patcher", mod.get().getVersion().toString()));
            }
        }
        return List.copyOf(selected);
    }

    @Override public void onLoad(String mixinPackage) {
        org.spongepowered.asm.mixin.Mixins.registerErrorHandlerClass(OptionalMixinErrorHandler.class.getName());
        design.inherent.skyweavecompat.sable.TrackCollisionAdjuster.register(OptionalIntegrations.selection().installed());
        if (OptionalIntegrations.enabled(Feature.ACCESSORIES_CURIO_BREAK))
            design.inherent.skyweavecompat.accessories.CurioBreakAdjuster.register();
        if (OptionalIntegrations.enabled(Feature.ACCESSORIES_CURIOS_BINDINGS))
            design.inherent.skyweavecompat.accessories.CuriosBindingAdjuster.register();
        if (OptionalIntegrations.enabled(Feature.VEIL_SODIUM_NORMALS))
            design.inherent.skyweavecompat.rendering.VeilFluidNormalsAdjuster.register();
        if (OptionalIntegrations.enabled(Feature.SUBTLE_CAULDRON_PARTICLES))
            org.spongepowered.asm.mixin.injection.selectors.TargetSelector.register(
                    design.inherent.skyweavecompat.client.fwa.SubtleCauldronSelector.class, "skyweave");
        org.spongepowered.asm.mixin.injection.selectors.TargetSelector.register(
                design.inherent.skyweavecompat.water.WaterCallbackSelector.class, "skyweave");
    }
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) { return true; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.equals("design.inherent.skyweavecompat.mixin.dh.ParentMaterialChangeMixin"))
            design.inherent.skyweavecompat.dh.ParentMaterialContract.verify(targetClass);
        if (mixinClassName.equals("design.inherent.skyweavecompat.mixin.startup.RegistrateListenerMixin"))
            design.inherent.skyweavecompat.startup.ListenerRegistration.serialize(targetClass);
        if (mixinClassName.equals("design.inherent.skyweavecompat.mixin.linear.LinearBootstrapMixin"))
            design.inherent.skyweavecompat.linear.LinearBootstrapPatch.apply(targetClass);
    }
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.equals("design.inherent.skyweavecompat.mixin.client.BetterCombatUseGateMixin"))
            design.inherent.skyweavecompat.interaction.BetterCombatUseGatePatch.apply(targetClass);
        if (mixinClassName.equals("design.inherent.skyweavecompat.mixin.client.SkyboundGlobalUseMixin"))
            design.inherent.skyweavecompat.interaction.SkyboundGlobalPollPatch.apply(targetClass);
    }
}
