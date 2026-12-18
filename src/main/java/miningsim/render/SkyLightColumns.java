package miningsim.render;

import java.util.Arrays;
import miningsim.world.World;

/** Owner-thread, bounded incremental scan of current world cells, never a world snapshot. */
public final class SkyLightColumns {
    public static final int CELL_BUDGET = 65_536, COLUMN_QUANTUM = 256;
    private World world;
    private long[] revisions = new long[0];
    private int[] next = new int[0], first = new int[0];
    private int cursor, reads, ready, updates;
    private long nanos;

    public void prepare(World current, int left, int width) {
        long start = System.nanoTime();
        if (!current.columnRevisionsAvailable()) throw new IllegalStateException("Sky column tracking unavailable");
        if (left < 0 || width < 0 || left > current.width() - width) throw new IllegalArgumentException("Invalid columns");
        if (world != current) {
            world = current;
            revisions = new long[current.width()]; Arrays.fill(revisions, -1);
            next = new int[current.width()]; first = new int[current.width()];
            Arrays.fill(first, -2); cursor = 0;
        }
        reads = ready = updates = 0;
        if (width > 0) {
            if (cursor < left || cursor >= left + width) cursor = left;
            int visits = 0;
            while (visits < width && reads < CELL_BUDGET) {
                int x = cursor;
                cursor = left + (cursor - left + 1) % width;
                visits++;
                long version = current.columnRevision(x);
                if (revisions[x] != version) {
                    revisions[x] = version; next[x] = 0; first[x] = -2; updates++;
                }
                int limit = Math.min(COLUMN_QUANTUM, CELL_BUDGET - reads);
                while (first[x] == -2 && limit-- > 0) {
                    int y = next[x]++;
                    reads++;
                    if (ShadowMask.opaque(current.get(x, y))) first[x] = y;
                    else if (next[x] == current.height()) first[x] = current.height();
                }
            }
            for (int x = left; x < left + width; x++) {
                if (revisions[x] != current.columnRevision(x)) {
                    revisions[x] = -1; first[x] = -2;
                }
                if (first[x] != -2) ready++;
            }
        }
        nanos = System.nanoTime() - start;
    }
    public boolean ready(int x) { return first[x] != -2; }
    public int firstOpaque(int x) {
        if (!ready(x)) throw new IllegalStateException("Sky column not ready");
        return first[x];
    }
    public int reads() { return reads; }
    public int readyCount() { return ready; }
    public int updates() { return updates; }
    public long preparationNanos() { return nanos; }
}
