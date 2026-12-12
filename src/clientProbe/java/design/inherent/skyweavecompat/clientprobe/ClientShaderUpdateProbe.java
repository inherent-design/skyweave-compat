/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.fml.ModList;

/** Finite original Iris pipeline/reload observations; no performance or all-GPU claim. */
final class ClientShaderUpdateProbe {
    private static final String OUTPUT = "Complementary Unbound r5.10.1 + Euphoria 1.11.7 + Skyweave 0.4.4.zip";
    private final JsonObject result = new JsonObject();
    private final JsonArray phases = new JsonArray();
    private int ticks, phase;

    JsonObject tick() throws Exception {
        var mc = Minecraft.getInstance();
        if (phase == 0) {
            result.add("phases", phases);var mods = new JsonObject();
            ModList.get().getMods().forEach(m -> mods.addProperty(m.getModId(), m.getVersion().toString()));result.add("actualMods", mods);
            mc.getSingleplayerServer().submit(() -> {
                var level = mc.getSingleplayerServer().overworld();
                var player = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                var pos = new net.minecraft.core.BlockPos(0, -60, 0);
                var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "creative_motor"));
                require(block != net.minecraft.world.level.block.Blocks.AIR, "Native Create fixture block missing");
                level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.UP));
                try {
                    var motor = level.getBlockEntity(pos);var speed = motor.getClass().getField("generatedSpeed").get(motor);
                    speed.getClass().getMethod("setValue", int.class).invoke(speed, 16);
                } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
                level.setBlockAndUpdate(pos.above(), net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "cogwheel")).defaultBlockState());
                player.teleportTo(3.5, -59, 10.5);player.connection.teleport(3.5, -59, 10.5, 180, 12);
            }).get();
            mc.options.pauseOnLostFocus = false;mc.setScreen(null);
            Iris.getIrisConfig().setShaderPackName(OUTPUT);Iris.getIrisConfig().setShadersEnabled(true);Iris.getIrisConfig().save();Iris.reload();phase = 1;ticks = 0;return null;
        }
        if (++ticks < 160) return null;
        if (phase == 1 || phase == 3) {
            require(Iris.isPackInUseQuick(), "Actual Iris shader pack inactive");
            require(Iris.getStoredError().isEmpty(), "Iris error: " + Iris.getStoredError());
            var pipeline = Iris.getPipelineManager().getPipelineNullable();
            require(pipeline instanceof IrisRenderingPipeline, "Original Iris GPU pipeline absent: " + pipeline);
            var row = new JsonObject();row.addProperty("phase", phase == 1 ? "initial" : "reopened");row.addProperty("pipeline", pipeline.getClass().getName());
            row.addProperty("selected", Iris.getCurrentPackName());
            var backend = Class.forName("dev.engine_room.flywheel.impl.BackendManagerImpl");
            String activeBackend = (String)backend.getMethod("getBackendString").invoke(null);
            row.addProperty("flywheelBackend", activeBackend);
            require(activeBackend.toLowerCase(java.util.Locale.ROOT).contains("colorwheel"), "Native Colorwheel backend not active: " + activeBackend);
            row.addProperty("oitSupported", dev.djefrey.colorwheel.util.GlCompat.SUPPORTS_OIT);row.addProperty("glError", org.lwjgl.opengl.GL11C.glGetError());phases.add(row);
            require(row.get("glError").getAsInt() == 0, "OpenGL error at pipeline observation");
            Screenshot.grab(mc.gameDirectory, "main-updates-shader-" + phase + ".png", mc.getMainRenderTarget(), ignored -> {});
            if (phase == 3) { result.addProperty("passed", true);result.addProperty("scope", "Actual Complementary/Euphoria pipeline, disable and reload in one owned flat world; no all-shader, custom moving mesh, performance or other-GPU acceptance");return result; }
            Iris.getIrisConfig().setShadersEnabled(false);Iris.getIrisConfig().save();Iris.reload();phase = 2;ticks = 0;return null;
        }
        require(!Iris.isPackInUseQuick(), "Disable did not restore native shader-off path");
        var row = new JsonObject();row.addProperty("phase", "disabled");row.addProperty("active", false);phases.add(row);
        Iris.getIrisConfig().setShadersEnabled(true);Iris.getIrisConfig().save();Iris.reload();phase = 3;ticks = 0;return null;
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
