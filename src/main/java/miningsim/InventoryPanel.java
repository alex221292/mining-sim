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
import java.util.ArrayList;
import java.util.List;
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

/** Swing presentation of a single owner-thread inventory view; equipment actions are delegated. */
final class InventoryPanel extends JPanel {
    private static final Color BG = new Color(19, 27, 30), FG = new Color(225, 232, 230),
            GREEN = new Color(112, 220, 159), CELL = new Color(35, 44, 49);
    private final JPanel contents = new ViewColumn(), details = column();
    private final JPanel body = new JPanel(new GridBagLayout()) {
        @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
    };
    private final JPanel itemSection = column(), materialSection = column();
    private boolean wide = true;
    private final Inventory.View view;
    private final JPanel slotGrid = new JPanel(new GridLayout(0, 6, 4, 4));
    private long slotPage;
    private final JLabel pageLabel = label("");
    private final JLabel navigationError = label(" ");
    private final JButton previous = button("Previous"), next = button("Next");
    private JButton selected;
    private Object selectedKey;
    private final JPanel capacity;
    private long activeToolId;
    private java.util.function.BiPredicate<Long, Boolean> equipmentAction;
    private java.util.function.Predicate<miningsim.world.Material> dumpAction;

    InventoryPanel(Inventory.View view, Runnable close) {
        this(view, "Inventory", close);
    }
    InventoryPanel(Inventory.View view, String titleText, Runnable close) {
        super(new BorderLayout(8, 8));
        this.view = view;
        capacity=capacities();
        setBackground(BG);
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(GREEN), BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        var header = new JPanel(new BorderLayout()); header.setBackground(BG); header.setAlignmentX(LEFT_ALIGNMENT);
        var title = label(titleText); title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD, 22f));
        title.setIcon(new ToolIcon(ToolIcon.Shape.BACKPACK,28));
        var x = button("X"); x.addActionListener(e -> close.run());
        header.add(title, BorderLayout.CENTER); header.add(x, BorderLayout.EAST);
        var top=column(); top.add(header); top.add(capacity); add(top, BorderLayout.NORTH);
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
            var b = materialButton(line.toString()); b.setIcon(new MaterialPalette.Swatch(stack.material()));
            b.setHorizontalAlignment(javax.swing.SwingConstants.LEFT); b.setAlignmentX(LEFT_ALIGNMENT);
            b.addActionListener(e -> { select(b,stack.material()); showDetails(InventoryPresentation.bulkDetails(stack),new MaterialPalette.Swatch(stack.material()));
                if (dumpAction != null && stack.count() > 0) {
                    var action=button("Dump"); action.addActionListener(event -> dumpAction.test(stack.material())); details.add(action); details.revalidate(); details.repaint();
                }
            }); materialSection.add(b);
        }
        materialSection.add(sectionTitle("Details"));
        materialSection.add(details);
        showDetails(java.util.List.of("Select an item or material."));
        body.setName("inventory.body"); slotGrid.setName("inventory.slots");
        body.setBackground(BG); contents.add(body); arrange(true);
        var scroll = new JScrollPane(contents); scroll.setBorder(null); scroll.getViewport().setBackground(BG);
        scroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                int width=scroll.getViewport().getWidth(); arrange(width >= 820); resizeSlots(width >= 820 ? (width-40)/2 : width-40);
            }
        });
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                var grid=(GridLayout)capacity.getLayout(); int cols=getWidth()>=650?3:1;
                if(grid.getColumns()!=cols) { grid.setColumns(cols); capacity.revalidate(); }
            }
        });
        add(scroll, BorderLayout.CENTER);
        setPreferredSize(new Dimension(760, 600));
    }

    InventoryPanel(Inventory.View view, String titleText, Runnable close, long activeToolId,
            java.util.function.BiPredicate<Long, Boolean> equipmentAction) {
        this(view, titleText, close);
        this.activeToolId = activeToolId;
        this.equipmentAction = equipmentAction;
        renderSlots();
    }

    void dumpAction(java.util.function.Predicate<miningsim.world.Material> action) { dumpAction=action; }

    private void arrange(boolean twoColumns) {
        if(body.getComponentCount()>0 && wide==twoColumns) return;
        wide=twoColumns; body.removeAll();
        var c=new GridBagConstraints(); c.anchor=GridBagConstraints.NORTHWEST; c.fill=GridBagConstraints.HORIZONTAL;
        c.weightx=1; c.insets=new Insets(4,4,4,4); c.gridx=0; c.gridy=0;
        body.add(itemSection,c); c.gridx=twoColumns?1:0; c.gridy=twoColumns?0:1;
        body.add(materialSection,c); body.revalidate(); body.repaint();
    }

    private JPanel capacities() {
        var result = new JPanel(new GridLayout(0,3,12,0)) {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
        }; result.setBackground(BG); result.setAlignmentX(LEFT_ALIGNMENT); var c = view.capacity(); var u = view.usage();
        var mass=column(); var volume=column(); var slots=column(); result.add(mass); result.add(volume); result.add(slots);
        budget(mass, "Mass", PhysicalFormat.mass(u.totalMassMg()), c.unlimited() ? "Unlimited" : PhysicalFormat.mass(c.massMg()), u.totalMassMg(), c.massMg(), c.unlimited());
        budget(volume, "Volume", PhysicalFormat.volume(u.totalVolumeMm3()), c.unlimited() ? "Unlimited" : PhysicalFormat.volume(c.volumeMm3()), u.totalVolumeMm3(), c.volumeMm3(), c.unlimited());
        budget(slots, "Slots", Integer.toString(u.occupiedSlots()), c.unlimited() ? "Unlimited" : Integer.toString(c.itemSlots()), u.occupiedSlots(), c.itemSlots(), c.unlimited());
        return result;
    }

    private static void budget(JPanel panel, String name, String used, String max, long n, long limit, boolean unlimited) {
        var heading=wrappingLabel(name + ": " + used + " / " + max);
        heading.setIcon(new ToolIcon(switch(name) { case "Mass" -> ToolIcon.Shape.MASS; case "Volume" -> ToolIcon.Shape.VOLUME; default -> ToolIcon.Shape.SLOTS; },20));
        panel.add(heading);
        if (!unlimited) {
            var bar = new javax.swing.JProgressBar(0, 1000);
            bar.setValue(limit == 0 ? 0 : (int)Math.min(1000, 1000.0 * n / limit));
            bar.setForeground(GREEN); bar.setBackground(CELL); bar.setBorderPainted(false);
            bar.setAlignmentX(LEFT_ALIGNMENT); bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 8)); panel.add(bar);
        }
    }

    private JPanel slots() {
        var result = column(); slotGrid.setBackground(BG);
        var navigation = new JPanel(new FlowLayout(FlowLayout.LEFT,4,3)); navigation.setBackground(BG);
        var jump = new JPanel(new FlowLayout(FlowLayout.LEFT,4,3)); jump.setBackground(BG);
        var occupiedRow = new JPanel(new FlowLayout(FlowLayout.LEFT,4,3)); occupiedRow.setBackground(BG);
        var index = new javax.swing.JTextField(10); var go = button("Go to slot");
        index.setBackground(CELL); index.setForeground(FG); index.setCaretColor(FG);
        index.setSelectionColor(new Color(46,110,75)); index.setSelectedTextColor(Color.WHITE);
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
        occupied.setPreferredSize(new Dimension(200,occupied.getPreferredSize().height));
        occupied.addActionListener(e -> { int choice=occupied.getSelectedIndex(); if(choice>0) {
            goToSlot(view.slots().get(choice-1).index()); occupied.setSelectedIndex(0);
        } });
        previous.addActionListener(e -> { if (slotPage > 0) { slotPage--; renderSlots(); scrollToGridStart(); } });
        next.addActionListener(e -> { if ((slotPage + 1) * 60 < slotCount()) { slotPage++; renderSlots(); scrollToGridStart(); } });
        Runnable jumpToIndex=() -> {
            try {
                long n=Long.parseLong(index.getText().trim());
                if(n<0 || n>=slotCount()) throw new NumberFormatException();
                goToSlot((int)n);
            } catch(NumberFormatException ex) { navigationError.setText("Enter a valid slot index."); }
        };
        go.addActionListener(e -> jumpToIndex.run()); index.addActionListener(e -> jumpToIndex.run());
        navigation.add(previous); navigation.add(next); jump.add(index); jump.add(go); occupiedRow.add(occupied);
        navigationError.setForeground(new Color(255,155,140));
        result.add(navigation); result.add(pageLabel); result.add(jump); result.add(navigationError); result.add(occupiedRow); result.add(slotGrid); renderSlots(); return result;
    }

    private void goToSlot(int index) {
        navigationError.setText(" "); slotPage=(long)index/60; renderSlots();
        int position=(int)(index-slotPage*60);
        var target=(JButton)slotGrid.getComponent(position); target.doClick(0);
        scrollTo(target);
    }
    private void scrollToGridStart() {
        if(slotGrid.getComponentCount()>0) scrollTo((JButton)slotGrid.getComponent(0));
    }
    private void scrollTo(JButton target) {
        javax.swing.SwingUtilities.invokeLater(() -> {
            if(target.getParent()!=slotGrid) return;
            var scroll=(JScrollPane)javax.swing.SwingUtilities.getAncestorOfClass(JScrollPane.class,target);
            if(scroll!=null) scroll.validate();
            slotGrid.doLayout(); target.scrollRectToVisible(new java.awt.Rectangle(0,0,target.getWidth(),target.getHeight()));
        });
    }

    private long slotCount() {
        if (!view.capacity().unlimited()) return view.capacity().itemSlots();
        long highest = view.slots().isEmpty() ? -1 : view.slots().getLast().index();
        return Math.max(12, Math.min((long)Integer.MAX_VALUE + 1, highest + 13));
    }

    private void renderSlots() {
        slotGrid.removeAll(); if(selectedKey instanceof Integer) selected=null;
        var byIndex = new HashMap<Integer, Inventory.Slot>();
        for (var slot : view.slots()) byIndex.put(slot.index(), slot);
        long start = slotPage * 60, end = Math.min(slotCount(), start + 60);
        long pages=Math.max(1,(slotCount()+59)/60);
        pageLabel.setText("Page " + (slotPage+1) + " / " + pages + (end==start ? " · No slots" : " · Slots " + start + "–" + (end-1)));
        previous.setEnabled(slotPage>0); next.setEnabled(slotPage+1<pages);
        for (long i = start; i < end; i++) {
            var slot = byIndex.get((int)i); var text = slot == null ? "#" + i + " Empty" : "#" + i + " " + (slot.stack() != null
                    ? slot.stack().definition().displayName() + " × " + slot.stack().quantity() : slot.instance().definition().displayName());
            var b=slotButton(text, i, slot, slot != null && slot.instance() != null && slot.instance().instanceId() == activeToolId);
            if(slot!=null) b.setIcon(new ItemIcon(slot.stack()!=null ? slot.stack().itemId() : slot.instance().itemId(),36));
            if(Integer.valueOf((int)i).equals(selectedKey)) { selected=b; style(b,true); }
            int slotIndex=(int)i;
            b.addActionListener(e -> { select(b,slotIndex);
                if(slot == null) showDetails(java.util.List.of("Empty slot #"+slotIndex));
                else showItemDetails(slot); });
            slotGrid.add(b);
        }
        resizeSlots(slotGrid.getWidth()>0 ? slotGrid.getWidth() : 452);
        slotGrid.revalidate(); slotGrid.repaint();
    }

    private void resizeSlots(int width) {
        int cols=Math.max(1,Math.min(6,(width+4)/76));
        ((GridLayout)slotGrid.getLayout()).setColumns(cols);
        int rows=(slotGrid.getComponentCount()+cols-1)/cols;
        var size=new Dimension(cols*72+(cols-1)*4,rows==0?0:rows*72+(rows-1)*4);
        slotGrid.setPreferredSize(size); slotGrid.setMaximumSize(size); slotGrid.setAlignmentX(LEFT_ALIGNMENT);
        slotGrid.revalidate();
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
    private void showItemDetails(Inventory.Slot slot) {
        var id=slot.stack()!=null ? slot.stack().itemId() : slot.instance().itemId();
        showDetails(InventoryPresentation.itemDetails(slot),new ItemIcon(id,40));
        if(slot.instance()!=null) {
            var item=slot.instance();
            item.state().get(miningsim.item.DurabilityState.class).ifPresent(v -> details.add(new ItemStateBar(v.remaining(),item.definition().maxDurability().orElseThrow())));
            item.state().get(miningsim.item.ChargeState.class).ifPresent(v -> details.add(new ItemStateBar(v.millijoules(),item.definition().maxChargeMillijoules().orElseThrow())));
            if(equipmentAction != null && item.definition().category() == miningsim.item.ItemCategory.TOOL) {
                boolean equipped=item.instanceId()==activeToolId;
                if(equipped) details.add(label("Equipped"));
                var action=button(equipped ? "Unequip" : "Equip");
                action.addActionListener(e -> {
                    if(equipmentAction.test(item.instanceId(), !equipped)) {
                        activeToolId=equipped ? 0 : item.instanceId();
                        renderSlots(); showItemDetails(slot);
                    }
                });
                details.add(action);
            }
            details.revalidate(); details.repaint();
        }
    }
    private void showDetails(java.util.List<String> lines,javax.swing.Icon icon) {
        details.removeAll(); boolean first=true;
        for (var line : lines) { var entry=wrappingLabel(line); if(first && icon!=null) entry.setIcon(icon); details.add(entry); first=false; }
        details.revalidate(); details.repaint();
    }
    private static JPanel column() {
        var panel = new JPanel() {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
        };
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS)); panel.setBackground(BG); panel.setAlignmentX(LEFT_ALIGNMENT); return panel;
    }
    private static JLabel label(String text) { var label = new JLabel(text); label.setForeground(FG); return label; }
    private static List<String> wrap(String text,java.awt.FontMetrics metrics,int width) {
        var lines=new ArrayList<String>();
        String rest=text;
        while(!rest.isEmpty()) {
            int end=0,space=-1;
            while(end<rest.length() && metrics.stringWidth(rest.substring(0,end+1))<=width) {
                if(Character.isWhitespace(rest.charAt(end))) space=end;
                end++;
            }
            if(end==0) end=1;
            if(end<rest.length() && space>0) end=space;
            lines.add(rest.substring(0,end)); rest=rest.substring(end).stripLeading();
        }
        if(lines.isEmpty()) lines.add("");
        return lines;
    }
    private static void reflowOnResize(javax.swing.JComponent component) {
        component.addComponentListener(new java.awt.event.ComponentAdapter() {
            int previous=-1;
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                if(previous!=component.getWidth()) { previous=component.getWidth(); component.revalidate(); }
            }
        });
    }
    private static JLabel wrappingLabel(String text) {
        var label=new JLabel(text) {
            @Override public Dimension getMinimumSize() { return new Dimension(1,getPreferredSize().height); }
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
            @Override public Dimension getPreferredSize() {
                int w=getWidth()>0?getWidth():300, icon=getIcon()==null?0:getIcon().getIconWidth()+4;
                var fm=getFontMetrics(getFont()); return new Dimension(250,Math.max(getIcon()==null?0:getIcon().getIconHeight(),wrap(getText(),fm,Math.max(1,w-icon)).size()*fm.getHeight()));
            }
            @Override protected void paintComponent(java.awt.Graphics g) {
                g.setColor(getForeground()); int x=0;
                if(getIcon()!=null) { getIcon().paintIcon(this,g,0,0); x=getIcon().getIconWidth()+4; }
                var fm=g.getFontMetrics(); int y=fm.getAscent();
                for(var line:wrap(getText(),fm,Math.max(1,getWidth()-x))) { g.drawString(line,x,y); y+=fm.getHeight(); }
            }
        };
        label.setForeground(FG); label.setAlignmentX(LEFT_ALIGNMENT); reflowOnResize(label); return label;
    }
    private static JButton materialButton(String text) {
        var b=new JButton(text) {
            @Override public Dimension getMinimumSize() { return new Dimension(80,getPreferredSize().height); }
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
            @Override public Dimension getPreferredSize() {
                int w=getWidth()>0?getWidth():300, icon=getIcon()==null?0:getIcon().getIconWidth()+6;
                var fm=getFontMetrics(getFont()); int height=wrap(getText(),fm,Math.max(1,w-icon-14)).size()*fm.getHeight();
                return new Dimension(250,Math.max(25,height)+14);
            }
            @Override protected void paintComponent(java.awt.Graphics g) {
                g.setColor(getBackground()); g.fillRect(0,0,getWidth(),getHeight());
                int x=7; if(getIcon()!=null) { getIcon().paintIcon(this,g,x,7); x+=getIcon().getIconWidth()+6; }
                g.setColor(getForeground()); var fm=g.getFontMetrics(); int y=7+fm.getAscent();
                for(var line:wrap(getText(),fm,Math.max(1,getWidth()-x-7))) { g.drawString(line,x,y); y+=fm.getHeight(); }
            }
        };
        b.setContentAreaFilled(false); b.setForeground(FG); b.setFocusPainted(false); style(b,false); reflowOnResize(b); return b;
    }
    private static final class ViewColumn extends JPanel implements javax.swing.Scrollable {
        ViewColumn() { setLayout(new BoxLayout(this,BoxLayout.Y_AXIS)); setBackground(BG); setAlignmentX(LEFT_ALIGNMENT); }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(java.awt.Rectangle r,int orientation,int direction) { return 24; }
        @Override public int getScrollableBlockIncrement(java.awt.Rectangle r,int orientation,int direction) { return Math.max(24,r.height-24); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }
    private static JLabel sectionTitle(String text) { var title=label(text); title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD,16f)); title.setBorder(BorderFactory.createEmptyBorder(8,0,6,0)); return title; }
    private static JButton slotButton(String text,long index,Inventory.Slot slot,boolean equipped) {
        var button=new JButton(text) {
            @Override protected void paintComponent(java.awt.Graphics graphics) {
                graphics.setColor(getBackground()); graphics.fillRect(0,0,getWidth(),getHeight());
                graphics.setColor(FG); drawNumber(graphics,"#"+index,false,14);
                if(equipped) { graphics.setColor(GREEN); drawNumber(graphics,"E",true,14); graphics.setColor(FG); }
                if(slot!=null) {
                    if(getIcon()!=null) getIcon().paintIcon(this,graphics,(getWidth()-getIcon().getIconWidth())/2,16);
                    if(slot.stack()!=null && slot.stack().quantity()>1) {
                        String count="×"+slot.stack().quantity();
                        drawNumber(graphics,count,true,getHeight()-5);
                    }
                }
            }
            private void drawNumber(java.awt.Graphics graphics,String value,boolean right,int y) {
                var g=graphics.create();
                float size=g.getFont().getSize2D();
                while(size>6 && g.getFontMetrics().stringWidth(value)>getWidth()-8) {
                    size-=0.5f; g.setFont(g.getFont().deriveFont(size));
                }
                int x=right ? Math.max(4,getWidth()-4-g.getFontMetrics().stringWidth(value)) : 4;
                g.drawString(value,x,y); g.dispose();
            }
        };
        button.setPreferredSize(new Dimension(72,72)); button.setMinimumSize(new Dimension(72,72)); button.setMaximumSize(new Dimension(72,72));
        button.setToolTipText(text); button.getAccessibleContext().setAccessibleName(text); button.setForeground(FG); button.setContentAreaFilled(false); style(button,false); return button;
    }
    private static JButton button(String text) {
        var button = new JButton(text) {
            @Override protected void paintComponent(java.awt.Graphics graphics) {
                graphics.setColor(isEnabled()?getBackground():new Color(27,32,35)); graphics.fillRect(0,0,getWidth(),getHeight()); super.paintComponent(graphics);
            }
        };
        button.setContentAreaFilled(false); button.setForeground(FG); style(button,false);
        button.setFocusPainted(false);
        return button;
    }
}
