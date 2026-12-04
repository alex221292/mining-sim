package miningsim;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.Icon;
import miningsim.item.ItemId;

/** Small local vector illustrations; unrecognized registry entries use a neutral box. */
final class ItemIcon implements Icon {
    private final ItemId id;
    private final int size;
    ItemIcon(ItemId id, int size) { this.id=id; this.size=size; }
    ItemId itemId() { return id; }
    public int getIconWidth() { return size; }
    public int getIconHeight() { return size; }
    public void paintIcon(Component c, Graphics graphics, int x, int y) {
        var g=(Graphics2D)graphics.create(); g.translate(x,y); g.scale(size/24.0,size/24.0);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch(id.value()) {
            case "miningsim:iron_pickaxe", "miningsim:iron_shovel" -> {
                g.setColor(new Color(170,110,55)); g.drawLine(4,21,18,5);
                g.setColor(new Color(190,205,210));
                if(id.value().endsWith("pickaxe")) { g.drawArc(3,3,18,14,25,130); g.drawLine(17,5,21,12); }
                else { g.fillPolygon(new int[]{3,7,11,9,3},new int[]{19,14,17,21,22},5); g.drawOval(17,2,4,4); }
            }
            case "miningsim:wooden_beam" -> { g.setColor(new Color(171,116,59)); g.fillPolygon(new int[]{2,16,22,22,7,2},new int[]{9,3,6,14,22,18},6); g.setColor(new Color(230,176,101)); g.drawLine(3,10,8,13); g.drawLine(8,13,22,6); g.drawLine(8,13,8,21); }
            case "miningsim:steel_plate" -> { g.setColor(new Color(145,165,175)); g.fillPolygon(new int[]{2,14,22,10},new int[]{10,4,10,19},4); g.setColor(Color.LIGHT_GRAY); g.drawPolygon(new int[]{2,14,22,10},new int[]{10,4,10,19},4); }
            case "miningsim:headlamp" -> { g.setColor(new Color(170,112,49)); g.drawRoundRect(2,8,20,10,5,5); g.setColor(new Color(250,229,135)); g.fillOval(8,6,9,12); }
            case "miningsim:respirator" -> { g.setColor(new Color(150,165,170)); g.fillRoundRect(6,5,12,15,7,7); g.setColor(new Color(205,195,120)); g.fillOval(2,9,6,9); g.fillOval(16,9,6,9); g.setColor(Color.DARK_GRAY); g.drawOval(9,13,6,6); }
            default -> { g.setColor(new Color(160,175,180)); g.drawRect(4,5,16,15); g.drawLine(4,5,12,11); g.drawLine(20,5,12,11); g.drawLine(12,11,12,20); }
        }
        g.dispose();
    }
}
