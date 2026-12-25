/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.client;
import design.inherent.reflection.client.CeilingMesh;
import design.inherent.reflection.client.MirrorPass;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.logging.LogUtils;
import design.inherent.skyweaveprison.PrisonContent;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import static org.lwjgl.opengl.GL11C.*;
import static org.lwjgl.opengl.GL15C.*;
import static org.lwjgl.opengl.GL20C.GL_CURRENT_PROGRAM;
import static org.lwjgl.opengl.GL20C.glGetUniformLocation;
import static org.lwjgl.opengl.GL20C.glUniform1f;
import static org.lwjgl.opengl.GL20C.glUniform3fv;
import static org.lwjgl.opengl.GL30C.*;

/** A single opaque pass over received sky blocks. The normal solid model always
 * remains underneath, including while waiting for chunks or shader reload. */
@EventBusSubscriber(modid = PrisonContent.ID, value = Dist.CLIENT)
public final class NightCeiling {
    private record Plane(BlockPos origin, AABB bounds, List<CeilingMesh.Face> faces) {}
    private static final Map<Long, List<Plane>> planes = new HashMap<>();
    private static final boolean STATIC = Boolean.getBoolean("skyweave_prison.staticCeiling");
    private static final CeilingUpdates dirty = new CeilingUpdates();
    private static ClientLevel owner;
    private static ShaderInstance shader;
    private static int phaseLocation;
    private static int moonLocation;
    private static float[] pendingMoon;
    private static int submitted;
    private static int sweepTicks;
    private static int reloads;
    private static final Set<Plane> drawn = Collections.newSetFromMap(new IdentityHashMap<>());

    static void reload(RegisterShadersEvent event) {
        reloads++;
        MirrorPass.shaders(event);
        shader = null;
        pendingMoon = null;
        if (STATIC) return;
        try {
            var next = new ShaderInstance(event.getResourceProvider(), PrisonContent.id("night_ceiling"),
                    DefaultVertexFormat.POSITION);
            event.registerShader(next, loaded -> {
                if (loaded.getUniform("SkyView") != null && loaded.getUniform("SkyProjection") != null
                        && loaded.getUniform("SkyPixel") != null) {
                    // Optional raw uniforms keep the previous resource pack usable.
                    phaseLocation = glGetUniformLocation(loaded.getId(), "SkyPhase");
                    moonLocation = glGetUniformLocation(loaded.getId(), "SkyMoon[0]");
                    if (moonLocation >= 0) {
                        pendingMoon = CeilingMoon.read(event.getResourceProvider());
                        // A black texel is valid. Reserve a negative first channel for an unavailable atlas.
                        if (pendingMoon == null) pendingMoon = new float[]{-1f, 0f, 0f};
                    }
                    shader = loaded;
                } else LogUtils.getLogger().warn("Incomplete Prison sky shader, using static ceiling");
            });
        } catch (IOException | RuntimeException failure) {
            LogUtils.getLogger().warn("Using static Prison ceiling", failure);
        }
    }

    public static boolean available() { return shader != null; }
    public static int submittedFaces() { return submitted; }
    public static int queuedChunks() { return dirty.size(); }
    public static int indexedChunks() { return planes.size(); }
    public static int reloads() { return reloads; }
    public static boolean released() {
        return owner == null && dirty.isEmpty() && planes.isEmpty() && drawn.isEmpty();
    }

    /** Reports submission only. Depth, shader pack compositing and visible pixels
     * still need a completed-frame observation. */
    public static boolean submitted(BlockPos at) {
        var chunk = planes.get(ChunkPos.asLong(at));
        if (chunk == null) return false;
        for (var plane : chunk) {
            if (!drawn.contains(plane) || plane.origin.getY() != at.getY()) continue;
            int dx = at.getX() & 15, dz = at.getZ() & 15;
            for (var face : plane.faces) {
                if (dx >= face.x() && dx < face.endX() && dz >= face.z() && dz < face.endZ()) return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void beginFrame(RenderFrameEvent.Pre event) {
        if (submitted != 0) {
            submitted = 0;
            drawn.clear();
        }
    }

    @SubscribeEvent
    public static void load(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ClientLevel level) invalidate(level, event.getChunk().getPos().toLong());
    }

    public static void invalidate(ClientLevel level, long key) {
        if (!PrisonContent.active() || !level.dimension().equals(PrisonContent.DIMENSION)) return;
        if (owner != level) reset(level);
        planes.remove(key);
        dirty.add(key);
    }

    @SubscribeEvent
    public static void unload(ChunkEvent.Unload event) {
        if (owner == null || owner != event.getLevel()) return;
        long key = event.getChunk().getPos().toLong();
        planes.remove(key);
        MirrorPass.remove(key);
        dirty.remove(key);
    }

    @SubscribeEvent
    public static void leave(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel && owner == event.getLevel()) reset(null);
    }

    static void disconnect() { reset(null); }

    private static void reset(ClientLevel level) {
        drawn.clear();
        planes.clear();
        MirrorPass.reset();
        dirty.clear();
        owner = level;
        sweepTicks = 0;
        submitted = 0;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (owner == null) return;
        var mc = Minecraft.getInstance();
        if (mc.level != owner || mc.player == null) return;
        // A smaller ClientChunkCache can lose entries without individual
        // unload events. Keep even a failed shader's pending work local.
        if (++sweepTicks == 20) {
            sweepTicks = 0;
            MirrorPass.sweep(NightCeiling::loaded);
            dirty.retain(NightCeiling::loaded);
            planes.keySet().removeIf(key -> !loaded(key));
        }
        if ((shader == null && !MirrorPass.available()) || dirty.isEmpty()) return;
        var center = mc.player.chunkPosition();
        dirty.drain(center.x, center.z, NightCeiling::index);
    }

    private static boolean loaded(long key) {
        return owner.getChunkSource().getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), ChunkStatus.FULL, false) != null;
    }

    private static void index(long key) {
        var chunk = owner.getChunkSource().getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), ChunkStatus.FULL, false);
        if (chunk == null) return;
        int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
        var block = PrisonContent.SKY.get();
        var mirror = PrisonContent.MIRROR.get();
        var mirrors = new ArrayList<MirrorPass.Tile>();
        var found = new ArrayList<Plane>();
        int faces = 0;
        int[] rows = new int[16];
        for (int i = 0; i < chunk.getSections().length; i++) {
            var section = chunk.getSection(i);
            if (!section.maybeHas(state -> state.is(block) || state.is(mirror))) continue;
            int start = mirrors.size();
            for (int dy = 0; dy < 16; dy++) {
                int occupied = 0;
                for (int dz = 0; dz < 16; dz++) {
                    int row = 0;
                    for (int dx = 0; dx < 16; dx++) {
                        var state = section.getBlockState(dx, dy, dz);
                        if (!STATIC && state.is(block)) row |= 1 << dx;
                        if (state.is(mirror) && mirrors.size() - start < 512) {
                            int y = (chunk.getSectionYFromSectionIndex(i) << 4) + dy;
                            mirrors.add(new MirrorPass.Tile(new BlockPos(x+dx,y,z+dz),
                                    state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)));
                        }
                    }
                    rows[dz] = row;
                    occupied |= row;
                }
                if (occupied == 0 || faces > 64) continue;
                var pieces = CeilingMesh.partition(rows);
                // Irregular author edits can always fall back to the solid model.
                if ((faces += pieces.size()) > 64) continue;
                int y = (chunk.getSectionYFromSectionIndex(i) << 4) + dy;
                found.add(new Plane(new BlockPos(x, y, z), new AABB(x, y - .01, z, x + 16, y + 1, z + 16), pieces));
            }
        }
        MirrorPass.index(key,mirrors);
        if (faces <= 64 && !found.isEmpty()) planes.put(key, List.copyOf(found));
    }

    private static boolean attached(int attachment, int texture) {
        return texture > 0 && glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, attachment,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) == GL_TEXTURE
                && glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, attachment,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME) == texture;
    }

    // The world compositor can replace everything drawn into a geometry
    // buffer. Use only the returned main target, before the hand depth clear.
    // Never rebind a foreign framebuffer or draw into a color-only pass.
    static boolean mainSurface(com.mojang.blaze3d.pipeline.RenderTarget target) {
        if (target.frameBufferId <= 0 || target.viewWidth <= 0 || target.viewHeight <= 0
                || glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != target.frameBufferId
                || glGetInteger(GL_DRAW_BUFFER) != GL_COLOR_ATTACHMENT0
                || !attached(GL_COLOR_ATTACHMENT0, target.getColorTextureId())
                || !attached(GL_DEPTH_ATTACHMENT, target.getDepthTextureId())) return false;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            var viewport = stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            return viewport.get(0) == 0 && viewport.get(1) == 0
                    && viewport.get(2) == target.viewWidth && viewport.get(3) == target.viewHeight;
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var mc = Minecraft.getInstance();
        if (owner == null || owner != mc.level) return;
        if (MirrorPass.available()) MirrorPass.render(event, NightCeiling::mainSurface);
        if (shader == null || planes.isEmpty()
                || event.getCamera() != mc.gameRenderer.getMainCamera()
                || Math.abs(event.getProjectionMatrix().m33()) > .0001f) return;
        var target = mc.getMainRenderTarget();
        var eye = event.getCamera().getPosition();
        BufferBuilder batch = null;
        for (var chunk : planes.values()) for (var plane : chunk) {
            var at = plane.origin;
            if (at.getY() <= eye.y || !event.getFrustum().isVisible(plane.bounds)
                    || !mc.levelRenderer.isSectionCompiled(at) || !loaded(ChunkPos.asLong(at))) continue;
            if (batch == null) {
                if (!mainSurface(target)) return;
                batch = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            }
            drawn.add(plane);
            float y = (float)(at.getY() - eye.y);
            for (var face : plane.faces) {
                float x = (float)(at.getX() + face.x() - eye.x), endX = (float)(at.getX() + face.endX() - eye.x);
                float z = (float)(at.getZ() + face.z() - eye.z), endZ = (float)(at.getZ() + face.endZ() - eye.z);
                batch.addVertex(x, y, z);
                batch.addVertex(endX, y, z);
                batch.addVertex(endX, y, endZ);
                batch.addVertex(x, y, endZ);
                submitted++;
            }
        }
        if (batch != null) draw(event, batch.buildOrThrow(), target.viewWidth, target.viewHeight);
    }

    private static void draw(RenderLevelStageEvent event, MeshData mesh, int width, int height) {
        int program = glGetInteger(GL_CURRENT_PROGRAM), depth = glGetInteger(GL_DEPTH_FUNC);
        boolean test = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND);
        boolean mask = glGetBoolean(GL_DEPTH_WRITEMASK);
        int array = glGetInteger(GL_VERTEX_ARRAY_BINDING), buffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        try {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            // No samplers or engine shader switch. Leave the engine's applied-shader cache intact.
            GlStateManager._glUseProgram(shader.getId());
            if (pendingMoon != null) {
                glUniform3fv(moonLocation, pendingMoon);
                pendingMoon = null;
            }
            // Integer cycle counts in the shader keep the wrap continuous.
            if (phaseLocation >= 0)
                glUniform1f(phaseLocation, (net.minecraft.Util.getMillis() % 64000L) / 64000f);
            var view = shader.getUniform("SkyView");
            var projection = shader.getUniform("SkyProjection");
            var pixel = shader.getUniform("SkyPixel");
            pixel.set(1f / width, 1f / height);
            pixel.upload();
            view.set(event.getModelViewMatrix());
            projection.set(event.getProjectionMatrix());
            view.upload();
            projection.upload();
            BufferUploader.draw(mesh);
        } finally {
            GlStateManager._glUseProgram(program);
            BufferUploader.invalidate();
            GlStateManager._glBindVertexArray(array);
            GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, buffer);
            if (blend) RenderSystem.enableBlend();
            RenderSystem.depthMask(mask);
            RenderSystem.depthFunc(depth);
            if (!test) RenderSystem.disableDepthTest();
        }
    }
}
