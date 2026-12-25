package miningsim;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.EnumMap;
import java.util.function.Consumer;
import javax.swing.ButtonGroup;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import miningsim.app.InteractionMode;

/** Swing presentation only; the sandbox owns the selected mode. */
final class ModeToolbar extends JPanel {
    private final EnumMap<InteractionMode, JToggleButton> buttons = new EnumMap<>(InteractionMode.class);
    private final JToggleButton dump;
    private JToggleButton inventory;
    private JToggleButton catalog;
    private JToggleButton spawnPlayer;
    private JButton removePlayer;
    private JButton gameMode;
    private JButton pause;
    private JButton activeItem;

    void addGameControls(Runnable toggleMode, Runnable togglePause) {
        gameMode=actionButton("SANDBOX", "SWITCH MODE");
        pause=actionButton("PAUSE", "P");
        pause.setToolTipText("P — Pause / Resume");
        gameMode.addActionListener(e -> toggleMode.run());
        pause.addActionListener(e -> togglePause.run());
        add(gameMode); add(pause);
    }
    void gameState(boolean playerMode, boolean canEnter, boolean paused) {
        gameMode.setText(playerMode ? "<html><center><b>PLAYER</b><br>SWITCH MODE</center></html>" : "<html><center><b>SANDBOX</b><br>SWITCH MODE</center></html>");
        gameMode.setEnabled(playerMode || canEnter);
        pause.setText(paused ? "<html><center><b>RESUME</b><br>P</center></html>" : "<html><center><b>PAUSE</b><br>P</center></html>");
    }
    void gameModal(boolean modal) { if (modal) { gameMode.setEnabled(false); pause.setEnabled(false); } else pause.setEnabled(true); }
    void sandboxEnabled(boolean enabled) {
        if (!enabled) {
            buttons.get(InteractionMode.EDIT).setEnabled(false);
            catalog.setEnabled(false);
            spawnPlayer.setEnabled(false); removePlayer.setEnabled(false);
        }
    }

    void addPlayerControls(Runnable spawn, Runnable remove) {
        spawnPlayer=button("SPAWN PLAYER", "LMB / ESC");
        removePlayer=actionButton("REMOVE PLAYER", "");
        spawnPlayer.addActionListener(e -> spawn.run());
        removePlayer.addActionListener(e -> remove.run());
        add(spawnPlayer); add(removePlayer);
    }
    void playerState(boolean spawning, boolean present, boolean available) {
        spawnPlayer.setSelected(spawning && !present); spawnPlayer.setEnabled(available && !present);
        removePlayer.setEnabled(available && present);
    }

    ModeToolbar(Consumer<InteractionMode> select, Runnable restoreFocus) {
        super(new FlowLayout(FlowLayout.CENTER, 8, 6));
        setBackground(new Color(19, 24, 31));
        ButtonGroup group = new ButtonGroup();
        addMode(group, InteractionMode.EDIT, "F1", "F1 — EDIT", select, restoreFocus);
        addMode(group, InteractionMode.MINING, "F2", "F2 or M — MINING", select, restoreFocus);
        addMode(group, InteractionMode.COLLECT, "F5", "F5 or G — COLLECT (fixed-block sessions)", select, restoreFocus);
        addMode(group, InteractionMode.DUMP, "F6", "F6 — DUMP (fixed-block sessions)", select, restoreFocus);
        dump = buttons.get(InteractionMode.DUMP);
    }

    void addInventory(Runnable toggle) {
        activeItem = actionButton("Empty", "");
        activeItem.addActionListener(e -> toggle.run());
        add(activeItem, 1);
        inventory = button("INVENTORY", "I");
        inventory.setIcon(new ToolIcon(ToolIcon.Shape.BACKPACK, 24));
        inventory.setToolTipText("I — Inventory");
        inventory.addActionListener(e -> toggle.run());
        add(inventory);
    }
    void activeItemState(boolean playerMode, miningsim.item.ItemInstance item, boolean available) {
        activeItem.setVisible(playerMode); activeItem.setEnabled(available);
        activeItem.setText(item == null ? "Empty" : item.definition().displayName());
        activeItem.setIcon(item == null ? null : new ItemIcon(item.itemId(), 24));
        for (var mode : new InteractionMode[]{InteractionMode.MINING, InteractionMode.COLLECT, InteractionMode.DUMP}) buttons.get(mode).setVisible(!playerMode);
    }
    void inventoryState(boolean open, boolean available) {
        inventory.setSelected(open); inventory.setEnabled(available);
        buttons.values().forEach(b -> b.setEnabled(!open));
        if (!open) { buttons.get(InteractionMode.COLLECT).setEnabled(available); dump.setEnabled(available); }
    }
    void addCatalog(Runnable toggle) {
        catalog = button("ITEM CATALOG", "K");
        catalog.setIcon(new ToolIcon(ToolIcon.Shape.VOLUME, 24));
        catalog.addActionListener(e -> toggle.run());
        add(catalog);
    }
    void catalogState(boolean open, boolean available) {
        catalog.setSelected(open); catalog.setEnabled(available);
    }
    void modalState(boolean inventoryOpen, boolean catalogOpen, boolean available) {
        inventoryState(inventoryOpen || catalogOpen, available);
        inventory.setSelected(inventoryOpen);
        catalogState(catalogOpen, available);
    }

    private void addMode(ButtonGroup group, InteractionMode mode, String key, String tooltip,
                         Consumer<InteractionMode> select, Runnable restoreFocus) {
        JToggleButton button = button(mode.name(), key);
        button.setIcon(new ToolIcon(switch(mode) {
            case EDIT -> ToolIcon.Shape.BRUSH;
            case MINING -> ToolIcon.Shape.PICK;
            case COLLECT -> ToolIcon.Shape.SHOVEL;
            case DUMP -> ToolIcon.Shape.DUMP;
        }, 24));
        button.setToolTipText(tooltip);
        button.addActionListener(e -> { select.accept(mode); restoreFocus.run(); });
        group.add(button);
        buttons.put(mode, button);
        add(button);
    }

    private static JToggleButton button(String name, String key) {
        JToggleButton button = new JToggleButton("<html><center><b>" + name + "</b><br>" + key + "</center></html>") {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(isSelected() ? new Color(46, 83, 67) : new Color(34, 41, 50));
                g.fillRoundRect(0, 0, getWidth()-1, getHeight()-1, 12, 12);
                g.setColor(isSelected() ? new Color(112, 220, 159) : new Color(65, 74, 85));
                g.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 12, 12);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        configureButton(button);
        return button;
    }

    private static JButton actionButton(String name, String key) {
        JButton button = new JButton("<html><center><b>" + name + "</b><br>" + key + "</center></html>") {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(new Color(34, 41, 50));
                g.fillRoundRect(0, 0, getWidth()-1, getHeight()-1, 12, 12);
                g.setColor(new Color(65, 74, 85));
                g.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 12, 12);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        configureButton(button);
        return button;
    }

    private static void configureButton(AbstractButton button) {
        button.setPreferredSize(new Dimension(120, 82));
        button.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        button.setVerticalTextPosition(javax.swing.SwingConstants.BOTTOM);
        button.setFont(button.getFont().deriveFont(Font.PLAIN, 14f));
        button.setForeground(new Color(220, 226, 232));
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setFocusable(false);
    }

    void showMode(InteractionMode mode, boolean fixedSession) {
        buttons.get(InteractionMode.COLLECT).setEnabled(fixedSession);
        dump.setEnabled(fixedSession);
        buttons.forEach((value,button)-> {
            button.setSelected(value==mode);
            button.setForeground(value==mode?new Color(143,235,180):new Color(220,226,232));
        });
    }

    JToggleButton button(InteractionMode mode) { return buttons.get(mode); }
    JToggleButton dumpButton() { return dump; }
    JToggleButton spawnPlayerButton() { return spawnPlayer; }
    JButton removePlayerButton() { return removePlayer; }
    JButton gameModeButton() { return gameMode; }
    JButton pauseButton() { return pause; }
    JButton activeItemButton() { return activeItem; }
}
