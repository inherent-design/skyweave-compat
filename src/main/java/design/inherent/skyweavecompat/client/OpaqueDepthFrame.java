package design.inherent.skyweavecompat.client;

/** Render-thread state: an opaque pass must precede the translucent pass in this pipeline/frame. */
public final class OpaqueDepthFrame {
    private Object owner;
    private Object definition;
    private int frame = -1;
    private boolean snapshot;
    public void opaque(Object pipeline, int current) { opaque(pipeline, current, null); }
    public void opaque(Object pipeline, int current, Object definition) { owner = pipeline; frame = current; this.definition = definition; snapshot = false; }
    public void translucent(Object pipeline, int current) { translucent(pipeline, current, null); }
    public void translucent(Object pipeline, int current, Object definition) {
        if (valid(pipeline, current) && this.definition == definition) snapshot = true;
        else if (valid(pipeline, current)) clear(pipeline);
    }
    public boolean valid(Object pipeline, int current) { return pipeline != null && owner == pipeline && frame == current; }
    public boolean snapshot() { return snapshot; }
    public void clear(Object pipeline) { if (owner == pipeline) { owner = null; definition = null; frame = -1; snapshot = false; } }
}
