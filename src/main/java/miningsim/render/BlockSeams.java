package miningsim.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Decorative cached block-edge masks; world coordinates select a stable variant. */
public final class BlockSeams {
    private static final int SIZE = 96;
    private static final Color OUTLINE = new Color(36, 43, 48, 105);
    private static final BufferedImage[] MASKS = createMasks();

    private static BufferedImage[] createMasks() {
        var masks = new BufferedImage[4];
        for (int variant = 0; variant < masks.length; variant++) {
            var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            var g = image.createGraphics();
            // A continuous, muted outline preserves block readability at small zoom.
            g.setColor(OUTLINE);
            g.drawRect(0, 0, SIZE - 1, SIZE - 1);
            for (int p = 4; p < SIZE - 4; p += 4) {
                int h = (p * 37 + variant * 53) ^ (p * 11 + variant * 17) >>> 2;
                int length = 2 + (h & 3);
                int inset = 1 + ((h >>> 3) & 1);
                g.setColor(new Color(38, 42, 44, 50 + ((h >>> 5) & 31)));
                g.drawLine(p, inset, Math.min(SIZE - 2, p + length), inset);
                g.drawLine(inset, p, inset, Math.min(SIZE - 2, p + length));
                g.drawLine(p, SIZE - 1 - inset, Math.min(SIZE - 2, p + length), SIZE - 1 - inset);
                g.drawLine(SIZE - 1 - inset, p, SIZE - 1 - inset, Math.min(SIZE - 2, p + length));
                if ((h & 4) != 0) {
                    g.setColor(new Color(235, 231, 220, 35));
                    g.drawLine(p, inset + 2, Math.min(SIZE - 2, p + length), inset + 2);
                    g.drawLine(inset + 2, p, inset + 2, Math.min(SIZE - 2, p + length));
                }
            }
            g.dispose();
            masks[variant] = image;
        }
        return masks;
    }

    /** Coordinates are block origin in world cells; size is the on-screen square in pixels. */
    public static void draw(Graphics2D graphics, int worldX, int worldY, int x, int y, int size) {
        if (size <= 0) return;
        int hash = worldX * 0x1f123bb5 ^ worldY * 0x5f356495;
        hash ^= hash >>> 16;
        graphics.drawImage(MASKS[hash & (MASKS.length - 1)], x, y, size, size, null);
        // The narrow cached edge can disappear under nearest-neighbour minification.
        graphics.setColor(OUTLINE);
        graphics.drawRect(x, y, size - 1, size - 1);
    }

    private BlockSeams() { }
}
