/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;

/** Bounded passive trace for the one missing-entity interaction, never a decision. */
public final class PrisonStorageCreation {
    private static final ThreadLocal<PrisonStorageCreation> CURRENT=new ThreadLocal<>();
    private final BlockPos target;
    private final JsonArray events=new JsonArray();
    private PrisonStorageCreation(BlockPos target) { this.target=target.immutable(); }
    public static void begin(BlockPos target) { CURRENT.set(new PrisonStorageCreation(target)); }
    public static JsonArray end() {
        var current=CURRENT.get();CURRENT.remove();
        return current==null ? new JsonArray() : current.events;
    }
    public static void record(BlockPos position,String operation,String detail) {
        var current=CURRENT.get();
        if(current==null || !current.target.equals(position) || current.events.size()>=12)return;
        var row=new JsonObject();row.addProperty("operation",operation);row.addProperty("detail",detail);
        var frames=new JsonArray();
        StackWalker.getInstance().walk(stream->stream.skip(1).limit(18).toList())
                .forEach(frame->frames.add(frame.toString()));
        row.add("frames",frames);current.events.add(row);
    }
}
