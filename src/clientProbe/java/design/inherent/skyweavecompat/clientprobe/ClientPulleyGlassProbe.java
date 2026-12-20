package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.contraptions.pulley.PulleyBlockEntity;
import com.simibubi.create.content.contraptions.pulley.PulleyContraption;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Observes the maintained Debug World pulley bay; no parallel scene builder. */
final class ClientPulleyGlassProbe {
    private static BlockPos origin, pulleyPos, motorPos, buttonPos;
    private static String caseTag;
    private static boolean prepared;

    private static void locate(net.minecraft.server.MinecraftServer server) throws java.io.IOException {
        var path = server.getWorldPath(LevelResource.ROOT).resolve("datapacks/debug_world/debug-world-manifest.json");
        if (!Files.isRegularFile(path) || Files.isSymbolicLink(path) || Files.size(path) > 32 * 1024 * 1024)
            throw new IllegalStateException("Bounded authored Debug World manifest required");
        var root = com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        for (var districtElement : root.getAsJsonObject("plan").getAsJsonArray("districts")) {
            var district = districtElement.getAsJsonObject();
            if (!district.get("id").getAsString().equals("construction-review")) continue;
            for (var groupElement : district.getAsJsonArray("groups")) {
                var group = groupElement.getAsJsonObject();
                if (!group.get("id").getAsString().equals("construction-review/pulley-glass")) continue;
                var cases = group.getAsJsonArray("cases");
                if (cases.size() != 1) throw new IllegalStateException("One authored pulley case required");
                var subject = cases.get(0).getAsJsonObject();
                if (!subject.get("block").getAsString().equals("create:rope_pulley"))
                    throw new IllegalStateException("Authored pulley owner differs");
                var p = subject.getAsJsonArray("position");
                origin = new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt());
                pulleyPos = origin.offset(0, 8, 0); motorPos = origin.offset(-1, 8, 0); buttonPos = origin.offset(0, 3, 0);
                caseTag = subject.get("tag").getAsString();
                return;
            }
        }
        throw new IllegalStateException("Authored construction pulley case is absent");
    }
    static JsonObject renderState(Minecraft mc, JsonObject command) throws Exception {
        if (mc.level == null || mc.getSingleplayerServer() == null || !ClientResourcesProbe.markedWorld(mc.getSingleplayerServer()))
            throw new IllegalStateException("Marked authored review world required");
        var config = dev.engine_room.flywheel.impl.NeoForgeFlwConfig.INSTANCE.client.backend;
        var report = new JsonObject(); report.addProperty("configuredBefore", config.get());
        if (command.has("backend")) {
            String requested = command.get("backend").getAsString();
            if (!java.util.Set.of("DEFAULT", "flywheel:instancing", "flywheel:off").contains(requested))
                throw new IllegalArgumentException("Unsupported bounded review backend");
            config.set(requested); mc.levelRenderer.allChanged();
        }
        report.addProperty("configured", config.get());
        report.addProperty("activeBackend", dev.engine_room.flywheel.impl.BackendManagerImpl.getBackendString());
        report.add("activeClientFeatures", new com.google.gson.Gson().toJsonTree(java.util.Arrays.stream(design.inherent.skyweavecompat.Feature.values())
                .filter(design.inherent.skyweavecompat.FeatureSelection::clientOnly)
                .filter(design.inherent.skyweavecompat.OptionalIntegrations::enabled).map(f -> f.key).sorted().toList()));
        report.addProperty("glVendor", org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VENDOR));
        report.addProperty("glRenderer", org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER));
        report.addProperty("glVersion", org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VERSION));
        report.addProperty("supportsDsa", dev.engine_room.flywheel.backend.gl.GlCompat.SUPPORTS_DSA);
        var manager = dev.engine_room.flywheel.impl.visualization.VisualizationManagerImpl.get(mc.level);
        if (manager == null) return report;
        var engine = manager.getEngineImpl();
        if (engine == null) { report.addProperty("transitionPending", true); return report; }
        var draw = engine.drawManager(); report.addProperty("drawManager", draw.getClass().getName());
        if (!draw.getClass().getSimpleName().equals("InstancedDrawManager")) return report;
        var field = draw.getClass().getDeclaredField("oitFramebuffer"); field.setAccessible(true); var oit = field.get(draw);
        var rows = new JsonArray();
        int old2d = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
        int oldArray = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_TEXTURE_BINDING_2D_ARRAY);
        int oldRead = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            for (String key : java.util.List.of("depthBounds", "coefficients", "accumulate")) {
                var texture = oit.getClass().getDeclaredField(key); texture.setAccessible(true); int id = texture.getInt(oit);
                var row = new JsonObject(); row.addProperty("name", key); row.addProperty("id", id);
                if (id > 0) {
                    int target = key.equals("coefficients") ? org.lwjgl.opengl.GL30.GL_TEXTURE_2D_ARRAY : org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
                    org.lwjgl.opengl.GL11.glBindTexture(target, id);
                    row.addProperty("width", org.lwjgl.opengl.GL11.glGetTexLevelParameteri(target, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_WIDTH));
                    row.addProperty("height", org.lwjgl.opengl.GL11.glGetTexLevelParameteri(target, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_HEIGHT));
                    int format = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(target, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_INTERNAL_FORMAT);
                    row.addProperty("internalFormat", format);
                }
                rows.add(row);
            }
            var fbo = oit.getClass().getDeclaredField("fbo"); fbo.setAccessible(true); int id = fbo.getInt(oit);
            report.addProperty("framebuffer", id);
            if (id > 0) {
                org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, id);
                report.addProperty("framebufferStatus", org.lwjgl.opengl.GL30.glCheckFramebufferStatus(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER));
            }
        } finally {
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, oldRead);
            org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, old2d);
            org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL30.GL_TEXTURE_2D_ARRAY, oldArray);
        }
        report.add("nativeOitTextures", rows); report.addProperty("glErrorAfterRead", org.lwjgl.opengl.GL11.glGetError());
        return report;
    }
    static JsonObject observe(Minecraft mc, JsonObject command) throws Exception {
        var server = mc.getSingleplayerServer();
        if (server == null || mc.level == null || mc.player == null
                || !ClientResourcesProbe.markedWorld(server))
            throw new IllegalStateException("Marked owner-selected review world required");
        var actorId = mc.player.getUUID(); var action = command.get("action").getAsString();
        var result = server.submit(() -> {
            var level = server.overworld(); var player = server.getPlayerList().getPlayer(actorId);
            var report = new JsonObject(); report.addProperty("action", action);
            if (origin == null) {
                try { locate(server); }
                catch (java.io.IOException failure) { throw new IllegalStateException("Cannot read authored review manifest", failure); }
            }
            if (action.equals("prepare")) {
                var owner = level.getBlockEntity(pulleyPos);
                if (!(owner instanceof PulleyBlockEntity p) || p.getAttachedContraption() != null)
                    throw new IllegalStateException("Reset/disassemble the authored pulley bay before preparation");
                if (!(level.getBlockEntity(motorPos) instanceof CreativeMotorBlockEntity motor) || motor.generatedSpeed.getValue() != 0)
                    throw new IllegalStateException("Authored stopped native motor required");
                for (int x = -1; x <= 1; x++) for (int y : new int[]{2, 3})
                    if (!level.getBlockState(origin.offset(x, y, -1)).is(Blocks.GLASS))
                        throw new IllegalStateException("Authored glass was changed; preserve it for review");
                for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                    if (!level.getBlockState(origin.offset(x, 1, z)).is(Blocks.STONE)
                            || !level.getBlockState(origin.offset(x, 4, z)).is(Blocks.STONE))
                        throw new IllegalStateException("Authored cabin geometry differs");
                if (!level.getBlockState(buttonPos).is(Blocks.STONE_BUTTON)
                        || !level.getBlockState(origin.offset(1, 3, 0)).is(Blocks.STONE_BUTTON))
                    throw new IllegalStateException("Authored plain button controls required; reset the stopped bay first");
                report.addProperty("originalButton", level.getBlockState(buttonPos).toString());
                var saved = player.getMainHandItem().copy();
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("create_connected:linked_transmitter"));
                if (item == net.minecraft.world.item.Items.AIR) throw new IllegalStateException("Native Link Transmitter missing");
                var stack = new ItemStack(item); player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                try {
                    var hit = new BlockHitResult(Vec3.atCenterOf(buttonPos), Direction.SOUTH, buttonPos, false);
                    var use = item.onItemUseFirst(stack, new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
                    report.addProperty("transmitterNativeUse", use.toString());
                    if (!level.getBlockState(buttonPos).is(BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create_connected:linked_stone_button"))))
                        throw new IllegalStateException("Original attachment did not produce native linked stone button");
                } finally { player.setItemInHand(InteractionHand.MAIN_HAND, saved); }
                report.addProperty("attachedButton", level.getBlockState(buttonPos).toString());
                var box = new AABB(Vec3.atLowerCornerOf(origin.offset(-1, 1, -1)), Vec3.atLowerCornerOf(origin.offset(2, 5, 2)));
                var glues = level.getEntitiesOfClass(SuperGlueEntity.class, box);
                if (glues.isEmpty()) {
                    var glue = new SuperGlueEntity(level, box);
                    glue.addTag("debug_world"); glue.addTag(caseTag); glue.addTag("dwg_construction-review_pulley-glass");
                    if (!level.addFreshEntity(glue)) throw new IllegalStateException("Native pulley cabin glue refused");
                    report.addProperty("glue", "native-created");
                } else if (glues.size() == 1 && glues.get(0).getBoundingBox().equals(box)) {
                    report.addProperty("glue", "native-returned-exact-bounds-reused");
                } else throw new IllegalStateException("Existing glue differs from authored cabin: expected " + box
                        + "; actual " + glues.stream().map(e -> e.getBoundingBox().toString()).toList());
                prepared = true;
            } else {
                if (action.equals("adopt")) prepared = true;
                if (!prepared) throw new IllegalStateException("Prepare the authored pulley scene first");
                if (action.equals("start") || action.equals("stop") || action.equals("slow")) {
                    var motor = (CreativeMotorBlockEntity) level.getBlockEntity(motorPos);
                    if (motor == null || motor.generatedSpeed == null) throw new IllegalStateException("Authored drive not ready");
                    motor.generatedSpeed.setValue(action.equals("stop") ? 0 : 1);
                } else if (!action.equals("state") && !action.equals("adopt")) throw new IllegalArgumentException("Unknown pulley action");
            }
            report.addProperty("authoredOrigin", origin.toShortString());
            var pulley = (PulleyBlockEntity) level.getBlockEntity(pulleyPos);
            if (pulley == null) throw new IllegalStateException("Native rope pulley missing");
            report.addProperty("pulleyClass", pulley.getClass().getName()); report.addProperty("speed", pulley.getSpeed());
            report.addProperty("offset", pulley.getInterpolatedOffset(1));
            var entity = pulley.getAttachedContraption(); report.addProperty("assembled", entity != null);
            if (entity != null) {
                if (!(entity.getContraption() instanceof PulleyContraption)) throw new IllegalStateException("Wrong contraption owner");
                report.addProperty("entityId", entity.getId()); report.addProperty("entityUuid", entity.getUUID().toString());
                report.addProperty("contraptionClass", entity.getContraption().getClass().getName()); report.addProperty("position", entity.position().toString());
                var subjects = new JsonArray();
                for (var entry : entity.getContraption().getBlocks().entrySet()) {
                    var state = entry.getValue().state();
                    if (state.is(Blocks.GLASS) || BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("create_connected:linked_stone_button")) {
                        var row = new JsonObject(); row.addProperty("local", entry.getKey().toShortString()); row.addProperty("state", state.toString()); subjects.add(row);
                    }
                }
                report.add("assembledSubjects", subjects);
            }
            return report;
        }).get(10, TimeUnit.SECONDS);
        if (result.has("entityId")) {
            var entity = mc.level.getEntity(result.get("entityId").getAsInt());
            result.addProperty("clientEntityReceived", entity != null && entity.getUUID().toString().equals(result.get("entityUuid").getAsString()));
            if (entity instanceof com.simibubi.create.content.contraptions.AbstractContraptionEntity carrier) {
                var nativeClient = carrier.getContraption().getOrCreateClientContraptionLazy();
                var view = nativeClient.getRenderLevel(); var rendered = nativeClient.getRenderedBlocks();
                var models = new JsonArray();
                for (var entry : carrier.getContraption().getBlocks().entrySet()) {
                    var state = rendered.lookup().apply(entry.getKey());
                    if (!state.is(Blocks.GLASS) && !BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals("create_connected:linked_stone_button")) continue;
                    var model = mc.getBlockRenderer().getBlockModel(state);
                    var data = model.getModelData(view, entry.getKey(), state, view.getModelData(entry.getKey()));
                    var row = new JsonObject(); row.addProperty("local", entry.getKey().toShortString()); row.addProperty("state", state.toString()); row.addProperty("modelClass", model.getClass().getName());
                    var layers = new JsonObject();
                    for (var layer : model.getRenderTypes(state, net.minecraft.util.RandomSource.create(state.getSeed(entry.getKey())), data)) {
                        int count = 0; var sprites = new java.util.TreeSet<String>();
                        for (int side = -1; side < 6; side++)
                            for (var quad : model.getQuads(state, side < 0 ? null : Direction.values()[side], net.minecraft.util.RandomSource.create(state.getSeed(entry.getKey())), data, layer)) {
                                count++; sprites.add(quad.getSprite().contents().name().toString());
                            }
                        var facts = new JsonObject(); facts.addProperty("quads", count); facts.add("sprites", new com.google.gson.Gson().toJsonTree(sprites));
                        var material = dev.engine_room.flywheel.lib.model.ModelUtil.getMaterial(layer, true, true);
                        facts.addProperty("flywheelMaterialPresent", material != null);
                        if (material != null) facts.addProperty("flywheelTransparency", material.transparency().name());
                        layers.add(layer.toString(), facts);
                    }
                    var wrapper = new com.simibubi.create.foundation.utility.worldWrappers.WrappedBlockAndTintGetter(view) {
                        @Override public net.minecraft.world.level.block.state.BlockState getBlockState(BlockPos pos) { return rendered.lookup().apply(pos); }
                    };
                    var buffered = new dev.engine_room.flywheel.lib.model.baked.BlockModelBuilder(wrapper, java.util.List.of(entry.getKey())).build();
                    {
                        var meshes = new JsonArray();
                        for (var configured : buffered.meshes()) {
                            var mesh = new JsonObject(); mesh.addProperty("vertices", configured.mesh().vertexCount());
                            mesh.addProperty("transparency", configured.material().transparency().name()); meshes.add(mesh);
                        }
                        row.add("nativeBufferedMeshes", meshes);
                    }
                    row.add("virtualWorldFinalLayers", layers); models.add(row);
                }
                result.add("nativeVirtualModels", models);
            }
        }
        result.addProperty("scope", "Arranged native transmitter attachment and real motor/pulley assembly; optical captures separate, no owner acceptance");
        return result;
    }
}
