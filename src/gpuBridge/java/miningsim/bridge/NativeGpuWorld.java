package miningsim.bridge;

import java.awt.Component;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;
import miningsim.Main;
import miningsim.NativeWorldSurface;
import miningsim.app.Camera2D;
import miningsim.render.Java2DRenderer;
import miningsim.render.GlCompatibilityCheck;
import miningsim.render.VisibleWorldData;
import miningsim.render.OverlayStaging;
import miningsim.world.Material;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.awt.AWTGLCanvas;
import org.lwjgl.opengl.awt.GLData;
import org.lwjgl.system.MemoryUtil;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_BGRA;
import static org.lwjgl.opengl.GL13.*;
import static org.lwjgl.opengl.GL20.*;

/** Experimental EDT-only GL 2.1 compatibility renderer. */
public final class NativeGpuWorld {
    public static void main(String[] args) { Main.launch(Surface::new); }

    private static GLData request() {
        GLData data = new GLData(); data.majorVersion = 2; data.minorVersion = 1; return data;
    }
    private static final class Surface extends AWTGLCanvas implements NativeWorldSurface {
        private VisibleWorldData data;
        private Camera2D camera;
        private BufferedImage overlay;
        private ByteBuffer worldBytes;
        private final OverlayStaging overlayStaging = new OverlayStaging(Surface::allocateOverlay, MemoryUtil::memFree);
        private int worldTexture, overlayTexture, atlas, sky, rock, program;
        private int ww, wh, ow, oh;
        private long worldNanos, overlayNanos, overlayCopyNanos;
        Surface() { super(request()); }
        private static ByteBuffer allocateOverlay(int size) {
            try { return MemoryUtil.memAlloc(size); }
            catch (OutOfMemoryError failure) { throw new IllegalStateException("Overlay native staging allocation failed", failure); }
        }
        public Component component() { return this; }
        public long worldUploadNanos() { return worldNanos; }
        public long overlayUploadNanos() { return overlayNanos; }
        public long overlayCopyNanos() { return overlayCopyNanos; }
        public void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay) {
            this.data = data; this.camera = camera; this.overlay = overlay; render();
        }
        @Override public void initGL() {
            var caps = GL.createCapabilities();
            String version = glGetString(GL_VERSION), vendor = glGetString(GL_VENDOR), renderer = glGetString(GL_RENDERER);
            int flags = 0, mask = 0, queryError = GL_NO_ERROR;
            if (caps.OpenGL30) {
                flags = glGetInteger(org.lwjgl.opengl.GL30.GL_CONTEXT_FLAGS);
                queryError = glGetError();
            }
            if (caps.OpenGL32) {
                mask = glGetInteger(org.lwjgl.opengl.GL32.GL_CONTEXT_PROFILE_MASK);
                int error = glGetError();
                if (queryError == GL_NO_ERROR) queryError = error;
            }
            System.out.println("Native GPU World requests OpenGL 2.1 with legacy functions; actual: " + version
                    + " | " + vendor + " | " + renderer + " | context flags 0x" + Integer.toHexString(flags)
                    + " | profile mask 0x" + Integer.toHexString(mask) + " | query error 0x" + Integer.toHexString(queryError));
            GlCompatibilityCheck.verifyContext(caps.OpenGL21,
                    (flags & org.lwjgl.opengl.GL30.GL_CONTEXT_FLAG_FORWARD_COMPATIBLE_BIT) != 0,
                    (mask & org.lwjgl.opengl.GL32.GL_CONTEXT_CORE_PROFILE_BIT) != 0, queryError);
            // Some legacy contexts report no profile bit. Probe what we use instead of claiming a profile.
            glBegin(GL_POINTS); glEnd();
            GlCompatibilityCheck.verifyLegacyProbe(glGetError());
            program = link();
            worldTexture = texture(); overlayTexture = texture(); atlas = texture(); sky = texture(); rock = texture();
            BufferedImage patterns = new BufferedImage(64, 64 * Material.values().length, BufferedImage.TYPE_INT_ARGB);
            for (Material m : Material.values()) for (int y=0;y<64;y++) for (int x=0;x<64;x++)
                patterns.setRGB(x, Byte.toUnsignedInt(m.id())*64+y, Java2DRenderer.materialPixel(m,x,y));
            uploadStatic(atlas, patterns);
            try {
                uploadStatic(sky, background("/background-sky.png"));
                uploadStatic(rock, background("/background-rock.png"));
            } catch (Exception ex) { throw new IllegalStateException("Cannot load background textures", ex); }
            check();
        }
        private static BufferedImage background(String name) throws java.io.IOException {
            BufferedImage image = ImageIO.read(NativeGpuWorld.class.getResource(name));
            if (image == null || image.getWidth() != 1536 || image.getHeight() != 1024)
                throw new IllegalStateException("Unexpected background texture dimensions: " + name);
            return image;
        }
        private static int texture() {
            int t=glGenTextures(); if(t==0) throw new IllegalStateException("Texture allocation failed");
            glBindTexture(GL_TEXTURE_2D,t); glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP); return t;
        }
        private static void uploadStatic(int texture, BufferedImage image) {
            if (image == null) throw new IllegalStateException("Missing texture image");
            int w=image.getWidth(),h=image.getHeight(); ByteBuffer b=MemoryUtil.memAlloc(Math.multiplyExact(Math.multiplyExact(w,h),4));
            try {
                for(int y=0;y<h;y++) for(int x=0;x<w;x++) { int c=image.getRGB(x,y); b.put((byte)c).put((byte)(c>>>8)).put((byte)(c>>>16)).put((byte)(c>>>24)); }
                b.flip(); glBindTexture(GL_TEXTURE_2D,texture); glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_BGRA,GL_UNSIGNED_BYTE,b);
            } finally { MemoryUtil.memFree(b); }
        }
        private static int shader(int type,String source) {
            int s=glCreateShader(type); glShaderSource(s,source); glCompileShader(s);
            if(glGetShaderi(s,GL_COMPILE_STATUS)==0) throw new IllegalStateException("Shader: "+glGetShaderInfoLog(s));
            return s;
        }
        private static int link() {
            int v=shader(GL_VERTEX_SHADER,"#version 120\nvoid main(){gl_Position=gl_Vertex;}");
            int f=shader(GL_FRAGMENT_SHADER,"""
                #version 120
                uniform sampler2D cells, patterns, skytex, rocktex;
                uniform vec2 origin, extent, camera, viewport, framebuffer;
                uniform float zoom;
                vec2 mirrorPixel(vec2 p, vec2 size) {
                    vec2 q=mod(p,size*2.0); return mix(q, size*2.0-1.0-q, step(size,q));
                }
                void main() {
                    vec2 screen=vec2(gl_FragCoord.x/framebuffer.x,1.0-gl_FragCoord.y/framebuffer.y)*viewport;
                    vec2 cell=floor(camera+screen/zoom), local=cell-origin;
                    if(any(lessThan(local,vec2(0.0))) || any(greaterThanEqual(local,extent))) { gl_FragColor=vec4(12.0/255.0,16.0/255.0,22.0/255.0,1.0); return; }
                    float id=floor(texture2D(cells,(local+0.5)/extent).r*255.0+0.5);
                    if(id>=64.0) {
                        vec2 p=mirrorPixel(cell*4.0,vec2(1536.0,1024.0));
                        vec4 c=id>=128.0 ? texture2D(rocktex,(p+0.5)/vec2(1536.0,1024.0)) : texture2D(skytex,(p+0.5)/vec2(1536.0,1024.0));
                        if(id>=128.0) c.rgb=floor(c.rgb*255.0*0.72+0.5)/255.0;
                        gl_FragColor=vec4(c.rgb,1.0); return;
                    }
                    vec2 p=mod(cell,64.0);
                    gl_FragColor=texture2D(patterns,vec2((p.x+0.5)/64.0,(id*64.0+p.y+0.5)/960.0));
                }
                """);
            int p=glCreateProgram(); glAttachShader(p,v); glAttachShader(p,f); glLinkProgram(p);
            if(glGetProgrami(p,GL_LINK_STATUS)==0) throw new IllegalStateException("Program: "+glGetProgramInfoLog(p));
            glDeleteShader(v); glDeleteShader(f); return p;
        }
        private void unit(int unit,int texture,String name) {
            glActiveTexture(GL_TEXTURE0+unit); glBindTexture(GL_TEXTURE_2D,texture); glUniform1i(glGetUniformLocation(program,name),unit);
        }
        private void vec(String name,float x,float y) { glUniform2f(glGetUniformLocation(program,name),x,y); }
        private static void quad() { glBegin(GL_QUADS); glTexCoord2f(0,0);glVertex2f(-1,1); glTexCoord2f(1,0);glVertex2f(1,1); glTexCoord2f(1,1);glVertex2f(1,-1); glTexCoord2f(0,1);glVertex2f(-1,-1); glEnd(); }
        @Override public void paintGL() {
            int w=Math.max(1,data.width()),h=Math.max(1,data.height()), n=w*h;
            long start=System.nanoTime();
            if(worldBytes==null || worldBytes.capacity()<n) { if(worldBytes!=null) { MemoryUtil.memFree(worldBytes); worldBytes=null; } worldBytes=MemoryUtil.memAlloc(n); }
            worldBytes.clear(); if(data.size()>0) worldBytes.put(data.cells(),0,data.size()); else worldBytes.put((byte)0); worldBytes.flip();
            glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,worldTexture); glPixelStorei(GL_UNPACK_ALIGNMENT,1);
            if(w!=ww || h!=wh) { glTexImage2D(GL_TEXTURE_2D,0,GL_LUMINANCE,w,h,0,GL_LUMINANCE,GL_UNSIGNED_BYTE,(ByteBuffer)null); ww=w;wh=h; }
            glTexSubImage2D(GL_TEXTURE_2D,0,0,0,w,h,GL_LUMINANCE,GL_UNSIGNED_BYTE,worldBytes);
            worldNanos=System.nanoTime()-start;
            int sw=overlay.getWidth(),sh=overlay.getHeight(), count=Math.multiplyExact(sw,sh);
            var raster=overlay.getRaster();
            if (overlay.getType()!=BufferedImage.TYPE_INT_ARGB || raster.getDataBuffer().getOffset()!=0
                    || raster.getSampleModelTranslateX()!=0 || raster.getSampleModelTranslateY()!=0
                    || !(raster.getSampleModel() instanceof java.awt.image.SinglePixelPackedSampleModel sample)
                    || sample.getScanlineStride()!=sw)
                throw new IllegalStateException("Unsupported overlay image layout");
            start=System.nanoTime();
            ByteBuffer overlayBytes=overlayStaging.copy(((DataBufferInt)overlay.getRaster().getDataBuffer()).getData(),count);
            overlayCopyNanos=System.nanoTime()-start;
            glBindTexture(GL_TEXTURE_2D,overlayTexture);
            if(sw!=ow || sh!=oh) { glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,sw,sh,0,GL_BGRA,GL_UNSIGNED_BYTE,(ByteBuffer)null); ow=sw;oh=sh; }
            start=System.nanoTime();
            glTexSubImage2D(GL_TEXTURE_2D,0,0,0,sw,sh,GL_BGRA,GL_UNSIGNED_BYTE,overlayBytes); overlayNanos=System.nanoTime()-start;
            glViewport(0,0,getFramebufferWidth(),getFramebufferHeight()); glDisable(GL_BLEND); glUseProgram(program);
            unit(0,worldTexture,"cells"); unit(1,atlas,"patterns"); unit(2,sky,"skytex"); unit(3,rock,"rocktex");
            vec("origin",data.left(),data.top()); vec("extent",data.width(),data.height()); vec("camera",(float)camera.x(),(float)camera.y());
            vec("viewport",sw,sh); vec("framebuffer",getFramebufferWidth(),getFramebufferHeight()); glUniform1f(glGetUniformLocation(program,"zoom"),(float)camera.zoom());
            quad(); glUseProgram(0); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,overlayTexture); glEnable(GL_TEXTURE_2D);
            glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA); glColor4f(1,1,1,1); quad(); glDisable(GL_BLEND); glDisable(GL_TEXTURE_2D);
            check(); swapBuffers();
        }
        private static void check() { int e=glGetError(); if(e!=GL_NO_ERROR) throw new IllegalStateException("OpenGL error 0x"+Integer.toHexString(e)); }
        @Override protected void disposeGL() {
            if(worldBytes!=null) { MemoryUtil.memFree(worldBytes);worldBytes=null; }
            overlayStaging.close();
            ww=wh=ow=oh=0; GL.setCapabilities(null);
        }
    }
}
