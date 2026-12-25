package miningsim.block;

import java.util.ArrayDeque;
import miningsim.simulation.Simulation;
import miningsim.world.Material;
import miningsim.world.World;

/** Commands, block motion, then cellular simulation, all on one owner thread. */
public final class FixedBlockSession {
    private final World world;
    private miningsim.world.GeologyProfile geologyProfile;
    /** Optional immutable original geology; assigned once before session publication. */
    public miningsim.world.GeologyProfile geologyProfile() { return geologyProfile; }
    public void installGeologyProfile(miningsim.world.GeologyProfile profile) {
        java.util.Objects.requireNonNull(profile);
        if (geologyProfile != null || profile.width() != world.width() || profile.height() != world.height())
            throw new IllegalArgumentException("Invalid or already installed geology profile");
        geologyProfile = profile;
    }
    private final FixedBlockWorld blocks;
    private final Simulation simulation;
    private final Mining mining;
    private boolean playerMiningHeld, playerMiningArmed;
    private boolean playerCollectHeld, playerCollectArmed;
    public static final int PLAYER_COLLECT_TICKS = 6;
    private int playerCollectX, playerCollectY;
    private int playerCollectProgress;
    private Material playerCollectMaterial;
    private miningsim.resource.OreComposition playerCollectOre;
    private MaterialCollection.Result playerCollectResult;
    private MaterialCollection playerCollection;
    private MaterialDump playerDump;
    private boolean playerDumpHeld, playerDumpArmed;
    private int playerDumpX, playerDumpY, playerDumpProgress;
    private Material playerDumpMaterial;
    private Inventory playerDumpInventory;
    private Inventory selectedDumpInventory;
    private Material selectedDumpMaterial;
    private miningsim.resource.OreComposition playerDumpOre;
    public static final int PLAYER_DUMP_TICKS = 6;
    private double miningCursorX, miningCursorY;
    private FixedBlockWorld.Block playerMiningBlock;
    private final Inventory inventory;
    private final java.util.Map<Long, Inventory> itemOwners = new java.util.HashMap<>();
    private Inventory playerInventory;
    private long activeToolId;
    private static final miningsim.item.ItemId PICKAXE = new miningsim.item.ItemId("miningsim:iron_pickaxe");
    private static final miningsim.item.ItemId SHOVEL = new miningsim.item.ItemId("miningsim:iron_shovel");
    public boolean hasActiveTool(miningsim.item.ItemId id) {
        var tool = activeTool();
        return tool != null && tool.itemId().equals(id);
    }
    public boolean hasPickaxe() { return hasActiveTool(PICKAXE); }
    public boolean hasShovel() { return hasActiveTool(SHOVEL); }
    public enum PlayerAction { NONE, MINING, COLLECT, DUMP }
    /** Owner-thread action derived from the actual equipped instance and validated dump selection. */
    public PlayerAction playerAction() {
        if (gameMode != GameMode.PLAYER || player == null || player.lifecycle() != miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE) return PlayerAction.NONE;
        if (selectedDumpMaterial != null && selectedDumpInventory == playerInventory && playerDump != null
                && playerDump.hasMaterial(selectedDumpMaterial)) return PlayerAction.DUMP;
        if (hasPickaxe()) return PlayerAction.MINING;
        if (hasShovel()) return PlayerAction.COLLECT;
        return PlayerAction.NONE;
    }
    public Material selectedDumpMaterial() { return playerAction() == PlayerAction.DUMP ? selectedDumpMaterial : null; }
    public boolean selectPlayerDump(Inventory expected, Material material) {
        if (gameMode != GameMode.PLAYER || player == null || player.lifecycle() != miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE
                || expected == null || expected != playerInventory || playerDump == null || material == null
                || !(material == Material.SAND || material == Material.SOIL || material == Material.GRAVEL || material.isGrit())
                || !playerDump.hasMaterial(material)) return false;
        cancelPlayerMining(); cancelPlayerCollect(); cancelPlayerDump();
        selectedDumpInventory = expected; selectedDumpMaterial = material;
        return true;
    }
    public void clearPlayerDumpSelection() {
        selectedDumpInventory = null; selectedDumpMaterial = null; cancelPlayerDump();
    }
    public boolean pickaxeRequired() { return playerMiningHeld && !hasPickaxe(); }
    public boolean shovelRequired() { return playerCollectHeld && !hasShovel(); }
    private void toolChanged() { cancelPlayerMining(); cancelPlayerCollect(); }

    /** Owner-thread view: zero denotes an empty slot. */
    public long activeToolId() { return activeToolId; }
    public miningsim.item.ItemInstance activeTool() {
        if (playerInventory == null || activeToolId == 0) return null;
        var item = playerInventory.instance(activeToolId);
        if (item != null) return item;
        throw new IllegalStateException("Active tool no longer owned");
    }
    /** Revalidate the captured inventory and exact instance on the owner thread. */
    public boolean equipTool(Inventory expected, long id) {
        if (expected == null || expected != playerInventory || player == null || id <= 0) return false;
        for (var slot : expected.view().slots()) {
            var item = slot.instance();
            if (item != null && item.instanceId() == id && item.definition().category() == miningsim.item.ItemCategory.TOOL) {
                if (activeToolId != id) { activeToolId = id; toolChanged(); } return true;
            }
        }
        return false;
    }
    public boolean unequipTool(Inventory expected, long id) {
        if (expected == null || expected != playerInventory || player == null || id == 0 || id != activeToolId) return false;
        activeToolId = 0; toolChanged(); return true;
    }
    private void bindPlayerEquipment(Inventory inv) {
        inv.onInstanceRemoved(id -> { if (id == activeToolId) { activeToolId = 0; toolChanged(); } });
    }
    public static final InventoryCapacity PLAYER_CAPACITY = InventoryCapacity.limited(50_000_000L, 40_000_000L, 20);
    private miningsim.item.ItemIdAllocator itemIds = new miningsim.item.ItemIdAllocator();
    private final MaterialCollection collection;
    private final CollectionController collectionController;
    private final MaterialDump dump;
    private final DumpController dumpController;
    private final ArrayDeque<Runnable> commands=new ArrayDeque<>();
    private long cellularTicks;
    private miningsim.player.PlayerSnapshot player;
    /** First crushing move, in cells; tick is one-based and counts physical session ticks. */
    public record Crushing(long blockId, int oldX, int oldY, int newX, int newY, int size, long tick) { }
    private Crushing crushing;
    public Crushing crushing() { return crushing; }
    private double playerImmersion;
    private double playerBurial;
    public double playerBurial() { return playerBurial; }
    public enum GameMode { SANDBOX, PLAYER }
    private GameMode gameMode = GameMode.SANDBOX;
    private boolean inputLeft, inputRight, inputUp, inputDown, jumpRequested, runRequested, crouchRequested;
    public enum PlayerSpawnResult { SPAWNED, ALREADY_PRESENT, INVALID_POSITION, STARTER_TOOLS_UNAVAILABLE }
    /** Owner-thread administrative operation; no simulation tick or world mutation. */
    public PlayerSpawnResult spawnPlayer(double x, double y) {
        if (player != null) return PlayerSpawnResult.ALREADY_PRESENT;
        if (!miningsim.player.PlayerPlacement.canPlace(world,x,y)) return PlayerSpawnResult.INVALID_POSITION;
        var newInventory = new Inventory(PLAYER_CAPACITY, inventory.registry());
        var stagedIds = miningsim.item.ItemIdAllocator.restore(itemIds.state());
        for (var id : new miningsim.item.ItemId[] { PICKAXE, SHOVEL }) {
            var definition = inventory.registry().find(id).orElse(null);
            if (definition == null || definition.category() != miningsim.item.ItemCategory.TOOL
                    || definition.storagePolicy() != miningsim.item.StoragePolicy.INDIVIDUAL
                    || ItemSpawn.add(newInventory, stagedIds, id, 1).added() != 1)
                return PlayerSpawnResult.STARTER_TOOLS_UNAVAILABLE;
        }
        itemIds = stagedIds;
        newInventory.bindInstanceAdmission(id -> itemIds.state()==0 || id<itemIds.state());
        newInventory.bindOwners(itemOwners);
        bindPlayerEquipment(newInventory);
        var initial=miningsim.player.PlayerSnapshot.standing(x,y);
        player=new miningsim.player.PlayerSnapshot(x,y,initial.facing(),initial.posture(),initial.lifecycle(),0,0,
                miningsim.player.PlayerMovement.grounded(world,x,y),false);
        playerImmersion=miningsim.player.PlayerImmersion.calculate(world,x,y,initial.posture());
        playerBurial=miningsim.player.PlayerBurial.calculate(world,x,y,initial.posture());
        playerInventory=newInventory;
        playerCollection=new MaterialCollection(world,blocks,newInventory);
        playerDump=new MaterialDump(world,blocks,newInventory);
        return PlayerSpawnResult.SPAWNED;
    }
    public record RemovalConsent(Inventory inventory, Inventory.Snapshot contents) { }
    public Inventory playerInventory() { return playerInventory; }
    public RemovalConsent playerRemovalConsent() { return playerInventory == null ? null : new RemovalConsent(playerInventory, playerInventory.snapshot()); }
    /** Refuse stale consent, including a different player, without changing session state. */
    public boolean removePlayer(RemovalConsent consent) {
        if (playerInventory == null || consent == null || consent.inventory() != playerInventory || !consent.contents().equals(playerInventory.snapshot())) return false;
        clearPlayerDumpSelection(); playerInventory.retire(); playerInventory=null; activeToolId=0; playerCollection=null; playerDump=null; player=null; crushing=null; playerBurial=0; gameMode=GameMode.SANDBOX; clearPlayerInput(); return true;
    }
    public void removePlayer() { if (playerInventory != null && playerInventory.isEmpty()) removePlayer(playerRemovalConsent()); }
    public miningsim.player.PlayerSnapshot player() { return player; }
    public GameMode gameMode() { return gameMode; }
    public boolean setGameMode(GameMode mode) {
        java.util.Objects.requireNonNull(mode);
        if (mode == GameMode.PLAYER && player == null) return false;
        clearPlayerInput(); if(gameMode!=mode) { clearPlayerDumpSelection(); mining.stop(); collectionController.stop(); dumpController.stop(); } gameMode=mode; return true;
    }
    public void clearPlayerInput() { inputLeft=false; inputRight=false; inputUp=false; inputDown=false; jumpRequested=false; runRequested=false; crouchRequested=false; cancelPlayerMining(); cancelPlayerCollect(); cancelPlayerDump(); }
    public void playerDumpPress(int x, int y, Material material) {
        if (playerDumpHeld) return;
        playerDumpHeld=true; playerDumpX=x; playerDumpY=y; playerDumpMaterial=material;
        playerDumpInventory=playerInventory; playerDumpProgress=0; playerDumpOre=null;
        playerDumpArmed=gameMode==GameMode.PLAYER && player!=null && player.lifecycle()==miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE && playerDump!=null && playerDump.hasMaterial(material);
    }
    public void playerDumpAim(int x, int y) {
        if (x!=playerDumpX || y!=playerDumpY) playerDumpProgress=0;
        playerDumpX=x; playerDumpY=y;
    }
    public void playerDumpRelease() { playerDumpHeld=false; cancelPlayerDump(); }
    public void cancelPlayerDump() { playerDumpArmed=false; playerDumpProgress=0; playerDumpInventory=null; playerDumpOre=null; }
    public boolean playerDumpAccessible(int x, int y) {
        var p=player;
        return p!=null && p.lifecycle()==miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE
                && world.contains(x,y) && blocks.blockAt(x,y)==null && world.get(x,y)==Material.AIR
                && !(x<p.maxX() && p.minX()<x+1.0 && y<p.maxY() && p.minY()<y+1.0)
                && miningsim.player.BlockAccessibility.checkCellCentre(world,p,x,y)==miningsim.player.BlockAccessibility.Result.ACCESSIBLE;
    }
    private void updatePlayerDump() {
        if (selectedDumpMaterial != null && (gameMode != GameMode.PLAYER || player == null
                || player.lifecycle() != miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE
                || selectedDumpInventory != playerInventory || playerDump == null || !playerDump.hasMaterial(selectedDumpMaterial))) clearPlayerDumpSelection();
        if (!playerDumpArmed) return;
        if (gameMode!=GameMode.PLAYER || playerDumpInventory!=playerInventory || playerDump==null
                || !playerDump.hasMaterial(playerDumpMaterial) || !playerDumpAccessible(playerDumpX,playerDumpY)) {
            cancelPlayerDump(); return;
        }
        var ore=playerDumpInventory.firstBulkFraction(playerDumpMaterial);
        if (!ore.equals(playerDumpOre)) { playerDumpProgress=0; playerDumpOre=ore; }
        if (++playerDumpProgress<PLAYER_DUMP_TICKS) return;
        playerDumpProgress=0;
        if (playerDump.dump(playerDumpX,playerDumpY,playerDumpMaterial)!=MaterialDump.Result.DUMPED
                || !playerDump.hasMaterial(playerDumpMaterial)) cancelPlayerDump();
        if (selectedDumpMaterial != null && !playerDump.hasMaterial(selectedDumpMaterial)) clearPlayerDumpSelection();
    }
    public void playerCollectPress(int x, int y) {
        if (playerCollectHeld) return;
        playerCollectHeld=true; playerCollectAim(x,y);
        playerCollectArmed=gameMode==GameMode.PLAYER && player!=null && player.lifecycle()==miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE && hasShovel();
    }
    public void playerCollectAim(int x,int y) { if(x!=playerCollectX || y!=playerCollectY) { resetPlayerCollectProgress(); playerCollectResult=null; } playerCollectX=x; playerCollectY=y; }
    public void playerCollectRelease() { playerCollectHeld=false; cancelPlayerCollect(); }
    public void cancelPlayerCollect() { playerCollectArmed=false; resetPlayerCollectProgress(); playerCollectResult=null; }
    private void resetPlayerCollectProgress() { playerCollectProgress=0; playerCollectMaterial=null; playerCollectOre=null; }
    public MaterialCollection.Result playerCollectResult() { return playerCollectResult; }
    private void updatePlayerCollection() {
        if (!playerCollectArmed) return;
        if (gameMode!=GameMode.PLAYER || player==null || player.lifecycle()!=miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE || playerInventory==null || !hasShovel()) { cancelPlayerCollect(); return; }
        int x=playerCollectX,y=playerCollectY;
        if (!world.contains(x,y) || y==0) { resetPlayerCollectProgress(); playerCollectResult=null; return; }
        Material material=world.get(x,y), above=world.get(x,y-1);
        if (!(material==Material.SAND || material==Material.SOIL || material==Material.GRAVEL || material.isGrit())
                || !(above==Material.AIR || above==Material.WATER)
                || miningsim.player.BlockAccessibility.checkUpperCell(world,player,x,y)!=miningsim.player.BlockAccessibility.Result.ACCESSIBLE) {
            resetPlayerCollectProgress(); playerCollectResult=null; return;
        }
        var ore=world.gritOre(x,y);
        if (material!=playerCollectMaterial || !ore.equals(playerCollectOre)) {
            resetPlayerCollectProgress(); playerCollectMaterial=material; playerCollectOre=ore;
        }
        if (++playerCollectProgress < PLAYER_COLLECT_TICKS) return;
        var result=playerCollection.collect(x,y);
        playerCollectResult=result==MaterialCollection.Result.NO_MASS || result==MaterialCollection.Result.NO_VOLUME ? result : null;
        resetPlayerCollectProgress();
    }
    /** Owner-thread pointer events. A failed or cancelled press cannot rearm until release. */
    public void playerMiningPress(double x, double y) {
        if (playerMiningHeld) return;
        playerMiningHeld=true; miningCursorX=x; miningCursorY=y;
        var target=miningsim.player.PlayerMiningTarget.select(world,blocks,player,x,y);
        playerMiningBlock=target==null?null:target.block();
        playerMiningArmed=gameMode==GameMode.PLAYER && player!=null && player.lifecycle()==miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE && playerMiningBlock!=null && hasPickaxe();
    }
    public void playerMiningAim(double x,double y) { miningCursorX=x; miningCursorY=y; }
    public void playerMiningRelease() { playerMiningHeld=false; cancelPlayerMining(); }
    public void cancelPlayerMining() { if (playerMiningArmed || gameMode==GameMode.PLAYER) mining.stop(); playerMiningArmed=false; playerMiningBlock=null; }
    private void updatePlayerMining() {
        if (!playerMiningArmed) return;
        var target=miningsim.player.PlayerMiningTarget.select(world,blocks,player,miningCursorX,miningCursorY);
        if (gameMode!=GameMode.PLAYER || player==null || player.lifecycle()!=miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE || !hasPickaxe()
                || target==null || target.block().id()!=playerMiningBlock.id()
                || target.block().x()!=playerMiningBlock.x() || target.block().y()!=playerMiningBlock.y()
                || target.accessibility()!=miningsim.player.BlockAccessibility.Result.ACCESSIBLE
                || !blocks.miningEligibleAt(target.block().x(),target.block().y())) {
            cancelPlayerMining(); return;
        }
        mining.select(true,target.block().x(),target.block().y());
    }
    public void playerInput(boolean left, boolean right, boolean jump) {
        playerInput(left,right,jump,false);
    }
    public void playerInput(boolean left, boolean right, boolean jump, boolean run) {
        playerInput(left,right,jump,run,false);
    }
    public void playerInput(boolean left, boolean right, boolean jump, boolean run, boolean crouch) {
        playerInput(left,right,false,false,jump,run,crouch);
    }
    public void playerInput(boolean left, boolean right, boolean up, boolean down, boolean jump, boolean run, boolean crouch) {
        if (gameMode != GameMode.PLAYER || player == null || player.lifecycle() != miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE) return;
        inputLeft=left; inputRight=right; inputUp=up; inputDown=down;
        jumpRequested |= jump && player.locomotionMode() != miningsim.player.PlayerSnapshot.LocomotionMode.SWIMMING;
        runRequested=run; crouchRequested=crouch;
    }
    public boolean runRequested() { return runRequested; }
    public boolean crouchRequested() { return crouchRequested; }
    public int playerDirectionX() { return (inputRight?1:0)-(inputLeft?1:0); }
    public int playerDirectionY() { return (inputDown?1:0)-(inputUp?1:0); }
    public double playerImmersion() { return playerImmersion; }
    public boolean standBlocked() { return player != null && player.posture() == miningsim.player.PlayerSnapshot.Posture.CROUCHING && !miningsim.player.PlayerPlacement.canPlace(world, player.x(), player.y()); }
    public double playerTargetSpeed() { return player != null && player.locomotionMode() == miningsim.player.PlayerSnapshot.LocomotionMode.SWIMMING ? (playerDirectionX() == 0 && playerDirectionY() == 0 ? 0 : miningsim.player.MovementConfig.DEFAULT.swimSpeed()) : miningsim.player.PlayerMovement.targetSpeed(playerDirectionX(),runRequested,player == null ? miningsim.player.PlayerSnapshot.Posture.STANDING : player.posture()); }
    public FixedBlockSession(World world,long seed) { this(world,seed,FixedBlockWorld.DEFAULT_BLOCK_SIZE); }
    public FixedBlockSession(World world,long seed,int rockBlockSizeCells) { this(world,seed,rockBlockSizeCells,new Inventory(InventoryCapacity.unlimitedCapacity(),miningsim.item.BuiltInItemCatalog.registry())); }
    public FixedBlockSession(World world,long seed,int rockBlockSizeCells,Inventory inventory) { this(world,seed,rockBlockSizeCells,inventory,1); }
    private FixedBlockSession(World world,long seed,int rockBlockSizeCells,Inventory inventory,long allocatorState) {
        this.world=java.util.Objects.requireNonNull(world); this.inventory=java.util.Objects.requireNonNull(inventory);
        itemIds=miningsim.item.ItemIdAllocator.restore(allocatorState);
        blocks=new FixedBlockWorld(world,rockBlockSizeCells); simulation=new Simulation(world,seed); mining=new Mining(blocks,world);
        collection=new MaterialCollection(world,blocks,inventory); collectionController=new CollectionController(collection);
        dump=new MaterialDump(world,blocks,inventory); dumpController=new DumpController(dump);
        inventory.bindInstanceAdmission(id -> itemIds.state()==0 || id<itemIds.state());
        inventory.bindOwners(itemOwners);
    }
    public World world() { return world; }
    public FixedBlockWorld blocks() { return blocks; }
    public Mining mining() { return mining; }
    public Inventory inventory() { return inventory; }
    public long itemAllocatorState() { return itemIds.state(); }
    public long allocateItemId() { return itemIds.allocate(); }
    /** Owner-thread sandbox operation; never advances simulation time. */
    public ItemSpawn.Result spawnItem(miningsim.item.ItemId id, int quantity) {
        return ItemSpawn.add(inventory, itemIds, id, quantity);
    }
    /** The identity captured by the caller must still be the current player inventory. */
    public ItemSpawn.Result spawnPlayerItem(Inventory expected, miningsim.item.ItemId id, int quantity) {
        if (expected == null || player == null || expected != playerInventory)
            return new ItemSpawn.Result(quantity, 0, quantity, ItemSpawn.Reason.STALE_TARGET);
        return ItemSpawn.add(expected, itemIds, id, quantity);
    }
    /** Construct a new session from validated inventory data and an allocator checkpoint. */
    public static FixedBlockSession restore(World world, long seed, int blockSize, Inventory inventory, long state) {
        if (!inventory.allocatedInstanceIdsFit(state)) throw new IllegalArgumentException("Allocator precedes an owned ID");
        return new FixedBlockSession(world, seed, blockSize, inventory, state);
    }
    /** Install persisted player data on an unpublished session, without a physics tick. */
    public void restorePlayer(miningsim.player.PlayerSnapshot saved, Inventory savedInventory, GameMode mode) {
        java.util.Objects.requireNonNull(mode);
        if (player != null || playerInventory != null || (saved == null) != (savedInventory == null)
                || saved == null && mode == GameMode.PLAYER) throw new IllegalArgumentException("Invalid player section");
        if (saved != null) {
            if (!PLAYER_CAPACITY.equals(savedInventory.capacity()))
                throw new IllegalArgumentException("Invalid player inventory capacity");
            if (saved.lifecycle() == miningsim.player.PlayerSnapshot.Lifecycle.CRUSHED
                    || saved.minX() < 0 || saved.maxX() > world.width() || saved.minY() < 0 || saved.maxY() > world.height()
                    || savedInventory.registry() != inventory.registry() || !savedInventory.allocatedInstanceIdsFit(itemIds.state()))
                throw new IllegalArgumentException("Invalid player state, inventory or allocator");
            savedInventory.bindInstanceAdmission(id -> itemIds.state()==0 || id<itemIds.state());
            savedInventory.bindOwners(itemOwners);
            bindPlayerEquipment(savedInventory);
            boolean overlap=!miningsim.player.PlayerPlacement.canPlace(world,saved.x(),saved.y(),saved.posture());
            player=new miningsim.player.PlayerSnapshot(saved.x(),saved.y(),saved.facing(),saved.posture(),saved.lifecycle(),
                    saved.velocityX(),saved.velocityY(),saved.velocityY()>=0 && miningsim.player.PlayerMovement.grounded(world,saved.x(),saved.y()),overlap,saved.locomotionMode());
            playerImmersion=miningsim.player.PlayerImmersion.calculate(world,saved.x(),saved.y(),saved.posture());
            playerBurial=miningsim.player.PlayerBurial.calculate(world,saved.x(),saved.y(),saved.posture());
            playerInventory=savedInventory;
            playerCollection=new MaterialCollection(world,blocks,savedInventory);
            playerDump=new MaterialDump(world,blocks,savedInventory);
        }
        gameMode=mode;
    }
    public Inventory collectedMaterials() { return inventory; }
    public MaterialCollection collection() { return collection; }
    public CollectionController collectionController() { return collectionController; }
    public MaterialDump dump() { return dump; }
    public DumpController dumpController() { return dumpController; }
    public long cellularTicks() { return cellularTicks; }
    public void enqueue(Runnable command) { commands.addLast(java.util.Objects.requireNonNull(command)); }
    public void applyCommands() { while(!commands.isEmpty()) commands.removeFirst().run(); }
    /** Apply exactly the commands preceding this owner-thread barrier, without a physics tick. */
    public void applyCommandsAtSaveBarrier() {
        int count=commands.size();
        for(int i=0;i<count;i++) commands.removeFirst().run();
    }
    public boolean hasPendingCommands() { return !commands.isEmpty(); }
    public void tick() {
        applyCommands(); blocks.step(this::onBlockMoved); if(gameMode==GameMode.PLAYER) updatePlayerMining(); mining.tick(); if(gameMode==GameMode.PLAYER) updatePlayerCollection(); else collectionController.tick(); if(gameMode==GameMode.PLAYER) updatePlayerDump(); else dumpController.tick(); simulation.step(); cellularTicks++;
        if (player!=null) {
            playerBurial=miningsim.player.PlayerBurial.calculate(world,player.x(),player.y(),player.posture());
            if (player.lifecycle()!=miningsim.player.PlayerSnapshot.Lifecycle.CRUSHED) {
                var lifecycle=playerBurial>=miningsim.player.PlayerBurial.THRESHOLD ? miningsim.player.PlayerSnapshot.Lifecycle.BURIED : miningsim.player.PlayerSnapshot.Lifecycle.ACTIVE;
                if (lifecycle!=player.lifecycle()) {
                    var p=player;
                    player=new miningsim.player.PlayerSnapshot(p.x(),p.y(),p.facing(),p.posture(),lifecycle,0,0,false,p.overlap(),p.locomotionMode());
                    clearPlayerInput();
                }
            }
            player=miningsim.player.PlayerMovement.tick(world,player,playerDirectionX(),playerDirectionY(),jumpRequested,runRequested,crouchRequested);
            playerImmersion=miningsim.player.PlayerImmersion.calculate(world,player.x(),player.y(),player.posture());
        }
        jumpRequested=false;
    }
    private void onBlockMoved(long id, int oldX, int oldY, int newX, int newY, int size) {
        var p=player;
        if (p==null || p.lifecycle()==miningsim.player.PlayerSnapshot.Lifecycle.CRUSHED) return;
        if (oldX < p.maxX() && p.minX() < oldX+size && oldY < p.maxY() && p.minY() < newY+size) {
            crushing=new Crushing(id,oldX,oldY,newX,newY,size,cellularTicks+1);
            player=new miningsim.player.PlayerSnapshot(p.x(),p.y(),p.facing(),p.posture(),miningsim.player.PlayerSnapshot.Lifecycle.CRUSHED,0,0,false,p.overlap(),p.locomotionMode());
            clearPlayerInput();
        }
    }
    /** Rasterize a stroke segment in grid coordinates; points outside the world are ignored. */
    public void blockStroke(int x0,int y0,int x1,int y1,boolean erase) {
        blockStroke(x0,y0,x1,y1,erase,Material.STONE);
    }
    public void blockStroke(int x0,int y0,int x1,int y1,boolean erase,Material material) {
        if(!world.contains(x0,y0) || !world.contains(x1,y1)) return;
        int x=blocks.snapX(x0),y=blocks.snapY(y0),endX=blocks.snapX(x1),endY=blocks.snapY(y1);
        int size=blocks.rockBlockSizeCells();
        int dx=Math.abs(endX-x)/size,dy=Math.abs(endY-y)/size,sx=x<endX?size:-size,sy=y<endY?size:-size,error=dx-dy;
        while(true) {
            if(erase) blocks.removeAt(x,y); else blocks.place(x,y,true,material);
            if(x==endX && y==endY) break;
            int twice=2*error; if(twice>-dy) { error-=dy; x+=sx; } if(twice<dx) { error+=dx; y+=sy; }
        }
    }
    public void paintCells(int cx,int cy,int radius,Material material) {
        if(material.isFixedRock()) throw new IllegalArgumentException("Rock must be placed as blocks");
        if(!world.contains(cx,cy)) return;
        for(int dy=-radius;dy<=radius;dy++) for(int dx=-radius;dx<=radius;dx++) {
            int x=cx+dx,y=cy+dy;
            if(miningsim.app.ToolGeometry.contains(dx,dy,radius) && world.contains(x,y) && blocks.blockAt(x,y)==null) {
                var result=world.set(x,y,material);
                if(material.isGrit() && result!=World.Mutation.REJECTED) world.setGritOre(x,y,miningsim.resource.OreComposition.EMPTY);
            }
        }
    }
    public void penStroke(int x0,int y0,int x1,int y1,Material material) {
        miningsim.app.ToolGeometry.line(x0,y0,x1,y1,(x,y)->paintCells(x,y,0,material));
    }
    /** Erase whole owned blocks touched by the same one-cell line used for cell erasure. */
    public void penEraseStroke(int x0,int y0,int x1,int y1) {
        miningsim.app.ToolGeometry.line(x0,y0,x1,y1,(x,y)-> {
            blocks.removeAt(x,y);
            paintCells(x,y,0,Material.AIR);
        });
    }
}
