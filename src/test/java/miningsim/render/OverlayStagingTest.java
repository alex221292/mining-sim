package miningsim.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OverlayStagingTest {
    @Test void bgraBytesPreserveArgbAndReuseOrReplaceStorage() {
        assertEquals(ByteOrder.LITTLE_ENDIAN, ByteOrder.nativeOrder(), "Windows x64 test path");
        var allocated=new ArrayList<ByteBuffer>(); var freed=new ArrayList<ByteBuffer>();
        var staging=new OverlayStaging(size -> { var b=ByteBuffer.allocateDirect(size); allocated.add(b); return b; },freed::add);
        int[] pixels={0x00123456,0x8065abef,0xff123456};
        var first=staging.copy(pixels,3);
        byte[] actual=new byte[first.remaining()]; first.duplicate().get(actual);
        assertArrayEquals(new byte[]{0x56,0x34,0x12,0, (byte)0xef,(byte)0xab,0x65,(byte)0x80, 0x56,0x34,0x12,(byte)0xff},actual);
        assertSame(first,staging.copy(new int[]{0xffaabbcc},1));
        assertEquals(4,first.remaining()); assertTrue(freed.isEmpty());
        var next=staging.copy(new int[]{1,2,3,4},4);
        assertNotSame(first,next); assertEquals(1,freed.size()); assertSame(first,freed.getFirst());
        staging.close(); staging.close(); assertEquals(2,freed.size()); assertSame(next,freed.getLast());
    }
    @Test void invalidAllocatorAndSizesAreRejected() {
        var freed=new ArrayList<ByteBuffer>();
        var staging=new OverlayStaging(ByteBuffer::allocate,freed::add);
        assertThrows(IllegalStateException.class,()->staging.copy(new int[]{1},1));
        assertEquals(1,freed.size());
        assertThrows(IndexOutOfBoundsException.class,()->staging.copy(new int[1],2));
    }
}
