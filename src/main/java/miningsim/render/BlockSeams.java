package miningsim.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** Decorative cached block-edge masks; world coordinates select a stable variant. */
public final class BlockSeams {
    private static final int SIZE = 96;
    private static final Color OUTLINE = new Color(36, 43, 48, 65);
    private static final Color SHADOW = new Color(33, 37, 39, 100);
    private static final Color HIGHLIGHT = new Color(235, 231, 220, 65);
    private static final BufferedImage[] MASKS = createMasks();

    private static BufferedImage[] createMasks() {
        var masks = new BufferedImage[4];
        for (int variant = 0; variant < masks.length; variant++) {
            var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            var g = image.createGraphics();
            // A continuous, muted outline preserves block readability at small zoom.
            g.setColor(OUTLINE);
            g.drawRect(0, 0, SIZE - 1, SIZE - 1);
            // Uneven low-relief bands remain visible when a 96px mask is reduced
            // to a typical 4x4 block on screen. They never reach the block centre.
            for (int p = 0; p < SIZE; p += 8) {
                for (int edge = 0; edge < 4; edge++) {
                    int h = (p * 37 + variant * 53 + edge * 71) ^ ((p * 11 + variant * 17 + edge * 19) >>> 2);
                    int depth = 3 + (h & 7);
                    g.setColor(SHADOW);
                    edgeStrip(g, edge, p, 8, 0, depth);
                    if ((h & 8) != 0) {
                        g.setColor(HIGHLIGHT);
                        edgeStrip(g, edge, p + 1, 6, depth, 3);
                    }
                }
            }
            g.dispose();
            masks[variant] = image;
        }
        return masks;
    }

    private static void edgeStrip(Graphics2D g, int edge, int start, int length, int inset, int depth) {
        switch (edge) {
            case 0 -> g.fillRect(start, inset, length, depth);
            case 1 -> g.fillRect(start, SIZE - inset - depth, length, depth);
            case 2 -> g.fillRect(inset, start, depth, length);
            case 3 -> g.fillRect(SIZE - inset - depth, start, depth, length);
            default -> throw new IllegalArgumentException("Invalid edge");
        }
    }

    /** Coordinates are block origin in world cells; size is the on-screen square in pixels. */
    public static void draw(Graphics2D graphics, int worldX, int worldY, int x, int y, int size) {
        if (size <= 0) return;
        int variant = variant(worldX, worldY);
        graphics.drawImage(MASKS[variant], x, y, size, size, null);
        graphics.setColor(OUTLINE);
        graphics.drawRect(x, y, size - 1, size - 1);
    }
    public static int variant(int worldX, int worldY) {
        int hash = worldX * 0x1f123bb5 ^ worldY * 0x5f356495;
        hash ^= hash >>> 16;
        return hash & (MASKS.length - 1);
    }
    public static BufferedImage mask(int variant) { return MASKS[variant]; }

    private BlockSeams() { }
}
