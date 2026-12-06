package design.inherent.skyweavecompat.client.rendering;

import com.mojang.blaze3d.vertex.VertexFormat;
import org.lwjgl.system.MemoryStack;

/** Typed view of the method supplied by Accessories' Sodium mixin. */
public interface LegacyAccessoriesVertexWriter {
    void push(MemoryStack stack, long pointer, int count, VertexFormat format);
}
