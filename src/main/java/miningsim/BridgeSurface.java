package miningsim;

import java.awt.Component;
import java.awt.image.BufferedImage;

/** Experimental presentation only; all calls are made on the Swing EDT. */
public interface BridgeSurface {
    Component component();
    void present(BufferedImage frame);
    default long frameUploadNanos() { return 0; }
}
