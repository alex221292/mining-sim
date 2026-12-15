package miningsim;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.Comparator;
import java.util.function.BiFunction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import miningsim.app.PhysicalFormat;
import miningsim.app.InventoryPresentation;
import miningsim.block.Inventory;
import miningsim.block.ItemSpawn;
import miningsim.item.ItemDefinition;
import miningsim.item.ItemId;
import miningsim.item.ItemRegistry;

/** Sandbox catalog presentation; mutations are delegated to the owner. */
final class ItemCatalogPanel extends JPanel {
    private static final Color BG = new Color(19, 27, 30), FG = new Color(225, 232, 230), CELL = new Color(35, 44, 49), GREEN = new Color(112, 220, 159);
    private final JLabel mass = label(""), volume = label(""), slots = label(""), details = label("Select an item."), result = label(" ");
    private final JTextField quantity = new JTextField("1", 6);
    private final JButton add = new JButton("Add to inventory");
    private ItemDefinition selected;
    private JButton selectedButton;

    ItemCatalogPanel(ItemRegistry registry, Inventory.View view, Runnable close,
            BiFunction<ItemId, Integer, ItemSpawn.Result> spawn, java.util.function.Supplier<Inventory.View> refresh) {
        this(registry, view, close, false, (player,id,n) -> spawn.apply(id,n), player -> refresh.get());
    }
    @FunctionalInterface interface TargetSpawn { ItemSpawn.Result apply(boolean player, ItemId id, int quantity); }
    ItemCatalogPanel(ItemRegistry registry, Inventory.View view, Runnable close, boolean playerAvailable,
            TargetSpawn spawn, java.util.function.Function<Boolean,Inventory.View> refresh) {
        super(new BorderLayout(8, 8)); setBackground(BG);
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(GREEN), BorderFactory.createEmptyBorder(10,10,10,10)));
        var header = new JPanel(new BorderLayout()); header.setBackground(BG);
        var title = label("Item Catalog — Sandbox only"); title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD, 21f));
        var target = new javax.swing.JComboBox<String>(); target.addItem("Sandbox"); if(playerAvailable) target.addItem("Player");
        target.setName("catalog.target"); target.setBackground(CELL); target.setForeground(FG);
        var controls = new JPanel(); controls.setBackground(BG); controls.add(label("Target:")); controls.add(target);
        var x = new JButton("X"); x.addActionListener(e -> close.run()); controls.add(x); header.add(title, BorderLayout.CENTER); header.add(controls, BorderLayout.EAST);
        target.addActionListener(e -> { var current=refresh.apply(target.getSelectedIndex()==1); if(current!=null) updateCapacity(current); result.setText(" "); });
        var top = column(); top.add(header);
        var capacity = new JPanel(new GridLayout(0,3,8,2)); capacity.setBackground(BG);
        capacity.add(mass); capacity.add(volume); capacity.add(slots); top.add(capacity);
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                ((GridLayout)capacity.getLayout()).setColumns(getWidth()<650 ? 1 : 3); capacity.revalidate();
            }
        });
        add(top, BorderLayout.NORTH); updateCapacity(view);
        var list = column();
        var info = column(); var states=new JPanel() {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE,getPreferredSize().height); }
        };
        states.setLayout(new BoxLayout(states,BoxLayout.Y_AXIS)); states.setBackground(BG); states.setAlignmentX(LEFT_ALIGNMENT);
        info.add(details); info.add(states); info.add(label("Quantity:"));
        quantity.setBackground(CELL); quantity.setForeground(FG); quantity.setCaretColor(FG);
        quantity.setSelectionColor(new Color(46,110,75)); quantity.setSelectedTextColor(Color.WHITE);
        int fieldHeight=Math.max(30,quantity.getPreferredSize().height);
        quantity.setPreferredSize(new Dimension(120,fieldHeight)); quantity.setMaximumSize(new Dimension(180,fieldHeight));
        quantity.setAlignmentX(LEFT_ALIGNMENT); info.add(quantity); info.add(add); info.add(result);
        info.add(javax.swing.Box.createVerticalGlue());
        registry.definitions().values().stream().sorted(Comparator.comparing(ItemDefinition::displayName)).forEach(d -> {
            var button = new JButton("<html><b>" + d.displayName() + "</b><br>" + InventoryPresentation.category(d.category()) + " · " + PhysicalFormat.mass(d.baseMassMilligrams()) + " · " + PhysicalFormat.volume(d.volumeMm3()) + "</html>");
            button.setHorizontalAlignment(JButton.LEFT); button.setForeground(FG); button.setBackground(CELL); button.setOpaque(true);
            button.setIcon(new ItemIcon(d.id(), 40));
            button.addActionListener(e -> {
                if (selectedButton != null) selectedButton.setBackground(CELL);
                selected = d; selectedButton = button; button.setBackground(new Color(46,83,67));
                details.setIcon(new ItemIcon(d.id(),40));
                details.setText("<html><b>" + d.displayName() + "</b><br>" + InventoryPresentation.category(d.category()) + "<br>Mass: " + PhysicalFormat.mass(d.baseMassMilligrams()) + "<br>Volume: " + PhysicalFormat.volume(d.volumeMm3()) + "<br>" + d.storagePolicy() + " · Max stack: " + d.maxStackSize() + "</html>");
                states.removeAll();
                d.maxDurability().ifPresent(v -> { states.add(label("Durability: " + v + " / " + v)); states.add(new ItemStateBar(v,v)); });
                d.maxChargeMillijoules().ifPresent(v -> { states.add(label(InventoryPresentation.charge(v,v))); states.add(new ItemStateBar(v,v)); });
                states.revalidate(); states.repaint();
                validateInput();
            });
            list.add(button);
        });
        var body = new JPanel(new GridLayout(1,2,8,8)); body.setBackground(BG); body.add(list); body.add(info);
        var scroll = new JScrollPane(body); scroll.getViewport().setBackground(BG); add(scroll, BorderLayout.CENTER);
        quantity.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { validateInput(); }
            public void removeUpdate(DocumentEvent e) { validateInput(); }
            public void changedUpdate(DocumentEvent e) { validateInput(); }
        });
        add.addActionListener(e -> {
            int n = parsedQuantity(); if (selected == null || n == 0) return;
            boolean player=target.getSelectedIndex()==1;
            var r = spawn.apply(player, selected.id(), n); var current=refresh.apply(player); if(current!=null) updateCapacity(current);
            String why = switch(r.reason()) {
                case NO_SLOTS -> "no free slots";
                case NO_MASS -> "mass capacity reached";
                case NO_VOLUME -> "volume capacity reached";
                case OVERFLOW -> "inventory accounting limit reached";
                case ID_EXHAUSTED -> "item IDs exhausted";
                case STALE_TARGET -> "target is no longer available";
                default -> "invalid request";
            };
            result.setText(r.added() == r.requested() ? "Added " + r.added() + " " + selected.displayName() + "."
                    : r.added() == 0 ? "Cannot add item — " + why + "."
                    : "Added " + r.added() + " of " + r.requested() + " " + selected.displayName() + " — " + why + ".");
        });
        validateInput(); setPreferredSize(new Dimension(760,600));
    }
    private int parsedQuantity() {
        try { int n = Integer.parseInt(quantity.getText().trim()); return n > 0 && n <= ItemSpawn.MAX_QUANTITY ? n : 0; }
        catch (NumberFormatException ex) { return 0; }
    }
    private void validateInput() { add.setEnabled(selected != null && parsedQuantity() != 0); }
    private void updateCapacity(Inventory.View view) {
        var u=view.usage(); var c=view.capacity();
        mass.setText("Mass: " + PhysicalFormat.mass(u.totalMassMg()) + " / " + (c.unlimited()?"Unlimited":PhysicalFormat.mass(c.massMg())));
        volume.setText("Volume: " + PhysicalFormat.volume(u.totalVolumeMm3()) + " / " + (c.unlimited()?"Unlimited":PhysicalFormat.volume(c.volumeMm3())));
        slots.setText("Slots: " + u.occupiedSlots() + " / " + (c.unlimited()?"Unlimited":c.itemSlots()));
    }
    private static JLabel label(String text) { var l=new JLabel(text); l.setForeground(FG); return l; }
    private static JPanel column() { var p=new JPanel(); p.setBackground(BG); p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS)); return p; }
}
