package miningsim.item;

/** Single-owner deterministic allocator; the final positive long is issued once. */
public final class ItemIdAllocator {
    private long next;
    public ItemIdAllocator() { this(1); }
    public ItemIdAllocator(long first) {
        if (first <= 0) throw new IllegalArgumentException("Nonpositive first ID");
        next = first;
    }
    /** Zero represents exhaustion; a positive value is the next ID to issue. */
    public long state() { return next; }
    public static ItemIdAllocator restore(long state) {
        if (state < 0) throw new IllegalArgumentException("Invalid allocator state");
        var result = new ItemIdAllocator();
        result.next = state;
        return result;
    }
    public long allocate() {
        if (next == 0) throw new ArithmeticException("Item IDs exhausted");
        long result = next;
        next = result == Long.MAX_VALUE ? 0 : result + 1;
        return result;
    }
}
