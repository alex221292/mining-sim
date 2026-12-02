package miningsim.app;

import java.util.Objects;
import miningsim.fragment.FragmentRegistry;
import miningsim.fragment.ExtractionCommit;
import miningsim.physics.*;
import miningsim.simulation.CellularDisplacementPlanner;
import miningsim.simulation.Simulation;
import miningsim.world.World;
import miningsim.structural.AutomaticRockDetachment;
import miningsim.structural.RockConnectivity;
import miningsim.structural.SettledSupportCoordinator;
import miningsim.fragment.ExtractionPlanner;
import miningsim.world.Material;

/** One owner thread coordinates a world and its associated simulation systems. */
public final class InteractiveSession {
    private final World world;
    private final StructuralSimulationController structural;
    private final Simulation simulation;
    private final FragmentRegistry registry;
    private final RigidBodySystem physics;
    private final RigidBodyOccupancyIndex occupancy;
    private final CoupledSimulationStep coupled;
    private final AutomaticRockDetachment automatic;
    private final HeadlessRockLifecycle lifecycle;
    private int selectedX=-1,selectedY=-1;
    private boolean instrument;
    private long structuralNanos;
    private int failures;
    private int recoveryStalls;
    private String failure;
    private boolean blocked;
    private boolean retired;
    private boolean recovered;
    private long cellularSteps;
    private final java.util.ArrayDeque<Runnable> commands=new java.util.ArrayDeque<>();

    public InteractiveSession(World world, StructuralSimulationController structural) {
        this(world,structural,false);
    }
    public InteractiveSession(World world, StructuralSimulationController structural, boolean instrument) {
        this(world,structural,instrument,structural==null && world.mode()==World.Mode.BEDROCK_ENABLED);
    }
    /** Explicitly enable topology detachment in selected structural demonstration scenes. */
    public InteractiveSession(World world, StructuralSimulationController structural, boolean instrument, boolean autoEnabled) {
        this(world,structural,instrument,autoEnabled,false,null);
    }
    /** Explicit headless opt-in; desktop constructors and rendering remain unchanged. */
    public static InteractiveSession headlessLifecycle(World world,boolean instrument,SettledSupportCoordinator.Limits limits) {
        if(world.mode()!=World.Mode.BEDROCK_ENABLED) throw new IllegalArgumentException("Lifecycle requires BEDROCK_ENABLED");
        return new InteractiveSession(world,null,instrument,true,true,Objects.requireNonNull(limits));
    }
    /** Headless reference-fixture variant; does not alter the desktop constructors. */
    public static InteractiveSession headlessLifecycle(World world,StructuralSimulationController structural,boolean instrument,
                                                        boolean autoEnabled,SettledSupportCoordinator.Limits limits) {
        if(world.mode()!=World.Mode.BEDROCK_ENABLED || structural==null && !autoEnabled)
            throw new IllegalArgumentException("Lifecycle requires a bedrock world and structural owner");
        return new InteractiveSession(world,structural,instrument,autoEnabled,true,Objects.requireNonNull(limits));
    }
    private InteractiveSession(World world, StructuralSimulationController structural, boolean instrument, boolean autoEnabled,
                               boolean lifecycleEnabled,SettledSupportCoordinator.Limits lifecycleLimits) {
        this.world=Objects.requireNonNull(world); this.structural=structural;
        this.instrument=instrument;
        if(structural!=null && structural.world()!=world) throw new IllegalArgumentException("Structural world mismatch");
        simulation=new Simulation(world,12345);
        if(world.mode()==World.Mode.LEGACY) {
            if(structural!=null) throw new IllegalArgumentException("Legacy structural session unsupported");
            if(autoEnabled) throw new IllegalArgumentException("Legacy automatic detachment unsupported");
            registry=null; physics=null; occupancy=null; coupled=null; automatic=null; lifecycle=null;
        } else {
            registry=structural==null?new FragmentRegistry(1024):structural.registry();
            var query=new StaticCollisionQuery(world,100000,1000000,StaticCollisionQuery.MaterialPolicy.DISPLACE_GRANULAR);
            var solver=new StaticContactSolver(query,StaticContactSolver.Config.defaults());
            physics=new RigidBodySystem(registry,4,solver,RigidBodySystem.MotionConfig.defaults(),
                    new BodyCollisionQuery(new BodyCollisionQuery.Limits(1000000,10000000,4096,4096)),
                    new BodyContactSolver(BodyContactSolver.Config.defaults()));
            physics.enableProfiling(instrument);
            occupancy=new RigidBodyOccupancyIndex(world,RigidBodyOccupancyIndex.Limits.defaults());
            coupled=new CoupledSimulationStep(world,physics,occupancy,CellularDisplacementPlanner.Limits.defaults(),instrument);
            if(autoEnabled) {
                if(structural==null && world.hasChangeSink()) throw new IllegalArgumentException("World already has a structural owner");
                var topology=structural==null?new RockConnectivity(world):structural.connectivity();
                automatic=new AutomaticRockDetachment(world,topology,registry,physics,occupancy,AutomaticRockDetachment.Limits.defaults(),instrument);
            } else automatic=null;
            lifecycle=lifecycleEnabled?new HeadlessRockLifecycle(world,structural!=null?structural.connectivity():automatic.topology(),physics,occupancy,coupled,instrument,lifecycleLimits):null;
            if(lifecycle!=null && automatic!=null) automatic.attachSettledSupport(lifecycle.settled());
        }
    }
    public World world() { return world; }
    public StructuralSimulationController structural() { return structural; }
    public boolean isCoupled() { return coupled!=null; }
    public RigidBodySystem physics() { return physics; }
    public RigidBodyOccupancyIndex occupancy() { return occupancy; }
    public CoupledSimulationStep coupled() { return coupled; }
    public AutomaticRockDetachment automatic() { return automatic; }
    public HeadlessRockLifecycle lifecycle() { return lifecycle; }
    public String failure() { return failure; }
    public boolean blocked() { return blocked; }
    public boolean recovered() { return recovered; }
    public int consecutiveFailures() { return failures; }
    public int stalledRecoveryAttempts() { return recoveryStalls; }
    public long cellularSteps() { return cellularSteps; }
    public long structuralNanos() { return structuralNanos; }
    /** Called by the owner thread between ticks. */
    public void enableProfiling(boolean enabled) {
        instrument=enabled;
        if(coupled!=null) { physics.enableProfiling(enabled); coupled.enableProfiling(enabled); }
        if(lifecycle!=null) lifecycle.enableProfiling(enabled);
    }
    public void resume() { if (!retired) { blocked=false; failures=0; recoveryStalls=0; } }
    /** Abandoned sessions must never execute previously queued input again. */
    public void retire() { retired=true; commands.clear(); }
    /** Called by the owner thread; commands are consumed before the next fixed tick. */
    public void enqueue(Runnable command) { Objects.requireNonNull(command); if (!retired) commands.addLast(command); }
    public void tick() {
        if(retired) return;
        while(!commands.isEmpty()) { commands.removeFirst().run(); if(retired) return; }
        long start=instrument?System.nanoTime():0;
        long workBefore=automatic!=null?automatic.topology().totalWork():0;
        if(structural!=null) structural.tick();
        if(automatic!=null) automatic.tick(coupled.diagnostics().ticks(),Math.toIntExact(automatic.topology().totalWork()-workBefore));
        structuralNanos=instrument?System.nanoTime()-start:0;
        if(coupled==null) { simulation.step(); cellularSteps=Math.incrementExact(cellularSteps); return; }
        if(blocked) return;
        if(lifecycle!=null) lifecycle.beforePhysics();
        try { coupled.step(); }
        catch(IllegalStateException ex) {
            if(!expectedRejection(ex)) throw ex;
            String next=coupled.lastFailureStage()+": "+ex.getMessage();
            boolean sameFailure=next.equals(failure);
            failures=sameFailure?(failures==Integer.MAX_VALUE?failures:failures+1):1; failure=next; recovered=false;
            boolean cellularRecovery=coupled.stepCellsAfterSweepRollback(simulation);
            if(cellularRecovery) cellularSteps=Math.incrementExact(cellularSteps);
            recoveryStalls=cellularRecovery && coupled.sweepObstructionCleared()?0:Math.min(3,recoveryStalls+1);
            if(recoveryStalls>=3) blocked=true;
            return;
        }
        if(failure!=null) recovered=true;
        failure=null; failures=0; recoveryStalls=0;
        // This phase is intentionally outside the coupled transaction.
        coupled.stepCells(simulation);
        cellularSteps=Math.incrementExact(cellularSteps);
        if(lifecycle!=null) lifecycle.afterCellular();
    }
    private static boolean expectedRejection(IllegalStateException ex) {
        if(ex instanceof RigidBodySystem.MotionBudgetException || ex instanceof RigidBodyOccupancyIndex.BudgetException) return true;
        String message=ex.getMessage();
        return message!=null && (message.contains("budget exceeded") || message.contains("limit exceeded")
                || message.contains("no reachable destination") || message.contains("swept material obstruction")
                || message.contains("Displacement batch rejected") || message.contains("Non-finite motion bound"));
    }
    /** Extraction uses the already analyzed selected component; the registry remains structural-owned. */
    public void selectRock(int x,int y) {
        if(retired || !world.contains(x,y) || world.get(x,y)!=Material.STONE) return;
        selectedX=x; selectedY=y; if(structural!=null) structural.select(x,y);
    }
    public ExtractionCommit.Status extractSelected() {
        if(retired || coupled==null) return ExtractionCommit.Status.INVALID;
        ExtractionPlanner.Result plan;
        if(structural!=null) plan=structural.prepareSelected();
        else if(automatic!=null && selectedX>=0) plan=ExtractionPlanner.prepare(world,automatic.topology(),selectedX,selectedY,1024);
        else return ExtractionCommit.Status.INVALID;
        if(plan==null) return ExtractionCommit.Status.INVALID;
        if(plan.status()!=ExtractionPlanner.Status.READY) return ExtractionCommit.Status.INVALID;
        ExtractionCommit.Status result;
        try { result=physics.extract(plan.plan(),occupancy,coupled.diagnostics().ticks()).status(); }
        catch(RigidBodyOccupancyIndex.BudgetException ex) { if(structural!=null) structural.recordExtractionFailure(ex.getMessage()); return ExtractionCommit.Status.CAPACITY; }
        if(structural!=null) structural.recordExtraction(result);
        if(result==ExtractionCommit.Status.COMMITTED) resume();
        return result;
    }
}
