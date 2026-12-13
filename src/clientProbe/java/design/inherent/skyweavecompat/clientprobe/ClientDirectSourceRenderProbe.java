/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Finite current-cohort body/distance/light observations in the existing owned flat world. */
final class ClientDirectSourceRenderProbe {
    private final Minecraft mc = Minecraft.getInstance();
    private final JsonObject result = new JsonObject();
    private final JsonArray rows = new JsonArray();
    private final Object lightOwner = new Object();
    private int phase, ticks, originalRange, originalNativeRange, originalFov;
    private static final boolean VISIBILITY = Boolean.getBoolean("skyweave_compat.probe.ssrdVisibility");
    private final java.util.List<BlockPos> visibilityWall = new java.util.ArrayList<>();
    private String bodyId;
    private static final BlockPos LIGHT = new BlockPos(80, -58, 80);

    JsonObject tick() throws Exception {
        if (phase == 0) {
            result.add("phases", rows);
            result.addProperty("product", net.neoforged.fml.ModList.get().getModContainerById("skyweave_compat").orElseThrow().getModInfo().getVersion().toString());
            originalNativeRange = mc.options.renderDistance().get(); originalFov = mc.options.fov().get();
            originalRange = Class.forName("net.ranold.ssrd.Config").getField("physicsRenderDistance").getInt(null);
            mc.options.pauseOnLostFocus = false; mc.setScreen(null);
            net.irisshaders.iris.Iris.getIrisConfig().setShaderPackName("Complementary Unbound r5.10.1 + Euphoria 1.11.7 + Skyweave 0.4.4.zip");
            net.irisshaders.iris.Iris.getIrisConfig().setShadersEnabled(true); net.irisshaders.iris.Iris.getIrisConfig().save(); net.irisshaders.iris.Iris.reload();
            mc.options.renderDistance().set(2);
            var request = new JsonObject(); request.addProperty("chunks", 32); request.addProperty("dh", true);
            ClientDistanceProbe.observe(request);
            var prepare = new JsonObject(); prepare.addProperty("prepare", true); prepare.addProperty("originX", 192); prepare.addProperty("forceLoad", true);
            if (VISIBILITY) {
                prepare.addProperty("visibilityDetails", true);
                mc.getSingleplayerServer().submit(() -> {
                    var level = mc.getSingleplayerServer().overworld();
                    for (int x = 180; x <= 204; x++) for (int y = 118; y <= 137; y++) {
                        var pos = new BlockPos(x, y, 20);
                        require(level.getBlockState(pos).isAir(), "Visibility wall station occupied: " + pos);
                        visibilityWall.add(pos);
                    }
                    for (var pos : visibilityWall) level.setBlock(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                    return true;
                }).get();
                result.addProperty("visibilityScene", "Native assembled chest/campfire behind an air-baseline terrain wall; near, distant, FOV30, FOV70. Known partial shader visibility is inspected, not assumed repaired.");
            }
            result.add("baseline", ClientDistanceProbe.observe(new JsonObject()));
            bodyId = ClientAssemblyProbe.observe(prepare).get("id").getAsString();
            result.addProperty("bodyId", bodyId); ClientDistanceProbe.targetBody = bodyId;
            result.addProperty("fixtureLoadingTicket", "sable:command_forced");
            persist();
            mc.getSingleplayerServer().submit(() -> {
                var server = mc.getSingleplayerServer(); var player = server.getPlayerList().getPlayers().getFirst();
                player.getAbilities().flying = true; player.onUpdateAbilities();
                player.connection.teleport(192.5, 125, 60, 180, 5);
                return true;
            }).get();
            Class.forName("fr0nick.sabledynlights.virtual.VirtualLightManager")
                    .getMethod("syncExternalPositions", Object.class, java.util.Map.class).invoke(null, lightOwner, java.util.Map.of(LIGHT, 15));
            phase = 1; ticks = 0; return null;
        }
        if (++ticks < 100) return null;
        if (phase == 1 || phase == 3) {
            require(net.irisshaders.iris.Iris.isPackInUseQuick() && net.irisshaders.iris.Iris.getPipelineManager().getPipelineNullable() instanceof net.irisshaders.iris.pipeline.IrisRenderingPipeline, "Original Iris shader pipeline absent: " + net.irisshaders.iris.Iris.getStoredError());
            ClientDistanceProbe.draw = null; ClientDistanceProbe.actualDraw = null; ClientDistanceProbe.lodDraw = null;
            var request = new JsonObject(); request.addProperty("capture", true);
            ClientDistanceProbe.observe(request); phase++; ticks = 0; return null;
        }
        if (phase == 2 || phase == 4) {
            var row = ClientDistanceProbe.observe(new JsonObject());
            row.addProperty("stage", phase == 2 ? "near" : "beyond-native-distance");
            result.add("latestObservation", row); persist();
            require(row.has("serverRequestedRange") && row.get("serverRequestedRange").getAsInt() == 32, "Native server range request not acknowledged: " + row);
            require(row.has("actualDraw"), "No original body draw observed: " + row);
            require(row.getAsJsonArray("clientShips").toString().contains(bodyId), "Original assembled body not client tracked");
            var draw = row.getAsJsonObject("actualDraw");
            require(draw.has("bodyId") && draw.get("bodyId").getAsString().equals(bodyId), "Observed another body");
            require(draw.has("far") && draw.has("farAfter"), "Original shader far scope unobserved: " + draw);
            require(draw.get("far").getAsFloat() >= 512, "Construct draw far below requested range: " + draw);
            require(draw.get("farAfter").getAsFloat() < draw.get("far").getAsFloat(), "Construct far did not restore: " + draw);
            row.addProperty("glError", org.lwjgl.opengl.GL11C.glGetError()); require(row.get("glError").getAsInt() == 0, "GL error");
            rows.add(row);
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "direct-source-render-" + (phase == 2 ? "near" : "distant") + ".png", mc.getMainRenderTarget(), ignored -> {});
            if (phase == 2) {
                int emission = (Integer)Class.forName("fr0nick.sabledynlights.virtual.VirtualLightManager").getMethod("getVirtualEmission", BlockPos.class).invoke(null, LIGHT);
                require(emission == 15, "Original virtual light missing"); result.addProperty("lightBeforeWithdrawal", emission);
                Class.forName("fr0nick.sabledynlights.virtual.VirtualLightManager").getMethod("clearExternalPositions", Object.class).invoke(null, lightOwner);
                moveBody(false); phase = 3; ticks = 0; return null;
            }
            int emission = (Integer)Class.forName("fr0nick.sabledynlights.virtual.VirtualLightManager").getMethod("getVirtualEmission", BlockPos.class).invoke(null, LIGHT);
            require(emission == 0, "Virtual light survived owner withdrawal"); result.addProperty("lightAfterWithdrawal", emission);
            if (VISIBILITY) { mc.options.fov().set(30); phase = 6; ticks = 0; return null; }
            moveBody(true); phase = 5; ticks = 0; return null;
        }
        if (phase == 6 || phase == 7) {
            var row = ClientDistanceProbe.observe(new JsonObject()); row.addProperty("fov", mc.options.fov().get());
            row.addProperty("glError", org.lwjgl.opengl.GL11C.glGetError()); require(row.get("glError").getAsInt() == 0, "Zoom GL error"); rows.add(row);
            net.minecraft.client.Screenshot.grab(mc.gameDirectory, "direct-source-visibility-fov" + mc.options.fov().get() + ".png", mc.getMainRenderTarget(), ignored -> {});
            if (phase == 6) { mc.options.fov().set(70); phase = 7; ticks = 0; return null; }
            mc.options.fov().set(originalFov); moveBody(true); phase = 5; ticks = 0; return null;
        }
        var finalState = ClientDistanceProbe.observe(new JsonObject());
        require(!finalState.getAsJsonArray("clientShips").toString().contains(bodyId), "Removed original body retained by client");
        require(!finalState.getAsJsonArray("serverShips").toString().contains(bodyId), "Removed original body retained by server");
        result.add("afterRemoval", finalState);
        var reset = new JsonObject(); reset.addProperty("chunks", originalRange); ClientDistanceProbe.observe(reset);
        mc.options.renderDistance().set(originalNativeRange);
        if (VISIBILITY) mc.getSingleplayerServer().submit(() -> {
            var level = mc.getSingleplayerServer().overworld();
            for (var pos : visibilityWall) require(level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.STONE), "Owned wall changed before reset");
            for (var pos : visibilityWall) level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            result.addProperty("visibilityWallRestored", visibilityWall.stream().allMatch(pos -> level.getBlockState(pos).isAir()));
            return true;
        }).get();
        result.addProperty("passed", true);
        result.addProperty("scope", "Original assembled Sable body held loaded by its explicit native command ticket near and beyond native distance, native SSRD request acknowledgement, actual shader far restoration, external virtual-light withdrawal, and body retirement. No autonomous world/body loading, terrain occlusion, cost, other GPU, or all light-source claim.");
        return result;
    }

    private void persist() throws Exception { ProbeStateFiles.write(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("direct-source-render-progress.json"), result.toString()); }

    private void moveBody(boolean remove) throws Exception {
        mc.getSingleplayerServer().submit(() -> {
            try {
                var level = mc.getSingleplayerServer().overworld();
                var container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
                var body = container.getAllSubLevels().stream().filter(b -> b.getUniqueId().toString().equals(bodyId)).findFirst().orElseThrow();
                if (remove) {
                    require(container.removeForceLoadTicket(body, dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType.COMMAND_FORCED, net.minecraft.util.Unit.INSTANCE), "Owned body ticket not retired");
                    require(!container.getAllTickets().containsKey(body.getUniqueId()), "Owned loading ticket remains");
                    container.removeSubLevel(body, dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
                    result.addProperty("fixtureLoadingTicketRetired", true);
                }
                else {
                    mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst().connection.teleport(192.5, 125, 300, 180, 1);
                }
                return true;
            } catch (Exception error) { throw new IllegalStateException(error); }
        }).get();
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
