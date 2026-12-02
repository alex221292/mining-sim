package miningsim;

import java.awt.Color;
import java.awt.FlowLayout;
import java.util.EnumMap;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import miningsim.app.CollectionHud;
import miningsim.app.PhysicalFormat;
import miningsim.block.CollectedMaterialStore;
import miningsim.resource.OreId;
import miningsim.world.Material;

/** Sandbox view of aggregate storage; no fraction data is read here. */
final class DumpPalette extends JPanel {
    static final Material[] MATERIALS = { Material.SAND, Material.SOIL, Material.GRAVEL, Material.STONE_GRIT,
            Material.GRANITE_GRIT, Material.LIMESTONE_GRIT, Material.MARBLE_GRIT };
    private final EnumMap<Material, JToggleButton> buttons = new EnumMap<>(Material.class);
    private final JLabel empty = new JLabel("No collected materials");
    private final JLabel total = new JLabel();
    DumpPalette(Consumer<Material> select, Runnable focus) {
        super(new FlowLayout(FlowLayout.LEFT, 5, 5)); setBackground(new Color(19,24,31));
        empty.setForeground(new Color(190,195,200)); add(empty);
        total.setForeground(new Color(220,226,232)); add(total);
        for (var material : MATERIALS) {
            var button = new JToggleButton() {
                @Override protected void paintComponent(java.awt.Graphics graphics) {
                    graphics.setColor(getBackground()); graphics.fillRect(0,0,getWidth(),getHeight());
                    super.paintComponent(graphics);
                }
            }; button.setIcon(new MaterialPalette.Swatch(material));
            button.setFocusable(false); button.setForeground(new Color(220,226,232));
            button.setContentAreaFilled(false);
            button.addActionListener(e -> { select.accept(material); focus.run(); });
            buttons.put(material,button); add(button);
        }
    }
    void showState(CollectedMaterialStore.Summary summary, Material selected) {
        empty.setVisible(summary.count()==0);
        total.setVisible(summary.count()!=0);
        total.setText("Collected materials: " + PhysicalFormat.massOrOverflow(summary::massMg) + " · "
                + PhysicalFormat.volumeOrOverflow(summary::volumeMm3));
        for (var material : MATERIALS) {
            var stack = summary.stacks().stream().filter(s -> s.material()==material).findFirst().orElse(null);
            long count = stack == null ? 0 : stack.count();
            var ores = new StringBuilder();
            if (stack != null) for (var ore : OreId.values()) if (stack.averagePpm(ore)>0) {
                if (!ores.isEmpty()) ores.append(", ");
                ores.append(CollectionHud.concentration(ore,stack.averagePpm(ore)));
            }
            if (ores.isEmpty()) ores.append("No ore");
            var button = buttons.get(material); boolean active = material == selected;
            String physical = stack == null ? "" : PhysicalFormat.massOrOverflow(stack::massMg) + " · " + PhysicalFormat.volumeOrOverflow(stack::volumeMm3);
            String text = "<html>"+CollectionHud.materialName(material)+"<br>"+physical+"<br>"+ores+"</html>";
            if (!text.equals(button.getText())) button.setText(text);
            button.setVisible(count>0); button.setEnabled(count>0); button.setSelected(active);
            button.setBackground(active?new Color(46,83,67):new Color(34,41,50));
            button.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(active?new Color(112,220,159):new Color(65,74,85)),BorderFactory.createEmptyBorder(5,6,5,6)));
        }
    }
    JToggleButton button(Material material) { return buttons.get(material); }
}
