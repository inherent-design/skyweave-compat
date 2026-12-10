package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tazer.offgrid.world.Connections;
import java.util.ArrayList;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Test-only, station-bounded observations of the actual mesh model-data entrance. */
public final class ConstructionRenderWitness {
    private static String active;
    private static final ArrayList<JsonObject> rows = new ArrayList<>();
    private static final HashSet<String> keys = new HashSet<>();
    private static final ArrayList<JsonObject> fusionRows = new ArrayList<>();
    private static final HashSet<String> fusionKeys = new HashSet<>();
    private ConstructionRenderWitness() {}

    static synchronized void begin(String id) { active = id; rows.clear(); keys.clear(); fusionRows.clear(); fusionKeys.clear(); }
    static synchronized void end() { active = null; }

    public static synchronized void read(BlockAndTintGetter view, BlockPos pos, BlockState state) {
        if (active == null || view == null || pos == null || rows.size() >= 64 || pos.getY() != 83 || pos.getZ() != 0 || pos.getX() < 5 || pos.getX() > 7) return;
        String thread = Thread.currentThread().getName();
        boolean scoped = Connections.viewedAt(view, pos) != null;
        boolean source = design.inherent.skyweavecompat.rendering.GeometryScope.sampling();
        String key = view.getClass().getName() + pos + state + thread + scoped + source;
        if (!keys.add(key)) return;
        var row = new JsonObject(); row.addProperty("case", active); row.addProperty("position", pos.toShortString());
        row.addProperty("viewClass", view.getClass().getName()); row.addProperty("asking", String.valueOf(state));
        row.addProperty("thread", thread); row.addProperty("connectionViewerActive", scoped); row.addProperty("geometrySourceScope", source);
        try { row.addProperty("centerNeighbor", view.getBlockState(new BlockPos(6, 83, 0)).toString()); }
        catch (RuntimeException failure) { row.addProperty("observationError", failure.toString()); }
        var callers = new JsonArray();
        StackWalker.getInstance().walk(frames -> frames.filter(frame -> !frame.getClassName().contains("ConstructionRenderWitness"))
                .limit(9).map(frame -> frame.getClassName() + "#" + frame.getMethodName()).toList()).forEach(callers::add);
        row.add("callers", callers); rows.add(row);
    }

    static synchronized JsonArray snapshot() {
        var result = new JsonArray(); rows.forEach(row -> result.add(row.deepCopy())); return result;
    }

    public static synchronized void fusion(BlockPos pos, int x, int y, int z, BlockState state) {
        if (y != 0 || z != 0) return;
        if (active == null || pos == null || fusionRows.size() >= 96 || pos.getY() != 83 || pos.getZ() != 0
                || pos.getX() < 5 || pos.getX() > 7) return;
        String thread = Thread.currentThread().getName();
        String key = pos + ":" + x + ":" + y + ":" + z + ":" + state + ":" + thread;
        if (!fusionKeys.add(key)) return;
        var row = new JsonObject(); row.addProperty("position", pos.toShortString());
        row.addProperty("x", x); row.addProperty("y", y); row.addProperty("z", z);
        row.addProperty("state", String.valueOf(state)); row.addProperty("thread", thread);
        var callers = new JsonArray();
        StackWalker.getInstance().walk(frames -> frames.filter(frame -> !frame.getClassName().contains("ConstructionRenderWitness"))
                .limit(7).map(frame -> frame.getClassName() + "#" + frame.getMethodName()).toList()).forEach(callers::add);
        row.add("callers", callers); fusionRows.add(row);
    }

    static synchronized JsonArray fusionSnapshot() {
        var result = new JsonArray(); fusionRows.forEach(row -> result.add(row.deepCopy())); return result;
    }
}
