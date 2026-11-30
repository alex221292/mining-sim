package miningsim;

import miningsim.app.ToolGeometry;
import miningsim.app.CellTool;
import miningsim.app.Camera2D;
import miningsim.block.FixedBlockSession;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrecisionEditingTest {
    @Test void penAndBrushUseDiscreteGeometry() {
        var w=new World(32,33,World.Mode.BEDROCK_ENABLED);
        var s=new FixedBlockSession(w,1,4);
        s.penStroke(2,2,2,2,Material.SAND);
        assertEquals(Material.SAND,w.get(2,2));
        assertEquals(Material.AIR,w.get(3,2));
        s.penStroke(2,2,2,2,Material.AIR);
        assertEquals(Material.AIR,w.get(2,2));
        s.penStroke(3,5,20,5,Material.WATER);
        for(int x=3;x<=20;x++) { assertEquals(Material.WATER,w.get(x,5)); assertEquals(Material.AIR,w.get(x,6)); }
        s.paintCells(10,15,3,Material.GRAVEL);
        for(int dy=-3;dy<=3;dy++) for(int dx=-3;dx<=3;dx++)
            assertEquals(ToolGeometry.contains(dx,dy,3)?Material.GRAVEL:Material.AIR,w.get(10+dx,15+dy));
    }
    @Test void blockPreviewIsReadOnlyAndAgreesWithPlacement() {
        for(int size:new int[]{4,8}) {
            var w=new World(32,33,World.Mode.BEDROCK_ENABLED);
            var s=new FixedBlockSession(w,1,size); var b=s.blocks();
            var before=b.saveState();
            assertTrue(b.canPlace(1,1));
            assertEquals(before,b.saveState());
            assertTrue(b.place(1,1,false,Material.MARBLE));
            var block=b.blockAt(1,1);
            assertEquals(b.snapX(1),block.x()); assertEquals(b.snapY(1),block.y());
            assertFalse(b.canPlace(1,1));
            s.penStroke(1,1,1,1,Material.AIR);
            assertEquals(Material.MARBLE,w.get(1,1)); assertNotNull(b.blockAt(1,1));
            w.set(size+1,1,Material.WATER);
            assertFalse(b.canPlace(size+1,1));
            assertFalse(b.canPlace(-1,0));
        }
    }
    @Test void queuedEditsWaitForCommandBarrier() {
        var w=new World(16,17,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,1,4);
        s.enqueue(()->s.penStroke(2,2,2,2,Material.SAND));
        assertEquals(Material.AIR,w.get(2,2));
        s.applyCommandsAtSaveBarrier();
        assertEquals(Material.SAND,w.get(2,2)); assertEquals(0,s.cellularTicks());
    }
    @Test void allGranularMaterialsUseOneCellPen() {
        var w=new World(32,33,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,1,4);
        for(var material:new Material[]{Material.WATER,Material.SAND,Material.GRAVEL,Material.SOIL,
                Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT}) {
            s.penStroke(2,2,2,2,material);
            assertEquals(material,w.get(2,2)); assertEquals(Material.AIR,w.get(3,2));
        }
    }
    @Test void cameraTransformsAndToolChoiceRemainIndependent() {
        var camera=new Camera2D(); camera.pan(5.25,8.5);
        for(double zoom:new double[]{0.5,2,8,16}) {
            camera.zoomAt(zoom,12,15);
            assertEquals(13.25,camera.screenToWorldX(camera.worldToScreenX(13.25)),1e-9);
            assertEquals(17.75,camera.screenToWorldY(camera.worldToScreenY(17.75)),1e-9);
        }
        assertEquals(CellTool.PEN,CellTool.BRUSH.toggle());
        assertEquals(CellTool.BRUSH,CellTool.PEN.toggle());
    }
}
