package miningsim.block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import miningsim.app.ToolGeometry;

/** Owner-thread collection request, evaluated only during a physical tick. */
public final class CollectionController {
    public static final int RADIUS = 3;
    public static final int COLLECTION_CELLS_PER_TICK = 4;
    private record Offset(int x, int y) { }
    private static final List<Offset> OFFSETS = offsets();
    private final MaterialCollection collection;
    private boolean active;
    private int x, y;

    CollectionController(MaterialCollection collection) { this.collection = collection; }
    public void select(boolean active, int x, int y) { this.active = active; this.x = x; this.y = y; }
    public void stop() { active = false; }
    public boolean active() { return active; }

    private static List<Offset> offsets() {
        var result = new ArrayList<Offset>();
        for (int y = -RADIUS; y <= RADIUS; y++) for (int x = -RADIUS; x <= RADIUS; x++)
            if (ToolGeometry.contains(x, y, RADIUS)) result.add(new Offset(x, y));
        result.sort(Comparator.comparingInt((Offset p) -> p.x * p.x + p.y * p.y)
                .thenComparingInt(Offset::y).thenComparingInt(Offset::x));
        return List.copyOf(result);
    }

    void tick() {
        if (!active) return;
        int collected = 0;
        for (var offset : OFFSETS) {
            long cx = (long) x + offset.x, cy = (long) y + offset.y;
            if (cx < Integer.MIN_VALUE || cx > Integer.MAX_VALUE || cy < Integer.MIN_VALUE || cy > Integer.MAX_VALUE) continue;
            if (collection.collect((int) cx, (int) cy) == MaterialCollection.Result.COLLECTED
                    && ++collected == COLLECTION_CELLS_PER_TICK) break;
        }
    }
}
