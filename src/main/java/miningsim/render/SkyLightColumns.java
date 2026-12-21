package miningsim.render;

import java.util.Arrays;
import miningsim.world.World;

/** Owner-thread, bounded incremental scan of current world cells, never a world snapshot. */
public final class SkyLightColumns implements DirectSkyProof {
    public static final int CELL_BUDGET = 65_536, COLUMN_QUANTUM = 256;
    private World world;
    private int[] next = new int[0], first = new int[0];
    private long journalCursor;
    private long totalResyncs;
    private int cursor, reads, ready, updates, journalEvents, resyncs;
    private long nanos;

    public void prepare(World current, int left, int width) {
        long start = System.nanoTime();
        if (!current.columnRevisionsAvailable()) throw new IllegalStateException("Sky column tracking unavailable");
        if (left < 0 || width < 0 || left > current.width() - width) throw new IllegalArgumentException("Invalid columns");
        if (world != current) {
            world = current;
            next = new int[current.width()]; first = new int[current.width()];
            Arrays.fill(first, -2); cursor = 0;
            totalResyncs=0;
            journalCursor=current.materialJournalSequence();
            if(journalCursor<0) throw new IllegalStateException("Material journal unavailable");
        }
        reads = ready = updates = journalEvents = resyncs = 0;
        long end=current.materialJournalSequence();
        if(end<0) throw new IllegalStateException("Material journal unavailable");
        if(!current.materialJournalAvailableAfter(journalCursor)) {
            Arrays.fill(first,-2); Arrays.fill(next,0); journalCursor=end; resyncs++; totalResyncs++;
        } else while(journalCursor<end) {
            long entry=current.materialJournalEntry(++journalCursor); journalEvents++;
            if(entry==World.MATERIAL_JOURNAL_RESET) {
                Arrays.fill(first,-2); Arrays.fill(next,0); resyncs++; totalResyncs++; continue;
            }
            int index=World.materialJournalCell(entry), x=index%current.width(), y=index/current.width();
            boolean previous=ShadowMask.opaque(miningsim.world.Material.fromId(World.materialJournalPrevious(entry)));
            boolean replacement=ShadowMask.opaque(miningsim.world.Material.fromId(World.materialJournalNext(entry)));
            if(previous==replacement) continue;
            updates++;
            if(first[x]==-2) {
                if(y<next[x]) next[x]=y;
            } else if(replacement && y<first[x]) first[x]=y;
            else if(previous && y==first[x]) {
                next[x]=y+1; first[x]=next[x]==current.height()?current.height():-2;
            }
        }
        if (width > 0) {
            if (cursor < left || cursor >= left + width) cursor = left;
            int visits = 0;
            while (visits < width && reads < CELL_BUDGET) {
                int x = cursor;
                cursor = left + (cursor - left + 1) % width;
                visits++;
                int limit = Math.min(COLUMN_QUANTUM, CELL_BUDGET - reads);
                while (first[x] == -2 && limit-- > 0) {
                    int y = next[x]++;
                    reads++;
                    if (ShadowMask.opaque(current.get(x, y))) first[x] = y;
                    else if (next[x] == current.height()) first[x] = current.height();
                }
            }
            for (int x = left; x < left + width; x++) if (first[x] != -2) ready++;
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
    public int journalEvents() { return journalEvents; }
    public int resyncs() { return resyncs; }
    public long totalResyncs() { return totalResyncs; }
    public long preparationNanos() { return nanos; }
}
