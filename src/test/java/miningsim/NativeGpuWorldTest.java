package miningsim;

import java.awt.Canvas;
import java.awt.Component;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;
import miningsim.app.Camera2D;
import miningsim.block.FixedBlockSession;
import miningsim.render.VisibleWorldData;
import miningsim.world.GeologyProfile;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeGpuWorldTest {
    @Test void visibleCellsContainIdsAndOriginalGeologyAtBothBlockSizes() {
        for (int block : new int[]{4,8}) {
            World world = new World(64,65,World.Mode.BEDROCK_ENABLED);
            var session = new FixedBlockSession(world,1,block);
            int x=0; for(Material m:Material.values()) world.set(x++,10,m);
            int[] surface=new int[64],stone=new int[64]; java.util.Arrays.fill(stone,20);
            GeologyProfile profile=new GeologyProfile(65,surface,stone);
            Camera2D camera=new Camera2D(); camera.restore(new Camera2D.View(-3,8,2));
            VisibleWorldData data=new VisibleWorldData(); data.prepare(world,profile,camera,50,40);
            for(int i=1;i<Material.values().length;i++) if(i!=7) assertEquals(i,Byte.toUnsignedInt(data.cells()[(10-data.top())*data.width()+i-data.left()]));
            assertEquals(64,Byte.toUnsignedInt(data.cells()[(10-data.top())*data.width()]));
            assertEquals(128,Byte.toUnsignedInt(data.cells()[(22-data.top())*data.width()]));
            camera.restore(new Camera2D.View(0,60,2)); data.prepare(world,profile,camera,50,20);
            assertEquals(Material.BEDROCK.id(), data.cells()[(64-data.top())*data.width()]);
            assertEquals(0,session.cellularTicks());
            byte[] buffer=data.cells(); camera.restore(new Camera2D.View(0,0,2)); data.prepare(world,null,camera,20,20);
            assertSame(buffer,data.cells());
            assertEquals(0,Byte.toUnsignedInt(data.cells()[0]));
        }
    }
    @Test void transparentOverlayPreservesCompositingOrder() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui=new Main.Sandbox(false,4); ui.setSize(800,600);
            assertTrue(ui.fixedSession().blocks().place(40,40,false));
            var reference=ui.composeBridgeFrame();
            var expected=reference.getRGB(0,0,800,600,null,0,800);
            var base=new BufferedImage(800,600,BufferedImage.TYPE_INT_ARGB);
            var g=base.createGraphics();
            new miningsim.render.Java2DRenderer(ui.fixedSession().world().width(),ui.fixedSession().world().height())
                    .render(g,ui.fixedSession().world(),ui.camera(),800,600,ui.fixedSession().geologyProfile());
            g.drawImage(ui.composeNativeOverlay(),0,0,null); g.dispose();
            int[] actual=base.getRGB(0,0,800,600,null,0,800);
            for(int i=0;i<actual.length;i++) for(int shift=0;shift<24;shift+=8)
                assertTrue(Math.abs(((actual[i]>>>shift)&255)-((expected[i]>>>shift)&255))<=2,"pixel "+i);
            assertEquals(0,ui.fixedSession().cellularTicks());
        });
    }
    @Test void coordinatesAndPhaseStayWorldAlignedAcrossViewChangesAndReplacement() {
        World world=new World(64,65,World.Mode.BEDROCK_ENABLED);
        world.set(17,18,Material.GRANITE);
        Camera2D camera=new Camera2D(); VisibleWorldData data=new VisibleWorldData();
        for (Camera2D.View view : new Camera2D.View[]{new Camera2D.View(0,0,2), new Camera2D.View(13.25,12.5,4), new Camera2D.View(-2,-3,0.5)}) {
            camera.restore(view); data.prepare(world,null,camera,100,100);
            int id=Byte.toUnsignedInt(data.cells()[(18-data.top())*data.width()+17-data.left()]);
            assertEquals(Material.GRANITE.id(),id);
            assertEquals(miningsim.render.Java2DRenderer.materialPixel(Material.GRANITE,17,18),
                    miningsim.render.Java2DRenderer.materialPixel(Material.fromId((byte)id),17,18));
        }
        int[] a=new int[64],b=new int[64]; java.util.Arrays.fill(b,20);
        camera.reset(); data.prepare(world,new GeologyProfile(65,a,b),camera,100,100);
        assertEquals(128,Byte.toUnsignedInt(data.cells()[30*data.width()+5]));
        World replacement=new World(64,65,World.Mode.BEDROCK_ENABLED);
        data.prepare(replacement,null,camera,100,100);
        assertEquals(0,Byte.toUnsignedInt(data.cells()[30*data.width()+5]));
        assertEquals(0,Byte.toUnsignedInt(data.cells()[18*data.width()+17]));
    }
    private static final class Fake implements NativeWorldSurface {
        final Canvas canvas=new Canvas(); VisibleWorldData data; BufferedImage overlay; boolean fail; miningsim.render.PlayerSprite player; miningsim.render.LightingFrame lighting;
        public Component component(){return canvas;}
        public void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay) {
            if(fail) throw new IllegalStateException("test"); this.data=data;this.overlay=overlay;
        }
        public void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay, miningsim.render.BlockOverlayData blocks, miningsim.render.PlayerSprite player) {
            this.player=player; presentWorld(data,camera,overlay);
        }
        public void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay, miningsim.render.BlockOverlayData blocks, miningsim.render.PlayerSprite player, miningsim.render.LightingFrame lighting) {
            this.lighting=lighting; presentWorld(data,camera,overlay,blocks,player);
        }
        public long worldUploadNanos(){return 0;}
        public long overlayUploadNanos(){return 0;}
        public long overlayCopyNanos(){return 0;}
    }
    @Test void modalChildRemainsOpaqueAndCenteredAcrossSwitchesResizeAndFallback() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui=new Main.Sandbox(false,4); ui.setSize(1200,900);
            var fake=new Fake(); ui.bridgeFailureNotice(f -> {}); ui.installBridge(() -> fake);
            for (int i=0;i<4;i++) {
                if (i==0) ui.toggleInventory(); else if (i%2==1) ui.toggleCatalog(); else ui.toggleInventory();
                if (i==1) ui.setSize(700,500);
                if (i==2) { fake.fail=true; ui.presentBridge(); assertFalse(ui.bridgeActive()); }
                ui.doLayout();
                var modal=(javax.swing.JPanel)ui.getComponent(0);
                assertFalse(modal.isOpaque());
                var panel=(javax.swing.JPanel)modal.getComponent(0);
                assertTrue(panel.isOpaque());
                int width=Math.min(1000,ui.getWidth()-32), height=Math.min(740,ui.getHeight()-32);
                assertEquals(new java.awt.Rectangle((ui.getWidth()-width)/2,(ui.getHeight()-height)/2,width,height),panel.getBounds());
                assertEquals(i%2==0 ? InventoryPanel.class : ItemCatalogPanel.class,panel.getClass());
            }
            assertEquals(0,ui.fixedSession().cellularTicks());
        });
    }
    @Test void modalShadeLifecycleDoesNotAdvanceWorldAndFallbackKeepsPause() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean initiallyPaused : new boolean[]{false,true}) {
                var ui=new Main.Sandbox(false,4); ui.setSize(300,200);
                var fake=new Fake(); ui.bridgeFailureNotice(f -> {}); ui.installBridge(() -> fake);
                if (ui.paused()!=initiallyPaused) ui.modeToolbar().pauseButton().doClick();
                var session=ui.fixedSession(); var inventory=session.inventory().view();
                var before=assertDoesNotThrow(() -> save(session));
                ui.toggleInventory(); assertTrue(ui.paused()); ui.presentBridge();
                assertEquals(80, fake.overlay.getRGB(299,199) >>> 24);
                ui.toggleCatalog(); assertTrue(ui.paused());
                ui.setSize(320,220); ui.doLayout(); ui.presentBridge();
                assertEquals(80, fake.overlay.getRGB(319,219) >>> 24);
                ui.toggleInventory(); assertTrue(ui.paused());
                assertArrayEquals(before, assertDoesNotThrow(() -> save(session)));
                assertEquals(inventory,session.inventory().view()); assertEquals(0,session.cellularTicks());
                ui.toggleInventory(); assertEquals(initiallyPaused,ui.paused()); ui.presentBridge();
                assertEquals(0, fake.overlay.getRGB(319,219) >>> 24);
                ui.toggleCatalog(); assertTrue(ui.paused()); ui.presentBridge();
                assertEquals(80, fake.overlay.getRGB(319,219) >>> 24);
                fake.fail=true; ui.presentBridge(); assertFalse(ui.bridgeActive()); assertTrue(ui.paused());
                ui.toggleCatalog(); assertEquals(initiallyPaused,ui.paused());
            }
        });
    }
    @Test void lightingIsPreparedForNativeAndToggleDoesNotChangeSavedState() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui=new Main.Sandbox(false,4); ui.setSize(300,200);
            var s=ui.fixedSession(); var world=s.world();
            int[] surface=new int[world.width()], stone=new int[world.width()];
            java.util.Arrays.fill(surface,30); java.util.Arrays.fill(stone,40);
            var profile=new GeologyProfile(world.height(),surface,stone); s.installGeologyProfile(profile);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(50,50));
            var saved=assertDoesNotThrow(() -> save(s)); var player=s.player();
            var inventory=s.inventory().view(); var playerInventory=s.playerInventory().view();
            var fake=new Fake(); ui.installBridge(() -> fake);
            ui.camera().restore(new Camera2D.View(20,0,2)); ui.presentBridge();
            assertTrue(fake.lighting.enabled()); assertTrue(fake.lighting.hasProfile());
            assertTrue(fake.lighting.sandbox());
            assertEquals(player.x(),fake.lighting.source().x());
            assertEquals(player.y()-player.height()/2,fake.lighting.source().y());
            assertEquals(19,fake.lighting.left());
            assertEquals(0,Byte.toUnsignedInt(fake.lighting.columns()[3])); // incomplete, not the geology profile
            assertTrue(fake.lighting.shadows().size()>0);
            var shadowKey=new java.awt.event.KeyEvent(ui,java.awt.event.KeyEvent.KEY_PRESSED,0,0,java.awt.event.KeyEvent.VK_H,java.awt.event.KeyEvent.CHAR_UNDEFINED);
            var shadowRelease=new java.awt.event.KeyEvent(ui,java.awt.event.KeyEvent.KEY_RELEASED,0,0,java.awt.event.KeyEvent.VK_H,java.awt.event.KeyEvent.CHAR_UNDEFINED);
            for(var listener:ui.getKeyListeners()) listener.keyPressed(shadowKey);
            ui.presentBridge(); assertEquals(0,fake.lighting.shadows().size());
            assertEquals(player,s.player()); assertArrayEquals(saved,assertDoesNotThrow(() -> save(s)));
            for(var listener:ui.getKeyListeners()) { listener.keyReleased(shadowRelease); listener.keyPressed(shadowKey); }
            ui.presentBridge(); assertTrue(fake.lighting.shadows().size()>0);
            long worldRevision=world.mutationRevision(), ticks=s.cellularTicks();
            assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER)); ui.presentBridge();
            assertFalse(fake.lighting.sandbox()); assertEquals(worldRevision,world.mutationRevision());
            assertEquals(ticks,s.cellularTicks()); assertEquals(player,s.player());
            assertTrue(s.setGameMode(FixedBlockSession.GameMode.SANDBOX)); ui.presentBridge();
            assertTrue(fake.lighting.sandbox()); assertEquals(worldRevision,world.mutationRevision());
            var source=fake.lighting.source(); var buffer=fake.lighting.columns();
            ui.camera().pan(10,5); ui.camera().zoomAt(4,100,100); ui.setSize(200,150); ui.presentBridge();
            assertEquals(source,fake.lighting.source()); assertSame(buffer,fake.lighting.columns());
            assertEquals((int)Math.floor(ui.camera().x())-1,fake.lighting.left());
            var key=new java.awt.event.KeyEvent(ui,java.awt.event.KeyEvent.KEY_PRESSED,0,0,java.awt.event.KeyEvent.VK_L,java.awt.event.KeyEvent.CHAR_UNDEFINED);
            for(var listener:ui.getKeyListeners()) listener.keyPressed(key);
            ui.presentBridge(); assertFalse(fake.lighting.enabled()); assertNull(fake.lighting.source());
            assertSame(profile,s.geologyProfile()); assertEquals(player,s.player());
            assertEquals(inventory,s.inventory().view()); assertEquals(playerInventory,s.playerInventory().view());
            assertEquals(0,s.cellularTicks()); assertArrayEquals(saved,assertDoesNotThrow(() -> save(s)));
            var replacement=new FixedBlockSession(new World(128,129,World.Mode.BEDROCK_ENABLED),1,4);
            ui.installLoaded(new miningsim.persistence.FixedSessionIO.Loaded(replacement.world(),replacement));
            var release=new java.awt.event.KeyEvent(ui,java.awt.event.KeyEvent.KEY_RELEASED,0,0,java.awt.event.KeyEvent.VK_L,java.awt.event.KeyEvent.CHAR_UNDEFINED);
            for(var listener:ui.getKeyListeners()) { listener.keyReleased(release); listener.keyPressed(key); }
            ui.presentBridge(); assertTrue(fake.lighting.enabled()); assertTrue(fake.lighting.hasProfile()); assertNull(fake.lighting.source());
        });
    }
    private static byte[] save(FixedBlockSession s) throws java.io.IOException {
        var out=new java.io.ByteArrayOutputStream(); miningsim.persistence.FixedSessionIO.write(s,out); return out.toByteArray();
    }
    @Test void skyBudgetFallbackKeepsWorldAndSession() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui=new Main.Sandbox(false,4); ui.setSize(600,600);
            var w=new World(1024,1025,World.Mode.BEDROCK_ENABLED);
            var session=new FixedBlockSession(w,1,4);
            ui.installLoaded(new miningsim.persistence.FixedSessionIO.Loaded(w,session));
            ui.camera().restore(new Camera2D.View(0,0,.5));
            ui.bridgeFailureNotice(failure -> {}); ui.installBridge(Fake::new);
            ui.presentBridge();
            assertFalse(ui.bridgeActive()); assertSame(session,ui.fixedSession());
            assertEquals(0,session.cellularTicks()); assertEquals(0,w.mutationRevision());
        });
    }
    @Test void overlayAndFallbackKeepCurrentSession() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui=new Main.Sandbox(false,4); ui.setSize(800,600);
            var session=ui.fixedSession(); var fake=new Fake();
            long worldBefore=worldHash(session.world());
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,session.spawnPlayer(50,50));
            ui.camera().restore(new Camera2D.View(0,-50,2));
            var player=session.player(); var inventory=session.inventory().view(); var playerInventory=session.playerInventory().view();
            ui.bridgeFailureNotice(failure -> {}); ui.installBridge(() -> fake); ui.presentBridge();
            assertSame(session,ui.fixedSession()); assertEquals(0,session.cellularTicks());
            assertEquals(player,session.player()); assertEquals(inventory,session.inventory().view());
            assertEquals(playerInventory,session.playerInventory().view());
            assertEquals(worldBefore,worldHash(session.world()));
            assertNotNull(fake.data); assertTrue(fake.data.size()>0);
            assertNotNull(fake.player);
            assertEquals(0, fake.overlay.getRGB(100,180) >>> 24);
            assertEquals(0, fake.overlay.getRGB(799,599) >>> 24);
            assertEquals(255, fake.overlay.getRGB(1,1) >>> 24);
            var first=fake.overlay; ui.presentBridge(); assertSame(first,fake.overlay);
            var replacement=new FixedBlockSession(new World(128,129,World.Mode.BEDROCK_ENABLED),1,4);
            ui.installLoaded(new miningsim.persistence.FixedSessionIO.Loaded(replacement.world(),replacement));
            ui.presentBridge(); assertSame(replacement,ui.fixedSession());
            assertNull(fake.player);
            assertEquals(0,replacement.cellularTicks());
            fake.fail=true; ui.presentBridge(); assertFalse(ui.bridgeActive()); assertSame(replacement,ui.fixedSession());
        });
    }
    @Test void diagnosticsRemainAboveNativePlayerAndCpuBackendsStillDrawSprite() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui=new Main.Sandbox(false,4); ui.setSize(800,700);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,ui.fixedSession().spawnPlayer(50,50));
            ui.camera().restore(new Camera2D.View(-100,-200,2));
            var cpu=ui.composeBridgeFrame();
            int[] original=cpu.getRGB(280,480,40,20,null,0,40);
            var fake=new Fake(); ui.installBridge(() -> fake); ui.presentBridge();
            assertNotNull(fake.player);
            int[] overlay=fake.overlay.getRGB(280,480,40,20,null,0,40);
            assertTrue(java.util.Arrays.stream(overlay).allMatch(pixel -> pixel == 0));
            assertTrue(java.util.Arrays.stream(original).anyMatch(pixel -> pixel != original[0]));
            var key=new java.awt.event.KeyEvent(ui,java.awt.event.KeyEvent.KEY_PRESSED,0,0,java.awt.event.KeyEvent.VK_F3,java.awt.event.KeyEvent.CHAR_UNDEFINED);
            for(var listener:ui.getKeyListeners()) listener.keyPressed(key);
            ui.presentBridge();
            assertEquals(java.awt.Color.CYAN.getRGB(),fake.overlay.getRGB(300,500));
        });
    }
    private static long worldHash(World world) {
        long hash=1;
        for(int y=0;y<world.height();y++) for(int x=0;x<world.width();x++) hash=31*hash+world.get(x,y).id();
        return hash;
    }
}
