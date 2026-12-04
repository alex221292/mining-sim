package miningsim;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.GridBagLayout;
import java.awt.GridBagConstraints;
import java.awt.Insets;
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
    private final JPanel body = new JPanel(new GridBagLayout()) {
        @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
    };
    private final JPanel itemSection = column(), materialSection = column();
    private boolean wide = true;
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
        itemSection.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(65,74,78)),BorderFactory.createEmptyBorder(6,8,8,8)));
        materialSection.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(65,74,78)),BorderFactory.createEmptyBorder(6,8,8,8)));
        itemSection.add(sectionTitle("Items"));
        itemSection.add(slots());
        materialSection.add(sectionTitle("Bulk materials"));
        if (view.bulk().stacks().isEmpty()) materialSection.add(label("No collected materials"));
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
            b.setHorizontalAlignment(javax.swing.SwingConstants.LEFT); b.setAlignmentX(LEFT_ALIGNMENT);
            b.setMaximumSize(new Dimension(Integer.MAX_VALUE,b.getPreferredSize().height));
            b.addActionListener(e -> { select(b,stack.material()); showDetails(InventoryPresentation.bulkDetails(stack),new MaterialPalette.Swatch(stack.material())); }); materialSection.add(b);
        }
        materialSection.add(sectionTitle("Details"));
        materialSection.add(details);
        showDetails(java.util.List.of("Select an item or material."));
        body.setName("inventory.body"); slotGrid.setName("inventory.slots");
        body.setBackground(BG); contents.add(body); arrange(true);
        var scroll = new JScrollPane(contents); scroll.setBorder(null); scroll.getViewport().setBackground(BG);
        scroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) { arrange(scroll.getViewport().getWidth() >= 820); }
        });
        add(scroll, BorderLayout.CENTER);
        setPreferredSize(new Dimension(760, 600));
    }

    private void arrange(boolean twoColumns) {
        if(body.getComponentCount()>0 && wide==twoColumns) return;
        wide=twoColumns; body.removeAll();
        var c=new GridBagConstraints(); c.anchor=GridBagConstraints.NORTHWEST; c.fill=GridBagConstraints.HORIZONTAL;
        c.weightx=1; c.insets=new Insets(4,4,4,4); c.gridx=0; c.gridy=0;
        body.add(itemSection,c); c.gridx=twoColumns?1:0; c.gridy=twoColumns?0:1;
        body.add(materialSection,c); body.revalidate(); body.repaint();
    }

    private JPanel capacities() {
        var result = new JPanel(new GridLayout(1,3,12,0)) {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
        }; result.setBackground(BG); result.setAlignmentX(LEFT_ALIGNMENT); var c = view.capacity(); var u = view.usage();
        var mass=column(); var volume=column(); var slots=column(); result.add(mass); result.add(volume); result.add(slots);
        budget(mass, "Mass", PhysicalFormat.mass(u.totalMassMg()), c.unlimited() ? "Unlimited" : PhysicalFormat.mass(c.massMg()), u.totalMassMg(), c.massMg(), c.unlimited());
        budget(volume, "Volume", PhysicalFormat.volume(u.totalVolumeMm3()), c.unlimited() ? "Unlimited" : PhysicalFormat.volume(c.volumeMm3()), u.totalVolumeMm3(), c.volumeMm3(), c.unlimited());
        budget(slots, "Slots", Integer.toString(u.occupiedSlots()), c.unlimited() ? "Unlimited" : Integer.toString(c.itemSlots()), u.occupiedSlots(), c.itemSlots(), c.unlimited());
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
        var navigation = new JPanel(new FlowLayout(FlowLayout.LEFT,4,3)); navigation.setBackground(BG);
        var jump = new JPanel(new FlowLayout(FlowLayout.LEFT,4,3)); jump.setBackground(BG);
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
        navigation.add(previous); navigation.add(next); navigation.add(pageLabel); jump.add(index); jump.add(go); jump.add(occupied);
        result.add(navigation); result.add(jump); result.add(slotGrid); renderSlots(); return result;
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
            var slot = byIndex.get((int)i); var text = slot == null ? "#" + i + " Empty" : "#" + i + " " + (slot.stack() != null
                    ? slot.stack().definition().displayName() + " × " + slot.stack().quantity() : slot.instance().definition().displayName());
            var b=slotButton(text, i, slot);
            if(slot!=null) b.setIcon(new ToolIcon(ToolIcon.Shape.VOLUME,18));
            if(slot!=null && Integer.valueOf(slot.index()).equals(selectedKey)) { selected=b; style(b,true); }
            b.addActionListener(e -> { select(slot == null ? null : b,slot == null ? null : slot.index()); showDetails(slot == null ? java.util.List.of("Select an item or material.") : InventoryPresentation.itemDetails(slot)); });
            slotGrid.add(b);
        }
        int rows=(int)((end-start+5)/6);
        var size=new Dimension(6*72+5*4,rows==0?0:rows*72+(rows-1)*4);
        slotGrid.setPreferredSize(size); slotGrid.setMaximumSize(size); slotGrid.setAlignmentX(LEFT_ALIGNMENT);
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
        var panel = new JPanel() {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
        };
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS)); panel.setBackground(BG); panel.setAlignmentX(LEFT_ALIGNMENT); return panel;
    }
    private static JLabel label(String text) { var label = new JLabel(text); label.setForeground(FG); return label; }
    private static JLabel sectionTitle(String text) { var title=label(text); title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD,16f)); title.setBorder(BorderFactory.createEmptyBorder(8,0,6,0)); return title; }
    private static JButton slotButton(String text,long index,Inventory.Slot slot) {
        var button=new JButton(text) {
            @Override protected void paintComponent(java.awt.Graphics graphics) {
                graphics.setColor(getBackground()); graphics.fillRect(0,0,getWidth(),getHeight());
                graphics.setColor(FG); drawNumber(graphics,"#"+index,4,14);
                if(slot!=null) {
                    new ToolIcon(ToolIcon.Shape.VOLUME,16).paintIcon(this,graphics,(getWidth()-16)/2,32);
                    if(slot.stack()!=null) drawNumber(graphics,"×"+slot.stack().quantity(),4,getHeight()-19);
                }
            }
            private void drawNumber(java.awt.Graphics graphics,String value,int x,int y) {
                int split=value.length();
                while(split>1 && graphics.getFontMetrics().stringWidth(value.substring(0,split))>getWidth()-8) split--;
                graphics.drawString(value.substring(0,split),x,y);
                if(split<value.length()) graphics.drawString(value.substring(split),x,y+graphics.getFontMetrics().getHeight());
            }
        };
        button.setPreferredSize(new Dimension(72,72)); button.setMinimumSize(new Dimension(72,72)); button.setMaximumSize(new Dimension(72,72));
        button.setToolTipText(text); button.getAccessibleContext().setAccessibleName(text); button.setForeground(FG); button.setContentAreaFilled(false); style(button,false); return button;
    }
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
