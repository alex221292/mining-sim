package miningsim.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/** Reusable direct staging for Windows x64: ARGB ints become BGRA bytes on little endian. */
public final class OverlayStaging implements AutoCloseable {
    private final IntFunction<ByteBuffer> allocate;
    private final Consumer<ByteBuffer> free;
    private ByteBuffer bytes;
    private IntBuffer ints;

    public OverlayStaging(IntFunction<ByteBuffer> allocate, Consumer<ByteBuffer> free) {
        if (ByteOrder.nativeOrder() != ByteOrder.LITTLE_ENDIAN)
            throw new IllegalStateException("Overlay BGRA staging requires little-endian byte order");
        this.allocate = Objects.requireNonNull(allocate); this.free = Objects.requireNonNull(free);
    }
    public ByteBuffer copy(int[] argb, int count) {
        Objects.checkFromIndexSize(0, count, argb.length);
        int size = Math.multiplyExact(count, Integer.BYTES);
        if (bytes == null || bytes.capacity() < size) {
            close();
            ByteBuffer replacement = allocate.apply(size);
            if (replacement == null) throw new IllegalStateException("Overlay staging allocation failed");
            if (!replacement.isDirect() || replacement.capacity() < size) {
                free.accept(replacement);
                throw new IllegalStateException("Invalid overlay staging buffer");
            }
            bytes = replacement.order(ByteOrder.LITTLE_ENDIAN);
            ints = bytes.asIntBuffer();
        }
        ints.clear(); ints.put(argb, 0, count);
        bytes.clear(); bytes.limit(size);
        return bytes;
    }
    @Override public void close() {
        if (bytes != null) { ByteBuffer old = bytes; bytes = null; ints = null; free.accept(old); }
    }
}
