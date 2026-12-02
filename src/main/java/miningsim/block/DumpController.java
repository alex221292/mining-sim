package miningsim.block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import miningsim.app.ToolGeometry;
import miningsim.world.Material;

/** Owner-thread request, evaluated only on physical ticks. */
public final class DumpController {
    public static final int RADIUS = 3;
    public static final int DUMP_CELLS_PER_TICK = 4;
    private record Offset(int x, int y) { }
    private static final List<Offset> OFFSETS = offsets();
    private final MaterialDump dump;
    private boolean active;
    private int x, y;
    private Material material;
    DumpController(MaterialDump dump) { this.dump = dump; }
    public void select(boolean active, int x, int y, Material material) { this.active = active; this.x = x; this.y = y; this.material = material; }
    public void stop() { active = false; }
    public boolean active() { return active; }
    private static List<Offset> offsets() {
        var result = new ArrayList<Offset>();
        for (int y = -RADIUS; y <= RADIUS; y++) for (int x = -RADIUS; x <= RADIUS; x++)
            if (ToolGeometry.contains(x, y, RADIUS)) result.add(new Offset(x, y));
        result.sort(Comparator.comparingInt((Offset p) -> p.x * p.x + p.y * p.y).thenComparingInt(Offset::y).thenComparingInt(Offset::x));
        return List.copyOf(result);
    }
    void tick() {
        if (!active) return;
        int dumped = 0;
        for (var offset : OFFSETS) {
            long cx = (long)x + offset.x, cy = (long)y + offset.y;
            if (cx < Integer.MIN_VALUE || cx > Integer.MAX_VALUE || cy < Integer.MIN_VALUE || cy > Integer.MAX_VALUE) continue;
            var result = dump.dump((int)cx, (int)cy, material);
            if (result == MaterialDump.Result.EMPTY || result == MaterialDump.Result.UNSUPPORTED) { stop(); break; }
            if (result == MaterialDump.Result.DUMPED) {
                if (!dump.hasMaterial(material)) { stop(); break; }
                if (++dumped == DUMP_CELLS_PER_TICK) break;
            }
        }
    }
}
