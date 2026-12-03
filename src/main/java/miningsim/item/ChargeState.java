package miningsim.item;

/** Electrical energy in millijoules. */
public record ChargeState(long millijoules) implements ItemStateComponent {
    public ChargeState {
        if (millijoules < 0) throw new IllegalArgumentException("Negative charge");
    }
}
