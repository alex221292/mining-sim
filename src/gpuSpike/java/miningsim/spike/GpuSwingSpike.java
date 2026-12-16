package miningsim.spike;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.awt.AWTGLCanvas;
import org.lwjgl.opengl.awt.GLData;
import static org.lwjgl.opengl.GL11.*;

/** Standalone experiment: all UI and OpenGL operations run on the Swing EDT. */
public final class GpuSwingSpike {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                open();
            } catch (RuntimeException | LinkageError failure) {
                failure.printStackTrace();
                JOptionPane.showMessageDialog(null, failure.toString(), "GPU spike startup error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private static void open() {
        JFrame frame = new JFrame("GPU / Swing spike");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        JLabel status = new JLabel("OpenGL context not yet created");
        GLData request = new GLData(); // Unspecified version: legacy desktop compatibility context.
        Scene canvas = new Scene(request, status);
        JLayeredPane layers = new JLayeredPane() {
            @Override public void doLayout() {
                canvas.setBounds(0, 0, getWidth(), getHeight());
                getComponent(0).setBounds(20, 20, 210, 80);
            }
        };
        layers.setPreferredSize(new Dimension(800, 500));
        JPanel overlay = new JPanel();
        overlay.setBackground(new Color(255, 220, 100));
        overlay.add(new JLabel("Swing overlay"));
        JButton overlayButton = new JButton("Overlay click: 0");
        overlayButton.addActionListener(e -> overlayButton.setText("Overlay click: " + (++canvas.clicks)));
        overlay.add(overlayButton);
        layers.add(canvas, JLayeredPane.DEFAULT_LAYER);
        layers.add(overlay, JLayeredPane.PALETTE_LAYER);
        JButton change = new JButton("Change scene");
        change.addActionListener(e -> canvas.alternate = !canvas.alternate);
        JButton dialog = new JButton("Open dialog");
        dialog.addActionListener(e -> JOptionPane.showMessageDialog(frame, "Swing dialog over the GPU surface."));
        JPanel toolbar = new JPanel();
        toolbar.add(change);
        toolbar.add(dialog);
        frame.add(toolbar, BorderLayout.NORTH);
        frame.add(layers, BorderLayout.CENTER);
        frame.add(status, BorderLayout.SOUTH);
        Timer timer = new Timer(33, e -> {
            if (!canvas.isShowing() || canvas.failed) return;
            try {
                canvas.render();
            } catch (RuntimeException | LinkageError failure) {
                canvas.failed = true;
                failure.printStackTrace();
                status.setText("OpenGL failed: " + failure);
                JOptionPane.showMessageDialog(frame, failure.toString(), "OpenGL error", JOptionPane.ERROR_MESSAGE);
            }
        });
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { timer.stop(); }
            @Override public void windowClosed(WindowEvent e) { timer.stop(); GL.setCapabilities(null); }
        });
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        timer.start();
    }

    private static final class Scene extends AWTGLCanvas {
        private final JLabel status;
        private boolean alternate, failed;
        private int clicks;

        Scene(GLData request, JLabel status) { super(request); this.status = status; }
        @Override public void initGL() {
            GL.createCapabilities();
            String info = "Vendor: " + glGetString(GL_VENDOR) + " | Renderer: " + glGetString(GL_RENDERER)
                    + " | OpenGL: " + glGetString(GL_VERSION) + " | effective: "
                    + effective.majorVersion + "." + effective.minorVersion + " " + effective.profile;
            System.out.println("Requested: desktop GL, unspecified version/profile, double buffer");
            System.out.println(info);
            SwingUtilities.invokeLater(() -> status.setText(info));
        }
        @Override public void paintGL() {
            glViewport(0, 0, getFramebufferWidth(), getFramebufferHeight());
            glClearColor(alternate ? 0.30f : 0.08f, 0.16f, 0.27f, 1f);
            glClear(GL_COLOR_BUFFER_BIT);
            glBegin(GL_TRIANGLES);
            glColor3f(1, 0.65f, 0.15f); glVertex2f(-0.75f, -0.65f);
            glColor3f(0.1f, 0.8f, 0.7f); glVertex2f(0.75f, -0.65f);
            glColor3f(0.5f, 0.3f, 1); glVertex2f(0, 0.8f);
            glEnd();
            swapBuffers();
        }
        @Override protected void disposeGL() { GL.setCapabilities(null); }
    }
}
