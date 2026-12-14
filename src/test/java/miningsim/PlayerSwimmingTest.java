package miningsim;

import static org.junit.jupiter.api.Assertions.*;

import miningsim.player.PlayerImmersion;
import miningsim.player.PlayerMovement;
import miningsim.player.PlayerSnapshot;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class PlayerSwimmingTest {
    private static void fill(World w, int x0, int y0, int x1, int y1, Material material) {
        for (int y=y0; y<y1; y++) for (int x=x0; x<x1; x++) w.set(x,y,material);
    }

    @Test void immersionUsesIntersectionAreaAndDoesNotMutateWorld() {
        var w=new World(40,40);
        assertEquals(0, PlayerImmersion.calculate(w, 10, 20, PlayerSnapshot.Posture.STANDING));
        fill(w,7,11,13,20,Material.WATER);
        long revision=w.mutationRevision();
        assertEquals(.5, PlayerImmersion.calculate(w,10,20,PlayerSnapshot.Posture.STANDING),1e-12);
        assertEquals(.75, PlayerImmersion.calculate(w,10,20,PlayerSnapshot.Posture.CROUCHING),1e-12);
        assertEquals(49.5/108, PlayerImmersion.calculate(w,10.5,20.25,PlayerSnapshot.Posture.STANDING),1e-12);
        assertEquals(revision,w.mutationRevision());
    }

    @Test void hysteresisRespondsToWorldAndPosture() {
        var w=new World(60,60);
        fill(w,17,21,23,30,Material.WATER);
        var p=PlayerSnapshot.standing(20,30);
        p=PlayerMovement.tick(w,p,0,false);
        assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,p.locomotionMode());
        fill(w,17,21,23,22,Material.AIR);
        p=PlayerMovement.tick(w,p,0,false);
        assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,p.locomotionMode());
        fill(w,17,22,23,24,Material.AIR);
        p=PlayerMovement.tick(w,p,0,false);
        assertEquals(PlayerSnapshot.LocomotionMode.NORMAL,p.locomotionMode());
        p=PlayerMovement.tick(w,p,0,false,false,true);
        assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,p.locomotionMode());
    }

    @Test void swimNormalizesAndBrakesWithoutGravityOrJump() {
        var w=new World(100,100);
        fill(w,0,0,100,100,Material.WATER);
        var p=PlayerSnapshot.standing(40,50);
        for(int i=0;i<60;i++) p=PlayerMovement.tick(w,p,1,-1,true,true,false);
        assertEquals(10,Math.hypot(p.velocityX(),p.velocityY()),1e-9);
        assertEquals(10/Math.sqrt(2),p.velocityX(),1e-9);
        assertEquals(-10/Math.sqrt(2),p.velocityY(),1e-9);
        for(int i=0;i<60;i++) p=PlayerMovement.tick(w,p,0,0,false,false,false);
        double x=p.x(), y=p.y();
        for(int i=0;i<60;i++) p=PlayerMovement.tick(w,p,0,0,false,false,false);
        assertEquals(x,p.x(),1e-9); assertEquals(y,p.y(),1e-9);
    }

    @Test void swimCollidesWithoutStepAndCanLeaveTheBottom() {
        var w=new World(80,80);
        fill(w,0,0,80,80,Material.WATER);
        fill(w,0,60,80,61,Material.WOOD);
        fill(w,45,20,46,60,Material.WOOD);
        var p=PlayerSnapshot.standing(40,60);
        for(int i=0;i<60;i++) p=PlayerMovement.tick(w,p,1,0,false,false,false);
        assertEquals(42,p.x(),1e-9); assertEquals(60,p.y(),1e-9); assertEquals(0,p.velocityX());
        for(int i=0;i<30;i++) p=PlayerMovement.tick(w,p,0,-1,false,false,false);
        assertTrue(p.y()<60);
    }

    @Test void overlapFreezesAndRetainsMode() {
        var w=new World(50,50);
        fill(w,0,0,50,50,Material.WATER);
        var p=PlayerMovement.tick(w,PlayerSnapshot.standing(20,30),1,0,false,false,false);
        w.set(20,25,Material.WOOD);
        var blocked=PlayerMovement.tick(w,p,1,0,false,false,true);
        assertTrue(blocked.overlap()); assertEquals(p.x(),blocked.x()); assertEquals(p.y(),blocked.y());
        assertEquals(p.posture(),blocked.posture()); assertEquals(p.locomotionMode(),blocked.locomotionMode());
        assertEquals(0,blocked.velocityX()); assertEquals(0,blocked.velocityY());
    }

    @Test void worldBoundsAndWaterTouchingAreHandled() {
        var w=new World(30,30);
        w.set(6,0,Material.WATER);
        assertEquals(0,PlayerImmersion.calculate(w,3,18,PlayerSnapshot.Posture.STANDING));
        assertEquals(.25/108,PlayerImmersion.calculate(w,3.5,18.5,PlayerSnapshot.Posture.STANDING),1e-12);
        fill(w,0,0,30,30,Material.WATER);
        var p=PlayerSnapshot.standing(3,18);
        for(int i=0;i<60;i++) p=PlayerMovement.tick(w,p,-1,-1,false,false,false);
        assertEquals(3,p.x()); assertEquals(18,p.y());
        assertEquals(0,p.velocityX()); assertEquals(0,p.velocityY());
    }

    @Test void sessionSwimmingRunsAfterCellularPhysicsForBothBlockSizes() {
        for(int size : new int[]{4,8}) {
            var w=new World(80,80,World.Mode.BEDROCK_ENABLED);
            fill(w,0,45,80,79,Material.WATER);
            var session=new miningsim.block.FixedBlockSession(w,42,size);
            assertEquals(miningsim.block.FixedBlockSession.PlayerSpawnResult.SPAWNED,session.spawnPlayer(30,70));
            session.setGameMode(miningsim.block.FixedBlockSession.GameMode.PLAYER);
            session.playerInput(false,false,true,false,false,false,false);
            session.tick();
            assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,session.player().locomotionMode());
            assertTrue(session.player().velocityY()<0);
            session.setGameMode(miningsim.block.FixedBlockSession.GameMode.SANDBOX);
            for(int i=0;i<10;i++) session.tick();
            assertEquals(0,session.player().velocityY(),1e-9);
            assertEquals(0,session.playerDirectionY());
        }
    }

    @Test void swimmingExitsThroughShallowShoreAndRestoresLandMovement() {
        var w=new World(120,80);
        fill(w,0,60,50,61,Material.WOOD);
        fill(w,50,58,70,61,Material.WOOD);
        fill(w,70,56,120,61,Material.WOOD);
        fill(w,0,42,43,60,Material.WATER);
        fill(w,43,54,50,60,Material.WATER);
        fill(w,50,54,55,58,Material.WATER);
        var p=PlayerSnapshot.standing(35,60);
        boolean swam=false, exited=false;
        for(int i=0;i<180;i++) {
            p=PlayerMovement.tick(w,p,1,0,false,true,false);
            if(p.locomotionMode()==PlayerSnapshot.LocomotionMode.SWIMMING) swam=true;
            if(swam && p.locomotionMode()==PlayerSnapshot.LocomotionMode.NORMAL) exited=true;
        }
        assertTrue(swam); assertTrue(exited); assertTrue(p.x()>60); assertTrue(p.grounded());
    }

    @Test void entryCapsFallingVelocityAndDryExitRestoresGravity() {
        var w=new World(80,100);
        fill(w,0,20,80,80,Material.WATER);
        var initial=new PlayerSnapshot(40,50,PlayerSnapshot.Facing.RIGHT,PlayerSnapshot.Posture.STANDING,
                PlayerSnapshot.Lifecycle.ACTIVE,35,100,false,false);
        var p=PlayerMovement.tick(w,initial,0,0,false,false,false);
        assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,p.locomotionMode());
        assertTrue(Math.hypot(p.velocityX(),p.velocityY())<=10);
        fill(w,0,20,80,80,Material.AIR);
        double before=p.velocityY();
        p=PlayerMovement.tick(w,p,0,0,false,false,false);
        assertEquals(PlayerSnapshot.LocomotionMode.NORMAL,p.locomotionMode());
        assertEquals(before+2,p.velocityY(),1e-9);
    }

    @Test void exactThresholdsAndIntermediateModeAreRespected() {
        var w=new World(80,80);
        fill(w,17,21,23,30,Material.WATER);
        var normal=PlayerSnapshot.standing(20,30);
        assertEquals(.5,PlayerImmersion.calculate(w,20,30,normal.posture()),1e-12);
        var swimming=PlayerMovement.tick(w,normal,0,false);
        assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,swimming.locomotionMode());
        // A 7.2-cell water column is exactly 40% of the standing height.
        fill(w,17,21,23,22,Material.AIR);
        swimming=new PlayerSnapshot(20,29.2,swimming.facing(),swimming.posture(),swimming.lifecycle(),0,0,false,false,swimming.locomotionMode());
        assertEquals(.4,PlayerImmersion.calculate(w,20,29.2,swimming.posture()),1e-12);
        assertEquals(PlayerSnapshot.LocomotionMode.NORMAL,PlayerMovement.tick(w,swimming,0,false).locomotionMode());
        var intermediate=PlayerSnapshot.standing(20,30);
        assertEquals(PlayerSnapshot.LocomotionMode.NORMAL,PlayerMovement.tick(w,intermediate,0,false).locomotionMode());
    }

    @Test void submergedJumpIsNotRetainedBySession() {
        var w=new World(60,60,World.Mode.BEDROCK_ENABLED);
        fill(w,0,40,60,59,Material.WATER);
        var session=new miningsim.block.FixedBlockSession(w,11,4);
        session.spawnPlayer(25,59);
        session.setGameMode(miningsim.block.FixedBlockSession.GameMode.PLAYER);
        session.tick();
        assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,session.player().locomotionMode());
        session.playerInput(false,false,true);
        fill(w,0,40,60,59,Material.AIR);
        session.tick();
        assertEquals(PlayerSnapshot.LocomotionMode.NORMAL,session.player().locomotionMode());
        assertEquals(0,session.player().velocityY());
        assertTrue(session.player().grounded());
    }

    @Test void eachDirectionAndOppositeInputBrakeDeterministically() {
        var w=new World(120,120);
        fill(w,0,0,120,120,Material.WATER);
        int[][] directions={{-1,0},{1,0},{0,-1},{0,1},{1,1},{-1,-1}};
        for(var direction : directions) {
            var p=PlayerSnapshot.standing(60,70);
            for(int i=0;i<30;i++) p=PlayerMovement.tick(w,p,direction[0],direction[1],false,true,false);
            assertEquals(10,Math.hypot(p.velocityX(),p.velocityY()),1e-9);
            if(direction[0]!=0) assertEquals(direction[0],Math.signum(p.velocityX()));
            if(direction[1]!=0) assertEquals(direction[1],Math.signum(p.velocityY()));
            for(int i=0;i<30;i++) p=PlayerMovement.tick(w,p,0,0,false,false,false);
            assertEquals(0,Math.hypot(p.velocityX(),p.velocityY()),1e-9);
        }
    }

    @Test void crouchedSwimmerCanTraverseAndCannotStandUnderRoof() {
        var w=new World(100,80);
        fill(w,0,0,100,80,Material.WATER);
        fill(w,20,45,85,46,Material.WOOD);
        fill(w,20,58,85,59,Material.WOOD);
        var p=new PlayerSnapshot(30,58,PlayerSnapshot.Facing.RIGHT,PlayerSnapshot.Posture.CROUCHING,PlayerSnapshot.Lifecycle.ACTIVE);
        for(int i=0;i<60;i++) p=PlayerMovement.tick(w,p,1,0,false,false,false);
        assertTrue(p.x()>35);
        assertEquals(PlayerSnapshot.Posture.CROUCHING,p.posture());
        assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,p.locomotionMode());
    }

    @Test void immersionForMixedWaterAtQuarterAndThreeQuarters() {
        var w=new World(40,40);
        fill(w,7,2,10,20,Material.WATER);
        assertEquals(.5,PlayerImmersion.calculate(w,10,20,PlayerSnapshot.Posture.STANDING),1e-12);
        fill(w,7,2,10,11,Material.AIR);
        assertEquals(.25,PlayerImmersion.calculate(w,10,20,PlayerSnapshot.Posture.STANDING),1e-12);
        fill(w,10,2,13,20,Material.WATER);
        assertEquals(.75,PlayerImmersion.calculate(w,10,20,PlayerSnapshot.Posture.STANDING),1e-12);
        fill(w,7,2,10,11,Material.WATER);
        assertEquals(1,PlayerImmersion.calculate(w,10,20,PlayerSnapshot.Posture.STANDING),1e-12);
    }

    @Test void normalIgnoresVerticalInputAndFacingDoesNotChangeForVerticalSwimming() {
        var w=new World(80,80);
        var initial=PlayerSnapshot.standing(30,40);
        var noInput=PlayerMovement.tick(w,initial,0,0,false,false,false);
        var up=PlayerMovement.tick(w,initial,0,-1,false,false,false);
        assertEquals(noInput,up);
        fill(w,0,0,80,80,Material.WATER);
        up=PlayerMovement.tick(w,initial,0,-1,false,false,false);
        assertEquals(initial.facing(),up.facing());
        assertTrue(up.velocityY()<0);
    }

    @Test void swimmingSweepsAllWallsCeilingAndFloor() {
        var w=new World(80,80);
        fill(w,0,0,80,80,Material.WATER);
        fill(w,19,10,20,70,Material.WOOD);
        fill(w,50,10,51,70,Material.WOOD);
        fill(w,20,19,50,20,Material.WOOD);
        fill(w,20,60,50,61,Material.WOOD);
        int[][] directions={{-1,0},{1,0},{0,-1},{0,1}};
        for(var direction : directions) {
            var p=PlayerSnapshot.standing(35,50);
            for(int i=0;i<180;i++) p=PlayerMovement.tick(w,p,direction[0],direction[1],false,false,false);
            if(direction[0]<0) assertEquals(23,p.x(),1e-9);
            if(direction[0]>0) assertEquals(47,p.x(),1e-9);
            if(direction[1]<0) assertEquals(38,p.y(),1e-9);
            if(direction[1]>0) assertEquals(60,p.y(),1e-9);
            assertEquals(0,Math.hypot(p.velocityX(),p.velocityY()),1e-9);
        }
    }

    @Test void surfaceCannotProduceUnboundedUpwardMotion() {
        var w=new World(80,100);
        fill(w,0,50,80,100,Material.WATER);
        var p=PlayerSnapshot.standing(40,70);
        for(int i=0;i<1200;i++) {
            p=PlayerMovement.tick(w,p,0,-1,false,false,false);
            assertTrue(p.y()>50);
            assertTrue(p.velocityY()>=-10.000000001);
        }
    }

    @Test void opposingInputsCancelAndResetThroughSession() {
        var w=new World(80,80,World.Mode.BEDROCK_ENABLED);
        fill(w,0,45,80,79,Material.WATER);
        var session=new miningsim.block.FixedBlockSession(w,42,8);
        session.spawnPlayer(30,70);
        session.setGameMode(miningsim.block.FixedBlockSession.GameMode.PLAYER);
        session.playerInput(true,true,true,true,false,true,false);
        session.tick();
        assertEquals(0,session.playerDirectionX()); assertEquals(0,session.playerDirectionY());
        assertEquals(0,session.player().velocityX()); assertEquals(0,session.player().velocityY());
        session.playerInput(false,false,true,false,false,false,false);
        session.tick(); assertTrue(session.player().velocityY()<0);
        session.clearPlayerInput();
        assertEquals(0,session.playerDirectionY());
        for(int i=0;i<10;i++) session.tick();
        assertEquals(0,session.player().velocityY(),1e-9);
    }

    @Test void reversingSwimDirectionIsBoundedAndDeterministic() {
        var w=new World(100,100);
        fill(w,0,0,100,100,Material.WATER);
        var p=PlayerSnapshot.standing(50,50);
        for(int i=0;i<30;i++) p=PlayerMovement.tick(w,p,1,0,false,false,false);
        double previous=p.velocityX();
        for(int i=0;i<30;i++) {
            p=PlayerMovement.tick(w,p,-1,0,false,false,false);
            assertTrue(p.velocityX()<=previous+1e-9);
            assertTrue(Math.hypot(p.velocityX(),p.velocityY())<=10+1e-9);
            previous=p.velocityX();
        }
        assertEquals(-10,p.velocityX(),1e-9);
    }
}
