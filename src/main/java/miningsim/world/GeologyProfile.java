package miningsim.world;

/** Immutable original terrain boundaries in cell coordinates; y increases downwards.
 * Each boundary is in [0,height], surface <= stoneTop. Null means no profile.
 */
public final class GeologyProfile {
    private final int height;
    private final int[] surface, stoneTop;

    public GeologyProfile(int height, int[] surface, int[] stoneTop) {
        if (height < 1 || surface == null || stoneTop == null || surface.length == 0 || surface.length != stoneTop.length)
            throw new IllegalArgumentException("Invalid geology dimensions");
        this.height = height;
        this.surface = surface.clone();
        this.stoneTop = stoneTop.clone();
        for (int x = 0; x < surface.length; x++)
            if (this.surface[x] < 0 || this.surface[x] > this.stoneTop[x] || this.stoneTop[x] > height)
                throw new IllegalArgumentException("Invalid geology boundaries");
    }
    public int width() { return surface.length; }
    public int height() { return height; }
    public int surface(int x) { return surface[x]; }
    public int stoneTop(int x) { return stoneTop[x]; }
    /** Rock opacity in [0,1], with a downward-only eight-cell smooth transition. */
    public double rockOpacity(int x, double y) {
        double t = Math.max(0, Math.min(1, (y - stoneTop[x]) / 8.0));
        return t * t * (3 - 2 * t);
    }
}
