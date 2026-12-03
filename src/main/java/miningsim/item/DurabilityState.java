package miningsim.item;

public record DurabilityState(int remaining) implements ItemStateComponent {
    public DurabilityState {
        if (remaining < 0) throw new IllegalArgumentException("Negative durability");
    }
}
