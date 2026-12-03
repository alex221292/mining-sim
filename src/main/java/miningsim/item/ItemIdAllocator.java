package miningsim.item;

/** Single-owner deterministic allocator; the final positive long is issued once. */
public final class ItemIdAllocator {
    private long next;
    public ItemIdAllocator() { this(1); }
    public ItemIdAllocator(long first) {
        if (first <= 0) throw new IllegalArgumentException("Nonpositive first ID");
        next = first;
    }
    public long allocate() {
        if (next == 0) throw new ArithmeticException("Item IDs exhausted");
        long result = next;
        next = result == Long.MAX_VALUE ? 0 : result + 1;
        return result;
    }
}
