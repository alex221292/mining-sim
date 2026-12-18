package miningsim;

import java.util.List;
import miningsim.resource.OreComposition;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MaterialJournalTest {
    @Test void singlesSwapsBatchesAndClearArePublishedBeforeCallbacks() {
        var w=new World(4,4);
        w.setChangeSink(new World.ChangeSink() {
            public void changed(int x,int y,byte before,byte after) {
                assertEquals(after,w.get(x,y).id()); assertTrue(w.materialJournalSequence()>0);
            }
            public void invalidated() { }
            public void changedBatch(List<World.CellChange> changes) {
                long end=w.materialJournalSequence();
                assertEquals(Material.STONE,w.get(0,0)); assertEquals(Material.SAND,w.get(1,0));
                assertEquals(0,World.materialJournalCell(w.materialJournalEntry(end-1)));
                assertEquals(1,World.materialJournalCell(w.materialJournalEntry(end)));
            }
        });
        assertEquals(World.BatchResult.CHANGED,w.replaceAllIfMatches(List.of(
                new World.CellChange(0,0,Material.AIR,Material.STONE),new World.CellChange(1,0,Material.AIR,Material.SAND))));
        long sequence=w.materialJournalSequence();
        assertEquals(World.BatchResult.REJECTED,w.replaceAllIfMatches(List.of(new World.CellChange(0,0,Material.AIR,Material.WATER))));
        assertEquals(sequence,w.materialJournalSequence());
        assertEquals(World.Mutation.NO_OP,w.set(0,0,Material.STONE)); assertEquals(sequence,w.materialJournalSequence());
        w.swapCells(1,0,1,1); assertEquals(sequence+2,w.materialJournalSequence());
        long first=w.materialJournalEntry(sequence+1), second=w.materialJournalEntry(sequence+2);
        assertEquals(Material.SAND.id(),World.materialJournalPrevious(first));
        assertEquals(Material.AIR.id(),World.materialJournalNext(first));
        assertEquals(Material.AIR.id(),World.materialJournalPrevious(second));
        assertEquals(Material.SAND.id(),World.materialJournalNext(second));
        w.clear(); assertEquals(World.MATERIAL_JOURNAL_RESET,w.materialJournalEntry(w.materialJournalSequence()));
    }
    @Test void granularAndFixedTransactionsRecordEveryChangedCell() {
        var w=new World(8,9,World.Mode.BEDROCK_ENABLED);
        assertTrue(w.putCollectedGranular(0,0,Material.SAND,OreComposition.EMPTY));
        assertEquals(1,w.materialJournalSequence());
        assertTrue(w.commitFixedBlockTransfer(List.of(new World.MaterialTransfer(0,0,Material.SAND,OreComposition.EMPTY,Material.AIR,OreComposition.EMPTY))));
        assertEquals(2,w.materialJournalSequence());
        for(int y=0;y<4;y++) for(int x=0;x<4;x++) w.set(x,y,Material.STONE);
        long before=w.materialJournalSequence();
        assertTrue(w.convertFixedRockToGrit(0,0,4,Material.STONE,Material.STONE_GRIT,OreComposition.EMPTY));
        assertEquals(before+16,w.materialJournalSequence());
        for(long s=before+1;s<=w.materialJournalSequence();s++) {
            long entry=w.materialJournalEntry(s);
            assertEquals(Material.STONE.id(),World.materialJournalPrevious(entry));
            assertEquals(Material.STONE_GRIT.id(),World.materialJournalNext(entry));
        }
    }
    @Test void overflowIsDetectableAndUnsupportedWidthsRemainUsable() {
        var w=new World(1,1); int capacity=w.materialJournalCapacity();
        for(int i=0;i<capacity+1;i++) w.set(0,0,(i%2==0)?Material.WATER:Material.AIR);
        assertFalse(w.materialJournalAvailableAfter(0));
        assertTrue(w.materialJournalAvailableAfter(1));
        assertThrows(IllegalArgumentException.class,()->w.materialJournalEntry(1));
        assertNotEquals(World.MATERIAL_JOURNAL_RESET,w.materialJournalEntry(2));
        var wide=new World(4097,1);
        assertEquals(-1,wide.materialJournalSequence()); assertEquals(0,wide.materialJournalCapacity());
        assertEquals(World.Mutation.CHANGED,wide.set(4096,0,Material.WATER));
    }
}
