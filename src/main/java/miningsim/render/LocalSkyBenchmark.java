package miningsim.render;

import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import miningsim.app.Camera2D;
import miningsim.world.Material;
import miningsim.world.World;

/** Fixed fixtures shared by the before/after CPU runs. No GL, Swing or physics ticks. */
public final class LocalSkyBenchmark {
    static final int SHAFT=160, FLOOR=152, WALL=136;
    private static final int WARMUP=240, SAMPLES=300;

    static World cave() {
        var w=new World(384,256);
        for(int x=0;x<w.width();x++) w.set(x,48,Material.STONE);
        for(int y=110;y<=FLOOR+8;y++) for(int x=WALL;x<=184;x++)
            if(x==WALL || x==184 || y>=FLOOR) w.set(x,y,Material.STONE);
        w.set(SHAFT,48,Material.AIR);
        return w;
    }

    private static void run(String scene,int blockSize) {
        var w=scene.equals("cave-edit")?cave():new World(384,256);
        if(scene.equals("surface") || scene.equals("sand")) {
            for(int y=79;y<=89;y++) for(int x=0;x<w.width();x++) w.set(x,y,Material.SAND);
            if(scene.equals("sand")) w.set(150,78,Material.SAND);
        }
        if(scene.equals("dense")) for(int y=20;y<w.height();y++) for(int x=0;x<w.width();x++) w.set(x,y,Material.STONE);
        var camera=new Camera2D(); camera.restore(new Camera2D.View(16,16,2));
        var clock=new AtomicLong(); var f=new LightingFrame(clock::get);
        var times=new long[SAMPLES]; var parts=new long[5];
        long pending=0, tiles=0, solved=0, checked=0, scanned=0, invalid=0, exhausted=0, surface=0, general=0;
        for(int n=-WARMUP;n<SAMPLES;n++) {
            if(scene.equals("sand")) for(int x=145;x<155;x+=2) {
                if(n==-WARMUP && x!=150) w.set(x,78,Material.SAND);
                w.swapCells(x,78,x+1,78);
            }
            if(scene.equals("cave-edit") && n%20==0) w.set(WALL,128,n%40==0?Material.AIR:Material.STONE);
            clock.addAndGet(16_666_667L);
            long start=System.nanoTime();
            f.prepare(true,false,false,w,null,null,camera,704,416,blockSize);
            long elapsed=System.nanoTime()-start;
            if(n<0) continue;
            var sky=f.localSky(); times[n]=elapsed;
            parts[0]+=f.sky().preparationNanos(); parts[1]+=sky.dependencyNanos(); parts[2]+=sky.solverNanos();
            parts[3]+=sky.surfaceNanos(); parts[4]+=sky.packingNanos()+sky.presentationNanos();
            pending+=sky.tileCount()-sky.ready(); tiles+=sky.tileCount(); solved+=sky.calculations(); general+=sky.generalSolves();
            checked+=sky.validationReads(); scanned+=f.sky().reads(); invalid+=sky.invalidations();
            exhausted+=sky.validationDeferrals(); surface+=sky.surfaceReads();
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT,"%s %d: total p50/p95 %.3f/%.3f ms | means sky/deps/solve/surface/pack+transition %.3f/%.3f/%.3f/%.3f/%.3f ms | pending %.2f%% | tiles %d, total/general solves %.2f/%.2f, invalid %.2f, deferrals %.2f, proof/validation/surface reads %.0f/%.0f/%.0f per frame%n",
                scene,blockSize,times[SAMPLES/2]/1e6,times[SAMPLES*95/100]/1e6,
                parts[0]/(SAMPLES*1e6),parts[1]/(SAMPLES*1e6),parts[2]/(SAMPLES*1e6),parts[3]/(SAMPLES*1e6),parts[4]/(SAMPLES*1e6),
                pending*100.0/tiles,tiles/SAMPLES,solved/(double)SAMPLES,general/(double)SAMPLES,invalid/(double)SAMPLES,
                exhausted/(double)SAMPLES,scanned/(double)SAMPLES,checked/(double)SAMPLES,surface/(double)SAMPLES);
    }

    public static void main(String[] args) {
        System.out.printf("JDK %s | world 384x256, viewport 704x416, zoom 2, origin 16,16 | %d warm-up + %d measured frames per case%n",
                Runtime.version(),WARMUP,SAMPLES);
        for(int size:new int[]{4,8}) for(String scene:new String[]{"surface","sand","cave-edit","dense"}) run(scene,size);
        for(int size:new int[]{4,8}) recovery(size);
    }

    private static void recovery(int size) {
        var w=cave(); var camera=new Camera2D(); camera.restore(new Camera2D.View(16,16,2));
        var clock=new AtomicLong(); var f=new LightingFrame(clock::get);
        int frames=0;
        for(String edit:new String[]{"warm-up","excavate","close","reopen"}) {
            switch(edit) {
                case "excavate" -> w.set(WALL,128,Material.AIR);
                case "close" -> w.set(SHAFT,48,Material.STONE);
                case "reopen" -> w.set(SHAFT,48,Material.AIR);
            }
            int readyAt=0, settledAt=0, invalidated=0;
            for(int n=1;n<=240;n++) {
                clock.set(++frames*16_666_667L);
                f.prepare(true,false,false,w,null,null,camera,704,416,size);
                var sky=f.localSky(); if(n==1) invalidated=sky.invalidations();
                if(sky.ready()!=sky.tileCount()) continue;
                if(readyAt==0) readyAt=n;
                int end=f.width()*f.diffuse().height()*2;
                if(Arrays.equals(f.columns(),0,end,f.displayColumns(),0,end)) { settledAt=n; break; }
            }
            System.out.printf("recovery %d %s: invalidated %d (including prefetch), ready/settled %d/%d frames (0=not reached)%n",
                    size,edit,invalidated,readyAt,settledAt);
        }
    }
}
