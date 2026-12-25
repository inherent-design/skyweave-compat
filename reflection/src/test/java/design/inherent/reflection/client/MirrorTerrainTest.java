/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import design.inherent.reflection.mixin.MirrorTerrainMixin;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static org.junit.jupiter.api.Assertions.*;

class MirrorTerrainTest {
    @Test void reflectedDrawsStartEmptyAndLeavePlayerCommandsAlone() throws Exception {
        var renderer = new MirrorTerrainMixin() {};
        var select = MirrorTerrainMixin.class.getDeclaredMethod("reflection$terrain", MultiDrawBatch.class);
        var release = MirrorTerrainMixin.class.getDeclaredMethod("reflection$delete", CallbackInfo.class);
        select.setAccessible(true);
        release.setAccessible(true);
        var player = new MultiDrawBatch(4);
        try {
            player.isFilled = true;
            player.size = 2;
            assertSame(player, select.invoke(renderer, player));
            MirrorScope.enter();
            var scratch = (MultiDrawBatch) select.invoke(renderer, player);
            assertNotSame(player, scratch);
            for (int i = 0; i < 16; i++) {
                assertSame(scratch, select.invoke(renderer, player));
                assertFalse(scratch.isFilled);
                assertEquals(0, scratch.size);
                scratch.size = 1;
                scratch.isFilled = true;
            }
            MirrorScope.clear();
            assertSame(player, select.invoke(renderer, player));
            assertTrue(player.isFilled);
            assertEquals(2, player.size);
        } finally {
            MirrorScope.clear();
            player.delete();
            release.invoke(renderer, (Object) null);
            release.invoke(renderer, (Object) null);
        }
    }
}
