package design.inherent.skyweavecompat.dh;

/** Atomic identity handoff on the pinned native wrapper; no foreign wrapper fallback. */
public interface LevelBinding {
    boolean skyweave$compareAndSetLevel(Object expected, Object replacement);
    InitializationAdmission skyweave$initializationAdmission();
}
