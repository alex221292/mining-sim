package miningsim;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.HashMap;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import miningsim.app.CollectionHud;
import miningsim.app.InventoryPresentation;
import miningsim.app.PhysicalFormat;
import miningsim.block.Inventory;
import miningsim.resource.OreId;

/** Read-only Swing presentation of a single owner-thread inventory view. */
final class InventoryPanel extends JPanel {
    private static final Color BG = new Color(19, 27, 30), FG = new Color(225, 232, 230),
            GREEN = new Color(112, 220, 159), CELL = new Color(35, 44, 49);
    private final JPanel contents = column(), details = column();
    private final Inventory.View view;
    private final JPanel slotGrid = new JPanel(new GridLayout(0, 6, 4, 4));
    private long slotPage;
    private final JLabel pageLabel = label("");
    private JButton selected;
    private Object selectedKey;

    InventoryPanel(Inventory.View view, Runnable close) {
        super(new BorderLayout(8, 8));
        this.view = view;
        setBackground(BG);
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(GREEN), BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        var header = new JPanel(new BorderLayout()); header.setBackground(BG);
        var title = label("Inventory"); title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD, 22f));
        title.setIcon(new ToolIcon(ToolIcon.Shape.BACKPACK,28));
        var x = button("X"); x.addActionListener(e -> close.run());
        header.add(title, BorderLayout.CENTER); header.add(x, BorderLayout.EAST); add(header, BorderLayout.NORTH);
        contents.add(capacities());
        contents.add(label("Items"));
        contents.add(slots());
        contents.add(label("Bulk materials"));
        if (view.bulk().stacks().isEmpty()) contents.add(label("No collected materials"));
        for (var stack : view.bulk().stacks()) {
            var line = new StringBuilder(CollectionHud.materialName(stack.material())).append(" · ").append(stack.count())
                    .append(" cells · ").append(PhysicalFormat.mass(stack.massMg())).append(" · ")
                    .append(PhysicalFormat.volume(stack.volumeMm3())).append(" · ");
            boolean any = false;
            for (var ore : OreId.values()) if (stack.averagePpm(ore) > 0) {
                if (any) line.append(", ");
                line.append(CollectionHud.concentration(ore, stack.averagePpm(ore))); any = true;
            }
            if (!any) line.append("No ore");
            var b = button(line.toString()); b.setIcon(new MaterialPalette.Swatch(stack.material()));
            b.addActionListener(e -> { select(b,stack.material()); showDetails(InventoryPresentation.bulkDetails(stack),new MaterialPalette.Swatch(stack.material())); }); contents.add(b);
        }
        contents.add(label("Details"));
        contents.add(details);
        showDetails(java.util.List.of("Select an item or material."));
        var scroll = new JScrollPane(contents); scroll.setBorder(null); scroll.getViewport().setBackground(BG);
        add(scroll, BorderLayout.CENTER);
        setPreferredSize(new Dimension(760, 600));
    }

    private JPanel capacities() {
        var result = column(); var c = view.capacity(); var u = view.usage();
        budget(result, "Mass", PhysicalFormat.mass(u.totalMassMg()), c.unlimited() ? "Unlimited" : PhysicalFormat.mass(c.massMg()), u.totalMassMg(), c.massMg(), c.unlimited());
        budget(result, "Volume", PhysicalFormat.volume(u.totalVolumeMm3()), c.unlimited() ? "Unlimited" : PhysicalFormat.volume(c.volumeMm3()), u.totalVolumeMm3(), c.volumeMm3(), c.unlimited());
        budget(result, "Slots", Integer.toString(u.occupiedSlots()), c.unlimited() ? "Unlimited" : Integer.toString(c.itemSlots()), u.occupiedSlots(), c.itemSlots(), c.unlimited());
        return result;
    }

    private static void budget(JPanel panel, String name, String used, String max, long n, long limit, boolean unlimited) {
        var heading=label(name + ": " + used + " / " + max);
        heading.setIcon(new ToolIcon(switch(name) { case "Mass" -> ToolIcon.Shape.MASS; case "Volume" -> ToolIcon.Shape.VOLUME; default -> ToolIcon.Shape.SLOTS; },20));
        panel.add(heading);
        if (!unlimited) {
            var bar = new javax.swing.JProgressBar(0, 1000);
            bar.setValue(limit == 0 ? 0 : (int)Math.min(1000, 1000.0 * n / limit));
            bar.setForeground(GREEN); bar.setBackground(CELL); bar.setBorderPainted(false);
            bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 8)); panel.add(bar);
        }
    }

    private JPanel slots() {
        var result = column(); slotGrid.setBackground(BG);
        var navigation = new JPanel(new FlowLayout(FlowLayout.LEFT)); navigation.setBackground(BG);
        var previous = button("Previous"); var next = button("Next");
        var index = new javax.swing.JTextField(10); var go = button("Go to slot");
        var occupied = new javax.swing.JComboBox<String>();
        occupied.setForeground(FG); occupied.setBackground(CELL);
        occupied.setRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list,Object value,int index,boolean selected,boolean focus) {
                var cell=super.getListCellRendererComponent(list,value,index,selected,focus);
                cell.setForeground(FG); cell.setBackground(selected ? new Color(46,83,67) : CELL); return cell;
            }
        });
        occupied.addItem("Occupied slots...");
        for(var slot:view.slots()) occupied.addItem("#"+slot.index()+"  "+(slot.stack()!=null?slot.stack().definition().displayName():slot.instance().definition().displayName()));
        occupied.addActionListener(e -> { int choice=occupied.getSelectedIndex(); if(choice>0) { slotPage=(long)view.slots().get(choice-1).index()/60; renderSlots(); } });
        previous.addActionListener(e -> { if (slotPage > 0) { slotPage--; renderSlots(); } });
        next.addActionListener(e -> { if ((slotPage + 1) * 60 < slotCount()) { slotPage++; renderSlots(); } });
        go.addActionListener(e -> { try { long n = Long.parseLong(index.getText()); if (n >= 0 && n < slotCount()) { slotPage = n / 60; renderSlots(); } } catch (NumberFormatException ignored) { } });
        navigation.add(previous); navigation.add(next); navigation.add(pageLabel); navigation.add(index); navigation.add(go); navigation.add(occupied);
        result.add(navigation); result.add(slotGrid); renderSlots(); return result;
    }

    private long slotCount() {
        if (!view.capacity().unlimited()) return view.capacity().itemSlots();
        long highest = view.slots().isEmpty() ? -1 : view.slots().getLast().index();
        return Math.max(12, Math.min((long)Integer.MAX_VALUE + 1, highest + 13));
    }

    private void renderSlots() {
        slotGrid.removeAll();
        var byIndex = new HashMap<Integer, Inventory.Slot>();
        for (var slot : view.slots()) byIndex.put(slot.index(), slot);
        long start = slotPage * 60, end = Math.min(slotCount(), start + 60);
        pageLabel.setText("Slots " + start + "–" + (end == start ? start : end - 1));
        for (long i = start; i < end; i++) {
            var slot = byIndex.get((int)i); var b = button(slot == null ? "#" + i + " Empty" : "#" + i + " " + (slot.stack() != null
                    ? slot.stack().definition().displayName() + " × " + slot.stack().quantity() : slot.instance().definition().displayName()));
            if(slot!=null) b.setIcon(new ToolIcon(ToolIcon.Shape.VOLUME,18));
            if(slot!=null && Integer.valueOf(slot.index()).equals(selectedKey)) { selected=b; style(b,true); }
            b.addActionListener(e -> { select(slot == null ? null : b,slot == null ? null : slot.index()); showDetails(slot == null ? java.util.List.of("Select an item or material.") : InventoryPresentation.itemDetails(slot)); });
            slotGrid.add(b);
        }
        slotGrid.revalidate(); slotGrid.repaint();
    }

    private void select(JButton button,Object key) {
        if(selected!=null) style(selected,false);
        selected=button; selectedKey=key; if(selected!=null) style(selected,true);
    }
    private static void style(JButton button, boolean selected) {
        button.setBackground(selected ? new Color(46,83,67) : CELL);
        button.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(selected ? GREEN : new Color(70,80,85)), BorderFactory.createEmptyBorder(6,6,6,6)));
    }

    private void showDetails(java.util.List<String> lines) {
        showDetails(lines,null);
    }
    private void showDetails(java.util.List<String> lines,javax.swing.Icon icon) {
        details.removeAll(); boolean first=true;
        for (var line : lines) { var entry=label(line); if(first && icon!=null) entry.setIcon(icon); details.add(entry); first=false; }
        details.revalidate(); details.repaint();
    }
    private static JPanel column() {
        var panel = new JPanel(); panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS)); panel.setBackground(BG); return panel;
    }
    private static JLabel label(String text) { var label = new JLabel(text); label.setForeground(FG); return label; }
    private static JButton button(String text) {
        var button = new JButton(text) {
            @Override protected void paintComponent(java.awt.Graphics graphics) {
                graphics.setColor(getBackground()); graphics.fillRect(0,0,getWidth(),getHeight()); super.paintComponent(graphics);
            }
        };
        button.setContentAreaFilled(false); button.setForeground(FG); style(button,false);
        button.setFocusPainted(false);
        return button;
    }
}
