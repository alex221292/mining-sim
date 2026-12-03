package miningsim.block;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.TreeMap;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import java.math.BigInteger;
import miningsim.resource.PhysicalMaterials;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;

/** Session-owned collection. All operations run on the world owner thread. */
public final class CollectedMaterialStore {
    private static final Comparator<OreComposition> ORDER = (a, b) -> {
        for (OreId ore : OreId.values()) {
            int c = Integer.compare(a.ppm(ore), b.ppm(ore));
            if (c != 0) return c;
        }
        return 0;
    };
    private static int fractionHash(OreComposition ore) {
        int hash = 1;
        for (OreId id : OreId.values()) hash = 31 * hash + ore.ppm(id);
        return hash;
    }
    private static final class Stack {
        long count;
        // Hash-first order is stable across save/load and does not rank ore richness.
        final TreeMap<OreComposition, Long> fractions = new TreeMap<>(
                Comparator.comparingInt(CollectedMaterialStore::fractionHash).thenComparing(ORDER));
        final long[] totals = new long[OreId.values().length];
    }
    public record Fraction(OreComposition composition, long count) { }
    public record StackSnapshot(Material material, long count, List<Fraction> fractions, Map<OreId, Long> oreTotals) {
        public StackSnapshot { fractions = List.copyOf(fractions); oreTotals = Map.copyOf(oreTotals); }
        public long oreTotal(OreId ore) { return oreTotals.getOrDefault(ore, 0L); }
        /** Empty stacks have average zero. */
        public double averagePpm(OreId ore) { return count == 0 ? 0 : (double) oreTotal(ore) / count; }
    }
    public record Snapshot(long count, List<StackSnapshot> stacks) {
        public Snapshot { stacks = List.copyOf(stacks); }
    }
    /** Compact HUD data; does not traverse or copy composition fractions. */
    public record StackSummary(Material material, long count, Map<OreId, Long> oreTotals) {
        public StackSummary { oreTotals = Map.copyOf(oreTotals); }
        public double averagePpm(OreId ore) { return count == 0 ? 0 : (double) oreTotals.getOrDefault(ore, 0L) / count; }
        public long massMg() { return PhysicalMaterials.massMg(material, count); }
        public long volumeMm3() { return PhysicalMaterials.volumeMm3(count); }
        public BigDecimal componentMassMg(OreId ore) {
            BigInteger numerator = BigInteger.valueOf(PhysicalMaterials.cellMassMg(material))
                    .multiply(BigInteger.valueOf(oreTotals.getOrDefault(ore, 0L)));
            return new BigDecimal(numerator, 6);
        }
    }
    public record Summary(long count, List<StackSummary> stacks) {
        public Summary { stacks = List.copyOf(stacks); }
        public long massMg() {
            long total = 0;
            for (var stack : stacks) total = Math.addExact(total, stack.massMg());
            return total;
        }
        public long volumeMm3() { return PhysicalMaterials.volumeMm3(count); }
        public BigDecimal componentMassMg(OreId ore) {
            BigDecimal total = BigDecimal.ZERO;
            for (var stack : stacks) total = total.add(stack.componentMassMg(ore));
            return total;
        }
    }
    private final EnumMap<Material, Stack> stacks = new EnumMap<>(Material.class);
    private long count;

    public long count() { return count; }
    /** Add an exact batch, checking every aggregate before changing the store. */
    void addBatch(Material material, OreComposition ore, long amount) {
        if (amount <= 0) throw new IllegalArgumentException("Invalid amount");
        var s = stacks.get(material);
        long newCount = Math.addExact(count, amount);
        long newStack = Math.addExact(s == null ? 0 : s.count, amount);
        long newFraction = Math.addExact(s == null ? 0 : s.fractions.getOrDefault(ore, 0L), amount);
        long[] totals = new long[OreId.values().length];
        for (var c : ore.components()) {
            int i = c.ore().ordinal();
            totals[i] = Math.addExact(s == null ? 0 : s.totals[i], Math.multiplyExact(amount, (long) c.ppm()));
        }
        if (s == null) { s = new Stack(); stacks.put(material, s); }
        s.fractions.put(ore, newFraction);
        s.count = newStack;
        count = newCount;
        for (var c : ore.components()) s.totals[c.ore().ordinal()] = totals[c.ore().ordinal()];
    }
    public int stackCount() { return stacks.size(); }
    public long count(Material material) { var s = stacks.get(material); return s == null ? 0 : s.count; }
    public long count(Material material, OreComposition ore) { var s = stacks.get(material); return s == null ? 0 : s.fractions.getOrDefault(ore, 0L); }
    public int fractionCount(Material material) { var s = stacks.get(material); return s == null ? 0 : s.fractions.size(); }
    public long oreTotal(Material material, OreId ore) { var s = stacks.get(material); return s == null ? 0 : s.totals[ore.ordinal()]; }
    public double averagePpm(Material material, OreId ore) { long n = count(material); return n == 0 ? 0 : (double) oreTotal(material, ore) / n; }
    /** Session reset, not a gameplay disposal operation. */
    public void clear() { stacks.clear(); count = 0; }
    public Summary summary() {
        var result = new ArrayList<StackSummary>();
        for (var entry : stacks.entrySet()) {
            var totals = new EnumMap<OreId, Long>(OreId.class);
            for (var ore : OreId.values()) totals.put(ore, entry.getValue().totals[ore.ordinal()]);
            result.add(new StackSummary(entry.getKey(), entry.getValue().count, totals));
        }
        return new Summary(count, result);
    }
    /** Restore one exact, previously absent fraction before publishing a loaded session. */
    public void restoreFraction(Material material, OreComposition ore, long amount) {
        if (material == null || ore == null || amount <= 0
                || !(material == Material.SAND || material == Material.GRAVEL || material == Material.SOIL || material.isGrit())
                || !material.isGrit() && !ore.components().isEmpty()) throw new IllegalArgumentException("Invalid fraction");
        var s = stacks.get(material);
        if (s != null && s.fractions.containsKey(ore)) throw new IllegalArgumentException("Duplicate fraction");
        long newCount = Math.addExact(count, amount);
        long newStackCount = Math.addExact(s == null ? 0 : s.count, amount);
        var totals = new long[OreId.values().length];
        for (var c : ore.components()) {
            int index = c.ore().ordinal();
            totals[index] = Math.addExact(s == null ? 0 : s.totals[index], Math.multiplyExact(amount, (long)c.ppm()));
        }
        if (s == null) { s = new Stack(); stacks.put(material, s); }
        s.fractions.put(ore, amount);
        s.count = newStackCount; count = newCount;
        for (var c : ore.components()) s.totals[c.ore().ordinal()] = totals[c.ore().ordinal()];
    }
    public Snapshot snapshot() {
        var result = new ArrayList<StackSnapshot>();
        for (var entry : stacks.entrySet()) {
            var s = entry.getValue();
            var fractions = s.fractions.entrySet().stream().sorted(Map.Entry.comparingByKey(ORDER))
                    .map(e -> new Fraction(e.getKey(), e.getValue())).toList();
            var totals = new EnumMap<OreId, Long>(OreId.class);
            for (var ore : OreId.values()) totals.put(ore, s.totals[ore.ordinal()]);
            result.add(new StackSnapshot(entry.getKey(), s.count, fractions, totals));
        }
        return new Snapshot(count, result);
    }
    boolean canAdd(Material material, OreComposition ore) {
        var s = stacks.get(material);
        if (count == Long.MAX_VALUE || s != null && (s.count == Long.MAX_VALUE || s.fractions.getOrDefault(ore, 0L) == Long.MAX_VALUE)) return false;
        for (var c : ore.components()) if (s != null && s.totals[c.ore().ordinal()] > Long.MAX_VALUE - c.ppm()) return false;
        return true;
    }
    void add(Material material, OreComposition ore) {
        var s = stacks.computeIfAbsent(material, ignored -> new Stack());
        s.fractions.merge(ore, 1L, Long::sum);
        s.count++; count++;
        for (var c : ore.components()) s.totals[c.ore().ordinal()] += c.ppm();
    }
    OreComposition firstFraction(Material material) {
        var s = stacks.get(material);
        return s == null ? null : s.fractions.firstKey();
    }
    long firstFractionCount(Material material) {
        var s = stacks.get(material);
        return s == null ? 0 : s.fractions.firstEntry().getValue();
    }
    void removeBatch(Material material, OreComposition ore, long amount) {
        var s = stacks.get(material);
        long n = s.fractions.get(ore);
        if (amount <= 0 || amount > n) throw new IllegalArgumentException("Invalid amount");
        if (amount == n) s.fractions.remove(ore); else s.fractions.put(ore, n - amount);
        s.count -= amount; count -= amount;
        for (var c : ore.components()) s.totals[c.ore().ordinal()] -= amount * c.ppm();
        if (s.count == 0) stacks.remove(material);
    }
    boolean canRemove(Material material, OreComposition ore) {
        var s = stacks.get(material);
        if (s == null || count <= 0 || s.count <= 0 || s.fractions.getOrDefault(ore, 0L) <= 0) return false;
        for (var c : ore.components()) if (s.totals[c.ore().ordinal()] < c.ppm()) return false;
        return true;
    }
    void remove(Material material, OreComposition ore) {
        var s = stacks.get(material);
        long n = s.fractions.get(ore);
        if (n == 1) s.fractions.remove(ore); else s.fractions.put(ore, n - 1);
        s.count--; count--;
        for (var c : ore.components()) s.totals[c.ore().ordinal()] -= c.ppm();
        if (s.count == 0) stacks.remove(material);
    }
}
