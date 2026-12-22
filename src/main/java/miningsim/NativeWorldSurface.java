package miningsim;

import java.awt.image.BufferedImage;
import miningsim.app.Camera2D;
import miningsim.render.VisibleWorldData;

/** EDT-only experimental native world presentation. */
public interface NativeWorldSurface extends BridgeSurface {
    default VisibleWorldData.WaterDetail waterDetail(Camera2D camera) { return VisibleWorldData.waterDetail(camera.zoom()); }
    void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay);
    default void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay, miningsim.render.BlockOverlayData blocks) { presentWorld(data,camera,overlay); }
    default void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay, miningsim.render.BlockOverlayData blocks, miningsim.render.PlayerSprite player) { presentWorld(data,camera,overlay,blocks); }
    default void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay, miningsim.render.BlockOverlayData blocks, miningsim.render.PlayerSprite player, miningsim.render.LightingFrame lighting) { presentWorld(data,camera,overlay,blocks,player); }
    default long blockDrawNanos() { return 0; }
    default long blockUploadNanos() { return 0; }
    default long blockStageNanos() { return 0; }
    default int blockTransferBytes() { return 0; }
    @Override default void present(BufferedImage frame) { throw new UnsupportedOperationException(); }
    long worldUploadNanos();
    long overlayUploadNanos();
    long overlayCopyNanos();
}
