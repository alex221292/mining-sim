package miningsim.render;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import miningsim.world.Material;
import miningsim.world.World;

/** Local, world-aligned visual sky. No field or queue is proportional to world area. */
public final class LocalSky {
    public static final int TILE=16, RANGE=32, HALO=40, SIDE=TILE+2*HALO;
    public static final int MAX_TILES=2048, MAX_CACHE=4096, VALIDATION_BUDGET=65_536;
    public static final int FAST_BUDGET=128;
    public static final int SURFACE_MARGIN=8;
    public static final int SURFACE_READ_BUDGET=4*MAX_TILES*TILE*TILE+32*(4096+MAX_TILES*TILE);
    public static final int RETAIN_READ_BUDGET=MAX_TILES*TILE*TILE*8;
    private static final int[] DX={1,-1,0,0}, DY={0,0,1,-1}, HORIZONTAL={-1,1};
    public static final long TRANSITION_NANOS=300_000_000L, COALESCE_NANOS=100_000_000L;
    private static final class Tile {
        final byte[] light=new byte[TILE*TILE];
        final byte[] witness=new byte[TILE*TILE];
        long solvedAfter=-1;
        final long[] revisions=new long[SIDE], low=new long[SIDE], high=new long[SIDE];
        final long[] rockLow=new long[SIDE], rockHigh=new long[SIDE], granularLow=new long[SIDE], granularHigh=new long[SIDE];
        final int[] sources=new int[SIDE];
        boolean ready;
        int blockSize, kind;
        float[] shown;
        byte[] target;
        long shownAt;
    }
    private final Map<Long,Tile> tiles=new LinkedHashMap<>(256,.75f,true);
    private final ArrayDeque<Tile> free=new ArrayDeque<>();
    private final byte[] light=new byte[SIDE*SIDE], forms=new byte[SIDE*SIDE];
    private final int[] queue=new int[SIDE*SIDE];
    private byte[] directSurface=new byte[0];
    private World world;
    private DirectSkyProof columns;
    private long[] formRevision=new long[0];
    private long journalCursor;
    private long unsafeEdit;
    private int retainedReads;
    private long nanos;
    private long dependencyNanos, solverNanos, surfaceNanos, packingNanos, presentationNanos;
    private int invalidations, validationDeferrals, generalSolves;
    private boolean coalescing;
    private long coalesceStart;
    private int ready, count, calculations, validationReads, surfaceReads, cursor, prefetchCursor, validationCursor;

    private static long key(int x,int y) { return ((long)y<<32)|(x&0xffffffffL); }

    /** Uses already refreshed direct-sky proof and a world-cell-aligned luminance/readiness buffer. */
    public void prepare(World current, DirectSkyProof proof, int left, int top, int width, int height,
                        byte[] pixels, int blockSize) {
        long start=System.nanoTime();
        invalidations=validationDeferrals=generalSolves=0;
        java.util.Objects.requireNonNull(current,"world");
        java.util.Objects.requireNonNull(proof,"proof");
        java.util.Objects.requireNonNull(pixels,"pixels");
        if(blockSize!=4 && blockSize!=8) throw new IllegalArgumentException("Invalid block size");
        if(left<0 || top<0 || width<0 || height<0 || left>current.width()-width || top>current.height()-height
                || (long)width*height*2>pixels.length) throw new IllegalArgumentException("Invalid light buffer or rectangle");
        if(width==0 || height==0) { ready=count=calculations=validationReads=surfaceReads=0; nanos=System.nanoTime()-start; return; }
        if(world!=current) {
            world=current; tiles.clear(); free.clear(); cursor=0; prefetchCursor=0; validationCursor=0;
            coalescing=false;
            formRevision=new long[current.width()];
            journalCursor=current.materialJournalSequence();
            unsafeEdit=journalCursor;
        }
        long end=current.materialJournalSequence();
        if(end<0 || journalCursor<0) throw new IllegalStateException("Material journal unavailable");
        boolean resetPresentation=false;
        if(!current.materialJournalAvailableAfter(journalCursor)) {
            java.util.Arrays.fill(formRevision,end); journalCursor=end;
            unsafeEdit=end;
            resetPresentation=true;
        } else while(journalCursor<end) {
            long entry=current.materialJournalEntry(++journalCursor);
            if(entry==World.MATERIAL_JOURNAL_RESET) { java.util.Arrays.fill(formRevision,journalCursor); unsafeEdit=journalCursor; resetPresentation=true; continue; }
            Material before=Material.fromId(World.materialJournalPrevious(entry));
            Material after=Material.fromId(World.materialJournalNext(entry));
            if(form(before)!=form(after)) {
                formRevision[World.materialJournalCell(entry)%current.width()]=journalCursor;
                if(ShadowMask.opaque(after)) unsafeEdit=journalCursor;
            }
        }
        if(resetPresentation) resetPresentation();
        columns=proof;
        int right=left+width, bottom=top+height;
        int tx0=left/TILE, ty0=top/TILE, tx1=(right+TILE-1)/TILE, ty1=(bottom+TILE-1)/TILE;
        int nx=tx1-tx0;
        count=Math.multiplyExact(nx,ty1-ty0);
        if(count>MAX_TILES) throw new IllegalStateException("Sky tile limit exceeded");
        int cx0=Math.max(0,tx0-1),cy0=Math.max(0,ty0-1);
        int cx1=Math.min((world.width()+TILE-1)/TILE,tx1+1);
        int cy1=Math.min((world.height()+TILE-1)/TILE,ty1+1);
        if((long)(cx1-cx0)*(cy1-cy0)>MAX_CACHE) { cx0=tx0; cy0=ty0; cx1=tx1; cy1=ty1; }
        int cnx=cx1-cx0, cacheCount=(cx1-cx0)*(cy1-cy0);
        int missing=0;
        for(int i=0;i<cacheCount;i++) if(!tiles.containsKey(key(cx0+i%cnx,cy0+i/cnx))) missing++;
        int remove=Math.max(0,tiles.size()+missing-MAX_CACHE);
        for(Iterator<Map.Entry<Long,Tile>> it=tiles.entrySet().iterator();remove>0 && it.hasNext();) {
            var e=it.next(); long k=e.getKey(); int x=(int)k,y=(int)(k>>>32);
            if(x<cx0 || x>=cx1 || y<cy0 || y>=cy1) {
                Tile t=e.getValue(); t.ready=false; t.solvedAfter=-1; t.shown=null; t.target=null; free.addLast(t); it.remove(); remove--;
            }
        }
        if(remove!=0) throw new IllegalStateException("Sky cache exhausted");
        validationReads=0;
        if(count>0) {
            validationCursor%=count;
            for(int n=0;n<count;n++) {
                int i=(validationCursor+n)%count;
                validateOrAllocate(tx0+i%nx,ty0+i/nx,blockSize);
            }
            validationCursor=(validationCursor+1)%count;
        }
        for(int i=0;i<cacheCount;i++) {
            int tx=cx0+i%cnx,ty=cy0+i/cnx;
            if(tx>=tx0 && tx<tx1 && ty>=ty0 && ty<ty1) continue;
            validateOrAllocate(tx,ty,blockSize);
        }
        calculations=0;
        long phase=System.nanoTime(); dependencyNanos=phase-start;
        int fast=0,slow=0;
        if(count>0) {
            cursor%=count; int next=cursor;
            for(int n=0;n<count;n++) {
                int i=(cursor+n)%count,tx=tx0+i%nx,ty=ty0+i/nx;
                Tile t=tiles.get(key(tx,ty));
                if(t.ready || !sourcesReady(tx)) continue;
                int kind=classify(tx,ty);
                if(kind==0) { if(slow!=0) continue; calculate(t,tx,ty,blockSize); slow++; }
                else { if(fast==FAST_BUDGET) continue; fill(t,tx,ty,kind,blockSize); fast++; }
                calculations++; next=(i+1)%count;
                if(fast==FAST_BUDGET && slow==1) break;
            }
            cursor=next;
        }
        boolean visibleReady=true;
        for(int i=0;i<count;i++) if(!tiles.get(key(tx0+i%nx,ty0+i/nx)).ready) { visibleReady=false; break; }
        if(visibleReady && cacheCount>0) {
            prefetchCursor%=cacheCount; int next=prefetchCursor;
            for(int n=0;n<cacheCount;n++) {
                int i=(prefetchCursor+n)%cacheCount,tx=cx0+i%cnx,ty=cy0+i/cnx;
                Tile t=tiles.get(key(tx,ty));
                if(t.ready || !sourcesReady(tx)) continue;
                int kind=classify(tx,ty);
                if(kind==0) { if(slow!=0) continue; calculate(t,tx,ty,blockSize); slow++; }
                else { if(fast==FAST_BUDGET) continue; fill(t,tx,ty,kind,blockSize); fast++; }
                calculations++; next=(i+1)%cacheCount;
                if(fast==FAST_BUDGET && slow==1) break;
            }
            prefetchCursor=next;
        }
        ready=0;
        retainedReads=0;
        generalSolves=slow;
        solverNanos=System.nanoTime()-phase; phase=System.nanoTime();
        int outputCells=Math.multiplyExact(width,height);
        if(directSurface.length<outputCells) directSurface=new byte[outputCells];
        java.util.Arrays.fill(directSurface,0,outputCells,(byte)0);
        for(int ty=ty0;ty<ty1;ty++) for(int tx=tx0;tx<tx1;tx++) {
            Tile t=tiles.get(key(tx,ty)); if(t.ready) ready++;
            // Since this solution only openings (or same-form changes) occurred. A ready
            // current prefix cannot have shrunk, and every old transparent path survives.
            boolean retain=!t.ready && t.kind==0 && t.blockSize==blockSize && t.solvedAfter>=unsafeEdit
                    && columns instanceof SkyLightColumns && sourcesReady(tx);
            for(int y=Math.max(top,ty*TILE);y<Math.min(bottom,(ty+1)*TILE);y++)
                for(int x=Math.max(left,tx*TILE);x<Math.min(right,(tx+1)*TILE);x++) {
                    int i=((y-top)*width+x-left)*2;
                    int sample=(y%TILE)*TILE+x%TILE;
                    int value=t.ready?Byte.toUnsignedInt(t.light[sample]):0;
                    if(retain && t.light[sample]!=0 && witnessSurvives(t,sample,x,y)) {
                        value=Byte.toUnsignedInt(t.light[sample]);
                        directSurface[i/2]=(byte)value; // Proven floor, not exact tile readiness.
                    }
                    boolean direct=columns.ready(x) && y<columns.firstOpaque(x);
                    pixels[i]=(byte)(direct?255:value);
                    pixels[i+1]=(byte)(t.ready || direct?255:0);
                }
        }
        // Four bounded line sweeps use only proven direct air; they never seed the diffuse solver.
        packingNanos=System.nanoTime()-phase; phase=System.nanoTime();
        surfaceReads=0;
        int x0=Math.max(0,left-SURFACE_MARGIN), x1=Math.min(world.width(),right+SURFACE_MARGIN);
        int y0=Math.max(0,top-SURFACE_MARGIN), y1=Math.min(world.height(),bottom+SURFACE_MARGIN);
        int sweepReads=2*height*(x1-x0)+2*width*(y1-y0);
        if(columns instanceof SkyLightColumns && sparseReadBound(x0,x1,left,right,top,bottom,blockSize)<=sweepReads) {
            sparseSurface(x0,x1,left,top,width,height,blockSize,pixels);
        } else {
            for(int y=top;y<bottom;y++) {
                surfaceSweep(x0,y,1,0,x1-x0,left,top,width,height,blockSize,pixels,false);
                surfaceSweep(x1-1,y,-1,0,x1-x0,left,top,width,height,blockSize,pixels,false);
            }
            for(int x=left;x<right;x++) {
                boolean skyFace=y0==0 && columns.ready(x) && columns.firstOpaque(x)==0;
                surfaceSweep(x,y0,0,1,y1-y0,left,top,width,height,blockSize,pixels,skyFace);
                surfaceSweep(x,y1-1,0,-1,y1-y0,left,top,width,height,blockSize,pixels,false);
            }
        }
        nanos=System.nanoTime()-start;
        surfaceNanos=System.nanoTime()-phase;
    }

    private int sparseReadBound(int x0,int x1,int left,int right,int top,int bottom,int depth) {
        int starts=right-left; // At most one vertical run per visible column.
        for(int x=x0;x<x1;x++) {
            if(!columns.ready(x)) continue;
            int end=Math.min(bottom,columns.firstOpaque(x));
            for(int dx:HORIZONTAL) {
                int next=x+dx;
                if(next<x0 || next>=x1 || (dx<0?next<left:next>=right)) continue;
                int from=columns.ready(next)?Math.max(top,columns.firstOpaque(next)):top;
                starts+=Math.max(0,end-from);
            }
        }
        return starts*depth;
    }
    private boolean witnessSurvives(Tile tile,int sample,int x,int y) {
        int word=Byte.toUnsignedInt(tile.witness[sample]);
        // Old air remains air after removals. For a solid, verify the winning old surface ray.
        if(word==0) return true;
        int dir=(word>>3)&3, steps=(word&7)+1, expected=word>>5;
        for(int k=0;k<steps;k++,x+=DX[dir],y+=DY[dir]) {
            if(formRevision[x]<=tile.solvedAfter) continue;
            retainedReads++;
            if(form(world.get(x,y))!=expected) return false;
        }
        return true;
    }

    /** A known prefix is entirely transparent. Only its end and row edges can touch solid. */
    private void sparseSurface(int x0,int x1,int left,int top,int width,int height,int blockSize,byte[] pixels) {
        int right=left+width,bottom=top+height;
        for(int x=x0;x<x1;x++) {
            if(!columns.ready(x)) continue;
            int first=columns.firstOpaque(x);
            if(x>=left && x<right && first<Math.min(bottom,world.height()) && first+blockSize>top)
                surfaceRun(x,first,0,1,left,top,width,height,blockSize,pixels);
            for(int dx:HORIZONTAL) {
                int next=x+dx;
                if(next<x0 || next>=x1 || (dx<0?next<left:next>=right)) continue;
                int from=columns.ready(next)?Math.max(top,columns.firstOpaque(next)):top;
                for(int y=from;y<Math.min(bottom,first);y++)
                    surfaceRun(next,y,dx,0,left,top,width,height,blockSize,pixels);
            }
        }
    }

    private void surfaceRun(int x,int y,int dx,int dy,int left,int top,int width,int height,int blockSize,byte[] pixels) {
        Material material=world.get(x,y); surfaceReads++;
        if(!ShadowMask.opaque(material)) return;
        int depth=SurfaceReadability.depth(material,blockSize);
        for(int d=0;d<depth;d++,x+=dx,y+=dy) {
            if(!world.contains(x,y) || (dx>0 && x>=left+width) || (dx<0 && x<left) || y>=top+height) break;
            if(d>0) {
                surfaceReads++;
                if(!SurfaceReadability.sameForm(material,world.get(x,y))) break;
            }
            if(x>=left && x<left+width && y>=top) mergeSurface((y-top)*width+x-left,SurfaceReadability.intensity(d,depth),pixels);
        }
    }

    private void mergeSurface(int cell,int floor,byte[] pixels) {
        int i=cell*2;
        if(Byte.toUnsignedInt(directSurface[cell])<floor) directSurface[cell]=(byte)floor;
        if(Byte.toUnsignedInt(pixels[i])<floor) pixels[i]=(byte)floor;
        pixels[i+1]=(byte)255;
    }
    private void surfaceSweep(int x,int y,int dx,int dy,int length,int left,int top,int width,int height,
                              int blockSize,byte[] pixels,boolean exposed) {
        byte previous=1; int run=0;
        for(int n=0;n<length;n++,x+=dx,y+=dy) {
            Material material=world.get(x,y); surfaceReads++;
            byte current=form(material);
            if(current==1) {
                exposed=columns.ready(x) && y<columns.firstOpaque(x);
                run=0;
            } else {
                if(current==previous) run++;
                else { exposed=previous==1 && exposed; run=1; }
                int depth=SurfaceReadability.depth(material,blockSize);
                if(exposed && run<=depth && x>=left && x<left+width && y>=top && y<top+height) {
                    mergeSurface((y-top)*width+x-left,SurfaceReadability.intensity(run-1,depth),pixels);
                }
            }
            previous=current;
        }
    }
    private void validateOrAllocate(int tx,int ty,int blockSize) {
        long k=key(tx,ty); Tile t=tiles.get(k);
        if(t==null) {
            t=free.pollFirst();
            if(t==null) try { t=new Tile(); } catch(OutOfMemoryError failure) { throw new IllegalStateException("Sky tile allocation failed",failure); }
            tiles.put(k,t);
        }
        if(t.ready && (t.blockSize!=blockSize || !valid(t,tx,ty))) { t.ready=false; invalidations++; }
    }
    /** Presentation only. Proven pixels stay unchanged and never use this state as a source. */
    void present(int left,int top,int width,int height,byte[] proven,byte[] output,long now) {
        long start=System.nanoTime();
        int right=left+width,bottom=top+height;
        boolean freeze=false;
        if(ready<count) {
            if(!coalescing) { coalescing=true; coalesceStart=now; freeze=true; }
        } else coalescing=false;
        long elapsed=now-coalesceStart;
        if(coalescing && elapsed<0) { coalesceStart=now; elapsed=0; }
        boolean publish=!coalescing || elapsed>=COALESCE_NANOS;
        int tx0=left/TILE,ty0=top/TILE,tx1=(right+TILE-1)/TILE,ty1=(bottom+TILE-1)/TILE;
        for(int ty=ty0;ty<ty1;ty++) for(int tx=tx0;tx<tx1;tx++) {
            Tile tile=tiles.get(key(tx,ty));
            if(tile.shown==null) {
                tile.shown=new float[TILE*TILE]; java.util.Arrays.fill(tile.shown,Float.NaN);
                tile.target=new byte[TILE*TILE]; tile.shownAt=now;
            }
            long delta=now-tile.shownAt;
            if(delta<0) delta=0;
            if(delta>TRANSITION_NANOS) delta=TRANSITION_NANOS;
            float step=(float)(255.0*delta/TRANSITION_NANOS);
            for(int j=0;j<TILE*TILE;j++) {
                int x=tx*TILE+j%TILE,y=ty*TILE+j/TILE;
                boolean inside=x>=left && x<right && y>=top && y<bottom;
                int cell=inside?(y-top)*width+x-left:0;
                int floor=inside?Byte.toUnsignedInt(directSurface[cell]):0;
                float current=tile.shown[j];
                if(Float.isNaN(current)) {
                    if(!inside) continue;
                    tile.shown[j]=Byte.toUnsignedInt(proven[2*cell]);
                    tile.target[j]=proven[2*cell];
                } else {
                    int target=Math.max(floor,Byte.toUnsignedInt(tile.target[j]));
                    // A newly proven floor starts its transition after this frame, but an
                    // established one must not take even one step down toward an obsolete target.
                    if(current>=floor) tile.shown[j]=current<target?Math.min(target,current+step):Math.max(target,current-step);
                    else {
                        int previous=Byte.toUnsignedInt(tile.target[j]);
                        tile.shown[j]=current<previous?Math.min(previous,current+step):Math.max(previous,current-step);
                    }
                    if(freeze) tile.target[j]=(byte)Math.round(tile.shown[j]);
                    if(inside && publish) tile.target[j]=proven[2*cell];
                    if(Byte.toUnsignedInt(tile.target[j])<floor) tile.target[j]=(byte)floor;
                }
                if(inside) {
                    int i=2*cell;
                    output[i]=(byte)Math.round(tile.shown[j]);
                    output[i+1]=proven[i+1];
                }
            }
            tile.shownAt=now;
        }
        presentationNanos=System.nanoTime()-start;
    }
    /** Discard visual history on loss of session/proof or lighting disable. */
    void resetPresentation() {
        for(Tile tile:tiles.values()) { tile.shown=null; tile.target=null; }
        for(Tile tile:free) { tile.shown=null; tile.target=null; }
        coalescing=false;
    }
    private boolean sourcesReady(int tx) {
        for(int x=Math.max(0,tx*TILE-HALO);x<Math.min(world.width(),tx*TILE+TILE+HALO);x++)
            if(!columns.ready(x)) return false;
        return true;
    }
    private boolean valid(Tile t,int tx,int ty) {
        int ox=tx*TILE-HALO,oy=ty*TILE-HALO;
        int from=Math.max(0,oy),to=Math.min(world.height(),oy+SIDE);
        for(int i=0;i<SIDE;i++) {
            int x=ox+i; if(x<0 || x>=world.width()) continue;
            if(!columns.ready(x)) return false;
            int first=columns.firstOpaque(x);
            if(Math.max(from,Math.min(to,first))!=Math.max(from,Math.min(to,t.sources[i]))) return false;
            t.sources[i]=first;
            if(t.kind!=0) continue;
            long rev=formRevision[x];
            if(rev==t.revisions[i]) continue;
            if(to-from>VALIDATION_BUDGET-validationReads) { validationDeferrals++; return false; }
            long low=0,high=0,rockLow=0,rockHigh=0,granularLow=0,granularHigh=0;
            for(int y=from;y<to;y++) {
                validationReads++;
                Material m=world.get(x,y);
                if(ShadowMask.opaque(m)) {
                    int bit=y-oy; long mask=1L<<(bit%64);
                    if(bit<64) { low|=mask; if(m.isFixedRock()) rockLow|=mask; if(m.category()==Material.Category.GRANULAR) granularLow|=mask; }
                    else { high|=mask; if(m.isFixedRock()) rockHigh|=mask; if(m.category()==Material.Category.GRANULAR) granularHigh|=mask; }
                }
            }
            if(low!=t.low[i] || high!=t.high[i] || rockLow!=t.rockLow[i] || rockHigh!=t.rockHigh[i]
                    || granularLow!=t.granularLow[i] || granularHigh!=t.granularHigh[i]) return false;
            t.revisions[i]=rev;
        }
        return true;
    }
    private int classify(int tx,int ty) {
        int bottom=Math.min(world.height(),ty*TILE+TILE)-1; boolean full=true;
        for(int x=tx*TILE;x<Math.min(world.width(),tx*TILE+TILE);x++)
            if(columns.firstOpaque(x)<=bottom) { full=false; break; }
        if(full) return 1;
        int top=Math.max(0,ty*TILE-HALO);
        for(int x=Math.max(0,tx*TILE-HALO);x<Math.min(world.width(),tx*TILE+TILE+HALO);x++)
            if(columns.firstOpaque(x)>top || top==0 && columns.firstOpaque(x)==0) return 0;
        return 2;
    }
    private void snapshot(Tile t,int tx,int ty) {
        int ox=tx*TILE-HALO,oy=ty*TILE-HALO;
        for(int i=0;i<SIDE;i++) {
            int x=ox+i; t.low[i]=t.high[i]=t.rockLow[i]=t.rockHigh[i]=t.granularLow[i]=t.granularHigh[i]=0;
            if(x<0 || x>=world.width()) { t.sources[i]=0; t.revisions[i]=0; continue; }
            t.sources[i]=columns.firstOpaque(x); t.revisions[i]=formRevision[x];
            for(int y=Math.max(0,oy);y<Math.min(world.height(),oy+SIDE);y++) {
                Material m=world.get(x,y);
                if(ShadowMask.opaque(m)) {
                    int bit=y-oy; long mask=1L<<(bit%64);
                    if(bit<64) { t.low[i]|=mask; if(m.isFixedRock()) t.rockLow[i]|=mask; if(m.category()==Material.Category.GRANULAR) t.granularLow[i]|=mask; }
                    else { t.high[i]|=mask; if(m.isFixedRock()) t.rockHigh[i]|=mask; if(m.category()==Material.Category.GRANULAR) t.granularHigh[i]|=mask; }
                }
            }
        }
    }
    private void fill(Tile t,int tx,int ty,int kind,int blockSize) {
        int ox=tx*TILE-HALO;
        for(int i=0;i<SIDE;i++) { int x=ox+i; t.sources[i]=x>=0 && x<world.width()?columns.firstOpaque(x):0; }
        java.util.Arrays.fill(t.light,(byte)(kind==1?255:0)); t.kind=kind; t.blockSize=blockSize; t.ready=true; t.solvedAfter=-1;
    }
    private void calculate(Tile t,int tx,int ty,int blockSize) {
        snapshot(t,tx,ty);
        int ox=tx*TILE-HALO,oy=ty*TILE-HALO,head=0,tail=0;
        for(int y=0;y<SIDE;y++) for(int x=0;x<SIDE;x++) {
            int wx=ox+x,wy=oy+y,i=y*SIDE+x; light[i]=0;
            if(wx<0 || wx>=world.width() || wy<0 || wy>=world.height()) {
                forms[i]=(byte)(wx>=0 && wx<world.width() && wy==-1?5:0); continue;
            }
            Material m=world.get(wx,wy);
            forms[i]=form(m);
            if(forms[i]==1 && wy<columns.firstOpaque(wx)) { light[i]=RANGE; queue[tail++]=i; }
        }
        while(head<tail) {
            int i=queue[head++],x=i%SIDE,y=i/SIDE,v=Byte.toUnsignedInt(light[i])-1;
            if(v<=0) continue;
            if(x>0) tail=spread(i-1,v,tail);
            if(x+1<SIDE) tail=spread(i+1,v,tail);
            if(y>0) tail=spread(i-SIDE,v,tail);
            if(y+1<SIDE) tail=spread(i+SIDE,v,tail);
        }
        for(int y=0;y<TILE;y++) for(int x=0;x<TILE;x++) {
            int i=(y+HALO)*SIDE+x+HALO, v=Byte.toUnsignedInt(light[i])*255/RANGE;
            int witness=0;
            if(forms[i]>=2) {
                int depth=forms[i]==2?blockSize:forms[i]==3?4:1;
                for(int dir=0;dir<4;dir++) {
                    int contribution=surface(i,DX[dir]+SIDE*DY[dir],depth);
                    if((contribution>>3)>v) {
                        v=contribution>>3;
                        witness=(forms[i]<<5)|(dir<<3)|(contribution&7);
                    }
                }
            }
            t.light[y*TILE+x]=(byte)v;
            t.witness[y*TILE+x]=(byte)witness;
        }
        t.kind=0; t.blockSize=blockSize; t.ready=true; t.solvedAfter=journalCursor;
    }
    private int spread(int i,int value,int tail) {
        if(forms[i]==1 && light[i]==0) { light[i]=(byte)value; queue[tail++]=i; }
        return tail;
    }
    private static byte form(Material m) {
        return (byte)(!ShadowMask.opaque(m)?1:m.isFixedRock()?2:m.category()==Material.Category.GRANULAR?3:4);
    }
    private int surface(int i,int step,int depth) {
        byte form=forms[i];
        for(int d=0;d<depth;d++) {
            int p=i+step*d;
            if(forms[p]!=form) return 0;
            int neighbor=p+step;
            if(forms[neighbor]==1 || forms[neighbor]==5) {
                int v=forms[neighbor]==5?255:Byte.toUnsignedInt(light[neighbor])*255/RANGE;
                return ((v*SurfaceReadability.intensity(d,depth)/255)<<3)|d;
            }
        }
        return 0;
    }
    public int ready() { return ready; }
    public int tileCount() { return count; }
    public int calculations() { return calculations; }
    public int validationReads() { return validationReads; }
    public int surfaceReads() { return surfaceReads; }
    public int cachedTileCount() { return tiles.size(); }
    public long nanos() { return nanos; }
    long dependencyNanos() { return dependencyNanos; }
    long solverNanos() { return solverNanos; }
    long surfaceNanos() { return surfaceNanos; }
    long packingNanos() { return packingNanos; }
    long presentationNanos() { return presentationNanos; }
    int invalidations() { return invalidations; }
    int validationDeferrals() { return validationDeferrals; }
    int generalSolves() { return generalSolves; }
    int retainedReads() { return retainedReads; }
}
