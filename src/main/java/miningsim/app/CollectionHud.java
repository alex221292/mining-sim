package miningsim.app;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import miningsim.block.CollectedMaterialStore;
import miningsim.resource.OreId;
import miningsim.world.Material;

/** Presentation only; reads aggregate summaries, never individual fractions. */
public final class CollectionHud {
    private CollectionHud() { }

    public static String materialName(Material material) {
        return switch (material) {
            case SAND -> "Sand"; case SOIL -> "Soil"; case GRAVEL -> "Gravel";
            case STONE_GRIT -> "Stone grit"; case GRANITE_GRIT -> "Granite grit";
            case LIMESTONE_GRIT -> "Limestone grit"; case MARBLE_GRIT -> "Marble grit";
            default -> material.name();
        };
    }

    public static String concentration(OreId ore, double ppm) {
        boolean percent = ore == OreId.IRON || ore == OreId.COPPER;
        String symbol = switch (ore) { case IRON -> "Fe"; case COPPER -> "Cu"; case SILVER -> "Ag"; case GOLD -> "Au"; };
        BigDecimal value = BigDecimal.valueOf(ppm).round(new MathContext(6));
        if (percent) value = value.movePointLeft(4);
        return symbol + " " + value.stripTrailingZeros().toPlainString() + (percent ? "%" : " ppm");
    }

    public static List<String> lines(CollectedMaterialStore.Summary summary) {
        List<String> lines = new ArrayList<>();
        lines.add("COLLECT | radius 3 | 4 cells/tick | total " + summary.count() + " cells | "
                + PhysicalFormat.massOrOverflow(summary::massMg) + " | " + PhysicalFormat.volumeOrOverflow(summary::volumeMm3));
        for (var stack : summary.stacks()) {
            StringBuilder text = new StringBuilder(materialName(stack.material())).append(": ").append(stack.count()).append(" cells | ")
                    .append(PhysicalFormat.massOrOverflow(stack::massMg)).append(" | ")
                    .append(PhysicalFormat.volumeOrOverflow(stack::volumeMm3)).append(" | ");
            boolean any = false;
            for (var ore : OreId.values()) {
                double ppm = stack.averagePpm(ore);
                if (ppm > 0) { if (any) text.append("  "); text.append(concentration(ore, ppm)); any = true; }
            }
            if (!any) text.append("No ore");
            lines.add(text.toString());
        }
        return lines;
    }

    /** Wrap at spaces, including splitting a single oversized word if necessary. */
    public static List<String> wrap(List<String> lines, int width, ToIntFunction<String> measure) {
        List<String> result = new ArrayList<>();
        for (String line : lines) {
            String remaining = line;
            while (!remaining.isEmpty()) {
                int end = remaining.length();
                while (end > 1 && measure.applyAsInt(remaining.substring(0, end)) > width) end--;
                if (end < remaining.length()) {
                    int space = remaining.lastIndexOf(' ', end - 1);
                    if (space > 0) end = space;
                }
                result.add(remaining.substring(0, end));
                remaining = remaining.substring(end).stripLeading();
            }
        }
        return result;
    }
}
