package miningsim.block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayDeque;
import java.util.HashSet;
import miningsim.resource.SubstanceId;
import miningsim.resource.OreComposition;
import miningsim.world.Material;
import miningsim.world.World;

/** Single-owner grid blocks. World rock cells are the block's representation, not extra matter. */
public final class FixedBlockWorld {
    public static final int DEFAULT_BLOCK_SIZE=8;
    /** Number of unsupported fixed ticks spent stationary before a new fall. */
    public static final int FALL_DELAY_TICKS=8;
    public static final int STALLED_MINING_DELAY_TICKS=30;
    /** Historical STONE range, retained for callers of the original support API. */
    public static final int MAX_HORIZONTAL_SUPPORT_DISTANCE_CELLS=Material.STONE.rockSupportRangeCells();
    public static final int SUPPORT_BUDGET=240;
    public static final int WATER_SEARCH_RADIUS=32;
    public static final int WATER_MAX_VISITS=8192;
    public static final int WATER_MAX_CHECKS=32768;
    public static final int WATER_VENT_MAX_DISTANCE=128;
    public static final int GRANULAR_SEARCH_RADIUS=16;
    public static final int GRANULAR_MAX_VISITS=8192;
    public static final int GRANULAR_MAX_CHECKS=32768;
    public static final int GRANULAR_TICK_MAX_VISITS=32768;
    public static final int GRANULAR_TICK_MAX_CHECKS=131072;
    public static final int GRANULAR_CELL_COST=1;
    public static final int GRANULAR_BUDGET_AREA_DIVISOR=1;
    private static final int GRANULAR_DIAMETER=2*GRANULAR_SEARCH_RADIUS+1;
    private static final int[][] GRANULAR_LEFT_FIRST={{-1,0},{1,0},{0,1},{0,-1}};
    private static final int[][] GRANULAR_RIGHT_FIRST={{1,0},{-1,0},{0,1},{0,-1}};
    public enum State { STATIC, FALLING }
    public enum MoveResult { MOVED, SUPPORTED, OBSTRUCTED }
    /** Called after a successful move; coordinates and size are in world cells, Y down. */
    @FunctionalInterface public interface MoveListener {
        void moved(long id, int oldX, int oldY, int newX, int newY, int size);
    }
    public enum Reason { NONE, PINNED, WAITING_FOR_FALL, SUPPORTED_BY_SOLID, BLOCKED_BY_STONE, WATER_DISPLACEMENT_BLOCKED, WATER_SEARCH_BUDGET_EXCEEDED, INVALID_OR_STALE_PLAN, GRANULAR_BUDGET, GRANULAR_NO_SPACE, GRANULAR_RADIUS_LIMIT, GRANULAR_SEARCH_LIMIT, GRANULAR_TICK_LIMIT, MIXED_WATER_GRANULAR }
    public record BlockDiagnostic(long id,Reason reason,int visits,int checks,int particles,int displacedSources,boolean cached,int stationaryTicks) { }
    public record TickDiagnostics(int waterAttempts,int moved,int maxVisits,int maxChecks) { }
    public record GranularDiagnostics(int attempts,int moved,int particles,int budgetFailures,int spaceFailures,int limitFailures,int mixedFailures,int visits,int checks) { }
    public record SupportDiagnostics(int supported,int unsupported,int waiting,long analysisNanos,int processed,int contacts) { }
    /** distanceCells is the legacy STONE-equivalent cost, not a geometric distance in mixed rock. */
    public record BlockSupport(long id,boolean supported,int distanceCells,State state,int remainingDelayTicks,int supportCost,int rangeCells) { }
    public record Block(long id,int x,int y,State state,SubstanceId substance,OreComposition ores) { }
    /** Authoritative block fields; diagnostics are intentionally omitted. */
    public record SavedBlock(long id,int x,int y,State state,int unsupportedTicks,boolean pinned,Material material,OreComposition ores) {
        public SavedBlock(long id,int x,int y,State state,int unsupportedTicks,boolean pinned,Material material) { this(id,x,y,state,unsupportedTicks,pinned,material,OreComposition.EMPTY); }
        public SavedBlock(long id,int x,int y,State state,int unsupportedTicks,boolean pinned) { this(id,x,y,state,unsupportedTicks,pinned,Material.STONE); }
    }
    public record SavedState(long nextId,List<SavedBlock> blocks) { public SavedState { blocks=List.copyOf(blocks); } }
    private static final class Entry {
        final long id; final Material material; final OreComposition ores; int x,y; State state=State.STATIC; boolean pinned,provenGranularCapacity,recheckingGranular,movedThisTick; Reason reason=Reason.NONE; int visits,checks,particles,displacedSources,unsupportedTicks,stationaryTicks,supportDistance=Integer.MAX_VALUE; long failedGranularRevision=-1; Map<Long,Material> failedGranularCells=Map.of();
        Entry(long id,int x,int y,boolean pinned,Material material,OreComposition ores) { this.id=id; this.x=x; this.y=y; this.pinned=pinned; this.material=material; this.ores=ores; }
        Block snapshot() { return new Block(id,x,y,state,material.rockSubstance(),ores); }
    }
    private final World world;
    private final int rockBlockSizeCells;
    private final int yOffset;
    private final int granularMaxVisits,granularMaxChecks;
    private final Map<Long,Entry> byCell=new HashMap<>();
    private java.util.function.LongConsumer removalListener=id->{};
    private long nextId=1,rejected,updateNanos,ticks,obstructed;
    private int waterAttempts,moved,maxVisits,maxChecks;
    private int granularAttempts,granularMoved,granularParticles,granularBudgetFailures,granularSpaceFailures,granularLimitFailures,granularMixedFailures,granularVisits,granularChecks;
    private final int[] granularQueue=new int[GRANULAR_DIAMETER*GRANULAR_DIAMETER];
    private final int[] granularSeen=new int[GRANULAR_DIAMETER*GRANULAR_DIAMETER];
    private final byte[] granularDistance=new byte[GRANULAR_DIAMETER*GRANULAR_DIAMETER];
    private final int[] granularParent=new int[GRANULAR_DIAMETER*GRANULAR_DIAMETER];
    private int granularGeneration;
    private java.util.Set<Long> hypotheticalRemoval=java.util.Set.of();
    private SupportDiagnostics supportDiagnostics=new SupportDiagnostics(0,0,0,0,0,0);
    public FixedBlockWorld(World world) { this(world,DEFAULT_BLOCK_SIZE); }
    public FixedBlockWorld(World world,int rockBlockSizeCells) { this(world,rockBlockSizeCells,GRANULAR_MAX_VISITS,GRANULAR_MAX_CHECKS); }
    FixedBlockWorld(World world,int rockBlockSizeCells,int granularMaxVisits,int granularMaxChecks) {
        this.world=java.util.Objects.requireNonNull(world);
        if(rockBlockSizeCells!=4 && rockBlockSizeCells!=8) throw new IllegalArgumentException("Rock block size must be 4 or 8");
        if(granularMaxVisits<1 || granularMaxVisits>GRANULAR_MAX_VISITS || granularMaxChecks<1 || granularMaxChecks>GRANULAR_MAX_CHECKS) throw new IllegalArgumentException("Invalid granular search limits");
        this.granularMaxVisits=granularMaxVisits; this.granularMaxChecks=granularMaxChecks;
        this.rockBlockSizeCells=rockBlockSizeCells;
        if(world.mode()!=World.Mode.BEDROCK_ENABLED || world.hasChangeSink()) throw new IllegalArgumentException("Fixed blocks require an independent bedrock world");
        yOffset=Math.floorMod(world.height()-1,rockBlockSizeCells);
    }
    public int rockBlockSizeCells() { return rockBlockSizeCells; }
    /** Identity check for read-only queries pairing this registry with its authoritative world. */
    public boolean ownsWorld(World candidate) { return world == candidate; }
    public int yOffset() { return yOffset; }
    private long key(int x,int y) { return (long)y*world.width()+x; }
    public int snapX(int x) { return Math.floorDiv(x,rockBlockSizeCells)*rockBlockSizeCells; }
    public int snapY(int y) { return Math.floorDiv(y-yOffset,rockBlockSizeCells)*rockBlockSizeCells+yOffset; }
    public int size() { return byCell.size(); }
    public long rejected() { return rejected; }
    public long updateNanos() { return updateNanos; }
    public long ticks() { return ticks; }
    public long obstructed() { return obstructed; }
    public TickDiagnostics tickDiagnostics() { return new TickDiagnostics(waterAttempts,moved,maxVisits,maxChecks); }
    public GranularDiagnostics granularDiagnostics() { return new GranularDiagnostics(granularAttempts,granularMoved,granularParticles,granularBudgetFailures,granularSpaceFailures,granularLimitFailures,granularMixedFailures,granularVisits,granularChecks); }
    public SupportDiagnostics supportDiagnostics() { return supportDiagnostics; }
    public BlockSupport blockSupportAt(int x,int y) {
        if(!world.contains(x,y)) return null;
        var e=byCell.get(key(snapX(x),snapY(y))); if(e==null) return null;
        int cost=e.supportDistance==Integer.MAX_VALUE?-1:e.supportDistance;
        return new BlockSupport(e.id,cost>=0,cost<0?-1:cost*MAX_HORIZONTAL_SUPPORT_DISTANCE_CELLS/SUPPORT_BUDGET,e.state,Math.max(0,FALL_DELAY_TICKS-e.unsupportedTicks),cost,e.material.rockSupportRangeCells());
    }
    public List<BlockDiagnostic> diagnostics() { return byCell.values().stream().sorted(Comparator.comparingLong(e->e.id)).map(e->new BlockDiagnostic(e.id,e.reason,e.visits,e.checks,e.particles,e.displacedSources,e.failedGranularRevision==world.mutationRevision() && (e.reason==Reason.GRANULAR_NO_SPACE || e.reason==Reason.GRANULAR_RADIUS_LIMIT || e.reason==Reason.GRANULAR_SEARCH_LIMIT || e.reason==Reason.MIXED_WATER_GRANULAR),e.stationaryTicks)).toList(); }
    public String miningIneligibilityAt(int x,int y) {
        if(!world.contains(x,y)) return "NO_BLOCK";
        var e=byCell.get(key(snapX(x),snapY(y)));
        if(e==null) return "NO_BLOCK";
        if(e.pinned) return "PINNED";
        if(e.reason==Reason.WAITING_FOR_FALL) return "WAITING_FOR_FALL";
        if(e.movedThisTick) return "MOVING";
        if(e.state==State.STATIC && e.supportDistance!=Integer.MAX_VALUE) return "ALLOWED_SUPPORTED";
        if(e.stationaryTicks>=STALLED_MINING_DELAY_TICKS) return "ALLOWED_STALLED";
        return "STABILIZING "+e.stationaryTicks+"/"+STALLED_MINING_DELAY_TICKS;
    }
    public String supportTypeAt(int x,int y) {
        if(!world.contains(x,y)) return "NONE";
        var e=byCell.get(key(snapX(x),snapY(y)));
        if(e==null || e.supportDistance==Integer.MAX_VALUE) return "NONE";
        return e.reason==Reason.GRANULAR_NO_SPACE?"GRANULAR":e.supportDistance>0?"HORIZONTAL":"STRUCTURAL_OR_SOLID";
    }
    public List<Block> blocks() { return byCell.values().stream().sorted(Comparator.comparingLong(e->e.id)).map(Entry::snapshot).toList(); }
    /** Read-only owner-thread iteration. Order is unspecified; presentation must order by stable ID. */
    @FunctionalInterface public interface RenderBlockConsumer {
        void accept(long id, int x, int y, Material material, OreComposition ores);
    }
    public void forEachRenderBlock(RenderBlockConsumer consumer) {
        for (var entry : byCell.values()) consumer.accept(entry.id,entry.x,entry.y,entry.material,entry.ores);
    }
    public SavedState saveState() {
        return new SavedState(nextId,byCell.values().stream().sorted(Comparator.comparingLong(e->e.id))
                .map(e->new SavedBlock(e.id,e.x,e.y,e.state,e.unsupportedTicks,e.pinned,e.material,e.ores)).toList());
    }
    /** Rebuild metadata only after verifying that every rock cell is owned exactly once. */
    public void restoreState(SavedState saved) {
        if(!byCell.isEmpty() || nextId!=1) throw new IllegalStateException("Restore requires empty registry");
        java.util.Objects.requireNonNull(saved); var ids=new HashSet<Long>(); var entries=new HashMap<Long,Entry>();
        long max=0;
        for(var b:saved.blocks()) {
            if(b==null || b.id()<=0 || !ids.add(b.id()) || b.state()==null || b.material()==null || b.ores()==null || !b.material().isFixedRock() || b.unsupportedTicks()<0 || b.unsupportedTicks()>FALL_DELAY_TICKS
                    || b.state()==State.FALLING && (b.unsupportedTicks()!=0 || b.pinned()) || b.pinned() && b.unsupportedTicks()!=0
                    || !validArea(b.x(),b.y()) || snapX(b.x())!=b.x() || snapY(b.y())!=b.y())
                throw new IllegalArgumentException("Invalid block record");
            var e=new Entry(b.id(),b.x(),b.y(),b.pinned(),b.material(),b.ores()); e.state=b.state(); e.unsupportedTicks=b.unsupportedTicks();
            if(entries.put(key(b.x(),b.y()),e)!=null) throw new IllegalArgumentException("Overlapping blocks");
            for(int y=b.y();y<b.y()+rockBlockSizeCells;y++) for(int x=b.x();x<b.x()+rockBlockSizeCells;x++)
                if(world.get(x,y)!=e.material) throw new IllegalArgumentException("Block and World mismatch");
            max=Math.max(max,b.id());
        }
        if(saved.nextId()<=max || saved.nextId()<=0 || saved.nextId()==Long.MAX_VALUE) throw new IllegalArgumentException("Invalid next block ID");
        long stone=0; for(int y=0;y<world.height();y++) for(int x=0;x<world.width();x++) if(world.get(x,y).isFixedRock()) stone++;
        if(stone!=(long)entries.size()*rockBlockSizeCells*rockBlockSizeCells) throw new IllegalArgumentException("Unowned rock cells");
        byCell.putAll(entries); nextId=saved.nextId();
    }
    public Block blockAt(int x,int y) { if(!world.contains(x,y)) return null; var e=byCell.get(key(snapX(x),snapY(y))); return e==null?null:e.snapshot(); }
    void onRemoval(java.util.function.LongConsumer listener) { removalListener=java.util.Objects.requireNonNull(listener); }
    public boolean miningEligibleAt(int x,int y) {
        if(!world.contains(x,y)) return false;
        var e=byCell.get(key(snapX(x),snapY(y)));
        return e!=null && !e.pinned && !e.movedThisTick && e.reason!=Reason.WAITING_FOR_FALL &&
                (e.state==State.STATIC && e.supportDistance!=Integer.MAX_VALUE || e.stationaryTicks>=STALLED_MINING_DELAY_TICKS);
    }
    /** Owner-thread transfer after validating the completed work and stable identity. */
    boolean extractMined(long id,int x,int y,int work) {
        if (!miningEligibleAt(x,y)) return false;
        var e=byCell.get(key(snapX(x),snapY(y)));
        if (e==null || e.id!=id || work<Mining.requiredWork(e.material,rockBlockSizeCells)) return false;
        Material grit=switch(e.material) {
            case STONE -> Material.STONE_GRIT;
            case GRANITE -> Material.GRANITE_GRIT;
            case LIMESTONE -> Material.LIMESTONE_GRIT;
            case MARBLE -> Material.MARBLE_GRIT;
            default -> null;
        };
        if (grit==null || !world.convertFixedRockToGrit(e.x,e.y,rockBlockSizeCells,e.material,grit,e.ores)) return false;
        byCell.remove(key(e.x,e.y));
        removalListener.accept(e.id);
        return true;
    }
    private boolean validArea(int x,int y) { return x>=0 && y>=0 && x<=world.width()-rockBlockSizeCells && y<=world.height()-rockBlockSizeCells; }
    private boolean empty(int x,int y) {
        if(!validArea(x,y)) return false;
        for(int dy=0;dy<rockBlockSizeCells;dy++) for(int dx=0;dx<rockBlockSizeCells;dx++) if(world.get(x+dx,y+dy)!=Material.AIR) return false;
        return true;
    }
    private void append(List<World.CellChange> changes,int x,int y,Material from,Material to) {
        for(int dy=0;dy<rockBlockSizeCells;dy++) for(int dx=0;dx<rockBlockSizeCells;dx++) changes.add(new World.CellChange(x+dx,y+dy,from,to));
    }
    public boolean place(int x,int y,boolean pinned) {
        return place(x,y,pinned,Material.STONE);
    }
    public boolean place(int x,int y,boolean pinned,Material material) {
        return place(x,y,pinned,material,OreComposition.EMPTY);
    }
    public boolean place(int x,int y,boolean pinned,Material material,OreComposition ores) {
        if(material==null || !material.isFixedRock()) throw new IllegalArgumentException("Not fixed rock");
        java.util.Objects.requireNonNull(ores);
        if(!world.contains(x,y)) { rejected++; return false; }
        if(byCell.containsKey(key(snapX(x),snapY(y)))) return false;
        if(!canPlace(x,y)) { rejected++; return false; }
        x=snapX(x); y=snapY(y);
        long id=nextId,next=Math.incrementExact(nextId);
        var changes=new ArrayList<World.CellChange>(rockBlockSizeCells*rockBlockSizeCells); append(changes,x,y,Material.AIR,material);
        if(world.replaceAllIfMatches(changes)!=World.BatchResult.CHANGED) { rejected++; return false; }
        byCell.put(key(x,y),new Entry(id,x,y,pinned,material,ores)); nextId=next; return true;
    }
    public boolean removeAt(int x,int y) {
        if(!world.contains(x,y)) return false;
        var e=byCell.get(key(snapX(x),snapY(y))); if(e==null) return false;
        var changes=new ArrayList<World.CellChange>(rockBlockSizeCells*rockBlockSizeCells); append(changes,e.x,e.y,e.material,Material.AIR);
        if(world.replaceAllIfMatches(changes)!=World.BatchResult.CHANGED) throw new IllegalStateException("Block ownership mismatch");
        byCell.remove(key(e.x,e.y)); removalListener.accept(e.id); return true;
    }
    public void releaseStroke() { for(var e:byCell.values()) e.pinned=false; }
    private record SearchCell(int x,int y,int distance) { }
    private static final class Work { int visits,checks; boolean exceeded; }
    private boolean within(int x,int y,int left,int top) { return x>=left && x<left+rockBlockSizeCells && y>=top && y<top+rockBlockSizeCells; }
    /** Bounded vertical vent through water and aligned, movable blocks above this block. */
    private boolean hasVerticalVent(Entry block,Work work) {
        for(int dx=0;dx<rockBlockSizeCells;dx++) for(int distance=1;distance<=WATER_VENT_MAX_DISTANCE;distance++) {
            int x=block.x+dx,y=block.y-distance; if(y<0) break;
            if(work.checks>=WATER_MAX_CHECKS) { work.exceeded=true; return false; } work.checks++;
            var material=world.get(x,y);
            if(material==Material.AIR) return true;
            if(material==Material.WATER) continue;
            if(material.isFixedRock()) {
                var upper=byCell.get(key(snapX(x),snapY(y)));
                if(upper!=null && upper.x==block.x && !upper.pinned) continue;
            }
            break;
        }
        return false;
    }
    private List<SearchCell> findWaterDestinations(List<SearchCell> sources,Entry block,Work work) {
        var queue=new ArrayDeque<SearchCell>(); var seen=new HashSet<Long>();
        for(var source:sources) { queue.add(source); seen.add(key(source.x(),source.y())); }
        var destinations=new ArrayList<SearchCell>();
        boolean airReached=hasVerticalVent(block,work);
        if(work.exceeded) return null;
        int[][] directions={{-1,0},{1,0},{0,-1},{0,1}};
        while(!queue.isEmpty()) {
            var current=queue.removeFirst(); if(work.visits>=WATER_MAX_VISITS) { work.exceeded=true; return null; } work.visits++;
            if(current.distance()>=WATER_SEARCH_RADIUS) continue;
            for(var d:directions) {
                if(work.checks>=WATER_MAX_CHECKS) { work.exceeded=true; return null; } work.checks++;
                int nx=current.x()+d[0],ny=current.y()+d[1];
                if(!world.contains(nx,ny) || !seen.add(key(nx,ny))) continue;
                boolean destination=within(nx,ny,block.x,block.y+rockBlockSizeCells);
                boolean vacated=within(nx,ny,block.x,block.y);
                var material=world.get(nx,ny);
                if(material!=Material.AIR && material!=Material.WATER && !(vacated && material==block.material)) continue;
                var next=new SearchCell(nx,ny,current.distance()+1);
                if(!destination && (material==Material.AIR || vacated)) {
                    if(material==Material.AIR) airReached=true;
                    if(destinations.size()<sources.size()) destinations.add(next);
                    if(airReached && destinations.size()==sources.size()) return destinations;
                }
                queue.addLast(next);
            }
        }
        return null;
    }
    /** Read-only placement check; caller must coordinate with the owner thread. */
    public boolean canPlace(int x,int y) {
        if(!world.contains(x,y)) return false;
        x=snapX(x); y=snapY(y);
        return !byCell.containsKey(key(x,y)) && empty(x,y);
    }
    private boolean granular(Material m) { return m.category()==Material.Category.GRANULAR; }
    private int granularCost(Material m) { return GRANULAR_CELL_COST; }
    private int granularBudget() { return rockBlockSizeCells*rockBlockSizeCells/GRANULAR_BUDGET_AREA_DIVISOR; }
    private record GrainCell(int x,int y,Material material,OreComposition ores) { }
    private GrainCell plannedCell(Map<Long,GrainCell> plan,int x,int y) {
        var cell=plan.get(key(x,y));
        return cell!=null?cell:new GrainCell(x,y,world.get(x,y),world.gritOre(x,y));
    }
    /** Counts connected air above the block, bounded by the same local search budget. */
    private int exchangeVent(Entry e,Map<Long,Material> observed,int sources,Work work) {
        int size=rockBlockSizeCells,top=e.y-1;
        if(top<0) return 0;
        var queue=new ArrayDeque<SearchCell>(); var seen=new HashSet<Long>(); int available=0;
        for(int dx=0;dx<size;dx++) {
            int x=e.x+dx; var material=world.get(x,top); observed.put(key(x,top),material);
            if(material==Material.AIR && seen.add(key(x,top))) queue.addLast(new SearchCell(x,top,0));
        }
        while(!queue.isEmpty()) {
            if(granularVisits+work.visits>=GRANULAR_TICK_MAX_VISITS) return -2;
            if(work.visits>=granularMaxVisits) return -1;
            var current=queue.removeFirst(); work.visits++;
            if(++available>=sources) return 1;
            if(current.distance()>=GRANULAR_SEARCH_RADIUS) return -3;
            for(var d:GRANULAR_LEFT_FIRST) {
                if(granularChecks+work.checks>=GRANULAR_TICK_MAX_CHECKS) return -2;
                if(work.checks>=granularMaxChecks) return -1;
                work.checks++;
                int x=current.x()+d[0],y=current.y()+d[1];
                if(y>=e.y || !world.contains(x,y) || !seen.add(key(x,y))) continue;
                var material=world.get(x,y); observed.putIfAbsent(key(x,y),material);
                if(material==Material.AIR) queue.addLast(new SearchCell(x,y,current.distance()+1));
            }
        }
        return 0;
    }
    private boolean exchangeIntoVacatedArea(Entry e,SearchCell source,Map<Long,GrainCell> plan) {
        var particle=plannedCell(plan,source.x(),source.y());
        int size=rockBlockSizeCells;
        for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) {
            int x=e.x+dx,y=e.y+dy;
            if(plan.containsKey(key(x,y))) continue;
            plan.put(key(x,y),new GrainCell(x,y,particle.material(),particle.ores()));
            plan.put(key(source.x(),source.y()),new GrainCell(source.x(),source.y(),Material.AIR,OreComposition.EMPTY));
            return true;
        }
        return false;
    }
    private MoveResult moveGranular(Entry e,int nextY,List<SearchCell> sources) {
        granularAttempts++;
        int size=rockBlockSizeCells;
        int cost=0; for(var source:sources) cost+=granularCost(world.get(source.x(),source.y()));
        if(cost>granularBudget()) { granularBudgetFailures++; e.reason=Reason.GRANULAR_BUDGET; return MoveResult.OBSTRUCTED; }
        var plan=new HashMap<Long,GrainCell>();
        var observed=new HashMap<Long,Material>();
        for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) observed.put(key(e.x+dx,nextY+dy),world.get(e.x+dx,nextY+dy));
        var work=new Work(); boolean tickLimit=false,virtualOnly=false; int shifts=0;
        for(var source:sources) {
            if(!granular(plannedCell(plan,source.x(),source.y()).material())) continue;
            if(virtualOnly && exchangeIntoVacatedArea(e,source,plan)) { shifts++; continue; }
            int origin=GRANULAR_SEARCH_RADIUS*GRANULAR_DIAMETER+GRANULAR_SEARCH_RADIUS;
            int destination=-1; boolean radiusReached=false;
            // First search within the target's height for a genuinely lateral exit.
            // Only if none is found may the fallback search use lower or upper routes.
            for(int pass=0;pass<2 && destination<0 && !work.exceeded && !tickLimit;pass++) {
            if(granularGeneration==Integer.MAX_VALUE) { java.util.Arrays.fill(granularSeen,0); granularGeneration=0; }
            int generation=++granularGeneration,head=0,tail=0;
            granularQueue[tail++]=origin; granularSeen[origin]=generation; granularDistance[origin]=0;
            while(head<tail && destination<0) {
                int current=granularQueue[head++]; int distance=granularDistance[current];
                if(granularVisits+work.visits>=GRANULAR_TICK_MAX_VISITS || granularChecks+work.checks>=GRANULAR_TICK_MAX_CHECKS) { tickLimit=true; break; }
                if(work.visits>=granularMaxVisits) { work.exceeded=true; break; }
                work.visits++;
                if(distance>=GRANULAR_SEARCH_RADIUS) { radiusReached=true; continue; }
                int cx=source.x()+current%GRANULAR_DIAMETER-GRANULAR_SEARCH_RADIUS;
                int cy=source.y()+current/GRANULAR_DIAMETER-GRANULAR_SEARCH_RADIUS;
                int[][] directions=((e.id+source.x()+source.y())&1)==0?GRANULAR_LEFT_FIRST:GRANULAR_RIGHT_FIRST;
                for(var d:directions) {
                    if(granularChecks+work.checks>=GRANULAR_TICK_MAX_CHECKS) { tickLimit=true; break; }
                    if(work.checks>=granularMaxChecks) { work.exceeded=true; break; }
                    work.checks++;
                    int x=cx+d[0],y=cy+d[1];
                    int index=current+d[0]+d[1]*GRANULAR_DIAMETER;
                    if(pass==0 && (y<nextY || y>=nextY+size)) continue;
                    if(!world.contains(x,y) || granularSeen[index]==generation) continue;
                    granularSeen[index]=generation;
                    observed.putIfAbsent(key(x,y),world.get(x,y));
                    var material=plannedCell(plan,x,y).material();
                    if(material==Material.AIR && !within(x,y,e.x,nextY)) { granularParent[index]=current; destination=index; break; }
                    if(material!=Material.AIR && !granular(material)) continue;
                    granularParent[index]=current; granularDistance[index]=(byte)(distance+1); granularQueue[tail++]=index;
                }
                if(work.exceeded || tickLimit) break;
            }
            }
            if(destination<0) {
                int vent=0;
                if(!tickLimit && !work.exceeded) {
                    vent=exchangeVent(e,observed,sources.size(),work);
                    if(vent==-1) work.exceeded=true;
                    else if(vent==-2) tickLimit=true;
                    else if(vent==-3) radiusReached=true;
                }
                if(!tickLimit && !work.exceeded && !radiusReached && vent==1) {
                    if(exchangeIntoVacatedArea(e,source,plan)) { shifts++; virtualOnly=true; continue; }
                }
                e.provenGranularCapacity=false;
                if(!tickLimit && !work.exceeded && vent==0) {
                    if(closedGranularBoundary(e)) e.provenGranularCapacity=true;
                    else {
                        int proof=insufficientGranularCapacity(e,nextY,sources,observed,work);
                        e.provenGranularCapacity=proof==1;
                        if(proof==-1) work.exceeded=true;
                        else if(proof==-2) tickLimit=true;
                        else if(proof==-3) radiusReached=true;
                    }
                    if(e.provenGranularCapacity) radiusReached=false;
                }
                granularVisits+=work.visits; granularChecks+=work.checks; e.visits=work.visits; e.checks=work.checks;
                if(!tickLimit) { e.failedGranularRevision=world.mutationRevision(); e.failedGranularCells=observed; }
                if(tickLimit) { granularLimitFailures++; e.reason=Reason.GRANULAR_TICK_LIMIT; }
                else if(work.exceeded || radiusReached) { granularLimitFailures++; e.reason=work.exceeded?Reason.GRANULAR_SEARCH_LIMIT:Reason.GRANULAR_RADIUS_LIMIT; }
                else { granularSpaceFailures++; e.reason=Reason.GRANULAR_NO_SPACE; }
                return MoveResult.OBSTRUCTED;
            }
            while(destination!=origin) {
                int parent=granularParent[destination];
                int x=source.x()+destination%GRANULAR_DIAMETER-GRANULAR_SEARCH_RADIUS;
                int y=source.y()+destination/GRANULAR_DIAMETER-GRANULAR_SEARCH_RADIUS;
                int px=source.x()+parent%GRANULAR_DIAMETER-GRANULAR_SEARCH_RADIUS;
                int py=source.y()+parent/GRANULAR_DIAMETER-GRANULAR_SEARCH_RADIUS;
                var particle=plannedCell(plan,px,py);
                if(granular(particle.material())) {
                    plan.put(key(x,y),new GrainCell(x,y,particle.material(),particle.ores()));
                    shifts++;
                    destination=parent;
                } else {
                    granularParent[destination]=granularParent[parent];
                }
            }
            plan.put(key(source.x(),source.y()),new GrainCell(source.x(),source.y(),Material.AIR,OreComposition.EMPTY));
        }
        granularVisits+=work.visits; granularChecks+=work.checks; e.visits=work.visits; e.checks=work.checks;
        var changes=new ArrayList<World.MaterialTransfer>();
        for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) {
            int x=e.x+dx,y=e.y+dy;
            var replacement=plan.get(key(x,y));
            changes.add(new World.MaterialTransfer(x,y,e.material,OreComposition.EMPTY,replacement==null?Material.AIR:replacement.material(),replacement==null?OreComposition.EMPTY:replacement.ores()));
            var m=world.get(x,nextY+dy);
            changes.add(new World.MaterialTransfer(x,nextY+dy,m,world.gritOre(x,nextY+dy),e.material,OreComposition.EMPTY));
        }
        for(var cell:plan.values()) {
            if(!within(cell.x(),cell.y(),e.x,nextY) && !within(cell.x(),cell.y(),e.x,e.y)) changes.add(new World.MaterialTransfer(cell.x(),cell.y(),world.get(cell.x(),cell.y()),world.gritOre(cell.x(),cell.y()),cell.material(),cell.ores()));
        }
        if(byCell.get(key(e.x,e.y))!=e || byCell.containsKey(key(e.x,nextY))) { e.reason=Reason.INVALID_OR_STALE_PLAN; return MoveResult.OBSTRUCTED; }
        if(!world.commitFixedBlockTransfer(changes)) { e.reason=Reason.INVALID_OR_STALE_PLAN; return MoveResult.OBSTRUCTED; }
        byCell.remove(key(e.x,e.y)); e.y=nextY; e.state=State.FALLING; byCell.put(key(e.x,e.y),e);
        e.particles=shifts; e.displacedSources=sources.size(); granularMoved++; granularParticles+=shifts; return MoveResult.MOVED;
    }
    private MoveResult move(Entry e,int nextY) {
        e.reason=Reason.NONE; e.visits=e.checks=e.particles=e.displacedSources=0;
        if(!validArea(e.x,nextY)) { e.reason=Reason.SUPPORTED_BY_SOLID; return MoveResult.SUPPORTED; }
        var owner=byCell.get(key(e.x,nextY));
        if(owner!=null) { e.reason=!owner.pinned && owner.reason!=Reason.SUPPORTED_BY_SOLID?Reason.BLOCKED_BY_STONE:Reason.SUPPORTED_BY_SOLID; return MoveResult.SUPPORTED; }
        if(world.hasChangeSink()) { e.reason=Reason.INVALID_OR_STALE_PLAN; return MoveResult.OBSTRUCTED; }
        var water=new ArrayList<SearchCell>();
        var grains=new ArrayList<SearchCell>();
        for(int dy=0;dy<rockBlockSizeCells;dy++) for(int dx=0;dx<rockBlockSizeCells;dx++)
            if(world.get(e.x+dx,e.y+dy)!=e.material) { e.reason=Reason.INVALID_OR_STALE_PLAN; throw new IllegalStateException("Block ownership mismatch for "+e.id); }
        for(int dy=0;dy<rockBlockSizeCells;dy++) for(int dx=0;dx<rockBlockSizeCells;dx++) {
            var material=world.get(e.x+dx,nextY+dy);
            if(material==Material.WATER) water.add(new SearchCell(e.x+dx,nextY+dy,0));
            else if(granular(material)) grains.add(new SearchCell(e.x+dx,nextY+dy,0));
            else if(material!=Material.AIR) {
                e.reason=Reason.SUPPORTED_BY_SOLID;
                if(material.isFixedRock()) {
                    var below=byCell.get(key(snapX(e.x+dx),snapY(nextY+dy)));
                    if(below!=null && !below.pinned && below.reason!=Reason.SUPPORTED_BY_SOLID) e.reason=Reason.BLOCKED_BY_STONE;
                }
                return MoveResult.SUPPORTED;
            }
        }
        if(!grains.isEmpty() && !water.isEmpty()) { granularAttempts++; granularMixedFailures++; e.reason=Reason.MIXED_WATER_GRANULAR; e.failedGranularRevision=world.mutationRevision(); return MoveResult.OBSTRUCTED; }
        if(!grains.isEmpty()) return moveGranular(e,nextY,grains);
        var work=new Work();
        if(!water.isEmpty()) waterAttempts++;
        List<SearchCell> destinations=water.isEmpty()?List.of():findWaterDestinations(water,e,work);
        e.visits=work.visits; e.checks=work.checks;
        maxVisits=Math.max(maxVisits,work.visits); maxChecks=Math.max(maxChecks,work.checks);
        if(destinations==null) { e.reason=work.exceeded?Reason.WATER_SEARCH_BUDGET_EXCEEDED:Reason.WATER_DISPLACEMENT_BLOCKED; return MoveResult.OBSTRUCTED; }
        var reserved=new HashSet<Long>(); for(var target:destinations) reserved.add(key(target.x(),target.y()));
        var changes=new ArrayList<World.CellChange>(2*rockBlockSizeCells*rockBlockSizeCells+destinations.size());
        for(int dy=0;dy<rockBlockSizeCells;dy++) for(int dx=0;dx<rockBlockSizeCells;dx++) {
            int x=e.x+dx,y=e.y+dy;
            changes.add(new World.CellChange(x,y,e.material,reserved.contains(key(x,y))?Material.WATER:Material.AIR));
            changes.add(new World.CellChange(x,nextY+dy,world.get(x,nextY+dy),e.material));
        }
        for(var target:destinations) if(!within(target.x(),target.y(),e.x,e.y)) changes.add(new World.CellChange(target.x(),target.y(),Material.AIR,Material.WATER));
        if(world.replaceAllIfMatches(changes)!=World.BatchResult.CHANGED) { e.reason=Reason.INVALID_OR_STALE_PLAN; return MoveResult.OBSTRUCTED; }
        byCell.remove(key(e.x,e.y)); e.y=nextY; e.state=State.FALLING; byCell.put(key(e.x,e.y),e);
        return MoveResult.MOVED;
    }
    private boolean hasSolidObstacle(int x,int y) {
        if(!validArea(x,y)) return true;
        for(int dy=0;dy<rockBlockSizeCells;dy++) for(int dx=0;dx<rockBlockSizeCells;dx++) {
            var material=world.get(x+dx,y+dy);
            if(!granular(material) && material!=Material.WATER && material!=Material.AIR) return true;
        }
        return false;
    }
    private boolean isSupportSource(Entry e) {
        int y=e.y+rockBlockSizeCells;
        if(!validArea(e.x,y)) return true;
        for(int dy=0;dy<rockBlockSizeCells;dy++) for(int dx=0;dx<rockBlockSizeCells;dx++) {
            var m=world.get(e.x+dx,y+dy);
            if(!granular(m) && m!=Material.WATER && m!=Material.AIR && !m.isFixedRock()) return true;
        }
        return granularSupport(e);
    }
    /** A current, non-granular foundation for a fixed block; does not consult previous support state. */
    private boolean directlySolidFounded(Entry e) {
        if(e==null || e.pinned || e.state!=State.STATIC) return false;
        int y=e.y+rockBlockSizeCells;
        if(!validArea(e.x,y)) return true;
        for(int dy=0;dy<rockBlockSizeCells;dy++) for(int dx=0;dx<rockBlockSizeCells;dx++) {
            var m=world.get(e.x+dx,y+dy);
            if(!granular(m) && m!=Material.WATER && m!=Material.AIR && !m.isFixedRock()) return true;
        }
        return false;
    }
    private boolean granularFailureCurrent(Entry e) {
        if(e.failedGranularRevision==world.mutationRevision()) return true;
        if(e.failedGranularCells.isEmpty()) return false;
        for(var cell:e.failedGranularCells.entrySet()) {
            long k=cell.getKey();
            if(world.get((int)(k%world.width()),(int)(k/world.width()))!=cell.getValue()) return false;
        }
        e.failedGranularRevision=world.mutationRevision();
        return true;
    }
    /** A closed target perimeter proves capacity exhaustion independently of greedy plan choices. */
    private boolean closedGranularBoundary(Entry e) {
        int top=e.y+rockBlockSizeCells, bottom=top+rockBlockSizeCells;
        for(int y=top;y<bottom;y++) for(int x:new int[]{e.x-1,e.x+rockBlockSizeCells}) {
            if(world.contains(x,y)) { var m=world.get(x,y); if(m==Material.AIR || granular(m)) return false; }
        }
        for(int x=e.x;x<e.x+rockBlockSizeCells;x++) {
            if(world.contains(x,bottom)) { var m=world.get(x,bottom); if(m==Material.AIR || granular(m)) return false; }
        }
        return true;
    }
    /** A bounded multi-source search can prove that even all reachable air slots are insufficient. */
    private int insufficientGranularCapacity(Entry e,int nextY,List<SearchCell> sources,Map<Long,Material> observed,Work work) {
        var queue=new ArrayDeque<SearchCell>(); var seen=new HashSet<Long>();
        for(var source:sources) if(seen.add(key(source.x(),source.y()))) queue.addLast(source);
        int air=0;
        while(!queue.isEmpty()) {
            if(granularVisits+work.visits>=GRANULAR_TICK_MAX_VISITS) return -2;
            if(work.visits>=granularMaxVisits) return -1;
            var cell=queue.removeFirst(); work.visits++;
            if(cell.distance()>=GRANULAR_SEARCH_RADIUS) return -3;
            for(var d:GRANULAR_LEFT_FIRST) {
                if(granularChecks+work.checks>=GRANULAR_TICK_MAX_CHECKS) return -2;
                if(work.checks>=granularMaxChecks) return -1;
                work.checks++;
                int x=cell.x()+d[0],y=cell.y()+d[1];
                if(!world.contains(x,y) || !seen.add(key(x,y))) continue;
                var material=world.get(x,y); observed.putIfAbsent(key(x,y),material);
                if(material!=Material.AIR && !granular(material)) continue;
                if(material==Material.AIR && !within(x,y,e.x,nextY) && ++air>=sources.size()) return 0;
                queue.addLast(new SearchCell(x,y,cell.distance()+1));
            }
        }
        return 1;
    }
    /** Proven closed volume, exhaustive no-space, and a granular column founded on non-block solid. */
    private boolean granularSupport(Entry e) {
        if(e.reason!=Reason.GRANULAR_NO_SPACE || !e.provenGranularCapacity || !granularFailureCurrent(e)) return false;
        int top=e.y+rockBlockSizeCells;
        for(int x=e.x;x<e.x+rockBlockSizeCells;x++) for(int y=top;y<top+rockBlockSizeCells;y++) {
            if(!granular(world.get(x,y))) continue;
            int bottom=y;
            while(bottom+1<world.height() && bottom-y<GRANULAR_SEARCH_RADIUS && granular(world.get(x,bottom+1))) bottom++;
            if(bottom+1>=world.height()) continue;
            var base=world.get(x,bottom+1);
            if(base!=Material.AIR && base!=Material.WATER && !granular(base) && !base.isFixedRock()) return true;
            if(base.isFixedRock()) {
                var foundation=byCell.get(key(snapX(x),snapY(bottom+1)));
                if(foundation!=null && !hypotheticalRemoval.contains(key(foundation.x,foundation.y)) &&
                        (directlySolidFounded(foundation) || !foundation.pinned && foundation.state==State.STATIC && foundation.supportDistance!=Integer.MAX_VALUE)) return true;
            }
        }
        return false;
    }
    private Entry neighbour(int x,int y) {
        return validArea(x,y) && !hypotheticalRemoval.contains(key(x,y))?byCell.get(key(x,y)):null;
    }
    private void relax(ArrayDeque<Entry> queue,Entry e,int distance,boolean vertical) {
        if(e==null || e.pinned || e.recheckingGranular || e.state==State.FALLING || distance>SUPPORT_BUDGET || distance>=e.supportDistance) return;
        e.supportDistance=distance;
        if(vertical) queue.addFirst(e); else queue.addLast(e);
    }
    private int horizontalCost(Entry from,Entry to) {
        return to==null?SUPPORT_BUDGET+1:SUPPORT_BUDGET*rockBlockSizeCells/Math.min(from.material.rockSupportRangeCells(),to.material.rockSupportRangeCells());
    }
    /** Strictly improving relaxation; upward propagation resets cost. */
    private void analyzeSupport(List<Entry> ordered) {
        long start=System.nanoTime(); int processed=0,contacts=0;
        var queue=new ArrayDeque<Entry>();
        boolean granularCandidates=false;
        for(var e:ordered) { e.supportDistance=Integer.MAX_VALUE; if(e.state==State.STATIC && e.reason==Reason.GRANULAR_NO_SPACE && e.provenGranularCapacity) granularCandidates=true; }
        for(var e:ordered) { if(!hypotheticalRemoval.contains(key(e.x,e.y)) && !e.pinned && !e.recheckingGranular && e.state==State.STATIC && isSupportSource(e)) { e.supportDistance=0; queue.addLast(e); } }
        while(!queue.isEmpty()) {
            var e=queue.removeFirst(); processed++; int d=e.supportDistance,s=rockBlockSizeCells;
            var above=neighbour(e.x,e.y-s); var left=neighbour(e.x-s,e.y); var right=neighbour(e.x+s,e.y);
            if(above!=null) contacts++; if(left!=null) contacts++; if(right!=null) contacts++;
            relax(queue,above,0,true); relax(queue,left,d+horizontalCost(e,left),false); relax(queue,right,d+horizontalCost(e,right),false);
            for(int dy=2*s;granularCandidates && dy<=2*s+GRANULAR_SEARCH_RADIUS;dy+=s) {
                var candidate=neighbour(e.x,e.y-dy);
                if(candidate!=null && candidate.state==State.STATIC && candidate.supportDistance!=0 && granularSupport(candidate)) relax(queue,candidate,0,true);
            }
        }
        int supported=0,waiting=0;
        for(var e:ordered) { if(e.supportDistance!=Integer.MAX_VALUE) supported++; if(e.unsupportedTicks>0 && e.state==State.STATIC) waiting++; }
        supportDiagnostics=new SupportDiagnostics(supported,ordered.size()-hypotheticalRemoval.size()-supported,waiting,System.nanoTime()-start,processed,contacts);
    }
    public record BlockPosition(int x,int y) { }
    /** Hypothetical aligned removals; preserves live support diagnostics and advances no tick. */
    public boolean supportedAfterRemoving(List<BlockPosition> positions) {
        var removed=new HashSet<Long>();
        for(var p:positions) {
            if(p==null || !validArea(p.x(),p.y()) || snapX(p.x())!=p.x() || snapY(p.y())!=p.y() || !byCell.containsKey(key(p.x(),p.y())) || !removed.add(key(p.x(),p.y())))
                throw new IllegalArgumentException("Invalid hypothetical block removal");
        }
        var ordered=new ArrayList<>(byCell.values()); ordered.sort(Comparator.<Entry>comparingInt(e->e.y).reversed().thenComparingLong(e->e.id));
        int[] saved=new int[ordered.size()]; for(int i=0;i<saved.length;i++) saved[i]=ordered.get(i).supportDistance;
        var old=supportDiagnostics;
        try { hypotheticalRemoval=removed; analyzeSupport(ordered); return supportDiagnostics.unsupported()==0; }
        finally { hypotheticalRemoval=java.util.Set.of(); supportDiagnostics=old; for(int i=0;i<saved.length;i++) ordered.get(i).supportDistance=saved[i]; }
    }
    /** One block-cell down per fixed tick, with bounded atomic water displacement. */
    public void step() { step(null); }
    public void step(MoveListener listener) {
        long start=System.nanoTime(); waterAttempts=moved=maxVisits=maxChecks=0;
        granularAttempts=granularMoved=granularParticles=granularBudgetFailures=granularSpaceFailures=granularLimitFailures=granularMixedFailures=granularVisits=granularChecks=0;
        var ordered=new ArrayList<>(byCell.values()); ordered.sort(Comparator.<Entry>comparingInt(e->e.y).reversed().thenComparingLong(e->e.id));
        for(var e:ordered) if(e.state==State.STATIC && e.reason==Reason.GRANULAR_NO_SPACE && e.provenGranularCapacity && !granularSupport(e)) e.recheckingGranular=true;
        analyzeSupport(ordered);
        boolean lostSupport=false;
        for(var e:ordered) if(e.state==State.STATIC && e.reason==Reason.GRANULAR_NO_SPACE && e.provenGranularCapacity && !e.recheckingGranular && !granularSupport(e)) { e.recheckingGranular=true; lostSupport=true; }
        if(lostSupport) analyzeSupport(ordered);
        boolean stabilized=false;
        for(var e:ordered) {
            e.movedThisTick=false;
            if(!e.pinned && e.stationaryTicks<STALLED_MINING_DELAY_TICKS) e.stationaryTicks++;
            if(e.pinned) { e.state=State.STATIC; e.reason=Reason.PINNED; e.visits=e.checks=e.unsupportedTicks=0; continue; }
            if(e.state==State.STATIC && e.supportDistance!=Integer.MAX_VALUE) { e.unsupportedTicks=0; if(!granularSupport(e)) { e.reason=Reason.SUPPORTED_BY_SOLID; e.visits=e.checks=0; } continue; }
            int nextY=e.y+rockBlockSizeCells;
            if((e.reason==Reason.GRANULAR_NO_SPACE || e.reason==Reason.GRANULAR_RADIUS_LIMIT || e.reason==Reason.GRANULAR_SEARCH_LIMIT) && granularFailureCurrent(e)) continue;
            if(e.reason==Reason.MIXED_WATER_GRANULAR && e.failedGranularRevision==world.mutationRevision()) continue;
            if(e.state==State.STATIC && !hasSolidObstacle(e.x,nextY) && e.unsupportedTicks<FALL_DELAY_TICKS) {
                e.unsupportedTicks++; e.stationaryTicks=0; e.reason=Reason.WAITING_FOR_FALL; e.visits=e.checks=0; continue;
            }
            int oldX=e.x, oldY=e.y;
            var result=move(e,nextY);
            if(result==MoveResult.MOVED) { moved++; e.unsupportedTicks=0; e.stationaryTicks=0; e.movedThisTick=true; e.recheckingGranular=false; if(listener!=null) listener.moved(e.id,oldX,oldY,e.x,e.y,rockBlockSizeCells); }
            if(result==MoveResult.OBSTRUCTED) { obstructed++; if(granularSupport(e)) { e.state=State.STATIC; e.unsupportedTicks=0; e.recheckingGranular=false; stabilized=true; } }
            else if(result==MoveResult.SUPPORTED) { e.state=State.STATIC; e.unsupportedTicks=0; e.recheckingGranular=false; }
        }
        if(stabilized) analyzeSupport(ordered);
        ticks++; updateNanos=System.nanoTime()-start;
    }
}
