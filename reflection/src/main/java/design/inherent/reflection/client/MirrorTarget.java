/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import org.lwjgl.system.MemoryStack;
import static org.lwjgl.opengl.GL30C.*;

/** Clear only the private single-color Veil target, even inside a masked or clipped pass. */
final class MirrorTarget {
    private MirrorTarget() {}

    static void clear(int framebuffer) {
        int previous = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        boolean depth = glGetBoolean(GL_DEPTH_WRITEMASK);
        try (var stack = MemoryStack.stackPush()) {
            var mask = stack.malloc(4);
            glGetBooleani_v(GL_COLOR_WRITEMASK, 0, mask);
            boolean masked = mask.get(0)==0 || mask.get(1)==0 || mask.get(2)==0 || mask.get(3)==0;
            // Raw state is scoped here. Do not touch the game's cached state,
            // read framebuffer, viewport, other draw buffers, or clear values.
            try {
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
                if (scissor) glDisable(GL_SCISSOR_TEST);
                if (!depth) glDepthMask(true);
                if (masked) glColorMaski(0, true, true, true, true);
                glClearBufferfv(GL_COLOR, 0, stack.floats(0, 0, 0, 0));
                glClearBufferfv(GL_DEPTH, 0, stack.floats(1));
            } finally {
                if (masked) glColorMaski(0, mask.get(0)!=0, mask.get(1)!=0, mask.get(2)!=0, mask.get(3)!=0);
                if (!depth) glDepthMask(false);
                if (scissor) glEnable(GL_SCISSOR_TEST);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, previous);
            }
        }
    }
}
