package miningsim;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import javax.swing.JButton;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import miningsim.block.FixedBlockSession;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class ItemCatalogPanelTest {
    @Test void quantityRemainsCompactAndStateIsVisible() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var session=new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4);
            var panel=new ItemCatalogPanel(session.inventory().registry(),session.inventory().view(),()->{},session::spawnItem,()->session.inventory().view());
            var all=new ArrayList<Component>(); collect(panel,all);
            for(var d:session.inventory().registry().definitions().values()) {
                var card=all.stream().filter(c->c instanceof JButton b && b.getText().contains(d.displayName())).map(JButton.class::cast).findFirst().orElseThrow();
                assertInstanceOf(ItemIcon.class,card.getIcon()); assertEquals(d.id(),((ItemIcon)card.getIcon()).itemId());
            }
            var field=all.stream().filter(JTextField.class::isInstance).map(JTextField.class::cast).findFirst().orElseThrow();
            var add=all.stream().filter(c->c instanceof JButton b && b.getText().equals("Add to inventory")).map(JButton.class::cast).findFirst().orElseThrow();
            assertTrue(field.getMaximumSize().height>=28 && field.getMaximumSize().height<=32);
            var info=field.getParent();
            for(int height:new int[]{160,800}) {
                info.setSize(300,height); info.doLayout();
                assertEquals(field.getMaximumSize().height,field.getHeight());
                assertTrue(add.getY()>=field.getY()+field.getHeight());
            }
            for(int width:new int[]{1000,360}) {
                panel.setSize(width,800); layout(panel);
                assertTrue(field.getHeight()<=field.getMaximumSize().height);
                assertTrue(SwingUtilities.isDescendingFrom(add,panel));
            }
            var headlamp=all.stream().filter(c->c instanceof JButton b && b.getText().contains("Headlamp")).map(JButton.class::cast).findFirst().orElseThrow();
            headlamp.doClick(); all.clear(); collect(panel,all);
            assertTrue(all.stream().anyMatch(c->c instanceof javax.swing.JLabel l && l.getText().contains("Charge: 100% (10 / 10 Wh)")));
            assertTrue(all.stream().anyMatch(c->c instanceof ItemStateBar b && b.getValue()==1000));
        });
    }
    private static void layout(Container c) { c.doLayout(); for(var child:c.getComponents()) if(child instanceof Container x) layout(x); }
    @Test void selectionQuantityAndInsertion() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var session=new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4);
            var panel=new ItemCatalogPanel(session.inventory().registry(),session.inventory().view(),()->{},session::spawnItem,()->session.inventory().view());
            var components=new ArrayList<Component>(); collect(panel,components);
            var buttons=components.stream().filter(JButton.class::isInstance).map(JButton.class::cast).toList();
            var add=buttons.stream().filter(b->b.getText().equals("Add to inventory")).findFirst().orElseThrow();
            var field=components.stream().filter(JTextField.class::isInstance).map(JTextField.class::cast).findFirst().orElseThrow();
            assertFalse(add.isEnabled());
            var plate=buttons.stream().filter(b->b.getText().contains("Steel Plate")).findFirst().orElseThrow();
            var normal=plate.getBackground(); plate.doClick(); assertNotEquals(normal,plate.getBackground());
            assertTrue(add.isEnabled()); assertTrue(session.inventory().view().slots().isEmpty());
            field.setText("1001"); assertFalse(add.isEnabled()); field.setText("bad"); assertFalse(add.isEnabled());
            field.setText("25"); assertTrue(add.isEnabled()); add.doClick();
            assertEquals(2,session.inventory().view().slots().size()); assertEquals(0,session.cellularTicks());
        });
    }
    private static void collect(Container c, ArrayList<Component> result) {
        for(var child:c.getComponents()) { result.add(child); if(child instanceof Container nested) collect(nested,result); }
    }
}
