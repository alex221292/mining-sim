package miningsim.render;

import java.util.Arrays;

/** Ordered viewport-space GRIT rectangles and per-block operations, six integers per entry. */
public final class BlockOverlayData {
    public static final int STRIDE=6;
    private int[] data=new int[0];
    private long[] ids=new long[0];
    private long[] workIds=new long[0];
    private int[] workValues=new int[0];
    private int workCount;
    private int count, blocks;
    public void clear() { count=blocks=workCount=0; }
    public void work(long id,int amount) {
        if(workCount==workIds.length) { int n=Math.max(16,workCount*2); workIds=Arrays.copyOf(workIds,n); workValues=Arrays.copyOf(workValues,n); }
        workIds[workCount]=id; workValues[workCount++]=amount;
    }
    public void orderWork() {
        for(int i=workCount/2-1;i>=0;i--) siftWork(i,workCount);
        for(int end=workCount-1;end>0;end--) { swapWork(0,end); siftWork(0,end); }
    }
    private void siftWork(int root,int length) {
        while(root<length/2) { int child=root*2+1; if(child+1<length && workIds[child]<workIds[child+1]) child++;
            if(workIds[root]>=workIds[child]) return; swapWork(root,child); root=child; }
    }
    private void swapWork(int i,int j) { long a=workIds[i];workIds[i]=workIds[j];workIds[j]=a; int b=workValues[i];workValues[i]=workValues[j];workValues[j]=b; }
    public int workAt(long id) { int i=Arrays.binarySearch(workIds,0,workCount,id); return i<0?0:workValues[i]; }
    private void add(int x,int y,int w,int h,int style,int alpha) {
        int end=Math.multiplyExact(count+1,STRIDE);
        if(end>data.length) { data=Arrays.copyOf(data,Math.max(end,Math.max(96,data.length*2))); ids=Arrays.copyOf(ids,data.length/STRIDE); }
        int i=count++*STRIDE; data[i]=x;data[i+1]=y;data[i+2]=w;data[i+3]=h;data[i+4]=style;data[i+5]=alpha;
    }
    public void grit(int x,int y,int w,int h,int alpha) { add(x,y,w,h,-1,alpha); }
    public void block(long id,int x,int y,int size,int variant,int crack,int alpha) { add(x,y,size,size,variant|(crack<<2),alpha); ids[count-1]=id; blocks++; }
    /** Sort only block entries by stable ID; GRIT entries remain before them. */
    public void orderBlocks() {
        int base=count-blocks;
        for(int i=blocks/2-1;i>=0;i--) sift(base,i,blocks);
        for(int end=blocks-1;end>0;end--) { swap(base,base+end); sift(base,0,end); }
    }
    private void sift(int base,int root,int length) {
        while(root<length/2) {
            int child=root*2+1;
            if(child+1<length && ids[base+child]<ids[base+child+1]) child++;
            if(ids[base+root]>=ids[base+child]) return;
            swap(base+root,base+child); root=child;
        }
    }
    private void swap(int i,int j) {
        long id=ids[i]; ids[i]=ids[j]; ids[j]=id;
        for(int k=0;k<STRIDE;k++) { int a=i*STRIDE+k,b=j*STRIDE+k,v=data[a];data[a]=data[b];data[b]=v; }
    }
    public int[] data() { return data; }
    public int count() { return count; }
    public int blocks() { return blocks; }
    public int bytes() { return count*STRIDE*Integer.BYTES; }
}
