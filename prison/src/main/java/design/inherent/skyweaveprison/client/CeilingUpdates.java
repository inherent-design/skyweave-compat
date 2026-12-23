/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.client;

import java.util.LinkedHashSet;
import java.util.function.LongConsumer;
import java.util.function.LongPredicate;
import net.minecraft.world.level.ChunkPos;

/** Favor the local court after an arrival. Reserve two slots per tick for
 * old requests so continuous movement cannot starve a distant ceiling. */
final class CeilingUpdates {
    private static final int BUDGET = 8;
    private final LinkedHashSet<Long> pending = new LinkedHashSet<>();

    void add(long key) { pending.add(key); }
    void remove(long key) { pending.remove(key); }
    void clear() { pending.clear(); }
    void retain(LongPredicate loaded) { pending.removeIf(key -> !loaded.test(key)); }
    boolean isEmpty() { return pending.isEmpty(); }
    int size() { return pending.size(); }

    void drain(int x, int z, LongConsumer process) {
        int left = BUDGET;
        for (int r = 0; r <= 2 && left > 2 && !pending.isEmpty(); r++) {
            for (int dz = -r; dz <= r && left > 2; dz++) {
                for (int dx = -r; dx <= r && left > 2; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    long key = ChunkPos.asLong(x + dx, z + dz);
                    if (pending.remove(key)) {
                        left--;
                        process.accept(key);
                    }
                }
            }
        }
        while (left-- > 0 && !pending.isEmpty()) process.accept(pending.removeFirst());
    }
}
