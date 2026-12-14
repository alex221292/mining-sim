package miningsim.app;

import miningsim.player.PlayerSnapshot;

/** Presentation-only mode transitions; session identity prevents stale view restoration. */
public final class PlayerCamera {
    public static final double MIN_PLAYER_ZOOM = 9.0;
    private final Camera2D camera;
    private Object session;
    private Camera2D.View sandboxView;
    private boolean following;

    public PlayerCamera(Camera2D camera) { this.camera = camera; }

    public void update(Object currentSession, boolean playerMode, PlayerSnapshot player, int width, int height) {
        if (session != currentSession) { session = currentSession; sandboxView = null; following = false; }
        boolean next = playerMode && player != null;
        if (next && !following) {
            sandboxView = camera.view();
            if (camera.zoom() < MIN_PLAYER_ZOOM)
                camera.zoomAt(MIN_PLAYER_ZOOM, Math.max(0, width) / 2.0, Math.max(0, height) / 2.0);
        }
        if (!next && following && sandboxView != null) { camera.restore(sandboxView); sandboxView = null; }
        following = next;
        if (following) camera.follow((player.minX() + player.maxX()) / 2, (player.minY() + player.maxY()) / 2, width, height);
    }

    public void reset(PlayerSnapshot player, int width, int height) {
        if (following && player != null) {
            camera.center((player.minX() + player.maxX()) / 2, (player.minY() + player.maxY()) / 2, width, height);
            camera.zoomAt(MIN_PLAYER_ZOOM, Math.max(0, width) / 2.0, Math.max(0, height) / 2.0);
        } else camera.reset();
    }

    public void zoomAt(double requested, double screenX, double screenY) {
        camera.zoomAt(following ? Math.max(MIN_PLAYER_ZOOM, requested) : requested, screenX, screenY);
    }
}
