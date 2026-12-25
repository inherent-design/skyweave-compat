/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

final class CeilingMoon {
    private CeilingMoon() {}

    static float[] read(ResourceProvider resources) {
        var path = ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png");
        var manager = resources instanceof net.minecraft.server.packs.resources.ResourceManager rm
                ? rm : net.minecraft.client.Minecraft.getInstance().getResourceManager();
        // A high-priority pack can supply an incompatible grid. Try lower layers before noise.
        for (var layer : manager.getResourceStack(path).reversed()) {
            try (var stream = new java.io.BufferedInputStream(layer.open())) {
                stream.mark(24);
                var header = new java.io.DataInputStream(stream);
                if (header.readLong() != 0x89504e470d0a1a0aL || header.readInt() != 13
                        || header.readInt() != 0x49484452 || !compatible(header.readInt(), header.readInt())) continue;
                stream.reset();
                try (var image = NativeImage.read(stream)) {
                    var face = sample(image.getWidth(), image.getHeight(), image::getPixelRGBA);
                    if (face != null) return face;
                }
            } catch (IOException | RuntimeException failure) {
                LogUtils.getLogger().warn("Could not read the moon from {}", layer.sourcePackId(), failure);
            }
        }
        return null;
    }

    private static boolean compatible(int width, int height) {
        return width >= 128 && width % 4 == 0 && width / 2 == height;
    }

    interface Pixels { int abgr(int x, int y); }

    // Phase zero occupies the top-left quarter by half. Keep the central face,
    // excluding the additive halo that the Prison already supplies.
    static float[] sample(int width, int height, Pixels pixels) {
        if (!compatible(width, height)) return null;
        float[] rgb = new float[64 * 3];
        boolean visible = false;
        for (int i = 0; i < 64; i++) {
            int x = (25 + 2 * (i % 8)) * (width / 4) / 64;
            int y = (25 + 2 * (i / 8)) * (width / 4) / 64;
            int pixel = pixels.abgr(x, y);
            float alpha = (pixel >>> 24) / 255f;
            for (int c = 0; c < 3; c++) {
                float value = ((pixel >>> (8 * c)) & 255) / 255f * alpha;
                visible |= value > 0;
                rgb[i * 3 + c] = value;
            }
        }
        return visible ? rgb : null;
    }
}
