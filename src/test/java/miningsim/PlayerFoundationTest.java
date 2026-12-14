package miningsim;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import miningsim.block.FixedBlockSession;
import miningsim.persistence.FixedSessionIO;
import miningsim.player.PlayerPlacement;
import miningsim.player.PlayerSnapshot;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PlayerFoundationTest {
    @Test void rejectedSavePreservesFile(@TempDir java.nio.file.Path directory) throws IOException {
        var path=directory.resolve("world.msim");
        byte[] original={1,2,3,4}; java.nio.file.Files.write(path,original);
        var s=new FixedBlockSession(new World(80,80,World.Mode.BEDROCK_ENABLED),1,8);
        s.enqueue(()->s.spawnPlayer(30,40));
        assertThrows(IOException.class,()->FixedSessionIO.capture(s).write(path));
        assertArrayEquals(original,java.nio.file.Files.readAllBytes(path));
        assertNotNull(s.player());
    }
    @Test void geometryAndBoundaries() {
        var p=PlayerSnapshot.standing(3.5,18.5);
        assertEquals(.5,p.minX()); assertEquals(6.5,p.maxX()); assertEquals(.5,p.minY()); assertEquals(18.5,p.maxY());
        var w=new World(30,30);
        assertTrue(PlayerPlacement.canPlace(w,3,18)); assertTrue(PlayerPlacement.canPlace(w,27,30));
        assertFalse(PlayerPlacement.canPlace(w,2.9,18)); assertFalse(PlayerPlacement.canPlace(w,27.1,18));
        assertFalse(PlayerPlacement.canPlace(w,3,17.9)); assertFalse(PlayerPlacement.canPlace(w,3,30.1));
        assertFalse(PlayerPlacement.canPlace(new World(5,17),3,18));
        for(double x:new double[]{Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY}) {
            assertFalse(PlayerPlacement.canPlace(w,x,20)); assertThrows(IllegalArgumentException.class,()->PlayerSnapshot.standing(x,20));
        }
    }
    @Test void materialsAndTouchAcrossChunkSeam() {
        for(var material:Material.values()) {
            if(material==Material.BEDROCK) {
                assertFalse(PlayerPlacement.canPlace(new World(128,80,World.Mode.BEDROCK_ENABLED),62,80));
                continue;
            }
            var w=new World(128,80); w.set(64,20,material);
            boolean passable=material==Material.AIR || material==Material.WATER;
            assertEquals(passable,PlayerPlacement.canPlace(w,62,30),material.toString());
            assertTrue(PlayerPlacement.canPlace(w,61,30),material.toString());
        }
    }
    @Test void lifecycleAndSaveBarrier() throws IOException {
        for(int size:new int[]{4,8}) {
            var w=new World(80,80,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,1,size);
            assertNull(s.player()); long rev=w.mutationRevision();
            s.enqueue(()->s.spawnPlayer(20.5,30.5));
            assertThrows(IOException.class,()->FixedSessionIO.capture(s));
            assertEquals(rev,w.mutationRevision()); assertEquals(0,s.cellularTicks());
            assertEquals(FixedBlockSession.PlayerSpawnResult.ALREADY_PRESENT,s.spawnPlayer(40,40));
            s.removePlayer(); assertNull(s.player());
            FixedSessionIO.capture(s); assertEquals(0,s.cellularTicks());
            w.set(20,20,Material.SAND);
            assertEquals(FixedBlockSession.PlayerSpawnResult.INVALID_POSITION,s.spawnPlayer(20,30));
            assertNull(s.player());
            var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out);
            assertNull(FixedSessionIO.read(new java.io.ByteArrayInputStream(out.toByteArray())).fixed().player());
        }
    }
    @Test void placementRecheckedAfterEarlierWorldCommandAndDoesNotTouchInventory() {
        for(int size:new int[]{4,8}) {
            var w=new World(80,80,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,1,size);
            var inventory=s.inventory().snapshot();
            assertTrue(PlayerPlacement.canPlace(w,30,30));
            s.enqueue(()->w.set(30,20,Material.SAND));
            s.enqueue(()->assertEquals(FixedBlockSession.PlayerSpawnResult.INVALID_POSITION,s.spawnPlayer(30,30)));
            s.applyCommandsAtSaveBarrier();
            assertNull(s.player()); assertEquals(inventory,s.inventory().snapshot()); assertEquals(0,s.cellularTicks());
            w.set(30,20,Material.AIR); long revision=w.mutationRevision();
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(30.25,30.5));
            var snapshot=s.player();
            s.removePlayer(); assertEquals(30.25,snapshot.x()); assertNull(s.player());
            assertEquals(revision,w.mutationRevision()); assertEquals(inventory,s.inventory().snapshot());
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(30,30));
            assertNull(new FixedBlockSession(new World(80,80,World.Mode.BEDROCK_ENABLED),1,size).player());
        }
    }
    @Test void cellularSimulationIgnoresPlayer() {
        for(int size:new int[]{4,8}) {
            var w=new World(80,80,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,1,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(30,40));
            w.set(30,21,Material.SAND); s.tick();
            assertNotEquals(Material.SAND,w.get(30,21));
            assertEquals(30,s.player().x()); assertEquals(40,s.player().y());
        }
    }
    @Test void fallingBlockIgnoresPlayer() {
        for(int size:new int[]{4,8}) {
            var w=new World(80,80,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,1,size);
            var reference=new FixedBlockSession(new World(80,80,World.Mode.BEDROCK_ENABLED),1,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(36,60));
            assertTrue(s.blocks().place(32,8,false));
            assertTrue(reference.blocks().place(32,8,false));
            for(int i=0;i<100;i++) { s.tick(); reference.tick(); }
            assertTrue(s.blocks().blocks().getFirst().y()>60, s.blocks().blocks().toString());
            assertEquals(reference.blocks().blocks().getFirst().y(),s.blocks().blocks().getFirst().y());
            assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,s.player().lifecycle()); // M7.4a: the block still ignores the player.
        }
    }
}
