package miningsim;

import miningsim.player.PlayerMovement;
import miningsim.player.PlayerPlacement;
import miningsim.player.PlayerSnapshot;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerMovementTest {
    @Test void runningTransitionsAndAirControl() {
        for(int d:new int[]{-1,1}) {
            var w=new World(400,100); for(int x=0;x<400;x++) w.set(x,80,Material.WOOD);
            var p=PlayerSnapshot.standing(200,80);
            for(int i=0;i<20;i++) p=PlayerMovement.tick(w,p,d,false,false);
            assertEquals(20*d,p.velocityX(),1e-9);
            p=PlayerMovement.tick(w,p,d,false,true); assertEquals((20+160.0/60)*d,p.velocityX(),1e-9);
            for(int i=0;i<30;i++) { p=PlayerMovement.tick(w,p,d,false,true); assertTrue(Math.abs(p.velocityX())<=35); }
            assertEquals(35*d,p.velocityX(),1e-9);
            p=PlayerMovement.tick(w,p,d,true,true); assertEquals(35*d,p.velocityX(),1e-9); double min=p.y();
            p=PlayerMovement.tick(w,p,d,false,false); assertEquals(31*d,p.velocityX(),1e-9);
            p=PlayerMovement.tick(w,p,-d,false,true); assertEquals(27*d,p.velocityX(),1e-9);
            for(int i=0;i<60 && !p.grounded();i++) { min=Math.min(min,p.y()); p=PlayerMovement.tick(w,p,0,false,true); }
            assertEquals(5,80-min,.01);
            for(int i=0;i<30;i++) p=PlayerMovement.tick(w,p,0,false,true);
            assertEquals(0,p.velocityX(),1e-9);
        }
    }
    @Test void runningStepsWallsAndBoundaries() {
        for(int d:new int[]{-1,1}) for(int height:new int[]{1,2,3,4,8}) {
            var w=floor(); int edge=d>0?60:40;
            for(int y=80-height;y<80;y++) for(int x=edge;x<edge+4;x++) w.set(x,y,Material.WOOD);
            var p=PlayerSnapshot.standing(d>0?48:56,80);
            for(int i=0;i<80;i++) { p=PlayerMovement.tick(w,p,d,false,true); assertTrue(PlayerPlacement.canPlace(w,p.x(),p.y())); }
            if(height<=2) assertTrue(d>0?p.x()>60:p.x()<44);
            else assertEquals(d>0?57:47,p.x(),1e-9);
        }
        var w=floor(); var p=PlayerSnapshot.standing(64,80);
        for(int i=0;i<300;i++) p=PlayerMovement.tick(w,p,1,false,true);
        assertEquals(125,p.x(),1e-9);
        for(int i=0;i<300;i++) p=PlayerMovement.tick(w,p,-1,false,true);
        assertEquals(3,p.x(),1e-9);
    }
    @Test void runningJumpAgainstFixedBlocks() {
        for(int size:new int[]{4,8}) for(int direction:new int[]{-1,1}) {
            var w=new World(200,121,World.Mode.BEDROCK_ENABLED);
            for(int x=0;x<w.width();x++) w.set(x,80,Material.WOOD);
            var session=new miningsim.block.FixedBlockSession(w,1,size);
            assertTrue(session.blocks().place(96,80-size,false));
            var p=PlayerSnapshot.standing(direction>0?75:96+size+21,80);
            for(int i=0;i<20;i++) p=PlayerMovement.tick(w,p,direction,false,true);
            boolean mounted=false;
            for(int i=0;i<90;i++) {
                p=PlayerMovement.tick(w,p,direction,i==0,true);
                assertTrue(PlayerPlacement.canPlace(w,p.x(),p.y()));
                if(p.grounded() && p.y()==80-size) mounted=true;
            }
            assertEquals(size==4,mounted,"size="+size+" direction="+direction);
        }
    }
    @Test void runningCeilingSeamAndPlatformEdge() {
        var w=floor();
        for(int x=57;x<61;x++) w.set(x,79,Material.WOOD);
        for(int x=45;x<70;x++) w.set(x,61,Material.WOOD);
        var p=PlayerSnapshot.standing(45,80);
        for(int i=0;i<60;i++) p=PlayerMovement.tick(w,p,1,false,true);
        assertEquals(54,p.x(),1e-9); assertEquals(80,p.y(),1e-9);
        var seam=floor(); for(int y=40;y<80;y++) seam.set(64,y,Material.WOOD);
        p=PlayerSnapshot.standing(45,80);
        for(int i=0;i<80;i++) p=PlayerMovement.tick(seam,p,1,false,true);
        assertEquals(61,p.x(),1e-9);
        var platform=new World(128,100); for(int x=20;x<40;x++) platform.set(x,80,Material.WOOD);
        p=PlayerSnapshot.standing(30,80);
        for(int i=0;i<60;i++) p=PlayerMovement.tick(platform,p,1,false,true);
        assertFalse(p.grounded()); assertTrue(p.y()>80);
        var ceiling=floor(); for(int x=20;x<100;x++) ceiling.set(x,60,Material.WOOD);
        p=PlayerSnapshot.standing(30,80); for(int i=0;i<15;i++) p=PlayerMovement.tick(ceiling,p,1,false,true);
        boolean touched=false;
        for(int i=0;i<40;i++) { p=PlayerMovement.tick(ceiling,p,1,i==0,true); if(p.y()==79 && p.velocityY()==0) touched=true; }
        assertTrue(touched);
    }
    private World floor() {
        var w = new World(128, 100);
        for (int x = 0; x < w.width(); x++) w.set(x, 80, Material.WOOD);
        return w;
    }
    private PlayerSnapshot tick(World w, PlayerSnapshot p, int d, boolean jump) {
        return PlayerMovement.tick(w, p, d, jump);
    }
    @Test void accelerationBrakingAndFacing() {
        var w = floor(); var p = PlayerSnapshot.standing(30, 80);
        for (int i=0;i<30;i++) p=tick(w,p,1,false);
        assertEquals(20,p.velocityX(),1e-9); assertEquals(PlayerSnapshot.Facing.RIGHT,p.facing());
        assertNotEquals(Math.rint(p.x()),p.x());
        p=tick(w,p,-1,false); assertTrue(p.velocityX()<20); assertEquals(PlayerSnapshot.Facing.LEFT,p.facing());
        for(int i=0;i<30;i++) p=tick(w,p,0,false);
        assertEquals(0,p.velocityX(),1e-9); assertEquals(PlayerSnapshot.Facing.LEFT,p.facing());
    }
    @Test void fallingWaterSupportAndOverlap() {
        var w=floor(); w.set(30,60,Material.WATER); var p=PlayerSnapshot.standing(30,50);
        p=tick(w,p,0,false); assertEquals(2,p.velocityY(),1e-9);
        for(int i=0;i<100 && !p.grounded();i++) p=tick(w,p,0,false);
        assertEquals(80,p.y(),1e-9); assertTrue(p.grounded());
        w.set(30,70,Material.WOOD); p=tick(w,p,1,false);
        assertTrue(p.overlap()); assertEquals(0,p.velocityX()); assertEquals(Material.WOOD,w.get(30,70));
        w.set(30,70,Material.AIR); p=tick(w,p,1,false); assertFalse(p.overlap()); assertTrue(p.velocityX()>0);
    }
    @Test void sweptWallsFloorAndCeiling() {
        var w=floor(); for(int y=30;y<80;y++) w.set(50,y,Material.WOOD);
        var base=PlayerSnapshot.standing(43,70);
        var p=new PlayerSnapshot(base.x(),base.y(),base.facing(),base.posture(),base.lifecycle(),1000,0,false,false);
        p=tick(w,p,1,false); assertEquals(47,p.x(),1e-9); assertEquals(0,p.velocityX());
        p=new PlayerSnapshot(20,77,base.facing(),base.posture(),base.lifecycle(),0,200,false,false);
        p=tick(w,p,0,false); assertEquals(80,p.y(),1e-9); assertTrue(p.grounded());
        w.set(20,25,Material.WOOD);
        p=new PlayerSnapshot(20,50,base.facing(),base.posture(),base.lifecycle(),0,-1000,false,false);
        p=tick(w,p,0,false); assertEquals(44,p.y(),1e-9); assertEquals(0,p.velocityY());
        assertTrue(PlayerPlacement.canPlace(w,p.x(),p.y()));
    }
    @Test void stepsBothDirections() {
        for(int direction:new int[]{-1,1}) for(int height:new int[]{1,2,3,4,8}) {
            var w=floor(); int edge=direction>0?60:40;
            for(int y=80-height;y<80;y++) for(int x=edge;x<edge+4;x++) w.set(x,y,Material.WOOD);
            var p=PlayerSnapshot.standing(direction>0?55:49,80);
            for(int i=0;i<90;i++) p=tick(w,p,direction,false);
            if(height<=2) assertTrue(direction>0?p.x()>60:p.x()<44,"direction="+direction+" height="+height+" "+p);
            else assertEquals(direction>0?57:47,p.x(),1e-9,"direction="+direction+" height="+height);
        }
    }
    @Test void jumpHeightAndLanding() {
        var w=floor(); var p=PlayerSnapshot.standing(30,80); double min=80;
        p=tick(w,p,0,true);
        int ticks=1;
        while(ticks<120 && !p.grounded()) { min=Math.min(min,p.y()); p=tick(w,p,0,false); ticks++; }
        System.out.println("Measured jump height: "+(80-min));
        assertEquals(35,ticks);
        assertEquals(5,80-min,.01); assertTrue(p.grounded()); assertEquals(80,p.y(),1e-9);
    }
    @Test void fourCellBlockJumpAndLanding() {
        var w=new World(128,101,World.Mode.BEDROCK_ENABLED);
        for(int x=0;x<w.width();x++) w.set(x,80,Material.WOOD);
        var session=new miningsim.block.FixedBlockSession(w,1,4);
        assertTrue(session.blocks().place(60,76,false));
        for(int direction:new int[]{-1,1}) for(int scenario=0;scenario<4;scenario++) {
            double start=direction>0?(scenario==2?57:scenario==0?54.5:52):(scenario==2?67:scenario==0?69.5:72);
            var p=PlayerSnapshot.standing(start,80);
            if(scenario==1 || scenario==3) for(int i=0;i<(scenario==1?4:8);i++) p=tick(w,p,direction,false);
            boolean reached=false;
            for(int i=0;i<120;i++) {
                int input=(scenario==0 && i<4)?0:reached?0:direction;
                p=tick(w,p,input,i==0);
                assertTrue(PlayerPlacement.canPlace(w,p.x(),p.y()));
                if(direction>0?p.x()>57:p.x()<67) reached=true;
                if(reached && p.grounded() && p.y()==76) break;
            }
            assertTrue(reached && p.grounded() && p.y()==76,"direction="+direction+" scenario="+scenario+" "+p);
        }
    }
    @Test void eightCellBlockCannotBeJumped() {
        var w=new World(128,97,World.Mode.BEDROCK_ENABLED);
        for(int x=0;x<w.width();x++) w.set(x,80,Material.WOOD);
        var session=new miningsim.block.FixedBlockSession(w,1,8);
        assertTrue(session.blocks().place(64,72,false));
        var p=PlayerSnapshot.standing(56,80);
        for(int i=0;i<90;i++) { p=tick(w,p,1,i==0); assertTrue(PlayerPlacement.canPlace(w,p.x(),p.y())); }
        assertEquals(61,p.x(),1e-9); assertEquals(80,p.y(),1e-9); assertTrue(p.grounded());
    }
    @Test void lowCeilingAndPartialSupport() {
        var w=floor();
        for(int x=57;x<61;x++) w.set(x,79,Material.WOOD);
        for(int x=50;x<65;x++) w.set(x,61,Material.WOOD);
        var p=PlayerSnapshot.standing(54,80);
        for(int i=0;i<20;i++) p=tick(w,p,1,false);
        assertEquals(54,p.x(),1e-9);
        var partial=new World(80,80); partial.set(33,50,Material.WOOD);
        assertTrue(PlayerMovement.grounded(partial,30.5,50));
        assertFalse(PlayerMovement.grounded(partial,30,50));
        partial.set(33,50,Material.WATER); assertFalse(PlayerMovement.grounded(partial,30.5,50));
    }
    @Test void worldBoundariesAndChunkSeam() {
        var w=new World(128,100); var b=PlayerSnapshot.standing(4,40);
        var p=new PlayerSnapshot(4,40,b.facing(),b.posture(),b.lifecycle(),-1000,-2000,false,false);
        p=tick(w,p,-1,false); assertEquals(3,p.x()); assertEquals(18,p.y());
        p=new PlayerSnapshot(124,99,b.facing(),b.posture(),b.lifecycle(),1000,200,false,false);
        p=tick(w,p,1,false); assertEquals(125,p.x()); assertEquals(100,p.y()); assertTrue(p.grounded());
        w.set(64,40,Material.WOOD);
        p=new PlayerSnapshot(58,50,b.facing(),b.posture(),b.lifecycle(),1000,0,false,false);
        p=tick(w,p,1,false); assertEquals(61,p.x()); assertEquals(0,p.velocityX());
    }
    @Test void removingSupportStartsFallAndAirJumpIsIgnored() {
        var w=floor(); var p=PlayerSnapshot.standing(30,80);
        p=tick(w,p,0,false); assertTrue(p.grounded());
        for(int x=26;x<=34;x++) w.set(x,80,Material.AIR);
        p=tick(w,p,0,true); assertFalse(p.grounded()); assertTrue(p.velocityY()>0);
        double before=p.y(); p=tick(w,p,1,true);
        assertTrue(p.y()>before); assertTrue(p.velocityX()>0);
    }
    @Test void ceilingCancelsJump() {
        var w=floor(); for(int x=27;x<33;x++) w.set(x,60,Material.WOOD);
        var p=PlayerSnapshot.standing(30,80); boolean touched=false;
        for(int i=0;i<60;i++) {
            p=tick(w,p,0,i==0);
            if(p.y()==79 && p.velocityY()==0) touched=true;
            if(i>1 && p.grounded()) break;
        }
        assertTrue(touched); assertTrue(p.grounded());
    }
    @Test void granularLandingTerminalAndCeilingClearance() {
        var w=new World(128,500);
        for(int x=0;x<128;x++) w.set(x,480,Material.SAND);
        var p=PlayerSnapshot.standing(30,20); double max=0;
        for(int i=0;i<300 && !p.grounded();i++) { p=tick(w,p,0,false); max=Math.max(max,p.velocityY()); }
        assertEquals(200,max,1e-9); assertEquals(480,p.y(),1e-9); assertTrue(p.grounded());
        var step=floor();
        for(int y=78;y<80;y++) step.set(60,y,Material.WOOD);
        step.set(57,61,Material.WOOD);
        p=PlayerSnapshot.standing(54,80);
        for(int i=0;i<30;i++) p=tick(step,p,1,false);
        assertEquals(57,p.x(),1e-9); assertEquals(80,p.y(),1e-9);
    }
    @Test void fallingFromPlatformAndDirectionalBraking() {
        var w=new World(128,100);
        for(int x=20;x<40;x++) w.set(x,80,Material.WOOD);
        var p=PlayerSnapshot.standing(30,80);
        for(int i=0;i<60;i++) p=tick(w,p,1,false);
        assertFalse(p.grounded()); assertTrue(p.y()>80);
        var floor=floor(); p=PlayerSnapshot.standing(30,80);
        for(int i=0;i<20;i++) p=tick(floor,p,1,false);
        assertEquals(20,p.velocityX(),1e-9);
        p=tick(floor,p,-1,false); assertEquals(16,p.velocityX(),1e-9);
        for(int i=0;i<20;i++) p=tick(floor,p,-1,false);
        assertEquals(-20,p.velocityX(),1e-9);
    }
    @Test void noAirStepAndNoWallSupport() {
        var w=new World(128,100);
        for(int y=70;y<85;y++) w.set(60,y,Material.WOOD);
        var p=PlayerSnapshot.standing(57,78);
        for(int i=0;i<5;i++) p=tick(w,p,1,false);
        assertEquals(57,p.x(),1e-9); assertTrue(p.y()>78); assertFalse(p.grounded());
        assertFalse(PlayerMovement.grounded(w,57,78));
    }
    @Test void leftWallSweepsAndJumpCannotStepUp() {
        var w=floor();
        for(int y=40;y<80;y++) w.set(50,y,Material.WOOD);
        var base=PlayerSnapshot.standing(60,70);
        var p=new PlayerSnapshot(60,70,base.facing(),base.posture(),base.lifecycle(),-1000,0,false,false);
        p=tick(w,p,-1,false); assertEquals(54,p.x(),1e-9); assertEquals(0,p.velocityX());
        var step=floor(); step.set(60,79,Material.WOOD);
        p=PlayerSnapshot.standing(57,80); p=tick(step,p,1,true);
        assertEquals(57,p.x(),1e-9); assertTrue(p.y()<80); assertFalse(p.grounded());
    }
    @Test void deterministicReplayAndFractionalCoordinates() {
        var w=floor(); var a=PlayerSnapshot.standing(30.125,80); var b=a;
        for(int i=0;i<180;i++) {
            int direction=i%90<45?1:-1; boolean jump=i==10 || i==90;
            a=tick(w,a,direction,jump); b=tick(w,b,direction,jump);
            assertEquals(a,b); assertTrue(PlayerPlacement.canPlace(w,a.x(),a.y()));
        }
    }
}
