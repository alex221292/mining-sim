package miningsim.player;

import java.util.Optional;
import miningsim.block.FixedBlockSession;
import miningsim.world.Material;
import miningsim.world.World;

/** Initial open-sky spawn only. Integer coordinates are feet-centred cells, Y down. */
public final class ProceduralPlayerSpawn {
    private ProceduralPlayerSpawn() { }
    public record Position(int x, int y) { }

    public static Optional<Position> find(World world) {
        int width=world.width(), height=world.height();
        if (width<6 || height<19) return Optional.empty();
        // Only the first non-AIR cell in each column can support an open-sky spawn.
        int[] first=new int[width];
        for (int x=0;x<width;x++) {
            int y=0;
            while (y<height && world.get(x,y)==Material.AIR) y++;
            first[x]=y;
        }
        int left=(width-1)/2, right=left+1;
        while (left>=3 || right<=width-3) {
            int x;
            if (left<3) x=right++;
            else if (right>width-3) x=left--;
            else if (width-2*left<=2*right-width) x=left--;
            else x=right++;
            int y=first[x-3];
            if (y<18 || y>=height) continue;
            boolean supported=true;
            for (int cx=x-3;cx<x+3;cx++) {
                if (first[cx]!=y || PlayerPlacement.passable(world.get(cx,y))) { supported=false; break; }
            }
            if (supported && PlayerPlacement.canPlace(world,x,y)) return Optional.of(new Position(x,y));
        }
        return Optional.empty();
    }

    /** Called on a newly prepared, unpublished session, on its owner thread. */
    public static boolean spawn(FixedBlockSession session) {
        return attempt(session) == FixedBlockSession.PlayerSpawnResult.SPAWNED;
    }

    /** A missing position is reported as INVALID_POSITION; other failures come from spawnPlayer. */
    public static FixedBlockSession.PlayerSpawnResult attempt(FixedBlockSession session) {
        var position=find(session.world());
        if (position.isEmpty()) return FixedBlockSession.PlayerSpawnResult.INVALID_POSITION;
        var p=position.orElseThrow();
        return session.spawnPlayer(p.x(),p.y());
    }
}
