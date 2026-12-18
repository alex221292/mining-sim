package miningsim.render;

import miningsim.world.Material;
import miningsim.world.World;

/** Cell-center visibility for the experimental local light, independent of the camera. */
public final class ShadowMask {
    public static final int MAX_SIDE = 97, MAX_CELLS = MAX_SIDE * MAX_SIDE;
    private final byte[] cells = new byte[MAX_CELLS];
    private int left, top, width, height;
    private long preparationNanos;

    public static boolean opaque(Material material) {
        return switch (material) {
            case AIR, WATER, WOOD -> false;
            case STONE, GRANITE, LIMESTONE, MARBLE, BEDROCK, SAND, GRAVEL, SOIL,
                 STONE_GRIT, GRANITE_GRIT, LIMESTONE_GRIT, MARBLE_GRIT -> true;
        };
    }

    public void prepare(World world, ExperimentalLighting.Source source) {
        long start = System.nanoTime();
        width = height = 0;
        if (source == null) { preparationNanos = System.nanoTime() - start; return; }
        if (source.radius() != ExperimentalLighting.RADIUS || source.x() < 0 || source.y() < 0
                || source.x() >= world.width() || source.y() >= world.height())
            throw new IllegalArgumentException("Shadow source outside supported bounds");
        int sx = (int)Math.floor(source.x()), sy = (int)Math.floor(source.y());
        left = Math.max(0, sx - 48); top = Math.max(0, sy - 48);
        int right = Math.min(world.width(), sx + 49), bottom = Math.min(world.height(), sy + 49);
        int w = right-left, h = bottom-top;
        if (w > MAX_SIDE || h > MAX_SIDE) throw new IllegalStateException("Shadow limit exceeded");
        for (int y=top; y<bottom; y++) for (int x=left; x<right; x++)
            cells[(y-top)*w+x-left] = (byte)(visible(world, source.x(), source.y(), x, y) ? 255 : 0);
        width=w; height=h;
        preparationNanos = System.nanoTime() - start;
    }

    private static boolean visible(World world, double px, double py, int targetX, int targetY) {
        int x=(int)Math.floor(px), y=(int)Math.floor(py);
        double dx=targetX+0.5-px, dy=targetY+0.5-py;
        int stepX=Double.compare(dx,0), stepY=Double.compare(dy,0);
        double deltaX=stepX==0 ? Double.POSITIVE_INFINITY : Math.abs(1/dx);
        double deltaY=stepY==0 ? Double.POSITIVE_INFINITY : Math.abs(1/dy);
        double tx=stepX==0 ? Double.POSITIVE_INFINITY : ((stepX>0 ? x+1 : x)-px)/dx;
        double ty=stepY==0 ? Double.POSITIVE_INFINITY : ((stepY>0 ? y+1 : y)-py)/dy;
        for (int steps=0; steps<192; steps++) {
            if (x==targetX && y==targetY) return true;
            if (tx < ty) { x+=stepX; tx+=deltaX; }
            else if (ty < tx) { y+=stepY; ty+=deltaY; }
            else { x+=stepX; y+=stepY; tx+=deltaX; ty+=deltaY; }
            if (x==targetX && y==targetY) return true;
            if (x<0 || y<0 || x>=world.width() || y>=world.height()) throw new IllegalStateException("Shadow ray left world");
            if (opaque(world.get(x,y))) return false;
        }
        throw new IllegalStateException("Shadow ray budget exceeded");
    }
    public byte[] cells() { return cells; }
    public int left() { return left; }
    public int top() { return top; }
    public int width() { return width; }
    public int height() { return height; }
    public int size() { return width*height; }
    public long preparationNanos() { return preparationNanos; }
}
