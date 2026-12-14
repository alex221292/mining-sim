package miningsim.app;

import miningsim.player.PlayerSnapshot;

/** Presentation-only mode transitions; session identity prevents stale view restoration. */
public final class PlayerCamera {
    private final Camera2D camera;
    private Object session;
    private Camera2D.View sandboxView;
    private boolean following;

    public PlayerCamera(Camera2D camera) { this.camera = camera; }

    public void update(Object currentSession, boolean playerMode, PlayerSnapshot player, int width, int height) {
        if (session != currentSession) { session = currentSession; sandboxView = null; following = false; }
        boolean next = playerMode && player != null;
        if (next && !following) sandboxView = camera.view();
        if (!next && following && sandboxView != null) { camera.restore(sandboxView); sandboxView = null; }
        following = next;
        if (following) camera.follow((player.minX() + player.maxX()) / 2, (player.minY() + player.maxY()) / 2, width, height);
    }

    public void reset(PlayerSnapshot player, int width, int height) {
        if (following && player != null) camera.center((player.minX() + player.maxX()) / 2, (player.minY() + player.maxY()) / 2, width, height);
        else camera.reset();
    }
}
