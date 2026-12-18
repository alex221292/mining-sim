package miningsim.render;

import java.util.Arrays;
import miningsim.world.Material;
import miningsim.world.World;

/** Owner-thread visual connectivity to the top boundary, independent of camera and geology. */
public final class ExteriorConnectivity {
    public static final int MAX_CELLS = 4_194_304, SCAN_BUDGET = 131_072, WORK_BUDGET = 65_536;
    private static final byte OPEN=0, ROCK=1, GRANULAR=2, OTHER=3;
    private static final int SCANNING=0, CLEARING=1, FLOOD=2, SEEDING=3, SURFACE=4, READY=5;
    private World world;
    private byte[] forms = new byte[0], state = new byte[0];
    private int[] queue = new int[0];
    private long[] revisions = new long[0];
    private int width, height, count, blockSize, phase=SCANNING;
    private int scanCursor, activeColumn=-1, scanY, checkedColumns, clearCursor, seedCursor, head, tail;
    private long activeRevision;
    private boolean changed, snapshotCurrent;
    private int scanReads, work;
    private long nanos;

    public void prepare(World current, int requestedBlockSize) {
        long start=System.nanoTime();
        if (requestedBlockSize!=4 && requestedBlockSize!=8) throw new IllegalArgumentException("Invalid block size");
        if (!current.columnRevisionsAvailable()) throw new IllegalStateException("Connectivity column tracking unavailable");
        int size=Math.multiplyExact(current.width(),current.height());
        if (size>MAX_CELLS) throw new IllegalStateException("Connectivity world limit exceeded");
        if (world!=current) {
            byte[] nextForms, nextState; int[] nextQueue; long[] nextRevisions;
            try {
                nextForms=new byte[size]; nextState=new byte[size]; nextQueue=new int[size];
                nextRevisions=new long[current.width()];
            } catch (OutOfMemoryError failure) {
                throw new IllegalStateException("Connectivity allocation failed",failure);
            }
            Arrays.fill(nextRevisions,-1);
            world=current; width=current.width(); height=current.height(); count=size;
            forms=nextForms; state=nextState; queue=nextQueue; revisions=nextRevisions;
            scanCursor=0; activeColumn=-1; scanY=0; phase=SCANNING; changed=true;
            blockSize=requestedBlockSize; snapshotCurrent=false;
        } else if (blockSize!=requestedBlockSize) {
            blockSize=requestedBlockSize; changed=true;
        }
        scanReads=work=0;
        int inspected=0;
        while (scanReads<SCAN_BUDGET && inspected<width) {
            if (activeColumn<0) {
                int x=scanCursor;
                scanCursor=(scanCursor+1)%width; inspected++;
                if (revisions[x]==world.columnRevision(x)) continue;
                activeColumn=x; scanY=0; activeRevision=world.columnRevision(x);
            }
            int x=activeColumn;
            if (world.columnRevision(x)!=activeRevision) {
                activeRevision=world.columnRevision(x); scanY=0;
            }
            while (scanY<height && scanReads<SCAN_BUDGET) {
                int i=scanY*width+x; byte next=form(world.get(x,scanY));
                if (forms[i]!=next) { forms[i]=next; changed=true; }
                scanY++; scanReads++;
            }
            if (scanY==height) { revisions[x]=activeRevision; activeColumn=-1; }
        }
        checkedColumns=0;
        for(int x=0;x<width;x++) if(revisions[x]==world.columnRevision(x)) checkedColumns++;
        snapshotCurrent=activeColumn<0 && checkedColumns==width;
        if (!snapshotCurrent) { nanos=System.nanoTime()-start; return; }
        if (changed) {
            changed=false; phase=CLEARING; clearCursor=0; head=tail=0;
        }
        while (work<WORK_BUDGET) {
            if (phase==CLEARING) {
                int n=Math.min(count-clearCursor,WORK_BUDGET-work);
                Arrays.fill(state,clearCursor,clearCursor+n,(byte)0); clearCursor+=n; work+=n;
                if (clearCursor==count) {
                    head=tail=0;
                    for(int x=0;x<width;x++) if(forms[x]==OPEN) { state[x]=1; queue[tail++]=x; }
                    phase=FLOOD;
                }
            } else if (phase==FLOOD) {
                if (head==tail) { phase=SEEDING; seedCursor=0; head=tail=0; continue; }
                int i=queue[head++]; work++;
                int x=i%width, y=i/width;
                if(x>0) flood(i-1); if(x+1<width) flood(i+1);
                if(y>0) flood(i-width); if(y+1<height) flood(i+width);
            } else if (phase==SEEDING) {
                if (seedCursor==count) { phase=SURFACE; head=0; continue; }
                int i=seedCursor++; work++;
                if (state[i]==1) {
                    int x=i%width, y=i/width;
                    if(x>0) seed(i-1); if(x+1<width) seed(i+1);
                    if(y>0) seed(i-width); if(y+1<height) seed(i+width);
                }
            } else if (phase==SURFACE) {
                if (head==tail) { phase=READY; continue; }
                int i=queue[head++]; work++;
                int x=i%width, y=i/width;
                if(x>0) surface(i,i-1); if(x+1<width) surface(i,i+1);
                if(y>0) surface(i,i-width); if(y+1<height) surface(i,i+width);
            } else break;
        }
        nanos=System.nanoTime()-start;
    }
    private static byte form(Material m) {
        if (!ShadowMask.opaque(m)) return OPEN;
        if (m.isFixedRock()) return ROCK;
        return m.category()==Material.Category.GRANULAR ? GRANULAR : OTHER;
    }
    private void flood(int i) {
        if(forms[i]==OPEN && state[i]==0) { state[i]=1; queue[tail++]=i; }
    }
    private void seed(int i) {
        if(forms[i]!=OPEN && state[i]==0) { state[i]=2; queue[tail++]=i; }
    }
    private void surface(int from,int to) {
        int depth=Byte.toUnsignedInt(state[from])-2;
        int limit=forms[from]==ROCK?blockSize:forms[from]==GRANULAR?4:1;
        if (depth+1>=limit || forms[to]!=forms[from] || state[to]!=0) return;
        state[to]=(byte)(depth+3); queue[tail++]=to;
    }
    /** A nonnegative value is proven; -1 is not yet classified or the snapshot is stale. */
    public int brightness(int x,int y) {
        if (!world.contains(x,y)) throw new IndexOutOfBoundsException();
        if (!snapshotCurrent || phase==SCANNING || phase==CLEARING) return -1;
        int i=y*width+x, value=Byte.toUnsignedInt(state[i]);
        if(value==1) return 255;
        if(value>=2) {
            int limit=forms[i]==ROCK?blockSize:forms[i]==GRANULAR?4:1;
            return SurfaceReadability.intensity(value-2,limit);
        }
        return phase==READY ? 0 : -1;
    }
    public boolean ready() { return snapshotCurrent && phase==READY; }
    public boolean snapshotCurrent() { return snapshotCurrent; }
    public int scanReads() { return scanReads; }
    public int work() { return work; }
    public int checkedColumns() { return checkedColumns; }
    public long nanos() { return nanos; }
    public String status() {
        if (!snapshotCurrent) return "VERIFY";
        return switch (phase) {
            case CLEARING -> "CLEAR"; case FLOOD -> "FLOOD"; case SEEDING -> "SEED";
            case SURFACE -> "SURFACE"; case READY -> "READY"; default -> "SCAN";
        };
    }
}
