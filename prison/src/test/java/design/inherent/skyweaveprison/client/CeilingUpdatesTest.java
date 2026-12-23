/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.client;

import java.util.*;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CeilingUpdatesTest {
    @Test void signedArrivalBeforeBacklogWithTwoOldRequestsPerBusyTick() {
        var queue = new CeilingUpdates();
        for (int i = 0; i < 128; i++) queue.add(ChunkPos.asLong(i, 60));
        for (int tick = 0; tick < 64; tick++) {
            var batch = new ArrayList<Long>();
            for (int z = -4; z <= 0; z++) for (int x = -3; x <= 1; x++) {
                queue.add(ChunkPos.asLong(x, z));
                queue.add(ChunkPos.asLong(x, z));
            }
            queue.drain(-1, -2, batch::add);
            assertEquals(8, new HashSet<>(batch).size());
            assertEquals(ChunkPos.asLong(-1, -2), batch.getFirst());
            assertEquals(ChunkPos.asLong(2 * tick, 60), batch.get(6));
            assertEquals(ChunkPos.asLong(2 * tick + 1, 60), batch.get(7));
            assertEquals(128 - 2 * (tick + 1) + 19, queue.size());
        }
    }

    @Test void viewShrinkKeepsOnlyReceivedChunksIncludingWhenShaderIsUnavailable() {
        var queue = new CeilingUpdates();
        for (int x = -8; x <= 8; x++) queue.add(ChunkPos.asLong(x, -2));
        queue.retain(key -> Math.abs(ChunkPos.getX(key)) <= 1);
        var remaining = new HashSet<Long>();
        queue.drain(0, -2, remaining::add);
        assertEquals(Set.of(ChunkPos.asLong(-1, -2), ChunkPos.asLong(0, -2), ChunkPos.asLong(1, -2)), remaining);
        assertTrue(queue.isEmpty());
    }

    @Test void distantWorkUsesRemainingBudgetAndEvictionNeverResurrectsAChunk() {
        var queue = new CeilingUpdates();
        var batch = new ArrayList<Long>();
        for (int x = 0; x < 15; x++) queue.add(ChunkPos.asLong(x, 0));
        queue.remove(ChunkPos.asLong(0, 0));
        queue.drain(0, 0, batch::add);
        assertEquals(8, batch.size());
        assertFalse(batch.contains(ChunkPos.asLong(0, 0)));
        queue.drain(-1_000, 800, batch::add);
        assertEquals(14, new HashSet<>(batch).size());
        assertTrue(queue.isEmpty());
        queue.add(0L);
        queue.clear();
        queue.drain(0, 0, key -> fail("Old level revisited"));
    }
}
