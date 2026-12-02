package miningsim;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import javax.swing.SwingUtilities;
import miningsim.app.CellTool;
import miningsim.app.InteractionMode;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MaterialPaletteTest {
    @Test void materialLabelsFitAtPreferredSizeInBothStates() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var p=new MaterialPalette(m->{},t->{},()->{});
            for(var material:Material.values()) {
                var button=p.materialButton(material); if(button==null) continue;
                java.awt.Dimension previous=null;
                for(boolean selected:new boolean[]{false,true}) {
                    p.showState(selected?material:Material.AIR,CellTool.BRUSH,true);
                    var size=button.getPreferredSize(); var insets=button.getInsets();
                    int requiredWidth=insets.left+insets.right+button.getIcon().getIconWidth()+button.getIconTextGap()+button.getFontMetrics(button.getFont()).stringWidth(button.getText())+4;
                    assertTrue(size.width>=requiredWidth,material+" selected="+selected+" width="+size.width+" required="+requiredWidth);
                    assertTrue(size.height>=insets.top+insets.bottom+Math.max(button.getIcon().getIconHeight(),button.getFontMetrics(button.getFont()).getHeight())+4,material.toString());
                    var view=new java.awt.Rectangle(insets.left,insets.top,size.width-insets.left-insets.right,size.height-insets.top-insets.bottom);
                    String shown=SwingUtilities.layoutCompoundLabel(button,button.getFontMetrics(button.getFont()),button.getText(),button.getIcon(),
                            button.getVerticalAlignment(),button.getHorizontalAlignment(),button.getVerticalTextPosition(),button.getHorizontalTextPosition(),
                            view,new java.awt.Rectangle(),new java.awt.Rectangle(),button.getIconTextGap());
                    assertEquals(button.getText(),shown,material+" selected="+selected+" size="+size);
                    if(previous!=null) assertEquals(previous,size,material.toString());
                    previous=size;
                }
            }
        });
    }
    private static void key(Main.Sandbox s,int code,int modifiers) {
        var e=new KeyEvent(s,KeyEvent.KEY_PRESSED,0,modifiers,code,KeyEvent.CHAR_UNDEFINED);
        for(var l:s.getKeyListeners()) l.keyPressed(e);
    }
    @Test void buttonsAndKeyboardShareSelection() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var s=new Main.Sandbox(false); var p=s.materialPalette();
            int count=0;
            for(var material:Material.values()) {
                var button=p.materialButton(material);
                if(button==null) continue;
                count++; assertNotNull(button.getIcon()); assertNotNull(button.getToolTipText());
                button.doClick(); assertTrue(button.isSelected());
            }
            assertEquals(13,count); assertNull(p.materialButton(Material.AIR)); assertNull(p.materialButton(Material.BEDROCK));
            key(s,KeyEvent.VK_7,InputEvent.SHIFT_DOWN_MASK); assertTrue(p.materialButton(Material.GRANITE_GRIT).isSelected());
            p.toolButton(CellTool.PEN).doClick(); assertTrue(p.toolButton(CellTool.PEN).isSelected());
            p.toolButton(CellTool.PEN).doClick(); assertTrue(p.toolButton(CellTool.PEN).isSelected());
            key(s,KeyEvent.VK_B,0); assertTrue(p.toolButton(CellTool.BRUSH).isSelected());
            s.changeMode(InteractionMode.MINING); assertFalse(s.paletteScroll().isVisible());
            s.changeMode(InteractionMode.EDIT); assertTrue(s.paletteScroll().isVisible());
            assertTrue(p.materialButton(Material.GRANITE_GRIT).isSelected()); assertTrue(p.toolButton(CellTool.BRUSH).isSelected());
            for(var mode:InteractionMode.values()) assertNotNull(s.modeToolbar().button(mode).getIcon());
            assertNotNull(s.modeToolbar().dumpButton().getIcon()); assertFalse(s.modeToolbar().dumpButton().isEnabled());
        });
    }
    @Test void groupsAvailabilityAndResponsiveHeight() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var p=new MaterialPalette(m->{},t->{},()->{});
            var fixed=(javax.swing.JPanel)p.getComponent(1);
            var granular=(javax.swing.JPanel)p.getComponent(2);
            var liquids=(javax.swing.JPanel)p.getComponent(3);
            assertEquals(fixed,p.materialButton(Material.STONE).getParent());
            assertEquals(fixed,p.materialButton(Material.WOOD).getParent());
            assertEquals(granular,p.materialButton(Material.GRANITE_GRIT).getParent());
            assertEquals(granular,p.materialButton(Material.SAND).getParent());
            assertEquals(liquids,p.materialButton(Material.WATER).getParent());
            p.showState(Material.STONE,CellTool.BRUSH,false);
            assertFalse(p.materialButton(Material.GRANITE).isEnabled());
            assertTrue(p.materialButton(Material.STONE).isEnabled());
            assertTrue(p.materialButton(Material.GRANITE_GRIT).isEnabled());
            p.resizeForWidth(1200); int wide=p.getPreferredSize().height;
            p.resizeForWidth(260); int narrow=p.getPreferredSize().height;
            assertTrue(narrow>wide,wide+" -> "+narrow);
            var image=new java.awt.image.BufferedImage(32,32,java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for(var material:Material.values()) {
                var button=p.materialButton(material); if(button==null) continue;
                var g=image.createGraphics(); button.getIcon().paintIcon(button,g,0,0); g.dispose();
            }
        });
    }
    @Test void replacementAndRepeatedViewportResizePreserveContracts() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var s=new Main.Sandbox(false,8,(message,title)->true);
            var p=s.materialPalette();
            p.materialButton(Material.GRANITE).doClick();
            p.toolButton(CellTool.PEN).doClick();
            key(s,KeyEvent.VK_F4,0); // fixed reference scene
            assertTrue(p.materialButton(Material.GRANITE).isEnabled());
            key(s,KeyEvent.VK_F4,0); // historical scene
            assertFalse(p.materialButton(Material.GRANITE).isEnabled());
            assertTrue(p.toolButton(CellTool.PEN).isSelected());
            key(s,KeyEvent.VK_7,0);
            assertTrue(p.materialButton(Material.GRANITE).isSelected());
            key(s,KeyEvent.VK_C,0); // fixed session again
            assertTrue(p.materialButton(Material.GRANITE).isEnabled());
            s.setSize(800,600);
            var event=new java.awt.event.ComponentEvent(s,java.awt.event.ComponentEvent.COMPONENT_RESIZED);
            for(var listener:s.getComponentListeners()) listener.componentResized(event);
            double x=s.camera().screenToWorldX(400), y=s.camera().screenToWorldY(300), zoom=s.camera().zoom();
            for(int i=0;i<20;i++) {
                s.changeMode(InteractionMode.MINING); s.setSize(800,700);
                for(var listener:s.getComponentListeners()) listener.componentResized(event);
                s.changeMode(InteractionMode.EDIT); s.setSize(800,600);
                for(var listener:s.getComponentListeners()) listener.componentResized(event);
            }
            assertEquals(x,s.camera().screenToWorldX(400),1e-9);
            assertEquals(y,s.camera().screenToWorldY(300),1e-9);
            assertEquals(zoom,s.camera().zoom());
        });
    }
}
