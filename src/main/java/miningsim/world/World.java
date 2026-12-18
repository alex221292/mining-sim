package miningsim.world;

import java.util.Arrays;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import miningsim.fragment.FragmentRegistry;
import miningsim.physics.RigidBodyOccupancyIndex;
import miningsim.physics.RigidBodySystem;
import miningsim.resource.OreComposition;

public final class World {
    private static final Object SETTLING_PUBLICATION_TOKEN=new Object();
    private static final Object REACTIVATION_PUBLICATION_TOKEN=new Object();
    /** Identity test for the unexposed token used only inside commitSettling. */
    public static boolean isSettlingPublicationToken(Object token) { return token==SETTLING_PUBLICATION_TOKEN; }
    public static boolean isReactivationPublicationToken(Object token) { return token==REACTIVATION_PUBLICATION_TOKEN; }
    public enum Mode { LEGACY, BEDROCK_ENABLED }
    public enum Mutation { CHANGED, NO_OP, REJECTED }
    public enum BatchResult { CHANGED, NO_OP, REJECTED }
    public record CellChange(int x, int y, Material expected, Material replacement) { }
    /** Synchronous single consumer; callbacks must not mutate this world or throw. */
    public interface ChangeSink {
        void changed(int x, int y, byte previous, byte next);
        void invalidated();
        /** Called once after a complete batch; default maintains compatibility with existing sinks. */
        default void changedBatch(List<CellChange> changes) {
            for (CellChange c : changes) changed(c.x(), c.y(), c.expected().id(), c.replacement().id());
        }
        default boolean allowBatch() { return true; }
        /** Refuse replacing the sole owner while it contains unrecoverable metadata. */
        default boolean allowDetach() { return true; }
    }
    public static final int ACTIVITY_TILE_SIZE = 32;
    public static final int CHUNK_SIZE = Chunk.SIZE;
    private static final int CHUNK_SHIFT = 6, CHUNK_MASK = CHUNK_SIZE - 1;
    private final int width, height;
    private final int chunkColumns;
    private final Chunk[] chunks;
    private final int tileColumns, tileRows;
    private final boolean[] changedTiles;
    private boolean trackActivity;
    private final Mode mode;
    private ChangeSink changeSink;
    private long mutationRevision;
    private static final int MAX_TRACKED_COLUMNS = 4096;
    private final long[] columnRevisions;
    private long clearedColumnRevision;
    /**
     * Bounded, allocation-free owner-thread material journal. It is not a listener and carries no
     * material interpretation. Writes in a transaction precede its existing callbacks; consumers
     * cannot observe partial publication on the owner thread. Constructor/ore-only writes are not
     * journaled. A reset marker or an unavailable cursor requires a fresh snapshot. The ring may
     * overwrite unread records; saturation disables the journal without rejecting world mutations.
     */
    public static final int MAX_MATERIAL_JOURNAL = 131_072;
    public static final long MATERIAL_JOURNAL_RESET = -1L;
    private final long[] materialJournal;
    private long materialJournalSequence;
    private boolean materialJournalExhausted;
    // Coupled rigid bodies collide only with STONE, WOOD and immutable BEDROCK.
    // Cellular motion must not wake the whole sleeping rigid-body system.
    private long rigidTerrainRevision;

    public World(int width, int height) {
        this(width, height, Mode.LEGACY);
    }
    public World(int width, int height, Mode mode) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Dimensions must be positive");
        this.mode = Objects.requireNonNull(mode);
        this.width = width;
        this.height = height;
        int cellCount=Math.multiplyExact(width, height);
        columnRevisions = width <= MAX_TRACKED_COLUMNS ? new long[width] : null;
        int journalSize=1024;
        long desired=Math.min(MAX_MATERIAL_JOURNAL,Math.max(1024L,(long)cellCount*2));
        while(journalSize<desired) journalSize<<=1;
        long[] journalStorage=null;
        if(columnRevisions!=null) {
            try { journalStorage=new long[journalSize]; }
            catch(OutOfMemoryError failure) { /* World remains usable; journal consumers fall back. */ }
        }
        materialJournal=journalStorage;
        chunkColumns = (width - 1) / CHUNK_SIZE + 1;
        int chunkRows = (height - 1) / CHUNK_SIZE + 1;
        chunks = new Chunk[Math.multiplyExact(chunkColumns, chunkRows)];
        for (int i = 0; i < chunks.length; i++) chunks[i] = new Chunk();
        tileColumns = (width - 1) / ACTIVITY_TILE_SIZE + 1;
        tileRows = (height - 1) / ACTIVITY_TILE_SIZE + 1;
        changedTiles = new boolean[tileColumns * tileRows];
        Arrays.fill(changedTiles, true);
        if (mode == Mode.BEDROCK_ENABLED) {
            for (int x = 0; x < width; x++) {
                chunkAt(x, height - 1).cells[((height - 1 & CHUNK_MASK) << CHUNK_SHIFT) | (x & CHUNK_MASK)] = Material.BEDROCK.id();
            }
        }
    }

    public Mode mode() { return mode; }
    /** Replacing or attaching a consumer requires it to rebuild from the current world. */
    public void setChangeSink(ChangeSink sink) {
        if(changeSink!=null && !changeSink.allowDetach())
            throw new IllegalStateException("Cannot replace or invalidate owner with live settled metadata");
        changeSink = sink; if (sink != null) sink.invalidated();
    }
    public boolean hasChangeSink(ChangeSink sink) { return sink != null && changeSink == sink; }
    public boolean hasChangeSink() { return changeSink != null; }
    public int width() { return width; }
    public int height() { return height; }
    /** Single-owner mutation token; does not install or replace the structural change sink. */
    public long mutationRevision() { return mutationRevision; }
    /** Material-change token, independent of the structural sink; owner-thread only. */
    public boolean columnRevisionsAvailable() { return columnRevisions != null; }
    public long columnRevision(int x) {
        if (columnRevisions == null) throw new IllegalStateException("Column tracking unavailable");
        if (x < 0 || x >= width) throw new IndexOutOfBoundsException(x);
        return Math.max(clearedColumnRevision, columnRevisions[x]);
    }
    private void changedColumn(int x, long revision) {
        if (columnRevisions != null) columnRevisions[x] = revision;
    }
    /** -1 means unavailable/exhausted. Each consumer maintains its own cursor. */
    public long materialJournalSequence() { return materialJournal==null || materialJournalExhausted ? -1 : materialJournalSequence; }
    public int materialJournalCapacity() { return materialJournal==null?0:materialJournal.length; }
    public boolean materialJournalAvailableAfter(long cursor) {
        long end=materialJournalSequence();
        return end>=0 && cursor>=0 && cursor<=end && cursor>=Math.max(0,end-materialJournal.length);
    }
    /** Sequence is one-based; packed data is cell index, previous ID, next ID, or RESET. */
    public long materialJournalEntry(long sequence) {
        if (sequence<=0 || !materialJournalAvailableAfter(sequence-1) || sequence>materialJournalSequence)
            throw new IllegalArgumentException("Material journal sequence unavailable");
        return materialJournal[(int)((sequence-1)&(materialJournal.length-1))];
    }
    public static int materialJournalCell(long entry) { return (int)(entry>>>16); }
    public static byte materialJournalPrevious(long entry) { return (byte)(entry>>>8); }
    public static byte materialJournalNext(long entry) { return (byte)entry; }
    private void journal(long entry) {
        if(materialJournal==null || materialJournalExhausted) return;
        if(materialJournalSequence==Long.MAX_VALUE) { materialJournalExhausted=true; return; }
        materialJournal[(int)(materialJournalSequence&(materialJournal.length-1))]=entry;
        materialJournalSequence++;
    }
    private void journalCell(int x,int y,byte previous,byte next) {
        if(previous!=next) journal(((long)(y*width+x)<<16)|((long)Byte.toUnsignedInt(previous)<<8)|Byte.toUnsignedInt(next));
    }
    /** Changes when coupled rigid-body obstacle geometry or material may change. */
    public long rigidTerrainRevision() { return rigidTerrainRevision; }
    private static boolean rigidTerrain(Material material) {
        return material==Material.STONE || material==Material.WOOD || material==Material.BEDROCK;
    }
    public boolean contains(int x, int y) { return x >= 0 && x < width && y >= 0 && y < height; }
    private Chunk chunkAt(int x, int y) {
        if (!contains(x, y)) throw new IndexOutOfBoundsException(x + ", " + y);
        // Bounds checking guarantees nonnegative coordinates for this power-of-two mapping.
        return chunks[(y >>> CHUNK_SHIFT) * chunkColumns + (x >>> CHUNK_SHIFT)];
    }
    public Material get(int x, int y) { return Material.fromId(chunkAt(x, y).cells[((y & CHUNK_MASK) << CHUNK_SHIFT) | (x & CHUNK_MASK)]); }
    public OreComposition gritOre(int x, int y) {
        Chunk chunk = chunkAt(x, y);
        return chunk.ore(((y & CHUNK_MASK) << CHUNK_SHIFT) | (x & CHUNK_MASK));
    }
    /** Set the immutable composition of an existing grit cell. */
    public void setGritOre(int x, int y, OreComposition ore) {
        Objects.requireNonNull(ore);
        Chunk chunk = chunkAt(x, y);
        int index = ((y & CHUNK_MASK) << CHUNK_SHIFT) | (x & CHUNK_MASK);
        if (!Material.fromId(chunk.cells[index]).isGrit()) throw new IllegalArgumentException("Not grit");
        if (chunk.ore(index).equals(ore)) return;
        long nextRevision = Math.incrementExact(mutationRevision);
        chunk.putOre(index, ore);
        mutationRevision = nextRevision;
    }
    /** Fixed-block owner transaction. Every expected cell and composition is validated before publication. */
    public record MaterialTransfer(int x,int y,Material expected,OreComposition expectedOre,Material replacement,OreComposition replacementOre) { }
    /** Publish one granular cell into AIR without an observer; ore allocation precedes publication. */
    public boolean putCollectedGranular(int x, int y, Material material, OreComposition ore) {
        if (hasChangeSink() || !contains(x,y) || material == null || ore == null
                || !(material == Material.SAND || material == Material.SOIL || material == Material.GRAVEL || material.isGrit())
                || !material.isGrit() && !ore.components().isEmpty() || get(x,y) != Material.AIR
                || !gritOre(x,y).equals(OreComposition.EMPTY) || mutationRevision == Long.MAX_VALUE) return false;
        Chunk chunk = chunkAt(x,y);
        int index = ((y & CHUNK_MASK) << CHUNK_SHIFT) | (x & CHUNK_MASK);
        if (!ore.components().isEmpty() && chunk.ores == null) chunk.ores = new OreComposition[Chunk.SIZE * Chunk.SIZE];
        chunk.putOre(index,ore);
        chunk.cells[index] = material.id();
        journalCell(x,y,Material.AIR.id(),material.id());
        mutationRevision++;
        changedColumn(x, mutationRevision);
        if (trackActivity) changedTiles[(y / ACTIVITY_TILE_SIZE) * tileColumns + x / ACTIVITY_TILE_SIZE] = true;
        return true;
    }
    public boolean commitFixedBlockTransfer(List<MaterialTransfer> transfers) {
        if (hasChangeSink() || transfers.isEmpty()) return false;
        var seen = new java.util.HashSet<Long>();
        for (var t : transfers) {
            if (t == null || t.expected()==null || t.replacement()==null || t.expectedOre()==null || t.replacementOre()==null
                    || !contains(t.x(),t.y()) || !seen.add((long)t.y()*width+t.x())
                    || get(t.x(),t.y())!=t.expected() || !gritOre(t.x(),t.y()).equals(t.expectedOre())
                    || t.expected()==Material.BEDROCK || t.replacement()==Material.BEDROCK
                    || !t.replacement().isGrit() && !t.replacementOre().components().isEmpty()) return false;
        }
        long next=Math.incrementExact(mutationRevision);
        long terrain=Math.incrementExact(rigidTerrainRevision);
        for (var t : transfers) if (!t.replacementOre().components().isEmpty()) {
            var chunk=chunkAt(t.x(),t.y());
            if (chunk.ores==null) chunk.ores=new OreComposition[Chunk.SIZE*Chunk.SIZE];
        }
        for (var t : transfers) {
            var chunk=chunkAt(t.x(),t.y());
            int index=((t.y() & CHUNK_MASK)<<CHUNK_SHIFT)|(t.x() & CHUNK_MASK);
            boolean old=chunk.ores!=null && chunk.ores[index]!=null;
            boolean present=!t.replacementOre().components().isEmpty();
            if (chunk.ores!=null) chunk.ores[index]=present?t.replacementOre():null;
            if (old!=present) chunk.oreCount+=present?1:-1;
            chunk.cells[index]=t.replacement().id();
            journalCell(t.x(),t.y(),t.expected().id(),t.replacement().id());
            changedColumn(t.x(), next);
            if (trackActivity) changedTiles[(t.y()/ACTIVITY_TILE_SIZE)*tileColumns+t.x()/ACTIVITY_TILE_SIZE]=true;
        }
        for (var t : transfers) { var chunk=chunkAt(t.x(),t.y()); if (chunk.oreCount==0) chunk.ores=null; }
        mutationRevision=next; rigidTerrainRevision=terrain;
        return true;
    }
    /** Fixed-block transfer, restricted to worlds without observers and a validated square. */
    public boolean convertFixedRockToGrit(int x, int y, int size, Material rock, Material grit, OreComposition ore) {
        Objects.requireNonNull(ore);
        if (hasChangeSink() || rock == null || grit == null || !rock.isFixedRock() || !grit.isGrit()
                || !rock.rockSubstance().equals(grit.rockSubstance()) || (size != 4 && size != 8)
                || x < 0 || y < 0 || x > width-size || y > height-size) return false;
        for (int dy=0; dy<size; dy++) for (int dx=0; dx<size; dx++)
            if (get(x+dx,y+dy)!=rock) return false;
        long next = Math.incrementExact(mutationRevision);
        long terrain = rigidTerrain(rock) ? Math.incrementExact(rigidTerrainRevision) : rigidTerrainRevision;
        // Allocate every required chunk array before publishing any cell changes.
        if (!ore.components().isEmpty()) for (int dy=0; dy<size; dy++) for (int dx=0; dx<size; dx++) {
            Chunk chunk=chunkAt(x+dx,y+dy);
            if (chunk.ores==null) chunk.ores=new OreComposition[Chunk.SIZE*Chunk.SIZE];
        }
        for (int dy=0; dy<size; dy++) for (int dx=0; dx<size; dx++) {
            int cx=x+dx, cy=y+dy;
            Chunk chunk=chunkAt(cx,cy);
            int index=((cy & CHUNK_MASK)<<CHUNK_SHIFT)|(cx & CHUNK_MASK);
            chunk.cells[index]=grit.id();
            journalCell(cx,cy,rock.id(),grit.id());
            changedColumn(cx, next);
            chunk.putOre(index,ore);
            if (trackActivity) changedTiles[(cy / ACTIVITY_TILE_SIZE)*tileColumns+cx / ACTIVITY_TILE_SIZE]=true;
        }
        mutationRevision=next; rigidTerrainRevision=terrain;
        return true;
    }
    /** Swap two non-bedrock cells, including their compositions, before notifying observers. */
    public void swapCells(int x, int y, int nx, int ny) {
        Chunk a = chunkAt(x, y), b = chunkAt(nx, ny);
        int ai = ((y & CHUNK_MASK) << CHUNK_SHIFT) | (x & CHUNK_MASK);
        int bi = ((ny & CHUNK_MASK) << CHUNK_SHIFT) | (nx & CHUNK_MASK);
        byte av = a.cells[ai], bv = b.cells[bi];
        if (av == Material.BEDROCK.id() || bv == Material.BEDROCK.id()) throw new IllegalArgumentException("Cannot swap bedrock");
        if (x == nx && y == ny) return;
        OreComposition ao = a.ore(ai), bo = b.ore(bi);
        long next = Math.addExact(mutationRevision, 2);
        boolean rigid = rigidTerrain(Material.fromId(av)) || rigidTerrain(Material.fromId(bv));
        long terrain = rigid ? Math.addExact(rigidTerrainRevision, 2) : rigidTerrainRevision;
        // Allocate before publication; do not drop empty arrays until both cells are written.
        if (!bo.components().isEmpty() && a.ores == null) a.ores = new OreComposition[Chunk.SIZE * Chunk.SIZE];
        if (!ao.components().isEmpty() && b.ores == null) b.ores = new OreComposition[Chunk.SIZE * Chunk.SIZE];
        if (a.ores != null) a.ores[ai] = bo.components().isEmpty() ? null : bo;
        if (b.ores != null) b.ores[bi] = ao.components().isEmpty() ? null : ao;
        if (a != b) {
            int delta = (bo.components().isEmpty() ? 0 : 1) - (ao.components().isEmpty() ? 0 : 1);
            a.oreCount += delta; b.oreCount -= delta;
            if (a.oreCount == 0) a.ores = null;
            if (b.oreCount == 0) b.ores = null;
        }
        a.cells[ai] = bv; b.cells[bi] = av;
        journalCell(x,y,av,bv); journalCell(nx,ny,bv,av);
        changedColumn(x, next); changedColumn(nx, next);
        mutationRevision = next; rigidTerrainRevision = terrain;
        if (trackActivity) {
            changedTiles[(y / ACTIVITY_TILE_SIZE) * tileColumns + x / ACTIVITY_TILE_SIZE] = true;
            changedTiles[(ny / ACTIVITY_TILE_SIZE) * tileColumns + nx / ACTIVITY_TILE_SIZE] = true;
        }
        if (changeSink != null) { changeSink.changed(nx, ny, bv, av); changeSink.changed(x, y, av, bv); }
    }
    /** Reusable live read view of one bounded row segment; not a snapshot. */
    public final class RowSegment {
        private byte[] rowCells;
        private int rowOffset, start, end;

        public void bind(int y, int x) {
            Chunk chunk = chunkAt(x, y);
            rowCells = chunk.cells;
            rowOffset = (y & CHUNK_MASK) << CHUNK_SHIFT;
            start = (x >>> CHUNK_SHIFT) << CHUNK_SHIFT;
            end = Math.min(width, start + CHUNK_SIZE);
        }
        public Material get(int x) {
            if (x < start || x >= end || rowCells == null) throw new IndexOutOfBoundsException("x=" + x);
            return Material.fromId(rowCells[rowOffset + (x & CHUNK_MASK)]);
        }
    }
    public RowSegment newRowSegment() { return new RowSegment(); }
    public Mutation set(int x, int y, Material material) {
        Chunk chunk = chunkAt(x, y);
        byte id = Objects.requireNonNull(material).id();
        int localIndex = ((y & CHUNK_MASK) << CHUNK_SHIFT) | (x & CHUNK_MASK);
        byte previous = chunk.cells[localIndex];
        if (previous == id) return Mutation.NO_OP;
        if (material == Material.BEDROCK || previous == Material.BEDROCK.id()) return Mutation.REJECTED;
        long nextRevision = Math.addExact(mutationRevision, 1);
        boolean rigidChange=rigidTerrain(Material.fromId(previous)) || rigidTerrain(material);
        long nextRigidRevision=rigidChange?Math.addExact(rigidTerrainRevision,1):rigidTerrainRevision;
        chunk.cells[localIndex] = id;
        journalCell(x,y,previous,id);
        changedColumn(x, nextRevision);
        chunk.putOre(localIndex, OreComposition.EMPTY);
        mutationRevision = nextRevision;
        rigidTerrainRevision=nextRigidRevision;
        if (trackActivity) changedTiles[(y / ACTIVITY_TILE_SIZE) * tileColumns + x / ACTIVITY_TILE_SIZE] = true;
        if (changeSink != null) changeSink.changed(x, y, previous, id);
        return Mutation.CHANGED;
    }
    /** Single-owner operation: validate completely, then publish one immutable batch. */
    public BatchResult replaceAllIfMatches(List<CellChange> changes) {
        return replaceAllIfMatches(changes,null);
    }
    /** Extraction-only ownership transfer. The prepared registry state is published before observers are notified. */
    public BatchResult replaceAllIfMatches(List<CellChange> changes, FragmentRegistry.Prepared prepared) {
        return replaceAllIfMatches(changes,prepared,null);
    }
    /** Single-owner coupled commit: publish preallocated occupancy before the post-commit callback. */
    public BatchResult replaceAllAndPublishOccupancy(List<CellChange> changes, RigidBodyOccupancyIndex.Prepared occupancy) {
        return replaceAllIfMatches(changes,null,Objects.requireNonNull(occupancy));
    }
    /** Narrow single-owner transfer: old state is visible during veto; no callbacks occur during publication. */
    public BatchResult commitSettling(miningsim.physics.SettlingCommit.Prepared prepared) {
        Objects.requireNonNull(prepared);
        if(changeSink!=null && !changeSink.allowBatch()) return BatchResult.REJECTED;
        if(!prepared.owns(this) || !prepared.valid()) return BatchResult.REJECTED;
        var changes=prepared.changes();
        if(changes.isEmpty()) return BatchResult.REJECTED;
        CellChange previous=null;
        for(var change:changes) {
            if(change.expected()!=Material.AIR || change.replacement()!=Material.STONE || !contains(change.x(),change.y())
                    || get(change.x(),change.y())!=Material.AIR || previous!=null &&
                    (change.y()<previous.y() || change.y()==previous.y() && change.x()<=previous.x())) return BatchResult.REJECTED;
            previous=change;
        }
        long nextRevision=Math.incrementExact(mutationRevision),nextTerrain=Math.incrementExact(rigidTerrainRevision);
        for(var change:changes) {
            Chunk chunk=chunkAt(change.x(),change.y());
            chunk.cells[((change.y() & CHUNK_MASK) << CHUNK_SHIFT) | (change.x() & CHUNK_MASK)]=Material.STONE.id();
            journalCell(change.x(),change.y(),change.expected().id(),change.replacement().id());
            changedColumn(change.x(), nextRevision);
            if(trackActivity) changedTiles[(change.y()/ACTIVITY_TILE_SIZE)*tileColumns+change.x()/ACTIVITY_TILE_SIZE]=true;
        }
        mutationRevision=nextRevision; rigidTerrainRevision=nextTerrain;
        prepared.publish(SETTLING_PUBLICATION_TOKEN);
        if(changeSink!=null) changeSink.changedBatch(changes);
        return BatchResult.CHANGED;
    }
    /** Group publication: callbacks observe only the complete old or complete new state. */
    public BatchResult commitGroupSettling(miningsim.physics.GroupSettlingCommit.Prepared prepared) {
        Objects.requireNonNull(prepared);
        if(changeSink!=null && !changeSink.allowBatch()) return BatchResult.REJECTED;
        if(!prepared.owns(this) || !prepared.valid()) return BatchResult.REJECTED;
        var changes=prepared.changes(); if(changes.isEmpty()) return BatchResult.REJECTED;
        CellChange previous=null;
        for(var change:changes) {
            if(change.expected()!=Material.AIR || change.replacement()!=Material.STONE || !contains(change.x(),change.y())
                    || get(change.x(),change.y())!=Material.AIR || previous!=null &&
                    (change.y()<previous.y() || change.y()==previous.y() && change.x()<=previous.x())) return BatchResult.REJECTED;
            previous=change;
        }
        long nextRevision=Math.incrementExact(mutationRevision),nextTerrain=Math.incrementExact(rigidTerrainRevision);
        for(var change:changes) {
            Chunk chunk=chunkAt(change.x(),change.y());
            chunk.cells[((change.y() & CHUNK_MASK) << CHUNK_SHIFT) | (change.x() & CHUNK_MASK)]=Material.STONE.id();
            journalCell(change.x(),change.y(),change.expected().id(),change.replacement().id());
            changedColumn(change.x(), nextRevision);
            if(trackActivity) changedTiles[(change.y()/ACTIVITY_TILE_SIZE)*tileColumns+change.x()/ACTIVITY_TILE_SIZE]=true;
        }
        mutationRevision=nextRevision; rigidTerrainRevision=nextTerrain;
        prepared.publish(SETTLING_PUBLICATION_TOKEN);
        if(changeSink!=null) changeSink.changedBatch(changes);
        return BatchResult.CHANGED;
    }
    /** Reactivation: publish all ownership transfers before notifying the structural sink. */
    public BatchResult commitReactivation(miningsim.physics.SettledRockReactivation.Prepared prepared) {
        Objects.requireNonNull(prepared);
        if(changeSink!=null && !changeSink.allowBatch()) return BatchResult.REJECTED;
        if(!prepared.owns(this) || !prepared.valid()) return BatchResult.REJECTED;
        var changes=prepared.changes(); if(changes.isEmpty()) return BatchResult.REJECTED;
        CellChange previous=null;
        for(var change:changes) {
            if(change.expected()!=Material.STONE || change.replacement()!=Material.AIR || !contains(change.x(),change.y())
                    || get(change.x(),change.y())!=Material.STONE || previous!=null &&
                    (change.y()<previous.y() || change.y()==previous.y() && change.x()<=previous.x())) return BatchResult.REJECTED;
            previous=change;
        }
        long nextRevision=Math.incrementExact(mutationRevision),nextTerrain=Math.incrementExact(rigidTerrainRevision);
        for(var change:changes) {
            Chunk chunk=chunkAt(change.x(),change.y());
            chunk.cells[((change.y() & CHUNK_MASK) << CHUNK_SHIFT) | (change.x() & CHUNK_MASK)]=Material.AIR.id();
            journalCell(change.x(),change.y(),change.expected().id(),change.replacement().id());
            changedColumn(change.x(), nextRevision);
            if(trackActivity) changedTiles[(change.y()/ACTIVITY_TILE_SIZE)*tileColumns+change.x()/ACTIVITY_TILE_SIZE]=true;
        }
        mutationRevision=nextRevision; rigidTerrainRevision=nextTerrain;
        prepared.publish(REACTIVATION_PUBLICATION_TOKEN);
        if(changeSink!=null) changeSink.changedBatch(changes);
        return BatchResult.CHANGED;
    }
    /** Specialized complete group transfer; no callbacks occur inside publication. */
    public BatchResult commitGroupReactivation(miningsim.physics.GroupRockReactivation.Prepared prepared) {
        Objects.requireNonNull(prepared);
        if(changeSink!=null && !changeSink.allowBatch()) return BatchResult.REJECTED;
        if(!prepared.owns(this) || !prepared.valid()) return BatchResult.REJECTED;
        var changes=prepared.changes(); if(changes.isEmpty()) return BatchResult.REJECTED;
        CellChange previous=null;
        for(var change:changes) {
            if(change.expected()!=Material.STONE || change.replacement()!=Material.AIR || !contains(change.x(),change.y())
                    || get(change.x(),change.y())!=Material.STONE || previous!=null &&
                    (change.y()<previous.y() || change.y()==previous.y() && change.x()<=previous.x())) return BatchResult.REJECTED;
            previous=change;
        }
        long nextRevision=Math.incrementExact(mutationRevision),nextTerrain=Math.incrementExact(rigidTerrainRevision);
        for(var change:changes) {
            Chunk chunk=chunkAt(change.x(),change.y());
            chunk.cells[((change.y() & CHUNK_MASK) << CHUNK_SHIFT) | (change.x() & CHUNK_MASK)]=Material.AIR.id();
            journalCell(change.x(),change.y(),change.expected().id(),change.replacement().id());
            changedColumn(change.x(), nextRevision);
            if(trackActivity) changedTiles[(change.y()/ACTIVITY_TILE_SIZE)*tileColumns+change.x()/ACTIVITY_TILE_SIZE]=true;
        }
        mutationRevision=nextRevision; rigidTerrainRevision=nextTerrain;
        prepared.publish(REACTIVATION_PUBLICATION_TOKEN);
        if(changeSink!=null) changeSink.changedBatch(changes);
        return BatchResult.CHANGED;
    }
    /** Extraction transfers registry ownership and publishes its prepared geometry in the same batch. */
    public BatchResult replaceAllAndPublishExtraction(List<CellChange> changes, FragmentRegistry.Prepared fragment,
                                                       RigidBodyOccupancyIndex.Prepared occupancy,RigidBodySystem.PreparedMembership membership) {
        return replaceAllIfMatches(changes,Objects.requireNonNull(fragment),Objects.requireNonNull(occupancy),Objects.requireNonNull(membership));
    }
    private BatchResult replaceAllIfMatches(List<CellChange> changes, FragmentRegistry.Prepared prepared, RigidBodyOccupancyIndex.Prepared occupancy) {
        return replaceAllIfMatches(changes,prepared,occupancy,null);
    }
    private BatchResult replaceAllIfMatches(List<CellChange> changes, FragmentRegistry.Prepared prepared, RigidBodyOccupancyIndex.Prepared occupancy,
                                            RigidBodySystem.PreparedMembership membership) {
        Objects.requireNonNull(changes);
        if (changeSink != null && !changeSink.allowBatch()) return BatchResult.REJECTED;
        if (prepared != null && !prepared.valid()) return BatchResult.REJECTED;
        if (occupancy != null && !occupancy.valid()) return BatchResult.REJECTED;
        if (membership != null && !membership.valid()) return BatchResult.REJECTED;
        ArrayList<CellChange> sorted = new ArrayList<>(changes);
        if (sorted.stream().anyMatch(Objects::isNull)) return BatchResult.REJECTED;
        sorted.sort(Comparator.comparingInt(CellChange::y).thenComparingInt(CellChange::x));
        ArrayList<CellChange> actual = new ArrayList<>();
        CellChange previous = null;
        for (CellChange c : sorted) {
            if (c.expected() == null || c.replacement() == null || !contains(c.x(),c.y()) ||
                    previous != null && previous.x() == c.x() && previous.y() == c.y()) return BatchResult.REJECTED;
            previous = c;
            Material current = get(c.x(),c.y());
            if (current != c.expected()) return BatchResult.REJECTED;
            if (current != c.replacement()) {
                if (current == Material.BEDROCK || c.replacement() == Material.BEDROCK) return BatchResult.REJECTED;
                actual.add(c);
            }
        }
        if (actual.isEmpty()) {
            if (prepared != null) return BatchResult.REJECTED;
            if (occupancy != null) occupancy.publish();
            return BatchResult.NO_OP;
        }
        if (prepared != null) {
            var fragment = prepared.fragment();
            if (!fragment.descriptor().substance().equals(miningsim.resource.SubstanceRegistry.reference().get(miningsim.resource.SubstanceRegistry.STONE))) return BatchResult.REJECTED;
            if (actual.size() != fragment.descriptor().cellCount()) return BatchResult.REJECTED;
            for (int i = 0; i < actual.size(); i++) {
                var change = actual.get(i); var cell = fragment.descriptor().cells().get(i);
                if (change.expected() != Material.STONE || change.replacement() != Material.AIR ||
                        change.x() != fragment.worldX(cell) || change.y() != fragment.worldY(cell)) return BatchResult.REJECTED;
            }
        }
        List<CellChange> notification = List.copyOf(actual);
        long nextRevision = Math.addExact(mutationRevision, 1);
        boolean rigidChange=false;
        for(var change:notification) if(rigidTerrain(change.expected()) || rigidTerrain(change.replacement())) { rigidChange=true; break; }
        long nextRigidRevision=rigidChange?Math.addExact(rigidTerrainRevision,1):rigidTerrainRevision;
        for (CellChange c : notification) {
            Chunk chunk = chunkAt(c.x(),c.y());
            int index = ((c.y() & CHUNK_MASK) << CHUNK_SHIFT) | (c.x() & CHUNK_MASK);
            chunk.cells[index] = c.replacement().id();
            journalCell(c.x(),c.y(),c.expected().id(),c.replacement().id());
            changedColumn(c.x(), nextRevision);
            chunk.putOre(index, OreComposition.EMPTY);
            if (trackActivity) changedTiles[(c.y() / ACTIVITY_TILE_SIZE) * tileColumns + c.x() / ACTIVITY_TILE_SIZE] = true;
        }
        mutationRevision = nextRevision;
        rigidTerrainRevision=nextRigidRevision;
        // No external code runs between preflight and this allocation-free single-owner publication.
        if (prepared != null) prepared.publish();
        if (occupancy != null) occupancy.publish();
        if (membership != null) membership.publish();
        if (changeSink != null) changeSink.changedBatch(notification);
        return BatchResult.CHANGED;
    }
    public void clear() {
        long nextRevision = Math.addExact(mutationRevision, 1);
        long nextRigidRevision = Math.addExact(rigidTerrainRevision, 1);
        if (mode == Mode.LEGACY) {
            for (Chunk chunk : chunks) chunk.clear();
        } else {
            int bottomChunkRow = (height - 1) >>> CHUNK_SHIFT;
            int bottomOffset = ((height - 1) & CHUNK_MASK) << CHUNK_SHIFT;
            for (int i = 0; i < chunks.length; i++) {
                if (i / chunkColumns == bottomChunkRow) { Arrays.fill(chunks[i].cells, 0, bottomOffset, Material.AIR.id()); chunks[i].ores = null; chunks[i].oreCount = 0; }
                else chunks[i].clear();
            }
        }
        Arrays.fill(changedTiles, true);
        mutationRevision = nextRevision;
        clearedColumnRevision = nextRevision;
        journal(MATERIAL_JOURNAL_RESET);
        rigidTerrainRevision=nextRigidRevision;
        if (changeSink != null) changeSink.invalidated();
    }
    public int activityTileColumns() { return tileColumns; }
    public int activityTileRows() { return tileRows; }
    /** A world has one simulation owner; switching mode invalidates the activity mask. */
    public void setActivityTracking(boolean enabled) {
        trackActivity = enabled;
        if (enabled) Arrays.fill(changedTiles, true);
    }
    /** Transfers pending changes to the simulation's activity mask, then clears them. */
    public void collectActivity(boolean[] activity) {
        if (activity.length != changedTiles.length) throw new IllegalArgumentException("wrong activity mask size");
        for (int ty = 0; ty < tileRows; ty++) for (int tx = 0; tx < tileColumns; tx++) {
            int index = ty * tileColumns + tx;
            if (!changedTiles[index]) continue;
            // Whole neighboring tiles conservatively cover the water search radius.
            for (int y = Math.max(0, ty - 1); y <= Math.min(tileRows - 1, ty + 1); y++)
                for (int x = Math.max(0, tx - 1); x <= Math.min(tileColumns - 1, tx + 1); x++)
                    activity[y * tileColumns + x] = true;
            changedTiles[index] = false;
        }
    }
    public int occupiedCount() {
        int count = 0;
        // Unused edge cells remain AIR because public access checks world bounds.
        for (Chunk chunk : chunks) count += chunk.occupiedCount();
        return count;
    }
}
