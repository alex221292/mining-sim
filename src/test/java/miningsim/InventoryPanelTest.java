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
import miningsim.resource.OreId;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;

class InventoryPanelTest {
    @Test void equipmentActionsKeepSelectionSeparateFromActiveInstance() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var r=BuiltInItemCatalog.registry(); var inv=new Inventory(InventoryCapacity.limited(50_000_000,40_000_000,20),r);
            var pick=r.require(new ItemId("miningsim:iron_pickaxe")); var lamp=r.require(new ItemId("miningsim:headlamp"));
            inv.addInstance(new ItemInstance(r,1,pick.id(),pick.initialState()));
            inv.addInstance(new ItemInstance(r,2,lamp.id(),lamp.initialState()));
            var before=inv.snapshot(); long[] active={0};
            var panel=new InventoryPanel(inv.view(),"Player Inventory",()->{},0,(id,equip)-> { active[0]=equip?id:0; return true; });
            button(panel,"#0 Iron Pickaxe").doClick(); button(panel,"Equip").doClick();
            assertEquals(1,active[0]); assertTrue(text(panel,"Equipped")); assertNotNull(button(panel,"Unequip"));
            button(panel,"#1 Headlamp").doClick(); assertFalse(text(panel,"Equipped"));
            assertNotEquals(button(panel,"#0 Iron Pickaxe").getBackground(),button(panel,"#1 Headlamp").getBackground());
            assertFalse(descendants(panel).stream().anyMatch(c->c instanceof JButton b && b.getText().equals("Equip")));
            button(panel,"#0 Iron Pickaxe").doClick(); button(panel,"Unequip").doClick(); assertEquals(0,active[0]);
            assertEquals(before,inv.snapshot());
        });
    }
    @Test void slotNavigationBoundariesSelectionAndErrors() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var r=BuiltInItemCatalog.registry(); var definition=r.require(new ItemId("miningsim:steel_plate"));
            var inv=new Inventory(InventoryCapacity.limited(1_000_000_000,1_000_000_000,125),r);
            inv.restoreSlots(List.of(new Inventory.Slot(2,new ItemStack(r,definition.id(),3),null),new Inventory.Slot(121,new ItemStack(r,definition.id(),5),null)));
            var before=inv.snapshot(); var panel=new InventoryPanel(inv.view(),()->{});
            var prev=button(panel,"Previous"); var next=button(panel,"Next"); var go=button(panel,"Go to slot");
            var field=descendants(panel).stream().filter(JTextField.class::isInstance).map(JTextField.class::cast).findFirst().orElseThrow();
            assertFalse(prev.isEnabled()); assertTrue(next.isEnabled()); assertTrue(text(panel,"Page 1 / 3 · Slots 0–59"));
            field.setText(" 2 "); field.postActionEvent(); assertTrue(text(panel,"Quantity: 3"));
            var selected=button(panel,"#2 Steel Plate × 3"); var selectedColor=selected.getBackground();
            assertNotEquals(button(panel,"#3 Empty").getBackground(),selectedColor);
            for(String invalid:List.of("", "abc", "-1", "125", "999999999999999999999999")) {
                field.setText(invalid); go.doClick(); assertTrue(text(panel,"Enter a valid slot index."));
                assertTrue(text(panel,"Quantity: 3")); assertEquals(selectedColor,button(panel,"#2 Steel Plate × 3").getBackground());
            }
            next.doClick(); assertTrue(text(panel,"Page 2 / 3 · Slots 60–119"));
            next.doClick(); assertTrue(text(panel,"Page 3 / 3 · Slots 120–124")); assertFalse(next.isEnabled());
            prev.doClick(); prev.doClick(); assertFalse(prev.isEnabled());
            assertEquals(selectedColor,button(panel,"#2 Steel Plate × 3").getBackground());
            field.setText("121"); go.doClick(); assertTrue(text(panel,"Quantity: 5")); assertTrue(text(panel,"Page 3 / 3"));
            field.setText("120"); go.doClick(); assertTrue(text(panel,"Empty slot #120"));
            assertEquals(selectedColor,button(panel,"#120 Empty").getBackground());
            assertFalse(text(panel,"Enter a valid slot index."));
            var combo=descendants(panel).stream().filter(javax.swing.JComboBox.class::isInstance).map(javax.swing.JComboBox.class::cast).findFirst().orElseThrow();
            combo.setSelectedIndex(1); assertTrue(text(panel,"Quantity: 3")); assertTrue(text(panel,"Page 1 / 3"));
            combo.setSelectedIndex(1); assertTrue(text(panel,"Quantity: 3"));
            assertEquals(before,inv.snapshot());
        });
    }
    @Test void emptyAndZeroCapacityHaveDisabledNavigation() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for(var capacity:List.of(InventoryCapacity.unlimitedCapacity(),InventoryCapacity.limited(0,0,0),InventoryCapacity.limited(1,1,1))) {
                var panel=new InventoryPanel(new Inventory(capacity,new ItemRegistry(List.of())).view(),()->{});
                assertFalse(button(panel,"Previous").isEnabled()); assertFalse(button(panel,"Next").isEnabled());
                assertTrue(text(panel,"Page 1 / 1"));
                if(!capacity.unlimited() && capacity.itemSlots()==0) assertTrue(text(panel,"No slots"));
            }
        });
    }
    @Test void itemPresentationFormatsStateWithoutChangingIt() throws Exception {
        assertEquals("Tool",miningsim.app.InventoryPresentation.category(ItemCategory.TOOL));
        assertEquals("Placeable",miningsim.app.InventoryPresentation.category(ItemCategory.PLACEABLE));
        assertEquals("Equipment",miningsim.app.InventoryPresentation.category(ItemCategory.EQUIPMENT));
        assertEquals("Specialized equipment",miningsim.app.InventoryPresentation.category(ItemCategory.SPECIALIZED_EQUIPMENT));
        assertEquals("Charge: 0% (0 / 10 Wh)",miningsim.app.InventoryPresentation.charge(0,36_000_000));
        assertEquals("Charge: 50% (5 / 10 Wh)",miningsim.app.InventoryPresentation.charge(18_000_000,36_000_000));
        assertEquals("Charge: 100% (10 / 10 Wh)",miningsim.app.InventoryPresentation.charge(36_000_000,36_000_000));
        assertEquals("Charge: 25% (2.5 / 10 Wh)",miningsim.app.InventoryPresentation.charge(9_000_000,36_000_000));
        assertEquals(0,new ItemStateBar(0,Long.MAX_VALUE).getValue());
        assertEquals(500,new ItemStateBar(Long.MAX_VALUE/2,Long.MAX_VALUE).getValue());
        assertEquals(1000,new ItemStateBar(Long.MAX_VALUE,Long.MAX_VALUE).getValue());
        SwingUtilities.invokeAndWait(()-> {
            var r=BuiltInItemCatalog.registry(); var d=r.require(new ItemId("miningsim:headlamp"));
            var item=new ItemInstance(r,1,d.id(),new ItemState(List.of(new ChargeState(18_000_000))));
            var inventory=new Inventory(InventoryCapacity.unlimitedCapacity(),r); inventory.addInstance(item);
            var before=inventory.snapshot(); var panel=new InventoryPanel(inventory.view(),()->{});
            button(panel,"#0 Headlamp").doClick();
            assertTrue(text(panel,"Charge: 50% (5 / 10 Wh)"));
            assertTrue(descendants(panel).stream().anyMatch(c->c instanceof ItemStateBar b && b.getValue()==500));
            assertEquals(before,inventory.snapshot());
        });
    }
    @Test void slotsUseCatalogIconsAndFallback() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var r=BuiltInItemCatalog.registry(); var inv=new Inventory(InventoryCapacity.unlimitedCapacity(),r); long id=1;
            for(var d:r.definitions().values()) {
                if(d.storagePolicy()==StoragePolicy.STACKABLE) inv.addStack(d,3);
                else inv.addInstance(new ItemInstance(r,id++,d.id(),d.initialState()));
            }
            var panel=new InventoryPanel(inv.view(),()->{});
            var icons=new java.util.HashSet<Integer>();
            for(var slot:inv.view().slots()) {
                var name=slot.stack()!=null?slot.stack().definition().displayName():slot.instance().definition().displayName();
                var b=descendants(panel).stream().filter(c->c instanceof JButton x && x.getText().contains(name)).map(JButton.class::cast).findFirst().orElseThrow();
                assertInstanceOf(ItemIcon.class,b.getIcon()); assertEquals(36,b.getIcon().getIconWidth());
                assertEquals(slot.stack()!=null?slot.stack().itemId():slot.instance().itemId(),((ItemIcon)b.getIcon()).itemId());
                assertTrue(b.getToolTipText().startsWith("#"+slot.index()));
                var image=new java.awt.image.BufferedImage(40,40,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                var g=image.createGraphics(); b.getIcon().paintIcon(b,g,0,0); g.dispose();
                icons.add(java.util.Arrays.hashCode(image.getRGB(0,0,40,40,null,0,40)));
            }
            assertEquals(6,icons.size());
            var fallback=new ItemIcon(new ItemId("test:unknown"),40);
            var image=new java.awt.image.BufferedImage(40,40,java.awt.image.BufferedImage.TYPE_INT_ARGB); var g=image.createGraphics(); fallback.paintIcon(panel,g,0,0); g.dispose();
            assertFalse(icons.contains(java.util.Arrays.hashCode(image.getRGB(0,0,40,40,null,0,40))));
        });
    }
    private static void layoutTree(Container root) {
        root.doLayout();
        for(var child:root.getComponents()) if(child instanceof Container c) layoutTree(c);
    }
    private static void invalidateTree(Container root) {
        root.invalidate();
        for(var child:root.getComponents()) if(child instanceof Container c) invalidateTree(c);
    }
    @Test void playerCapacityUsesFullWidthWithoutUnnecessaryWrapping() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var inventory=new Inventory(miningsim.block.FixedBlockSession.PLAYER_CAPACITY,miningsim.item.BuiltInItemCatalog.registry());
            var panel=new InventoryPanel(inventory.view(),"Player Inventory",()->{});
            for(int width:new int[]{1000,760,480,360}) {
                panel.setSize(width,600);
                for(var listener:panel.getComponentListeners()) listener.componentResized(new java.awt.event.ComponentEvent(panel,java.awt.event.ComponentEvent.COMPONENT_RESIZED));
                layoutTree(panel); invalidateTree(panel); layoutTree(panel); invalidateTree(panel); layoutTree(panel);
                for(String name:new String[]{"Mass:","Volume:","Slots:"}) {
                    var value=descendants(panel).stream().filter(c->c instanceof JLabel l && l.getText().startsWith(name)).map(c->(JLabel)c).findFirst().orElseThrow();
                    int needed=value.getFontMetrics(value.getFont()).stringWidth(value.getText())+value.getIcon().getIconWidth()+4;
                    assertTrue(value.getWidth()>=needed,"unnecessary wrapping at "+width+": "+name+" width="+value.getWidth()+" needed="+needed);
                    assertTrue(value.getHeight()>=value.getPreferredSize().height,"clipped at "+width+": "+name);
                }
            }
        });
    }
    @Test void sevenMaterialsWrapWithoutHorizontalScrollingAtWideAndNarrowSizes() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var inventory=new Inventory(InventoryCapacity.unlimitedCapacity(),new ItemRegistry(List.of()));
            var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,100000),new OreComposition.Component(OreId.COPPER,50000),
                    new OreComposition.Component(OreId.SILVER,100),new OreComposition.Component(OreId.GOLD,10));
            for(var material:DumpPalette.MATERIALS) inventory.addBulk(material,material.isGrit()?ore:OreComposition.EMPTY,7);
            var panel=new InventoryPanel(inventory.view(),()->{});
            var scroll=descendants(panel).stream().filter(javax.swing.JScrollPane.class::isInstance).map(javax.swing.JScrollPane.class::cast).findFirst().orElseThrow();
            var cards=descendants(panel).stream().filter(c->c instanceof JButton b && b.getIcon() instanceof MaterialPalette.Swatch).map(c->(JButton)c).toList();
            assertEquals(7,cards.size());
            var longCard=cards.stream().filter(b->b.getText().contains("Au")).findFirst().orElseThrow();
            longCard.setSize(230,500); int narrowHeight=longCard.getPreferredSize().height;
            longCard.setSize(900,500); assertTrue(narrowHeight>longCard.getPreferredSize().height);
            for(int width:new int[]{1000,480,360}) {
                panel.setSize(width,600);
                for(var listener:panel.getComponentListeners()) listener.componentResized(new java.awt.event.ComponentEvent(panel,java.awt.event.ComponentEvent.COMPONENT_RESIZED));
                layoutTree(panel);
                var viewport=scroll.getViewport();
                for(var listener:viewport.getComponentListeners()) listener.componentResized(new java.awt.event.ComponentEvent(viewport,java.awt.event.ComponentEvent.COMPONENT_RESIZED));
                layoutTree(panel); invalidateTree(panel); layoutTree(panel); invalidateTree(panel); layoutTree(panel);
                assertTrue(viewport.getView().getWidth()<=viewport.getWidth(),"content overflows at "+width);
                assertFalse(scroll.getHorizontalScrollBar().isVisible(),"horizontal scrollbar at "+width);
                for(var card:cards) {
                    assertTrue(card.getX()>=0 && card.getX()+card.getWidth()<=card.getParent().getWidth(),"card clipped at "+width);
                    assertTrue(card.getHeight()>=card.getPreferredSize().height,"card text clipped at "+width);
                }
                var grid=descendants(panel).stream().filter(c->"inventory.slots".equals(c.getName())).findFirst().orElseThrow();
                assertTrue(grid.getX()>=0 && grid.getX()+grid.getWidth()<=grid.getParent().getWidth(),"slots clipped at "+width);
                longCard.doClick();
                layoutTree(panel); invalidateTree(panel); layoutTree(panel); invalidateTree(panel); layoutTree(panel);
                var oreDetails=descendants(panel).stream().filter(c->c instanceof JLabel l && l.getText().contains("theoretical"))
                        .map(c->(JLabel)c).toList();
                assertEquals(4,oreDetails.size());
                for(var detail:oreDetails) assertTrue(detail.getHeight()>=detail.getPreferredSize().height,"details clipped at "+width);
                assertFalse(SwingUtilities.isDescendingFrom(descendants(panel).stream().filter(c->c instanceof JLabel l && l.getText().startsWith("Mass:")).findFirst().orElseThrow(),viewport));
                assertTrue(text(panel,"Volume:")); assertTrue(text(panel,"Slots:"));
                for(String name:new String[]{"Mass:","Volume:","Slots:"}) {
                    var value=descendants(panel).stream().filter(c->c instanceof JLabel l && l.getText().startsWith(name)).map(c->(JLabel)c).findFirst().orElseThrow();
                    assertTrue(value.getWidth()>0 && value.getHeight()>=value.getPreferredSize().height,"capacity clipped at "+width+": "+name);
                    assertTrue(value.getX()>=0 && value.getX()+value.getWidth()<=value.getParent().getWidth());
                }
                assertNotNull(button(panel,"X"));
            }
        });
    }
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
            assertTrue(text(panel,"Quantity: 3"));
            assertFalse(button(panel,"Next").isEnabled());
            var combo=descendants(panel).stream().filter(javax.swing.JComboBox.class::isInstance).map(javax.swing.JComboBox.class::cast).findFirst().orElseThrow();
            button(panel,"Previous").doClick(); combo.setSelectedIndex(1);
            assertTrue(text(panel,"Quantity: 3")); assertFalse(button(panel,"Next").isEnabled());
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
