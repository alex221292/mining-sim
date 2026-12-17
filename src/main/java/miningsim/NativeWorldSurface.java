package miningsim;

import java.awt.image.BufferedImage;
import miningsim.app.Camera2D;
import miningsim.render.VisibleWorldData;

/** EDT-only experimental native world presentation. */
public interface NativeWorldSurface extends BridgeSurface {
    void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay);
    @Override default void present(BufferedImage frame) { throw new UnsupportedOperationException(); }
    long worldUploadNanos();
    long overlayUploadNanos();
    long overlayCopyNanos();
}
