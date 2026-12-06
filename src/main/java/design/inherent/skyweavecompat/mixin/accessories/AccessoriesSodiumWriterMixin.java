package design.inherent.skyweavecompat.mixin.accessories;

import com.mojang.blaze3d.vertex.VertexFormat;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Mixin;
import design.inherent.skyweavecompat.client.rendering.LegacyAccessoriesVertexWriter;
import org.spongepowered.asm.mixin.Unique;

/** Apply after Accessories adds its original position collector; keep its implementation intact. */
@Mixin(targets = "io.wispforest.accessories.client.MPOATVConstructingVertexConsumer", remap = false, priority = 900)
abstract class AccessoriesSodiumWriterMixin implements LegacyAccessoriesVertexWriter {

    @Unique
    public void sodium$push(MemoryStack stack, long pointer, int count, VertexFormat format) {
        ((LegacyAccessoriesVertexWriter) this).push(stack, pointer, count, format);
    }
}
