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
