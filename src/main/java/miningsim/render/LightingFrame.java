package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.player.PlayerSnapshot;
import miningsim.world.GeologyProfile;
import miningsim.world.World;
import miningsim.world.Material;

/** Reused native-renderer input; sky pixels encode luminance and readiness. */
public final class LightingFrame {
    private byte[] columns = new byte[0];
    private int left, width, worldWidth, worldHeight;
    private boolean enabled, hasProfile;
    private ExperimentalLighting.Source source;
    private final ShadowMask shadows = new ShadowMask();
    private final DiffuseSky diffuse = new DiffuseSky();
    private final ExteriorConnectivity exterior = new ExteriorConnectivity();
    private boolean sandbox;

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
        this.enabled = enabled;
        this.sandbox = sandbox;
        worldWidth = world.width(); worldHeight = world.height();
        source = enabled ? ExperimentalLighting.playerSource(player) : null;
        shadows.prepare(world, shadowsEnabled ? source : null,blockSize);
        var rect = camera.visibleCells(viewportWidth, viewportHeight, world.width(), world.height());
        left = rect.left(); width = rect.right() - left;
        hasProfile = enabled && width > 0 && rect.bottom() > rect.top();
        if (hasProfile) {
            diffuse.prepareDirect(world, rect.left(), rect.top(), rect.right(), rect.bottom());
            columns=diffuse.pixels(); left=diffuse.left(); width=diffuse.width();
            exterior.prepare(world,blockSize);
            composeExterior(world,blockSize);
        }
    }
    private void composeExterior(World world,int blockSize) {
        int top=diffuse.top(), height=diffuse.height();
        for(int y=top;y<top+height;y++) for(int x=left;x<left+width;x++) {
            int i=((y-top)*width+x-left)*2;
            int value=exterior.brightness(x,y);
            if(value<0 && diffuse.columns().ready(x) && y<=diffuse.columns().firstOpaque(x)) value=255;
            columns[i]=(byte)(value<0?0:value);
            columns[i+1]=(byte)(value<0?0:255);
        }
        // Direct-sky surface remains proven while global connectivity is being rebuilt.
        for(int x=left;x<left+width;x++) {
            if(!diffuse.columns().ready(x)) continue;
            int first=diffuse.columns().firstOpaque(x);
            if(first>=world.height() || first>=top+height || (long)first+blockSize<=top) continue;
            Material surface=world.get(x,first);
            int depth=SurfaceReadability.depth(surface,blockSize);
            if(depth==1) continue;
            for(int d=0;d<depth && first+d<world.height();d++) {
                if(!SurfaceReadability.sameForm(surface,world.get(x,first+d))) break;
                int y=first+d;
                if(y<top || y>=top+height) continue;
                int i=((y-top)*width+x-left)*2;
                int floor=SurfaceReadability.intensity(d,depth);
                if(Byte.toUnsignedInt(columns[i])<floor) columns[i]=(byte)floor;
                columns[i+1]=(byte)255;
            }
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
    public SkyLightColumns sky() { return diffuse.columns(); }
    public DiffuseSky diffuse() { return diffuse; }
    public ExteriorConnectivity exterior() { return exterior; }
    public boolean sandbox() { return sandbox; }
}
