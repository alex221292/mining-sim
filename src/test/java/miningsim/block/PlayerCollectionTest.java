package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.player.BlockAccessibility;
import miningsim.player.PlayerSnapshot;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class PlayerCollectionTest {
    private static void equip(FixedBlockSession s) { var item=s.playerInventory().view().slots().stream().map(Inventory.Slot::instance).filter(i->i != null && i.itemId().value().equals("miningsim:iron_shovel")).findFirst().orElseThrow(); assertTrue(s.equipTool(s.playerInventory(),item.instanceId())); }
    private static void collectTicks(FixedBlockSession s) { for(int i=0;i<FixedBlockSession.PLAYER_COLLECT_TICKS;i++) s.tick(); }
    @Test void delayedSingleCellAndRetargetReset() {
        assertEquals(6,FixedBlockSession.PLAYER_COLLECT_TICKS);
        for(int size:new int[]{4,8}) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            for(int x=23;x<=26;x++) w.set(x,61,Material.WOOD);
            w.set(24,60,Material.SOIL); w.set(25,60,Material.SOIL);
            s.playerCollectPress(24,60);
            for(int i=0;i<FixedBlockSession.PLAYER_COLLECT_TICKS-1;i++) s.tick();
            assertEquals(0,s.playerInventory().count());
            s.playerCollectAim(25,60);
            for(int i=0;i<FixedBlockSession.PLAYER_COLLECT_TICKS-1;i++) s.tick();
            assertEquals(0,s.playerInventory().count()); s.tick();
            assertEquals(1,s.playerInventory().count()); assertEquals(Material.SOIL,w.get(24,60));
            assertEquals(Material.AIR,w.get(25,60));
        }
    }
    @Test void changedMaterialAndObstructionResetProgress() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        for(int x=23;x<=25;x++) w.set(x,61,Material.WOOD); w.set(24,60,Material.SOIL);
        s.playerCollectPress(24,60); for(int i=0;i<FixedBlockSession.PLAYER_COLLECT_TICKS-1;i++) s.tick();
        w.set(24,60,Material.SAND); s.tick(); assertEquals(0,s.playerInventory().count());
        w.set(24,59,Material.WOOD); s.tick(); w.set(24,59,Material.AIR);
        for(int i=0;i<FixedBlockSession.PLAYER_COLLECT_TICKS-1;i++) s.tick(); assertEquals(0,s.playerInventory().count());
        s.tick(); assertEquals(1,s.playerInventory().count(Material.SAND));
    }
    @Test void changedOreAndReleaseResetProgress() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        for(int x=23;x<=25;x++) w.set(x,61,Material.WOOD);
        var a=OreComposition.of(new OreComposition.Component(OreId.IRON,100));
        var b=OreComposition.of(new OreComposition.Component(OreId.GOLD,99));
        w.set(24,60,Material.GRANITE_GRIT); w.setGritOre(24,60,a);
        s.playerCollectPress(24,60); for(int i=0;i<FixedBlockSession.PLAYER_COLLECT_TICKS-1;i++) s.tick();
        w.setGritOre(24,60,b); s.tick(); assertEquals(0,s.playerInventory().count());
        s.playerCollectRelease(); s.playerCollectPress(24,60);
        for(int i=0;i<FixedBlockSession.PLAYER_COLLECT_TICKS-1;i++) s.tick(); assertEquals(0,s.playerInventory().count());
        s.tick(); assertEquals(1,s.playerInventory().count(Material.GRANITE_GRIT,b));
    }
    @Test void topBoundaryAndReachAreExplicit() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED);
        var p=PlayerSnapshot.standing(20.5,33);
        assertEquals(BlockAccessibility.Result.BLOCKED,BlockAccessibility.checkUpperCell(w,PlayerSnapshot.standing(20.5,14),20,0));
        assertEquals(BlockAccessibility.Result.ACCESSIBLE,BlockAccessibility.checkUpperCell(w,p,35,20));
        assertEquals(BlockAccessibility.Result.OUT_OF_REACH,BlockAccessibility.checkUpperCell(w,p,36,20));
    }

    @Test void playerCollectionUsesPlayerInventoryAndCancellation() {
        for(int size:new int[]{4,8}) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
            assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
            for(int x=23;x<=25;x++) w.set(x,61,Material.WOOD);
            w.set(24,60,Material.SAND);
            s.playerCollectPress(24,60); collectTicks(s);
            assertEquals(1,s.playerInventory().count()); assertEquals(0,s.inventory().count());
            s.clearPlayerInput(); w.set(24,60,Material.SOIL); s.playerCollectPress(24,60); s.tick();
            assertEquals(1,s.playerInventory().count());
            s.playerCollectRelease(); s.playerCollectPress(24,60); collectTicks(s);
            assertEquals(2,s.playerInventory().count());
        }
    }

    @Test void upperLayerIsSnapshottedAndOreIsPreserved() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
        assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
        var a=OreComposition.of(new OreComposition.Component(OreId.IRON,100));
        var b=OreComposition.of(new OreComposition.Component(OreId.GOLD,7));
        w.set(24,62,Material.WOOD); w.set(23,61,Material.WOOD); w.set(25,61,Material.WOOD); w.set(23,62,Material.WOOD); w.set(25,62,Material.WOOD);
        w.set(24,61,Material.GRANITE_GRIT); w.setGritOre(24,61,b);
        w.set(24,60,Material.GRANITE_GRIT); w.setGritOre(24,60,a);
        s.playerCollectPress(24,60); collectTicks(s);
        assertEquals(1,s.playerInventory().count(Material.GRANITE_GRIT,a));
        assertEquals(0,s.playerInventory().count(Material.GRANITE_GRIT,b));
        assertEquals(b,w.gritOre(24,61));
        s.playerCollectAim(24,61); collectTicks(s); assertEquals(1,s.playerInventory().count(Material.GRANITE_GRIT,b));
    }

    @Test void waterPassesAndSolidObstructsCellSurface() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var p=PlayerSnapshot.standing(20.5,33);
        w.set(25,19,Material.WATER);
        assertEquals(BlockAccessibility.Result.ACCESSIBLE,BlockAccessibility.checkUpperCell(w,p,25,20));
        w.set(25,19,Material.SAND);
        assertEquals(BlockAccessibility.Result.BLOCKED,BlockAccessibility.checkUpperCell(w,p,25,20));
        w.set(25,19,Material.AIR); w.set(23,20,Material.WOOD);
        assertEquals(BlockAccessibility.Result.BLOCKED,BlockAccessibility.checkUpperCell(w,p,25,20));
    }

    @Test void singleCellAndMassRefusalPreserveMatter() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
        s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        for(int x=22;x<=26;x++) { w.set(x,60,Material.SAND); w.set(x,61,Material.WOOD); }
        s.playerCollectPress(24,60); collectTicks(s);
        assertEquals(1,s.playerInventory().count());
        s.playerCollectRelease(); s.playerInventory().clearBulk();
        s.playerInventory().addBulk(Material.SAND,OreComposition.EMPTY,1000);
        var ore=OreComposition.of(new OreComposition.Component(OreId.GOLD,123));
        w.set(24,60,Material.GRANITE_GRIT); w.setGritOre(24,60,ore);
        var before=s.playerInventory().snapshot();
        s.playerCollectPress(24,60); collectTicks(s);
        assertEquals(MaterialCollection.Result.NO_MASS,s.playerCollectResult());
        assertEquals(before,s.playerInventory().snapshot());
        assertEquals(Material.GRANITE_GRIT,w.get(24,60)); assertEquals(ore,w.gritOre(24,60));
    }

    @Test void everySupportedMaterialAndBothSizesUseThePlayerStore() {
        for (int size:new int[]{4,8}) for (Material material:new Material[]{Material.SAND,Material.SOIL,Material.GRAVEL,
                Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT}) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            w.set(24,60,material); for(int x=23;x<=25;x++) w.set(x,61,Material.WOOD);
            var ore=material.isGrit()?OreComposition.of(new OreComposition.Component(OreId.IRON,123)):OreComposition.EMPTY;
            if(material.isGrit()) w.setGritOre(24,60,ore);
            s.playerCollectPress(24,60); collectTicks(s);
            assertEquals(1,s.playerInventory().count(material,ore),material.toString());
            assertEquals(0,s.inventory().count()); assertEquals(Material.AIR,w.get(24,60));
        }
    }

    @Test void volumeLimitAndPartialRoomAreAtomic() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        assertEquals(3,s.spawnPlayerItem(s.playerInventory(),new miningsim.item.ItemId("miningsim:wooden_beam"),3).added());
        assertEquals(6,s.spawnPlayerItem(s.playerInventory(),new miningsim.item.ItemId("miningsim:steel_plate"),6).added());
        var ore=OreComposition.of(new OreComposition.Component(OreId.GOLD,99));
        w.set(24,60,Material.GRANITE_GRIT); w.setGritOre(24,60,ore); for(int x=23;x<=25;x++) w.set(x,61,Material.WOOD);
        var before=s.playerInventory().snapshot(); s.playerCollectPress(24,60); collectTicks(s);
        assertEquals(MaterialCollection.Result.NO_VOLUME,s.playerCollectResult());
        assertEquals(before,s.playerInventory().snapshot()); assertEquals(ore,w.gritOre(24,60));
        s.tick(); assertEquals(before,s.playerInventory().snapshot()); assertEquals(ore,w.gritOre(24,60));
    }

    @Test void reachAndSingleTargetArePerCellAndDeterministic() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        w.set(32,52,Material.SAND); w.set(33,52,Material.SOIL);
        for(int x=31;x<=34;x++) w.set(x,53,Material.WOOD);
        s.playerCollectPress(32,52); collectTicks(s);
        assertEquals(1,s.playerInventory().count(Material.SAND)); assertEquals(0,s.playerInventory().count(Material.SOIL));
        assertEquals(Material.SOIL,w.get(33,52));

        var w2=new World(64,65,World.Mode.BEDROCK_ENABLED); var t=new FixedBlockSession(w2,42,8);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,t.spawnPlayer(18,64)); equip(t); t.setGameMode(FixedBlockSession.GameMode.PLAYER);
        for(int x=21;x<=27;x++) { w2.set(x,60,Material.SAND); w2.set(x,61,Material.WOOD); }
        w2.set(20,61,Material.WOOD); w2.set(28,61,Material.WOOD);
        t.playerCollectPress(24,60); collectTicks(t);
        assertEquals(1,t.playerInventory().count()); assertEquals(Material.AIR,w2.get(24,60));
        for(int x:new int[]{21,22,23,25,26,27}) assertEquals(Material.SAND,w2.get(x,60));
    }

    @Test void commandUsesCurrentCellRatherThanPressedCell() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        w.set(24,60,Material.SAND); w.set(24,61,Material.WOOD);
        s.enqueue(()->s.playerCollectPress(24,60)); s.enqueue(()->w.set(24,60,Material.WATER)); s.tick();
        assertEquals(0,s.playerInventory().count());
    }

    @Test void visibleAndOccludedTargetsAreCheckedIndividually() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        for(int y=50;y<60;y++) w.set(25,y,Material.WOOD);
        for(int x=23;x<=27;x++) w.set(x,61,Material.WOOD);
        w.set(24,60,Material.SAND); w.set(26,60,Material.SOIL);
        s.playerCollectPress(24,60); collectTicks(s);
        assertEquals(1,s.playerInventory().count(Material.SAND)); assertEquals(0,s.playerInventory().count(Material.SOIL));
        s.playerCollectAim(26,60); collectTicks(s); assertEquals(0,s.playerInventory().count(Material.SOIL));
        assertEquals(Material.SOIL,w.get(26,60));
    }

    @Test void collectionRequiresAirOrWaterImmediatelyAbove() {
        for(Material above:new Material[]{Material.AIR,Material.WATER,Material.WOOD,Material.SAND}) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            for(int x=23;x<=25;x++) w.set(x,61,Material.WOOD);
            w.set(24,60,Material.GRANITE_GRIT); w.set(24,59,above);
            s.playerCollectPress(24,60); collectTicks(s);
            assertEquals(above==Material.AIR || above==Material.WATER?1:0,s.playerInventory().count(Material.GRANITE_GRIT),above.toString());
        }
    }

    @Test void deterministicReplayIncludesInventoriesCellsAndOre() {
        for(int size:new int[]{4,8}) {
            var a=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),19,size);
            var b=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),19,size);
            var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,321));
            for(var s:new FixedBlockSession[]{a,b}) {
                assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
                for(int x=21;x<=28;x++) { s.world().set(x,61,Material.WOOD); s.world().set(x,60,Material.GRANITE_GRIT); s.world().setGritOre(x,60,ore); }
                s.playerCollectPress(24,60);
            }
            for(int i=0;i<5;i++) {
                a.tick(); b.tick(); assertEquals(a.playerInventory().snapshot(),b.playerInventory().snapshot());
                assertEquals(a.inventory().snapshot(),b.inventory().snapshot()); assertEquals(a.player(),b.player());
                for(int y=50;y<65;y++) for(int x=15;x<35;x++) {
                    assertEquals(a.world().get(x,y),b.world().get(x,y)); assertEquals(a.world().gritOre(x,y),b.world().gritOre(x,y));
                }
            }
        }
    }

    @Test void partiallyAvailableMassAcceptsOnlyWhatFits() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        assertEquals(27,s.playerInventory().addBulk(Material.SAND,OreComposition.EMPTY,27).accepted());
        for(int x=23;x<=26;x++) w.set(x,61,Material.WOOD);
        w.set(24,60,Material.SAND); w.set(25,60,Material.SAND);
        s.playerCollectPress(24,60); collectTicks(s); s.playerCollectAim(25,60); collectTicks(s);
        assertEquals(28,s.playerInventory().count()); assertEquals(Material.AIR,w.get(24,60));
        assertEquals(Material.SAND,w.get(25,60)); assertEquals(MaterialCollection.Result.NO_MASS,s.playerCollectResult());
    }

    @Test void cornerTraversalMatchesBlockRules() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var p=PlayerSnapshot.standing(20,33);
        assertEquals(BlockAccessibility.Result.ACCESSIBLE,BlockAccessibility.checkUpperCell(w,p,24,23));
        w.set(23,21,Material.SAND);
        assertEquals(BlockAccessibility.Result.ACCESSIBLE,BlockAccessibility.checkUpperCell(w,p,24,23));
        w.set(22,22,Material.WOOD);
        assertEquals(BlockAccessibility.Result.BLOCKED,BlockAccessibility.checkUpperCell(w,p,24,23));
        w.set(23,21,Material.WATER);
        assertEquals(BlockAccessibility.Result.ACCESSIBLE,BlockAccessibility.checkUpperCell(w,p,24,23));
    }

    @Test void burialCancelsHoldAndRecoveryDoesNotRestartIt() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        s.playerCollectPress(24,60);
        for(int y=46;y<64;y++) { for(int x=15;x<21;x++) w.set(x,y,Material.SOIL); w.set(14,y,Material.WOOD); w.set(21,y,Material.WOOD); }
        s.tick(); assertEquals(PlayerSnapshot.Lifecycle.BURIED,s.player().lifecycle());
        for(int y=46;y<64;y++) for(int x=14;x<=21;x++) w.set(x,y,Material.AIR);
        s.tick(); assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,s.player().lifecycle());
        for(int x=23;x<=25;x++) w.set(x,61,Material.WOOD); w.set(24,60,Material.SAND);
        s.tick(); assertEquals(0,s.playerInventory().count());
        s.playerCollectRelease(); s.playerCollectPress(24,60); collectTicks(s); assertEquals(1,s.playerInventory().count());
    }

    @Test void crushedPlayerCannotCollect() {
        var w=new World(80,81,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,19,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(26,33)); equip(s);
        assertTrue(s.blocks().place(24,32,false));
        for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) s.blocks().step();
        s.setGameMode(FixedBlockSession.GameMode.PLAYER); s.tick();
        assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,s.player().lifecycle());
        w.set(32,32,Material.SAND); s.playerCollectPress(32,32); s.tick();
        assertEquals(0,s.playerInventory().count());
    }
}
