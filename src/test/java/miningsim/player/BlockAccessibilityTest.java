package miningsim.player;

import static miningsim.player.BlockAccessibility.*;
import static org.junit.jupiter.api.Assertions.*;

import miningsim.block.FixedBlockWorld;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class BlockAccessibilityTest {
    private final World world = new World(64, 65, World.Mode.BEDROCK_ENABLED);
    private final FixedBlockWorld blocks = new FixedBlockWorld(world, 4);
    private FixedBlockWorld.Block block() { assertTrue(blocks.place(24, 24, true)); return blocks.blockAt(24, 24); }
    private PlayerSnapshot player(double x, double originY) { return PlayerSnapshot.standing(x, originY + 13); }
    private Result check(PlayerSnapshot p, FixedBlockWorld.Block b, double x, double y, Face f) { return BlockAccessibility.check(world, blocks, p, b, x, y, f); }

    @Test void reachAndPosture() {
        var b = block();
        assertEquals(Result.ACCESSIBLE, check(player(9, 25.5), b, 24, 25.5, Face.LEFT));
        assertEquals(Result.OUT_OF_REACH, check(player(8.99, 25.5), b, 24, 25.5, Face.LEFT));
        var crouched = new PlayerSnapshot(9.25, 33.5, PlayerSnapshot.Facing.RIGHT, PlayerSnapshot.Posture.CROUCHING, PlayerSnapshot.Lifecycle.BURIED);
        assertEquals(Result.ACCESSIBLE, check(crouched, b, 24, 25.5, Face.LEFT));
        assertEquals(Result.OUT_OF_REACH, check(player(8.99, 25.5), b, 28, 25.5, Face.RIGHT));
    }

    @Test void materialsAndCurrentState() {
        var b = block(); var p = player(14.5, 25.5);
        for (var m : new Material[]{Material.STONE_GRIT, Material.SAND, Material.SOIL, Material.GRAVEL, Material.WOOD}) {
            world.set(18, 25, m);
            assertEquals(Result.BLOCKED, check(p, b, 24, 25.5, Face.LEFT));
        }
        world.set(18, 25, Material.WATER);
        assertEquals(Result.ACCESSIBLE, check(p, b, 24, 25.5, Face.LEFT));
        world.set(23, 25, Material.SAND);
        assertEquals(Result.BLOCKED, check(p, b, 24, 25.5, Face.LEFT));
        assertEquals(Result.BLOCKED, check(player(20,25.5), b, 28,25.5, Face.RIGHT));
        assertEquals(Result.INVALID_TARGET, check(p, b, 24,24, Face.LEFT));
        assertEquals(Result.INVALID_TARGET, check(p, b, Double.NaN,25, Face.LEFT));
        assertTrue(blocks.removeAt(24,24));
        assertEquals(Result.INVALID_TARGET, check(p, b, 24,25.5, Face.LEFT));
    }

    @Test void cornerAndGridLines() {
        var b = block(); var p = player(20,21);
        assertEquals(Result.ACCESSIBLE, check(p,b,24,25,Face.LEFT));
        world.set(21,21,Material.SAND);
        assertEquals(Result.ACCESSIBLE, check(p,b,24,25,Face.LEFT));
        world.set(20,22,Material.SAND);
        assertEquals(Result.BLOCKED, check(p,b,24,25,Face.LEFT));
        assertEquals(Result.INVALID_TARGET, check(player(20,25), b, 24,28, Face.LEFT));
    }

    @Test void faceCellBoundaryFollowsApproachOnEveryFaceAndBlockSize() {
        for (int size : new int[]{4, 8}) for (Face face : Face.values()) for (int direction : new int[]{-1, 1}) {
            var w = new World(64, 65, World.Mode.BEDROCK_ENABLED);
            var bs = new FixedBlockWorld(w, size);
            assertTrue(bs.place(24, 24, true));
            var b = bs.blockAt(24, 24);
            boolean vertical = face == Face.LEFT || face == Face.RIGHT;
            double normal = switch (face) { case LEFT, TOP -> 24; case RIGHT, BOTTOM -> 24 + size; };
            double originNormal = normal + (face == Face.LEFT || face == Face.TOP ? -2 : 2);
            double tangent = 26;
            double originTangent = tangent + direction * 1.5;
            double tx = vertical ? normal : tangent, ty = vertical ? tangent : normal;
            var p = player(vertical ? originNormal : originTangent, vertical ? originTangent : originNormal);
            int exteriorNormal = (int)normal + (face == Face.LEFT || face == Face.TOP ? -1 : 0);
            int actualTangent = direction < 0 ? 25 : 26;
            int otherTangent = direction < 0 ? 26 : 25;
            int actualX = vertical ? exteriorNormal : actualTangent, actualY = vertical ? actualTangent : exteriorNormal;
            int otherX = vertical ? exteriorNormal : otherTangent, otherY = vertical ? otherTangent : exteriorNormal;
            String context = "size=" + size + " face=" + face + " approach=" + direction;

            w.set(otherX, otherY, Material.SAND);
            assertEquals(Result.ACCESSIBLE, BlockAccessibility.check(w, bs, p, b, tx, ty, face), context);
            w.set(actualX, actualY, Material.SAND);
            assertEquals(Result.BLOCKED, BlockAccessibility.check(w, bs, p, b, tx, ty, face), context);
            w.set(otherX, otherY, Material.AIR);
            assertEquals(Result.BLOCKED, BlockAccessibility.check(w, bs, p, b, tx, ty, face), context);
            w.set(actualX, actualY, Material.WATER);
            assertEquals(Result.ACCESSIBLE, BlockAccessibility.check(w, bs, p, b, tx, ty, face), context);
        }
    }

    @Test void perpendicularApproachOnGridLineUsesFloorSide() {
        var b = block();
        world.set(23, 25, Material.SAND);
        assertEquals(Result.ACCESSIBLE, check(player(22, 26), b, 24, 26, Face.LEFT));
        world.set(23, 26, Material.SAND);
        assertEquals(Result.BLOCKED, check(player(22, 26), b, 24, 26, Face.LEFT));
        world.set(25, 23, Material.SAND);
        assertEquals(Result.ACCESSIBLE, check(player(26, 22), b, 26, 24, Face.TOP));
        world.set(26, 23, Material.SAND);
        assertEquals(Result.BLOCKED, check(player(26, 22), b, 26, 24, Face.TOP));
    }

    @Test void largerBlockAndReadOnly() {
        var w = new World(64,65,World.Mode.BEDROCK_ENABLED); var bs = new FixedBlockWorld(w,8);
        assertTrue(bs.place(24,24,true)); var b=bs.blockAt(24,24); var p=player(15.5,27.5);
        long revision=w.mutationRevision(), ticks=bs.ticks(); var saved=bs.saveState();
        for(int i=0;i<5;i++) assertEquals(Result.ACCESSIBLE, BlockAccessibility.check(w,bs,p,b,24,27.5,Face.LEFT));
        assertEquals(revision,w.mutationRevision()); assertEquals(ticks,bs.ticks()); assertEquals(saved,bs.saveState());
        assertEquals(Result.INVALID_TARGET, BlockAccessibility.check(world,bs,p,b,24,27.5,Face.LEFT));
    }

    @Test void verticalDiagonalAndSolidRock() {
        var b=block();
        assertEquals(Result.ACCESSIBLE,check(player(25.5,15),b,25.5,24,Face.TOP));
        assertEquals(Result.ACCESSIBLE,check(player(20,21),b,24,25,Face.LEFT));
        assertTrue(blocks.place(20,24,true));
        assertEquals(Result.BLOCKED,check(player(15,25.5),b,24,25.5,Face.LEFT));
    }

    @Test void invalidAndPriority() {
        var b=block(); var p=player(1,25.5);
        world.set(23,25,Material.SAND);
        assertEquals(Result.OUT_OF_REACH,check(p,b,24,25.5,Face.LEFT));
        assertEquals(Result.INVALID_TARGET,check(p,b,24,24,Face.LEFT));
        assertEquals(Result.INVALID_TARGET,check(p,b,Double.POSITIVE_INFINITY,25,Face.LEFT));
        assertEquals(Result.INVALID_TARGET,check(player(-1,25),b,24,25,Face.LEFT));
        var bad=new FixedBlockWorld.Block(b.id()+1,b.x(),b.y(),b.state(),b.substance(),b.ores());
        assertEquals(Result.INVALID_TARGET,check(p,bad,24,25,Face.LEFT));
        assertEquals(Result.INVALID_TARGET,check(p,null,24,25,Face.LEFT));
    }

    @Test void staleAfterMotionAndReplacement() {
        assertTrue(blocks.place(24,24,false)); var old=blocks.blockAt(24,24);
        for(int i=0;i<12;i++) blocks.step();
        var moved=blocks.blocks().getFirst();
        assertNotEquals(old.y(),moved.y());
        assertEquals(Result.INVALID_TARGET,check(player(20,25.5),old,24,25.5,Face.LEFT));
        assertTrue(blocks.removeAt(moved.x(),moved.y()));
        assertTrue(blocks.place(24,24,true));
        assertEquals(Result.INVALID_TARGET,check(player(20,25.5),old,24,25.5,Face.LEFT));
    }
}
