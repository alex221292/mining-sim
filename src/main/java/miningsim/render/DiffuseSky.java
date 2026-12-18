package miningsim.render;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.ArrayDeque;
import miningsim.world.World;

/** World-aligned bounded visual light tiles. Only complete, revision-checked tiles are published. */
public final class DiffuseSky {
    public static final int TILE = 16, HALO = 16, SIDE = TILE + 2 * HALO;
    public static final int MAX_TILES = 2048, LEVELS = 16;
    private static final class Tile {
        final byte[] light = new byte[TILE * TILE];
        final long[] versions = new long[SIDE];
        boolean ready;
    }
    private final Map<Long, Tile> tiles = new HashMap<>();
    private final ArrayDeque<Tile> free = new ArrayDeque<>();
    private final byte[] work = new byte[SIDE * SIDE];
    private final SkyLightColumns columns = new SkyLightColumns();
    private World world;
    private byte[] pixels = new byte[0];
    private int left, top, width, height, ready, tileCount, cursor, calculations;
    private long nanos;

    private static long key(int x, int y) { return ((long)y << 32) | (x & 0xffffffffL); }

    public void prepare(World world, int left, int top, int right, int bottom) {
        long start = System.nanoTime();
        if (!world.columnRevisionsAvailable()) throw new IllegalStateException("Sky column tracking unavailable");
        if (left < 0 || top < 0 || right < left || bottom < top || right > world.width() || bottom > world.height())
            throw new IllegalArgumentException("Invalid light rectangle");
        if (this.world != world) { this.world = world; tiles.clear(); free.clear(); cursor = 0; }
        this.left = Math.max(0, left - 1); this.top = Math.max(0, top - 1);
        int r = Math.min(world.width(), right + 1), b = Math.min(world.height(), bottom + 1);
        width = r - this.left; height = b - this.top;
        int tx0 = this.left / TILE, ty0 = this.top / TILE;
        int tx1 = (r + TILE - 1) / TILE, ty1 = (b + TILE - 1) / TILE;
        tileCount = Math.multiplyExact(tx1 - tx0, ty1 - ty0);
        if (tileCount > MAX_TILES) throw new IllegalStateException("Sky tile limit exceeded");
        int size = Math.multiplyExact(Math.multiplyExact(width, height), 2);
        if (pixels.length < size) pixels = new byte[size];
        int sourceLeft = Math.max(0, tx0 * TILE - HALO);
        int sourceRight = Math.min(world.width(), tx1 * TILE + HALO);
        columns.prepare(world, sourceLeft, sourceRight - sourceLeft);
        for (Iterator<Map.Entry<Long, Tile>> it = tiles.entrySet().iterator(); it.hasNext();) {
            var entry=it.next(); long k = entry.getKey(); int x = (int)k, y = (int)(k >>> 32);
            if (x < tx0 || x >= tx1 || y < ty0 || y >= ty1) {
                Tile unused=entry.getValue(); unused.ready=false; free.addLast(unused); it.remove();
            }
        }
        int nx = tx1 - tx0;
        for (int i=0; i<tileCount; i++) {
            int tx=tx0+i%nx, ty=ty0+i/nx;
            long k=key(tx,ty); Tile tile=tiles.get(k);
            if (tile==null) { tile=free.pollFirst(); if(tile==null) tile=new Tile(); tiles.put(k,tile); }
            if (tile.ready && !valid(tile, tx)) tile.ready=false;
        }
        calculations=0;
        if (tileCount > 0) {
            cursor %= tileCount;
            for (int n=0; n<tileCount; n++) {
                int i=(cursor+n)%tileCount, tx=tx0+i%nx, ty=ty0+i/nx;
                Tile tile=tiles.get(key(tx,ty));
                if (!tile.ready && sourcesReady(tx)) {
                    calculate(tile,tx,ty);
                    calculations=1; cursor=(i+1)%tileCount; break;
                }
            }
        }
        ready=0;
        for (Tile tile:tiles.values()) if (tile.ready) ready++;
        for (int ty=ty0;ty<ty1;ty++) for (int tx=tx0;tx<tx1;tx++) {
            Tile tile=tiles.get(key(tx,ty));
            int x0=Math.max(this.left,tx*TILE), x1=Math.min(r,(tx+1)*TILE);
            int y0=Math.max(this.top,ty*TILE), y1=Math.min(b,(ty+1)*TILE);
            for (int wy=y0;wy<y1;wy++) for (int wx=x0;wx<x1;wx++) {
                int i=((wy-this.top)*width+wx-this.left)*2;
                pixels[i]=tile.ready ? tile.light[(wy%TILE)*TILE+wx%TILE] : 0;
                pixels[i+1]=(byte)(tile.ready?255:0);
            }
        }
        nanos=System.nanoTime()-start;
    }
    private boolean sourcesReady(int tx) {
        for (int i=0;i<SIDE;i++) { int x=tx*TILE-HALO+i;
            if (x>=0 && x<world.width() && !columns.ready(x)) return false;
        }
        return true;
    }
    private boolean valid(Tile tile, int tx) {
        for (int i=0;i<SIDE;i++) { int x=tx*TILE-HALO+i;
            if (x>=0 && x<world.width() && tile.versions[i]!=world.columnRevision(x)) return false;
        }
        return true;
    }
    private void calculate(Tile tile, int tx, int ty) {
        int ox=tx*TILE-HALO, oy=ty*TILE-HALO;
        for (int i=0;i<SIDE;i++) { int x=ox+i; tile.versions[i]=x>=0 && x<world.width()?world.columnRevision(x):0; }
        for (int y=0;y<SIDE;y++) for (int x=0;x<SIDE;x++) {
            int wx=ox+x, wy=oy+y, value=0;
            if (wx>=0 && wx<world.width() && wy>=0 && wy<world.height()) {
                boolean opaque=ShadowMask.opaque(world.get(wx,wy));
                value=(opaque?128:0) | (wy<=columns.firstOpaque(wx)?LEVELS:0);
            } else value=192;
            work[y*SIDE+x]=(byte)value;
        }
        for (int pass=0;pass<LEVELS;pass++) for (int y=0;y<SIDE;y++) for (int x=0;x<SIDE;x++) {
            int i=y*SIDE+x, old=Byte.toUnsignedInt(work[i]), light=old&31, loss=(old&128)!=0?4:1;
            if ((old&64)!=0) continue;
            if (x>0) light=Math.max(light,(work[i-1]&31)-loss);
            if (x+1<SIDE) light=Math.max(light,(work[i+1]&31)-loss);
            if (y>0) light=Math.max(light,(work[i-SIDE]&31)-loss);
            if (y+1<SIDE) light=Math.max(light,(work[i+SIDE]&31)-loss);
            work[i]=(byte)((old&128)|light);
        }
        for (int y=0;y<TILE;y++) for (int x=0;x<TILE;x++)
            tile.light[y*TILE+x]=(byte)(((work[(y+HALO)*SIDE+x+HALO]&31)*255)/LEVELS);
        tile.ready=true;
    }
    public byte[] pixels() { return pixels; }
    public int left() { return left; } public int top() { return top; }
    public int width() { return width; } public int height() { return height; }
    public int ready() { return ready; } public int tileCount() { return tileCount; }
    public int calculations() { return calculations; } public long nanos() { return nanos; }
    public SkyLightColumns columns() { return columns; }
}
