package miningsim;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import miningsim.block.Inventory;
import miningsim.block.InventoryCapacity;
import miningsim.item.*;
import miningsim.resource.OreComposition;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;

class InventoryPanelTest {
    @Test void layoutReflowsAndSlotsStayCompact() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var inventory=new Inventory(InventoryCapacity.unlimitedCapacity(),new ItemRegistry(List.of()));
            var panel=new InventoryPanel(inventory.view(),()->{});
            var body=descendants(panel).stream().filter(c->"inventory.body".equals(c.getName())).map(c->(javax.swing.JPanel)c).findFirst().orElseThrow();
            var grid=descendants(panel).stream().filter(c->"inventory.slots".equals(c.getName())).map(c->(javax.swing.JPanel)c).findFirst().orElseThrow();
            var scroll=descendants(panel).stream().filter(javax.swing.JScrollPane.class::isInstance).map(javax.swing.JScrollPane.class::cast).findFirst().orElseThrow();
            var viewport=scroll.getViewport();
            viewport.setSize(950,500);
            for(var listener:viewport.getComponentListeners()) listener.componentResized(new java.awt.event.ComponentEvent(viewport,java.awt.event.ComponentEvent.COMPONENT_RESIZED));
            var layout=(java.awt.GridBagLayout)body.getLayout();
            assertEquals(1,layout.getConstraints(body.getComponent(1)).gridx);
            viewport.setSize(500,350);
            for(var listener:viewport.getComponentListeners()) listener.componentResized(new java.awt.event.ComponentEvent(viewport,java.awt.event.ComponentEvent.COMPONENT_RESIZED));
            assertEquals(0,layout.getConstraints(body.getComponent(1)).gridx);
            assertEquals(1,layout.getConstraints(body.getComponent(1)).gridy);
            grid.setSize(grid.getPreferredSize()); grid.doLayout();
            for(var component:grid.getComponents()) { assertEquals(72,component.getWidth()); assertEquals(72,component.getHeight()); }
            assertNotNull(button(panel,"X")); assertTrue(text(panel,"No collected materials"));
        });
    }
    @Test void theoreticalMassUsesAppropriateUnitsWithoutScientificNotation() {
        assertEquals("17.324 kg",miningsim.app.InventoryPresentation.theoreticalMass(new java.math.BigDecimal("17324298.9")));
        assertEquals("<0.001 g",miningsim.app.InventoryPresentation.theoreticalMass(new java.math.BigDecimal("0.000001")));
        assertEquals("1 t",miningsim.app.InventoryPresentation.theoreticalMass(new java.math.BigDecimal("1000000000")));
    }
    private static List<Component> descendants(Container root) {
        var result=new ArrayList<Component>();
        for(var child:root.getComponents()) { result.add(child); if(child instanceof Container c) result.addAll(descendants(c)); }
        return result;
    }
    private static JButton button(Container root,String text) {
        return descendants(root).stream().filter(c->c instanceof JButton b && b.getText().equals(text)).map(c->(JButton)c).findFirst().orElseThrow();
    }
    private static boolean text(Container root,String part) {
        return descendants(root).stream().anyMatch(c->c instanceof JLabel l && l.getText().contains(part));
    }
    @Test void sparseUnlimitedAndLimitedSlotsArePagedWithoutMassiveComponentTrees() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var definition=new ItemDefinition(new ItemId("test:ore"),"Test stack",ItemCategory.TOOL,1000,2000,StoragePolicy.STACKABLE,20,OptionalInt.empty(),OptionalLong.empty());
            var registry=new ItemRegistry(List.of(definition));
            var inventory=new Inventory(InventoryCapacity.unlimitedCapacity(),registry);
            inventory.restoreSlots(List.of(new Inventory.Slot(Integer.MAX_VALUE,new ItemStack(registry,definition.id(),3),null)));
            var panel=new InventoryPanel(inventory.view(),()->{});
            assertTrue(text(panel,"Unlimited")); assertTrue(descendants(panel).size()<200);
            var field=descendants(panel).stream().filter(JTextField.class::isInstance).map(JTextField.class::cast).findFirst().orElseThrow();
            field.setText(Integer.toString(Integer.MAX_VALUE)); button(panel,"Go to slot").doClick();
            button(panel,"#2147483647 Test stack × 3").doClick();
            assertTrue(text(panel,"Quantity: 3")); assertTrue(descendants(panel).size()<200);
            assertEquals(Integer.MAX_VALUE,inventory.view().slots().getFirst().index());
            var limited=new Inventory(InventoryCapacity.limited(1_000_000,2_000_000,Integer.MAX_VALUE),registry);
            var limitedPanel=new InventoryPanel(limited.view(),()->{});
            assertTrue(descendants(limitedPanel).size()<200); assertTrue(text(limitedPanel,"2147483647"));
        });
    }
    @Test void allAndOnlyNonemptyMaterialsCanBeSelectedWithoutMutation() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var inventory=new Inventory(InventoryCapacity.unlimitedCapacity(),new ItemRegistry(List.of()));
            var empty=new InventoryPanel(inventory.view(),()->{});
            assertTrue(text(empty,"No collected materials"));
            for(var material:DumpPalette.MATERIALS) inventory.addBulk(material,OreComposition.EMPTY,2);
            var before=inventory.snapshot(); var panel=new InventoryPanel(inventory.view(),()->{});
            assertFalse(text(panel,"No collected materials"));
            var materialButtons=descendants(panel).stream().filter(c->c instanceof JButton b && b.getIcon() instanceof MaterialPalette.Swatch).count();
            assertEquals(7,materialButtons);
            var sand=descendants(panel).stream().filter(c->c instanceof JButton b && b.getText().startsWith("Sand ·")).map(c->(JButton)c).findFirst().orElseThrow();
            sand.doClick(); assertTrue(text(panel,"No ore")); assertEquals(before,inventory.snapshot());
        });
    }
}
