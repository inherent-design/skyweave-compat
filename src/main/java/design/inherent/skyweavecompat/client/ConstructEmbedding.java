package design.inherent.skyweavecompat.client;

import dev.ryanhcode.sable.sublevel.ClientSubLevel;

/** Ownership comes from the native storage's transform consumer, not a diagnostic lookup. */
public interface ConstructEmbedding {
    ConstructEmbedding skyweave$root();
    boolean skyweave$assigned();
    ClientSubLevel skyweave$owner();
    void skyweave$owner(ClientSubLevel owner);
}
