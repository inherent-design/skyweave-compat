package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3d;

/** Bounded read-only evidence from the original physics callback, never a callback driver. */
public final class ConstructionCollisionWitness {
    private record Active(ServerLevel world, BlockPos floor, UUID fixtureBody) {}
    private static Active active;
    private static final ArrayList<JsonObject> rows = new ArrayList<>();
    private static boolean overflow;
    static synchronized void begin(ServerLevel level, BlockPos floor, UUID id) {
        if (active != null) throw new IllegalStateException("A collision witness already owns a fixture");
        rows.clear(); overflow = false; active = new Active(level, floor.immutable(), id);
    }
    public static synchronized void observed(Object callback, BlockPos own, BlockPos other, Vector3d point, double velocity) {
        if (active == null || own == null || !own.equals(active.floor()) || !Double.isFinite(velocity) || Math.abs(velocity) < 4) return;
        if (rows.size() >= 32) { overflow = true; return; }
        var system = dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem.getCurrentlySteppingSystem();
        var o = new JsonObject(); o.addProperty("callback", callback.getClass().getName());
        o.addProperty("floor", own.toShortString()); o.addProperty("otherNativeBlockPosition", other == null ? "unavailable" : other.toShortString());
        o.addProperty("nativeSteppingWorldMatches", system != null && system.getLevel() == active.world());
        o.addProperty("nativeImpactVelocity", velocity); o.addProperty("nativeContactPoint", String.valueOf(point));
        o.addProperty("fixtureBody", active.fixtureBody().toString());
        o.addProperty("bodyJoin", "sole owned sublevel; original callback reports block positions, not a body UUID"); rows.add(o);
    }
    static synchronized JsonArray snapshot() {
        if (overflow) throw new IllegalStateException("Native collision witness exceeded32 events");
        var result = new JsonArray(); rows.forEach(x -> result.add(x.deepCopy())); return result;
    }
    static synchronized void finish() { active = null; rows.clear(); }
    private ConstructionCollisionWitness() {}
}
