package miningsim;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javax.swing.JFrame;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;
import miningsim.app.SimulationControl;
import miningsim.app.FixedTickOwner;
import miningsim.app.Camera2D;
import miningsim.app.Brush;
import miningsim.app.ToolGeometry;
import miningsim.app.CellTool;
import miningsim.app.StructuralSimulationController;
import miningsim.app.InteractiveSession;
import miningsim.app.SandboxSessionFactory;
import miningsim.render.CrackOverlay;
import miningsim.render.FragmentOverlay;
import miningsim.render.CoupledDiagnosticsOverlay;
import miningsim.render.LifecycleDiagnosticsOverlay;
import miningsim.structural.RockReferenceScenes;
import miningsim.structural.RestingStackFixture;
import miningsim.render.Java2DRenderer;
import miningsim.render.BlockDamageMasks;
import miningsim.block.Mining;
import miningsim.visual.BlockDamage;
import miningsim.render.Renderer;
import miningsim.persistence.WorldIO;
import miningsim.persistence.FixedSessionIO;
import miningsim.world.Material;
import miningsim.world.World;
import miningsim.block.FixedBlockSession;
import miningsim.generation.WorldGenerationConfig;
import miningsim.generation.WorldGenerator;

public final class Main {
    public static void main(String[] args) {
        launch(null);
    }

    public static void launch(java.util.function.Supplier<BridgeSurface> bridgeFactory) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Mining Sim — Falling Sand Sandbox");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            Sandbox sandbox = new Sandbox();
            if (bridgeFactory != null) sandbox.installBridge(bridgeFactory);
            frame.add(sandbox, java.awt.BorderLayout.CENTER);
            frame.add(sandbox.controlsPanel(), java.awt.BorderLayout.NORTH);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setExtendedState(frame.getExtendedState() | JFrame.MAXIMIZED_BOTH);
            frame.setVisible(true);
        });
    }

    static final class Sandbox extends JPanel {
        private static final long TICK = 1_000_000_000L / 60;
        private static final BasicStroke CURSOR_OUTER=new BasicStroke(3), CURSOR_INNER=new BasicStroke(1);
        private static final Color[] ORE_COLORS = oreColors();
        private static Color[] oreColors() {
            var colors=new Color[226];
            for(int i=0;i<colors.length;i++) colors[i]=new Color(255,190,20,i);
            return colors;
        }
        private World world = new World(400, 300, World.Mode.BEDROCK_ENABLED);
        private InteractiveSession session;
        private FixedBlockSession fixed;
        private final FixedTickOwner fixedTickOwner = new FixedTickOwner();
        private int rockBlockSizeCells = miningsim.block.FixedBlockWorld.DEFAULT_BLOCK_SIZE;
        private SimulationControl control;
        private Renderer renderer = new Java2DRenderer(world.width(), world.height());
        private final BlockDamageMasks damageMasks = new BlockDamageMasks();
        private final Camera2D camera = new Camera2D();
        private final miningsim.app.PlayerCamera playerCamera = new miningsim.app.PlayerCamera(camera);
        private final Timer timer;
        private final java.util.function.BiPredicate<String,String> replacementConfirmation;
        private Material brush = Material.SAND;
        private CellTool cellTool=CellTool.BRUSH;
        private int pointerX,pointerY;
        private boolean pointerVisible;
        private boolean pointerSuppressed;
        private long previous = System.nanoTime(), accumulator, statsStart = previous;
        private int frames, ticks, fps, tps;
        private boolean left, right;
        private boolean blockedPlayerMouse;
        private int strokeX,strokeY; private boolean strokeStarted;
        private int hoverX=-1,hoverY=-1;
        private boolean panLeft, panRight, panUp, panDown;
        private StructuralSimulationController structural;
        private boolean diagnostics;
        private boolean spawningPlayer;
        private boolean playerLeft, playerRight, playerSpace, playerRun, blockedPlayerRun, shiftDown;
        private boolean playerCrouch, blockedPlayerCrouch, ctrlDown;
        private boolean blockedPlayerLeft, blockedPlayerRight, blockedPlayerSpace;
        private boolean playerUp, playerDown, blockedPlayerUp, blockedPlayerDown;
        private boolean pauseKeyDown;
        private String playerMessage="";
        private miningsim.app.InteractionMode interactionMode=miningsim.app.InteractionMode.EDIT;
        private miningsim.app.InteractionMode sandboxInteractionMode=miningsim.app.InteractionMode.EDIT;
        private final ModeToolbar modeToolbar;
        private final MaterialPalette materialPalette;
        private final DumpPalette dumpPalette;
        private final javax.swing.JScrollPane dumpScroll;
        private Material dumpMaterial;
        private FixedBlockSession dumpSummarySession;
        private miningsim.block.CollectedMaterialStore.Summary dumpSummary = new miningsim.block.CollectedMaterialStore.Summary(0,java.util.List.of());
        private final javax.swing.JScrollPane paletteScroll;
        private final JPanel controlsPanel;
        private JPanel inventoryOverlay;
        private boolean catalogOpen;
        private boolean inventoryWasPaused;
        private int oreOverlay;
        private int sceneIndex = -1;
        private String sceneName = "";
        private Long generationSeed;
        private int viewportWidth, viewportHeight;
        private miningsim.block.CollectedMaterialStore.Summary hudSummary;
        private java.util.List<String> hudLines = java.util.List.of();
        private java.util.List<String> wrappedHudLines = java.util.List.of();
        private int hudWrapWidth = -1;
        private BridgeSurface bridge;
        private java.awt.image.BufferedImage bridgeFrame;
        private long frameNanos;
        private long presentNanos;
        private final miningsim.render.VisibleWorldData visibleWorld = new miningsim.render.VisibleWorldData();
        private long worldPrepareNanos;
        private final miningsim.render.BlockOverlayData gpuBlocks = new miningsim.render.BlockOverlayData();
        private long blockPrepareNanos;
        private boolean overlayProfiling;
        private boolean nativeLighting = true;
        private boolean lightingKeyDown;
        private boolean nativeShadows = true, shadowKeyDown;
        private final miningsim.render.LightingFrame lightingFrame = new miningsim.render.LightingFrame();
        private long profileReportAt;
        static final class OverlayProfile {
            long clear, grit, blocks, blockF9, seams, cracks, player, other;
            int visited, visible, seamCount, crackCount, gritCount, blockF9Count, oreMode;
            boolean diagnostics;
            void reset() { clear=grit=blocks=blockF9=seams=cracks=player=other=0; visited=visible=seamCount=crackCount=gritCount=blockF9Count=oreMode=0; diagnostics=false; }
        }
        private final OverlayProfile overlayProfile = new OverlayProfile();
        void overlayProfiling(boolean enabled) { overlayProfiling=enabled; overlayProfile.reset(); profileReportAt=0; }
        OverlayProfile overlayProfile() { return overlayProfile; }
        private java.util.function.Consumer<Throwable> bridgeFailureNotice = failure -> JOptionPane.showMessageDialog(this,
                "GPU backend unavailable; continuing with Java2D.\n" + failure, "GPU error", JOptionPane.WARNING_MESSAGE);

        void installBridge(java.util.function.Supplier<BridgeSurface> factory) {
            try {
                bridge = java.util.Objects.requireNonNull(factory.get());
                var surface = bridge.component();
                surface.setFocusable(false);
                for (var listener : getMouseListeners()) surface.addMouseListener(listener);
                for (var listener : getMouseMotionListeners()) surface.addMouseMotionListener(listener);
                for (var listener : getMouseWheelListeners()) surface.addMouseWheelListener(listener);
                add(surface);
                doLayout();
            } catch (RuntimeException | LinkageError failure) {
                bridgeFailed(failure);
            }
        }

        private void bridgeFailed(Throwable failure) {
            failure.printStackTrace();
            lightingFrame.resetPresentation();
            if (bridge != null) {
                try { remove(bridge.component()); } catch (RuntimeException | LinkageError cleanup) { failure.addSuppressed(cleanup); }
            }
            bridge = null;
            bridgeFrame = null;
            if (inventoryOverlay != null) inventoryOverlay.setMixingCutoutShape(null);
            revalidate(); repaint();
            bridgeFailureNotice.accept(failure);
        }

        void bridgeFailureNotice(java.util.function.Consumer<Throwable> notice) { bridgeFailureNotice = notice; }
        boolean bridgeActive() { return bridge != null; }

        java.awt.image.BufferedImage composeBridgeFrame() {
            if (bridgeFrame == null || bridgeFrame.getWidth() != getWidth() || bridgeFrame.getHeight() != getHeight())
                bridgeFrame = new java.awt.image.BufferedImage(getWidth(), getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
            long start = System.nanoTime();
            var g = bridgeFrame.createGraphics();
            try { paintFrame(g); paintBridgeModalShade(g); } finally { g.dispose(); }
            frameNanos = System.nanoTime() - start;
            return bridgeFrame;
        }

        void presentBridge() {
            if (bridge == null || getWidth() <= 0 || getHeight() <= 0) return;
            try {
                if (bridge instanceof NativeWorldSurface nativeSurface) {
                    long start = System.nanoTime();
                    visibleWorld.prepare(world, fixed == null ? null : fixed.geologyProfile(), camera, getWidth(), getHeight());
                    var player = fixed == null ? null : fixed.player();
                    lightingFrame.prepare(nativeLighting, nativeShadows, !playerMode(), world, fixed == null ? null : fixed.geologyProfile(), player, camera, getWidth(), getHeight(), fixed==null ? rockBlockSizeCells : fixed.blocks().rockBlockSizeCells());
                    worldPrepareNanos = System.nanoTime() - start;
                    var overlay = composeNativeOverlay();
                    start = System.nanoTime();
                    if (fixed != null && session != null) throw new IllegalStateException("Cannot compose player and historical session layers together");
                    var sprite = miningsim.render.PlayerSprite.prepare(player, camera, getWidth(), getHeight());
                    nativeSurface.presentWorld(visibleWorld, camera, overlay, gpuBlocks, sprite, lightingFrame);
                    presentNanos = System.nanoTime() - start;
                    if (overlayProfiling && System.nanoTime() >= profileReportAt) {
                        profileReportAt = System.nanoTime() + 1_000_000_000L;
                        var p=overlayProfile;
                        System.out.printf(Locale.ROOT,"Overlay CPU profile ms: clear %.3f | block preparation %.3f | GRIT preparation %.3f | player %.3f | other %.3f | total %.3f%nBlocks visited %d visible %d GPU seams %d cracks %d block F9 %d GRIT F9 %d | F9 %d | F3 %s | viewport %dx%d zoom %.3f | FPS %d TPS %d | block stage/upload/draw CPU %.3f/%.3f/%.3f (%d B) | copy %.3f upload CPU %.3f presentation CPU %.3f | GPU unknown%n",p.clear/1e6,p.blocks/1e6,p.grit/1e6,p.player/1e6,p.other/1e6,frameNanos/1e6,p.visited,p.visible,p.seamCount,p.crackCount,p.blockF9Count,p.gritCount,p.oreMode,p.diagnostics,getWidth(),getHeight(),camera.zoom(),fps,tps,nativeSurface.blockStageNanos()/1e6,nativeSurface.blockUploadNanos()/1e6,nativeSurface.blockDrawNanos()/1e6,nativeSurface.blockTransferBytes(),nativeSurface.overlayCopyNanos()/1e6,nativeSurface.overlayUploadNanos()/1e6,presentNanos/1e6);
                    }
                    return;
                }
                var frame = composeBridgeFrame();
                long start = System.nanoTime();
                bridge.present(frame);
                presentNanos = System.nanoTime() - start;
            } catch (RuntimeException | LinkageError failure) {
                bridgeFailed(failure);
            }
        }

        java.awt.image.BufferedImage composeNativeOverlay() {
            if (bridgeFrame == null || bridgeFrame.getWidth() != getWidth() || bridgeFrame.getHeight() != getHeight())
                bridgeFrame = new java.awt.image.BufferedImage(getWidth(), getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
            long start = System.nanoTime();
            var g = bridgeFrame.createGraphics();
            try {
                if (overlayProfiling) overlayProfile.reset();
                long clearStart = overlayProfiling ? System.nanoTime() : 0;
                g.setComposite(java.awt.AlphaComposite.Clear);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setComposite(java.awt.AlphaComposite.SrcOver);
                if (overlayProfiling) overlayProfile.clear = System.nanoTime()-clearStart;
                gpuBlocks.clear();
                blockPrepareNanos=0;
                paintFrame(g, false);
                paintBridgeModalShade(g);
            } finally { g.dispose(); }
            frameNanos = System.nanoTime() - start;
            if (overlayProfiling) {
                var p=overlayProfile;
                p.other=Math.max(0,frameNanos-p.clear-p.grit-p.blocks-p.blockF9-p.seams-p.cracks-p.player);
            }
            return bridgeFrame;
        }

        private void paintBridgeModalShade(Graphics g) {
            if (bridge != null && inventoryOverlay != null) {
                g.setColor(new Color(0,0,0,80));
                g.fillRect(0,0,getWidth(),getHeight());
            }
        }

        private SimulationControl fixedControl(FixedBlockSession target) {
            return new SimulationControl(()->fixedTickOwner.tick(target::tick));
        }
        private void selectMining(boolean active,int x,int y) {
            var target=fixed;
            if(target!=null) target.enqueue(()->target.mining().select(active,x,y));
        }
        private void selectCollection(boolean active,int x,int y) {
            var target=fixed;
            if(target!=null) target.enqueue(()->target.collectionController().select(active,x,y));
        }
        private void selectDump(boolean active,int x,int y) {
            var target=fixed; var material=dumpMaterial;
            if(target!=null) target.enqueue(()->target.dumpController().select(active,x,y,material));
        }
        private long dumpCount(Material material) {
            if(material==null) return 0;
            return dumpSummary.stacks().stream().filter(s->s.material()==material).mapToLong(s->s.count()).findFirst().orElse(0);
        }
        private void publishDumpSummary() {
            var target=fixed;
            if(target!=dumpSummarySession) { dumpMaterial=null; dumpSummarySession=target; }
            var holder=new miningsim.block.CollectedMaterialStore.Summary[1];
            if(target!=null) fixedTickOwner.tick(()->holder[0]=(target.gameMode()==FixedBlockSession.GameMode.PLAYER && target.playerInventory()!=null ? target.playerInventory() : target.collectedMaterials()).summary());
            else holder[0]=new miningsim.block.CollectedMaterialStore.Summary(0,java.util.List.of());
            if(!holder[0].equals(dumpSummary)) {
                dumpSummary=holder[0];
                if(dumpMaterial!=null && dumpCount(dumpMaterial)==0) { endInteraction(); dumpMaterial=null; }
                dumpPalette.showState(dumpSummary,dumpMaterial);
            }
        }
        private void selectDumpMaterial(Material material) {
            if(inventoryOverlay!=null) return;
            if(dumpCount(material)==0 || material==dumpMaterial) return;
            endInteraction(); dumpMaterial=material; dumpPalette.showState(dumpSummary,dumpMaterial); repaint();
        }
        private void endInteraction() {
            if(playerMode() && left) blockedPlayerMouse=true;
            left=right=strokeStarted=false;
            var target=fixed;
            if(target!=null) target.enqueue(()-> { target.cancelPlayerMining(); target.cancelPlayerCollect(); target.cancelPlayerDump(); target.mining().stop(); target.collectionController().stop(); target.dumpController().stop(); target.blocks().releaseStroke(); });
        }
        private boolean playerMode() { return fixed!=null && fixed.gameMode()==FixedBlockSession.GameMode.PLAYER; }
        private miningsim.app.InteractionMode displayMode() {
            if (!playerMode()) return interactionMode;
            return switch (fixed.playerAction()) {
                case MINING -> miningsim.app.InteractionMode.MINING;
                case COLLECT -> miningsim.app.InteractionMode.COLLECT;
                case DUMP -> miningsim.app.InteractionMode.DUMP;
                case NONE -> null;
            };
        }
        private void cancelPlayerDumpSelection() {
            var target=fixed;
            if(target!=null) { target.enqueue(target::clearPlayerDumpSelection); fixedTickOwner.tick(target::applyCommandsAtSaveBarrier); }
            dumpMaterial=null;
        }
        private void leavePlayerForReplacement() {
            if(playerMode()) { endInteraction(); cancelPlayerDumpSelection(); interactionMode=sandboxInteractionMode; }
        }
        private void updatePlayerCamera() {
            playerCamera.update(fixed, playerMode(), fixed==null?null:fixed.player(), getWidth(), getHeight());
        }
        private void sendPlayerInput(boolean jump) {
            var target=fixed;
            if(target==null || !playerMode() || control.paused()) return;
            boolean l=playerLeft, r=playerRight, u=playerUp, d=playerDown, run=playerRun, crouch=playerCrouch;
            target.enqueue(()->target.playerInput(l,r,u,d,jump,run,crouch));
        }
        private void clearPlayerInput() {
            blockedPlayerLeft |= playerLeft; blockedPlayerRight |= playerRight; blockedPlayerSpace |= playerSpace;
            blockedPlayerUp |= playerUp; blockedPlayerDown |= playerDown;
            blockedPlayerRun |= shiftDown;
            blockedPlayerCrouch |= ctrlDown;
            playerLeft=playerRight=playerSpace=playerRun=playerCrouch=false;
            playerUp=playerDown=false;
            var target=fixed;
            if(target!=null) {
                target.enqueue(target::clearPlayerInput);
                fixedTickOwner.tick(target::applyCommandsAtSaveBarrier);
            }
        }
        private void toggleGameMode() {
            if(fixed==null || inventoryOverlay!=null) return;
            clearPlayerInput(); endInteraction(); spawningPlayer=false;
            var target=fixed;
            var next=playerMode()?FixedBlockSession.GameMode.SANDBOX:FixedBlockSession.GameMode.PLAYER;
            if(next==FixedBlockSession.GameMode.PLAYER) { sandboxInteractionMode=interactionMode; interactionMode=miningsim.app.InteractionMode.MINING; }
            else interactionMode=sandboxInteractionMode;
            target.enqueue(()->target.setGameMode(next));
            fixedTickOwner.tick(target::applyCommandsAtSaveBarrier);
            dumpMaterial=null; publishDumpSummary();
            panLeft=panRight=panUp=panDown=false; updatePlayerCamera();
            syncModeToolbar(); requestFocusInWindow(); repaint();
        }
        private void togglePause() {
            clearPlayerInput(); if(playerMode()) { endInteraction(); if(!control.paused()) cancelPlayerDumpSelection(); } control.togglePause(); accumulator=0;
            syncModeToolbar(); requestFocusInWindow(); repaint();
        }
        private void endInteractionForDialog() {
            clearPlayerInput();
            spawningPlayer=false;
            endInteraction();
            var target=fixed;
            if(target!=null) fixedTickOwner.tick(target::applyCommandsAtSaveBarrier);
        }
        void changeMode(miningsim.app.InteractionMode next) {
            if(inventoryOverlay!=null || playerMode()) return;
            spawningPlayer=false;
            if((next==miningsim.app.InteractionMode.COLLECT || next==miningsim.app.InteractionMode.DUMP) && fixed==null) return;
            if(next==interactionMode) { syncModeToolbar(); repaint(); return; }
            dumpMaterial=null;
            if(next==miningsim.app.InteractionMode.DUMP) {
                publishDumpSummary();
            }
            endInteraction(); interactionMode=next; syncModeToolbar(); repaint();
        }
        private void syncModeToolbar() {
            updatePlayerCamera();
            modeToolbar.showMode(interactionMode, fixed!=null);
            modeToolbar.modalState(inventoryOverlay!=null && !catalogOpen, catalogOpen, fixed!=null);
            modeToolbar.playerState(spawningPlayer, fixed!=null && fixed.player()!=null, fixed!=null && inventoryOverlay==null);
            boolean playerMode=playerMode();
            modeToolbar.activeItemState(playerMode, playerMode ? fixed.activeTool() : null, fixed!=null && inventoryOverlay==null);
            modeToolbar.gameState(playerMode, fixed!=null && fixed.player()!=null && inventoryOverlay==null, control!=null && control.paused());
            modeToolbar.gameModal(inventoryOverlay!=null);
            modeToolbar.sandboxEnabled(!playerMode);
            materialPalette.showState(brush,cellTool,fixed!=null);
            boolean visible=!playerMode && interactionMode==miningsim.app.InteractionMode.EDIT;
            if(paletteScroll.isVisible()!=visible) { paletteScroll.setVisible(visible); controlsPanel.revalidate(); }
            boolean dumpVisible=!playerMode && interactionMode==miningsim.app.InteractionMode.DUMP;
            dumpPalette.showState(dumpSummary,dumpMaterial);
            if(dumpScroll.isVisible()!=dumpVisible) { dumpScroll.setVisible(dumpVisible); controlsPanel.revalidate(); }
        }
        ModeToolbar modeToolbar() { return modeToolbar; }
        JPanel controlsPanel() { return controlsPanel; }
        MaterialPalette materialPalette() { return materialPalette; }
        DumpPalette dumpPalette() { return dumpPalette; }
        javax.swing.JScrollPane dumpScroll() { return dumpScroll; }
        javax.swing.JScrollPane paletteScroll() { return paletteScroll; }
        private void selectMaterial(Material next) {
            if(inventoryOverlay!=null || playerMode()) return;
            spawningPlayer=false;
            if(next==null || fixed==null && next!=Material.STONE && next.isFixedRock()) return;
            if(brush!=next) { endInteraction(); brush=next; }
            syncModeToolbar(); repaint();
        }
        private void selectTool(CellTool next) {
            if(inventoryOverlay!=null || playerMode()) return;
            spawningPlayer=false;
            if(cellTool!=next) { endInteraction(); cellTool=next; }
            syncModeToolbar(); repaint();
        }

        Sandbox() { this(true, miningsim.block.FixedBlockWorld.DEFAULT_BLOCK_SIZE); }
        Sandbox(boolean startTimer) { this(startTimer, miningsim.block.FixedBlockWorld.DEFAULT_BLOCK_SIZE); }
        Sandbox(boolean startTimer,int blockSize) { this(startTimer,blockSize,null); }
        Sandbox(boolean startTimer,int blockSize,java.util.function.BiPredicate<String,String> confirmation) {
            replacementConfirmation=confirmation;
            rockBlockSizeCells=blockSize;
            fixed=new FixedBlockSession(world,12345,blockSize);
            modeToolbar=new ModeToolbar(this::changeMode, this::requestFocusInWindow);
            modeToolbar.addInventory(this::toggleInventory);
            modeToolbar.addCatalog(this::toggleCatalog);
            modeToolbar.addPlayerControls(this::startPlayerSpawn,this::removePlayer);
            modeToolbar.addGameControls(this::toggleGameMode,this::togglePause);
            materialPalette=new MaterialPalette(this::selectMaterial,this::selectTool,this::requestFocusInWindow);
            dumpPalette=new DumpPalette(this::selectDumpMaterial,this::requestFocusInWindow);
            dumpScroll=new javax.swing.JScrollPane(dumpPalette,javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
            dumpScroll.setBorder(null); dumpScroll.setPreferredSize(new Dimension(800,110)); dumpScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE,110));
            paletteScroll=new javax.swing.JScrollPane(materialPalette,javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
            paletteScroll.setBorder(null);
            paletteScroll.setPreferredSize(new Dimension(800,materialPalette.getPreferredSize().height));
            paletteScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE,300));
            paletteScroll.getViewport().addComponentListener(new ComponentAdapter() {
                private int width=-1;
                @Override public void componentResized(ComponentEvent e) {
                    int next=paletteScroll.getViewport().getWidth();
                    if(next==width || next<=0) return;
                    width=next; materialPalette.resizeForWidth(next);
                    int height=Math.min(300,materialPalette.getPreferredSize().height);
                    paletteScroll.setPreferredSize(new Dimension(800,height));
                    controlsPanel.revalidate();
                }
            });
            controlsPanel=new JPanel(); controlsPanel.setLayout(new javax.swing.BoxLayout(controlsPanel,javax.swing.BoxLayout.Y_AXIS));
            var modeScroll=new javax.swing.JScrollPane(modeToolbar,javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
            modeScroll.setBorder(null); modeScroll.setPreferredSize(new Dimension(800,110)); modeScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE,110));
            controlsPanel.add(modeScroll); controlsPanel.add(paletteScroll); controlsPanel.add(dumpScroll);
            syncModeToolbar();
            control=fixedControl(fixed);
            setLayout(null);
            setPreferredSize(new Dimension(800, 600));
            setFocusable(true);
            for(int key:new int[]{KeyEvent.VK_I,KeyEvent.VK_K,KeyEvent.VK_ESCAPE}) {
                String action="inventoryKey"+key;
                getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW).put(javax.swing.KeyStroke.getKeyStroke(key,0),action);
                getActionMap().put(action,new javax.swing.AbstractAction() {
                    @Override public void actionPerformed(java.awt.event.ActionEvent e) {
                        if(key==KeyEvent.VK_K) toggleCatalog();
                        else if(key==KeyEvent.VK_I) toggleInventory();
                        else if(inventoryOverlay!=null) closeOverlay();
                        else if(playerMode() && fixed.selectedDumpMaterial()!=null) { endInteraction(); cancelPlayerDumpSelection(); syncModeToolbar(); repaint(); }
                        else { spawningPlayer=false; syncModeToolbar(); repaint(); }
                    }
                });
            }
            addComponentListener(new ComponentAdapter() {
                @Override public void componentResized(ComponentEvent e) {
                    int width=getWidth(), height=getHeight();
                    camera.resizeViewport(viewportWidth,viewportHeight,width,height);
                    viewportWidth=width; viewportHeight=height;
                    updatePlayerCamera();
                    if(pointerVisible) {
                        hoverX=(int)Math.floor(camera.screenToWorldX(pointerX));
                        hoverY=(int)Math.floor(camera.screenToWorldY(pointerY));
                        if(!playerMode() && left && interactionMode==miningsim.app.InteractionMode.COLLECT) selectCollection(true,hoverX,hoverY);
                        if(!playerMode() && left && interactionMode==miningsim.app.InteractionMode.DUMP) selectDump(true,hoverX,hoverY);
                        if(!playerMode() && left && interactionMode==miningsim.app.InteractionMode.MINING) selectMining(true,hoverX,hoverY);
                    }
                    repaint();
                }
            });
            MouseAdapter mouse = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    if(inventoryOverlay!=null) return;
                    requestFocusInWindow();
                    if(playerMode()) {
                        pointerSuppressed=false; pointer(e);
                        if(SwingUtilities.isLeftMouseButton(e) && !control.paused() && !blockedPlayerMouse && !left) {
                            left=true; var target=fixed; double x=camera.screenToWorldX(pointerX), y=camera.screenToWorldY(pointerY);
                            int cx=hoverX,cy=hoverY;
                            target.enqueue(()-> { switch(target.playerAction()) {
                                case MINING -> target.playerMiningPress(x,y);
                                case COLLECT -> target.playerCollectPress(cx,cy);
                                case DUMP -> target.playerDumpPress(cx,cy,target.selectedDumpMaterial());
                                case NONE -> { }
                            } });
                        }
                        repaint(); return;
                    }
                    // An explicit new press begins a new interaction, even while focus is being restored.
                    pointerSuppressed=false;
                    pointer(e);
                    if(spawningPlayer) {
                        if(SwingUtilities.isLeftMouseButton(e)) confirmPlayerSpawn();
                        return;
                    }
                    if (SwingUtilities.isMiddleMouseButton(e) && session!=null && session.isCoupled()) {
                        var target=session; int x=(int)Math.floor(camera.screenToWorldX(e.getX())),y=(int)Math.floor(camera.screenToWorldY(e.getY()));
                        session.enqueue(()->target.selectRock(x,y));
                        repaint(); return;
                    }
                    if (SwingUtilities.isLeftMouseButton(e)) left = true;
                    if (SwingUtilities.isRightMouseButton(e)) right = true;
                    strokeStarted=false;
                    paintAt(e);
                }
                @Override public void mouseReleased(MouseEvent e) {
                    if(SwingUtilities.isLeftMouseButton(e)) { blockedPlayerMouse=false; var target=fixed; if(target!=null) target.enqueue(()-> { target.playerMiningRelease(); target.playerCollectRelease(); target.playerDumpRelease(); }); }
                    if(playerMode() && SwingUtilities.isLeftMouseButton(e)) {
                        left=false; repaint(); return;
                    }
                    if(inventoryOverlay!=null) return;
                    if (SwingUtilities.isLeftMouseButton(e)) left = false;
                    if (SwingUtilities.isRightMouseButton(e)) right = false;
                    if(fixed!=null && interactionMode==miningsim.app.InteractionMode.MINING) selectMining(left,hoverX,hoverY);
                    if(fixed!=null && interactionMode==miningsim.app.InteractionMode.COLLECT && SwingUtilities.isLeftMouseButton(e)) selectCollection(false,hoverX,hoverY);
                    if(fixed!=null && interactionMode==miningsim.app.InteractionMode.DUMP && SwingUtilities.isLeftMouseButton(e)) selectDump(false,hoverX,hoverY);
                    if(fixed!=null) { var target=fixed; target.enqueue(()->target.blocks().releaseStroke()); strokeStarted=false; }
                }
                @Override public void mouseDragged(MouseEvent e) { if(inventoryOverlay==null) { if(playerMode()) { pointer(e); repaint(); } else paintAt(e); } }
                @Override public void mouseMoved(MouseEvent e) { if(inventoryOverlay!=null) return; pointer(e); if(!playerMode() && !spawningPlayer && fixed!=null && interactionMode==miningsim.app.InteractionMode.MINING) selectMining(left,hoverX,hoverY); if(spawningPlayer) repaint(); }
                @Override public void mouseExited(MouseEvent e) { if(inventoryOverlay!=null) return; pointerVisible=false; hoverX=hoverY=-1; endInteraction(); repaint(); }
                @Override public void mouseWheelMoved(MouseWheelEvent e) {
                    if(inventoryOverlay!=null) return;
                    requestFocusInWindow();
                    playerCamera.zoomAt(camera.zoom() * Math.pow(1.2, -e.getPreciseWheelRotation()), e.getX(), e.getY());
                    updatePlayerCamera();
                    pointer(e);
                    if(!playerMode() && left && pointerVisible && interactionMode==miningsim.app.InteractionMode.COLLECT) selectCollection(true,hoverX,hoverY);
                    if(!playerMode() && left && pointerVisible && interactionMode==miningsim.app.InteractionMode.DUMP) selectDump(true,hoverX,hoverY);
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
            addMouseWheelListener(mouse);
            addFocusListener(new FocusAdapter() {
                @Override public void focusLost(FocusEvent e) {
                    pauseKeyDown=false;
                    clearPlayerInput();
                    if(inventoryOverlay!=null) return;
                    spawningPlayer=false; syncModeToolbar();
                    if(playerMode() && left) blockedPlayerMouse=true;
                    panLeft = panRight = panUp = panDown = left = right = false;
                    pointerSuppressed=true; pointerVisible=false; hoverX=hoverY=-1; strokeStarted=false; lightingKeyDown=false; shadowKeyDown=false;
                    endInteraction(); if(playerMode()) cancelPlayerDumpSelection(); repaint();
                }
                @Override public void focusGained(FocusEvent e) { pointerSuppressed=false; }
            });
            addKeyListener(new KeyAdapter() {
                @Override public void keyPressed(KeyEvent e) {
                    if(e.getKeyCode()==KeyEvent.VK_I) { toggleInventory(); e.consume(); return; }
                    if(e.getKeyCode()==KeyEvent.VK_K) { toggleCatalog(); e.consume(); return; }
                    if(inventoryOverlay!=null) { if(e.getKeyCode()==KeyEvent.VK_ESCAPE) closeOverlay(); e.consume(); return; }
                    if(e.getKeyCode()==KeyEvent.VK_ESCAPE && playerMode() && fixed.selectedDumpMaterial()!=null) { endInteraction(); cancelPlayerDumpSelection(); syncModeToolbar(); repaint(); return; }
                    if(e.getKeyCode()==KeyEvent.VK_ESCAPE && spawningPlayer) { spawningPlayer=false; syncModeToolbar(); repaint(); return; }
                    if(e.getKeyCode()==KeyEvent.VK_CONTROL) {
                        if(!ctrlDown) { ctrlDown=true; if(playerMode() && !control.paused() && !blockedPlayerCrouch) { playerCrouch=true; sendPlayerInput(false); } else blockedPlayerCrouch=true; }
                        return;
                    }
                    if ((e.getModifiersEx() & InputEvent.CTRL_DOWN_MASK) != 0 && (!playerMode() || e.getKeyCode()==KeyEvent.VK_S || e.getKeyCode()==KeyEvent.VK_O)) {
                        if (e.getKeyCode() == KeyEvent.VK_S) chooseFile(true);
                        else if (e.getKeyCode() == KeyEvent.VK_O) chooseFile(false);
                        return;
                    }
                    if(e.getKeyCode()>=KeyEvent.VK_0 && e.getKeyCode()<=KeyEvent.VK_9) {
                        var selected=miningsim.app.BrushKeys.select(e.getKeyCode(),e.isShiftDown());
                        if(interactionMode!=miningsim.app.InteractionMode.DUMP) selectMaterial(selected);
                        return;
                    }
                    switch (e.getKeyCode()) {
                        case KeyEvent.VK_P -> { if(!pauseKeyDown) { pauseKeyDown=true; togglePause(); } }
                        case KeyEvent.VK_A -> { if(playerMode() && !control.paused() && !playerLeft && !blockedPlayerLeft) { playerLeft=true; sendPlayerInput(false); } }
                        case KeyEvent.VK_D -> { if(playerMode() && !control.paused() && !playerRight && !blockedPlayerRight) { playerRight=true; sendPlayerInput(false); } }
                        case KeyEvent.VK_W -> { if(playerMode() && !control.paused() && !playerUp && !blockedPlayerUp) { playerUp=true; sendPlayerInput(false); } }
                        case KeyEvent.VK_S -> { if(playerMode() && !control.paused() && !playerDown && !blockedPlayerDown) { playerDown=true; sendPlayerInput(false); } }
                        case KeyEvent.VK_SHIFT -> { if(!shiftDown) { shiftDown=true; if(playerMode() && !control.paused() && !blockedPlayerRun) { playerRun=true; sendPlayerInput(false); } else blockedPlayerRun=true; } }
                        case KeyEvent.VK_SPACE -> {
                            if(playerMode()) { if(!playerSpace && !blockedPlayerSpace) { playerSpace=true; if(!control.paused()) sendPlayerInput(true); } }
                            else togglePause();
                        }
                        case KeyEvent.VK_N -> { if (control.singleStep()) { ticks++; updatePlayerCamera(); if(interactionMode==miningsim.app.InteractionMode.DUMP) publishDumpSummary(); } }
                        case KeyEvent.VK_F1 -> changeMode(miningsim.app.InteractionMode.EDIT);
                        case KeyEvent.VK_F2, KeyEvent.VK_M -> changeMode(miningsim.app.InteractionMode.MINING);
                        case KeyEvent.VK_F5, KeyEvent.VK_G -> changeMode(miningsim.app.InteractionMode.COLLECT);
                        case KeyEvent.VK_F6 -> changeMode(miningsim.app.InteractionMode.DUMP);
                        case KeyEvent.VK_B -> { if(interactionMode==miningsim.app.InteractionMode.EDIT) selectTool(cellTool.toggle()); }
                        case KeyEvent.VK_F3 -> { diagnostics = !diagnostics; var target=session; boolean enabled=diagnostics; if(target!=null) target.enqueue(()->target.enableProfiling(enabled)); }
                        case KeyEvent.VK_F4 -> chooseReferenceScene();
                        case KeyEvent.VK_F10 -> { if (session!=null && session.isCoupled()) { var target=session; session.enqueue(()-> { if(target.extractSelected()!=miningsim.fragment.ExtractionCommit.Status.COMMITTED) java.awt.Toolkit.getDefaultToolkit().beep(); }); } }
                        case KeyEvent.VK_C -> resetWorld();
                        case KeyEvent.VK_F11 -> { if(session!=null) session.resume(); }
                        case KeyEvent.VK_F7 -> switchRockBlockSize();
                        case KeyEvent.VK_F8 -> generateWorld();
                        case KeyEvent.VK_F9 -> { oreOverlay=(oreOverlay+1)%5; repaint(); }
                        case KeyEvent.VK_F12 -> { overlayProfiling(!overlayProfiling); System.out.println("Native overlay profiling: " + (overlayProfiling ? "ON" : "OFF")); }
                        case KeyEvent.VK_L -> { if (!lightingKeyDown && bridge instanceof NativeWorldSurface) { nativeLighting=!nativeLighting; repaint(); } lightingKeyDown=true; }
                        case KeyEvent.VK_H -> { if (!shadowKeyDown && bridge instanceof NativeWorldSurface) { nativeShadows=!nativeShadows; repaint(); } shadowKeyDown=true; }
                        case KeyEvent.VK_LEFT -> { if(!playerMode()) panLeft = true; }
                        case KeyEvent.VK_RIGHT -> { if(!playerMode()) panRight = true; }
                        case KeyEvent.VK_UP -> { if(!playerMode()) panUp = true; }
                        case KeyEvent.VK_DOWN -> { if(!playerMode()) panDown = true; }
                        case KeyEvent.VK_R -> { playerCamera.reset(fixed==null?null:fixed.player(),getWidth(),getHeight()); repaint(); }
                        default -> { }
                    }
                }
                @Override public void keyReleased(KeyEvent e) {
                    switch (e.getKeyCode()) {
                        case KeyEvent.VK_L -> lightingKeyDown=false;
                        case KeyEvent.VK_H -> shadowKeyDown=false;
                        case KeyEvent.VK_P -> pauseKeyDown=false;
                        case KeyEvent.VK_A -> { playerLeft=false; blockedPlayerLeft=false; sendPlayerInput(false); }
                        case KeyEvent.VK_D -> { playerRight=false; blockedPlayerRight=false; sendPlayerInput(false); }
                        case KeyEvent.VK_W -> { playerUp=false; blockedPlayerUp=false; sendPlayerInput(false); }
                        case KeyEvent.VK_S -> { playerDown=false; blockedPlayerDown=false; sendPlayerInput(false); }
                        case KeyEvent.VK_SHIFT -> { shiftDown=false; playerRun=false; blockedPlayerRun=false; sendPlayerInput(false); }
                        case KeyEvent.VK_CONTROL -> { ctrlDown=false; playerCrouch=false; blockedPlayerCrouch=false; sendPlayerInput(false); }
                        case KeyEvent.VK_SPACE -> { playerSpace=false; blockedPlayerSpace=false; }
                        case KeyEvent.VK_LEFT -> panLeft = false;
                        case KeyEvent.VK_RIGHT -> panRight = false;
                        case KeyEvent.VK_UP -> panUp = false;
                        case KeyEvent.VK_DOWN -> panDown = false;
                        default -> { }
                    }
                }
            });
            // EDT waits for each fixed-world tick; painting never overlaps its owner thread.
            timer = new Timer(8, e -> update());
            if(startTimer) timer.start();
        }

        void toggleInventory() {
            if(inventoryOverlay!=null) {
                if(catalogOpen) { showOverlay(false); return; }
                closeOverlay(); return;
            }
            openOverlay(false);
        }

        void toggleCatalog() {
            if(playerMode()) return;
            if(inventoryOverlay!=null) {
                if(!catalogOpen) { showOverlay(true); return; }
                closeOverlay(); return;
            }
            openOverlay(true);
        }

        private void closeOverlay() {
            if(inventoryOverlay==null) return;
            remove(inventoryOverlay); inventoryOverlay=null; catalogOpen=false;
            if(control.paused()!=inventoryWasPaused) control.togglePause();
            previous=System.nanoTime(); accumulator=0;
            setTreeEnabled(materialPalette,true); setTreeEnabled(dumpPalette,true);
            modeToolbar.inventoryState(false, fixed!=null); syncModeToolbar();
            requestFocusInWindow(); revalidate(); repaint();
        }

        private void openOverlay(boolean catalog) {
            if(fixed==null) return;
            endInteractionForDialog();
            if(playerMode()) cancelPlayerDumpSelection();
            panLeft=panRight=panUp=panDown=false; pointerVisible=false; pointerSuppressed=true;
            inventoryWasPaused=control.paused(); if(!inventoryWasPaused) control.togglePause();
            accumulator=0; showOverlay(catalog);
        }

        private void startPlayerSpawn() {
            if(fixed==null || inventoryOverlay!=null || playerMode()) return;
            endInteraction(); spawningPlayer=true; playerMessage=""; syncModeToolbar(); requestFocusInWindow(); repaint();
        }
        private void confirmPlayerSpawn() {
            var target=fixed;
            double x=camera.screenToWorldX(pointerX), y=camera.screenToWorldY(pointerY);
            var result=new FixedBlockSession.PlayerSpawnResult[1];
            target.enqueue(()->result[0]=target.spawnPlayer(x,y));
            fixedTickOwner.tick(target::applyCommandsAtSaveBarrier);
            playerMessage=switch(result[0]) {
                case SPAWNED -> "Player spawned";
                case ALREADY_PRESENT -> "Player already present";
                case INVALID_POSITION -> "Cannot spawn player here";
                case STARTER_TOOLS_UNAVAILABLE -> "Cannot spawn player: starter tools unavailable";
            };
            if(result[0]!=FixedBlockSession.PlayerSpawnResult.INVALID_POSITION) spawningPlayer=false;
            syncModeToolbar(); repaint();
        }
        private void removePlayer() {
            var target=fixed; if(target==null || inventoryOverlay!=null) return;
            boolean running=timer.isRunning(); timer.stop();
            try {
                var consent=new FixedBlockSession.RemovalConsent[1];
                fixedTickOwner.tick(()-> { target.applyCommandsAtSaveBarrier(); consent[0]=target.playerRemovalConsent(); });
                if(consent[0]==null) return;
                if(!emptyPlayerConsent(consent[0]) && !confirmReplacement("Remove the player and permanently delete all contents of the player inventory?", "Remove player")) return;
                boolean[] removed={false};
                target.enqueue(()->removed[0]=target.removePlayer(consent[0]));
                fixedTickOwner.tick(target::applyCommandsAtSaveBarrier);
                if(!removed[0]) { playerMessage="Player inventory changed; removal cancelled"; repaint(); return; }
                endInteraction(); fixedTickOwner.tick(target::applyCommandsAtSaveBarrier);
                updatePlayerCamera(); spawningPlayer=false; playerMessage="Player removed"; syncModeToolbar(); requestFocusInWindow(); repaint();
            } finally { if(running) timer.start(); }
        }

        private void showOverlay(boolean catalog) {
            if(inventoryOverlay!=null) remove(inventoryOverlay);
            catalogOpen=catalog;
            var target=fixed; var view=new miningsim.block.Inventory.View[1];
            var playerInventory=new miningsim.block.Inventory[1];
            long[] activeTool={0};
            fixedTickOwner.tick(()-> { playerInventory[0]=target.playerInventory(); activeTool[0]=target.activeToolId(); view[0]=(!catalog && playerMode() && playerInventory[0]!=null ? playerInventory[0] : target.inventory()).view(); });
            var overlay=new JPanel(null) {
                @Override protected void paintComponent(Graphics g) { if (bridge == null) { g.setColor(new Color(0,0,0,175)); g.fillRect(0,0,getWidth(),getHeight()); } }
                @Override public void doLayout() {
                    var panel=getComponent(0); int w=Math.max(1,Math.min(1000,getWidth()-32)), h=Math.max(1,Math.min(740,getHeight()-32));
                    panel.setBounds((getWidth()-w)/2,(getHeight()-h)/2,w,h);
                }
            };
            overlay.setOpaque(false); overlay.setFocusable(true);
            // Let AWT derive the cutout from the opaque child in window coordinates.
            if (bridge != null) overlay.setMixingCutoutShape(new java.awt.Rectangle());
            overlay.addMouseListener(new MouseAdapter() { }); overlay.addMouseWheelListener(e -> e.consume());
            if(catalog) overlay.add(new ItemCatalogPanel(target.inventory().registry(), view[0], this::closeOverlay, playerInventory[0]!=null,
                    (player,id,quantity)-> {
                        var result=new miningsim.block.ItemSpawn.Result[1];
                        fixedTickOwner.tick(()-> { if(fixed==target) { target.applyCommandsAtSaveBarrier(); result[0]=player ? target.spawnPlayerItem(playerInventory[0],id,quantity) : target.spawnItem(id,quantity); } });
                        return result[0]!=null ? result[0] : new miningsim.block.ItemSpawn.Result(quantity,0,quantity,miningsim.block.ItemSpawn.Reason.STALE_TARGET);
                    }, player -> { var current=new miningsim.block.Inventory.View[1]; fixedTickOwner.tick(()-> { if(fixed==target && (!player || target.playerInventory()==playerInventory[0] && target.player()!=null)) current[0]=(player ? playerInventory[0] : target.inventory()).view(); }); return current[0]; }));
            else if(playerMode() && playerInventory[0]!=null) {
              var panel=new InventoryPanel(view[0],"Player Inventory",this::closeOverlay,activeTool[0],(id,equip)-> {
                boolean[] result={false};
                fixedTickOwner.tick(()-> { if(fixed==target) { target.applyCommandsAtSaveBarrier(); result[0]=equip ? target.equipTool(playerInventory[0],id) : target.unequipTool(playerInventory[0],id); } });
                syncModeToolbar(); repaint(); return result[0];
              });
              panel.dumpAction(material -> {
                  boolean[] accepted={false};
                  fixedTickOwner.tick(()-> { if(fixed==target) { target.applyCommandsAtSaveBarrier(); accepted[0]=target.selectPlayerDump(playerInventory[0],material); } });
                  if(accepted[0]) { dumpMaterial=material; closeOverlay(); publishDumpSummary(); }
                  return accepted[0];
              });
              overlay.add(panel);
            }
            else overlay.add(new InventoryPanel(view[0],"Sandbox Inventory",this::closeOverlay));
            inventoryOverlay=overlay; add(overlay); syncModeToolbar();
            setTreeEnabled(materialPalette,false); setTreeEnabled(dumpPalette,false);
            doLayout(); revalidate(); repaint(); overlay.requestFocusInWindow();
        }

        private static void setTreeEnabled(java.awt.Container container,boolean enabled) {
            for(var component:container.getComponents()) {
                component.setEnabled(enabled);
                if(component instanceof java.awt.Container child) setTreeEnabled(child,enabled);
            }
        }

        @Override public void doLayout() {
            super.doLayout();
            if(bridge!=null) bridge.component().setBounds(0,0,getWidth(),getHeight());
            if(inventoryOverlay!=null) { setComponentZOrder(inventoryOverlay,0); inventoryOverlay.setBounds(0,0,getWidth(),getHeight()); inventoryOverlay.doLayout(); }
        }

        private void chooseFile(boolean save) {
            if(inventoryOverlay!=null) return;
            // Modal dialogs run a nested event loop; stopping the timer freezes the world.
            timer.stop();
            try {
                if(save && fixed!=null && fixed.player()!=null && fixed.player().lifecycle()==miningsim.player.PlayerSnapshot.Lifecycle.CRUSHED)
                    throw new IOException("Cannot save a session with a CRUSHED player.");
                if(save) endInteractionForDialog();
                var snapshot=save && fixed!=null ? captureFixedSession(fixed) : null;
                JFileChooser chooser = new JFileChooser();
                chooser.setFileFilter(new FileNameExtensionFilter("Mining Sim world (*.msim)", "msim"));
                int result = save ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
                if (result != JFileChooser.APPROVE_OPTION) return;
                Path path = chooser.getSelectedFile().toPath();
                if (save) {
                    if (session!=null && SandboxSessionFactory.losesLifecycleState(session) && JOptionPane.showConfirmDialog(this,
                            "World-only save omits rigid bodies and settled-rock provenance. Continue?",
                            "Incomplete world save",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)!=JOptionPane.YES_OPTION) return;
                    if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".msim"))
                        path = path.resolveSibling(path.getFileName() + ".msim");
                    if (Files.exists(path) && JOptionPane.showConfirmDialog(this, "Replace existing file?", "Save world",
                            JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
                    if(snapshot!=null) snapshot.write(path);
                    else WorldIO.write(world, path);
                } else {
                    var prepared=fixed!=null ? FixedSessionIO.read(path,fixed.inventory().registry()) : FixedSessionIO.read(path);
                    if ((fixed!=null && fixedHasPersistentContent(fixed) || session!=null && SandboxSessionFactory.losesLifecycleState(session)) && !confirmReplacement(
                            "Loading replaces the current session, including any collected material. Continue?", "Replace current session")) return;
                    installLoaded(prepared);
                }
            } catch (IOException e) {
                JOptionPane.showMessageDialog(this, e.getMessage(), save ? "Save failed" : "Load failed", JOptionPane.ERROR_MESSAGE);
            } finally {
                previous = System.nanoTime(); accumulator = 0;
                timer.start(); requestFocusInWindow(); repaint();
            }
        }

        /** Publish an already validated session; never advance its simulation. */
        void installLoaded(FixedSessionIO.Loaded prepared) {
            World loaded=prepared.world(); var nextFixed=prepared.fixed();
            InteractiveSession nextSession=prepared.legacy()?new InteractiveSession(loaded,null,diagnostics,false):null;
            SimulationControl nextControl=nextFixed!=null?fixedControl(nextFixed):new SimulationControl(nextSession::tick);
            nextControl.togglePause();
            Renderer nextRenderer=new Java2DRenderer(loaded.width(),loaded.height());
            endInteractionForDialog(); leavePlayerForReplacement();
            if(session!=null) session.retire(); world=loaded; session=nextSession; fixed=nextFixed; control=nextControl; renderer=nextRenderer;
            if(nextFixed!=null && nextFixed.gameMode()==FixedBlockSession.GameMode.PLAYER) interactionMode=miningsim.app.InteractionMode.MINING;
            dumpMaterial=null; panLeft=panRight=panUp=panDown=false;
            if(nextFixed==null && (interactionMode==miningsim.app.InteractionMode.COLLECT || interactionMode==miningsim.app.InteractionMode.DUMP)) changeMode(miningsim.app.InteractionMode.EDIT);
            camera.reset(); publishDumpSummary(); syncModeToolbar();
            if(nextFixed!=null) rockBlockSizeCells=nextFixed.blocks().rockBlockSizeCells();
            structural=null; sceneIndex=-1; sceneName=""; generationSeed=null; left=right=strokeStarted=false;
        }

        private FixedSessionIO.Snapshot captureFixedSession(FixedBlockSession target) throws IOException {
            var snapshot=new FixedSessionIO.Snapshot[1];
            var failure=new IOException[1];
            fixedTickOwner.tick(()-> { try { snapshot[0]=FixedSessionIO.capture(target); } catch(IOException ex) { failure[0]=ex; } });
            if(failure[0]!=null) throw failure[0];
            return snapshot[0];
        }
        private boolean confirmReplacement(String message,String title) {
            var target=fixed;
            var consent=new FixedBlockSession.RemovalConsent[1];
            if(target!=null && !title.equals("Remove player")) {
                fixedTickOwner.tick(()-> { target.applyCommandsAtSaveBarrier(); consent[0]=target.playerRemovalConsent(); });
                if(consent[0]!=null && !emptyPlayerConsent(consent[0])) message += " The player and all contents of the player inventory will also be deleted.";
            }
            boolean confirmed=replacementConfirmation!=null?replacementConfirmation.test(message,title):JOptionPane.showConfirmDialog(this,message,title,JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)==JOptionPane.YES_OPTION;
            if(!confirmed || target==null || title.equals("Remove player")) return confirmed;
            boolean[] unchanged={false};
            fixedTickOwner.tick(()-> {
                target.applyCommandsAtSaveBarrier();
                var now=target.playerRemovalConsent();
                unchanged[0]=fixed==target && (consent[0]==null ? now==null : now!=null && consent[0].inventory()==now.inventory() && consent[0].contents().equals(now.contents()));
            });
            return unchanged[0];
        }
        private static boolean emptyPlayerConsent(FixedBlockSession.RemovalConsent consent) {
            return consent.contents().usage().occupiedSlots()==0 && consent.contents().bulk().stacks().isEmpty();
        }
        private boolean fixedHasPersistentContent(FixedBlockSession target) {
            boolean[] hasContent = new boolean[1];
            fixedTickOwner.tick(() -> hasContent[0] = target.player()!=null || target.blocks().size()>0 || target.inventory().count()>0 || target.inventory().usage().occupiedSlots()>0);
            return hasContent[0];
        }
        private void resetWorld() {
            if(inventoryOverlay!=null) return;
            boolean running=timer.isRunning(); timer.stop(); endInteractionForDialog();
            try {
                if(!confirmReplacement("Clear the world and discard collected material, items and player?", "Clear world")) return;
                replaceWithEmptyWorld();
            } finally { previous=System.nanoTime(); accumulator=0; if(running) timer.start(); requestFocusInWindow(); repaint(); }
        }
        private void replaceWithEmptyWorld() {
            if(inventoryOverlay!=null) closeOverlay();
            boolean paused=control.paused();
            var nextWorld=new World(world.width(),world.height(),World.Mode.BEDROCK_ENABLED);
            var nextFixed=new FixedBlockSession(nextWorld,12345,rockBlockSizeCells); var nextControl=fixedControl(nextFixed);
            var nextRenderer=new Java2DRenderer(nextWorld.width(),nextWorld.height());
            if(paused) nextControl.togglePause();
            leavePlayerForReplacement();
            if(session!=null) session.retire(); world=nextWorld; structural=null; session=null; fixed=nextFixed; control=nextControl; renderer=nextRenderer;
            sceneIndex=-1; sceneName=""; generationSeed=null; left=right=strokeStarted=false;
            publishDumpSummary(); syncModeToolbar();
        }

        private void generateWorld() {
            if(inventoryOverlay!=null) return;
            boolean running=timer.isRunning(); timer.stop();
            endInteractionForDialog();
            try {
                if(!confirmReplacement("Replace the current scene with a generated world? Collected material will be lost.", "Generate world")) return;
                String text=JOptionPane.showInputDialog(this,"Seed (leave blank for random):", "Generate world",JOptionPane.QUESTION_MESSAGE);
                Long seed=text==null?null:text.isBlank()?java.util.concurrent.ThreadLocalRandom.current().nextLong():Long.parseLong(text.trim());
                var generated=WorldGenerator.prepare(seed==null?null:WorldGenerationConfig.preset(seed,rockBlockSizeCells));
                if(generated==null) return;
                boolean spawned=publishGenerated(generated);
                if(!spawned) JOptionPane.showMessageDialog(this,playerMessage,"Player spawn",JOptionPane.INFORMATION_MESSAGE);
            } catch(IllegalArgumentException | IllegalStateException e) {
                JOptionPane.showMessageDialog(this,e.getMessage(),"Generation failed",JOptionPane.ERROR_MESSAGE);
            } finally { previous=System.nanoTime(); accumulator=0; if(running) timer.start(); requestFocusInWindow(); repaint(); }
        }

        boolean publishGenerated(WorldGenerator.Generated generated) {
            var nextFixed=generated.session(); var nextWorld=nextFixed.world();
            var spawnResult=miningsim.player.ProceduralPlayerSpawn.attempt(nextFixed);
            boolean spawned=spawnResult==FixedBlockSession.PlayerSpawnResult.SPAWNED;
            var nextControl=fixedControl(nextFixed); nextControl.togglePause();
            var nextRenderer=new Java2DRenderer(nextWorld.width(),nextWorld.height());
            leavePlayerForReplacement(); if(session!=null) session.retire();
            world=nextWorld; fixed=nextFixed; session=null; structural=null; control=nextControl; renderer=nextRenderer;
            publishDumpSummary(); syncModeToolbar();
            generationSeed=generated.config().seed(); sceneIndex=-1; sceneName=""; left=right=strokeStarted=false;
            camera.reset(); camera.pan(0,Math.max(0,generated.config().baseSurfaceHeight()-getHeight()/(4.0*camera.zoom())));
            playerMessage=switch(spawnResult) {
                case SPAWNED -> "Player spawned on surface";
                case INVALID_POSITION -> "No open surface spawn found; place player manually";
                case STARTER_TOOLS_UNAVAILABLE -> "Cannot spawn player: starter tools unavailable";
                case ALREADY_PRESENT -> "Player already present";
            };
            return spawned;
        }

        private void switchRockBlockSize() {
            if(inventoryOverlay!=null) return;
            boolean running=timer.isRunning(); timer.stop();
            endInteractionForDialog();
            try {
                int next=rockBlockSizeCells==8?4:8;
                if(!confirmReplacement("Switch to "+next+"x"+next+" blocks? The current scene and collected material will be erased.", "Replace scene")) return;
                rockBlockSizeCells=next; replaceWithEmptyWorld();
            } finally { previous=System.nanoTime(); accumulator=0; if(running) timer.start(); requestFocusInWindow(); repaint(); }
        }

        private void chooseReferenceScene() {
            if(inventoryOverlay!=null) return;
            boolean running=timer.isRunning(); timer.stop();
            endInteractionForDialog();
            try {
                if (!confirmReplacement("Replace current world with a reference scene? Unsaved work and collected material will be lost.", "Reference scene")) return;
                int next = (sceneIndex + 1) % 15;
                if(next==0 || next==12 || next==13 || next==14) {
                    var nextFixed=next==0?miningsim.block.OreReferenceScene.create(rockBlockSizeCells):next==12?miningsim.block.GritReferenceScene.create(rockBlockSizeCells):next==13?miningsim.block.ExtractionReferenceScene.create(rockBlockSizeCells):miningsim.block.GranularReferenceScene.create(rockBlockSizeCells);
                    var nextWorld=nextFixed.world(); var nextControl=fixedControl(nextFixed); nextControl.togglePause();
                    leavePlayerForReplacement();
                    if(session!=null) session.retire(); world=nextWorld; fixed=nextFixed; session=null; structural=null; control=nextControl;
                    publishDumpSummary(); syncModeToolbar();
                    renderer=new Java2DRenderer(world.width(),world.height()); sceneIndex=next; sceneName=next==0?"Ore content":next==12?"Rock grit":next==13?"Physical extraction":"Atomic granular displacement"; generationSeed=null;
                    left=right=strokeStarted=false; camera.reset(); return;
                }
                int legacy=next-1;
                var scene = switch (legacy) {
                    case 0 -> RockReferenceScenes.roof("short",4,1);
                    case 1 -> RockReferenceScenes.roof("long",12,1);
                    case 2 -> RockReferenceScenes.roof("thick",12,2);
                    case 3 -> RockReferenceScenes.cantilever(8);
                    case 4 -> RockReferenceScenes.island();
                    case 5 -> RockReferenceScenes.interactive("falling rock",Material.AIR);
                    case 6 -> RockReferenceScenes.interactive("rock and sand",Material.SAND);
                    case 7 -> RockReferenceScenes.interactive("rock and water",Material.WATER);
                    case 8 -> RockReferenceScenes.cantilever(12);
                    case 9 -> RockReferenceScenes.oversizedDetachment();
                    default -> RestingStackFixture.scene();
                };
                boolean paused = control.paused();
                var nextWorld=scene.world(); var nextStructural=new StructuralSimulationController(scene);
                if(legacy==10) RestingStackFixture.populate(nextStructural.registry());
                var nextSession=new InteractiveSession(nextWorld,nextStructural,diagnostics,legacy==8 || legacy==9);
                if(legacy==10) { nextSession.physics().synchronize(); nextSession.occupancy().rebuild(nextSession.physics(),0); }
                if(legacy>=5 && legacy<=7) { nextStructural.tick(); nextSession.extractSelected(); }
                var nextControl=new SimulationControl(nextSession::tick); if(paused) nextControl.togglePause();
                var nextRenderer=new Java2DRenderer(nextWorld.width(),nextWorld.height());
                leavePlayerForReplacement();
                if(session!=null) session.retire(); world=nextWorld; structural=nextStructural; session=nextSession; fixed=null; control=nextControl; renderer=nextRenderer;
                if(interactionMode==miningsim.app.InteractionMode.COLLECT || interactionMode==miningsim.app.InteractionMode.DUMP) changeMode(miningsim.app.InteractionMode.EDIT);
                syncModeToolbar();
                sceneIndex = next; sceneName = scene.name(); generationSeed=null;
                camera.reset(); camera.zoomAt(Camera2D.MAX_ZOOM,0,0);
                camera.pan(-Math.max(0,(getWidth()/camera.zoom()-world.width())/2), -Math.max(0,(getHeight()/camera.zoom()-world.height())/2));
                if(legacy==10) camera.pan(0,Math.max(0,world.height()-getHeight()/camera.zoom()));
            } finally { previous=System.nanoTime(); accumulator=0; if(running) timer.start(); requestFocusInWindow(); repaint(); }
        }

        private void pointer(MouseEvent e) {
            pointerX=e.getX(); pointerY=e.getY(); pointerVisible=!pointerSuppressed && pointerX>=0 && pointerY>=0 && pointerX<getWidth() && pointerY<getHeight();
            hoverX=(int)Math.floor(camera.screenToWorldX(pointerX)); hoverY=(int)Math.floor(camera.screenToWorldY(pointerY));
        }

        private void paintAt(MouseEvent e) {
            if(playerMode()) return;
            pointer(e);
            if(spawningPlayer) { repaint(); return; }
            if (!pointerVisible || getWidth() <= 0 || getHeight() <= 0 || (!left && !right)) { strokeStarted=false; return; }
            double x=camera.screenToWorldX(e.getX()),y=camera.screenToWorldY(e.getY());
            hoverX=(int)Math.floor(x); hoverY=(int)Math.floor(y);
            if(interactionMode==miningsim.app.InteractionMode.MINING) { if(fixed!=null) selectMining(left,hoverX,hoverY); return; }
            if(interactionMode==miningsim.app.InteractionMode.COLLECT) { if(fixed!=null && left) selectCollection(true,hoverX,hoverY); return; }
            if(interactionMode==miningsim.app.InteractionMode.DUMP) { if(fixed!=null && left && dumpCount(dumpMaterial)>0) selectDump(true,hoverX,hoverY); return; }
            if(fixed!=null) {
                int ix=(int)Math.floor(x),iy=(int)Math.floor(y); if(!world.contains(ix,iy)) { strokeStarted=false; return; }
                var target=fixed; var material=right?Material.AIR:brush;
                int previousX=strokeStarted?strokeX:ix,previousY=strokeStarted?strokeY:iy; strokeX=ix; strokeY=iy; strokeStarted=true;
                if(right && cellTool==CellTool.PEN) target.enqueue(()->target.penEraseStroke(previousX,previousY,ix,iy));
                else {
                    if(right || material.isFixedRock()) target.enqueue(()->target.blockStroke(previousX,previousY,ix,iy,material==Material.AIR,material));
                    if(!material.isFixedRock()) {
                        if(cellTool==CellTool.PEN) target.enqueue(()->target.penStroke(previousX,previousY,ix,iy,material));
                        else target.enqueue(()->target.paintCells(ix,iy,3,material));
                    }
                }
                return;
            }
            var target=session; var material=right?Material.AIR:brush;
            if(material.isFixedRock() && material!=Material.STONE) return;
            int ix=(int)Math.floor(x),iy=(int)Math.floor(y);
            int px=strokeStarted?strokeX:ix,py=strokeStarted?strokeY:iy; strokeX=ix; strokeY=iy; strokeStarted=true;
            if(cellTool==CellTool.PEN) target.enqueue(()->ToolGeometry.line(px,py,ix,iy,(cx,cy)->Brush.paintWorld(target.world(),cx,cy,0,material,target.isCoupled()?target.occupancy().snapshot():null)));
            else target.enqueue(()->Brush.paintWorld(target.world(),x,y,3,material,
                    target.isCoupled()?target.occupancy().snapshot():null));
        }

        private void update() {
            long now = System.nanoTime();
            double secondsElapsed = Math.min((now - previous) / 1_000_000_000.0, 0.1);
            double panDistance = 400 * secondsElapsed / camera.zoom();
            if(!playerMode()) camera.pan(((panRight ? 1 : 0) - (panLeft ? 1 : 0)) * panDistance,
                    ((panDown ? 1 : 0) - (panUp ? 1 : 0)) * panDistance);
            if(pointerVisible) {
                int oldX=hoverX,oldY=hoverY;
                hoverX=(int)Math.floor(camera.screenToWorldX(pointerX)); hoverY=(int)Math.floor(camera.screenToWorldY(pointerY));
                if(!playerMode() && left && (oldX!=hoverX || oldY!=hoverY) && interactionMode==miningsim.app.InteractionMode.COLLECT) selectCollection(true,hoverX,hoverY);
                if(!playerMode() && left && (oldX!=hoverX || oldY!=hoverY) && interactionMode==miningsim.app.InteractionMode.DUMP && dumpCount(dumpMaterial)>0) selectDump(true,hoverX,hoverY);
            }
            accumulator = Math.min(accumulator + now - previous, TICK * 5);
            previous = now;
            if (control.paused()) accumulator = 0;
            boolean advanced=false;
            while (accumulator >= TICK) {
                if(playerMode() && pointerVisible) {
                    var target=fixed; double x=camera.screenToWorldX(pointerX), y=camera.screenToWorldY(pointerY);
                    int cx=(int)Math.floor(x),cy=(int)Math.floor(y);
                    target.enqueue(()-> { target.playerMiningAim(x,y); target.playerCollectAim(cx,cy); target.playerDumpAim(cx,cy); });
                }
                if (control.tick()) { ticks++; advanced=true; }
                updatePlayerCamera();
                accumulator -= TICK;
            }
            updatePlayerCamera();
            if(advanced && (playerMode() || interactionMode==miningsim.app.InteractionMode.DUMP)) {
                if(playerMode() && fixed.selectedDumpMaterial()==null && dumpMaterial!=null) { endInteraction(); dumpMaterial=null; }
                publishDumpSummary(); syncModeToolbar();
            }
            if (now - statsStart >= 1_000_000_000L) {
                double seconds = (now - statsStart) / 1_000_000_000.0;
                fps = (int) (frames / seconds); tps = (int) (ticks / seconds);
                frames = 0; ticks = 0; statsStart = now;
            }
            if (bridge != null) { if (isShowing()) presentBridge(); } else repaint();
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (bridge == null) paintFrame(graphics);
        }

        private void paintFrame(Graphics graphics) {
            paintFrame(graphics, true);
        }
        private void paintFrame(Graphics graphics, boolean drawWorld) {
            var interactionMode=displayMode();
            Graphics2D g = (Graphics2D) graphics.create();
            boolean gpuBlockPath=!drawWorld && bridge instanceof NativeWorldSurface;
            boolean profile=!drawWorld && overlayProfiling;
            var p=overlayProfile;
            if(profile) { p.oreMode=oreOverlay; p.diagnostics=diagnostics; }
            if (drawWorld) renderer.render(g, world, camera, getWidth(), getHeight(), fixed==null?null:fixed.geologyProfile());
            if(oreOverlay>0) {
                long gpuGritStart=gpuBlockPath?System.nanoTime():0;
                long gritStart=profile?System.nanoTime():0;
                var visible=camera.visibleCells(getWidth(),getHeight(),world.width(),world.height());
                var ore=miningsim.resource.OreId.values()[oreOverlay-1];
                int max=new int[]{400000,80000,500,50}[oreOverlay-1];
                for(int y=visible.top();y<visible.bottom();y++) for(int x=visible.left();x<visible.right();x++) {
                    if(!world.get(x,y).isGrit()) continue;
                    int ppm=world.gritOre(x,y).ppm(ore);
                    if(ppm==0) continue;
                    int alpha=45+(int)(180*Math.sqrt(Math.min(1.0,ppm/(double)max)));
                    int sx=(int)Math.floor(camera.worldToScreenX(x)),sy=(int)Math.floor(camera.worldToScreenY(y));
                    int ex=(int)Math.ceil(camera.worldToScreenX(x+1)),ey=(int)Math.ceil(camera.worldToScreenY(y+1));
                    if(gpuBlockPath) gpuBlocks.grit(sx,sy,ex-sx,ey-sy,alpha);
                    else { g.setColor(ORE_COLORS[alpha]); g.fillRect(sx,sy,ex-sx,ey-sy); }
                    if(profile) p.gritCount++;
                }
                if(profile) p.grit=System.nanoTime()-gritStart;
                if(gpuBlockPath) blockPrepareNanos+=System.nanoTime()-gpuGritStart;
            }
            if(fixed!=null) {
                long gpuBlocksStart=gpuBlockPath?System.nanoTime():0;
                long blocksStart=profile?System.nanoTime():0;
                if(gpuBlockPath) {
                    int size=(int)Math.round(fixed.blocks().rockBlockSizeCells()*camera.zoom());
                    var ore=oreOverlay>0?miningsim.resource.OreId.values()[oreOverlay-1]:null;
                    int max=oreOverlay>0?new int[]{400000,80000,500,50}[oreOverlay-1]:1;
                    fixed.mining().forEachWork(gpuBlocks::work);
                    gpuBlocks.orderWork();
                    fixed.blocks().forEachRenderBlock((id,bx,by,substance,ores)-> {
                        if(profile) p.visited++;
                        int x=(int)Math.round(camera.worldToScreenX(bx)),y=(int)Math.round(camera.worldToScreenY(by));
                        if(x>=getWidth() || y>=getHeight() || x+size<=0 || y+size<=0) return;
                        if(profile) p.visible++;
                        int ppm=ore==null?0:ores.ppm(ore);
                        int alpha=ppm>0?45+(int)(180*Math.sqrt(Math.min(1.0,ppm/(double)max))):0;
                        int work=gpuBlocks.workAt(id); var material=world.get(bx,by); int stage=0;
                        if(work>0 && material.isFixedRock() && material.rockSubstance().equals(substance.rockSubstance())) stage=BlockDamage.stage(work,Mining.requiredWork(material,fixed.blocks().rockBlockSizeCells()));
                        gpuBlocks.block(id,x,y,size,miningsim.render.BlockSeams.variant(bx,by),stage,alpha);
                        if(profile) { p.seamCount++; if(stage>0) p.crackCount++; if(alpha>0) p.blockF9Count++; }
                    });
                    gpuBlocks.orderBlocks();
                } else for(var block:fixed.blocks().blocks()) {
                    if(profile) p.visited++;
                    int x=(int)Math.round(camera.worldToScreenX(block.x())),y=(int)Math.round(camera.worldToScreenY(block.y()));
                    int size=(int)Math.round(fixed.blocks().rockBlockSizeCells()*camera.zoom());
                    if(x<getWidth() && y<getHeight() && x+size>0 && y+size>0) {
                        if(profile) p.visible++;
                        if(oreOverlay>0) {
                            long f9Start=profile?System.nanoTime():0;
                            var ore=miningsim.resource.OreId.values()[oreOverlay-1];
                            int ppm=block.ores().ppm(ore);
                            if(ppm>0) {
                                int max=new int[]{400000,80000,500,50}[oreOverlay-1];
                                int alpha=45+(int)(180*Math.sqrt(Math.min(1.0,ppm/(double)max)));
                                g.setColor(new Color(255,190,20,alpha)); g.fillRect(x,y,size,size);
                                if(profile) p.blockF9Count++;
                            }
                            if(profile) p.blockF9+=System.nanoTime()-f9Start;
                        }
                        long seamStart=profile?System.nanoTime():0;
                        miningsim.render.BlockSeams.draw(g,block.x(),block.y(),x,y,size);
                        if(profile) { p.seams+=System.nanoTime()-seamStart; p.seamCount++; }
                        long crackStart=profile?System.nanoTime():0;
                        int work=fixed.mining().accumulatedWork(block.id());
                        var blockMaterial=world.get(block.x(),block.y());
                        if(work>0 && blockMaterial.isFixedRock() && blockMaterial.rockSubstance().equals(block.substance())) {
                            damageMasks.draw(g,BlockDamage.stage(work,Mining.requiredWork(blockMaterial,fixed.blocks().rockBlockSizeCells())),x,y,size);
                            if(profile) p.crackCount++;
                        }
                        if(profile) p.cracks+=System.nanoTime()-crackStart;
                    }
                }
                if(profile) p.blocks=Math.max(0,System.nanoTime()-blocksStart-p.blockF9-p.seams-p.cracks);
                if(gpuBlockPath) blockPrepareNanos+=System.nanoTime()-gpuBlocksStart;
            }
            if (session!=null && session.isCoupled()) FragmentOverlay.renderBodies(g,camera,session.physics().bodies());
            if(fixed!=null && fixed.player()!=null) { long playerStart=profile?System.nanoTime():0; drawPlayer(g,fixed.player(),!gpuBlockPath); if(profile) p.player=System.nanoTime()-playerStart; }
            if (diagnostics && structural != null) CrackOverlay.render(g,camera,structural.view().marks());
            drawToolPreview(g);
            g.setColor(Color.BLACK);
            g.setStroke(new BasicStroke(1));
            g.fillRect(0, 0, Math.min(getWidth(), 790), diagnostics ? 475 : 110);
            g.setColor(Color.WHITE);
            g.drawString(playerMode()?"PLAYER | A/D: move | W/S: swim | Shift: run | Ctrl: crouch | Space: jump | toolbar: Pause / SANDBOX":"SANDBOX | 2 Water 3 Stone block 4 Wood 7/8/9 rock blocks | Shift+1/3/5/6/7/8/9 granular", 8, 16);
            String runState=session!=null && session.blocked()?"BLOCKED":control.paused()?"PAUSED":session!=null && session.failure()!=null?"RETRYING":"RUNNING";
            String tool=toolLabel();
            g.drawString("Mode: "+(interactionMode==null?"NONE":interactionMode)+(playerMode()?"":" (F1/F2/F5/F6)")+" | Tool: "+tool+" | Material: " + (interactionMode==miningsim.app.InteractionMode.DUMP?(dumpMaterial==null?"None":miningsim.app.CollectionHud.materialName(dumpMaterial)):miningsim.app.CollectionHud.materialName(brush)) + " | " + runState + " | FPS: " + fps + " | frame ms (1/FPS): " + (fps == 0 ? "n/a" : String.format(Locale.ROOT,"%.2f",1000.0/fps)) + " | TPS: " + tps, 8, 33);
            var metrics = control.metrics();
            g.drawString(String.format(Locale.ROOT, "Tick ms: last %.3f | avg %.3f | max %.3f (120 ticks)",
                    metrics.lastMillis(), metrics.averageMillis(), metrics.maxMillis()), 8, 50);
            String backend = bridge == null ? "Backend: Java2D | world/overlay upload n/a | GPU time n/a" : bridge instanceof NativeWorldSurface n
                    ? String.format(Locale.ROOT, "Native | prepare %.2f ms (%d+%d B) | sky columns %.2f ms %d cells | shadow %.2f ms %dx%d (%d B) | overlay %.2f ms (%d B)", worldPrepareNanos / 1e6, visibleWorld.size(), lightingFrame.hasProfile()?lightingFrame.diffuse().width()*lightingFrame.diffuse().height()*2:0, nativeLighting && lightingFrame.hasProfile()?lightingFrame.diffuse().nanos()/1e6:0, nativeLighting && lightingFrame.hasProfile()?lightingFrame.sky().reads():0, lightingFrame.shadows().preparationNanos()/1e6, lightingFrame.shadows().width(),lightingFrame.shadows().height(),lightingFrame.shadows().size(), frameNanos / 1e6, (long)getWidth()*getHeight()*4)
                    : String.format(Locale.ROOT, "GPU Bridge | CPU frame %.2f ms | upload %d B / %.2f ms CPU", frameNanos / 1e6, (long)getWidth()*getHeight()*4, bridge.frameUploadNanos()/1e6);
            g.drawString(backend, 8, getHeight()-42);
            if (bridge instanceof NativeWorldSurface n)
                g.drawString(String.format(Locale.ROOT,"Overlay copy %.2f ms | upload CPU %.2f ms | presentation CPU %.2f ms | GPU time unknown",n.overlayCopyNanos()/1e6,n.overlayUploadNanos()/1e6,presentNanos/1e6),8,getHeight()-57);
            if (bridge instanceof NativeWorldSurface n)
                g.drawString(String.format(Locale.ROOT,"GPU blocks %d | %d B | CPU prep %.2f | stage %.2f | upload %.2f | draw %.2f ms",gpuBlocks.blocks(),n.blockTransferBytes(),blockPrepareNanos/1e6,n.blockStageNanos()/1e6,n.blockUploadNanos()/1e6,n.blockDrawNanos()/1e6),8,getHeight()-72);
            else if (bridge != null)
                g.drawString(String.format(Locale.ROOT,"GL presentation CPU %.2f ms | GPU time unknown",presentNanos/1e6),8,getHeight()-57);
            if (bridge instanceof NativeWorldSurface && nativeLighting && lightingFrame.hasProfile()) {
                var sky=lightingFrame.localSky();
                g.drawString(String.format(Locale.ROOT,"Sky %.2f ms | tiles %d/%d | cached %d | calculated %d | validation %d | journal %d resync %d",sky.nanos()/1e6,sky.ready(),sky.tileCount(),sky.cachedTileCount(),sky.calculations(),sky.validationReads(),lightingFrame.sky().journalEvents(),lightingFrame.sky().totalResyncs()),8,getHeight()-87);
            }
            if(session!=null && session.failure()!=null) {
                String reason=session.failure(); if(reason.length()>85) reason=reason.substring(0,82)+"...";
                g.drawString(reason+" | F11 retry",8,67);
            } else g.drawString(playerMode()?"P / toolbar: pause | N: step | Arrows: pan | Wheel: zoom | R: reset camera":"P / Space: pause | N: step | C: clear | Arrows: pan | Wheel: zoom | R: reset camera", 8, 67);
            g.drawString("Ctrl+S: save | Ctrl+O: load"+(bridge instanceof NativeWorldSurface ? " | L: lighting "+(nativeLighting?"ON":"OFF")+" | H: shadows "+(nativeShadows?"ON":"OFF") : ""), 8, 84);
            g.drawString(fixed!=null?"F3: diagnostics | F4: scene | F7: size | F8: generate | F9 ore: "+(oreOverlay==0?"OFF":miningsim.resource.OreId.values()[oreOverlay-1]):"F3: diagnostics | F4: scene | F10: extract | F11: retry | F7: size | F8: generate",8,101);
            if(generationSeed!=null) g.drawString("Generated seed: "+generationSeed, 8, getHeight()-8);
            else if(fixed!=null && sceneIndex>=0) g.drawString("Scene: "+sceneName,8,getHeight()-8);
            var oldClip=g.getClip();
            if (diagnostics) {
                var player=fixed==null?null:fixed.player();
                g.drawString(player==null?"Game Mode: SANDBOX | Player: ABSENT":String.format(Locale.ROOT,"Game Mode: %s | Player: PRESENT | X %.2f Y %.2f | V %.2f %.2f | Grounded %s | %s | %s | %s | Overlap %s",fixed.gameMode(),player.x(),player.y(),player.velocityX(),player.velocityY(),player.grounded(),player.facing(),player.posture(),player.lifecycle(),player.overlap()),8,430);
                if(player!=null) {
                    g.drawString(String.format(Locale.ROOT,"Mode: %s | Immersion: %.1f%% | Input: %d %d | Target speed: %.2f",player.locomotionMode(),fixed.playerImmersion()*100,fixed.playerDirectionX(),fixed.playerDirectionY(),fixed.playerTargetSpeed()),8,445);
                    g.drawString(String.format(Locale.ROOT,"Run: %s | Crouch requested: %s | Collider: %.0f x %.0f | Stand blocked: %s",fixed.runRequested(),fixed.crouchRequested(),miningsim.player.PlayerSnapshot.WIDTH,player.height(),fixed.standBlocked()),8,460);
                    var crushing=fixed.crushing();
                    if(crushing!=null) g.drawString(String.format(Locale.ROOT,"CRUSHED: #%d (%d,%d)->(%d,%d) size %d tick %d",crushing.blockId(),crushing.oldX(),crushing.oldY(),crushing.newX(),crushing.newY(),crushing.size(),crushing.tick()),8,475);
                    g.drawString(String.format(Locale.ROOT,"Burial: %.1f%% | threshold: 50%%",fixed.playerBurial()*100),8,490);
                }
                if(world.contains(hoverX,hoverY) && world.get(hoverX,hoverY).isGrit()) {
                    var material=world.get(hoverX,hoverY);
                    g.drawString("Cursor: GRIT | substance: "+material.rockSubstance(),8,305);
                    var ores=world.gritOre(hoverX,hoverY).components();
                    if(ores.isEmpty()) g.drawString("Ore: none",8,322);
                    else { int line=0; for(var c:ores) g.drawString(String.format(Locale.ROOT,"Ore: %s %d ppm (%.4f%%)",c.ore(),c.ppm(),c.ppm()/10000.0),8,322+17*line++); }
                }
                if(fixed!=null) {
                    var b=fixed.blocks(); var list=b.blocks(); long falling=list.stream().filter(v->v.state()==miningsim.block.FixedBlockWorld.State.FALLING).count();
                    var support=b.supportDiagnostics();
                    var gd=b.granularDiagnostics();
                    g.drawString("Blocks "+list.size()+" | supported "+support.supported()+" | unsupported "+support.unsupported()+" | waiting "+support.waiting()+" | falling "+falling,8,118);
                    g.drawString(String.format(Locale.ROOT,"Support %.3f ms | processed %d | contacts %d | block %.3f ms",support.analysisNanos()/1e6,support.processed(),support.contacts(),b.updateNanos()/1e6),8,135);
                    g.drawString("Granular last tick: attempts "+gd.attempts()+" moved "+gd.moved()+" shifts "+gd.particles()+" | budget "+gd.budgetFailures()+" space "+gd.spaceFailures()+" limit "+gd.limitFailures()+" mixed "+gd.mixedFailures()+" visits "+gd.visits(),8,288);
                    var blocked=b.diagnostics().stream().filter(d->d.reason()==miningsim.block.FixedBlockWorld.Reason.WATER_DISPLACEMENT_BLOCKED || d.reason()==miningsim.block.FixedBlockWorld.Reason.WATER_SEARCH_BUDGET_EXCEEDED || d.reason()==miningsim.block.FixedBlockWorld.Reason.BLOCKED_BY_STONE || d.reason()==miningsim.block.FixedBlockWorld.Reason.INVALID_OR_STALE_PLAN).findFirst();
                    if(blocked.isPresent()) { var d=blocked.get(); g.drawString("Block "+d.id()+": "+d.reason()+" | visits "+d.visits()+" checks "+d.checks(),8,152); }
                    var hovered=b.blockAt(hoverX,hoverY);
                    if(hovered!=null) { var d=b.blockSupportAt(hoverX,hoverY); g.drawString("Cursor block "+d.id()+" "+hovered.substance()+" range "+d.rangeCells()+" cells | last tick cost "+(d.supported()?d.supportCost()+"/240":"no path")+" | "+d.state()+" wait "+d.remainingDelayTicks(),8,169); }
                    if(hovered!=null) {
                        var detail=b.diagnostics().stream().filter(d->d.id()==hovered.id()).findFirst().orElseThrow();
                        g.drawString("Support "+b.supportTypeAt(hoverX,hoverY)+" | motion "+detail.reason()+(detail.cached()?" (cached)":"")+" | still "+detail.stationaryTicks()+"/"+miningsim.block.FixedBlockWorld.STALLED_MINING_DELAY_TICKS+" | mining "+b.miningIneligibilityAt(hoverX,hoverY),8,254);
                        g.drawString("Displacement: sources "+detail.displacedSources()+" shifts "+detail.particles()+" | visits "+detail.visits()+" checks "+detail.checks(),8,305);
                        var progress=fixed.mining().progressAt(hoverX,hoverY);
                        if(progress!=null) g.drawString("Mining work "+progress.accumulatedWork()+"/"+progress.requiredWork()+" ("+(100*progress.accumulatedWork()/progress.requiredWork())+"%) | ready: "+progress.ready(),8,271);
                        var ores=hovered.ores().components();
                        if(ores.isEmpty()) g.drawString("Ore: none",8,186);
                        else { int line=0; for(var c:ores) g.drawString(String.format(Locale.ROOT,"Ore: %s %d ppm (%.4f%%)",c.ore(),c.ppm(),c.ppm()/10000.0),8,186+17*line++); }
                    }
                } else {
                if (structural == null) g.drawString("STRUCTURE DISABLED (reference scenes only)",8,118);
                else {
                    var v = structural.view(); long broken = v.marks().stream().filter(StructuralSimulationController.Mark::broken).count();
                    g.drawString(String.format(Locale.ROOT,"%s: %s | component %d (%d cells) | U %.2f damage %.2f | broken %d | tick %d | selected only",
                            sceneName,v.status(),v.componentId(),v.cells(),v.utilization(),v.damage(),broken,v.ticks()),8,118);
                }
                CoupledDiagnosticsOverlay.render(g,session);
                LifecycleDiagnosticsOverlay.render(g,session);
                if(session.automatic()==null) g.drawString("AUTO DETACH: disabled (reference or legacy)",8,186);
                else {
                    var d=session.automatic().diagnostics();
                    g.drawString(String.format(Locale.ROOT,"AUTO DETACH: %s | topology rev %d | work %d | unsupported %d eligible %d",
                            d.pending()?"pending":"complete",d.revision(),d.work(),d.unsupported(),d.eligible()),8,186);
                    g.drawString(String.format(Locale.ROOT,"Detached %d (%d cells), total %d | settling %d | too large %d | rejected %d",
                            d.detached(),d.detachedCells(),d.total(),d.deferred(),d.tooLarge(),d.rejected()),8,203);
                    var message=d.failure(); if(message.length()>100) message=message.substring(0,97)+"...";
                    g.drawString(message,8,220);
                }
                }
            }
            if(interactionMode==miningsim.app.InteractionMode.MINING && fixed!=null) {
                var progress=fixed.mining().progressAt(hoverX,hoverY);
                if(progress!=null) {
                    int barY=Math.max(110,getHeight()-24);
                    g.setColor(Color.BLACK); g.fillRect(8,barY,204,14);
                    g.setColor(Color.YELLOW); g.fillRect(10,barY+2,200*progress.accumulatedWork()/progress.requiredWork(),10);
                }
            }
            if(interactionMode==miningsim.app.InteractionMode.COLLECT && fixed!=null) {
                if(!playerMode()) drawCollectionHud(g);
                else { g.setColor(Color.WHITE); g.drawString("COLLECT | 1 cell / "+FixedBlockSession.PLAYER_COLLECT_TICKS+" ticks | reach 15",8,118); }
            }
            if(interactionMode==miningsim.app.InteractionMode.DUMP && fixed!=null) { g.setColor(Color.WHITE); g.drawString("DUMP | "+(dumpMaterial==null?"No material selected":miningsim.app.CollectionHud.materialName(dumpMaterial))+" | "+dumpCount(dumpMaterial)+" cells | "+(playerMode()?"1 cell / "+FixedBlockSession.PLAYER_DUMP_TICKS+" ticks":"radius 3 | 4 cells/tick"),8,118); }
            g.setClip(oldClip);
            if(playerMode() && fixed.selectedDumpMaterial()!=null && inventoryOverlay==null) {
                String text="Dump: "+miningsim.app.CollectionHud.materialName(fixed.selectedDumpMaterial())+"  |  Esc: cancel";
                int width=g.getFontMetrics().stringWidth(text)+16;
                g.setColor(new Color(0,0,0,210)); g.fillRect(Math.max(0,getWidth()-width-8),8,width,24);
                g.setColor(Color.WHITE); g.drawString(text,Math.max(0,getWidth()-width-8)+8,25);
            }
            if(!playerMessage.isEmpty()) { g.setColor(Color.WHITE); g.drawString(playerMessage,8,getHeight()-26); }
            if(inventoryOverlay==null) drawActionWarning(g);
            g.dispose();
            frames++;
        }

        String toolRequirementMessage() {
            if (fixed==null || !playerMode()) return "";
            if (displayMode()==miningsim.app.InteractionMode.MINING && fixed.pickaxeRequired()) return "Pickaxe required";
            if (displayMode()==miningsim.app.InteractionMode.COLLECT && fixed.shovelRequired()) return "Shovel required";
            return "";
        }

        String actionWarningMessage() {
            String message=toolRequirementMessage();
            if(!message.isEmpty()) return message;
            if(fixed!=null && playerMode() && displayMode()==miningsim.app.InteractionMode.COLLECT) {
                var reason=fixed.playerCollectResult();
                if(reason==miningsim.block.MaterialCollection.Result.NO_MASS) return "Inventory mass limit";
                if(reason==miningsim.block.MaterialCollection.Result.NO_VOLUME) return "Inventory volume limit";
            }
            return "";
        }

        private void drawActionWarning(Graphics2D graphics) {
            String message=actionWarningMessage();
            if(message.isEmpty()) return;
            var g=(Graphics2D)graphics.create();
            var font=g.getFont().deriveFont(java.awt.Font.BOLD,22f);
            int available=Math.max(1,getWidth()-32);
            int textWidth=g.getFontMetrics(font).stringWidth(message);
            if(textWidth>available) font=font.deriveFont(Math.max(1f,22f*available/textWidth));
            g.setFont(font);
            var metrics=g.getFontMetrics();
            int width=metrics.stringWidth(message)+24, height=metrics.getHeight()+12;
            int x=Math.max(0,(getWidth()-width)/2), y=8;
            g.setColor(new Color(0,0,0,225)); g.fillRoundRect(x,y,width,height,10,10);
            g.setColor(new Color(255,80,80)); g.drawString(message,x+12,y+6+metrics.getAscent());
            g.dispose();
        }

        private void playerOutline(Graphics2D g,double x,double y,Color color) {
            double width=miningsim.player.PlayerSnapshot.WIDTH, height=miningsim.player.PlayerSnapshot.STANDING_HEIGHT;
            double sx=camera.worldToScreenX(x-width/2), sy=camera.worldToScreenY(y-height), z=camera.zoom();
            g.setColor(color); g.setStroke(CURSOR_INNER); g.draw(new java.awt.geom.Rectangle2D.Double(sx,sy,width*z,height*z));
        }
        private void drawPlayer(Graphics2D g,miningsim.player.PlayerSnapshot p,boolean sprite) {
            if(sprite) PlayerImages.INSTANCE.draw(g,p,camera.worldToScreenX(p.x()),camera.worldToScreenY(p.y()),camera.zoom());
            if(diagnostics) { g.setColor(Color.CYAN); g.setStroke(CURSOR_INNER); g.draw(new java.awt.geom.Rectangle2D.Double(camera.worldToScreenX(p.minX()),camera.worldToScreenY(p.minY()),miningsim.player.PlayerSnapshot.WIDTH*camera.zoom(),p.height()*camera.zoom())); int x=(int)Math.round(camera.worldToScreenX(p.x())),y=(int)Math.round(camera.worldToScreenY(p.y())); g.drawLine(x-3,y,x+3,y); g.drawLine(x,y-3,x,y+3); }
        }

        private static final class PlayerImages {
            private static final miningsim.render.PlayerPresentation INSTANCE = new miningsim.render.PlayerPresentation();
        }

        private void drawCollectionHud(Graphics2D g) {
            var summary=fixed.collectedMaterials().summary();
            int width=Math.max(1,Math.min(780,getWidth()-16)), x=getWidth()-width-8;
            if(!summary.equals(hudSummary)) {
                hudSummary=summary; hudLines=miningsim.app.CollectionHud.lines(summary); hudWrapWidth=-1;
            }
            if(hudWrapWidth!=width) {
                hudWrapWidth=width;
                wrappedHudLines=miningsim.app.CollectionHud.wrap(hudLines,Math.max(1,width-16),g.getFontMetrics()::stringWidth);
            }
            int lineHeight=g.getFontMetrics().getHeight();
            int bottom=getHeight()-28, top=diagnostics?(fixed!=null?350:445):110;
            int available=Math.max(0,bottom-top-8);
            int shown=Math.min(wrappedHudLines.size(),Math.max(0,(available-16)/lineHeight));
            int height=16+shown*lineHeight;
            int y=bottom-height;
            if(shown==0) return;
            g.setColor(new Color(0,0,0,220)); g.fillRect(x,y,width,height);
            g.setColor(Color.WHITE);
            int baseline=y+8+g.getFontMetrics().getAscent();
            for(int i=0;i<shown;i++) g.drawString(wrappedHudLines.get(i),x+8,baseline+i*lineHeight);
        }

        private void outline(Graphics2D g,int x,int y,int width,int height,Color color) {
            int sx=(int)Math.round(camera.worldToScreenX(x)),sy=(int)Math.round(camera.worldToScreenY(y));
            int ex=(int)Math.round(camera.worldToScreenX(x+width)),ey=(int)Math.round(camera.worldToScreenY(y+height));
            g.setStroke(CURSOR_OUTER); g.setColor(Color.BLACK); g.drawRect(sx,sy,ex-sx,ey-sy);
            g.setStroke(CURSOR_INNER); g.setColor(color); g.drawRect(sx,sy,ex-sx,ey-sy);
        }
        private boolean dumpPotential() {
            if(fixed==null || dumpCount(dumpMaterial)==0 || world.hasChangeSink()) return false;
            for(int dy=-3;dy<=3;dy++) for(int dx=-3;dx<=3;dx++) {
                long x=(long)hoverX+dx,y=(long)hoverY+dy;
                if(ToolGeometry.contains(dx,dy,3) && x>=0 && y>=0 && x<world.width() && y<world.height()
                        && world.get((int)x,(int)y)==Material.AIR && fixed.blocks().blockAt((int)x,(int)y)==null) return true;
            }
            return false;
        }
        void drawToolPreview(Graphics2D g) {
            var interactionMode=displayMode();
            if(playerMode() && interactionMode==miningsim.app.InteractionMode.DUMP) {
                if(pointerVisible && world.contains(hoverX,hoverY)) outline(g,hoverX,hoverY,1,1,
                        dumpCount(dumpMaterial)>0 && !world.hasChangeSink() && fixed.playerDumpAccessible(hoverX,hoverY) ? Color.GREEN : Color.RED);
                return;
            }
            if(playerMode() && interactionMode==miningsim.app.InteractionMode.MINING) {
                if(pointerVisible && fixed!=null) {
                    var selection=miningsim.player.PlayerMiningTarget.select(world,fixed.blocks(),fixed.player(),camera.screenToWorldX(pointerX),camera.screenToWorldY(pointerY));
                    if(selection!=null) {
                        var result=selection.accessibility();
                        Color color=switch(result) { case ACCESSIBLE -> Color.GREEN; case OUT_OF_REACH -> Color.ORANGE; default -> Color.RED; };
                        var b=selection.block(); outline(g,b.x(),b.y(),fixed.blocks().rockBlockSizeCells(),fixed.blocks().rockBlockSizeCells(),color);
                        g.setColor(Color.BLACK); g.drawString(result.toString(),pointerX+13,pointerY-9);
                        g.setColor(color); g.drawString(result.toString(),pointerX+12,pointerY-10);
                    }
                }
                return;
            }
            if(playerMode() && interactionMode==miningsim.app.InteractionMode.COLLECT) {
                if(pointerVisible && world.contains(hoverX,hoverY)) {
                    int x=hoverX,y=hoverY; var material=world.get(x,y);
                    boolean exposed=y>0 && (world.get(x,y-1)==Material.AIR || world.get(x,y-1)==Material.WATER);
                    boolean supported=material==Material.SAND || material==Material.SOIL || material==Material.GRAVEL || material.isGrit();
                    var result=exposed && supported?miningsim.player.BlockAccessibility.checkUpperCell(world,fixed.player(),x,y):null;
                    Color color=result==null?Color.LIGHT_GRAY:result==miningsim.player.BlockAccessibility.Result.ACCESSIBLE?Color.GREEN:result==miningsim.player.BlockAccessibility.Result.OUT_OF_REACH?Color.ORANGE:Color.RED;
                    String label=result==null?"NO EXPOSED MATERIAL":result.toString();
                    outline(g,x,y,1,1,color);
                    g.setColor(Color.BLACK); g.drawString(label,pointerX+13,pointerY-9);
                    g.setColor(color); g.drawString(label,pointerX+12,pointerY-10);
                }
                return;
            }
            if(playerMode()) return;
            if(spawningPlayer) {
                if(pointerVisible && fixed!=null) { double x=camera.screenToWorldX(pointerX),y=camera.screenToWorldY(pointerY); playerOutline(g,x,y,miningsim.player.PlayerPlacement.canPlace(world,x,y)?Color.GREEN:Color.RED); }
                return;
            }
            if(!pointerVisible || (interactionMode!=miningsim.app.InteractionMode.COLLECT && interactionMode!=miningsim.app.InteractionMode.DUMP && !world.contains(hoverX,hoverY))) return;
            if(interactionMode==miningsim.app.InteractionMode.EDIT && fixed!=null && brush.isFixedRock() && !right) {
                var b=fixed.blocks(); int size=b.rockBlockSizeCells();
                outline(g,b.snapX(hoverX),b.snapY(hoverY),size,size,b.canPlace(hoverX,hoverY)?Color.GREEN:Color.RED);
                return;
            }
            int radius=interactionMode==miningsim.app.InteractionMode.COLLECT || interactionMode==miningsim.app.InteractionMode.DUMP?3:effectiveCellTool()==CellTool.PEN?0:3;
            boolean dumpAvailable=interactionMode==miningsim.app.InteractionMode.DUMP && dumpPotential();
            for(int dy=-radius;dy<=radius;dy++) for(int dx=-radius;dx<=radius;dx++) {
                if(!ToolGeometry.contains(dx,dy,radius) || !world.contains(hoverX+dx,hoverY+dy)) continue;
                // Draw only exposed edges of the discrete raster, clipped to the world.
                int x=hoverX+dx,y=hoverY+dy;
                int sx=(int)Math.round(camera.worldToScreenX(x)),sy=(int)Math.round(camera.worldToScreenY(y));
                int ex=(int)Math.round(camera.worldToScreenX(x+1)),ey=(int)Math.round(camera.worldToScreenY(y+1));
                for(int pass=0;pass<2;pass++) {
                    g.setStroke(pass==0?CURSOR_OUTER:CURSOR_INNER); g.setColor(pass==0?Color.BLACK:interactionMode==miningsim.app.InteractionMode.COLLECT?new Color(40,220,170,210):interactionMode==miningsim.app.InteractionMode.DUMP?(dumpAvailable?Color.GREEN:Color.GRAY):Color.WHITE);
                    if(!ToolGeometry.contains(dx-1,dy,radius) || !world.contains(x-1,y)) g.drawLine(sx,sy,sx,ey);
                    if(!ToolGeometry.contains(dx+1,dy,radius) || !world.contains(x+1,y)) g.drawLine(ex,sy,ex,ey);
                    if(!ToolGeometry.contains(dx,dy-1,radius) || !world.contains(x,y-1)) g.drawLine(sx,sy,ex,sy);
                    if(!ToolGeometry.contains(dx,dy+1,radius) || !world.contains(x,y+1)) g.drawLine(sx,ey,ex,ey);
                }
            }
            if(interactionMode==miningsim.app.InteractionMode.EDIT && !left && fixed!=null) {
                var b=fixed.blocks().blockAt(hoverX,hoverY);
                if(b!=null) outline(g,b.x(),b.y(),rockBlockSizeCells,rockBlockSizeCells,Color.ORANGE);
            }
        }
        private CellTool effectiveCellTool() { return interactionMode==miningsim.app.InteractionMode.MINING?CellTool.PEN:cellTool; }
        String toolLabel() {
            if(playerMode()) { var item=fixed.activeTool(); return item==null ? "Empty" : item.definition().displayName(); }
            if(interactionMode==miningsim.app.InteractionMode.MINING) return effectiveCellTool().toString();
            if(interactionMode==miningsim.app.InteractionMode.COLLECT) return "COLLECT";
            if(interactionMode==miningsim.app.InteractionMode.DUMP) return "DUMP";
            return fixed!=null && brush.isFixedRock()?"BLOCK "+rockBlockSizeCells+"x"+rockBlockSizeCells:effectiveCellTool()+" (B)";
        }
        FixedBlockSession fixedSession() { return fixed; }
        boolean paused() { return control.paused(); }
        Camera2D camera() { return camera; }
    }
}
