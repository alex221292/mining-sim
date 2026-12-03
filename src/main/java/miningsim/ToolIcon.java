package miningsim;

import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.Icon;

/** Small scalable vector glyphs, independent of the simulation. */
final class ToolIcon implements Icon {
    enum Shape { BRUSH, PICK, SHOVEL, DUMP, PEN, BACKPACK, MASS, VOLUME, SLOTS }
    private final Shape shape;
    private final int size;
    ToolIcon(Shape shape, int size) { this.shape=shape; this.size=size; }
    public int getIconWidth() { return size; }
    public int getIconHeight() { return size; }
    public void paintIcon(Component c, Graphics graphics, int x, int y) {
        Graphics2D g=(Graphics2D)graphics.create();
        g.translate(x,y); g.scale(size/24.0,size/24.0);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(c.isEnabled()?c.getForeground():new java.awt.Color(100,110,120));
        g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch(shape) {
            case BRUSH -> { g.drawLine(13,11,20,4); g.drawRoundRect(16,3,5,8,2,2); g.drawPolygon(new int[]{6,13,16,10,5},new int[]{12,9,13,19,17},5); g.drawLine(5,17,3,21); }
            case PICK -> { g.drawLine(5,20,17,6); g.drawLine(7,21,19,7); g.drawArc(3,3,18,14,25,130); g.drawLine(17,5,21,12); }
            case SHOVEL -> { g.drawLine(9,15,19,5); g.drawRoundRect(17,2,5,6,2,2); g.drawPolygon(new int[]{4,9,12,10,4,3},new int[]{17,12,15,20,21,20},6); }
            case DUMP -> { g.drawPolygon(new int[]{3,12,16,8},new int[]{4,2,10,14},4); g.drawLine(3,4,8,14); g.drawLine(12,2,16,10); g.drawLine(5,3,5,1); g.drawLine(5,1,11,0); g.fillOval(17,12,2,2); g.fillOval(19,15,2,2); g.fillOval(16,18,2,2); g.drawLine(13,22,22,22); }
            case PEN -> { g.drawPolygon(new int[]{4,6,19,21,19,6},new int[]{20,15,3,5,8,21},6); g.drawLine(6,15,10,19); }
            case BACKPACK -> { g.drawRoundRect(4,7,16,15,5,5); g.drawArc(8,2,8,10,0,180); g.drawRoundRect(7,13,10,6,3,3); }
            case MASS -> { g.drawOval(9,2,6,6); g.drawPolygon(new int[]{6,18,21,3},new int[]{8,8,21,21},4); }
            case VOLUME -> { g.drawPolygon(new int[]{12,21,21,12,3,3},new int[]{2,7,17,22,17,7},6); g.drawLine(3,7,12,12); g.drawLine(21,7,12,12); g.drawLine(12,12,12,22); }
            case SLOTS -> { g.drawRect(3,3,7,7); g.drawRect(14,3,7,7); g.drawRect(3,14,7,7); g.drawRect(14,14,7,7); }
        }
        g.dispose();
    }
}
