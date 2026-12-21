package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SkyEditReproductionTest {
    @Test void entranceEditLeavesASequenceOfVisibleTilesPending() {
        var world=new World(128,96);
        for(int x=0;x<128;x++) world.set(x,10,Material.STONE);
        world.set(64,10,Material.AIR);
        var frame=new LightingFrame(); var camera=new Camera2D();
        for(int i=0;i<300 && (i==0 || frame.localSky().ready()!=frame.localSky().tileCount());i++)
            frame.prepare(true,false,false,world,null,null,camera,256,192,4);
        assertEquals(frame.localSky().tileCount(),frame.localSky().ready());
        world.set(64,10,Material.STONE);
        frame.prepare(true,false,false,world,null,null,camera,256,192,4);
        assertTrue(frame.localSky().ready()<frame.localSky().tileCount());
        assertTrue(frame.localSky().ready()>0);
        assertTrue(frame.localSky().calculations()<=LocalSky.FAST_BUDGET+1);
    }
}
