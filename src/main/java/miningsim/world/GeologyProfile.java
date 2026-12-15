package miningsim.world;

/** Immutable original terrain boundaries in cell coordinates; y increases downwards.
 * Each boundary is in [0,height], surface <= stoneTop. Null means no profile.
 */
public final class GeologyProfile {
    private final int height;
    private final int[] surface, stoneTop;
    private final double[] visualStoneTop;

    public GeologyProfile(int height, int[] surface, int[] stoneTop) {
        if (height < 1 || surface == null || stoneTop == null || surface.length == 0 || surface.length != stoneTop.length)
            throw new IllegalArgumentException("Invalid geology dimensions");
        this.height = height;
        this.surface = surface.clone();
        this.stoneTop = stoneTop.clone();
        for (int x = 0; x < surface.length; x++)
            if (this.surface[x] < 0 || this.surface[x] > this.stoneTop[x] || this.stoneTop[x] > height)
                throw new IllegalArgumentException("Invalid geology boundaries");
        // A downward-only 1:2 slope envelope rounds block-width steps in linear work.
        // Cap the displacement at 16 cells so steep cliffs cannot hide deep rock indefinitely.
        visualStoneTop = new double[surface.length];
        for (int x=0;x<surface.length;x++) visualStoneTop[x]=this.stoneTop[x];
        for (int x=1;x<surface.length;x++) visualStoneTop[x]=Math.max(visualStoneTop[x],visualStoneTop[x-1]-0.5);
        for (int x=surface.length-2;x>=0;x--) visualStoneTop[x]=Math.max(visualStoneTop[x],visualStoneTop[x+1]-0.5);
        for (int x=0;x<surface.length;x++) visualStoneTop[x]=Math.min(visualStoneTop[x],this.stoneTop[x]+16.0);
    }
    public int width() { return surface.length; }
    public int height() { return height; }
    public int surface(int x) { return surface[x]; }
    public int stoneTop(int x) { return stoneTop[x]; }
    /** Derived visual boundary, in cells, never above the original rock boundary. */
    public double visualStoneTop(int x) { return visualStoneTop[x]; }
    /** Rock opacity in [0,1], with a downward-only eight-cell smooth transition. */
    public double rockOpacity(int x, double y) {
        double t = Math.max(0, Math.min(1, (y - visualStoneTop[x]) / 8.0));
        return t * t * (3 - 2 * t);
    }
}
