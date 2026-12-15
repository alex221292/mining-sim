package miningsim;

import miningsim.block.FixedBlockSession;
import miningsim.block.FixedBlockWorld;
import miningsim.player.PlayerBurial;
import miningsim.player.PlayerMovement;
import miningsim.player.PlayerSnapshot;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BurialTest {
    @Test void areaAndCategories() {
        var w=new World(80,81,World.Mode.BEDROCK_ENABLED);
        var pose=PlayerSnapshot.Posture.STANDING;
        assertEquals(0,PlayerBurial.calculate(w,30,50,pose));
        for (var m:Material.values()) {
            if (m == Material.BEDROCK) continue; // immutable world boundary
            for(int y=32;y<50;y++) for(int x=27;x<33;x++) w.set(x,y,m);
            assertEquals(m.category()==Material.Category.GRANULAR ? 1 : 0,PlayerBurial.calculate(w,30,50,pose),1e-12,m.name());
        }
        for(int y=32;y<50;y++) for(int x=27;x<33;x++) w.set(x,y,Material.AIR);
        for(int y=32;y<41;y++) for(int x=27;x<33;x++) w.set(x,y,Material.SAND);
        assertEquals(0.5,PlayerBurial.calculate(w,30,50,pose));
        assertTrue(PlayerBurial.calculate(w,30,50.001,pose)<0.5);
        w.set(27,41,Material.SAND);
        assertTrue(PlayerBurial.calculate(w,30,50,pose)>0.5);
        w.set(27,41,Material.AIR);
        assertEquals(0.5,PlayerBurial.calculate(w,30,50,pose));
        for(int y=32;y<41;y++) for(int x=27;x<33;x++) w.set(x,y,Material.AIR);
        w.set(27,32,Material.SAND);
        assertEquals(0.25/108,PlayerBurial.calculate(w,30.5,50.5,pose),1e-12);
        assertEquals(0,PlayerBurial.calculate(w,34,50,pose));
    }

    @Test void transitionsAndInput() throws Exception {
        for(int size:new int[]{4,8}) for(var mode:FixedBlockSession.GameMode.values()) {
            var w=new World(80,81,World.Mode.BEDROCK_ENABLED);
            var s=new FixedBlockSession(w,19,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(30,50));
            s.playerInventory().addBulk(Material.SAND,miningsim.resource.OreComposition.EMPTY,1);
            var inventoryBefore=s.playerInventory().snapshot();
            s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            s.playerInput(false,true,true,true,true);
            s.setGameMode(mode);
            for(int y=32;y<50;y++) for(int x=27;x<33;x++) w.set(x,y,Material.SOIL);
            // Contain the granular material without occupying the collider.
            for(int x=26;x<=33;x++) w.set(x,50,Material.WOOD);
            for(int y=31;y<50;y++) { w.set(26,y,Material.WOOD); w.set(33,y,Material.WOOD); }
            s.tick();
            assertEquals(PlayerSnapshot.Lifecycle.BURIED,s.player().lifecycle());
            assertEquals(inventoryBefore,s.playerInventory().snapshot());
            var p=s.player();
            assertEquals(0,p.velocityX()); assertEquals(0,p.velocityY());
            assertEquals(PlayerSnapshot.Posture.STANDING,p.posture());
            assertThrows(java.io.IOException.class,()->miningsim.persistence.FixedSessionIO.capture(s));
            s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            s.playerInput(true,false,true,true,true); s.tick();
            assertEquals(p.x(),s.player().x()); assertEquals(p.y(),s.player().y());
            assertEquals(p.posture(),s.player().posture()); assertEquals(p.facing(),s.player().facing());
            assertEquals(s.player(),PlayerMovement.tick(w,s.player(),1,1,true,true,true));
            for(int y=32;y<50;y++) for(int x=27;x<33;x++) w.set(x,y,Material.AIR);
            w.set(27,49,Material.WOOD);
            s.tick(); assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,s.player().lifecycle());
            assertTrue(s.player().overlap()); assertEquals(0,s.playerDirectionX());
            w.set(27,49,Material.AIR);
            for(int y=31;y<50;y++) w.set(33,y,Material.AIR);
            s.playerInput(false,true,false); s.tick();
            assertTrue(s.player().x()>p.x());
            assertTrue(s.removePlayer(s.playerRemovalConsent())); assertNull(s.player());
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(50,50));
        }
    }

    @Test void buriedCanBeCrushedAndFirstEventPersists() {
        for(int size:new int[]{4,8}) {
            var w=new World(80,81,World.Mode.BEDROCK_ENABLED);
            var s=new FixedBlockSession(w,19,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(28,60));
            for(int y=42;y<60;y++) for(int x=25;x<31;x++) w.set(x,y,Material.SOIL);
            for(int x=24;x<=31;x++) w.set(x,60,Material.WOOD);
            for(int y=42;y<60;y++) { w.set(24,y,Material.WOOD); w.set(31,y,Material.WOOD); }
            s.tick(); assertEquals(PlayerSnapshot.Lifecycle.BURIED,s.player().lifecycle());
            for(int y=42;y<60;y++) { w.set(24,y,Material.AIR); w.set(31,y,Material.AIR); }
            assertTrue(s.blocks().place(24,size==4?36:32,false));
            for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) s.blocks().step();
            for(int i=0;i<30 && s.crushing()==null;i++) s.tick();
            assertNotNull(s.crushing()); var event=s.crushing();
            assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,s.player().lifecycle());
            for(int y=42;y<60;y++) for(int x=25;x<31;x++) if(s.blocks().blockAt(x,y)==null) w.set(x,y,Material.AIR);
            for(int i=0;i<3;i++) s.tick();
            assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,s.player().lifecycle());
            assertEquals(event,s.crushing());
        }
    }

    @Test void actualCrouchedColliderAndPausedCommands() {
        for(int size:new int[]{4,8}) {
            var w=new World(80,81,World.Mode.BEDROCK_ENABLED);
            var s=new FixedBlockSession(w,42,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(30,50));
            for(int x=26;x<=33;x++) w.set(x,50,Material.WOOD);
            s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            s.playerInput(false,false,false,false,true); s.tick();
            assertEquals(PlayerSnapshot.Posture.CROUCHING,s.player().posture());
            s.enqueue(()-> { for(int y=44;y<50;y++) for(int x=27;x<33;x++) w.set(x,y,Material.SOIL); });
            s.applyCommands();
            assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,s.player().lifecycle());
            s.playerInput(false,false,false,false,false);
            s.tick();
            assertEquals(0.5,s.playerBurial());
            assertEquals(PlayerSnapshot.Lifecycle.BURIED,s.player().lifecycle());
            assertEquals(PlayerSnapshot.Posture.CROUCHING,s.player().posture());
            s.enqueue(()-> { for(int y=44;y<50;y++) for(int x=27;x<33;x++) w.set(x,y,Material.AIR); });
            s.applyCommands();
            assertEquals(PlayerSnapshot.Lifecycle.BURIED,s.player().lifecycle());
            s.tick(); assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,s.player().lifecycle());
        }
    }

    @Test void worldAndOreAreIndependentOfPlayerAndReplay() {
        for(int size:new int[]{4,8}) {
            var a=new FixedBlockSession(new World(80,81,World.Mode.BEDROCK_ENABLED),37,size);
            var b=new FixedBlockSession(new World(80,81,World.Mode.BEDROCK_ENABLED),37,size);
            var c=new FixedBlockSession(new World(80,81,World.Mode.BEDROCK_ENABLED),37,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,a.spawnPlayer(30,50));
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,c.spawnPlayer(30,50));
            var ore=miningsim.resource.OreComposition.of(new miningsim.resource.OreComposition.Component(miningsim.resource.OreId.IRON,1234));
            for(var s:new FixedBlockSession[]{a,b,c}) {
                for(int y=32;y<50;y++) for(int x=27;x<33;x++) {
                    s.world().set(x,y,Material.GRANITE_GRIT); s.world().setGritOre(x,y,ore);
                }
            }
            for(int i=0;i<8;i++) {
                a.tick(); b.tick(); c.tick();
                assertEquals(a.player(),c.player()); assertEquals(a.playerBurial(),c.playerBurial());
                assertEquals(a.blocks().blocks(),b.blocks().blocks());
                for(int y=0;y<81;y++) for(int x=0;x<80;x++) {
                    assertEquals(a.world().get(x,y),b.world().get(x,y));
                    if(a.world().get(x,y).isGrit()) assertEquals(a.world().gritOre(x,y),b.world().gritOre(x,y));
                }
            }
            int count=0;
            for(int y=0;y<81;y++) for(int x=0;x<80;x++) if(a.world().get(x,y).isGrit()) {
                count++; assertEquals(ore,a.world().gritOre(x,y));
            }
            assertEquals(108,count);
        }
    }
}
