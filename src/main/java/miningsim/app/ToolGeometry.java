package miningsim.app;

/** Backend-independent discrete tool geometry. */
public final class ToolGeometry {
    private ToolGeometry() { }
    @FunctionalInterface public interface CellConsumer { void accept(int x,int y); }
    public static boolean contains(int dx,int dy,int radius) { return dx*dx+dy*dy<=radius*radius; }
    public static void cells(int cx,int cy,int radius,CellConsumer action) {
        for(int dy=-radius;dy<=radius;dy++) for(int dx=-radius;dx<=radius;dx++)
            if(contains(dx,dy,radius)) action.accept(cx+dx,cy+dy);
    }
    public static void line(int x,int y,int endX,int endY,CellConsumer action) {
        int dx=Math.abs(endX-x),dy=Math.abs(endY-y),sx=x<endX?1:-1,sy=y<endY?1:-1,error=dx-dy;
        while(true) {
            action.accept(x,y);
            if(x==endX && y==endY) return;
            int twice=2*error;
            if(twice>-dy) { error-=dy; x+=sx; }
            if(twice<dx) { error+=dx; y+=sy; }
        }
    }
}
