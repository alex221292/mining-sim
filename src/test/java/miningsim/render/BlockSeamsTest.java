package miningsim.render;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.Color;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class BlockSeamsTest {
    @Test void stableContainedEdgesAndVisibleAtSmallZoom() {
        for (int size : new int[]{2, 4, 8, 16, 32, 96}) {
            var image = new BufferedImage(140, 140, BufferedImage.TYPE_INT_ARGB);
            var g = image.createGraphics();
            BlockSeams.draw(g, 8, 16, 10, 10, size);
            int[] first = image.getRGB(0, 0, 140, 140, null, 0, 140);
            assertNotEquals(0, image.getRGB(10, 10) >>> 24);
            for (int y = 0; y < 140; y++) for (int x = 0; x < 140; x++)
                if (x < 10 || y < 10 || x >= 10 + size || y >= 10 + size)
                    assertEquals(0, image.getRGB(x, y));
            g.setComposite(java.awt.AlphaComposite.Clear); g.fillRect(0, 0, 140, 140);
            g.setComposite(java.awt.AlphaComposite.SrcOver);
            BlockSeams.draw(g, 8, 16, 10, 10, size);
            assertArrayEquals(first, image.getRGB(0, 0, 140, 140, null, 0, 140));
            g.dispose();
        }
    }

    @Test void visibleIrregularBandDoesNotFillBlockCentre() {
        var image = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        BlockSeams.draw(g, 8, 16, 0, 0, 48);
        int marked = 0, clear = 0;
        for (int x = 4; x < 44; x++) {
            if ((image.getRGB(x, 3) >>> 24) == 0) clear++; else marked++;
        }
        assertTrue(marked > 0);
        assertTrue(clear > 0);
        assertEquals(0, image.getRGB(24, 24) >>> 24);
        g.dispose();
    }

    @Test void damageRemainsVisibleOverSeams() {
        for (int size : new int[]{32, 64}) {
            var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            var g = image.createGraphics();
            g.setColor(new Color(0x808890)); g.fillRect(0, 0, size, size);
            BlockSeams.draw(g, 4, 8, 0, 0, size);
            int[] before = image.getRGB(0, 0, size, size, null, 0, size);
            new BlockDamageMasks().draw(g, 10, 0, 0, size);
            assertFalse(java.util.Arrays.equals(before, image.getRGB(0, 0, size, size, null, 0, size)));
            g.dispose();
        }
    }
}
