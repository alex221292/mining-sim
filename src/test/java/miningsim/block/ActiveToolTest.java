package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import miningsim.item.ItemId;
import miningsim.persistence.FixedSessionIO;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class ActiveToolTest {
    private FixedBlockSession session() {
        var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(20,30)); return s;
    }
    private long add(FixedBlockSession s, Inventory inv, String name) {
        assertEquals(1,s.spawnPlayerItem(inv,new ItemId("miningsim:"+name),1).added());
        return inv.view().slots().getLast().instance().instanceId();
    }
    @Test void exactIdentityReplacementAndLifecycle() {
        var s=session(); var p=s.playerInventory(); assertEquals(0,s.activeToolId());
        long a=add(s,p,"iron_pickaxe"), b=add(s,p,"iron_pickaxe"), c=add(s,p,"iron_shovel"), lamp=add(s,p,"headlamp");
        assertEquals(1,s.spawnItem(new ItemId("miningsim:iron_shovel"),1).added());
        long other=s.inventory().view().slots().getFirst().instance().instanceId();
        var before=p.snapshot(); long allocator=s.itemAllocatorState();
        assertFalse(s.equipTool(p,lamp)); assertFalse(s.equipTool(p,other)); assertFalse(s.equipTool(p,999));
        assertTrue(s.equipTool(p,a)); assertTrue(s.equipTool(p,b)); assertEquals(b,s.activeTool().instanceId());
        assertFalse(s.unequipTool(p,a)); assertTrue(s.equipTool(p,c));
        assertEquals(before,p.snapshot()); assertEquals(allocator,s.itemAllocatorState());
        s.setGameMode(FixedBlockSession.GameMode.PLAYER); s.setGameMode(FixedBlockSession.GameMode.SANDBOX); assertEquals(c,s.activeToolId());
        assertEquals(Inventory.Status.NOT_FOUND,p.removeInstance(19).status()); assertEquals(c,s.activeToolId());
        int slot=p.view().slots().stream().filter(v->v.instance()!=null && v.instance().instanceId()==c).findFirst().orElseThrow().index();
        assertEquals(Inventory.Status.SUCCESS,p.removeInstance(slot).status()); assertEquals(0,s.activeToolId());
        assertFalse(s.equipTool(p,c)); assertTrue(s.equipTool(p,a)); assertTrue(s.unequipTool(p,a));
        assertTrue(s.equipTool(p,b)); assertTrue(s.removePlayer(s.playerRemovalConsent()));
        assertEquals(0,s.activeToolId()); s.spawnPlayer(20,30); assertFalse(s.equipTool(p,b)); assertEquals(0,s.activeToolId());
    }
    @Test void saveAndRejectBadReferences(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var s=session(); var p=s.playerInventory(); long pick=add(s,p,"iron_pickaxe"), lamp=add(s,p,"headlamp");
        assertEquals(1,s.spawnItem(new ItemId("miningsim:iron_shovel"),1).added());
        long sandboxId=s.inventory().view().slots().getFirst().instance().instanceId();
        for(long id:new long[]{0,pick}) {
            if(id!=0) assertTrue(s.equipTool(p,id));
            var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out); byte[] bytes=out.toByteArray();
            var loaded=FixedSessionIO.read(new ByteArrayInputStream(bytes)).fixed();
            assertEquals(id,loaded.activeToolId()); assertEquals(p.snapshot(),loaded.playerInventory().snapshot());
            for(long invalid:new long[]{lamp,sandboxId,999,-1}) {
                byte[] bad=bytes.clone(); ByteBuffer.wrap(bad).putLong(bad.length-12,invalid);
                var crc=new CRC32(); crc.update(bad,0,bad.length-4); ByteBuffer.wrap(bad).putInt(bad.length-4,(int)crc.getValue());
                var path=dir.resolve("invalid.msim"); java.nio.file.Files.write(path,bad);
                assertThrows(IOException.class,()->FixedSessionIO.read(path));
                assertArrayEquals(bad,java.nio.file.Files.readAllBytes(path));
                assertEquals(id,s.activeToolId()); assertEquals(p.snapshot(),loaded.playerInventory().snapshot());
            }
        }
    }
}
