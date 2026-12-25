package miningsim;

import java.awt.Color;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;
import miningsim.world.Material;
import miningsim.block.FixedBlockSession;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the installed Swing listeners without opening a window or starting the timer. */
class SandboxInputTest {
    @Test void playerInventoryAndCatalogTargetAreModeAware() throws Exception {
        onEdt(() -> {
            var s=sandbox(4); var session=s.fixedSession();
            key(s,KeyEvent.VK_K,0);
            var noPlayer=(ItemCatalogPanel)((javax.swing.JPanel)s.getComponent(0)).getComponent(0);
            var all=new java.util.ArrayList<java.awt.Component>(); collectComponents(noPlayer,all);
            var combo=all.stream().filter(javax.swing.JComboBox.class::isInstance).map(javax.swing.JComboBox.class::cast).findFirst().orElseThrow();
            assertEquals(1,combo.getItemCount()); assertEquals("Sandbox",combo.getSelectedItem());
            key(s,KeyEvent.VK_K,0);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,session.spawnPlayer(20,30));
            key(s,KeyEvent.VK_K,0); var catalog=(ItemCatalogPanel)((javax.swing.JPanel)s.getComponent(0)).getComponent(0);
            all.clear(); collectComponents(catalog,all);
            combo=all.stream().filter(javax.swing.JComboBox.class::isInstance).map(javax.swing.JComboBox.class::cast).findFirst().orElseThrow();
            assertEquals(2,combo.getItemCount()); combo.setSelectedIndex(1);
            all.stream().filter(c->c instanceof javax.swing.JButton b && b.getText().contains("Headlamp")).map(javax.swing.JButton.class::cast).findFirst().orElseThrow().doClick();
            all.stream().filter(c->c instanceof javax.swing.JButton b && b.getText().equals("Add to inventory")).map(javax.swing.JButton.class::cast).findFirst().orElseThrow().doClick();
            assertEquals(3,session.playerInventory().usage().occupiedSlots()); assertTrue(session.inventory().isEmpty());
            key(s,KeyEvent.VK_K,0); s.modeToolbar().gameModeButton().doClick();
            key(s,KeyEvent.VK_K,0); assertEquals(0,s.getComponentCount());
            key(s,KeyEvent.VK_I,0); var panel=(InventoryPanel)((javax.swing.JPanel)s.getComponent(0)).getComponent(0);
            all.clear(); collectComponents(panel,all);
            assertTrue(all.stream().anyMatch(c->c instanceof javax.swing.JLabel l && l.getText().equals("Player Inventory")));
            var grid=all.stream().filter(c->"inventory.slots".equals(c.getName())).map(javax.swing.JPanel.class::cast).findFirst().orElseThrow();
            assertEquals(20,grid.getComponentCount()); assertEquals(0,session.cellularTicks());
            key(s,KeyEvent.VK_ESCAPE,0);
            var button=java.util.Arrays.stream(s.modeToolbar().getComponents()).filter(c->c instanceof javax.swing.JToggleButton b && b.getToolTipText()!=null && b.getToolTipText().contains("Inventory")).map(javax.swing.JToggleButton.class::cast).findFirst().orElseThrow();
            assertTrue(button.isEnabled()); button.doClick(); assertInstanceOf(InventoryPanel.class,((javax.swing.JPanel)s.getComponent(0)).getComponent(0));
            assertEquals(0,session.cellularTicks());
        });
    }
    @Test void oldCatalogCannotPopulateReplacementPlayer() throws Exception {
        onEdt(() -> {
            var s=sandbox(4); var session=s.fixedSession(); session.spawnPlayer(20,30);
            key(s,KeyEvent.VK_K,0);
            var catalog=(ItemCatalogPanel)((javax.swing.JPanel)s.getComponent(0)).getComponent(0);
            var all=new java.util.ArrayList<java.awt.Component>(); collectComponents(catalog,all);
            var combo=all.stream().filter(javax.swing.JComboBox.class::isInstance).map(javax.swing.JComboBox.class::cast).findFirst().orElseThrow();
            combo.setSelectedIndex(1);
            all.stream().filter(c->c instanceof javax.swing.JButton b && b.getText().contains("Headlamp")).map(javax.swing.JButton.class::cast).findFirst().orElseThrow().doClick();
            assertTrue(session.removePlayer(session.playerRemovalConsent())); session.spawnPlayer(20,30);
            long id=session.itemAllocatorState();
            all.stream().filter(c->c instanceof javax.swing.JButton b && b.getText().equals("Add to inventory")).map(javax.swing.JButton.class::cast).findFirst().orElseThrow().doClick();
            assertEquals(2,session.playerInventory().usage().occupiedSlots()); assertTrue(session.inventory().isEmpty()); assertEquals(id,session.itemAllocatorState());
            assertTrue(all.stream().anyMatch(c->c instanceof javax.swing.JLabel l && l.getText().contains("target is no longer available")));
        });
    }
    @Test void playerInventoryRemovalAndReplacementConfirmation() throws Exception {
        onEdt(()-> {
            for (int action=0; action<3; action++) {
                final int choice=action;
                var messages=new java.util.ArrayList<String>();
                var s=new Main.Sandbox(false,4,(message,title)-> { messages.add(message); return choice!=0; });
                s.setSize(800,600);
                var session=s.fixedSession();
                s.modeToolbar().spawnPlayerButton().doClick();
                mouse(s,MouseEvent.MOUSE_PRESSED,100,100,MouseEvent.BUTTON1);
                session.playerInventory().addBulk(Material.SAND,miningsim.resource.OreComposition.EMPTY,1);
                if(action<2) s.modeToolbar().removePlayerButton().doClick(); else key(s,KeyEvent.VK_C,0);
                assertTrue(messages.get(0).contains("player inventory"));
                if(action==0) { assertNotNull(session.player()); assertEquals(1,session.playerInventory().count()); }
                if(action==1) { assertNull(session.player()); assertEquals(0,session.inventory().count()); }
                if(action==2) assertNotSame(session,s.fixedSession());
            }
        });
    }
    @Test void stalePlayerRemovalConsentIsRejectedAfterDialog() throws Exception {
        onEdt(()-> {
            var holder=new Main.Sandbox[1];
            holder[0]=new Main.Sandbox(false,4,(message,title)-> {
                holder[0].fixedSession().enqueue(()->holder[0].fixedSession().playerInventory().addBulk(Material.SAND,miningsim.resource.OreComposition.EMPTY,1));
                return true;
            });
            var s=holder[0]; s.setSize(800,600);
            s.modeToolbar().spawnPlayerButton().doClick(); mouse(s,MouseEvent.MOUSE_PRESSED,100,100,MouseEvent.BUTTON1);
            var session=s.fixedSession(); session.playerInventory().addBulk(Material.SOIL,miningsim.resource.OreComposition.EMPTY,1);
            s.modeToolbar().removePlayerButton().doClick();
            assertNotNull(session.player()); assertEquals(2,session.playerInventory().count());
        });
    }
    @Test void playerSpawnCancellationAtFocusModalModeAndReplacement() throws Exception {
        onEdt(()-> {
            for(int kind=0;kind<4;kind++) {
                var s=new Main.Sandbox(false,8,(a,b)->true); s.setSize(800,600);
                var old=s.fixedSession(); s.modeToolbar().spawnPlayerButton().doClick();
                switch(kind) {
                    case 0 -> { for(var listener:s.getFocusListeners()) listener.focusLost(new FocusEvent(s,FocusEvent.FOCUS_LOST)); }
                    case 1 -> { s.toggleInventory(); s.toggleInventory(); }
                    case 2 -> s.changeMode(miningsim.app.InteractionMode.MINING);
                    case 3 -> key(s,KeyEvent.VK_C,0);
                }
                mouse(s,MouseEvent.MOUSE_PRESSED,100,100,MouseEvent.BUTTON1);
                assertNull(old.player()); assertNull(s.fixedSession().player());
            }
        });
    }
    @Test void playerSpawnAndRemovalWhilePaused() throws Exception {
        onEdt(()-> {
            for(int size:new int[]{4,8}) {
                var s=new Main.Sandbox(false,size,(a,b)->true); s.setSize(800,600);
                var session=s.fixedSession(); key(s,KeyEvent.VK_SPACE,0);
                s.modeToolbar().spawnPlayerButton().doClick();
                mouse(s,MouseEvent.MOUSE_PRESSED,100,100,MouseEvent.BUTTON1);
                assertNotNull(session.player()); assertEquals(50,session.player().x()); assertEquals(50,session.player().y());
                assertEquals(0,session.cellularTicks());
                s.modeToolbar().removePlayerButton().doClick(); assertNull(session.player());
                assertEquals(0,session.cellularTicks());
                s.modeToolbar().spawnPlayerButton().doClick(); key(s,KeyEvent.VK_ESCAPE,0);
                mouse(s,MouseEvent.MOUSE_PRESSED,100,100,MouseEvent.BUTTON1);
                assertNull(session.player());
            }
        });
    }
    @Test void catalogSpawnDoesNotChangeWorldAndOldPanelCannotMutateReplacement() throws Exception {
        onEdt(() -> {
            var s=sandbox(); var old=s.fixedSession(); long revision=old.world().mutationRevision();
            key(s,KeyEvent.VK_K,0);
            var panel=(ItemCatalogPanel)((javax.swing.JPanel)s.getComponent(0)).getComponent(0);
            var all=new java.util.ArrayList<java.awt.Component>(); collectComponents(panel,all);
            var buttons=all.stream().filter(javax.swing.JButton.class::isInstance).map(javax.swing.JButton.class::cast).toList();
            buttons.stream().filter(b->b.getText().contains("Steel Plate")).findFirst().orElseThrow().doClick();
            var add=buttons.stream().filter(b->b.getText().equals("Add to inventory")).findFirst().orElseThrow();
            add.doClick(); assertEquals(revision,old.world().mutationRevision()); assertEquals(0,old.cellularTicks());
            key(s,KeyEvent.VK_K,0);
            // A reset requires confirmation because the inventory now contains an item.
            var replacement=new Main.Sandbox(false,8,(title,message)->true);
            var first=replacement.fixedSession(); key(replacement,KeyEvent.VK_K,0);
            var stale=(ItemCatalogPanel)((javax.swing.JPanel)replacement.getComponent(0)).getComponent(0);
            var staleComponents=new java.util.ArrayList<java.awt.Component>(); collectComponents(stale,staleComponents);
            var staleButtons=staleComponents.stream().filter(javax.swing.JButton.class::isInstance).map(javax.swing.JButton.class::cast).toList();
            staleButtons.stream().filter(b->b.getText().contains("Headlamp")).findFirst().orElseThrow().doClick();
            key(replacement,KeyEvent.VK_K,0); key(replacement,KeyEvent.VK_C,0);
            assertNotSame(first,replacement.fixedSession());
            staleButtons.stream().filter(b->b.getText().equals("Add to inventory")).findFirst().orElseThrow().doClick();
            assertTrue(first.inventory().view().slots().isEmpty());
            assertTrue(replacement.fixedSession().inventory().view().slots().isEmpty());
        });
    }
    private static void collectComponents(java.awt.Container parent, java.util.List<java.awt.Component> result) {
        for(var child:parent.getComponents()) { result.add(child); if(child instanceof java.awt.Container nested) collectComponents(nested,result); }
    }
    @Test void catalogTransitionsKeepPauseAndBlockInput() throws Exception {
        onEdt(() -> {
            for (boolean initiallyPaused : new boolean[]{false,true}) {
                var s=sandbox(); var session=s.fixedSession();
                if(initiallyPaused) key(s,KeyEvent.VK_SPACE,0);
                key(s,KeyEvent.VK_G,0); at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
                key(s,KeyEvent.VK_K,0);
                assertFalse(session.collectionController().active()); assertFalse(session.hasPendingCommands());
                assertInstanceOf(ItemCatalogPanel.class, ((javax.swing.JPanel)s.getComponent(0)).getComponent(0));
                key(s,KeyEvent.VK_I,0);
                assertInstanceOf(InventoryPanel.class, ((javax.swing.JPanel)s.getComponent(0)).getComponent(0));
                key(s,KeyEvent.VK_K,0);
                assertInstanceOf(ItemCatalogPanel.class, ((javax.swing.JPanel)s.getComponent(0)).getComponent(0));
                key(s,KeyEvent.VK_SPACE,0); key(s,KeyEvent.VK_N,0);
                assertEquals(0,session.cellularTicks());
                key(s,KeyEvent.VK_ESCAPE,0); assertEquals(0,s.getComponentCount());
                key(s,KeyEvent.VK_N,0); assertEquals(initiallyPaused?1:0,session.cellularTicks());
            }
        });
    }
    @Test void inventoryBarrierStopsInputAndRestoresPauseWithoutTicks() throws Exception {
        onEdt(() -> {
            for (boolean initiallyPaused : new boolean[]{false,true}) {
                var s=sandbox(); var session=s.fixedSession();
                if(initiallyPaused) key(s,KeyEvent.VK_SPACE,0);
                key(s,KeyEvent.VK_G,0);
                at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
                key(s,KeyEvent.VK_I,0);
                assertEquals(0,session.cellularTicks());
                assertFalse(session.collectionController().active());
                assertFalse(session.hasPendingCommands());
                long revision=session.world().mutationRevision();
                key(s,KeyEvent.VK_SPACE,0); key(s,KeyEvent.VK_N,0); key(s,KeyEvent.VK_2,0);
                key(s,KeyEvent.VK_F1,0); key(s,KeyEvent.VK_C,0); key(s,KeyEvent.VK_F8,0);
                at(s,MouseEvent.MOUSE_PRESSED,40,30,MouseEvent.BUTTON1);
                at(s,MouseEvent.MOUSE_DRAGGED,41,30,MouseEvent.NOBUTTON);
                assertEquals(revision,session.world().mutationRevision());
                assertFalse(session.hasPendingCommands());
                assertEquals(0,session.cellularTicks());
                key(s,KeyEvent.VK_ESCAPE,0);
                at(s,MouseEvent.MOUSE_DRAGGED,42,30,MouseEvent.NOBUTTON);
                assertFalse(session.hasPendingCommands());
                key(s,KeyEvent.VK_N,0);
                assertEquals(initiallyPaused?1:0,session.cellularTicks());
                key(s,KeyEvent.VK_SPACE,0);
                key(s,KeyEvent.VK_N,0);
                assertEquals(1,session.cellularTicks());
            }
        });
    }
    @Test void inventoryInterruptsEachModeAndBlocksToolbar() throws Exception {
        onEdt(()-> {
            for(var mode:miningsim.app.InteractionMode.values()) {
                var s=sandbox(); var session=s.fixedSession();
                session.inventory().addBulk(Material.SAND,miningsim.resource.OreComposition.EMPTY,10);
                s.changeMode(mode);
                if(mode==miningsim.app.InteractionMode.DUMP) s.dumpPalette().button(Material.SAND).doClick();
                at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
                key(s,KeyEvent.VK_I,0);
                assertFalse(session.collectionController().active()); assertFalse(session.dumpController().active());
                assertFalse(session.hasPendingCommands()); assertEquals(0,session.cellularTicks());
                assertFalse(s.modeToolbar().button(miningsim.app.InteractionMode.EDIT).isEnabled());
                s.modeToolbar().button(miningsim.app.InteractionMode.EDIT).doClick();
                key(s,KeyEvent.VK_I,0);
                assertTrue(s.modeToolbar().button(miningsim.app.InteractionMode.EDIT).isEnabled());
                assertTrue(s.modeToolbar().button(mode).isSelected());
                at(s,MouseEvent.MOUSE_DRAGGED,25,30,MouseEvent.NOBUTTON);
                assertFalse(session.hasPendingCommands());
            }
        });
    }
    @Test void inventoryToolbarAndCloseButtonOperateWithoutTicks() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession();
            var inventoryButton=java.util.Arrays.stream(s.modeToolbar().getComponents())
                    .filter(c->c instanceof javax.swing.JToggleButton b && b.getToolTipText()!=null && b.getToolTipText().contains("Inventory"))
                    .map(c->(javax.swing.JToggleButton)c).findFirst().orElseThrow();
            inventoryButton.doClick(); assertTrue(inventoryButton.isSelected());
            var overlay=(javax.swing.JPanel)s.getComponent(0);
            var panel=(InventoryPanel)overlay.getComponent(0);
            var top=(javax.swing.JPanel)panel.getComponent(0);
            var header=(javax.swing.JPanel)top.getComponent(0);
            var close=java.util.Arrays.stream(header.getComponents()).filter(javax.swing.JButton.class::isInstance)
                    .map(javax.swing.JButton.class::cast).findFirst().orElseThrow();
            close.doClick(); assertFalse(inventoryButton.isSelected()); assertEquals(0,session.cellularTicks());
            assertEquals(0,s.getComponentCount());
        });
    }
    private static Main.Sandbox sandbox() {
        return sandbox(8);
    }
    private static Main.Sandbox sandbox(int size) {
        var s=new Main.Sandbox(false,size);
        s.setSize(800,600);
        s.camera().zoomAt(8,0,0);
        return s;
    }
    private static void key(Main.Sandbox s,int code,int modifiers) {
        var e=new KeyEvent(s,KeyEvent.KEY_PRESSED,0,modifiers,code,KeyEvent.CHAR_UNDEFINED);
        for(var listener:s.getKeyListeners()) listener.keyPressed(e);
    }
    private static void mouse(Main.Sandbox s,int id,int x,int y,int button) {
        var e=new MouseEvent(s,id,0,0,x,y,1,false,button);
        if(id==MouseEvent.MOUSE_PRESSED) for(var l:s.getMouseListeners()) l.mousePressed(e);
        if(id==MouseEvent.MOUSE_RELEASED) for(var l:s.getMouseListeners()) l.mouseReleased(e);
        if(id==MouseEvent.MOUSE_EXITED) for(var l:s.getMouseListeners()) l.mouseExited(e);
        if(id==MouseEvent.MOUSE_MOVED) for(var l:s.getMouseMotionListeners()) l.mouseMoved(e);
        if(id==MouseEvent.MOUSE_DRAGGED) for(var l:s.getMouseMotionListeners()) l.mouseDragged(e);
    }
    private static void at(Main.Sandbox s,int id,int x,int y,int button) { mouse(s,id,x*8+4,y*8+4,button); }
    private static BufferedImage preview(Main.Sandbox s) {
        var image=new BufferedImage(800,600,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics(); s.drawToolPreview(g); g.dispose(); return image;
    }
    private static boolean empty(BufferedImage image) {
        for(int y=0;y<image.getHeight();y++) for(int x=0;x<image.getWidth();x++) if(image.getRGB(x,y)!=0) return false;
        return true;
    }
    private static void onEdt(Runnable test) throws Exception { SwingUtilities.invokeAndWait(test); }

    @Test void cursorGeometryTracksResizedViewportInAllModes() throws Exception {
        onEdt(()-> {
            var s=sandbox();
            for(var l:s.getComponentListeners()) l.componentResized(new java.awt.event.ComponentEvent(s,java.awt.event.ComponentEvent.COMPONENT_RESIZED));
            s.setSize(1000,700);
            for(var l:s.getComponentListeners()) l.componentResized(new java.awt.event.ComponentEvent(s,java.awt.event.ComponentEvent.COMPONENT_RESIZED));
            for(int mode=0;mode<3;mode++) {
                if(mode==1) key(s,KeyEvent.VK_M,0);
                if(mode==2) key(s,KeyEvent.VK_G,0);
                mouse(s,MouseEvent.MOUSE_MOVED,500,350,MouseEvent.NOBUTTON);
                var image=preview(s);
                assertFalse(empty(image));
                assertEquals(50,s.camera().screenToWorldX(500),1e-9);
                assertEquals(37.5,s.camera().screenToWorldY(350),1e-9);
            }
        });
    }

    @Test void realKeyHandlerKeepsCellToolAcrossMaterialsAndDoesNotConflict() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession(); var w=session.world();
            key(s,KeyEvent.VK_SPACE,0); // B must not unpause.
            key(s,KeyEvent.VK_B,0); // PEN
            key(s,KeyEvent.VK_3,0); // fixed STONE
            key(s,KeyEvent.VK_7,0); // fixed GRANITE
            key(s,KeyEvent.VK_2,0); // WATER, still PEN
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            at(s,MouseEvent.MOUSE_RELEASED,20,30,MouseEvent.BUTTON1);
            assertEquals(Material.AIR,w.get(20,30));
            session.applyCommandsAtSaveBarrier();
            assertEquals(Material.WATER,w.get(20,30)); assertEquals(Material.AIR,w.get(21,30));
            key(s,KeyEvent.VK_B,InputEvent.CTRL_DOWN_MASK); // Ctrl shortcuts do not toggle the tool.
            key(s,KeyEvent.VK_1,InputEvent.SHIFT_DOWN_MASK);
            at(s,MouseEvent.MOUSE_PRESSED,25,30,MouseEvent.BUTTON1);
            at(s,MouseEvent.MOUSE_RELEASED,25,30,MouseEvent.BUTTON1);
            session.applyCommandsAtSaveBarrier();
            assertEquals(Material.SAND,w.get(25,30)); assertEquals(Material.AIR,w.get(26,30));
            key(s,KeyEvent.VK_B,0); // BRUSH
            key(s,KeyEvent.VK_9,0); // MARBLE, then back to water
            key(s,KeyEvent.VK_2,0);
            at(s,MouseEvent.MOUSE_PRESSED,40,30,MouseEvent.BUTTON1);
            at(s,MouseEvent.MOUSE_RELEASED,40,30,MouseEvent.BUTTON1);
            session.applyCommandsAtSaveBarrier();
            assertEquals(Material.WATER,w.get(43,30)); assertEquals(Material.AIR,w.get(44,30));
            assertEquals(0,session.cellularTicks());
            key(s,KeyEvent.VK_N,0); assertEquals(1,session.cellularTicks());
        });
    }

    @Test void rightClickPreviewMatchesCellErasureForBothTools() throws Exception {
        onEdt(()-> {
            for(boolean pen:new boolean[]{false,true}) {
                var s=sandbox(); var session=s.fixedSession(); var w=session.world();
                if(pen) key(s,KeyEvent.VK_B,0);
                for(int y=25;y<=35;y++) for(int x=15;x<=25;x++) w.set(x,y,Material.WOOD);
                at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON3);
                var image=preview(s);
                session.applyCommandsAtSaveBarrier();
                for(int y=26;y<=34;y++) for(int x=16;x<=24;x++) {
                    boolean erased=w.get(x,y)==Material.AIR;
                    boolean neighbor=w.get(x+1,y)==Material.AIR;
                    if(erased!=neighbor) assertEquals(Color.WHITE.getRGB(),image.getRGB((x+1)*8,y*8+4),"boundary at "+x+","+y);
                    if(erased) assertTrue(pen?x==20 && y==30:(x-20)*(x-20)+(y-30)*(y-30)<=9);
                }
                assertEquals(pen?1:29,java.util.stream.IntStream.rangeClosed(26,34).map(y->(int)java.util.stream.IntStream.rangeClosed(16,24).filter(x->w.get(x,y)==Material.AIR).count()).sum());
            }
        });
    }

    @Test void rightClickPreviewHighlightsWholeOwnedBlockAndErasesIt() throws Exception {
        onEdt(()-> {
            for(int size:new int[]{4,8}) for(boolean pen:new boolean[]{false,true}) {
                var s=sandbox(size); var session=s.fixedSession(); var b=session.blocks();
                assertTrue(b.place(18,22,false,Material.MARBLE));
                var block=b.blockAt(18,22);
                key(s,KeyEvent.VK_3,0); // block material also changes right-click preview
                if(pen) key(s,KeyEvent.VK_B,0);
                at(s,MouseEvent.MOUSE_PRESSED,18,22,MouseEvent.BUTTON3);
                var image=preview(s);
                assertEquals(Color.ORANGE.getRGB(),image.getRGB(block.x()*8,(block.y()+size-1)*8+4));
                session.applyCommandsAtSaveBarrier();
                assertNull(b.blockAt(18,22));
                for(int y=block.y();y<block.y()+size;y++) for(int x=block.x();x<block.x()+size;x++) assertEquals(Material.AIR,session.world().get(x,y));
            }
        });
    }

    @Test void penErasureDoesNotDeleteBlocksOutsideTheInterpolatedCellLine() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession(); var b=session.blocks();
            assertTrue(b.place(8,11,false,Material.GRANITE));
            key(s,KeyEvent.VK_B,0);
            at(s,MouseEvent.MOUSE_PRESSED,0,4,MouseEvent.BUTTON3);
            at(s,MouseEvent.MOUSE_DRAGGED,16,34,MouseEvent.NOBUTTON);
            session.applyCommandsAtSaveBarrier();
            assertNotNull(b.blockAt(8,11));
        });
    }

    @Test void placementPreviewMatchesAuthoritativeInputForAllRocksAndSizes() throws Exception {
        onEdt(()-> {
            int[] keys={KeyEvent.VK_3,KeyEvent.VK_7,KeyEvent.VK_8,KeyEvent.VK_9};
            Material[] rocks={Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE};
            for(int size:new int[]{4,8}) for(int i=0;i<keys.length;i++) {
                var s=sandbox(size); var session=s.fixedSession(); var b=session.blocks(); var w=session.world();
                key(s,keys[i],0);
                at(s,MouseEvent.MOUSE_MOVED,18,22,MouseEvent.NOBUTTON);
                int bx=b.snapX(18),by=b.snapY(22);
                var saved=b.saveState(); long revision=w.mutationRevision();
                var image=preview(s);
                assertEquals(Color.GREEN.getRGB(),image.getRGB(bx*8,(by+size-1)*8+4));
                assertEquals(saved,b.saveState()); assertEquals(revision,w.mutationRevision());
                at(s,MouseEvent.MOUSE_PRESSED,18,22,MouseEvent.BUTTON1);
                session.applyCommandsAtSaveBarrier();
                assertEquals(rocks[i],w.get(bx,by)); assertNotNull(b.blockAt(18,22));
                image=preview(s);
                assertEquals(Color.RED.getRGB(),image.getRGB(bx*8,(by+size-1)*8+4));
                at(s,MouseEvent.MOUSE_RELEASED,18,22,MouseEvent.BUTTON1);
                w.set(34,22,Material.WATER);
                at(s,MouseEvent.MOUSE_MOVED,34,22,MouseEvent.NOBUTTON);
                image=preview(s); int waterX=b.snapX(34),waterY=b.snapY(22);
                assertEquals(Color.RED.getRGB(),image.getRGB(waterX*8,(waterY+size-1)*8+4));
                at(s,MouseEvent.MOUSE_PRESSED,34,22,MouseEvent.BUTTON1);
                session.applyCommandsAtSaveBarrier(); assertNull(b.blockAt(34,22)); assertEquals(Material.WATER,w.get(34,22));
                if(b.snapY(0)<0) {
                    at(s,MouseEvent.MOUSE_MOVED,18,0,MouseEvent.NOBUTTON);
                    image=preview(s);
                    assertEquals(Color.RED.getRGB(),image.getRGB(bx*8,(b.snapY(0)+size-1)*8+4));
                    assertFalse(b.canPlace(18,0));
                }
            }
        });
    }

    @Test void focusLossAndLeavingWorldHidePreviewAndStopStroke() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession(); var w=session.world();
            key(s,KeyEvent.VK_B,0);
            at(s,MouseEvent.MOUSE_MOVED,20,30,MouseEvent.NOBUTTON); assertFalse(empty(preview(s)));
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1); session.applyCommandsAtSaveBarrier();
            var lost=new FocusEvent(s,FocusEvent.FOCUS_LOST);
            for(var l:s.getFocusListeners()) l.focusLost(lost);
            assertTrue(empty(preview(s)));
            at(s,MouseEvent.MOUSE_DRAGGED,25,30,MouseEvent.NOBUTTON);
            assertTrue(empty(preview(s))); session.applyCommandsAtSaveBarrier();
            assertEquals(Material.AIR,w.get(25,30));
            var gained=new FocusEvent(s,FocusEvent.FOCUS_GAINED);
            for(var l:s.getFocusListeners()) l.focusGained(gained);
            at(s,MouseEvent.MOUSE_MOVED,25,30,MouseEvent.NOBUTTON); assertFalse(empty(preview(s)));
            at(s,MouseEvent.MOUSE_DRAGGED,27,30,MouseEvent.NOBUTTON);
            session.applyCommandsAtSaveBarrier(); assertEquals(Material.AIR,w.get(27,30));
            mouse(s,MouseEvent.MOUSE_EXITED,801,240,MouseEvent.NOBUTTON); assertTrue(empty(preview(s)));
            s.camera().pan(500,0);
            at(s,MouseEvent.MOUSE_MOVED,20,30,MouseEvent.NOBUTTON); assertTrue(empty(preview(s)));
        });
    }

    @Test void miningUsesPenPreviewAndOtherShortcutsRemainIndependent() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession();
            at(s,MouseEvent.MOUSE_MOVED,20,30,MouseEvent.NOBUTTON);
            assertFalse(empty(preview(s)));
            key(s,KeyEvent.VK_F3,0); key(s,KeyEvent.VK_F9,0);
            key(s,KeyEvent.VK_M,0); assertEquals("PEN",s.toolLabel());
            assertEquals(Color.WHITE.getRGB(),preview(s).getRGB(20*8,30*8+4));
            key(s,KeyEvent.VK_B,0); assertEquals("PEN",s.toolLabel());
            key(s,KeyEvent.VK_F1,0); assertFalse(empty(preview(s)));
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            session.applyCommandsAtSaveBarrier();
            assertEquals(Material.SAND,session.world().get(20,30));
            assertEquals(Material.SAND,session.world().get(21,30));
        });
    }

    @Test void miningCursorIgnoresDrawingToolMaterialAndToggleThenRestoresSelection() throws Exception {
        onEdt(()-> {
            var reference=sandbox();
            key(reference,KeyEvent.VK_B,0);
            at(reference,MouseEvent.MOUSE_MOVED,20,30,MouseEvent.NOBUTTON);
            var referenceImage=preview(reference);
            var expected=referenceImage.getRGB(0,0,800,600,null,0,800);
            for(boolean pen:new boolean[]{false,true}) {
                var s=sandbox();
                if(pen) key(s,KeyEvent.VK_B,0);
                at(s,MouseEvent.MOUSE_MOVED,20,30,MouseEvent.NOBUTTON);
                key(s,KeyEvent.VK_M,0);
                assertEquals("PEN",s.toolLabel());
                for(int code:new int[]{KeyEvent.VK_2,KeyEvent.VK_3,KeyEvent.VK_7,KeyEvent.VK_8,KeyEvent.VK_9}) {
                    key(s,code,0);
                    key(s,KeyEvent.VK_B,0);
                    assertEquals("PEN",s.toolLabel());
                    var image=preview(s);
                    assertArrayEquals(expected,image.getRGB(0,0,800,600,null,0,800));
                    assertEquals(Color.WHITE.getRGB(),image.getRGB(20*8,30*8+4));
                    assertEquals(Color.WHITE.getRGB(),image.getRGB(21*8,30*8+4));
                }
                var lost=new FocusEvent(s,FocusEvent.FOCUS_LOST);
                for(var listener:s.getFocusListeners()) listener.focusLost(lost);
                assertTrue(empty(preview(s)));
                var gained=new FocusEvent(s,FocusEvent.FOCUS_GAINED);
                for(var listener:s.getFocusListeners()) listener.focusGained(gained);
                at(s,MouseEvent.MOUSE_MOVED,20,30,MouseEvent.NOBUTTON);
                assertFalse(empty(preview(s)));
                s.camera().pan(500,0);
                at(s,MouseEvent.MOUSE_MOVED,20,30,MouseEvent.NOBUTTON);
                assertTrue(empty(preview(s)));
                s.camera().pan(-500,0);
                at(s,MouseEvent.MOUSE_MOVED,20,30,MouseEvent.NOBUTTON);
                key(s,KeyEvent.VK_F1,0);
                assertEquals("BLOCK 8x8",s.toolLabel());
                key(s,KeyEvent.VK_2,0);
                assertEquals(pen?"PEN (B)":"BRUSH (B)",s.toolLabel());
                at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
                s.fixedSession().applyCommandsAtSaveBarrier();
                assertEquals(Material.WATER,s.fixedSession().world().get(20,30));
                assertEquals(pen?Material.AIR:Material.WATER,s.fixedSession().world().get(21,30));
            }
        });
    }

    @Test void miningInputStillTargetsBlockAndAccumulatesWork() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession(); var b=session.blocks();
            assertTrue(b.place(16,291,false,Material.STONE));
            s.camera().pan(0,275);
            key(s,KeyEvent.VK_SPACE,0);
            key(s,KeyEvent.VK_M,0);
            mouse(s,MouseEvent.MOUSE_PRESSED,18*8+4,(294-275)*8+4,MouseEvent.BUTTON1);
            key(s,KeyEvent.VK_N,0);
            assertEquals(2,session.mining().progressAt(18,294).accumulatedWork());
            assertEquals(Material.STONE,session.world().get(18,294));
            mouse(s,MouseEvent.MOUSE_RELEASED,18*8+4,(294-275)*8+4,MouseEvent.BUTTON1);
            key(s,KeyEvent.VK_N,0);
            assertEquals(2,session.mining().progressAt(18,294).accumulatedWork());
        });
    }

    @Test void freshPressAfterFocusLossStartsANewStroke() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession();
            key(s,KeyEvent.VK_B,0);
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            session.applyCommandsAtSaveBarrier();
            var lost=new FocusEvent(s,FocusEvent.FOCUS_LOST);
            for(var l:s.getFocusListeners()) l.focusLost(lost);
            at(s,MouseEvent.MOUSE_PRESSED,25,30,MouseEvent.BUTTON1);
            session.applyCommandsAtSaveBarrier();
            assertEquals(Material.SAND,session.world().get(25,30));
            assertEquals(Material.AIR,session.world().get(22,30));
        });
    }

    @Test void cellPreviewAndInputFollowCameraPanAndZoom() throws Exception {
        onEdt(()-> {
            for(double zoom:new double[]{4,8,16}) {
                var s=sandbox(); var camera=s.camera(); var session=s.fixedSession();
                camera.zoomAt(zoom,0,0); camera.pan(5.25,8.5);
                key(s,KeyEvent.VK_B,0);
                int px=(int)Math.round(camera.worldToScreenX(20.5)),py=(int)Math.round(camera.worldToScreenY(30.5));
                mouse(s,MouseEvent.MOUSE_MOVED,px,py,MouseEvent.NOBUTTON);
                int cx=(int)Math.floor(camera.screenToWorldX(px)),cy=(int)Math.floor(camera.screenToWorldY(py));
                var image=preview(s);
                int edge=(int)Math.round(camera.worldToScreenX(cx));
                int middle=(int)Math.round((camera.worldToScreenY(cy)+camera.worldToScreenY(cy+1))/2);
                assertEquals(Color.WHITE.getRGB(),image.getRGB(edge,middle));
                mouse(s,MouseEvent.MOUSE_PRESSED,px,py,MouseEvent.BUTTON1);
                session.applyCommandsAtSaveBarrier();
                assertEquals(Material.SAND,session.world().get(cx,cy));
                assertEquals(Material.AIR,session.world().get(cx+1,cy));
            }
        });
    }

    @Test void collectionInputModesPauseAndLifecycle() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession(); var world=session.world();
            for(int y=27;y<=33;y++) for(int x=17;x<=23;x++) world.set(x,y,Material.SAND);
            key(s,KeyEvent.VK_SPACE,0);
            key(s,KeyEvent.VK_B,0); // remember PEN
            key(s,KeyEvent.VK_G,0); assertEquals("COLLECT",s.toolLabel());
            key(s,KeyEvent.VK_B,0); assertEquals("COLLECT",s.toolLabel());
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON3);
            key(s,KeyEvent.VK_N,0); assertEquals(0,session.collectedMaterials().count());
            at(s,MouseEvent.MOUSE_RELEASED,20,30,MouseEvent.BUTTON3);
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            assertEquals(0,session.collectedMaterials().count());
            session.applyCommandsAtSaveBarrier(); assertEquals(0,session.collectedMaterials().count());
            key(s,KeyEvent.VK_N,0); assertEquals(4,session.collectedMaterials().count());
            key(s,KeyEvent.VK_M,0); assertEquals("PEN",s.toolLabel());
            key(s,KeyEvent.VK_G,0); assertEquals("COLLECT",s.toolLabel());
            key(s,KeyEvent.VK_N,0); assertEquals(4,session.collectedMaterials().count());
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            at(s,MouseEvent.MOUSE_RELEASED,20,30,MouseEvent.BUTTON1);
            key(s,KeyEvent.VK_N,0); assertEquals(4,session.collectedMaterials().count());
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            for(var listener:s.getFocusListeners()) listener.focusLost(new FocusEvent(s,FocusEvent.FOCUS_LOST));
            for(var listener:s.getFocusListeners()) listener.focusGained(new FocusEvent(s,FocusEvent.FOCUS_GAINED));
            key(s,KeyEvent.VK_N,0); assertEquals(4,session.collectedMaterials().count());
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            mouse(s,MouseEvent.MOUSE_EXITED,801,240,MouseEvent.NOBUTTON);
            assertTrue(empty(preview(s)));
            key(s,KeyEvent.VK_N,0); assertEquals(4,session.collectedMaterials().count());
            key(s,KeyEvent.VK_F1,0); assertEquals("PEN (B)",s.toolLabel());
        });
    }

    @Test void collectionPreviewUsesTheSameDiscreteBoundary() throws Exception {
        onEdt(()-> {
            var s=sandbox(); key(s,KeyEvent.VK_G,0);
            at(s,MouseEvent.MOUSE_MOVED,20,30,MouseEvent.NOBUTTON);
            var image=preview(s);
            for(int dy=-3;dy<=3;dy++) for(int dx=-3;dx<=3;dx++) {
                if(!miningsim.app.ToolGeometry.contains(dx,dy,3)) continue;
                if(!miningsim.app.ToolGeometry.contains(dx-1,dy,3)) {
                    int pixel=image.getRGB((20+dx)*8,(30+dy)*8+4);
                    assertTrue(((pixel>>8)&255)>((pixel>>16)&255),"collect edge "+dx+","+dy);
                }
            }
        });
    }

    @Test void allModeTransitionsAreExplicit() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var bar=s.modeToolbar();
            var edit=miningsim.app.InteractionMode.EDIT;
            var mine=miningsim.app.InteractionMode.MINING;
            var collect=miningsim.app.InteractionMode.COLLECT;
            assertTrue(bar.button(edit).isSelected()); assertTrue(bar.dumpButton().isEnabled());
            key(s,KeyEvent.VK_M,0); key(s,KeyEvent.VK_M,0); assertTrue(bar.button(mine).isSelected());
            bar.button(collect).doClick(); assertTrue(bar.button(collect).isSelected());
            key(s,KeyEvent.VK_G,0); assertTrue(bar.button(collect).isSelected());
            bar.button(edit).doClick(); assertTrue(bar.button(edit).isSelected());
            key(s,KeyEvent.VK_F2,0); assertTrue(bar.button(mine).isSelected());
            key(s,KeyEvent.VK_F5,0); assertTrue(bar.button(collect).isSelected());
            key(s,KeyEvent.VK_F6,0); assertTrue(bar.button(miningsim.app.InteractionMode.DUMP).isSelected());
            key(s,KeyEvent.VK_F1,0); assertTrue(bar.button(edit).isSelected());
        });
    }

    @Test void dumpSelectionPauseCancellationAndEditIndependence() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession();
            session.collectedMaterials().restoreFraction(Material.GRAVEL,miningsim.resource.OreComposition.EMPTY,7);
            key(s,KeyEvent.VK_SPACE,0); key(s,KeyEvent.VK_2,0); key(s,KeyEvent.VK_B,0);
            key(s,KeyEvent.VK_F6,0);
            assertTrue(s.dumpScroll().isVisible()); assertFalse(s.paletteScroll().isVisible());
            assertFalse(s.dumpPalette().button(Material.GRAVEL).isSelected());
            assertTrue(s.dumpPalette().button(Material.GRAVEL).isVisible());
            assertFalse(s.dumpPalette().button(Material.SAND).isEnabled());
            assertFalse(s.dumpPalette().button(Material.SAND).isVisible());
            key(s,KeyEvent.VK_1,InputEvent.SHIFT_DOWN_MASK); key(s,KeyEvent.VK_B,0);
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON3);
            key(s,KeyEvent.VK_N,0); assertEquals(7,session.collectedMaterials().count());
            at(s,MouseEvent.MOUSE_RELEASED,20,30,MouseEvent.BUTTON3);
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            key(s,KeyEvent.VK_N,0); assertEquals(7,session.collectedMaterials().count());
            s.dumpPalette().button(Material.GRAVEL).doClick();
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            assertEquals(7,session.collectedMaterials().count());
            key(s,KeyEvent.VK_N,0); assertEquals(3,session.collectedMaterials().count());
            for(var listener:s.getFocusListeners()) listener.focusLost(new FocusEvent(s,FocusEvent.FOCUS_LOST));
            key(s,KeyEvent.VK_N,0); assertEquals(3,session.collectedMaterials().count());
            key(s,KeyEvent.VK_F1,0); assertEquals("PEN (B)",s.toolLabel());
            assertTrue(s.materialPalette().materialButton(Material.WATER).isSelected());
            assertFalse(s.dumpScroll().isVisible());
        });
    }
    @Test void dumpMaterialSwitchAndSessionReplacementCancelHold() throws Exception {
        onEdt(()-> {
            var s=new Main.Sandbox(false,4,(message,title)->true); s.setSize(800,600); s.camera().zoomAt(8,0,0);
            var session=s.fixedSession();
            session.collectedMaterials().restoreFraction(Material.SAND,miningsim.resource.OreComposition.EMPTY,10);
            session.collectedMaterials().restoreFraction(Material.SOIL,miningsim.resource.OreComposition.EMPTY,10);
            key(s,KeyEvent.VK_SPACE,0); key(s,KeyEvent.VK_F6,0);
            s.dumpPalette().button(Material.SAND).doClick();
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            session.applyCommandsAtSaveBarrier(); assertTrue(session.dumpController().active());
            s.dumpPalette().button(Material.SOIL).doClick();
            key(s,KeyEvent.VK_N,0); assertEquals(20,session.collectedMaterials().count());
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            key(s,KeyEvent.VK_N,0); assertEquals(6,session.collectedMaterials().count(Material.SOIL));
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            key(s,KeyEvent.VK_F7,0);
            assertNotSame(session,s.fixedSession()); assertFalse(session.dumpController().active());
            key(s,KeyEvent.VK_N,0); assertEquals(0,s.fixedSession().collectedMaterials().count());
            s.fixedSession().collectedMaterials().restoreFraction(Material.SOIL,miningsim.resource.OreComposition.EMPTY,2);
            key(s,KeyEvent.VK_N,0);
            assertTrue(s.dumpPalette().button(Material.SOIL).isVisible());
            assertFalse(s.dumpPalette().button(Material.SOIL).isSelected());
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1); key(s,KeyEvent.VK_N,0);
            assertEquals(2,s.fixedSession().collectedMaterials().count(Material.SOIL));
        });
    }

    @Test void dumpPaletteTracksStacksAndRequiresNewSelection() throws Exception {
        onEdt(()-> {
            var s=sandbox(); var session=s.fixedSession();
            key(s,KeyEvent.VK_SPACE,0); key(s,KeyEvent.VK_F6,0);
            for(var material:DumpPalette.MATERIALS) assertFalse(s.dumpPalette().button(material).isVisible());
            assertTrue(s.dumpPalette().getComponent(0).isVisible());
            key(s,KeyEvent.VK_F1,0);
            session.collectedMaterials().restoreFraction(Material.SAND,miningsim.resource.OreComposition.EMPTY,4);
            session.collectedMaterials().restoreFraction(Material.SOIL,miningsim.resource.OreComposition.EMPTY,8);
            key(s,KeyEvent.VK_F6,0);
            var sand=s.dumpPalette().button(Material.SAND); var soil=s.dumpPalette().button(Material.SOIL);
            assertTrue(sand.isVisible()); assertTrue(soil.isVisible()); assertFalse(sand.isSelected()); assertFalse(soil.isSelected());
            sand.doClick(); assertTrue(sand.isSelected());
            assertFalse(sand.isContentAreaFilled()); assertEquals(new Color(46,83,67),sand.getBackground());
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1); key(s,KeyEvent.VK_N,0);
            assertFalse(sand.isVisible()); assertFalse(sand.isSelected()); assertTrue(soil.isVisible()); assertFalse(soil.isSelected());
            key(s,KeyEvent.VK_N,0); assertEquals(8,session.collectedMaterials().count(Material.SOIL));
            key(s,KeyEvent.VK_F1,0);
            session.world().set(1,1,Material.SAND); assertEquals(miningsim.block.MaterialCollection.Result.COLLECTED,session.collection().collect(1,1));
            key(s,KeyEvent.VK_F6,0); assertTrue(sand.isVisible()); assertFalse(sand.isSelected()); assertFalse(soil.isSelected());
            soil.doClick(); key(s,KeyEvent.VK_F1,0); key(s,KeyEvent.VK_F6,0); assertFalse(soil.isSelected());
        });
    }

    @Test void canceledAndConfirmedReplacementsStopAndIsolateCollection() throws Exception {
        onEdt(()-> {
            var accept=new boolean[]{false}; var messages=new java.util.ArrayList<String>();
            var s=new Main.Sandbox(false,4,(message,title)-> { messages.add(message); return accept[0]; });
            s.setSize(800,600); s.camera().zoomAt(8,0,0);
            var original=s.fixedSession();
            original.collectedMaterials().restoreFraction(Material.SAND,miningsim.resource.OreComposition.EMPTY,7);
            original.world().set(20,30,Material.WOOD);
            key(s,KeyEvent.VK_G,0);
            for(int code:new int[]{KeyEvent.VK_C,KeyEvent.VK_F7,KeyEvent.VK_F8,KeyEvent.VK_F4}) {
                at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
                original.applyCommandsAtSaveBarrier(); assertTrue(original.collectionController().active());
                key(s,code,0);
                assertSame(original,s.fixedSession()); assertFalse(original.collectionController().active());
                assertTrue(s.modeToolbar().button(miningsim.app.InteractionMode.COLLECT).isSelected());
                assertEquals(7,original.collectedMaterials().count()); assertEquals(Material.WOOD,original.world().get(20,30));
            }
            assertEquals(4,messages.size());
            assertTrue(messages.stream().allMatch(m->m.toLowerCase(java.util.Locale.ROOT).contains("collected material")));
            accept[0]=true;
            at(s,MouseEvent.MOUSE_PRESSED,20,30,MouseEvent.BUTTON1);
            original.applyCommandsAtSaveBarrier();
            key(s,KeyEvent.VK_F7,0);
            assertNotSame(original,s.fixedSession()); assertFalse(original.collectionController().active());
            assertEquals(0,s.fixedSession().collectedMaterials().count());
            assertEquals(8,s.fixedSession().blocks().rockBlockSizeCells());
            s.fixedSession().collectedMaterials().restoreFraction(Material.GRAVEL,miningsim.resource.OreComposition.EMPTY,2);
            var second=s.fixedSession(); key(s,KeyEvent.VK_C,0);
            assertNotSame(second,s.fixedSession()); assertEquals(0,s.fixedSession().collectedMaterials().count());
            key(s,KeyEvent.VK_F4,0); // fixed reference scene
            assertTrue(s.modeToolbar().button(miningsim.app.InteractionMode.COLLECT).isSelected());
            key(s,KeyEvent.VK_F4,0); // historical reference scene
            assertTrue(s.modeToolbar().button(miningsim.app.InteractionMode.EDIT).isSelected());
            assertFalse(s.modeToolbar().button(miningsim.app.InteractionMode.COLLECT).isEnabled());
            key(s,KeyEvent.VK_G,0);
            assertTrue(s.modeToolbar().button(miningsim.app.InteractionMode.EDIT).isSelected());
        });
    }
    @Test void cancelAndConfirmReplacementWithIndividualItems() throws Exception {
        onEdt(()-> {
            var accept=new boolean[]{false};
            var sandbox=new Main.Sandbox(false,4,(message,title)->accept[0]);
            var id=new miningsim.item.ItemId("test:lamp");
            var def=new miningsim.item.ItemDefinition(id,"lamp",miningsim.item.ItemCategory.TOOL,1,1,
                    miningsim.item.StoragePolicy.INDIVIDUAL,1,java.util.OptionalInt.of(10),java.util.OptionalLong.empty());
            var registry=new miningsim.item.ItemRegistry(java.util.List.of(def));
            var inventory=new miningsim.block.Inventory(miningsim.block.InventoryCapacity.unlimitedCapacity(),registry);
            var session=new miningsim.block.FixedBlockSession(new miningsim.world.World(16,17,miningsim.world.World.Mode.BEDROCK_ENABLED),1,4,inventory);
            long instanceId=session.allocateItemId();
            assertEquals(miningsim.block.Inventory.Status.SUCCESS,inventory.addInstance(new miningsim.item.ItemInstance(registry,instanceId,id,def.initialState())).status());
            try { var field=Main.Sandbox.class.getDeclaredField("fixed"); field.setAccessible(true); field.set(sandbox,session); }
            catch(ReflectiveOperationException ex) { throw new AssertionError(ex); }
            var before=inventory.snapshot();
            key(sandbox,KeyEvent.VK_C,0);
            assertSame(session,sandbox.fixedSession()); assertEquals(before,inventory.snapshot());
            accept[0]=true; key(sandbox,KeyEvent.VK_C,0);
            assertNotSame(session,sandbox.fixedSession()); assertTrue(sandbox.fixedSession().inventory().snapshot().slots().isEmpty());
            assertEquals(before,inventory.snapshot());
        });
    }
}
