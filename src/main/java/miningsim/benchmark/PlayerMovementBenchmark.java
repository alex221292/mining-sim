package miningsim.benchmark;

import miningsim.block.FixedBlockSession;
import miningsim.world.World;
import miningsim.world.Material;

/** Exploratory identical empty-world tick comparison, excluding rendering. */
public final class PlayerMovementBenchmark {
    private PlayerMovementBenchmark() { }
    private static double measure(boolean player, boolean water) {
        var session=new FixedBlockSession(new World(400,300,World.Mode.BEDROCK_ENABLED),12345,8);
        if(water) for(int y=200;y<299;y++) for(int x=0;x<400;x++) session.world().set(x,y,Material.WATER);
        if(player) {
            var result=session.spawnPlayer(100,299);
            if(result!=FixedBlockSession.PlayerSpawnResult.SPAWNED) throw new IllegalStateException("Player spawn failed: "+result);
            session.setGameMode(FixedBlockSession.GameMode.PLAYER);
            session.playerInput(false,true,false);
        }
        for(int i=0;i<120;i++) session.tick();
        long start=System.nanoTime();
        for(int i=0;i<300;i++) session.tick();
        return (System.nanoTime()-start)/300_000_000.0;
    }
    public static void main(String[] args) {
        System.out.printf("400x300 empty, 8x8, seed 12345; 120 warmup + 300 ticks, ms/tick: absent=%.4f moving=%.4f%n",measure(false,false),measure(true,false));
        System.out.printf("400x300 water rows 200-298, 8x8, seed 12345; 120 warmup + 300 ticks, ms/tick: absent=%.4f moving=%.4f%n",measure(false,true),measure(true,true));
    }
}
