package miningsim.benchmark;

import java.awt.image.BufferedImage;
import miningsim.app.Camera2D;
import miningsim.generation.WorldGenerationConfig;
import miningsim.generation.WorldGenerator;
import miningsim.render.Java2DRenderer;

/** Same frozen generated world and camera, with and without its decorative profile. */
public final class WorldBackgroundBenchmark {
    public static void main(String[] args) {
        System.out.println("JVM " + System.getProperty("java.runtime.version") + "; headless, seed 12345, 800x401, viewport 800x600, zoom 2, 100 warmup + 300 measured frames; no physics");
        for(int size:new int[]{4,8}) {
            var session=WorldGenerator.generate(WorldGenerationConfig.preset(12345,size)).session();
            var camera=new Camera2D(); camera.pan(100,50);
            var image=new BufferedImage(800,600,BufferedImage.TYPE_INT_RGB); var g=image.createGraphics();
            var renderer=new Java2DRenderer(800,401);
            long[] totals=new long[2];
            for(int i=0;i<400;i++) for(int j=0;j<2;j++) {
                int mode=(i+j)%2; long start=System.nanoTime();
                renderer.render(g,session.world(),camera,800,600,mode==0?null:session.geologyProfile());
                long elapsed=System.nanoTime()-start; if(i>=100) totals[mode]+=elapsed;
            }
            g.dispose();
            System.out.printf("block %dx%d: without %.3f ms, with %.3f ms, delta %.3f ms%n",size,size,totals[0]/300e6,totals[1]/300e6,(totals[1]-totals[0])/300e6);
        }
    }
}
