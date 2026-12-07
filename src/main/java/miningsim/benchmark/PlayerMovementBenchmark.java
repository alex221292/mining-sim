package miningsim.benchmark;

import miningsim.block.FixedBlockSession;
import miningsim.world.World;

/** Exploratory identical empty-world tick comparison, excluding rendering. */
public final class PlayerMovementBenchmark {
    private PlayerMovementBenchmark() { }
    private static double measure(boolean player) {
        var session=new FixedBlockSession(new World(400,300,World.Mode.BEDROCK_ENABLED),12345,8);
        if(player) {
            session.spawnPlayer(100,299);
            session.setGameMode(FixedBlockSession.GameMode.PLAYER);
            session.playerInput(false,true,false);
        }
        for(int i=0;i<120;i++) session.tick();
        long start=System.nanoTime();
        for(int i=0;i<300;i++) session.tick();
        return (System.nanoTime()-start)/300_000_000.0;
    }
    public static void main(String[] args) {
        System.out.printf("400x300 empty, 8x8, seed 12345; 120 warmup + 300 ticks, ms/tick: absent=%.4f moving=%.4f%n",measure(false),measure(true));
    }
}
