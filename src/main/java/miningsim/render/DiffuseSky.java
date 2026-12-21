package miningsim.render;

import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.ArrayDeque;
import miningsim.world.Material;
import miningsim.world.World;

/** World-aligned bounded visual light tiles. Only complete, revision-checked tiles are published. */
public final class DiffuseSky {
    public static final int TILE = 16, HALO = 16, SIDE = TILE + 2 * HALO;
    public static final int MAX_TILES = 2048, MAX_CACHED_TILES = 4096, LEVELS = 16, FAST_BUDGET = 128;
    public static final int VALIDATION_BUDGET = 65_536;
    private static final int DIFFUSE = 0, FULL = 1, DARK = 2;
    private static final class Tile {
        final byte[] light = new byte[TILE * TILE];
        final long[] versions = new long[SIDE];
        final long[] opacity = new long[SIDE];
        final int[] sources = new int[SIDE];
        int kind;
        boolean ready;
    }
    private final Map<Long, Tile> tiles = new LinkedHashMap<>(256, .75f, true);
    private final ArrayDeque<Tile> free = new ArrayDeque<>();
    private final byte[] work = new byte[SIDE * SIDE];
    private final SkyLightColumns columns = new SkyLightColumns();
    private World world;
    private byte[] pixels = new byte[0];
    private int left, top, width, height, ready, tileCount, cursor, calculations, fastCalculations, validationReads;
    private long nanos;

    private static long key(int x, int y) { return ((long)y << 32) | (x & 0xffffffffL); }

    /** Prepare only direct-sky proof and the reusable output buffer for exterior composition. */
    public void prepareDirect(World current,int left,int top,int right,int bottom) {
        long start=System.nanoTime();
        if (!current.columnRevisionsAvailable()) throw new IllegalStateException("Sky column tracking unavailable");
        if (left<0 || top<0 || right<left || bottom<top || right>current.width() || bottom>current.height())
            throw new IllegalArgumentException("Invalid light rectangle");
        this.left=Math.max(0,left-1); this.top=Math.max(0,top-1);
        int r=Math.min(current.width(),right+1), b=Math.min(current.height(),bottom+1);
        width=r-this.left; height=b-this.top;
        int tx0=this.left/TILE, ty0=this.top/TILE;
        int tx1=(r+TILE-1)/TILE, ty1=(b+TILE-1)/TILE;
        tileCount=Math.multiplyExact(tx1-tx0,ty1-ty0);
        if(tileCount>MAX_TILES) throw new IllegalStateException("Sky tile limit exceeded");
        int size=Math.multiplyExact(Math.multiplyExact(width,height),2);
        if(pixels.length<size) pixels=new byte[size];
        int sourceLeft=Math.max(0,(tx0-1)*TILE-LocalSky.HALO);
        int sourceRight=Math.min(current.width(),(tx1+1)*TILE+LocalSky.HALO);
        columns.prepare(current,sourceLeft,sourceRight-sourceLeft);
        ready=calculations=fastCalculations=validationReads=0;
        nanos=System.nanoTime()-start;
    }

    public void prepare(World world, int left, int top, int right, int bottom) {
        prepare(world,left,top,right,bottom,4);
    }
    public void prepare(World world, int left, int top, int right, int bottom, int blockSize) {
        long start = System.nanoTime();
        if (blockSize!=4 && blockSize!=8) throw new IllegalArgumentException("Invalid block size");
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
        validationReads=0;
        int nx = tx1 - tx0;
        int missing=0;
        for (int i=0;i<tileCount;i++)
            if (!tiles.containsKey(key(tx0+i%nx,ty0+i/nx))) missing++;
        evict(tx0,ty0,tx1,ty1,Math.max(0,tiles.size()+missing-MAX_CACHED_TILES));
        for (int i=0; i<tileCount; i++) {
            int tx=tx0+i%nx, ty=ty0+i/nx;
            long k=key(tx,ty); Tile tile=tiles.get(k);
            if (tile==null) {
                tile=free.pollFirst(); if(tile==null) tile=new Tile(); tiles.put(k,tile);
            }
            if (tile.ready && !valid(tile, tx, ty)) tile.ready=false;
        }
        calculations=fastCalculations=0;
        if (tileCount > 0) {
            cursor %= tileCount;
            int fast=0, slow=0, next=cursor;
            for (int n=0; n<tileCount; n++) {
                int i=(cursor+n)%tileCount, tx=tx0+i%nx, ty=ty0+i/nx;
                Tile tile=tiles.get(key(tx,ty));
                if (!tile.ready && sourcesReady(tx)) {
                    int kind=classify(tx,ty);
                    if (kind==DIFFUSE && slow==0) { calculate(tile,tx,ty); slow++; }
                    else if (kind!=DIFFUSE && fast<FAST_BUDGET) { fill(tile,tx,kind); fast++; fastCalculations++; }
                    else continue;
                    calculations++; next=(i+1)%tileCount;
                }
                if (fast==FAST_BUDGET && slow==1) break;
            }
            cursor=next;
        }
        ready=0;
        for (int ty=ty0;ty<ty1;ty++) for (int tx=tx0;tx<tx1;tx++) {
            Tile tile=tiles.get(key(tx,ty));
            if (tile.ready) ready++;
            int x0=Math.max(this.left,tx*TILE), x1=Math.min(r,(tx+1)*TILE);
            int y0=Math.max(this.top,ty*TILE), y1=Math.min(b,(ty+1)*TILE);
            for (int wy=y0;wy<y1;wy++) for (int wx=x0;wx<x1;wx++) {
                int i=((wy-this.top)*width+wx-this.left)*2;
                pixels[i]=tile.ready ? tile.light[(wy%TILE)*TILE+wx%TILE] : 0;
                pixels[i+1]=(byte)(tile.ready?255:0);
            }
        }
        // Presentation only: do not feed surface readability back into propagation.
        for (int x=this.left;x<r;x++) {
            if (!columns.ready(x)) continue;
            int first=columns.firstOpaque(x);
            if (first>=world.height() || first>=b || (long)first+blockSize<=this.top) continue;
            Material surface=world.get(x,first);
            int depth=SurfaceReadability.depth(surface,blockSize);
            if (depth==1) continue;
            for (int d=0;d<depth && first+d<world.height();d++) {
                Material current=world.get(x,first+d);
                if (!SurfaceReadability.sameForm(surface,current)) break;
                int y=first+d;
                if (y<this.top || y>=b) continue;
                int i=((y-this.top)*width+x-this.left)*2;
                if (pixels[i+1]==0) continue;
                int floor=SurfaceReadability.intensity(d,depth);
                if (Byte.toUnsignedInt(pixels[i])<floor) pixels[i]=(byte)floor;
            }
        }
        nanos=System.nanoTime()-start;
    }
    private void evict(int tx0,int ty0,int tx1,int ty1,int count) {
        if (count==0) return;
        for (Iterator<Map.Entry<Long, Tile>> it=tiles.entrySet().iterator();it.hasNext();) {
            var entry=it.next(); long k=entry.getKey(); int x=(int)k, y=(int)(k>>>32);
            if (x<tx0 || x>=tx1 || y<ty0 || y>=ty1) {
                Tile unused=entry.getValue(); unused.ready=false; free.addLast(unused); it.remove();
                if (--count==0) return;
            }
        }
        throw new IllegalStateException("Sky cache exhausted");
    }
    private boolean sourcesReady(int tx) {
        for (int i=0;i<SIDE;i++) { int x=tx*TILE-HALO+i;
            if (x>=0 && x<world.width() && !columns.ready(x)) return false;
        }
        return true;
    }
    private boolean valid(Tile tile, int tx, int ty) {
        for (int i=0;i<SIDE;i++) { int x=tx*TILE-HALO+i;
            if (x>=0 && x<world.width()) {
                if (tile.kind==DIFFUSE) {
                    long revision=world.columnRevision(x);
                    if (tile.versions[i]!=revision) {
                        if (!columns.ready(x) || tile.sources[i]!=columns.firstOpaque(x)) return false;
                        int origin=ty*TILE-HALO, from=Math.max(0,origin), to=Math.min(world.height(),origin+SIDE);
                        if (to-from > VALIDATION_BUDGET-validationReads) return false;
                        long mask=0;
                        for(int y=from;y<to;y++) {
                            validationReads++;
                            if(ShadowMask.opaque(world.get(x,y))) mask|=1L<<(y-origin);
                        }
                        if (mask!=tile.opacity[i]) return false;
                        tile.versions[i]=revision;
                    }
                }
                else if (!columns.ready(x) || tile.sources[i]!=columns.firstOpaque(x)) return false;
            }
        }
        return true;
    }
    private int classify(int tx,int ty) {
        int bottom=Math.min(world.height(),ty*TILE+TILE)-1;
        boolean full=true;
        for (int x=tx*TILE;x<Math.min(world.width(),tx*TILE+TILE);x++)
            if (columns.firstOpaque(x)<bottom) { full=false; break; }
        if (full) return FULL;
        int top=Math.max(0,ty*TILE-HALO);
        for (int x=Math.max(0,tx*TILE-HALO);x<Math.min(world.width(),tx*TILE+TILE+HALO);x++)
            if (columns.firstOpaque(x)>=top) return DIFFUSE;
        return DARK;
    }
    private void fill(Tile tile,int tx,int kind) {
        for(int i=0;i<SIDE;i++) { int x=tx*TILE-HALO+i;
            tile.sources[i]=x>=0 && x<world.width()?columns.firstOpaque(x):0;
        }
        java.util.Arrays.fill(tile.light,(byte)(kind==FULL?255:0));
        tile.kind=kind; tile.ready=true;
    }
    private void calculate(Tile tile, int tx, int ty) {
        int ox=tx*TILE-HALO, oy=ty*TILE-HALO;
        for (int i=0;i<SIDE;i++) { int x=ox+i;
            tile.versions[i]=x>=0 && x<world.width()?world.columnRevision(x):0;
            tile.sources[i]=x>=0 && x<world.width()?columns.firstOpaque(x):0;
            tile.opacity[i]=0;
        }
        for (int y=0;y<SIDE;y++) for (int x=0;x<SIDE;x++) {
            int wx=ox+x, wy=oy+y, value=0;
            if (wx>=0 && wx<world.width() && wy>=0 && wy<world.height()) {
                boolean opaque=ShadowMask.opaque(world.get(wx,wy));
                if (opaque) tile.opacity[x]|=1L<<y;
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
        tile.kind=DIFFUSE; tile.ready=true;
    }
    public byte[] pixels() { return pixels; }
    public int left() { return left; } public int top() { return top; }
    public int width() { return width; } public int height() { return height; }
    public int ready() { return ready; } public int tileCount() { return tileCount; }
    public int calculations() { return calculations; } public long nanos() { return nanos; }
    public int fastCalculations() { return fastCalculations; }
    public int validationReads() { return validationReads; }
    public int cachedTileCount() { return tiles.size(); }
    public SkyLightColumns columns() { return columns; }
}
