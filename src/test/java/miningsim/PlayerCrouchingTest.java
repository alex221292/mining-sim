package miningsim;

import miningsim.player.PlayerMovement;
import miningsim.player.PlayerPlacement;
import miningsim.player.PlayerSnapshot;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerCrouchingTest {
    private World floor() {
        var w = new World(160, 100);
        for (int x=0; x<w.width(); x++) w.set(x,80,Material.WOOD);
        return w;
    }
    private PlayerSnapshot tick(World w, PlayerSnapshot p, int d, boolean jump, boolean run, boolean crouch) {
        return PlayerMovement.tick(w,p,d,jump,run,crouch);
    }
    @Test void postureClearanceAndOverlap() {
        var w=floor(); var p=PlayerSnapshot.standing(30,80);
        assertEquals(18,p.height()); assertEquals(6,p.maxX()-p.minX());
        p=tick(w,p,0,true,false,true);
        assertEquals(PlayerSnapshot.Posture.CROUCHING,p.posture()); assertEquals(12,p.height());
        assertEquals(80,p.y()); assertEquals(0,p.velocityY());
        w.set(30,67,Material.WOOD);
        p=tick(w,p,0,true,false,false);
        assertEquals(PlayerSnapshot.Posture.CROUCHING,p.posture()); assertFalse(p.overlap()); assertEquals(80,p.y());
        w.set(30,67,Material.AIR); w.set(30,61,Material.WOOD);
        p=tick(w,p,0,false,false,false);
        assertEquals(PlayerSnapshot.Posture.STANDING,p.posture()); assertEquals(62,p.minY());
        p=tick(w,p,0,false,false,true); w.set(30,70,Material.WOOD);
        p=tick(w,p,0,false,false,true); assertTrue(p.overlap());
        assertEquals(PlayerSnapshot.Posture.CROUCHING,p.posture());
        var top=new World(50,50);
        var c=new PlayerSnapshot(20,12,PlayerSnapshot.Facing.RIGHT,PlayerSnapshot.Posture.CROUCHING,PlayerSnapshot.Lifecycle.ACTIVE);
        c=tick(top,c,0,false,false,false); assertEquals(PlayerSnapshot.Posture.CROUCHING,c.posture());
    }
    @Test void speedsAndJumpPriorities() {
        var w=floor(); var p=PlayerSnapshot.standing(30,80);
        for(int i=0;i<30;i++) p=tick(w,p,1,false,true,false);
        assertEquals(35,p.velocityX(),1e-9);
        p=tick(w,p,1,true,true,true); assertEquals(31,p.velocityX(),1e-9); assertEquals(0,p.velocityY());
        for(int i=0;i<20;i++) p=tick(w,p,1,false,true,true);
        assertEquals(10,p.velocityX(),1e-9);
        p=tick(w,p,1,true,true,false); assertEquals(PlayerSnapshot.Posture.STANDING,p.posture()); assertEquals(0,p.velocityY());
        p=tick(w,p,1,true,true,false); assertTrue(p.velocityY()<0);
        double old=p.velocityY(); p=tick(w,p,1,false,true,true); assertEquals(old+2,p.velocityY(),1e-9);
    }
    @Test void tunnelClearanceAndAutomaticStanding() {
        for(int clearance:new int[]{11,12,16}) {
            var w=floor(); for(int x=64;x<90;x++) w.set(x,79-clearance,Material.WOOD);
            var p=PlayerSnapshot.standing(50,80);
            for(int i=0;i<100;i++) {
                p=tick(w,p,1,false,false,true);
                assertTrue(PlayerPlacement.canPlace(w,p.x(),p.y(),p.posture()));
            }
            if(clearance==11) assertEquals(61,p.x(),1e-9);
            else { assertTrue(p.x()>64); p=tick(w,p,1,false,false,false); assertEquals(PlayerSnapshot.Posture.CROUCHING,p.posture());
                for(int i=0;i<200;i++) p=tick(w,p,1,false,false,false);
                assertEquals(PlayerSnapshot.Posture.STANDING,p.posture()); }
        }
    }
    @Test void crouchedStepsWallsAndCeiling() {
        for(int step:new int[]{1,2}) for(boolean blocked:new boolean[]{false,true}) {
            var w=floor();
            for(int x=64;x<80;x++) for(int y=80-step;y<80;y++) w.set(x,y,Material.WOOD);
            var p=PlayerSnapshot.standing(50,80);
            p=tick(w,p,0,false,false,true);
            if(blocked) for(int x=50;x<80;x++) w.set(x,67,Material.WOOD);
            for(int i=0;i<150;i++) {
                p=tick(w,p,1,false,true,true);
                assertTrue(PlayerPlacement.canPlace(w,p.x(),p.y(),p.posture()));
            }
            if(blocked) assertEquals(61,p.x(),1e-9);
            else assertTrue(p.x()>64);
        }
        var w=floor(); for(int y=40;y<80;y++) w.set(64,y,Material.WOOD);
        var p=PlayerSnapshot.standing(40,80);
        for(int i=0;i<200;i++) p=tick(w,p,1,false,true,true);
        assertEquals(61,p.x(),1e-9); assertEquals(80,p.y(),1e-9);
    }
    @Test void blockedStandKeepsCrouchSpeedAndThenWalk() {
        var w=floor(); var p=PlayerSnapshot.standing(30,80);
        p=tick(w,p,0,false,false,true);
        for(int x=0;x<100;x++) w.set(x,67,Material.WOOD);
        for(int i=0;i<30;i++) p=tick(w,p,1,false,true,false);
        assertEquals(10,p.velocityX(),1e-9); assertEquals(PlayerSnapshot.Posture.CROUCHING,p.posture());
        for(int x=0;x<100;x++) w.set(x,67,Material.AIR);
        for(int i=0;i<30;i++) p=tick(w,p,1,false,false,false);
        assertEquals(PlayerSnapshot.Posture.STANDING,p.posture()); assertEquals(20,p.velocityX(),1e-9);
    }
}
