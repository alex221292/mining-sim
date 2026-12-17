package miningsim.bridge;

import java.awt.Component;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import miningsim.BridgeSurface;
import miningsim.Main;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.awt.AWTGLCanvas;
import org.lwjgl.opengl.awt.GLData;
import org.lwjgl.system.MemoryUtil;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_BGRA;

/** Experimental EDT-only presenter. Pixels and gameplay remain CPU-owned. */
public final class GpuBridge {
    public static void main(String[] args) { Main.launch(Surface::new); }

    private static final class Surface extends AWTGLCanvas implements BridgeSurface {
        private BufferedImage frame;
        private ByteBuffer pixels;
        private int texture, width, height;
        private long uploadNanos;
        @Override public long frameUploadNanos() { return uploadNanos; }

        Surface() { super(new GLData()); }
        @Override public Component component() { return this; }
        @Override public void present(BufferedImage image) { frame = image; render(); }

        @Override public void initGL() {
            var capabilities = GL.createCapabilities();
            String profile = "not available (pre-3.2 or unspecified)";
            if (capabilities.OpenGL32) {
                int mask = glGetInteger(org.lwjgl.opengl.GL32.GL_CONTEXT_PROFILE_MASK);
                profile = "mask 0x" + Integer.toHexString(mask)
                        + ((mask & org.lwjgl.opengl.GL32.GL_CONTEXT_CORE_PROFILE_BIT) != 0 ? " core" : "")
                        + ((mask & org.lwjgl.opengl.GL32.GL_CONTEXT_COMPATIBILITY_PROFILE_BIT) != 0 ? " compatibility" : "");
            }
            System.out.println("GPU Bridge requested desktop GL, unspecified version/profile, double buffer");
            System.out.println("Vendor: " + glGetString(GL_VENDOR) + " | Renderer: " + glGetString(GL_RENDERER)
                    + " | OpenGL: " + glGetString(GL_VERSION) + " | library effective: "
                    + effective.majorVersion + "." + effective.minorVersion + " " + effective.profile + " | actual profile: " + profile);
            texture = glGenTextures();
            if (texture == 0) throw new IllegalStateException("OpenGL texture allocation failed");
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        }

        @Override public void paintGL() {
            long start = System.nanoTime();
            int w = frame.getWidth(), h = frame.getHeight();
            if (w != width || h != height) {
                if (pixels != null) { MemoryUtil.memFree(pixels); pixels = null; }
                pixels = MemoryUtil.memAlloc(Math.multiplyExact(Math.multiplyExact(w, h), 4));
                width = w; height = h;
                glBindTexture(GL_TEXTURE_2D, texture);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_BGRA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
            }
            pixels.clear();
            for (int argb : ((DataBufferInt) frame.getRaster().getDataBuffer()).getData()) {
                pixels.put((byte) argb).put((byte) (argb >>> 8)).put((byte) (argb >>> 16)).put((byte) (argb >>> 24));
            }
            pixels.flip();
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_BGRA, GL_UNSIGNED_BYTE, pixels);
            uploadNanos = System.nanoTime() - start;
            glViewport(0, 0, getFramebufferWidth(), getFramebufferHeight());
            glDisable(GL_BLEND);
            glEnable(GL_TEXTURE_2D);
            glColor4f(1, 1, 1, 1);
            glBegin(GL_QUADS);
            glTexCoord2f(0, 0); glVertex2f(-1, 1);
            glTexCoord2f(1, 0); glVertex2f(1, 1);
            glTexCoord2f(1, 1); glVertex2f(1, -1);
            glTexCoord2f(0, 1); glVertex2f(-1, -1);
            glEnd();
            int error = glGetError();
            if (error != GL_NO_ERROR) throw new IllegalStateException("OpenGL error 0x" + Integer.toHexString(error));
            swapBuffers();
        }

        @Override protected void disposeGL() {
            if (pixels != null) { MemoryUtil.memFree(pixels); pixels = null; }
            // Context destruction releases its texture. A new canvas/context starts from initGL.
            texture = width = height = 0;
            GL.setCapabilities(null);
        }
    }
}
