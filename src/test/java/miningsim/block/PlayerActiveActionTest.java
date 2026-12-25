package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.resource.OreComposition;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class PlayerActiveActionTest {
    @Test void equipmentAndValidatedDumpSelection() {
        for (int size : new int[]{4, 8}) {
            var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),42,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64));
            var inv=s.playerInventory(); var pick=inv.view().slots().get(0).instance(); var shovel=inv.view().slots().get(1).instance();
            s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            assertEquals(FixedBlockSession.PlayerAction.NONE,s.playerAction());
            assertTrue(s.equipTool(inv,pick.instanceId())); assertEquals(FixedBlockSession.PlayerAction.MINING,s.playerAction());
            assertTrue(s.equipTool(inv,shovel.instanceId())); assertEquals(FixedBlockSession.PlayerAction.COLLECT,s.playerAction());
            assertFalse(s.selectPlayerDump(inv,Material.SAND)); assertFalse(s.selectPlayerDump(s.inventory(),Material.SAND));
            inv.restoreFraction(Material.SAND,OreComposition.EMPTY,1); assertFalse(s.selectPlayerDump(inv,Material.WATER));
            assertTrue(s.selectPlayerDump(inv,Material.SAND)); assertEquals(FixedBlockSession.PlayerAction.DUMP,s.playerAction());
            s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<6;i++) s.tick();
            assertEquals(0,inv.count(Material.SAND)); assertEquals(FixedBlockSession.PlayerAction.COLLECT,s.playerAction());
            assertEquals(shovel.instanceId(),s.activeToolId());
            inv.restoreFraction(Material.SAND,OreComposition.EMPTY,1); assertTrue(s.selectPlayerDump(inv,Material.SAND));
            s.setGameMode(FixedBlockSession.GameMode.SANDBOX); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            assertNull(s.selectedDumpMaterial()); assertEquals(FixedBlockSession.PlayerAction.COLLECT,s.playerAction());
            assertTrue(s.removePlayer(s.playerRemovalConsent())); assertFalse(s.selectPlayerDump(inv,Material.SAND));
        }
    }
}
