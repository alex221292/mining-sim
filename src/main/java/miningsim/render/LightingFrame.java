package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.player.PlayerSnapshot;
import miningsim.world.GeologyProfile;
import miningsim.world.World;

/** Reused native-renderer input; sky pixels encode luminance and readiness. */
public final class LightingFrame {
    private byte[] columns = new byte[0];
    private byte[] displayColumns = new byte[0];
    private final java.util.function.LongSupplier clock;
    private int left, width, worldWidth, worldHeight;
    private boolean enabled, hasProfile;
    private ExperimentalLighting.Source source;
    private final ShadowMask shadows = new ShadowMask();
    private final DiffuseSky diffuse = new DiffuseSky();
    private final LocalSky localSky = new LocalSky();
    private boolean sandbox;
    public LightingFrame() { this(System::nanoTime); }
    public LightingFrame(java.util.function.LongSupplier clock) { this.clock=java.util.Objects.requireNonNull(clock); }

    public void prepare(boolean enabled, World world, GeologyProfile profile, PlayerSnapshot player,
                        Camera2D camera, int viewportWidth, int viewportHeight) {
        prepare(enabled, false, world, profile, player, camera, viewportWidth, viewportHeight);
    }
    public void prepare(boolean enabled, boolean shadowsEnabled, World world, GeologyProfile profile, PlayerSnapshot player,
                         Camera2D camera, int viewportWidth, int viewportHeight) {
        prepare(enabled, shadowsEnabled, false, world, profile, player, camera, viewportWidth, viewportHeight);
    }
    public void prepare(boolean enabled, boolean shadowsEnabled, boolean sandbox, World world, GeologyProfile profile, PlayerSnapshot player,
                        Camera2D camera, int viewportWidth, int viewportHeight) {
        prepare(enabled,shadowsEnabled,sandbox,world,profile,player,camera,viewportWidth,viewportHeight,4);
    }
    public void prepare(boolean enabled, boolean shadowsEnabled, boolean sandbox, World world, GeologyProfile profile, PlayerSnapshot player,
                        Camera2D camera, int viewportWidth, int viewportHeight, int blockSize) {
        if (profile != null && (profile.width() != world.width() || profile.height() != world.height()))
            throw new IllegalArgumentException("Profile/world dimensions mismatch");
        if (world.height() > 0xffffff) throw new IllegalArgumentException("Lighting world height exceeds 24-bit surface encoding");
        if(this.enabled && !enabled) resetPresentation();
        this.enabled = enabled;
        this.sandbox = sandbox;
        worldWidth = world.width(); worldHeight = world.height();
        source = enabled ? ExperimentalLighting.playerSource(player) : null;
        shadows.prepare(world, shadowsEnabled ? source : null,blockSize);
        var rect = camera.visibleCells(viewportWidth, viewportHeight, world.width(), world.height());
        left = rect.left(); width = rect.right() - left;
        hasProfile = enabled && width > 0 && rect.bottom() > rect.top();
        if (hasProfile) {
            try {
                diffuse.prepareDirect(world, rect.left(), rect.top(), rect.right(), rect.bottom());
                columns=diffuse.pixels(); left=diffuse.left(); width=diffuse.width();
                localSky.prepare(world,diffuse.columns(),diffuse.left(),diffuse.top(),diffuse.width(),diffuse.height(),columns,blockSize);
                int size=Math.multiplyExact(Math.multiplyExact(diffuse.width(),diffuse.height()),2);
                if(displayColumns.length<size) displayColumns=new byte[size];
                localSky.present(diffuse.left(),diffuse.top(),diffuse.width(),diffuse.height(),columns,displayColumns,clock.getAsLong());
            } catch (OutOfMemoryError failure) {
                throw new IllegalStateException("Local sky allocation failed",failure);
            }
        }
    }
    public byte[] columns() { return columns; }
    public byte[] displayColumns() { return displayColumns; }
    public void resetPresentation() { localSky.resetPresentation(); }
    public int left() { return left; }
    public int width() { return width; }
    public int worldWidth() { return worldWidth; }
    public int worldHeight() { return worldHeight; }
    public boolean enabled() { return enabled; }
    public boolean hasProfile() { return hasProfile; }
    public ExperimentalLighting.Source source() { return source; }
    public ShadowMask shadows() { return shadows; }
    public SkyLightColumns sky() { return diffuse.columns(); }
    public DiffuseSky diffuse() { return diffuse; }
    public LocalSky localSky() { return localSky; }
    public boolean sandbox() { return sandbox; }
}
