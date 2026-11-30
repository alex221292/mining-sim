package miningsim;

import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import miningsim.block.FixedBlockWorld;
import miningsim.block.Mining;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.visual.BlockDamage;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Real installed input listeners and fixed-owner ticks without opening a window. */
class MiningInputRegressionTest {
    private static void key(Main.Sandbox s,int code) {
        var e=new KeyEvent(s,KeyEvent.KEY_PRESSED,0,0,code,KeyEvent.CHAR_UNDEFINED);
        for(var l:s.getKeyListeners()) l.keyPressed(e);
    }
    private static void mouse(Main.Sandbox s,int id,int button,int x,int y) {
        var e=new MouseEvent(s,id,0,0,x,y,1,false,button);
        if(id==MouseEvent.MOUSE_PRESSED) for(var l:s.getMouseListeners()) l.mousePressed(e);
        else if(id==MouseEvent.MOUSE_RELEASED) for(var l:s.getMouseListeners()) l.mouseReleased(e);
    }
    private static Main.Sandbox setup(int size,boolean pen,boolean rock,OreComposition ores) {
        var s=new Main.Sandbox(false,size); s.setSize(800,600); s.camera().zoomAt(8,0,0); s.camera().pan(0,275);
        var session=s.fixedSession(); int y=299-size;
        assertTrue(session.blocks().place(16,y,false,Material.LIMESTONE,ores));
        session.blocks().step();
        assertEquals(FixedBlockWorld.State.STATIC,session.blocks().blockAt(17,y).state());
        assertTrue(session.blocks().miningEligibleAt(17,y),"fixture must be supported and unpinned");
        if(pen) key(s,KeyEvent.VK_B);
        key(s,rock?KeyEvent.VK_3:KeyEvent.VK_2);
        key(s,KeyEvent.VK_M);
        key(s,KeyEvent.VK_SPACE);
        return s;
    }
    private static void ticks(Main.Sandbox s,int count) { for(int i=0;i<count;i++) key(s,KeyEvent.VK_N); }
    private static void press(Main.Sandbox s,int size) { mouse(s,MouseEvent.MOUSE_PRESSED,MouseEvent.BUTTON1,17*8+4,(299-size-275)*8+4); }
    private static void release(Main.Sandbox s,int size) { mouse(s,MouseEvent.MOUSE_RELEASED,MouseEvent.BUTTON1,17*8+4,(299-size-275)*8+4); }
    private static void stopTimer(Main.Sandbox s) throws ReflectiveOperationException {
        var field=Main.Sandbox.class.getDeclaredField("timer"); field.setAccessible(true);
        ((javax.swing.Timer)field.get(s)).stop();
    }
    private static BufferedImage frame(Main.Sandbox s) {
        var image=new BufferedImage(800,600,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics(); s.paintComponent(g); g.dispose(); return image;
    }

    private static void enclosedOverBudgetSand(Main.Sandbox s,int size,int targetY) {
        var w=s.fixedSession().world();
        for(int y=targetY;y<targetY+size;y++) {
            w.set(15,y,Material.WOOD); w.set(16+size,y,Material.WOOD);
        }
        for(int x=15;x<=16+size;x++) w.set(x,targetY+size,Material.WOOD);
        int count=size*size/2+1;
        for(int i=0;i<count;i++) w.set(16+i%size,targetY+size-1-i/size,Material.SAND);
    }

    @Test void stationaryFallingBlockOverBudgetSandCannotBeMinedButStaticControlCan() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(int size:new int[]{4,8}) for(boolean pen:new boolean[]{false,true}) {
                var s=new Main.Sandbox(false,size); s.setSize(800,600); s.camera().zoomAt(8,0,0);
                var session=s.fixedSession(); var blocks=session.blocks(); int initialY=19;
                assertTrue(blocks.place(16,initialY,false,Material.LIMESTONE));
                for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) blocks.step();
                int blockY=initialY+size;
                var falling=blocks.blockAt(17,blockY);
                assertNotNull(falling); assertEquals(FixedBlockWorld.State.FALLING,falling.state());
                enclosedOverBudgetSand(s,size,blockY+size);
                if(pen) key(s,KeyEvent.VK_B);
                key(s,KeyEvent.VK_M); key(s,KeyEvent.VK_SPACE);
                mouse(s,MouseEvent.MOUSE_PRESSED,MouseEvent.BUTTON1,17*8+4,blockY*8+4);
                for(int i=0;i<3;i++) {
                    ticks(s,1);
                    var b=blocks.blockAt(17,blockY);
                    assertNotNull(b); assertEquals(blockY,b.y());
                    assertEquals(FixedBlockWorld.State.FALLING,b.state());
                    assertFalse(blocks.blockSupportAt(17,blockY).supported());
                    assertFalse(blocks.miningEligibleAt(17,blockY));
                    assertEquals(FixedBlockWorld.Reason.GRANULAR_BUDGET,blocks.diagnostics().getFirst().reason());
                    assertEquals(1,blocks.granularDiagnostics().budgetFailures());
                    assertEquals(0,blocks.granularDiagnostics().moved());
                    assertEquals(0,session.mining().progressAt(17,blockY).accumulatedWork());
                }
                // An upper STATIC block can also be ineligible: FALLING blocks do not propagate support.
                assertTrue(blocks.place(16,initialY,false,Material.STONE));
                blocks.step();
                var upper=blocks.blockAt(17,initialY);
                assertEquals(FixedBlockWorld.State.STATIC,upper.state());
                assertFalse(blocks.blockSupportAt(17,initialY).supported());
                assertFalse(blocks.miningEligibleAt(17,initialY));
                assertEquals(FixedBlockWorld.Reason.BLOCKED_BY_STONE,blocks.diagnostics().stream()
                        .filter(d->d.id()==upper.id()).findFirst().orElseThrow().reason());
                mouse(s,MouseEvent.MOUSE_RELEASED,MouseEvent.BUTTON1,17*8+4,blockY*8+4);
                mouse(s,MouseEvent.MOUSE_PRESSED,MouseEvent.BUTTON1,17*8+4,initialY*8+4);
                ticks(s,2);
                assertEquals(0,session.mining().progressAt(17,initialY).accumulatedWork());
                var control=new Main.Sandbox(false,size); control.setSize(800,600); control.camera().zoomAt(8,0,0);
                var c=control.fixedSession();
                assertTrue(c.blocks().place(16,blockY,false,Material.LIMESTONE));
                enclosedOverBudgetSand(control,size,blockY+size);
                c.blocks().step();
                assertEquals(FixedBlockWorld.State.STATIC,c.blocks().blockAt(17,blockY).state());
                assertTrue(c.blocks().blockSupportAt(17,blockY).supported());
                assertTrue(c.blocks().miningEligibleAt(17,blockY));
                key(control,KeyEvent.VK_M); key(control,KeyEvent.VK_SPACE);
                mouse(control,MouseEvent.MOUSE_PRESSED,MouseEvent.BUTTON1,17*8+4,blockY*8+4);
                ticks(control,2);
                assertEquals(4,c.mining().progressAt(17,blockY).accumulatedWork());
            }
        });
    }

    @Test void heldReleaseResumeAndFocusLossAcrossModesAndSizes() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(int size:new int[]{4,8}) for(boolean pen:new boolean[]{false,true}) for(boolean rock:new boolean[]{false,true}) {
                var s=setup(size,pen,rock,OreComposition.EMPTY); var session=s.fixedSession(); int y=299-size;
                press(s,size); ticks(s,3);
                var progress=session.mining().progressAt(17,y);
                assertEquals(6,progress.accumulatedWork());
                assertTrue(BlockDamage.stage(progress.accumulatedWork(),progress.requiredWork())>0);
                assertEquals(Material.LIMESTONE,session.world().get(17,y));
                assertEquals(Material.AIR,session.world().get(15,y));
                release(s,size); ticks(s,2); assertEquals(6,session.mining().progressAt(17,y).accumulatedWork());
                press(s,size); ticks(s,2); assertEquals(10,session.mining().progressAt(17,y).accumulatedWork());
                var lost=new FocusEvent(s,FocusEvent.FOCUS_LOST);
                for(var listener:s.getFocusListeners()) listener.focusLost(lost);
                ticks(s,2); assertEquals(10,session.mining().progressAt(17,y).accumulatedWork());
                key(s,KeyEvent.VK_M); key(s,KeyEvent.VK_2);
                assertEquals(pen?"PEN (B)":"BRUSH (B)",s.toolLabel());
            }
        });
    }

    @Test void heldToCompletionPreservesGritVolumeAndOre() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var ores=OreComposition.of(new OreComposition.Component(OreId.IRON,100),new OreComposition.Component(OreId.GOLD,1));
            for(int size:new int[]{4,8}) {
                var s=setup(size,false,true,ores); var session=s.fixedSession(); int y=299-size;
                press(s,size);
                int count=Mining.requiredWork(Material.LIMESTONE,size)/Mining.WORK_PER_TICK;
                ticks(s,count);
                assertNull(session.blocks().blockAt(17,y));
                int grit=0;
                for(int yy=0;yy<session.world().height();yy++) for(int x=0;x<session.world().width();x++) {
                    if(session.world().get(x,yy)==Material.LIMESTONE_GRIT) {
                        grit++; assertEquals(ores,session.world().gritOre(x,yy));
                    }
                }
                assertEquals(size*size,grit);
            }
        });
    }

    @Test void progressBarAndCracksFollowWorkFromMouseInput() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var s=setup(4,false,false,OreComposition.EMPTY); var session=s.fixedSession();
            press(s,4); ticks(s,1);
            var before=frame(s);
            ticks(s,12);
            int work=session.mining().progressAt(17,295).accumulatedWork();
            assertEquals(26,work);
            var after=frame(s);
            assertEquals(Color.YELLOW.getRGB(),after.getRGB(50,580));
            int changed=0;
            for(int y=160;y<192;y++) for(int x=128;x<160;x++)
                if(before.getRGB(x,y)!=after.getRGB(x,y)) changed++;
            assertTrue(changed>0,"crack overlay must change as work increases");
        });
    }

    @Test void runningSwingTimerAccumulatesAndReleaseStops() throws Exception {
        var complete=new CountDownLatch(1);
        var failure=new AtomicReference<Throwable>();
        SwingUtilities.invokeAndWait(()-> {
            var s=new Main.Sandbox(true,4); s.setSize(800,600); s.camera().zoomAt(8,0,0); s.camera().pan(0,275);
            var session=s.fixedSession(); int y=295;
            assertTrue(session.blocks().place(16,y,false,Material.STONE));
            session.blocks().step(); assertTrue(session.blocks().miningEligibleAt(17,y));
            key(s,KeyEvent.VK_M); press(s,4);
            var afterHold=new javax.swing.Timer(500,e-> {
                try {
                    int work=session.mining().progressAt(17,y).accumulatedWork();
                    assertTrue(work>0,"RUNNING timer must accumulate mining work");
                    release(s,4);
                    var afterRelease=new javax.swing.Timer(200,event-> {
                        try { assertEquals(work,session.mining().progressAt(17,y).accumulatedWork()); }
                        catch(Throwable error) { failure.set(error); }
                        finally {
                            try {
                                stopTimer(s);
                            } catch(ReflectiveOperationException error) { failure.set(error); }
                            complete.countDown();
                        }
                    });
                    afterRelease.setRepeats(false); afterRelease.start();
                } catch(Throwable error) {
                    failure.set(error);
                    try { stopTimer(s); } catch(ReflectiveOperationException cleanup) { error.addSuppressed(cleanup); }
                    complete.countDown();
                }
            });
            afterHold.setRepeats(false); afterHold.start();
        });
        assertTrue(complete.await(10,TimeUnit.SECONDS),"RUNNING timer test timed out");
        if(failure.get()!=null) throw new AssertionError(failure.get());
    }
}
