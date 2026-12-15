package miningsim.render;

import java.awt.Graphics2D;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import miningsim.world.World;
import miningsim.app.Camera2D;

public final class Java2DRenderer implements Renderer {
    private final BufferedImage image;
    private final int[] pixels;
    private static final BufferedImage SKY = loadTexture("/background-sky.png");
    private static final BufferedImage ROCK = loadTexture("/background-rock.png");
    private static BufferedImage loadTexture(String name) {
        try (var stream=Java2DRenderer.class.getResourceAsStream(name)) {
            if (stream == null) throw new IllegalStateException("Missing background texture: " + name);
            var result=javax.imageio.ImageIO.read(stream);
            if (result == null) throw new IllegalStateException("Invalid background texture: " + name);
            return result;
        } catch (java.io.IOException ex) { throw new IllegalStateException("Cannot load " + name,ex); }
    }
    private static int mirror(int p,int size) { int n=Math.floorMod(p,2*size); return n<size?n:2*size-1-n; }
    private static int texture(BufferedImage image,int x,int y) {
        return image.getRGB(mirror(x*4,image.getWidth()),mirror(y*4,image.getHeight()));
    }
    private static int background(miningsim.world.GeologyProfile profile,int x,int y) {
        if(!profile.rockAt(x,y+0.5)) return texture(SKY,x,y);
        int rock=texture(ROCK,x,y), result=0xff000000;
        for(int shift=0;shift<=16;shift+=8) {
            int r=(rock>>shift)&255;
            result|=((int)Math.round(r*0.72))<<shift;
        }
        return result;
    }
    private static final int[] COLORS = { 0xff161b22, 0xff808890, 0xffe6c66e, 0xff397bd2, 0xff855631, 0xff667482, 0xff62442e, 0xff554b68, 0xffb68e87, 0xffb9a585, 0xffc6c8cc, 0xff737b83, 0xffa78079, 0xffaa9677, 0xffb6b8bc };
    private static final int TILE = 64;
    private static final int[][] PATTERNS = createPatterns();
    private static int hash(int x, int y, int salt) {
        int h = x * 0x1f123bb5 ^ y * 0x5f356495 ^ salt * 0x6c8e9cf5;
        h ^= h >>> 16; h *= 0x7feb352d; h ^= h >>> 15; h *= 0x846ca68b; return h ^ h >>> 16;
    }
    private static int shade(int color, int delta) {
        int result = 0xff000000;
        for (int shift = 0; shift <= 16; shift += 8)
            result |= Math.max(0, Math.min(255, ((color >>> shift) & 255) + delta)) << shift;
        return result;
    }
    private static int[][] createPatterns() {
        int[][] patterns = new int[COLORS.length][];
        for (var material : miningsim.world.Material.values()) {
            if (!material.isFixedRock() && material.category() != miningsim.world.Material.Category.GRANULAR) continue;
            int id = Byte.toUnsignedInt(material.id());
            int[] tile = patterns[id] = new int[TILE * TILE];
            for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
                int fine = Math.floorMod(hash(x, y, id), 9) - 4;
                int coarse = Math.floorMod(hash(x / 2, y / 2, id), 9) - 4;
                int delta = material.isFixedRock() ? coarse + fine : fine * 2 + coarse;
                if (material == miningsim.world.Material.GRANITE) delta += (fine > 2 ? 5 : 0);
                if (material == miningsim.world.Material.MARBLE && Math.floorMod(x + y * 2 + (x / 8), 23) == 0) delta -= 8;
                if (material == miningsim.world.Material.GRAVEL) delta += coarse;
                tile[y * TILE + x] = shade(COLORS[id], delta);
            }
        }
        return patterns;
    }
    /** World-cell aligned, precomputed presentation only; never used by game rules. */
    public static int materialPixel(miningsim.world.Material material, int x, int y) {
        int id = Byte.toUnsignedInt(material.id());
        int[] tile = PATTERNS[id];
        return tile == null ? COLORS[id] : tile[(y & (TILE - 1)) * TILE + (x & (TILE - 1))];
    }
    public static int materialColor(miningsim.world.Material material) { return COLORS[Byte.toUnsignedInt(material.id())]; }
    public Java2DRenderer(int width, int height) {
        image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }
    public void render(Graphics2D graphics, World world, Camera2D camera, int width, int height) {
        render(graphics,world,camera,width,height,null);
    }
    @Override public void render(Graphics2D graphics, World world, Camera2D camera, int width, int height, miningsim.world.GeologyProfile profile) {
        if(profile!=null && (profile.width()!=world.width() || profile.height()!=world.height())) throw new IllegalArgumentException("Profile/world dimensions mismatch");
        Camera2D.CellRect visible = camera.visibleCells(width, height, world.width(), world.height());
        for (int y = visible.top(); y < visible.bottom(); y++)
            for (int x = visible.left(); x < visible.right(); x++) {
                var material=world.get(x,y);
                pixels[y * world.width() + x] = material==miningsim.world.Material.AIR && profile!=null ? background(profile,x,y) : materialPixel(material,x,y);
            }
        graphics.setColor(new Color(0x0c1016));
        graphics.fillRect(0, 0, width, height);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        AffineTransform transform = new AffineTransform();
        transform.translate(camera.worldToScreenX(0), camera.worldToScreenY(0));
        transform.scale(camera.zoom(), camera.zoom());
        graphics.drawImage(image, transform, null);
    }
}
