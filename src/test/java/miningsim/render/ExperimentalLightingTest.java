package miningsim.render;

import miningsim.world.GeologyProfile;
import miningsim.world.World;
import miningsim.app.Camera2D;
import miningsim.player.PlayerSnapshot;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExperimentalLightingTest {
    @Test void frameUsesCurrentCellsRegardlessOfProfile() {
        var world=new World(1000,200,World.Mode.BEDROCK_ENABLED);
        int[] surface=new int[1000], stone=new int[1000];
        for(int x=0;x<1000;x++) { surface[x]=x%100; stone[x]=surface[x]; }
        var profile=new GeologyProfile(200,surface,stone);
        var frame=new LightingFrame(); var camera=new Camera2D();
        camera.restore(new Camera2D.View(50,10,2));
        frame.prepare(true,world,profile,PlayerSnapshot.standing(60,40),camera,20,20);
        assertEquals(12,frame.width()); assertEquals(49,frame.left());
        assertTrue(frame.columns().length>=12*12*2);
        assertEquals(199,frame.sky().firstOpaque(50));
        assertEquals(199,frame.sky().firstOpaque(51));
        assertEquals(60,frame.source().x()); assertEquals(31,frame.source().y());
        world.set(50,50,miningsim.world.Material.WOOD);
        frame.prepare(true,world,profile,null,camera,20,20);
        assertEquals(199,frame.sky().firstOpaque(50)); assertNull(frame.source());
        frame.prepare(true,world,null,null,camera,20,20); assertTrue(frame.hasProfile());
        java.util.Arrays.fill(surface,77); java.util.Arrays.fill(stone,77);
        frame.prepare(true,world,new GeologyProfile(200,surface,stone),null,camera,20,20);
        assertEquals(199,frame.sky().firstOpaque(50));
        camera.restore(new Camera2D.View(-100,0,2)); frame.prepare(true,world,profile,null,camera,20,20);
        assertFalse(frame.hasProfile()); assertEquals(0,frame.width());
    }

    @Test void sourceFalloffIsBoundedAndSmoothAtRadius() {
        var light = new ExperimentalLighting.Source(1, 2, 10, .65, 1, .92, .8);
        assertEquals(.65, ExperimentalLighting.falloff(light, 1, 2), 1e-12);
        assertEquals(0, ExperimentalLighting.falloff(light, 11, 2));
        assertEquals(0, ExperimentalLighting.falloff(light, 12, 2));
        assertEquals(0, ExperimentalLighting.falloff(null, 1, 2));
        assertNull(ExperimentalLighting.playerSource(null));
        assertThrows(IllegalArgumentException.class, () -> new ExperimentalLighting.Source(Double.NaN, 0, 1, 1, 1, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> ExperimentalLighting.falloff(light, Double.POSITIVE_INFINITY, 0));
        for (int i=0;i<=100;i++) assertTrue(Double.isFinite(ExperimentalLighting.falloff(light,i/10.0,2)));
    }
}
