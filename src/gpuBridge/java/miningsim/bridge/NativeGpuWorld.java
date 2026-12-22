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
import miningsim.render.VisibleWorldData.WaterDetail;
import miningsim.render.OverlayStaging;
import miningsim.render.BlockOverlayData;
import miningsim.render.BlockSeams;
import miningsim.render.BlockDamageMasks;
import miningsim.render.PlayerPresentation;
import miningsim.render.PlayerSprite;
import miningsim.render.LightingFrame;
import miningsim.render.ExperimentalLighting;
import miningsim.world.Material;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.awt.AWTGLCanvas;
import org.lwjgl.opengl.awt.GLData;
import org.lwjgl.system.MemoryUtil;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_BGRA;
import static org.lwjgl.opengl.GL13.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;

/** Experimental EDT-only GL 2.1 compatibility renderer. */
public final class NativeGpuWorld {
    public static void main(String[] args) { Main.launch(Surface::new); }

    private static GLData request() {
        GLData data = new GLData(); data.majorVersion = 2; data.minorVersion = 1; return data;
    }
    private static final class Surface extends AWTGLCanvas implements NativeWorldSurface {
        // Temporary acceptance probe; no runtime/UI setting or persisted preference.
        private final String waterProbe = System.getenv().getOrDefault("MSIM_NATIVE_WATER_PROBE", "fix");
        private VisibleWorldData data;
        private Camera2D camera;
        private BufferedImage overlay;
        private ByteBuffer worldBytes;
        private final OverlayStaging overlayStaging = new OverlayStaging(Surface::allocateOverlay, MemoryUtil::memFree);
        private int worldTexture, overlayTexture, atlas, sky, rock, program, layerProgram, profileTexture, profileWidth, profileHeight;
        private int flatProgram, contourProgram;
        private int shadowTexture, shadowWidth, shadowHeight;
        private ByteBuffer shadowBytes;
        private ByteBuffer profileBytes;
        private LightingFrame lighting;
        private int blockAtlas, blockVbo, blockBytes;
        private int standingTexture, crouchingTexture;
        private PlayerSprite player;
        private ByteBuffer blockVertices;
        private BlockOverlayData blockData;
        private int ww, wh, ow, oh;
        private long worldNanos, overlayNanos, overlayCopyNanos, blockDrawNanos, blockUploadNanos, blockStageNanos;
        Surface() {
            super(request());
            switch (waterProbe) {
                case "base", "first", "pack", "shader", "fix" -> { }
                default -> throw new IllegalArgumentException("Unknown MSIM_NATIVE_WATER_PROBE: " + waterProbe);
            }
        }
        @Override public WaterDetail waterDetail(Camera2D camera) {
            return switch (waterProbe) {
                case "first", "pack" -> WaterDetail.FIRST_EDGE;
                case "fix" -> VisibleWorldData.waterDetail(camera.zoom());
                default -> WaterDetail.FLAT;
            };
        }
        private static ByteBuffer allocateOverlay(int size) {
            try { return MemoryUtil.memAlloc(size); }
            catch (OutOfMemoryError failure) { throw new IllegalStateException("Overlay native staging allocation failed", failure); }
        }
        public Component component() { return this; }
        public long worldUploadNanos() { return worldNanos; }
        public long overlayUploadNanos() { return overlayNanos; }
        public long overlayCopyNanos() { return overlayCopyNanos; }
        public long blockDrawNanos() { return blockDrawNanos; }
        public long blockUploadNanos() { return blockUploadNanos; }
        public long blockStageNanos() { return blockStageNanos; }
        public int blockTransferBytes() { return blockBytes; }
        public void presentWorld(VisibleWorldData data, Camera2D camera, BufferedImage overlay) {
            this.data = data; this.camera = camera; this.overlay = overlay; render();
        }
        @Override public void presentWorld(VisibleWorldData data,Camera2D camera,BufferedImage overlay,BlockOverlayData blocks) {
            this.blockData=blocks; presentWorld(data,camera,overlay);
        }
        @Override public void presentWorld(VisibleWorldData data,Camera2D camera,BufferedImage overlay,BlockOverlayData blocks,PlayerSprite player) {
            this.player=player; presentWorld(data,camera,overlay,blocks);
        }
        @Override public void presentWorld(VisibleWorldData data,Camera2D camera,BufferedImage overlay,BlockOverlayData blocks,PlayerSprite player,LightingFrame lighting) {
            this.lighting=lighting; presentWorld(data,camera,overlay,blocks,player);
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
            System.out.println("Native water comparison: " + waterProbe);
            flatProgram = linkWorld(switch (waterProbe) {
                case "first", "shader" -> FIRST_WATER;
                case "pack" -> "if(id==67.0) id=3.0;\n";
                default -> "";
            });
            if (waterProbe.equals("fix")) contourProgram = linkWorld(CONTOUR_WATER);
            layerProgram = linkLayer();
            worldTexture = texture(); overlayTexture = texture(); atlas = texture(); sky = texture(); rock = texture();
            profileTexture=texture();
            shadowTexture=texture();
            blockAtlas=texture(); blockVbo=glGenBuffers(); if(blockVbo==0) throw new IllegalStateException("Block VBO allocation failed");
            standingTexture=texture(); crouchingTexture=texture();
            uploadStatic(standingTexture,PlayerPresentation.load("standing.png",48,72));
            uploadStatic(crouchingTexture,PlayerPresentation.load("crouching.png",48,48));
            BufferedImage blockImage=new BufferedImage(2048,128,BufferedImage.TYPE_INT_ARGB);
            var blockGraphics=blockImage.createGraphics();
            try {
                for(int i=0;i<4;i++) blockGraphics.drawImage(BlockSeams.mask(i),i*96,0,null);
                var damage=new BlockDamageMasks();
                for(int i=1;i<=10;i++) blockGraphics.drawImage(damage.mask(i),384+(i-1)*128,0,null);
            } finally { blockGraphics.dispose(); }
            blockImage.setRGB(1664,0,0xffffffff); uploadStatic(blockAtlas,blockImage);
            BufferedImage patterns = new BufferedImage(64, 64 * Material.values().length, BufferedImage.TYPE_INT_ARGB);
            for (Material m : Material.values()) for (int y=0;y<64;y++) for (int x=0;x<64;x++)
                patterns.setRGB(x, Byte.toUnsignedInt(m.id())*64+y, m == Material.WATER && waterProbe.equals("fix")
                        ? 0xff226eae : Java2DRenderer.materialPixel(m,x,y));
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
        private static final String LIGHTING = """
                uniform sampler2D lightProfile;
                uniform sampler2D shadowMask;
                uniform vec2 shadowOrigin, shadowExtent;
                uniform float shadowsEnabled;
                uniform vec2 camera, viewport, framebuffer, worldSize;
                uniform float zoom, lightingEnabled, profileEnabled, sandboxFloor;
                uniform vec2 profileOrigin, profileExtent;
                uniform vec4 lightSource;
                uniform vec3 lightColor;
                vec3 lighting() {
                    if (lightingEnabled < 0.5) return vec3(1.0);
                    vec2 screen=vec2(gl_FragCoord.x/framebuffer.x,1.0-gl_FragCoord.y/framebuffer.y)*viewport;
                    vec2 p=camera+screen/zoom;
                    if (p.x<0.0 || p.y<0.0 || p.x>=worldSize.x || p.y>=worldSize.y) return vec3(1.0);
                    float ambient=0.0;
                    if (profileEnabled>0.5) {
                        vec2 nearest=clamp(floor(p)-profileOrigin,vec2(0.0),profileExtent-vec2(1.0));
                        ambient=texture2D(lightProfile,(nearest+0.5)/profileExtent).r;
                    }
                    float t=clamp(1.0-distance(p,lightSource.xy)/max(lightSource.z,0.0001),0.0,1.0);
                    float local=lightSource.w*t*t*(3.0-2.0*t);
                    if (shadowsEnabled>0.5 && local>0.0) {
                        vec2 q=floor(p)-shadowOrigin;
                        if (all(greaterThanEqual(q,vec2(0.0))) && all(lessThan(q,shadowExtent)))
                            local*=texture2D(shadowMask,(q+0.5)/shadowExtent).r;
                        else local=0.0;
                    }
                    return min(vec3(1.0),vec3(ambient+sandboxFloor)+local*lightColor);
                }
                """;
        private static final String FIRST_WATER = """
                if(id==3.0 || id==67.0) {
                    vec3 water=vec3(34.0,110.0,174.0)/255.0;
                    if(id==67.0 && fract(camera.y+screen.y/zoom)<0.125)
                        water=vec3(76.0,145.0,190.0)/255.0;
                    gl_FragColor=vec4(water*lighting(),1.0); return;
                }
                """;
        private static final String CONTOUR_WATER = """
                if(id>=129.0) {
                    float code=id-129.0, flags=mod(code,32.0);
                    float topOpen=mod(flags,2.0), bottomOpen=mod(floor(flags/2.0),2.0);
                    float leftOpen=mod(floor(flags/4.0),2.0), rightOpen=mod(floor(flags/8.0),2.0);
                    float bg=floor(code/32.0);
                    bool rim=flags>=16.0;
                    vec2 q=fract(camera+screen/zoom);
                    float mask=1.0, topInset=0.0;
                    if(id>=225.0) {
                        // 0..2 slope left, 3..5 slope right, 6 low bump. For a slope the
                        // other face is closed by default, water at +1, air at +2.
                        float bevel=id-225.0, shape=mod(bevel,8.0);
                        bg=floor(bevel/8.0);
                        rim=shape==1.0 || shape==4.0;
                        if(shape==6.0) {
                            // Flat tangents at the crest and both joins to the lower surface.
                            float x=2.0*q.x-1.0;
                            float curve=1.0-x*x;
                            float height=0.25*curve*curve;
                            float feather=min(0.035,height*0.5);
                            mask=0.0;
                            if(feather>0.0) mask=smoothstep(0.0,feather,q.y-(1.0-height));
                        } else if(q.x<0.5 ? shape<3.0 : shape>=3.0) {
                            // Reach the lower surface at the side without painting in AIR.
                            topInset=max(0.0,1.0-2.0*min(q.x,1.0-q.x));
                            float feather=min(0.035,topInset*0.5);
                            if(feather>0.0) mask=smoothstep(-feather,feather,q.y-topInset);
                        } else if(shape==2.0 || shape==5.0) {
                            // Preserve the shallow corner round on the other exposed side.
                            float radius=0.24;
                            float dx=max(0.0,radius-min(q.x,1.0-q.x));
                            topInset=radius-sqrt(max(0.0,radius*radius-dx*dx));
                            if(dx>0.0) mask=smoothstep(topInset,topInset+0.07,q.y);
                        }
                    } else if(mod(flags,16.0)==15.0) {
                        // Fully exposed isolated drop. Never reaches a diagonal neighbor.
                        mask=1.0-smoothstep(0.82,1.0,length((q-0.5)/vec2(0.32,0.44)));
                    } else {
                        float stream=leftOpen*rightOpen;
                        float xDist=min(q.x,1.0-q.x)-0.16*stream;
                        if(stream>0.5) mask=smoothstep(0.0,0.08,xDist);
                        // Round only exterior corners. Do not cut across a shared water face.
                        float sideOpen=q.x<0.5 ? leftOpen : rightOpen;
                        float endOpen=q.y<0.5 ? topOpen : bottomOpen;
                        if(sideOpen*endOpen>0.5) {
                            float radius=0.24;
                            float dx=max(0.0,radius-xDist);
                            float inset=radius-sqrt(max(0.0,radius*radius-dx*dx));
                            if(q.y<0.5) topInset=inset;
                            if(dx>0.0) mask*=smoothstep(inset,inset+0.07,min(q.y,1.0-q.y));
                        }
                    }
                    vec3 water=vec3(34.0,110.0,174.0)/255.0;
                    if(rim) {
                        float edge=1.0-smoothstep(0.085,0.125,q.y-topInset);
                        water=mix(water,vec3(76.0,145.0,190.0)/255.0,edge);
                    }
                    if(mask<1.0) {
                        vec3 backdrop;
                        if(bg<0.5) {
                            vec2 p=mod(cell,64.0);
                            backdrop=texture2D(patterns,(p+0.5)/vec2(64.0,960.0)).rgb;
                        } else {
                            vec2 p=(mirrorPixel(cell*4.0,vec2(1536.0,1024.0))+0.5)/vec2(1536.0,1024.0);
                            backdrop=bg>=2.0 ? texture2D(rocktex,p).rgb : texture2D(skytex,p).rgb;
                            if(bg>=2.0) backdrop=floor(backdrop*255.0*0.72+0.5)/255.0;
                        }
                        water=mix(backdrop,water,mask);
                    }
                    gl_FragColor=vec4(water*lighting(),1.0); return;
                }
                """;
        private static int linkWorld(String waterCode) {
            int v=shader(GL_VERTEX_SHADER,"#version 120\nvoid main(){gl_Position=gl_Vertex;}");
            int f=shader(GL_FRAGMENT_SHADER,"#version 120\n" + LIGHTING + """
                uniform sampler2D cells, patterns, skytex, rocktex;
                uniform vec2 origin, extent;
                vec2 mirrorPixel(vec2 p, vec2 size) {
                    vec2 q=mod(p,size*2.0); return mix(q, size*2.0-1.0-q, step(size,q));
                }
                void main() {
                    vec2 screen=vec2(gl_FragCoord.x/framebuffer.x,1.0-gl_FragCoord.y/framebuffer.y)*viewport;
                    vec2 cell=floor(camera+screen/zoom), local=cell-origin;
                    if(any(lessThan(local,vec2(0.0))) || any(greaterThanEqual(local,extent))) { gl_FragColor=vec4(12.0/255.0,16.0/255.0,22.0/255.0,1.0); return; }
                    float id=floor(texture2D(cells,(local+0.5)/extent).r*255.0+0.5);
                """ + waterCode + """
                    if(id>=64.0) {
                        vec2 p=mirrorPixel(cell*4.0,vec2(1536.0,1024.0));
                        vec4 c=id>=128.0 ? texture2D(rocktex,(p+0.5)/vec2(1536.0,1024.0)) : texture2D(skytex,(p+0.5)/vec2(1536.0,1024.0));
                        if(id>=128.0) c.rgb=floor(c.rgb*255.0*0.72+0.5)/255.0;
                        gl_FragColor=vec4(c.rgb*lighting(),1.0); return;
                    }
                    vec2 p=mod(cell,64.0);
                    vec4 c=texture2D(patterns,vec2((p.x+0.5)/64.0,(id*64.0+p.y+0.5)/960.0));
                    gl_FragColor=vec4(c.rgb*lighting(),c.a);
                }
                """);
            return link(v,f);
        }
        private static int linkLayer() {
            int v=shader(GL_VERTEX_SHADER,"#version 120\nvoid main(){gl_Position=gl_ModelViewProjectionMatrix*gl_Vertex; gl_TexCoord[0]=gl_MultiTexCoord0; gl_FrontColor=gl_Color;}");
            int f=shader(GL_FRAGMENT_SHADER,"#version 120\n"+LIGHTING+"\nuniform sampler2D layer; void main(){vec4 c=texture2D(layer,gl_TexCoord[0].xy)*gl_Color; gl_FragColor=vec4(c.rgb*lighting(),c.a);}");
            return link(v,f);
        }
        private static int link(int v,int f) {
            int p=glCreateProgram(); glAttachShader(p,v); glAttachShader(p,f); glLinkProgram(p);
            if(glGetProgrami(p,GL_LINK_STATUS)==0) throw new IllegalStateException("Program: "+glGetProgramInfoLog(p));
            glDeleteShader(v); glDeleteShader(f); return p;
        }
        private void unit(int unit,int texture,String name) {
            glActiveTexture(GL_TEXTURE0+unit); glBindTexture(GL_TEXTURE_2D,texture); glUniform1i(glGetUniformLocation(program,name),unit);
        }
        private void vec(String name,float x,float y) { glUniform2f(glGetUniformLocation(program,name),x,y); }
        private void lightingUniforms(int p,int sw,int sh) {
            glActiveTexture(GL_TEXTURE4); glBindTexture(GL_TEXTURE_2D,profileTexture);
            glUniform1i(glGetUniformLocation(p,"lightProfile"),4);
            glActiveTexture(GL_TEXTURE5); glBindTexture(GL_TEXTURE_2D,shadowTexture);
            glUniform1i(glGetUniformLocation(p,"shadowMask"),5);
            var shadow=lighting==null?null:lighting.shadows();
            glUniform1f(glGetUniformLocation(p,"shadowsEnabled"),shadow!=null && shadow.size()>0?1:0);
            glUniform2f(glGetUniformLocation(p,"shadowOrigin"),shadow==null?0:shadow.left(),shadow==null?0:shadow.top());
            glUniform2f(glGetUniformLocation(p,"shadowExtent"),shadow==null?1:Math.max(1,shadow.width()),shadow==null?1:Math.max(1,shadow.height()));
            glUniform2f(glGetUniformLocation(p,"camera"),(float)camera.x(),(float)camera.y());
            glUniform2f(glGetUniformLocation(p,"viewport"),sw,sh);
            glUniform2f(glGetUniformLocation(p,"framebuffer"),getFramebufferWidth(),getFramebufferHeight());
            glUniform1f(glGetUniformLocation(p,"zoom"),(float)camera.zoom());
            glUniform1f(glGetUniformLocation(p,"lightingEnabled"),lighting!=null && lighting.enabled()?1:0);
            glUniform1f(glGetUniformLocation(p,"profileEnabled"),lighting!=null && lighting.hasProfile()?1:0);
            var skyData=lighting==null?null:lighting.diffuse();
            glUniform2f(glGetUniformLocation(p,"profileOrigin"),skyData==null?0:skyData.left(),skyData==null?0:skyData.top());
            glUniform2f(glGetUniformLocation(p,"profileExtent"),skyData==null?1:Math.max(1,skyData.width()),skyData==null?1:Math.max(1,skyData.height()));
            glUniform1f(glGetUniformLocation(p,"sandboxFloor"),lighting!=null && lighting.sandbox()?(float)ExperimentalLighting.SANDBOX_FLOOR:0f);
            glUniform2f(glGetUniformLocation(p,"worldSize"),lighting==null?0:lighting.worldWidth(),lighting==null?0:lighting.worldHeight());
            var source=lighting==null?null:lighting.source();
            glUniform4f(glGetUniformLocation(p,"lightSource"),source==null?0:(float)source.x(),source==null?0:(float)source.y(),source==null?1:(float)source.radius(),source==null?0:(float)source.intensity());
            glUniform3f(glGetUniformLocation(p,"lightColor"),source==null?0:(float)source.red(),source==null?0:(float)source.green(),source==null?0:(float)source.blue());
            glActiveTexture(GL_TEXTURE0);
        }
        private static void quad() { glBegin(GL_QUADS); glTexCoord2f(0,0);glVertex2f(-1,1); glTexCoord2f(1,0);glVertex2f(1,1); glTexCoord2f(1,1);glVertex2f(1,-1); glTexCoord2f(0,1);glVertex2f(-1,-1); glEnd(); }
        private void vertex(float x,float y,float u,float v,int color) {
            blockVertices.putFloat(x).putFloat(y).putFloat(u).putFloat(v);
            blockVertices.put((byte)(color>>>16)).put((byte)(color>>>8)).put((byte)color).put((byte)(color>>>24));
        }
        private void blockQuad(int x,int y,int w,int h,int tx,int tw,int th,int color) {
            if(w<=0 || h<=0) return;
            float u0=tx/2048f,u1=(tx+tw)/2048f,v1=th/128f;
            vertex(x,y,u0,0,color);vertex(x+w,y,u1,0,color);vertex(x+w,y+h,u1,v1,color);vertex(x,y+h,u0,v1,color);
        }
        private void drawBlocks(int sw,int sh) {
            long start=System.nanoTime(); int count=blockData==null?0:blockData.count();
            int quads=0; int[] entries=count==0?null:blockData.data();
            for(int i=0;i<count*BlockOverlayData.STRIDE;i+=BlockOverlayData.STRIDE) {
                int style=entries[i+4], h=entries[i+3], w=entries[i+2];
                int add=entries[i+5]>0?1:0;
                if(style>=0) add+=1+1+(h>1?1:0)+(h>2?1+(w>1?1:0):0)+((style>>>2)>0?1:0);
                quads=Math.addExact(quads,add);
            }
            int capacity=Math.multiplyExact(quads,80);
            if(capacity>0 && (blockVertices==null || blockVertices.capacity()<capacity)) {
                if(blockVertices!=null) { MemoryUtil.memFree(blockVertices); blockVertices=null; }
                blockVertices=allocateOverlay(capacity).order(java.nio.ByteOrder.nativeOrder());
            }
            blockBytes=0;
            blockDrawNanos=blockUploadNanos=0;
            if(count>0) {
                blockVertices.clear(); int[] a=entries;
                for(int i=0;i<count*BlockOverlayData.STRIDE;i+=BlockOverlayData.STRIDE) {
                    int x=a[i],y=a[i+1],w=a[i+2],h=a[i+3],style=a[i+4],alpha=a[i+5];
                    if(alpha>0) blockQuad(x,y,w,h,1664,1,1,(alpha<<24)|0x00ffbe14);
                    if(style<0) continue;
                    blockQuad(x,y,w,h,(style&3)*96,96,96,0xffffffff);
                    int outline=0x41242b30;
                    blockQuad(x,y,w,1,1664,1,1,outline);
                    if(h>1) blockQuad(x,y+h-1,w,1,1664,1,1,outline);
                    if(h>2) { blockQuad(x,y+1,1,h-2,1664,1,1,outline); if(w>1) blockQuad(x+w-1,y+1,1,h-2,1664,1,1,outline); }
                    int stage=style>>>2;
                    if(stage>0) blockQuad(x,y,w,h,384+(stage-1)*128,128,128,0xffffffff);
                }
                blockVertices.flip(); blockBytes=blockVertices.remaining();
                glBindTexture(GL_TEXTURE_2D,blockAtlas); glEnable(GL_TEXTURE_2D); glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
                glMatrixMode(GL_PROJECTION); glLoadIdentity(); glOrtho(0,sw,sh,0,-1,1); glMatrixMode(GL_MODELVIEW); glLoadIdentity();
                glBindBuffer(GL_ARRAY_BUFFER,blockVbo); blockStageNanos=System.nanoTime()-start;
                long uploadStart=System.nanoTime(); glBufferData(GL_ARRAY_BUFFER,blockVertices,GL_STREAM_DRAW); blockUploadNanos=System.nanoTime()-uploadStart;
                glEnableClientState(GL_VERTEX_ARRAY); glEnableClientState(GL_TEXTURE_COORD_ARRAY); glEnableClientState(GL_COLOR_ARRAY);
                glVertexPointer(2,GL_FLOAT,20,0L); glTexCoordPointer(2,GL_FLOAT,20,8L); glColorPointer(4,GL_UNSIGNED_BYTE,20,16L);
                long drawStart=System.nanoTime(); glDrawArrays(GL_QUADS,0,blockBytes/20); blockDrawNanos=System.nanoTime()-drawStart;
                glDisableClientState(GL_COLOR_ARRAY); glDisableClientState(GL_TEXTURE_COORD_ARRAY); glDisableClientState(GL_VERTEX_ARRAY); glBindBuffer(GL_ARRAY_BUFFER,0);
                glMatrixMode(GL_PROJECTION); glLoadIdentity(); glMatrixMode(GL_MODELVIEW); glLoadIdentity();
            } else blockStageNanos=System.nanoTime()-start;
        }
        private void drawPlayer(int sw, int sh) {
            if(player==null) return;
            glBindTexture(GL_TEXTURE_2D,player.crouching()?crouchingTexture:standingTexture);
            glEnable(GL_TEXTURE_2D); glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
            glColor4f(1,1,1,1);
            glMatrixMode(GL_PROJECTION); glLoadIdentity(); glOrtho(0,sw,sh,0,-1,1); glMatrixMode(GL_MODELVIEW); glLoadIdentity();
            double x=player.x(), y=player.y(), right=x+player.width(), bottom=y+player.height();
            float leftU=player.left()?1:0, rightU=player.left()?0:1;
            glBegin(GL_QUADS);
            glTexCoord2f(leftU,0); glVertex2d(x,y); glTexCoord2f(rightU,0); glVertex2d(right,y);
            glTexCoord2f(rightU,1); glVertex2d(right,bottom); glTexCoord2f(leftU,1); glVertex2d(x,bottom);
            glEnd();
            glMatrixMode(GL_PROJECTION); glLoadIdentity(); glMatrixMode(GL_MODELVIEW); glLoadIdentity();
        }
        @Override public void paintGL() {
            int w=Math.max(1,data.width()),h=Math.max(1,data.height()), n=w*h;
            long start=System.nanoTime();
            if(lighting!=null && lighting.shadows().size()>0) {
                var shadow=lighting.shadows();
                if(shadowBytes==null) shadowBytes=allocateOverlay(miningsim.render.ShadowMask.MAX_CELLS);
                shadowBytes.clear(); shadowBytes.put(shadow.cells(),0,shadow.size()).flip();
                glActiveTexture(GL_TEXTURE5); glBindTexture(GL_TEXTURE_2D,shadowTexture); glPixelStorei(GL_UNPACK_ALIGNMENT,1);
                if(shadowWidth!=shadow.width() || shadowHeight!=shadow.height()) {
                    glTexImage2D(GL_TEXTURE_2D,0,GL_LUMINANCE,shadow.width(),shadow.height(),0,GL_LUMINANCE,GL_UNSIGNED_BYTE,(ByteBuffer)null);
                    shadowWidth=shadow.width(); shadowHeight=shadow.height();
                }
                glTexSubImage2D(GL_TEXTURE_2D,0,0,0,shadow.width(),shadow.height(),GL_LUMINANCE,GL_UNSIGNED_BYTE,shadowBytes);
            }
            if(lighting!=null && lighting.hasProfile()) {
                int bytes=Math.multiplyExact(Math.multiplyExact(lighting.diffuse().width(),lighting.diffuse().height()),2);
                if(profileBytes==null || profileBytes.capacity()<bytes) {
                    if(profileBytes!=null) { MemoryUtil.memFree(profileBytes); profileBytes=null; }
                    profileBytes=allocateOverlay(bytes);
                }
                profileBytes.clear(); profileBytes.put(lighting.displayColumns(),0,bytes).flip();
                glActiveTexture(GL_TEXTURE4); glBindTexture(GL_TEXTURE_2D,profileTexture); glPixelStorei(GL_UNPACK_ALIGNMENT,1);
                if(profileWidth!=lighting.diffuse().width() || profileHeight!=lighting.diffuse().height()) {
                    glTexImage2D(GL_TEXTURE_2D,0,GL_LUMINANCE_ALPHA,lighting.diffuse().width(),lighting.diffuse().height(),0,GL_LUMINANCE_ALPHA,GL_UNSIGNED_BYTE,(ByteBuffer)null);
                    profileWidth=lighting.diffuse().width(); profileHeight=lighting.diffuse().height();
                }
                glTexSubImage2D(GL_TEXTURE_2D,0,0,0,profileWidth,profileHeight,GL_LUMINANCE_ALPHA,GL_UNSIGNED_BYTE,profileBytes);
            }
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
            program = contourProgram != 0 && waterDetail(camera) == WaterDetail.CONTOUR ? contourProgram : flatProgram;
            glViewport(0,0,getFramebufferWidth(),getFramebufferHeight()); glDisable(GL_BLEND); glUseProgram(program);
            unit(0,worldTexture,"cells"); unit(1,atlas,"patterns"); unit(2,sky,"skytex"); unit(3,rock,"rocktex");
            vec("origin",data.left(),data.top()); vec("extent",data.width(),data.height()); vec("camera",(float)camera.x(),(float)camera.y());
            vec("viewport",sw,sh); vec("framebuffer",getFramebufferWidth(),getFramebufferHeight()); glUniform1f(glGetUniformLocation(program,"zoom"),(float)camera.zoom());
            lightingUniforms(program,sw,sh); quad();
            if(lighting!=null && lighting.enabled()) {
                glUseProgram(layerProgram); glUniform1i(glGetUniformLocation(layerProgram,"layer"),0); lightingUniforms(layerProgram,sw,sh);
            } else glUseProgram(0);
            drawBlocks(sw,sh); drawPlayer(sw,sh); glUseProgram(0); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,overlayTexture); glEnable(GL_TEXTURE_2D);
            glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA); glColor4f(1,1,1,1); quad(); glDisable(GL_BLEND); glDisable(GL_TEXTURE_2D);
            check(); swapBuffers();
        }
        private static void check() { int e=glGetError(); if(e!=GL_NO_ERROR) throw new IllegalStateException("OpenGL error 0x"+Integer.toHexString(e)); }
        @Override protected void disposeGL() {
            if(worldBytes!=null) { MemoryUtil.memFree(worldBytes);worldBytes=null; }
            if(profileBytes!=null) { MemoryUtil.memFree(profileBytes);profileBytes=null; }
            if(shadowBytes!=null) { MemoryUtil.memFree(shadowBytes);shadowBytes=null; }
            if(shadowTexture!=0) glDeleteTextures(shadowTexture);
            shadowTexture=shadowWidth=shadowHeight=0;
            if(profileTexture!=0) glDeleteTextures(profileTexture);
            if(layerProgram!=0) glDeleteProgram(layerProgram);
            if(flatProgram!=0) glDeleteProgram(flatProgram);
            if(contourProgram!=0) glDeleteProgram(contourProgram);
            program=flatProgram=contourProgram=0;
            profileTexture=profileWidth=profileHeight=layerProgram=0; lighting=null;
            overlayStaging.close();
            if(blockVertices!=null) { MemoryUtil.memFree(blockVertices);blockVertices=null; }
            if(standingTexture!=0) glDeleteTextures(standingTexture);
            if(crouchingTexture!=0) glDeleteTextures(crouchingTexture);
            standingTexture=crouchingTexture=0; player=null;
            blockData=null; blockVbo=blockAtlas=blockBytes=0;
            ww=wh=ow=oh=0; GL.setCapabilities(null);
        }
    }
}
