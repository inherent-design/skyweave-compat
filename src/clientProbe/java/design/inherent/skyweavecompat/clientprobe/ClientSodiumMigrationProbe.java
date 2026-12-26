/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Native transformation witness only; no assertion of a fluid mesh or shader draw. */
final class ClientSodiumMigrationProbe {
    static JsonObject observe() throws Exception {
        var root = FMLPaths.GAMEDIR.get();
        var marker = JsonParser.parseString(Files.readString(root.resolve("sodium-qualification.json"))).getAsJsonObject();
        check(marker.get("owner").getAsString().equals("portfolio8-sodium-boundary"), "Owned Sodium fixture required");
        String mode = System.getProperty("skyweave_compat.probe.sodiumMigration", "");
        check(mode.equals("original") || mode.equals("repaired") || mode.equals("native"), "Explicit original/repaired observation required");
        check(hash("skyweave_compat").equals(marker.get("runtimeSha256").getAsString()), "Loaded runtime differs");
        check(hash("veil").equals(marker.get("veilSha256").getAsString()), "Loaded Veil differs");
        var out = new JsonObject(); out.addProperty("mode", mode);
        var versions = new JsonObject(); out.add("versions", versions);
        for (String id : java.util.List.of("sodium", "sodium_extra", "veil", "accessories_compat_layer"))
            versions.addProperty(id, ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString());
        boolean active = design.inherent.skyweavecompat.OptionalIntegrations.selection().active().stream()
                .anyMatch(feature -> feature.key.equals("veil.sodium_fluid_normals"));
        out.addProperty("adapterActive", active);
        boolean nativeOwner = mode.equals("native");
        check(!nativeOwner || versions.get("veil").getAsString().matches("4[.]6[.][01]") && versions.get("sodium").getAsString().equals("0.8.15+mc1.21.1"), "Exact native replacement tuple required");
        check(active == mode.equals("repaired"), "Selected API adapter differs from control");
        if (marker.has("irisSha256")) {
            check(hash("iris").equals(marker.get("irisSha256").getAsString()), "Loaded Iris differs");
            versions.addProperty("iris", ModList.get().getModContainerById("iris").orElseThrow().getModInfo().getVersion().toString());
            var targets = new JsonObject(); out.add("existingRendererTargets", targets);
            for (var feature : java.util.List.of(design.inherent.skyweavecompat.Feature.FRAMEBUFFER,
                    design.inherent.skyweavecompat.Feature.MATERIAL_IDS, design.inherent.skyweavecompat.Feature.SINGLE_BLOCK_PASSES))
                check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(feature), "Required renderer control differs: " + feature.key);
            for (String target : java.util.List.of("foundry.veil.impl.client.render.shader.program.ShaderProgramImpl$Wrapper",
                    "net.minecraft.client.renderer.block.ModelBlockRenderer",
                    "dev.ryanhcode.sable.sublevel.render.dispatcher.VanillaSubLevelRenderDispatcher")) {
                Class.forName(target);
                var exported = root.resolve(".mixin.out/class/" + target.replace('.', '/') + ".class");
                check(Files.isRegularFile(exported), "Native renderer target was not transformed: " + target);
                targets.addProperty(target, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(exported))));
            }
        }
        String name = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer";
        Throwable failed = null;
        Class<?> renderer = null;
        try { renderer = Class.forName(name); }
        catch (Throwable failure) {
            if (failure instanceof VirtualMachineError || failure instanceof ThreadDeath) throw failure;
            failed = failure;
        }
        out.addProperty("nativeClassLoaded", failed == null);
        if (failed != null) {
            var causes = new JsonArray(); out.add("nativeFailureCauses", causes);
            StringBuilder text = new StringBuilder();
            for (var cause = failed; cause != null; cause = cause.getCause()) {
                causes.add(cause.toString()); text.append(cause).append('\n');
            }
            String diagnostic = text.toString();
            boolean originalBoundary = diagnostic.contains("DefaultFluidRenderer")
                    && (diagnostic.contains("getTexV") || diagnostic.contains("bufferNormal"));
            out.addProperty("expectedOriginalBoundary", originalBoundary);
            out.addProperty("passed", mode.equals("original") && originalBoundary);
        } else {
            var exported = root.resolve(".mixin.out/class/" + name.replace('.', '/') + ".class");
            var node = new ClassNode(); new ClassReader(Files.readAllBytes(exported)).accept(node, 0);
            int handlers = 0, oldNormal = 0, newNormal = 0, newTexture = 0;
            for (var method : node.methods) {
                boolean handler = method.name.endsWith("$bufferNormal");
                if (handler) handlers++;
                for (var instruction : method.instructions) {
                    if (!(instruction instanceof MethodInsnNode call)
                            || !call.owner.equals("net/caffeinemc/mods/sodium/client/model/quad/ModelQuadView")) continue;
                    if (handler && call.name.equals("getFaceNormal")) oldNormal++;
                    if (handler && call.name.equals("sodium$getFaceNormal") && call.desc.equals("()I")) newNormal++;
                    if (method.name.equals("writeQuad") && call.name.equals("sodium$getTexV") && call.desc.equals("(I)F")) newTexture++;
                }
            }
            out.addProperty("nativeMergedHandlers", handlers); out.addProperty("oldNormalCalls", oldNormal);
            out.addProperty("newNormalCalls", newNormal); out.addProperty("nativeTextureCalls", newTexture);
            out.addProperty("passed", (mode.equals("repaired") || nativeOwner) && handlers == 1 && oldNormal == 0 && newNormal == 1 && newTexture == 1);
            out.addProperty("exportSha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(exported))));
            if (mode.equals("repaired") || nativeOwner) {
                out.add("nativeHandlerWrites", executeHandler(renderer));
                out.addProperty("scope", "Actual transformed renderer handler writes eight exact normals to native Veil-extended Sodium vertices; no fluid-mesh execution, shader draw or whole-cohort acceptance");
            }
        }
        if (!out.has("scope")) out.addProperty("scope", "Native loader-selected provider and actual renderer class transformation; no fluid-mesh execution, shader draw or whole-cohort acceptance");
        return out;
    }

    private static JsonArray executeHandler(Class<?> renderer) throws Exception {
        var constructor = renderer.getDeclaredConstructors();
        check(constructor.length == 1 && constructor[0].getParameterCount() == 1, "Native renderer constructor changed");
        Object instance = constructor[0].newInstance(new Object[]{null});
        var verticesField = renderer.getDeclaredField("vertices"); verticesField.setAccessible(true);
        var vertices = (Object[]) verticesField.get(instance);
        check(vertices.length == 4, "Native fluid quad changed");
        var handler = java.util.Arrays.stream(renderer.getDeclaredMethods())
                .filter(method -> method.getName().endsWith("$bufferNormal")).findFirst().orElseThrow();
        handler.setAccessible(true);
        var quadType = Class.forName("net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView");
        var output = new JsonArray();
        for (int normal : new int[]{0x123456, 0xfe0123}) {
            Object quad = java.lang.reflect.Proxy.newProxyInstance(quadType.getClassLoader(), new Class<?>[]{quadType},
                    (proxy, method, arguments) -> {
                        check(method.getName().equals("sodium$getFaceNormal"), "Unexpected native quad query " + method);
                        return normal;
                    });
            for (int index = 0; index < 4; index++) {
                for (Object vertex : vertices) vertex.getClass().getMethod("veil$setNormal", int.class).invoke(vertex, 0);
                handler.invoke(instance, null, null, null, net.minecraft.core.BlockPos.ZERO, quad, null, false,
                        new org.spongepowered.asm.mixin.injection.callback.CallbackInfo("fluid", false), index);
                var row = new JsonObject(); row.addProperty("index", index); row.addProperty("normal", normal);
                var actual = new JsonArray();
                for (int slot = 0; slot < 4; slot++) {
                    int value = (int) vertices[slot].getClass().getMethod("veil$getPackedNormal").invoke(vertices[slot]);
                    actual.add(value); check(value == (slot == index ? normal : 0), "Native fluid normal or vertex selection differs");
                }
                row.add("vertices", actual); output.add(row);
            }
        }
        return output;
    }

    private static String hash(String id) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
                Files.readAllBytes(ModList.get().getModFileById(id).getFile().getFilePath())));
    }
    private static void check(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
    private ClientSodiumMigrationProbe() { }
}
