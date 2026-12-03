package miningsim.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class ItemFoundationTest {
    private static final ItemId TORCH = new ItemId("miningsim:torch");
    private static final ItemId BOLT = new ItemId("miningsim:bolt");
    private static final ItemId PICK = new ItemId("miningsim:iron_pickaxe");
    private static final ItemId LAMP = new ItemId("miningsim:headlamp");
    private static ItemDefinition def(ItemId id, long mass, long volume, StoragePolicy policy, int limit, int durability, long charge) {
        return new ItemDefinition(id, id.value(), ItemCategory.TOOL, mass, volume, policy, limit,
                durability == 0 ? OptionalInt.empty() : OptionalInt.of(durability),
                charge == 0 ? OptionalLong.empty() : OptionalLong.of(charge));
    }
    private static final ItemDefinition T = def(TORCH, 300_000, 500_000, StoragePolicy.STACKABLE, 32, 0, 0);
    private static final ItemDefinition B = def(BOLT, 20_000, 10_000, StoragePolicy.STACKABLE, 100, 0, 0);
    private static final ItemDefinition P = def(PICK, 2_400_000, 3_000_000, StoragePolicy.INDIVIDUAL, 1, 1000, 0);
    private static final ItemDefinition L = def(LAMP, 180_000, 300_000, StoragePolicy.INDIVIDUAL, 1, 1000, 36_000_000);
    private static final ItemRegistry R = new ItemRegistry(List.of(T, B, P, L));

    @Test void idsDefinitionsAndRegistry() {
        assertEquals(TORCH, new ItemId("miningsim:torch"));
        assertEquals(TORCH.hashCode(), new ItemId("miningsim:torch").hashCode());
        for (String id : List.of("", "foo", ":x", "x:", "X:y", "x:y:z", "a: ")) assertThrows(IllegalArgumentException.class, () -> new ItemId(id));
        assertThrows(NullPointerException.class, () -> new ItemId(null));
        assertThrows(IllegalArgumentException.class, () -> def(TORCH, 0, 1, StoragePolicy.STACKABLE, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> def(TORCH, 1, 0, StoragePolicy.STACKABLE, 1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> def(TORCH, 1, 1, StoragePolicy.INDIVIDUAL, 2, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> def(TORCH, 1, 1, StoragePolicy.STACKABLE, 1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> def(TORCH, 1, 1, StoragePolicy.STACKABLE, 0, 0, 0));
        var source = new ArrayList<>(List.of(T));
        var registry = new ItemRegistry(source);
        source.clear();
        assertEquals(T, registry.require(TORCH));
        assertTrue(registry.find(BOLT).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> registry.require(BOLT));
        assertThrows(IllegalArgumentException.class, () -> new ItemRegistry(List.of(T, T)));
        assertThrows(UnsupportedOperationException.class, () -> registry.definitions().clear());
    }

    @Test void stacksAndPhysicalAccounting() {
        var stack = new ItemStack(R, TORCH, 20);
        assertEquals(stack, new ItemStack(R, TORCH, 20));
        assertEquals(stack.hashCode(), new ItemStack(R, TORCH, 20).hashCode());
        assertEquals(6_000_000, stack.massMilligrams());
        assertEquals(10_000_000, stack.volumeMm3());
        var split = stack.split(7);
        assertEquals(stack.quantity(), split.first().quantity() + split.second().quantity());
        assertEquals(stack.massMilligrams(), split.first().massMilligrams() + split.second().massMilligrams());
        assertEquals(stack.volumeMm3(), split.first().volumeMm3() + split.second().volumeMm3());
        assertEquals(20, split.first().merge(split.second()).quantity());
        for (int n : new int[]{-1, 0, 33}) assertThrows(IllegalArgumentException.class, () -> new ItemStack(R, TORCH, n));
        assertThrows(IllegalArgumentException.class, () -> new ItemStack(R, PICK, 1));
        assertThrows(IllegalArgumentException.class, () -> new ItemStack(R, new ItemId("x:unknown"), 1));
        assertThrows(IllegalArgumentException.class, () -> stack.split(20));
        assertThrows(IllegalArgumentException.class, () -> stack.merge(new ItemStack(R, BOLT, 1)));
        assertThrows(IllegalArgumentException.class, () -> stack.merge(new ItemStack(R, TORCH, 13)));
        assertEquals(20, stack.quantity());
        var huge = def(new ItemId("x:huge"), Long.MAX_VALUE, Long.MAX_VALUE, StoragePolicy.STACKABLE, 2, 0, 0);
        assertThrows(ArithmeticException.class, () -> new ItemStack(new ItemRegistry(List.of(huge)), huge.id(), 2));
        var hugeVolume = def(new ItemId("x:volume"), 1, Long.MAX_VALUE, StoragePolicy.STACKABLE, 2, 0, 0);
        assertThrows(ArithmeticException.class, () -> new ItemStack(new ItemRegistry(List.of(hugeVolume)), hugeVolume.id(), 2));
    }

    @Test void individualStateIsValidatedAndImmutable() {
        var source = new ArrayList<ItemStateComponent>(List.of(new DurabilityState(1000), new ChargeState(36_000_000)));
        var state = new ItemState(source);
        source.clear();
        assertEquals(L.initialState(), state);
        assertThrows(UnsupportedOperationException.class, () -> state.components().clear());
        assertThrows(IllegalArgumentException.class, () -> new ItemState(List.of(new ChargeState(1), new ChargeState(2))));
        var lamp = new ItemInstance(R, 1, LAMP, state);
        var partial = lamp.withState(new ItemState(List.of(new DurabilityState(500), new ChargeState(36_000_000))));
        assertEquals(500, partial.state().get(DurabilityState.class).orElseThrow().remaining());
        assertEquals(36_000_000, partial.state().get(ChargeState.class).orElseThrow().millijoules());
        var discharged = partial.withState(new ItemState(List.of(new DurabilityState(500), new ChargeState(18_000_000))));
        assertEquals(500, discharged.state().get(DurabilityState.class).orElseThrow().remaining());
        assertEquals(18_000_000, discharged.state().get(ChargeState.class).orElseThrow().millijoules());
        var broken = lamp.withState(new ItemState(List.of(new DurabilityState(0), new ChargeState(0))));
        assertEquals(1, broken.instanceId());
        assertEquals(1000, lamp.state().get(DurabilityState.class).orElseThrow().remaining());
        assertEquals(lamp.massMilligrams(), broken.massMilligrams());
        assertEquals(lamp.volumeMm3(), broken.volumeMm3());
        assertThrows(IllegalArgumentException.class, () -> lamp.withState(new ItemState(List.of(new ChargeState(0)))));
        assertThrows(IllegalArgumentException.class, () -> lamp.withState(new ItemState(List.of(new DurabilityState(1001), new ChargeState(0)))));
        assertThrows(IllegalArgumentException.class, () -> lamp.withState(new ItemState(List.of(new DurabilityState(1), new ChargeState(36_000_001)))));
        assertThrows(IllegalArgumentException.class, () -> new DurabilityState(-1));
        assertThrows(IllegalArgumentException.class, () -> new ChargeState(-1));
        assertThrows(IllegalArgumentException.class, () -> new ItemInstance(R, 0, LAMP, state));
        assertThrows(IllegalArgumentException.class, () -> new ItemInstance(R, 1, TORCH, T.initialState()));
        assertThrows(IllegalArgumentException.class, () -> new ItemInstance(R, 1, PICK, state));
        assertNotEquals(lamp.instanceId(), new ItemInstance(R, 2, LAMP, state).instanceId());
    }

    @Test void allocationAndScale() {
        var a = new ItemIdAllocator();
        var b = new ItemIdAllocator();
        long totalMass = 0;
        long totalVolume = 0;
        for (int i = 1; i <= 10_000; i++) {
            long id = a.allocate();
            assertEquals(i, id);
            assertEquals(id, b.allocate());
            var item = new ItemInstance(R, id, PICK, P.initialState());
            totalMass = Math.addExact(totalMass, item.massMilligrams());
            totalVolume = Math.addExact(totalVolume, item.volumeMm3());
        }
        assertEquals(24_000_000_000L, totalMass);
        assertEquals(30_000_000_000L, totalVolume);
        totalMass = 0; totalVolume = 0;
        for (int i = 0; i < 100; i++) {
            var stack = new ItemStack(R, BOLT, 100);
            totalMass += stack.massMilligrams(); totalVolume += stack.volumeMm3();
        }
        assertEquals(200_000_000L, totalMass);
        assertEquals(100_000_000L, totalVolume);
        var last = new ItemIdAllocator(Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, last.allocate());
        assertThrows(ArithmeticException.class, last::allocate);
        assertThrows(IllegalArgumentException.class, () -> new ItemIdAllocator(0));
    }
}
