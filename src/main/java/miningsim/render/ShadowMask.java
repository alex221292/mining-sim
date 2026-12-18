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
        prepare(world,source,4);
    }
    public void prepare(World world, ExperimentalLighting.Source source, int blockSize) {
        long start = System.nanoTime();
        width = height = 0;
        if (blockSize!=4 && blockSize!=8) throw new IllegalArgumentException("Invalid block size");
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
            cells[(y-top)*w+x-left] = (byte)visibility(world, source.x(), source.y(), x, y,blockSize);
        width=w; height=h;
        preparationNanos = System.nanoTime() - start;
    }

    private static int visibility(World world, double px, double py, int targetX, int targetY, int blockSize) {
        int x=(int)Math.floor(px), y=(int)Math.floor(py);
        int depth=0, limit=0;
        Material first=null;
        double dx=targetX+0.5-px, dy=targetY+0.5-py;
        int stepX=Double.compare(dx,0), stepY=Double.compare(dy,0);
        double deltaX=stepX==0 ? Double.POSITIVE_INFINITY : Math.abs(1/dx);
        double deltaY=stepY==0 ? Double.POSITIVE_INFINITY : Math.abs(1/dy);
        double tx=stepX==0 ? Double.POSITIVE_INFINITY : ((stepX>0 ? x+1 : x)-px)/dx;
        double ty=stepY==0 ? Double.POSITIVE_INFINITY : ((stepY>0 ? y+1 : y)-py)/dy;
        for (int steps=0; steps<192; steps++) {
            if (x==targetX && y==targetY) return 255;
            if (tx < ty) { x+=stepX; tx+=deltaX; }
            else if (ty < tx) { y+=stepY; ty+=deltaY; }
            else { x+=stepX; y+=stepY; tx+=deltaX; ty+=deltaY; }
            if (x<0 || y<0 || x>=world.width() || y>=world.height()) throw new IllegalStateException("Shadow ray left world");
            Material material=world.get(x,y);
            if (opaque(material)) {
                if (depth==0) { first=material; limit=SurfaceReadability.depth(material,blockSize); depth=1; }
                else {
                    if (depth>=limit || !SurfaceReadability.sameForm(first,material)) return 0;
                    depth++;
                }
            } else if (depth>0) return 0;
            if (x==targetX && y==targetY)
                return depth==0 ? 255 : SurfaceReadability.intensity(depth-1,limit);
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
