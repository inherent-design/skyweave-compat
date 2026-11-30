package design.inherent.skyweavecompat.client.flashback;

import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** One writer-thread action. Incomplete encoding never enters the committed buffer. */
public final class RecordingActionBuffer implements AutoCloseable {
    private final RegistryFriendlyByteBuf committed;
    private final RegistryFriendlyByteBuf staged;
    private final int start;
    private boolean closed;

    public RecordingActionBuffer(RegistryFriendlyByteBuf committed) {
        this.committed = java.util.Objects.requireNonNull(committed);
        start = committed.writerIndex();
        staged = new RegistryFriendlyByteBuf(Unpooled.buffer(), committed.registryAccess());
    }

    public RegistryFriendlyByteBuf committedBuffer() { return committed; }
    public RegistryFriendlyByteBuf buffer() {
        if (closed) throw new IllegalStateException("Recording action buffer is closed");
        return staged;
    }

    public void commit() {
        if (closed) throw new IllegalStateException("Recording action buffer is closed");
        if (committed.writerIndex() != start) {
            close();
            throw new IllegalStateException("Committed recording buffer changed during action encoding");
        }
        try {
            committed.writeBytes(staged, 0, staged.writerIndex());
        } catch (RuntimeException | Error failure) {
            try { committed.writerIndex(start); }
            catch (RuntimeException | Error cleanup) { failure.addSuppressed(cleanup); }
            try { close(); }
            catch (RuntimeException | Error cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
        close();
    }

    @Override public void close() {
        if (!closed) {
            closed = true;
            staged.release();
        }
    }
}
