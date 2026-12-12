/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Only the native inactive-render preview UUID may differ from a freshly issued camera. */
public final class ExposureCameraReadiness {
    private static final String ID = "exposure:camera_id";
    private ExposureCameraReadiness() {}
    public static boolean matches(Tag client, Tag issued) {
        if (!(client instanceof CompoundTag actual) || !(issued instanceof CompoundTag declared)
                || !actual.getString("id").equals("exposure:camera") || !declared.getString("id").equals("exposure:camera")) return false;
        var copy = actual.copy();
        if (copy.contains("components")) {
            if (!copy.contains("components", Tag.TAG_COMPOUND)) return false;
            var components = copy.getCompound("components");
            if (components.contains(ID)) {
                if (!components.contains(ID, Tag.TAG_INT_ARRAY) || components.getIntArray(ID).length != 4) return false;
                components.remove(ID);
                if (components.isEmpty()) copy.remove("components");
            }
        }
        return copy.equals(declared);
    }
    /** Exact native closed-camera envelope for retiring the interrupted, unpaid input fixture. */
    public static boolean matchesClosedInputFixture(Tag returned, Tag issued) {
        if (!(returned instanceof CompoundTag actual) || !(issued instanceof CompoundTag declared)
                || !actual.getString("id").equals("exposure:camera") || !declared.getString("id").equals("exposure:camera")
                || !actual.contains("components", Tag.TAG_COMPOUND)) return false;
        var copy = actual.copy(); var fields = copy.getCompound("components");
        if (!fields.getAllKeys().equals(java.util.Set.of(ID, "!exposure:camera_active"))
                || !fields.contains(ID, Tag.TAG_INT_ARRAY) || fields.getIntArray(ID).length != 4
                || !fields.contains("!exposure:camera_active", Tag.TAG_COMPOUND)
                || !fields.getCompound("!exposure:camera_active").isEmpty()) return false;
        copy.remove("components");
        return copy.equals(declared);
    }
    public static boolean matchesActivation(Tag returned, Tag issued) {
        if (!(returned instanceof CompoundTag actual) || !(issued instanceof CompoundTag declared)
                || !actual.getString("id").equals("exposure:camera") || !declared.getString("id").equals("exposure:camera")
                || !actual.contains("components", Tag.TAG_COMPOUND)) return false;
        var copy = actual.copy(); var fields = copy.getCompound("components");
        if (!fields.contains(ID, Tag.TAG_INT_ARRAY) || fields.getIntArray(ID).length != 4
                || !fields.contains("exposure:camera_active", Tag.TAG_BYTE) || fields.getByte("exposure:camera_active") != 1) return false;
        fields.remove(ID); fields.remove("exposure:camera_active");
        if (fields.isEmpty()) copy.remove("components");
        return copy.equals(declared);
    }
}
