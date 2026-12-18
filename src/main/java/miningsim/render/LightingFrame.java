package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.player.PlayerSnapshot;
import miningsim.world.GeologyProfile;
import miningsim.world.World;

/** Reused native-renderer input; columns encode the first opaque cell and readiness. */
public final class LightingFrame {
    private byte[] columns = new byte[0];
    private int left, width, worldWidth, worldHeight;
    private boolean enabled, hasProfile;
    private ExperimentalLighting.Source source;
    private final ShadowMask shadows = new ShadowMask();
    private final SkyLightColumns sky = new SkyLightColumns();

    public void prepare(boolean enabled, World world, GeologyProfile profile, PlayerSnapshot player,
                        Camera2D camera, int viewportWidth, int viewportHeight) {
        prepare(enabled, false, world, profile, player, camera, viewportWidth, viewportHeight);
    }
    public void prepare(boolean enabled, boolean shadowsEnabled, World world, GeologyProfile profile, PlayerSnapshot player,
                        Camera2D camera, int viewportWidth, int viewportHeight) {
        if (profile != null && (profile.width() != world.width() || profile.height() != world.height()))
            throw new IllegalArgumentException("Profile/world dimensions mismatch");
        if (world.height() > 0xffffff) throw new IllegalArgumentException("Lighting world height exceeds 24-bit surface encoding");
        this.enabled = enabled;
        worldWidth = world.width(); worldHeight = world.height();
        source = enabled ? ExperimentalLighting.playerSource(player) : null;
        shadows.prepare(world, shadowsEnabled ? source : null);
        var rect = camera.visibleCells(viewportWidth, viewportHeight, world.width(), world.height());
        left = rect.left(); width = rect.right() - left;
        hasProfile = enabled && width > 0;
        int bytes = Math.multiplyExact(width, 4);
        if (hasProfile && columns.length < bytes) columns = new byte[bytes];
        if (hasProfile) sky.prepare(world, left, width);
        if (hasProfile) for (int i = 0; i < width; i++) {
            int x = left + i, h = sky.ready(x) ? sky.firstOpaque(x) : 0, j = i * 4;
            columns[j] = (byte)(h >>> 16); columns[j+1] = (byte)(h >>> 8);
            columns[j+2] = (byte)h; columns[j+3] = (byte)(sky.ready(x) ? 255 : 0);
        }
    }
    public byte[] columns() { return columns; }
    public int left() { return left; }
    public int width() { return width; }
    public int worldWidth() { return worldWidth; }
    public int worldHeight() { return worldHeight; }
    public boolean enabled() { return enabled; }
    public boolean hasProfile() { return hasProfile; }
    public ExperimentalLighting.Source source() { return source; }
    public ShadowMask shadows() { return shadows; }
    public SkyLightColumns sky() { return sky; }
}
